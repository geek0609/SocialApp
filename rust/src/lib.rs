use rsocialbox::{
    crypto::{safety_code as crypto_safety_code, TypedKey},
    encoding::{encode_typed, Bytes, Encoding},
    client::{
        history::LocalHistory,
        inbox::{mail_folder, MailDraft, MailboxEntry, VerificationStatus},
        linking::DeviceLink,
        notifications::{NotificationEntry, NotificationStack},
        Bots, ChallengeHandler, Document, PortableStatus, RecoveryCode, SpaceMethods, StreamUpdate,
    },
    files::{
        portable::{ChatFile, EmbeddedFile, PortableFile, PostFile, SignedChatMessage},
        IdentityFile, SessionFile,
    },
    objects::{
        markup::{escape as escape_markup, plain_text as markup_plain_text, render as render_markup, Node as SbMarkupNode},
        AccountLogEntryType, Address, AuthorStatus, BoardItemView, BoardSettings, BoardSort,
        Challenge, ChatCall, ChatContent, ChatMessageType, ChatMessageView, ChatSettings,
        ChatType, ContactTrust, DeliveryStatus, FileReference, InputType, LinkCode, LinkRequest,
        MailContent, MediaInfo, MediaType, NotificationActionStyle, NotificationActionType,
        P2pCallOutcome, P2pMediaType, stream, PeerAddress, SessionFlag, Shareable, ShareableType,
        SpaceAddress, SpaceType, TextFormat, UpdateCursor,
    },
    protocol::{now_ms, TransportType},
    resolver::{
        DnsResolver, FileHostKeyStore, HostKeyStore, MemoryHostKeyStore, ServerResolver,
        SystemDnsResolver,
    },
    BoxFuture, SocialboxClient,
};
use std::collections::{HashMap, VecDeque};
use std::fs::{File, OpenOptions, TryLockError};
use std::future::Future;
use std::path::{Path, PathBuf};
use std::sync::{Arc, Mutex, MutexGuard, OnceLock, PoisonError};
use std::time::{Duration, Instant};
use tokio::sync::{Notify, Semaphore};
use tokio::task::{JoinHandle, JoinSet};
use uuid::Uuid;

mod contacts;
mod profile;
mod conversations;
mod letter;
mod spaces;
mod backups;
mod calls;
mod bots_ext;
mod transfers;
mod admin;
uniffi::setup_scaffolding!();

/// Files pass through memory whole, and rSocialbox holds at most this much of one.
const MAX_FILE_SIZE: usize = 64 * 1024 * 1024;
/// How many direct chat events are read back from the local history.
const KEPT_DIRECT_EVENTS: usize = 5_000;
/// How many messages of a direct or private chat rSocialbox keeps in memory.
const CACHED_MESSAGES: usize = 10_000;
/// The most messages a server lists at once.
const HISTORY_PAGE: i64 = 500;
/// Room for what wraps the attachments in an exported file.
const EXPORT_MARGIN: usize = 1024 * 1024;
/// How many groups are looked up at once while refreshing.
const GROUPS_AT_ONCE: usize = 8;
/// How long to wait for an account that is being closed to let go of its history.
const LOCK_WAIT: Duration = Duration::from_secs(5);
const HISTORY_RETRY: Duration = Duration::from_secs(30);

#[cfg(target_os = "android")]
mod android_runtime {
    use jni::errors::ThrowRuntimeExAndDefault;
    use jni::jni_mangle;
    use jni::objects::{JClass, JObject};
    use jni::EnvUnowned;
    use std::ffi::c_void;
    use std::sync::Mutex;

    static NDK_CONTEXT_INIT: Mutex<bool> = Mutex::new(false);

    #[jni_mangle("net.nosial.socialapp.platform.AndroidPlatformBridge")]
    pub extern "system" fn init_android_runtime<'caller>(
        mut unowned_env: EnvUnowned<'caller>,
        _class: JClass<'caller>,
        context: JObject<'caller>,
    ) {
        unowned_env
            .with_env(|env| -> Result<(), jni::errors::Error> {
                let mut done = NDK_CONTEXT_INIT.lock().unwrap_or_else(|e| e.into_inner());
                if !*done {
                    let vm = env.get_java_vm()?;
                    let app_context = env.new_global_ref(&context)?;
                    unsafe {
                        ndk_context::initialize_android_context(
                            vm.get_raw().cast::<c_void>(),
                            app_context.into_raw().cast::<c_void>(),
                        );
                    }
                    *done = true;
                }
                rustls_platform_verifier::android::init_with_env(env, context)?;
                Ok(())
            })
            .resolve::<ThrowRuntimeExAndDefault>();
    }
}

fn runtime() -> &'static tokio::runtime::Runtime {
    static RT: OnceLock<tokio::runtime::Runtime> = OnceLock::new();
    RT.get_or_init(|| {
        tokio::runtime::Builder::new_multi_thread()
            .enable_all()
            .thread_stack_size(8 * 1024 * 1024)
            .thread_name("socialapp-rt")
            .build()
            .expect("failed to start socialapp tokio runtime")
    })
}

async fn on_rt<F, T>(fut: F) -> CoreResult<T>
where
    F: Future<Output = CoreResult<T>> + Send + 'static,
    T: Send + 'static,
{
    runtime()
        .spawn(fut)
        .await
        .map_err(|e| err(format!("Worker task failed: {e}")))?
}

#[derive(Debug, thiserror::Error, uniffi::Error)]
pub enum CoreError {
    #[error("{reason}")]
    Failed { reason: String },
}

type CoreResult<T> = Result<T, CoreError>;

fn err(msg: impl Into<String>) -> CoreError {
    CoreError::Failed {
        reason: msg.into(),
    }
}

impl From<rsocialbox::Error> for CoreError {
    fn from(value: rsocialbox::Error) -> Self {
        err(value.to_string())
    }
}

impl From<std::io::Error> for CoreError {
    fn from(value: std::io::Error) -> Self {
        err(value.to_string())
    }
}

impl From<uuid::Error> for CoreError {
    fn from(value: uuid::Error) -> Self {
        err(value.to_string())
    }
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct Registration {
    pub key: Vec<u8>,
    pub recovery: String,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct Conversation {
    pub id: String,
    pub peer: String,
    pub title: String,
    pub is_group: bool,
    pub state: String,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct ReactionCount {
    pub emoji: String,
    pub count: i64,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct MarkupAttr {
    pub key: String,
    pub value: String,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct MarkupEntry {
    pub id: i32,
    pub parent_id: i32,
    pub tag: String,
    pub text: String,
    pub attrs: Vec<MarkupAttr>,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct ChatAttachment {
    pub kind: String,
    pub file_id: String,
    pub preview_id: String,
    pub name: String,
    pub subtitle: String,
    pub size: i64,
    pub width: i32,
    pub height: i32,
    pub duration_ms: i64,
    pub placeholder: Vec<u8>,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct ChatMessage {
    pub id: String,
    pub author: String,
    pub text: String,
    pub body: Vec<MarkupEntry>,
    pub attachments: Vec<ChatAttachment>,
    pub forward_author: String,
    pub forward_chat: String,
    pub call_summary: String,
    pub mine: bool,
    pub time: i64,
    pub edited: bool,
    pub pinned: bool,
    pub reply_to: Option<String>,
    pub reactions: Vec<ReactionCount>,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct SpaceSummary {
    pub address: String,
    pub title: String,
    pub description: String,
    pub count: i64,
    pub is_group: bool,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct SpaceDetails {
    pub address: String,
    pub title: String,
    pub description: String,
    pub owner: String,
    pub members_count: i64,
    pub members: Vec<String>,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct ContactItem {
    pub address: String,
    pub display_name: String,
    pub notes: String,
    pub trust: String,
    pub verified: bool,
    pub blocked: bool,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct MailSummary {
    pub id: String,
    pub subject: String,
    pub from: String,
    pub snippet: String,
    pub time: i64,
    pub unread: bool,
    pub flagged: bool,
    pub kind: String,
    pub attachments: i64,
    pub labels: Vec<String>,
    pub thread_id: String,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct FileItem {
    pub id: String,
    pub host: String,
    pub name: String,
    pub size: i64,
    pub content_type: String,
    pub starred: bool,
    pub trashed: bool,
    pub folder_id: String,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct FolderItem {
    pub id: String,
    pub name: String,
    pub parent_id: String,
    pub created: i64,
    pub modified: i64,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct TransferProgressItem {
    pub id: String,
    pub name: String,
    pub upload: bool,
    pub done: i64,
    pub total: i64,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct FileGrantItem {
    pub grantee: String,
    pub created: i64,
    pub expires: i64,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct FileReconciliationItem {
    pub missing_count: u32,
    pub unnamed_count: u32,
    pub missing_ids: Vec<String>,
    pub unnamed_ids: Vec<String>,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct LocalCacheInfo {
    pub bytes: u64,
    pub limit_bytes: u64,
    pub files: u32,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct MailDetail {
    pub id: String,
    pub kind: String,
    pub subject: String,
    pub from: String,
    pub body: String,
    pub body_nodes: Vec<MarkupEntry>,
    pub time: i64,
    pub verified: bool,
    pub attachments: Vec<FileItem>,
    pub to: Vec<String>,
    pub cc: Vec<String>,
    pub bcc: Vec<String>,
    pub thread_id: String,
    pub read_receipt_requested: bool,
    pub labels: Vec<String>,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct BoardPost {
    pub id: String,
    pub board: String,
    pub author: String,
    pub title: String,
    pub text: String,
    pub body_nodes: Vec<MarkupEntry>,
    pub attachments: Vec<ChatAttachment>,
    pub score: i64,
    pub comments: i64,
    pub depth: i32,
    pub parent_id: Option<String>,
    pub time: i64,
    pub pinned: bool,
    pub locked: bool,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct BotSummary {
    pub address: String,
    pub created: i64,
    pub commands: i32,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct CreatedBot {
    pub bot: BotSummary,
    pub key: Vec<u8>,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct TrafficPart {
    pub domain: String,
    pub transport: String,
    pub sent: u64,
    pub received: u64,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct AccountProfile {
    pub address: String,
    pub domain: String,
    pub total_sent: u64,
    pub total_received: u64,
    pub parts: Vec<TrafficPart>,
}

/// A chat as a file, and what it lacks.
#[derive(Debug, Clone, uniffi::Record)]
pub struct ChatExport {
    pub data: Vec<u8>,
    pub messages: u32,
    /// When the oldest and the newest message were sent.
    pub from: i64,
    pub to: i64,
    /// Whether there may be older messages than the file has.
    pub older_missing: bool,
    pub missing_files: u32,
    /// Messages left out because their author could not be verified.
    pub unproven: u32,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct PortablePreview {
    pub kind: String,
    pub verified: bool,
    pub status: String,
    pub title: String,
    pub summary: String,
    pub body: String,
}

#[derive(Clone)]
struct AccountInner {
    client: SocialboxClient,
    file_refs: Arc<Mutex<HashMap<String, FileReference>>>,
    pending_links: Arc<Mutex<HashMap<String, (LinkCode, LinkRequest)>>>,
    active_transfers: Arc<transfers::Transfers>,
    keeper: Arc<Keeper>,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct AccountDelta {
    pub seq: u64,
    pub kind: String,
    pub stream: String,
    pub cursor: i64,
    pub reset: bool,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct OutboxItem {
    pub id: String,
    pub domain: String,
    pub method: String,
    pub created: i64,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct SyncStatus {
    pub connected: bool,
    pub history_unlocked: bool,
    pub last_synced_ms: i64,
    pub pending_outbox: u32,
    pub direct_gap_days: u32,
    pub retained_mail_count: u32,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct NotificationActionItem {
    pub id: String,
    pub label: String,
    pub style: String,
    pub kind: String,
    pub command: String,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct NotificationItem {
    pub id: String,
    pub message_id: String,
    pub thread_id: String,
    pub sender: String,
    pub category: String,
    pub title: String,
    pub text: String,
    pub link: String,
    pub target_chat: String,
    pub participants: Vec<String>,
    pub count: i64,
    pub time: i64,
    pub read: bool,
    pub verified: bool,
    pub is_alert: bool,
    pub unsubscribable: bool,
    pub answered_action: String,
    pub actions: Vec<NotificationActionItem>,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct NotificationStackItem {
    pub key: String,
    pub sender: String,
    pub thread_id: String,
    pub muted: bool,
    pub unread_count: u32,
    pub latest_time: i64,
    pub entries: Vec<NotificationItem>,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct PendingLinkInspection {
    pub code: String,
    pub domain: String,
    pub safety_code: String,
    pub identity_fingerprint: String,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct UndoableChangeItem {
    pub seq: i64,
    pub kind: String,
    pub address: String,
    pub time: i64,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct RecoveryPreview {
    pub address: String,
    pub origin: String,
    pub current_seq: i64,
    pub replaced_at: Option<i64>,
    pub undoable: Vec<UndoableChangeItem>,
    pub active_sessions: Vec<DeviceInfo>,
}

#[derive(uniffi::Record)]
pub struct AccountTransitionResult {
    pub account: Arc<Account>,
    pub identity_key: Vec<u8>,
    pub new_address: String,
    pub reconciled_contacts: u32,
    pub reconciled_sessions: u32,
}

#[derive(uniffi::Object)]
pub struct PendingDeviceLink {
    link: Arc<tokio::sync::Mutex<Option<DeviceLink>>>,
    directory: String,
    dns_mocks: String,
    prefs: ConnectionPrefs,
    code_str: String,
    safety: String,
    created_at_ms: i64,
}

const DELTA_CAPACITY: usize = 128;

struct DeltaState {
    next_seq: u64,
    items: VecDeque<AccountDelta>,
    closed: bool,
    last_synced_ms: i64,
}

struct DeltaHub {
    state: Mutex<DeltaState>,
    notify: Notify,
}

impl DeltaHub {
    fn new() -> Self {
        Self {
            state: Mutex::new(DeltaState {
                next_seq: 1,
                items: VecDeque::with_capacity(DELTA_CAPACITY),
                closed: false,
                last_synced_ms: 0,
            }),
            notify: Notify::new(),
        }
    }

    fn publish(&self, kind: &str, stream_name: String, cursor: i64, reset: bool) {
        {
            let mut st = locked(&self.state);
            if st.closed {
                return;
            }
            let seq = st.next_seq;
            st.next_seq = st.next_seq.saturating_add(1);
            st.last_synced_ms = now_ms();
            if st.items.len() >= DELTA_CAPACITY {
                st.items.pop_front();
            }
            st.items.push_back(AccountDelta {
                seq,
                kind: kind.to_owned(),
                stream: stream_name,
                cursor,
                reset,
            });
        }
        self.notify.notify_waiters();
    }

    fn mark_synced(&self) {
        let mut st = locked(&self.state);
        st.last_synced_ms = now_ms();
    }

    fn last_synced_ms(&self) -> i64 {
        locked(&self.state).last_synced_ms
    }

    fn close(&self) {
        locked(&self.state).closed = true;
        self.notify.notify_waiters();
    }

    fn take_after(&self, after_seq: u64) -> Option<Vec<AccountDelta>> {
        let st = locked(&self.state);
        if let Some(first) = st.items.front() {
            if after_seq > 0 && after_seq + 1 < first.seq {
                let latest = st.items.back().map(|d| d.seq).unwrap_or(st.next_seq.saturating_sub(1));
                return Some(vec![AccountDelta {
                    seq: latest,
                    kind: "resync".into(),
                    stream: String::new(),
                    cursor: 0,
                    reset: true,
                }]);
            }
        }
        let newer: Vec<AccountDelta> = st
            .items
            .iter()
            .filter(|d| d.seq > after_seq)
            .cloned()
            .collect();
        if !newer.is_empty() {
            Some(newer)
        } else if st.closed {
            Some(Vec::new())
        } else {
            None
        }
    }

    async fn wait_after(&self, after_seq: u64, timeout: Duration) -> Vec<AccountDelta> {
        let deadline = Instant::now() + timeout;
        loop {
            let notified = self.notify.notified();
            if let Some(items) = self.take_after(after_seq) {
                return items;
            }
            let remaining = deadline.saturating_duration_since(Instant::now());
            if remaining.is_zero() {
                return Vec::new();
            }
            if tokio::time::timeout(remaining, notified).await.is_err() {
                return self.take_after(after_seq).unwrap_or_default();
            }
        }
    }
}

/// Keeps the account's streams in the local history while the account is open and publishes durable deltas.
struct Keeper {
    task: Mutex<Option<JoinHandle<()>>>,
    lock: Mutex<Option<File>>,
    hub: Arc<DeltaHub>,
    /// Whether this run read the kept direct events back yet. Held while syncing, so syncs do not overlap.
    restored: Arc<tokio::sync::Mutex<bool>>,
}

impl Keeper {
    fn start(client: SocialboxClient, history: LocalHistory, lock: File) -> Self {
        let restored = Arc::default();
        let hub = Arc::new(DeltaHub::new());
        let keeping = keep_streams(client, history, Arc::clone(&restored), Arc::clone(&hub));
        Self {
            task: Mutex::new(Some(tokio::spawn(keeping))),
            lock: Mutex::new(Some(lock)),
            hub,
            restored,
        }
    }

    async fn stop(&self) {
        self.hub.close();
        let task = locked(&self.task).take();
        if let Some(task) = task {
            task.abort();
            let _ = task.await;
        }
    }

    fn release(&self) {
        locked(&self.lock).take();
    }
}

impl Drop for Keeper {
    fn drop(&mut self) {
        self.hub.close();
        if let Some(task) = locked(&self.task).take() {
            task.abort();
        }
    }
}

fn locked<T>(mutex: &Mutex<T>) -> MutexGuard<'_, T> {
    mutex.lock().unwrap_or_else(PoisonError::into_inner)
}

fn classify_stream(name: &str) -> &'static str {
    if name == stream::DIRECT {
        "direct"
    } else if name == stream::ALERTS {
        "alerts"
    } else if name == stream::INBOX {
        "inbox"
    } else if name == stream::ACCOUNT || name == stream::SYNC {
        "account"
    } else if name.starts_with('#') || name.starts_with('!') || name.starts_with('+') {
        "space"
    } else {
        "other"
    }
}

async fn keep_streams(
    client: SocialboxClient,
    history: LocalHistory,
    restored: Arc<tokio::sync::Mutex<bool>>,
    hub: Arc<DeltaHub>,
) {
    loop {
        if !history.is_unlocked() {
            // following fetches the keys of the history
            drop(history.follow().await);
        }
        if restore_direct(&client, &restored).await.is_ok() {
            hub.mark_synced();
            // Reconcile pending cross-device direct handoffs and alerts if connected.
            if client.is_connected() {
                let _ = client.chats().answer_handoffs().await;
                if let Ok(recovered) = client.chats().complete_handoffs().await {
                    if !recovered.is_empty() {
                        hub.publish("direct", stream::DIRECT.into(), 0, false);
                    }
                }
                if let Ok(alerts) = client.notifications().sync_alerts().await {
                    if !alerts.is_empty() {
                        hub.publish("alerts", stream::ALERTS.into(), 0, false);
                    }
                }
            }
            let mut updates = history.follow().await;
            while let Some(update) = updates.next().await {
                match update {
                    StreamUpdate::Page(page) => {
                        if page.signal.is_some()
                            && client.chats().accept_signal(&page).await.is_some()
                        {
                            let kind = classify_stream(&page.stream);
                            hub.publish(kind, page.stream.clone(), page.cursor, false);
                        }
                        let kind = classify_stream(&page.stream);
                        if page.stream == stream::DIRECT {
                            if let Ok(_guard) = restore_direct(&client, &restored).await {
                                let _ = client.chats().sync_direct().await;
                            }
                        } else if page.stream == stream::ALERTS {
                            let _ = client.notifications().open_alerts(&page).await;
                        }
                        hub.publish(kind, page.stream, page.cursor, page.reset);
                    }
                    StreamUpdate::Reset(stream_name) => {
                        if stream_name == stream::DIRECT {
                            let _ = client.chats().complete_handoffs().await;
                        }
                        hub.publish("reset", stream_name, 0, true);
                    }
                    StreamUpdate::Event(event) => {
                        hub.publish("account", format!("{:?}", event.kind), event.id, false);
                    }
                }
            }
        }
        tokio::time::sleep(HISTORY_RETRY).await;
    }
}

/// Reads the kept direct events back once, and returns the guard that keeps syncs from overlapping. Nothing is
/// written to the history before: `restore_kept` continues from the history's end, so it would skip an event that
/// was kept while it reads.
async fn restore_direct<'a>(
    client: &SocialboxClient,
    restored: &'a tokio::sync::Mutex<bool>,
) -> CoreResult<tokio::sync::MutexGuard<'a, bool>> {
    let mut restored = restored.lock().await;
    if !*restored {
        let history = client
            .history()
            .ok_or_else(|| err("The account is closed."))?;
        if !history.unlock() {
            let problem = history
                .problem()
                .unwrap_or_else(|| "The local history is not open yet.".into());
            return Err(err(problem));
        }
        client.chats().restore_kept(KEPT_DIRECT_EVENTS, 0).await?;
        *restored = true;
    }
    Ok(restored)
}

/// Writes the direct chat events the server holds to the local history. The server forgets them once they are
/// acknowledged, so this comes before every sync. Returns whether any were ever relayed.
async fn keep_direct(client: &SocialboxClient) -> CoreResult<bool> {
    let history = client
        .history()
        .ok_or_else(|| err("The account is closed."))?;
    loop {
        let kept = history.cursors().get(stream::DIRECT).copied();
        let from = [UpdateCursor::of(stream::DIRECT, Some(kept.unwrap_or(0)))];
        let batch = client.updates().poll(&from, None, None).await?;
        let Some(page) = batch.streams.into_iter().next() else {
            break;
        };
        history.on_update(&page).await?;
        if !page.more || page.cursor <= kept.unwrap_or(0) {
            break;
        }
    }
    Ok(history.cursors().contains_key(stream::DIRECT))
}

#[derive(uniffi::Object)]
pub struct Account {
    inner: AccountInner,
}

fn flatten_markup_into(nodes: Vec<SbMarkupNode>, parent_id: i32, out: &mut Vec<MarkupEntry>) {
    for node in nodes {
        let id = out.len() as i32;
        match node {
            SbMarkupNode::Text(text) => {
                out.push(MarkupEntry {
                    id,
                    parent_id,
                    tag: String::new(),
                    text,
                    attrs: Vec::new(),
                });
            }
            SbMarkupNode::Element(el) => {
                out.push(MarkupEntry {
                    id,
                    parent_id,
                    tag: el.name,
                    text: String::new(),
                    attrs: el
                        .attributes
                        .into_iter()
                        .map(|(key, value)| MarkupAttr { key, value })
                        .collect(),
                });
                flatten_markup_into(el.children, id, out);
            }
        }
    }
}

fn flatten_markup(nodes: Vec<SbMarkupNode>) -> Vec<MarkupEntry> {
    let mut out = Vec::new();
    flatten_markup_into(nodes, -1, &mut out);
    out
}

/// Remembers a file someone shared and returns the id to download it by. Whoever shares a file picks its UUID, so the id
/// covers the rest of the reference too: another file under the same UUID gets an id of its own.
fn remember_ref(
    refs: &Mutex<HashMap<String, FileReference>>,
    reference: &FileReference,
) -> String {
    let mut covered = reference.location.as_bytes().to_vec();
    for part in [&reference.key.0, &reference.hash.0] {
        covered.push(0);
        covered.extend_from_slice(part);
    }
    for part in [&reference.name, &reference.content_type] {
        covered.push(0);
        covered.extend_from_slice(part.as_bytes());
    }
    covered.extend_from_slice(&reference.size.to_be_bytes());
    covered.extend_from_slice(&reference.chunk_size.to_be_bytes());
    let id = format!(
        "{}.{}",
        reference.file_uuid,
        hex(&rsocialbox::crypto::hash(&covered)[..16])
    );
    let mut map = locked(refs);
    if map.len() >= 4096 && !map.contains_key(&id) {
        if let Some(evict) = map.keys().next().cloned() {
            map.remove(&evict);
        }
    }
    map.insert(id.clone(), reference.clone());
    id
}

fn hex(bytes: &[u8]) -> String {
    bytes.iter().map(|b| format!("{b:02x}")).collect()
}

fn is_proven(view: &ChatMessageView) -> bool {
    view.author.is_some_and(AuthorStatus::is_proven)
}

fn count(items: usize) -> u32 {
    u32::try_from(items).unwrap_or(u32::MAX)
}

fn check_size(size: usize) -> CoreResult<()> {
    if size > MAX_FILE_SIZE {
        return Err(err("Files over 64 MB are not supported yet."));
    }
    Ok(())
}

fn map_shareables(
    items: &[Shareable],
    refs: &Mutex<HashMap<String, FileReference>>,
) -> Vec<ChatAttachment> {
    let mut out = Vec::new();
    for item in items {
        match item.kind {
            ShareableType::File => {
                let Some(file) = item.file.as_ref() else {
                    continue;
                };
                let file_id = remember_ref(refs, file);
                let media = item.media.as_ref();
                let preview_id = if let Some(preview) = media.and_then(|m| m.preview.as_ref()) {
                    remember_ref(refs, preview)
                } else {
                    String::new()
                };
                let kind = match media.map(|m| m.kind) {
                    Some(MediaType::Image) => "image",
                    Some(MediaType::Video) => "video",
                    Some(MediaType::Audio) => "audio",
                    Some(MediaType::Voice) => "voice",
                    _ if file.content_type.starts_with("image/") => "image",
                    _ if file.content_type.starts_with("video/") => "video",
                    _ if file.content_type.starts_with("audio/") => "audio",
                    _ => "file",
                };
                out.push(ChatAttachment {
                    kind: kind.into(),
                    file_id,
                    preview_id,
                    name: file.name.clone(),
                    subtitle: file.content_type.clone(),
                    size: file.size,
                    width: media.and_then(|m| m.width).unwrap_or(0) as i32,
                    height: media.and_then(|m| m.height).unwrap_or(0) as i32,
                    duration_ms: media.and_then(|m| m.duration_ms).unwrap_or(0),
                    placeholder: media
                        .and_then(|m| m.placeholder.as_ref())
                        .map(|b| b.0.clone())
                        .unwrap_or_default(),
                });
            }
            ShareableType::Contact => {
                if let Some(contact) = item.contact.as_ref() {
                    let addr = contact.address.to_string();
                    out.push(ChatAttachment {
                        kind: "contact".into(),
                        file_id: String::new(),
                        preview_id: String::new(),
                        name: contact.display_name.clone().unwrap_or_else(|| addr.clone()),
                        subtitle: addr,
                        size: 0,
                        width: 0,
                        height: 0,
                        duration_ms: 0,
                        placeholder: Vec::new(),
                    });
                }
            }
            ShareableType::Link => {
                if let Some(link) = item.link.as_ref() {
                    let target = link.hotlink.to_string();
                    out.push(ChatAttachment {
                        kind: "link".into(),
                        file_id: String::new(),
                        preview_id: String::new(),
                        name: link.title.clone().unwrap_or_else(|| target.clone()),
                        subtitle: target,
                        size: 0,
                        width: 0,
                        height: 0,
                        duration_ms: 0,
                        placeholder: Vec::new(),
                    });
                }
            }
            ShareableType::Unknown => {}
        }
    }
    out
}

fn format_call(call: &ChatCall) -> String {
    let media = if call.media.contains(&P2pMediaType::Screen) {
        "Screen share"
    } else if call.media.contains(&P2pMediaType::Video) {
        "Video call"
    } else {
        "Voice call"
    };
    let status = match call.outcome.unwrap_or(P2pCallOutcome::Unknown) {
        P2pCallOutcome::Answered => {
            let secs = (call.duration / 1000).max(0);
            if secs >= 60 {
                format!("{}m {}s", secs / 60, secs % 60)
            } else {
                format!("{secs}s")
            }
        }
        P2pCallOutcome::Missed => "Missed".into(),
        P2pCallOutcome::Declined => "Declined".into(),
        P2pCallOutcome::Cancelled => "Cancelled".into(),
        P2pCallOutcome::Failed => "Failed".into(),
        P2pCallOutcome::Unknown => "Ended".into(),
    };
    format!("{media} · {status}")
}

fn map_message(
    row: ChatMessageView,
    me: Option<&PeerAddress>,
    refs: &Mutex<HashMap<String, FileReference>>,
) -> Option<ChatMessage> {
    if row.deleted || row.removed {
        return None;
    }
    let message = row.message?;
    if matches!(
        message.kind,
        ChatMessageType::Edit
            | ChatMessageType::Delete
            | ChatMessageType::Reaction
            | ChatMessageType::Read
            | ChatMessageType::Rekey
    ) {
        return None;
    }
    let mut reactions: Vec<ReactionCount> = row
        .reactions
        .into_iter()
        .filter(|(_, count)| *count > 0)
        .map(|(emoji, count)| ReactionCount { emoji, count })
        .collect();
    reactions.sort_by(|a, b| b.count.cmp(&a.count).then_with(|| a.emoji.cmp(&b.emoji)));

    if row.withheld {
        return Some(ChatMessage {
            id: message.message_uuid.to_string(),
            author: message.author.to_string(),
            text: "[Message withheld by server]".into(),
            body: Vec::new(),
            attachments: Vec::new(),
            forward_author: String::new(),
            forward_chat: String::new(),
            call_summary: String::new(),
            mine: me == Some(&message.author),
            time: message.time,
            edited: row.edit.is_some(),
            pinned: row.pinned,
            reply_to: message.reply_to_uuid.map(|u| u.to_string()),
            reactions,
        });
    }

    let mut forward_author = String::new();
    let mut forward_chat = String::new();
    let mut call_summary = String::new();
    let mut body = Vec::new();
    let mut attachments = Vec::new();
    let mut text = String::new();

    if let Some(content) = row.content.as_ref() {
        if let Some(call) = content.call.as_ref() {
            call_summary = format_call(call);
        }
        attachments.extend(map_shareables(&content.items, refs));
        if content.text.is_some() {
            body = flatten_markup(content.body(Some(&message.author)));
            text = content.plain_text().unwrap_or_default();
        }
        if let Some(fwd) = content.forward.as_ref() {
            forward_author = fwd
                .original
                .as_ref()
                .map(|m| m.author.to_string())
                .unwrap_or_default();
            forward_chat = fwd.chat.clone().unwrap_or_default();
            if let Some(fwd_content) = fwd.content.as_ref() {
                attachments.extend(map_shareables(&fwd_content.items, refs));
                if body.is_empty() && fwd_content.text.is_some() {
                    let orig_author = fwd.original.as_ref().map(|m| &m.author);
                    body = flatten_markup(fwd_content.body(orig_author));
                    text = fwd_content.plain_text().unwrap_or_default();
                }
            }
        }
    }

    if text.is_empty() && body.is_empty() && attachments.is_empty() && call_summary.is_empty() {
        if message.kind == ChatMessageType::Join {
            return None;
        }
        text = "[Unsupported message content]".into();
    }

    Some(ChatMessage {
        id: message.message_uuid.to_string(),
        author: message.author.to_string(),
        text,
        body,
        attachments,
        forward_author,
        forward_chat,
        call_summary,
        mine: me == Some(&message.author),
        time: message.time,
        edited: row.edit.is_some(),
        pinned: row.pinned,
        reply_to: message.reply_to_uuid.map(|u| u.to_string()),
        reactions,
    })
}

fn map_post(row: BoardItemView, refs: &Mutex<HashMap<String, FileReference>>) -> BoardPost {
    let title = row
        .content
        .as_ref()
        .and_then(|c| c.title.clone())
        .unwrap_or_default();
    let body_nodes = row
        .content
        .as_ref()
        .map(|c| flatten_markup(c.body(Some(&row.item.author))))
        .unwrap_or_default();
    let attachments = row
        .content
        .as_ref()
        .map(|c| map_shareables(&c.items, refs))
        .unwrap_or_default();
    let text = row
        .content
        .as_ref()
        .and_then(|c| c.plain_text())
        .unwrap_or_default();
    BoardPost {
        id: row.item.item_uuid.to_string(),
        board: row.item.board.to_string(),
        author: row.item.author.to_string(),
        title,
        text,
        body_nodes,
        attachments,
        score: row.score,
        comments: row.comments,
        depth: row.depth,
        parent_id: row.item.parent_uuid.map(|u| u.to_string()),
        time: row.item.time,
        pinned: row.pinned,
        locked: row.locked,
    }
}

fn preview_portable(file: &PortableFile, status: &str, verified: bool) -> CoreResult<PortablePreview> {
    Ok(match file {
        PortableFile::Mail(f) => {
            let m = f.decode_message()?;
            let body = m
                .content_as::<MailContent>()
                .ok()
                .and_then(|c| markup_plain_text(c.text.as_deref(), TextFormat::Rich))
                .unwrap_or_default();
            PortablePreview {
                kind: "mail".into(),
                verified,
                status: status.into(),
                title: m.subject.unwrap_or_else(|| "(no subject)".into()),
                summary: format!("From {} · To {}", m.from, f.recipient),
                body,
            }
        }
        PortableFile::Chat(f) => {
            let lines: Vec<String> = f
                .messages
                .iter()
                .filter_map(ChatFile::content_of)
                .filter_map(|c| c.plain_text())
                .filter(|s| !s.is_empty())
                .collect();
            PortablePreview {
                kind: "chat".into(),
                verified,
                status: status.into(),
                title: f.chat.clone(),
                summary: format!("{} messages", f.messages.len()),
                body: lines.join("\n"),
            }
        }
        PortableFile::Post(f) => {
            let sections: Vec<String> = f
                .items
                .iter()
                .filter_map(PostFile::content_of)
                .map(|c| {
                    let plain = c.plain_text();
                    match (c.title, plain) {
                        (Some(t), Some(b)) if !t.is_empty() && !b.is_empty() => format!("{t}\n{b}"),
                        (Some(t), _) if !t.is_empty() => t,
                        (_, Some(b)) => b,
                        _ => String::new(),
                    }
                })
                .filter(|s| !s.is_empty())
                .collect();
            PortablePreview {
                kind: "post".into(),
                verified,
                status: status.into(),
                title: f.board.to_string(),
                summary: format!("{} items", f.items.len()),
                body: sections.join("\n\n"),
            }
        }
    })
}

fn parse_transports(transport: &str) -> Vec<TransportType> {
    match transport.trim().to_ascii_lowercase().as_str() {
        "tcp" => vec![TransportType::Tcp],
        "ws" | "websocket" => vec![TransportType::WebSocket],
        "http" | "https" => vec![TransportType::Http],
        "h3" | "http3" | "quic" => vec![TransportType::Http3],
        _ => SocialboxClient::preference_starting_with(TransportType::Tcp),
    }
}

fn timeout_duration(timeout_secs: u32) -> Duration {
    let secs = if timeout_secs == 0 { 30 } else { timeout_secs.clamp(5, 120) };
    Duration::from_secs(secs as u64)
}

fn parse_document(kind: &str) -> CoreResult<Document> {
    match kind.trim().to_ascii_lowercase().as_str() {
        "terms" | "terms_of_service" | "tos" => Ok(Document::TermsOfService),
        "privacy" | "privacy_policy" => Ok(Document::PrivacyPolicy),
        "guidelines" | "community_guidelines" => Ok(Document::CommunityGuidelines),
        _ => Err(err("Unknown server document type.")),
    }
}

fn build_resolver(directory: &str, dns_server: &str, dns_mocks: &str) -> CoreResult<Arc<ServerResolver>> {
    let pins: Arc<dyn HostKeyStore> = if directory.is_empty() {
        Arc::new(MemoryHostKeyStore::default())
    } else {
        let dir = PathBuf::from(directory);
        std::fs::create_dir_all(&dir)?;
        Arc::new(FileHostKeyStore::open(dir.join("pins.json"))?)
    };
    let custom_dns = dns_server.trim();
    let dns: Option<Arc<dyn DnsResolver>> = if !custom_dns.is_empty() {
        let resolver = SystemDnsResolver::new(Some(custom_dns))
            .map_err(|e| err(format!("Invalid custom DNS server '{custom_dns}': {e}")))?;
        Some(Arc::new(resolver) as Arc<dyn DnsResolver>)
    } else {
        SystemDnsResolver::new(None)
            .or_else(|_| SystemDnsResolver::new(Some("1.1.1.1")))
            .ok()
            .map(|r| Arc::new(r) as Arc<dyn DnsResolver>)
    };
    let resolver = ServerResolver::new(dns, pins);
    let mocks_path = if !dns_mocks.trim().is_empty() {
        Some(dns_mocks.trim().to_owned())
    } else {
        std::env::var("SOCIALBOX_DNS_MOCKS")
            .ok()
            .filter(|v| !v.trim().is_empty())
    };
    if let Some(path) = mocks_path {
        resolver.load_mocks(Path::new(&path))?;
    }
    Ok(Arc::new(resolver))
}

fn history_directory(directory: &str, address: &PeerAddress) -> PathBuf {
    let folder = hex(&rsocialbox::crypto::hash(address.to_string().as_bytes()));
    Path::new(directory).join("history").join(folder)
}

/// Takes the account for this client. Only one can write its history, and a second one would renew its session away.
async fn lock_account(directory: &str, address: &PeerAddress) -> CoreResult<File> {
    let history = history_directory(directory, address);
    std::fs::create_dir_all(&history)?;
    let file = OpenOptions::new()
        .create(true)
        .truncate(false)
        .write(true)
        .open(history.join("account.lock"))?;
    let started = Instant::now();
    loop {
        match file.try_lock() {
            Ok(()) => return Ok(file),
            Err(TryLockError::Error(error)) => return Err(error.into()),
            Err(TryLockError::WouldBlock) if started.elapsed() < LOCK_WAIT => {
                tokio::time::sleep(Duration::from_millis(100)).await;
            }
            Err(TryLockError::WouldBlock) => {
                return Err(err("This account is already open in another window."));
            }
        }
    }
}

fn register_notification_commands(client: &SocialboxClient) {
    let notifications = client.notifications();
    client.chats().register_commands(&notifications);
    client.boards().register_commands(&notifications);
}

fn map_notification_item(
    entry: &NotificationEntry,
    answered: Option<String>,
) -> NotificationItem {
    let content = entry.content.as_ref();
    let link_str = content
        .and_then(|c| c.link.as_ref())
        .map(ToString::to_string)
        .unwrap_or_default();
    let target_chat = content
        .and_then(|c| c.link.as_ref())
        .and_then(|l| match l.target() {
            Address::Space(space) if space.kind() == SpaceType::Chat => Some(space.to_string()),
            _ => None,
        })
        .unwrap_or_default();
    let actions = content
        .map(|c| {
            c.actions
                .iter()
                .map(|a| {
                    let style = match a.style {
                        NotificationActionStyle::Primary => "primary",
                        NotificationActionStyle::Danger => "danger",
                        NotificationActionStyle::Default => "default",
                    };
                    let kind = match a.kind {
                        NotificationActionType::Open => "open",
                        NotificationActionType::Client => "client",
                        NotificationActionType::Respond => "respond",
                        NotificationActionType::Unknown => "unknown",
                    };
                    let label = a.label.clone().unwrap_or_else(|| match a.id.as_str() {
                        "open" => "Open".into(),
                        "accept" => "Accept".into(),
                        "decline" => "Decline".into(),
                        other => other.to_owned(),
                    });
                    NotificationActionItem {
                        id: a.id.clone(),
                        label,
                        style: style.into(),
                        kind: kind.into(),
                        command: a.command.clone().unwrap_or_default(),
                    }
                })
                .collect()
        })
        .unwrap_or_default();

    NotificationItem {
        id: entry.entry.item.item_uuid.to_string(),
        message_id: entry.id(),
        thread_id: entry
            .thread_uuid()
            .map(|u| u.to_string())
            .unwrap_or_default(),
        sender: entry.sender().to_string(),
        category: content.map(|c| c.category.clone()).unwrap_or_default(),
        title: content
            .and_then(|c| c.title.clone())
            .unwrap_or_default(),
        text: content
            .and_then(|c| c.plain_text())
            .or_else(|| content.and_then(|c| c.text.clone()))
            .unwrap_or_default(),
        link: link_str,
        target_chat,
        participants: entry
            .participants()
            .iter()
            .map(ToString::to_string)
            .collect(),
        count: content.map_or(1, |c| c.count),
        time: entry.time(),
        read: entry.read,
        verified: entry.is_verified(),
        is_alert: entry.is_alert(),
        unsubscribable: content.is_some_and(|c| c.unsubscribable),
        answered_action: answered.unwrap_or_default(),
        actions,
    }
}

async fn attach(client: SocialboxClient, directory: &str, lock: File) -> CoreResult<Arc<Account>> {
    let address = client.address().ok_or_else(|| err("Account required"))?;
    let history = client
        .open_history(&history_directory(directory, address))
        .await?;
    register_notification_commands(&client);
    Ok(Arc::new(Account {
        inner: AccountInner {
            keeper: Arc::new(Keeper::start(client.clone(), history, lock)),
            client,
            file_refs: Arc::new(Mutex::new(HashMap::new())),
            pending_links: Arc::new(Mutex::new(HashMap::new())),
            active_transfers: Arc::default(),
        },
    }))
}

/// [`attach`] for a session that was just opened and is saved nowhere, so it is ended when that fails.
async fn attach_new(
    client: SocialboxClient,
    directory: &str,
    lock: File,
) -> CoreResult<Arc<Account>> {
    let result = attach(client.clone(), directory, lock).await;
    if result.is_err() {
        close_history(&client).await;
        let _ = client.close_session().await;
    }
    result
}

async fn close_history(client: &SocialboxClient) {
    if let Some(history) = client.history() {
        let _ = history.close().await;
    }
}

#[derive(Debug, Clone, Default, uniffi::Record)]
pub struct ConnectionPrefs {
    pub transport: String,
    pub timeout_secs: u32,
    pub proxy_remote: bool,
    pub dns_server: String,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct ServerProbeInfo {
    pub domain: String,
    pub protocol: String,
    pub host_title: String,
    pub host_description: String,
    pub transports: Vec<String>,
    pub capabilities: Vec<String>,
    pub registration_open: bool,
    pub registration_invitation: bool,
    pub account_exists: bool,
    pub first_contact: bool,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct HostKeyChangeInfo {
    pub domain: String,
    pub pinned_count: u32,
    pub published_count: u32,
    pub expired: bool,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct ServerDetails {
    pub domain: String,
    pub protocol: String,
    pub active_transport: String,
    pub connected: bool,
    pub transports: Vec<String>,
    pub capabilities: Vec<String>,
    pub allowed_methods_count: u32,
    pub erase_at: Option<i64>,
    pub session_lifetime_secs: i64,
    pub host_key_changes: Vec<HostKeyChangeInfo>,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct ServerDoc {
    pub kind: String,
    pub title: String,
    pub content_type: String,
    pub content: String,
    pub updated: i64,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct StorageUsage {
    pub scope: String,
    pub bytes: i64,
    pub bytes_limit: i64,
    pub items: i64,
    pub items_limit: i64,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum QuestionKind {
    /// The account's password.
    Password,
    /// A password for the account, which its server requires.
    NewPassword,
    /// A one-time code from the user's authenticator app.
    Code,
    /// A server registration invitation code.
    Invitation,
    /// Accepting a server document (terms, privacy policy, community guidelines).
    Document,
    /// A profile field requested during registration.
    ProfileField,
    /// Any other text verification challenge.
    Text,
}

/// What a server asks the user before it lets a session in.
#[derive(Debug, Clone, uniffi::Record)]
pub struct ServerQuestion {
    pub kind: QuestionKind,
    /// Whether the last answer was refused.
    pub refused: bool,
    /// Whether the server allows skipping this challenge.
    pub optional: bool,
    /// Short label for the requested input or document.
    pub label: String,
    /// Extra detail or URL provided by the server.
    pub detail: String,
}

#[uniffi::export(with_foreign)]
#[async_trait::async_trait]
pub trait Questions: Send + Sync {
    /// The user's answer, or `None` when they cancel or skip an optional challenge.
    async fn answer(&self, question: ServerQuestion) -> Option<String>;
}

struct SessionChallenges {
    display_name: String,
    questions: Arc<dyn Questions>,
    refused: Mutex<Option<SessionFlag>>,
}

impl SessionChallenges {
    fn new(address: &PeerAddress, questions: Arc<dyn Questions>) -> Arc<Self> {
        Arc::new(Self {
            display_name: address.username().to_owned(),
            questions,
            refused: Mutex::new(None),
        })
    }
}

fn describe_challenge(challenge: &Challenge) -> Option<(QuestionKind, String, String)> {
    let url = challenge
        .input
        .as_ref()
        .and_then(|i| i.url.clone())
        .unwrap_or_default();
    match challenge.flag {
        SessionFlag::VerPassword => Some((QuestionKind::Password, "Account password".into(), String::new())),
        SessionFlag::SetPassword => Some((QuestionKind::NewPassword, "Choose an account password".into(), String::new())),
        SessionFlag::VerOtp => Some((QuestionKind::Code, "One-time code".into(), String::new())),
        SessionFlag::VerInvitation => Some((QuestionKind::Invitation, "Invitation code".into(), String::new())),
        SessionFlag::VerPrivacyPolicy => Some((QuestionKind::Document, "Privacy policy".into(), "privacy".into())),
        SessionFlag::VerTermsOfService => Some((QuestionKind::Document, "Terms of service".into(), "terms".into())),
        SessionFlag::VerCommunityGuidelines => Some((QuestionKind::Document, "Community guidelines".into(), "guidelines".into())),
        SessionFlag::SetDisplayName => Some((QuestionKind::ProfileField, "Display name".into(), String::new())),
        SessionFlag::SetFirstName => Some((QuestionKind::ProfileField, "First name".into(), String::new())),
        SessionFlag::SetMiddleName => Some((QuestionKind::ProfileField, "Middle name".into(), String::new())),
        SessionFlag::SetLastName => Some((QuestionKind::ProfileField, "Last name".into(), String::new())),
        SessionFlag::SetEmail => Some((QuestionKind::ProfileField, "Email address".into(), String::new())),
        SessionFlag::SetPhone => Some((QuestionKind::ProfileField, "Phone number".into(), String::new())),
        SessionFlag::SetBirthday => Some((QuestionKind::ProfileField, "Birthday".into(), String::new())),
        SessionFlag::SetUrl => Some((QuestionKind::ProfileField, "Website URL".into(), String::new())),
        SessionFlag::VerEmail => Some((QuestionKind::Text, "Email verification code".into(), url)),
        SessionFlag::VerSms => Some((QuestionKind::Text, "SMS verification code".into(), url)),
        SessionFlag::VerPhoneCall => Some((QuestionKind::Text, "Phone verification code".into(), url)),
        SessionFlag::VerTextCaptcha => Some((QuestionKind::Text, "Verification challenge".into(), url)),
        SessionFlag::VerExternalUrl => Some((QuestionKind::Text, "External verification".into(), url)),
        _ => None,
    }
}

impl ChallengeHandler for SessionChallenges {
    fn answer<'a>(&'a self, challenge: &'a Challenge) -> BoxFuture<'a, Option<String>> {
        Box::pin(async move {
            // Keep automatic display_name fallback only if optional and no interactive answer is provided;
            // Proof of work, LogSession and LogImport are handled automatically by rSocialbox.
            if let Some((kind, label, detail)) = describe_challenge(challenge) {
                let refused = *locked(&self.refused) == Some(challenge.flag);
                let reply = self
                    .questions
                    .answer(ServerQuestion {
                        kind,
                        refused,
                        optional: challenge.optional,
                        label,
                        detail,
                    })
                    .await;
                if reply.is_none()
                    && challenge.flag == SessionFlag::SetDisplayName
                    && !challenge.optional
                {
                    return Some(self.display_name.clone());
                }
                return reply;
            }
            let input = challenge.input.as_ref()?;
            match input.kind {
                InputType::None => Some(String::new()),
                InputType::Text => {
                    let field = challenge
                        .parameters
                        .as_ref()
                        .and_then(|p| rsocialbox::encoding::map_get(p, "field"))
                        .and_then(|f| f.as_str());
                    if field == Some("display_name") {
                        Some(self.display_name.clone())
                    } else {
                        let refused = *locked(&self.refused) == Some(challenge.flag);
                        self.questions
                            .answer(ServerQuestion {
                                kind: QuestionKind::Text,
                                refused,
                                optional: challenge.optional,
                                label: field.unwrap_or("Server verification").to_owned(),
                                detail: input.url.clone().unwrap_or_default(),
                            })
                            .await
                    }
                }
                _ => None,
            }
        })
    }

    fn on_result(&self, challenge: &Challenge, accepted: bool) {
        *locked(&self.refused) = (!accepted).then_some(challenge.flag);
    }
}

/// The key that seals the session saved in `directory`, from the system keychain. `None` when there is none and
/// `create` is off. Fails when the keychain can't be used. Android keeps this key itself.
#[uniffi::export]
pub fn device_key(directory: String, create: bool) -> CoreResult<Option<String>> {
    #[cfg(target_os = "android")]
    {
        let _ = (directory, create);
        Err(err("The system keychain is not available."))
    }
    #[cfg(not(target_os = "android"))]
    {
        let failed = |e: keyring::Error| err(format!("The system keychain is not available: {e}"));
        let entry = keyring::Entry::new("SocialApp", &format!("device-key:{directory}")).map_err(failed)?;
        match entry.get_password() {
            Ok(key) => Ok(Some(key)),
            Err(keyring::Error::NoEntry) if create => {
                let key: String = rsocialbox::crypto::random_bytes(32)
                    .iter()
                    .map(|b| format!("{b:02x}"))
                    .collect();
                entry.set_password(&key).map_err(failed)?;
                Ok(Some(key))
            }
            Err(keyring::Error::NoEntry) => Ok(None),
            Err(e) => Err(failed(e)),
        }
    }
}

/// The system's file dialog, for a file to open or, with a `save_as` name, to save. `None` when it is cancelled.
/// `window` is the handle of the window it belongs to, or 0. Only on Windows, where Java's own dialog is the old one.
#[uniffi::export]
pub fn choose_file(title: String, save_as: Option<String>, window: i64) -> CoreResult<Option<String>> {
    #[cfg(not(windows))]
    {
        let _ = (title, save_as, window);
        Err(err("There is no file dialog here."))
    }
    #[cfg(windows)]
    {
        let mut dialog = rfd::FileDialog::new().set_title(title);
        if let Some(owner) = std::num::NonZeroIsize::new(window as isize) {
            dialog = dialog.set_parent(&Owner(owner));
        }
        let path = match save_as {
            Some(name) => {
                if let Some(extension) = Path::new(&name)
                    .extension()
                    .and_then(|e| e.to_str())
                    .filter(|e| !e.is_empty())
                {
                    dialog = dialog.add_filter(format!("{extension} file"), &[extension]);
                }
                dialog.add_filter("All files", &["*"]).set_file_name(name).save_file()
            }
            None => dialog.pick_file(),
        };
        Ok(path.map(|p| p.to_string_lossy().into_owned()))
    }
}

#[cfg(windows)]
struct Owner(std::num::NonZeroIsize);

#[cfg(windows)]
impl raw_window_handle::HasWindowHandle for Owner {
    fn window_handle(&self) -> Result<raw_window_handle::WindowHandle<'_>, raw_window_handle::HandleError> {
        let handle = raw_window_handle::Win32WindowHandle::new(self.0);
        // SAFETY: the app's window stays open while its dialog blocks it
        Ok(unsafe { raw_window_handle::WindowHandle::borrow_raw(handle.into()) })
    }
}

#[cfg(windows)]
impl raw_window_handle::HasDisplayHandle for Owner {
    fn display_handle(&self) -> Result<raw_window_handle::DisplayHandle<'_>, raw_window_handle::HandleError> {
        Ok(raw_window_handle::DisplayHandle::windows())
    }
}

#[uniffi::export]
pub fn delete_device_key(directory: String) -> CoreResult<()> {
    #[cfg(target_os = "android")]
    {
        let _ = directory;
        Ok(())
    }
    #[cfg(not(target_os = "android"))]
    {
        let failed = |e: keyring::Error| err(format!("The system keychain is not available: {e}"));
        let entry = keyring::Entry::new("SocialApp", &format!("device-key:{directory}")).map_err(failed)?;
        match entry.delete_credential() {
            Ok(()) | Err(keyring::Error::NoEntry) => Ok(()),
            Err(e) => Err(failed(e)),
        }
    }
}

/// Reads the account address from an identity file so its isolated storage directory can be selected before connecting.
#[uniffi::export]
pub fn peek_identity_address(key: Vec<u8>, password: String) -> CoreResult<String> {
    let identity =
        IdentityFile::from_bytes(&key, (!password.is_empty()).then_some(password.as_str()))
            .map_err(|e| match e {
                rsocialbox::Error::Cryptography(_) if password.is_empty() => {
                    err("This key file is locked. Enter its passphrase.")
                }
                rsocialbox::Error::Cryptography(_) => {
                    err("This passphrase doesn’t open the key file. Use the one the file was saved with.")
                }
                _ => err("This is not an account key file, or it is damaged."),
            })?;
    Ok(identity.address.to_string())
}

/// An identity file sealed under a passphrase, or open when it is empty.
#[uniffi::export]
pub fn seal_identity(key: Vec<u8>, password: String) -> CoreResult<Vec<u8>> {
    let identity = IdentityFile::from_bytes(&key, None)?;
    Ok(identity.export((!password.is_empty()).then_some(password.as_str()))?)
}

#[uniffi::export]
pub async fn probe_server(
    address: String,
    directory: String,
    dns_mocks: String,
    prefs: ConnectionPrefs,
) -> CoreResult<ServerProbeInfo> {
    on_rt(async move {
        let trimmed = address.trim();
        let addr = if trimmed.contains('@') {
            PeerAddress::parse(trimmed)?
        } else {
            PeerAddress::host(trimmed)?
        };
        let resolver = build_resolver(&directory, &prefs.dns_server, &dns_mocks)?;
        let probe = SocialboxClient::builder()
            .resolver(resolver)
            .client("SocialApp", env!("CARGO_PKG_VERSION"))
            .transports(parse_transports(&prefs.transport))
            .timeout(timeout_duration(prefs.timeout_secs))
            .proxy_remote(prefs.proxy_remote)
            .probe(&addr)
            .await?;
        let host_title = probe
            .host
            .as_ref()
            .and_then(|h| h.display_name().map(str::to_owned))
            .unwrap_or_default();
        let host_description = probe
            .host
            .as_ref()
            .and_then(|h| {
                h.information
                    .iter()
                    .find(|f| f.name == rsocialbox::objects::InformationFieldName::Biography)
                    .map(|f| f.value.clone())
            })
            .unwrap_or_default();
        Ok(ServerProbeInfo {
            domain: probe.server.domain,
            protocol: probe.server.protocol,
            host_title,
            host_description,
            transports: probe.server.transports,
            capabilities: probe.server.capabilities,
            registration_open: probe.registration_open,
            registration_invitation: probe.registration_invitation,
            account_exists: !addr.is_host() && probe.peer.is_some(),
            first_contact: probe.first_contact,
        })
    })
    .await
}

#[uniffi::export]
pub async fn sign_in(
    key: Vec<u8>,
    password: String,
    directory: String,
    dns_mocks: String,
    prefs: ConnectionPrefs,
    questions: Arc<dyn Questions>,
) -> CoreResult<Arc<Account>> {
    on_rt(async move {
        let file_key = (!password.is_empty()).then(|| rsocialbox::files::FileKey::Password(password.clone()));
        let auth = rsocialbox::files::AuthKey::from_bytes_with(&key, file_key.as_ref()).map_err(|e| match e {
            rsocialbox::Error::Cryptography(_) if password.is_empty() => {
                err("This key file is locked. Enter its passphrase.")
            }
            rsocialbox::Error::Cryptography(_) => {
                err("This passphrase doesn’t open the key file. Use the one the file was saved with.")
            }
            _ => err("This is not an account, bot or host key file, or it is damaged."),
        })?;
        let address = auth.address().clone();
        let lock = lock_account(&directory, &address).await?;
        let challenges = SessionChallenges::new(&address, questions);
        let resolver = build_resolver(&directory, &prefs.dns_server, &dns_mocks)?;
        let base_builder = SocialboxClient::builder()
            .resolver(resolver)
            .client("SocialApp", env!("CARGO_PKG_VERSION"))
            .transports(parse_transports(&prefs.transport))
            .timeout(timeout_duration(prefs.timeout_secs))
            .proxy_remote(prefs.proxy_remote)
            .challenge_handler(challenges);
        let builder = match auth {
            rsocialbox::files::AuthKey::Account(identity) => base_builder.identity(*identity),
            rsocialbox::files::AuthKey::Bot(bot_key) => base_builder.bot(*bot_key)?,
            rsocialbox::files::AuthKey::Host(host_key) => {
                let dom = host_key.address.domain().to_owned();
                base_builder.host(&dom, host_key.host_key)?
            }
        };
        let client = builder.connect().await?;
        if !client.session_info().is_some_and(|s| s.authenticated) {
            let _ = client.close_session().await;
            client.close();
            return Err(err("Authentication did not complete."));
        }
        attach_new(client, &directory, lock).await
    })
    .await
}

#[uniffi::export]
pub async fn prepare_registration(
    address: String,
    directory: String,
    dns_mocks: String,
    prefs: ConnectionPrefs,
) -> CoreResult<Registration> {
    on_rt(async move {
        let address = PeerAddress::parse(&address)?;
        let resolver = build_resolver(&directory, &prefs.dns_server, &dns_mocks)?;
        let probe = SocialboxClient::builder()
            .resolver(resolver)
            .client("SocialApp", env!("CARGO_PKG_VERSION"))
            .transports(parse_transports(&prefs.transport))
            .timeout(timeout_duration(prefs.timeout_secs))
            .proxy_remote(prefs.proxy_remote)
            .probe(&address)
            .await?;
        if probe.peer.is_some() || (!probe.registration_open && !probe.registration_invitation) {
            return Err(err("Registration is unavailable for this address."));
        }
        let identity = IdentityFile::generate(address);
        Ok(Registration {
            key: identity.export(None)?,
            recovery: RecoveryCode::generate().to_string(),
        })
    })
    .await
}

#[uniffi::export]
pub async fn complete_registration(
    key: Vec<u8>,
    recovery: String,
    directory: String,
    dns_mocks: String,
    prefs: ConnectionPrefs,
    questions: Arc<dyn Questions>,
) -> CoreResult<Arc<Account>> {
    on_rt(async move {
        let identity = IdentityFile::from_bytes(&key, None)?;
        let lock = lock_account(&directory, &identity.address).await?;
        let challenges = SessionChallenges::new(&identity.address, questions);
        let recovery_key = RecoveryCode::parse(&recovery)?.public_key();
        let resolver = build_resolver(&directory, &prefs.dns_server, &dns_mocks)?;
        let client = SocialboxClient::builder()
            .resolver(resolver)
            .client("SocialApp", env!("CARGO_PKG_VERSION"))
            .transports(parse_transports(&prefs.transport))
            .timeout(timeout_duration(prefs.timeout_secs))
            .proxy_remote(prefs.proxy_remote)
            .identity(identity)
            .recovery_key(recovery_key)
            .challenge_handler(challenges)
            .connect()
            .await?;
        if !client.session_info().is_some_and(|s| s.authenticated) {
            let _ = client.close_session().await;
            client.close();
            return Err(err("Registration did not complete."));
        }
        attach_new(client, &directory, lock).await
    })
    .await
}

#[uniffi::export]
pub async fn resume_session(
    bytes: Vec<u8>,
    password: String,
    directory: String,
    dns_mocks: String,
    prefs: ConnectionPrefs,
) -> CoreResult<Arc<Account>> {
    on_rt(async move {
        if password.is_empty() {
            return Err(err("Enter the device passphrase."));
        }
        let file = SessionFile::from_bytes(&bytes, Some(&password))
            .map_err(|_| err("Check the device passphrase."))?;
        let address = file
            .address
            .clone()
            .ok_or_else(|| err("Account required"))?;
        let lock = lock_account(&directory, &address).await?;
        let resolver = build_resolver(&directory, &prefs.dns_server, &dns_mocks)?;
        let client = SocialboxClient::restore(file, Some(resolver)).await?;
        client.set_proxy_remote(prefs.proxy_remote);
        let result = attach(client.clone(), &directory, lock).await;
        if result.is_err() {
            // the session is still saved on this device, so it stays open on the server for the next try
            close_history(&client).await;
            client.close();
        }
        result
    })
    .await
}

async fn attach_existing_history(client: SocialboxClient, lock: File) -> CoreResult<Arc<Account>> {
    let history = client
        .history()
        .ok_or_else(|| err("Local history is not open for this account."))?;
    register_notification_commands(&client);
    Ok(Arc::new(Account {
        inner: AccountInner {
            keeper: Arc::new(Keeper::start(client.clone(), history, lock)),
            client,
            file_refs: Arc::new(Mutex::new(HashMap::new())),
            pending_links: Arc::new(Mutex::new(HashMap::new())),
            active_transfers: Arc::default(),
        },
    }))
}

#[uniffi::export]
pub async fn open_offline_session(
    bytes: Vec<u8>,
    password: String,
    directory: String,
    dns_mocks: String,
    prefs: ConnectionPrefs,
) -> CoreResult<Arc<Account>> {
    on_rt(async move {
        if password.is_empty() {
            return Err(err("Enter the device passphrase."));
        }
        let file = SessionFile::from_bytes(&bytes, Some(&password))
            .map_err(|_| err("Check the device passphrase."))?;
        let address = file
            .address
            .clone()
            .ok_or_else(|| err("Account required"))?;
        let lock = lock_account(&directory, &address).await?;
        let resolver = build_resolver(&directory, &prefs.dns_server, &dns_mocks)?;
        let history_dir = history_directory(&directory, &address);
        let client = SocialboxClient::open(file, &history_dir, Some(resolver)).await?;
        client.set_proxy_remote(prefs.proxy_remote);
        attach_existing_history(client, lock).await
    })
    .await
}

#[uniffi::export]
pub async fn open_kept_history(
    key: Vec<u8>,
    password: String,
    directory: String,
    dns_mocks: String,
    prefs: ConnectionPrefs,
) -> CoreResult<Arc<Account>> {
    on_rt(async move {
        let identity =
            IdentityFile::from_bytes(&key, (!password.is_empty()).then_some(password.as_str()))
                .map_err(|_| err("Check the account key file and its passphrase."))?;
        let address = identity.address.clone();
        let lock = lock_account(&directory, &address).await?;
        let resolver = build_resolver(&directory, &prefs.dns_server, &dns_mocks)?;
        let history_dir = history_directory(&directory, &address);
        let client = SocialboxClient::open_kept(identity, &history_dir, Some(resolver)).await?;
        client.set_proxy_remote(prefs.proxy_remote);
        attach_existing_history(client, lock).await
    })
    .await
}

#[uniffi::export]
pub async fn probe_https(
    address: String,
    directory: String,
    dns_mocks: String,
) -> CoreResult<bool> {
    on_rt(async move {
        let address = PeerAddress::parse(&address)?;
        let resolver = build_resolver(&directory, "", &dns_mocks)?;
        let probe = SocialboxClient::builder()
            .resolver(resolver)
            .client("SocialApp", env!("CARGO_PKG_VERSION"))
            .transports(vec![TransportType::Http])
            .probe(&address)
            .await?;
        Ok(probe.peer.is_some() || probe.registration_open)
    })
    .await
}

#[uniffi::export]
pub fn inspect_portable_file(bytes: Vec<u8>, password: String) -> CoreResult<PortablePreview> {
    check_size(bytes.len())?;
    let file = PortableFile::read(&bytes, (!password.is_empty()).then_some(password.as_str()))?;
    let valid = file.check();
    let status = if valid {
        "Offline signatures valid"
    } else {
        "Signature check failed"
    };
    preview_portable(&file, status, valid)
}

#[uniffi::export]
pub async fn start_device_link(
    domain: String,
    directory: String,
    dns_mocks: String,
    prefs: ConnectionPrefs,
) -> CoreResult<Arc<PendingDeviceLink>> {
    on_rt(async move {
        let trimmed = domain.trim();
        if trimmed.is_empty() {
            return Err(err("Enter your server domain."));
        }
        let resolver = build_resolver(&directory, &prefs.dns_server, &dns_mocks)?;
        let link = DeviceLink::new(trimmed, Some(resolver)).await?;
        let code_str = link.code().to_string();
        let safety = link.safety_code();
        Ok(Arc::new(PendingDeviceLink {
            link: Arc::new(tokio::sync::Mutex::new(Some(link))),
            directory,
            dns_mocks,
            prefs,
            code_str,
            safety,
            created_at_ms: now_ms(),
        }))
    })
    .await
}

#[uniffi::export]
impl PendingDeviceLink {
    pub fn code(&self) -> String {
        self.code_str.clone()
    }

    pub fn safety_code(&self) -> String {
        self.safety.clone()
    }

    pub fn created_at(&self) -> i64 {
        self.created_at_ms
    }

    pub async fn cancel(&self) {
        let link = Arc::clone(&self.link);
        let _ = on_rt(async move {
            let mut guard = link.lock().await;
            guard.take();
            Ok(())
        })
        .await;
    }

    pub async fn poll_and_connect(
        &self,
        questions: Arc<dyn Questions>,
    ) -> CoreResult<Option<Arc<Account>>> {
        let link_slot = Arc::clone(&self.link);
        let directory = self.directory.clone();
        let dns_mocks = self.dns_mocks.clone();
        let prefs = self.prefs.clone();
        on_rt(async move {
            let linked = {
                let mut guard = link_slot.lock().await;
                let Some(active) = guard.as_ref() else {
                    return Err(err("Device linking was cancelled."));
                };
                match active.poll().await? {
                    Some(found) => {
                        guard.take();
                        found
                    }
                    None => return Ok(None),
                }
            };
            let address = linked.session.address.clone();
            let lock = lock_account(&directory, &address).await?;
            let resolver = build_resolver(&directory, &prefs.dns_server, &dns_mocks)?;
            let mut builder = SocialboxClient::builder()
                .resolver(resolver)
                .client("SocialApp", env!("CARGO_PKG_VERSION"))
                .timeout(timeout_duration(prefs.timeout_secs))
                .proxy_remote(prefs.proxy_remote)
                .linked(linked);
            let transports = parse_transports(&prefs.transport);
            if !transports.is_empty() {
                builder = builder.transports(transports);
            }
            let client = builder.connect().await?;
            let handler = SessionChallenges::new(&address, questions);
            if let Err(e) = client.complete_challenges(handler.as_ref()).await {
                let _ = client.close_session().await;
                client.close();
                return Err(e.into());
            }
            if !client.session_info().is_some_and(|s| s.authenticated) {
                let _ = client.close_session().await;
                client.close();
                return Err(err("Device linking did not complete authentication."));
            }
            let account = attach_new(client, &directory, lock).await?;
            // Request missing history from existing devices immediately after linking.
            let _ = account.inner.client.chats().sync_direct().await;
            if let Some(history) = account.inner.client.history() {
                let _ = history.check_direct_arrivals().await;
                let _ = history.check_arrivals(true).await;
                let _ = history.complete_handoffs().await;
            }
            let _ = account.inner.client.chats().complete_handoffs().await;
            Ok(Some(account))
        })
        .await
    }
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct DeviceInfo {
    pub fingerprint: String,
    pub added: i64,
    pub current: bool,
}

fn device_fingerprint(key: &rsocialbox::crypto::TypedKey) -> String {
    hex(&rsocialbox::crypto::hash(key.to_string().as_bytes()))
}

#[uniffi::export]
impl Account {
    pub async fn wait_updates(&self, after_seq: u64, timeout_ms: u32) -> CoreResult<Vec<AccountDelta>> {
        let hub = Arc::clone(&self.inner.keeper.hub);
        let wait = Duration::from_millis(u64::from(timeout_ms.clamp(50, 30_000)));
        on_rt(async move { Ok(hub.wait_after(after_seq, wait).await) }).await
    }

    pub async fn sync_status(&self) -> CoreResult<SyncStatus> {
        let client = self.inner.client.clone();
        let hub = Arc::clone(&self.inner.keeper.hub);
        on_rt(async move {
            let connected = client.is_connected();
            let history_unlocked = client.history().is_some_and(|h| h.is_unlocked());
            let pending_outbox = count(client.outbox().len());
            let direct_gap_days = if connected {
                client
                    .chats()
                    .list_arrivals()
                    .await
                    .map(|m| count(m.len()))
                    .unwrap_or(0)
            } else {
                0
            };
            let retained_mail_count = client
                .inbox()
                .list_kept_entries()
                .await
                .map(|entries| count(entries.len()))
                .unwrap_or(0);
            Ok(SyncStatus {
                connected,
                history_unlocked,
                last_synced_ms: hub.last_synced_ms(),
                pending_outbox,
                direct_gap_days,
                retained_mail_count,
            })
        })
        .await
    }

    pub fn pending_outbox(&self) -> Vec<OutboxItem> {
        self.inner
            .client
            .outbox()
            .into_iter()
            .map(|e| OutboxItem {
                id: e.id.to_string(),
                domain: e.domain,
                method: e.method,
                created: e.created,
            })
            .collect()
    }

    pub async fn retry_outbox(&self) -> CoreResult<u32> {
        let client = self.inner.client.clone();
        let hub = Arc::clone(&self.inner.keeper.hub);
        on_rt(async move {
            let sent = client.resend_outbox().await?;
            if sent > 0 {
                hub.publish("outbox", "outbox".into(), sent as i64, false);
            }
            Ok(count(sent))
        })
        .await
    }

    pub async fn reconcile_history(&self) -> CoreResult<u32> {
        let client = self.inner.client.clone();
        let hub = Arc::clone(&self.inner.keeper.hub);
        on_rt(async move {
            let _ = client.chats().answer_handoffs().await;
            let mut total = client.chats().complete_handoffs().await?.len();
            if let Some(history) = client.history() {
                let _ = history.check_direct_arrivals().await;
                let _ = history.check_arrivals(true).await;
                let _ = history.answer_handoffs().await;
                if let Ok(mail_recovered) = history.complete_handoffs().await {
                    total = total.saturating_add(mail_recovered);
                }
            }
            if total > 0 {
                hub.publish("direct", stream::DIRECT.into(), total as i64, false);
                hub.publish("inbox", stream::INBOX.into(), total as i64, false);
            }
            Ok(count(total))
        })
        .await
    }

    pub async fn inspect_link_code(&self, code: String) -> CoreResult<PendingLinkInspection> {
        let inner = self.inner.clone();
        on_rt(async move { inner.inspect_link_code(code).await }).await
    }

    pub async fn approve_link_code(
        &self,
        code: String,
        key: Vec<u8>,
        password: String,
    ) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.approve_link_code(code, key, password).await }).await
    }

    pub fn cancel_link_inspection(&self, code: String) {
        locked(&self.inner.pending_links).remove(code.trim());
    }

    pub async fn export_identity_file(
        &self,
        key: Vec<u8>,
        password: String,
        export_password: String,
    ) -> CoreResult<Vec<u8>> {
        let inner = self.inner.clone();
        on_rt(async move {
            inner
                .export_identity_file(key, password, export_password)
                .await
        })
        .await
    }

    pub async fn replace_recovery_code_with_key(
        &self,
        key: Vec<u8>,
        password: String,
    ) -> CoreResult<String> {
        let inner = self.inner.clone();
        on_rt(async move { inner.replace_recovery_code_with_key(key, password).await }).await
    }

    pub async fn replace_recovery_code_with_old(&self, old_code: String) -> CoreResult<String> {
        let inner = self.inner.clone();
        on_rt(async move { inner.replace_recovery_code_with_old(old_code).await }).await
    }

    pub async fn preview_recovery(&self, code: String) -> CoreResult<RecoveryPreview> {
        let inner = self.inner.clone();
        on_rt(async move { inner.preview_recovery(code).await }).await
    }

    pub async fn recover_same_server(
        &self,
        code: String,
        key: Vec<u8>,
        password: String,
        seal_password: String,
        override_from: Option<i64>,
        revoke_fingerprints: Vec<String>,
        directory: String,
        questions: Arc<dyn Questions>,
    ) -> CoreResult<AccountTransitionResult> {
        let inner = self.inner.clone();
        on_rt(async move {
            inner
                .recover_same_server(
                    code,
                    key,
                    password,
                    seal_password,
                    override_from,
                    revoke_fingerprints,
                    directory,
                    questions,
                )
                .await
        })
        .await
    }

    pub async fn recover_to_new_server(
        &self,
        code: String,
        key: Vec<u8>,
        password: String,
        seal_password: String,
        new_address: String,
        override_from: Option<i64>,
        revoke_fingerprints: Vec<String>,
        directory: String,
        questions: Arc<dyn Questions>,
    ) -> CoreResult<AccountTransitionResult> {
        let inner = self.inner.clone();
        on_rt(async move {
            inner
                .recover_to_new_server(
                    code,
                    key,
                    password,
                    seal_password,
                    new_address,
                    override_from,
                    revoke_fingerprints,
                    directory,
                    questions,
                )
                .await
        })
        .await
    }

    pub async fn move_account(
        &self,
        key: Vec<u8>,
        password: String,
        seal_password: String,
        new_address: String,
        directory: String,
        questions: Arc<dyn Questions>,
    ) -> CoreResult<AccountTransitionResult> {
        let inner = self.inner.clone();
        on_rt(async move {
            inner
                .move_account(
                    key,
                    password,
                    seal_password,
                    new_address,
                    directory,
                    questions,
                )
                .await
        })
        .await
    }

    pub async fn rotate_account_key(
        &self,
        key: Vec<u8>,
        password: String,
        seal_password: String,
        new_account_password: String,
    ) -> CoreResult<Vec<u8>> {
        let inner = self.inner.clone();
        on_rt(async move {
            inner
                .rotate_account_key(key, password, seal_password, new_account_password)
                .await
        })
        .await
    }

    pub async fn rotate_root_secret(&self) -> CoreResult<i64> {
        let inner = self.inner.clone();
        on_rt(async move { inner.rotate_root_secret().await }).await
    }

    pub async fn server_details(&self) -> CoreResult<ServerDetails> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let info = client.get_server_info().await?;
            let allowed_count = client
                .get_allowed_methods()
                .await
                .map(|m| m.values().map(|v| v.len()).sum::<usize>())
                .unwrap_or(0);
            let erase_at = client.erase_status().await.ok().flatten();
            let session_lifetime_secs = client.session_lifetime().await.map(|ms| ms / 1000).unwrap_or(0);
            let resolver = client.resolver();
            let host_key_changes = resolver
                .changed_domains()
                .into_iter()
                .filter_map(|domain| {
                    resolver.host_key_change(&domain).map(|c| HostKeyChangeInfo {
                        domain,
                        pinned_count: count(c.pinned.len()),
                        published_count: count(c.published.len()),
                        expired: c.expired,
                    })
                })
                .collect();
            Ok(ServerDetails {
                domain: info.domain,
                protocol: info.protocol,
                active_transport: format!("{:?}", client.transport_type()),
                connected: client.is_connected(),
                transports: info.transports,
                capabilities: info.capabilities,
                allowed_methods_count: count(allowed_count),
                erase_at,
                session_lifetime_secs,
                host_key_changes,
            })
        })
        .await
    }

    pub async fn server_document(&self, kind: String) -> CoreResult<ServerDoc> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let doc = client.get_document(parse_document(&kind)?).await?;
            Ok(ServerDoc {
                kind: doc.kind,
                title: doc.title,
                content_type: doc.content_type,
                content: doc.content,
                updated: doc.updated,
            })
        })
        .await
    }

    pub async fn accept_server_document(&self, kind: String) -> CoreResult<bool> {
        let client = self.inner.client.clone();
        on_rt(async move { Ok(client.accept_document(parse_document(&kind)?).await?) }).await
    }

    pub async fn set_password(&self, password: String) -> CoreResult<bool> {
        let client = self.inner.client.clone();
        on_rt(async move { Ok(client.set_password(&password).await?) }).await
    }

    pub async fn update_password(&self, current: String, new_password: String) -> CoreResult<bool> {
        let client = self.inner.client.clone();
        on_rt(async move { Ok(client.update_password(&new_password, &current).await?) }).await
    }

    pub async fn delete_password(&self, current: String) -> CoreResult<bool> {
        let client = self.inner.client.clone();
        on_rt(async move {
            Ok(client
                .delete_password((!current.is_empty()).then_some(current.as_str()))
                .await?)
        })
        .await
    }

    pub async fn enable_otp(&self, password: String) -> CoreResult<String> {
        let client = self.inner.client.clone();
        on_rt(async move {
            Ok(client
                .set_otp((!password.is_empty()).then_some(password.as_str()))
                .await?)
        })
        .await
    }

    pub async fn disable_otp(&self, code: String, password: String) -> CoreResult<bool> {
        let client = self.inner.client.clone();
        on_rt(async move {
            Ok(client
                .delete_otp(
                    (!code.is_empty()).then_some(code.as_str()),
                    (!password.is_empty()).then_some(password.as_str()),
                )
                .await?)
        })
        .await
    }

    pub async fn session_lifetime(&self) -> CoreResult<i64> {
        let client = self.inner.client.clone();
        on_rt(async move { Ok(client.session_lifetime().await? / 1000) }).await
    }

    pub async fn set_session_lifetime(&self, seconds: i64) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            Ok(client
                .set_session_lifetime(seconds.max(0).saturating_mul(1000))
                .await?)
        })
        .await
    }

    pub async fn erase_status(&self) -> CoreResult<Option<i64>> {
        let client = self.inner.client.clone();
        on_rt(async move { Ok(client.erase_status().await?) }).await
    }

    pub async fn schedule_erase(&self, password: String, code: String) -> CoreResult<i64> {
        let client = self.inner.client.clone();
        on_rt(async move {
            Ok(client
                .erase_account(
                    (!password.is_empty()).then_some(password.as_str()),
                    (!code.is_empty()).then_some(code.as_str()),
                )
                .await?)
        })
        .await
    }

    pub async fn cancel_erase(&self) -> CoreResult<bool> {
        let client = self.inner.client.clone();
        on_rt(async move { Ok(client.cancel_erase().await?) }).await
    }

    pub async fn storage_usage(&self) -> CoreResult<Vec<StorageUsage>> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let entries = client.get_usage().await?;
            Ok(entries
                .into_iter()
                .map(|u| StorageUsage {
                    scope: u.scope,
                    bytes: u.bytes,
                    bytes_limit: u.bytes_limit,
                    items: u.items,
                    items_limit: u.items_limit,
                })
                .collect())
        })
        .await
    }

    pub async fn accept_host_key_change(&self, domain: String) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let resolver = client.resolver();
            let change = resolver
                .host_key_change(&domain)
                .ok_or_else(|| err("No pending host key change for this domain."))?;
            resolver
                .accept_host_keys(&domain, &change.published)
                .await?;
            Ok(())
        })
        .await
    }

    pub fn set_proxy_remote(&self, enabled: bool) {
        self.inner.client.set_proxy_remote(enabled);
    }

    pub async fn devices(&self) -> CoreResult<Vec<DeviceInfo>> {
        let client = self.inner.client.clone();
        on_rt(async move {
            // Read the verified log so a displayed device and the revocation target
            // use the same signing key even across transport renewals.
            client.invalidate_own_state();
            let state = client.fetch_own_state().await?;
            let current = client.identity_key().ok_or_else(|| err("Sign in again."))?.public_key();
            let mut rows: Vec<_> = state.active_sessions().map(|s| DeviceInfo {
                fingerprint: device_fingerprint(&s.signing_key),
                added: s.added,
                current: &s.signing_key == current,
            }).collect();
            rows.sort_by_key(|s| (!s.current, std::cmp::Reverse(s.added)));
            Ok(rows)
        }).await
    }

    pub async fn revoke_device(
        &self,
        fingerprint: String,
        key: Vec<u8>,
        password: String,
        compromised: bool,
    ) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let identity = IdentityFile::from_bytes(&key, (!password.is_empty()).then_some(password.as_str()))
                .map_err(|_| err("Check the account key file and its passphrase."))?;
            client.invalidate_own_state();
            let state = client.fetch_own_state().await?;
            if client.address() != Some(&identity.address)
                || state.account_key() != Some(identity.account_key.public_key())
            {
                return Err(err("Choose the current account’s identity key."));
            }
            let target = state.active_sessions()
                .find(|s| device_fingerprint(&s.signing_key) == fingerprint)
                .ok_or_else(|| err("This session is no longer active."))?;
            let current = client.identity_key().ok_or_else(|| err("Sign in again."))?;
            if &target.signing_key == current.public_key() {
                return Err(err("Use Sign out on this device."));
            }
            client.revoke_session(&identity, &target.signing_key, compromised).await?;
            Ok(())
        }).await
    }

    pub fn save_session(&self, password: String) -> CoreResult<Vec<u8>> {
        self.inner.save_session(password)
    }

    pub fn session_id(&self) -> String {
        self.inner.session_id()
    }

    pub fn connection_generation(&self) -> i64 {
        self.inner.connection_generation()
    }

    pub fn profile(&self) -> AccountProfile {
        self.inner.profile()
    }

    pub async fn verify_portable_file(&self, bytes: Vec<u8>, password: String) -> CoreResult<PortablePreview> {
        let inner = self.inner.clone();
        on_rt(async move { inner.verify_portable_file(bytes, password).await }).await
    }

    pub async fn refresh_chats(&self) -> CoreResult<Vec<Conversation>> {
        let inner = self.inner.clone();
        on_rt(async move { inner.refresh_chats().await }).await
    }

    pub async fn start_chat(&self, address: String) -> CoreResult<Conversation> {
        let inner = self.inner.clone();
        on_rt(async move { inner.start_chat(address).await }).await
    }

    pub async fn messages(&self, id: String) -> CoreResult<Vec<ChatMessage>> {
        let inner = self.inner.clone();
        on_rt(async move { inner.messages(id).await }).await
    }

    pub async fn download_chat_file(&self, chat_id: String, file_id: String) -> CoreResult<Vec<u8>> {
        let inner = self.inner.clone();
        on_rt(async move { inner.download_chat_file(chat_id, file_id).await }).await
    }

    pub async fn send_text(&self, id: String, text: String, reply_to: String) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.send_text(id, text, reply_to).await }).await
    }

    pub async fn send_chat_file(
        &self,
        id: String,
        name: String,
        content_type: String,
        data: Vec<u8>,
        caption: String,
        reply_to: String,
    ) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move {
            inner
                .send_chat_file(id, name, content_type, data, caption, reply_to, None)
                .await
        })
        .await
    }

    pub async fn send_voice_message(
        &self,
        id: String,
        wave: Vec<u8>,
        reply_to: String,
    ) -> CoreResult<()> {
        let duration = voice_duration_ms(&wave)?;
        let inner = self.inner.clone();
        on_rt(async move {
            inner.send_chat_file(
                id, "voice.wav".into(), "audio/wav".into(), wave, String::new(), reply_to,
                Some(duration),
            ).await
        }).await
    }

    pub async fn edit_message(&self, id: String, message_id: String, text: String) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.edit_message(id, message_id, text).await }).await
    }

    pub async fn delete_message(&self, id: String, message_id: String) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.delete_message(id, message_id).await }).await
    }

    pub async fn react_message(&self, id: String, message_id: String, emoji: String) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.react_message(id, message_id, emoji).await }).await
    }

    pub async fn export_chat(&self, id: String, password: String) -> CoreResult<ChatExport> {
        let inner = self.inner.clone();
        on_rt(async move { inner.export_chat(id, password).await }).await
    }

    pub async fn group_directory(&self, domain: String, query: String, page: i64) -> CoreResult<Vec<SpaceSummary>> {
        let inner = self.inner.clone();
        on_rt(async move { inner.group_directory(domain, query, page).await }).await
    }

    pub async fn join_group(&self, address: String) -> CoreResult<Conversation> {
        let inner = self.inner.clone();
        on_rt(async move { inner.join_group(address).await }).await
    }

    pub async fn leave_group(&self, address: String) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.leave_group(address).await }).await
    }

    pub async fn create_group(&self, name: String, title: String, description: String) -> CoreResult<Conversation> {
        let inner = self.inner.clone();
        on_rt(async move { inner.create_group(name, title, description).await }).await
    }

    pub async fn group_details(&self, address: String) -> CoreResult<SpaceDetails> {
        let inner = self.inner.clone();
        on_rt(async move { inner.group_details(address).await }).await
    }

    pub async fn contacts(&self) -> CoreResult<Vec<ContactItem>> {
        let inner = self.inner.clone();
        on_rt(async move { inner.contacts().await }).await
    }

    pub async fn sync_notifications(&self) -> CoreResult<Vec<NotificationStackItem>> {
        let inner = self.inner.clone();
        on_rt(async move { inner.sync_notifications().await }).await
    }

    pub async fn list_notification_stacks(&self) -> CoreResult<Vec<NotificationStackItem>> {
        let inner = self.inner.clone();
        on_rt(async move { inner.list_notification_stacks().await }).await
    }

    pub async fn unread_notifications(&self) -> CoreResult<u32> {
        let inner = self.inner.clone();
        on_rt(async move { inner.unread_notifications().await }).await
    }

    pub async fn set_notifications_read(&self, ids: Vec<String>, read: bool) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.set_notifications_read(ids, read).await }).await
    }

    pub async fn delete_notifications(&self, ids: Vec<String>) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.delete_notifications(ids).await }).await
    }

    pub async fn set_notification_muted(&self, id: String, muted: bool) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.set_notification_muted(id, muted).await }).await
    }

    pub async fn list_alerts(&self, sync: bool) -> CoreResult<Vec<NotificationItem>> {
        let inner = self.inner.clone();
        on_rt(async move { inner.list_alerts(sync).await }).await
    }

    pub async fn dismiss_alerts(&self, ids: Vec<String>) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.dismiss_alerts(ids).await }).await
    }

    pub async fn mark_chat_read(&self, chat_id: String) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.mark_chat_read(chat_id).await }).await
    }

    pub async fn set_chat_muted(&self, chat_id: String, muted: bool) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.set_chat_muted(chat_id, muted).await }).await
    }

    pub async fn is_chat_muted(&self, chat_id: String) -> CoreResult<bool> {
        let inner = self.inner.clone();
        on_rt(async move { inner.is_chat_muted(chat_id).await }).await
    }

    pub async fn act_on_notification(&self, id: String, action_id: String) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.act_on_notification(id, action_id).await }).await
    }

    pub async fn set_push_endpoint(&self, endpoint: Option<String>) -> CoreResult<bool> {
        let inner = self.inner.clone();
        on_rt(async move { inner.set_push_endpoint(endpoint).await }).await
    }

    pub async fn request_contact(&self, address: String) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.request_contact(address).await }).await
    }

    pub async fn update_contact(&self, address: String, display_name: String, notes: String) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.update_contact(address, display_name, notes).await }).await
    }

    pub async fn set_contact_trust(&self, address: String, trusted: bool) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.set_contact_trust(address, trusted).await }).await
    }

    pub async fn set_contact_blocked(&self, address: String, blocked: bool) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.set_contact_blocked(address, blocked).await }).await
    }

    pub async fn delete_contact(&self, address: String) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.delete_contact(address).await }).await
    }

    pub async fn mailbox(&self, folder: String) -> CoreResult<Vec<MailSummary>> {
        let inner = self.inner.clone();
        on_rt(async move { inner.mailbox(folder).await }).await
    }

    pub async fn open_mail(&self, id: String) -> CoreResult<MailDetail> {
        let inner = self.inner.clone();
        on_rt(async move { inner.open_mail(id).await }).await
    }

    pub async fn answer_invite(&self, id: String, accept: bool) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.answer_invite(id, accept).await }).await
    }

    pub async fn move_mail(&self, id: String, folder: String) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.move_mail(id, folder).await }).await
    }

    pub async fn set_mail_flag(&self, id: String, flag: String, value: bool) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.set_mail_flag(id, flag, value).await }).await
    }

    pub async fn export_mail(&self, id: String, password: String) -> CoreResult<Vec<u8>> {
        let inner = self.inner.clone();
        on_rt(async move { inner.export_mail(id, password).await }).await
    }

    pub async fn send_mail(&self, to: String, subject: String, text: String, reply_to_id: String) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.send_mail(to, subject, text, reply_to_id).await }).await
    }

    pub async fn files(&self, include_trash: bool) -> CoreResult<Vec<FileItem>> {
        let inner = self.inner.clone();
        on_rt(async move { inner.files(include_trash).await }).await
    }

    pub async fn upload_file(&self, name: String, data: Vec<u8>) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.upload_file(name, data).await }).await
    }

    pub async fn download_file(&self, host: String, id: String) -> CoreResult<Vec<u8>> {
        let inner = self.inner.clone();
        on_rt(async move { inner.download_file(host, id).await }).await
    }

    pub async fn set_file_starred(&self, host: String, id: String, starred: bool) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.set_file_starred(host, id, starred).await }).await
    }

    pub async fn set_file_trashed(&self, host: String, id: String, trashed: bool) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.set_file_trashed(host, id, trashed).await }).await
    }

    pub async fn upload_file_path(
        &self,
        path: String,
        name: String,
        content_type: String,
        folder_id: String,
        transfer_id: String,
    ) -> CoreResult<FileItem> {
        let inner = self.inner.clone();
        self.inner
            .active_transfers
            .run(&transfer_id, async move {
                inner.upload_file_path(path, name, content_type, folder_id).await
            })
            .await
    }

    pub async fn resume_file_upload(
        &self,
        host: String,
        id: String,
        path: String,
        transfer_id: String,
    ) -> CoreResult<FileItem> {
        let inner = self.inner.clone();
        self.inner
            .active_transfers
            .run(&transfer_id, async move {
                inner.resume_file_upload(host, id, path).await
            })
            .await
    }

    pub async fn download_file_to_path(
        &self,
        host: String,
        id: String,
        target_path: String,
        transfer_id: String,
    ) -> CoreResult<()> {
        let inner = self.inner.clone();
        self.inner
            .active_transfers
            .run(&transfer_id, async move {
                inner.download_file_to_path(host, id, target_path).await
            })
            .await
    }

    pub fn active_transfers(&self) -> Vec<TransferProgressItem> {
        self.inner
            .client
            .files()
            .transfers()
            .into_iter()
            .map(|t| TransferProgressItem {
                id: t.file_uuid.to_string(),
                name: t.name,
                upload: t.upload,
                done: t.done,
                total: t.total,
            })
            .collect()
    }

    pub fn cancel_transfer(&self, transfer_id: String) -> bool {
        let aborted = self.inner.active_transfers.cancel(&transfer_id);
        if aborted {
            self.inner.client.files().close_data();
        }
        aborted
    }

    pub async fn list_folders(&self) -> CoreResult<Vec<FolderItem>> {
        let inner = self.inner.clone();
        on_rt(async move { inner.list_folders().await }).await
    }

    pub async fn create_folder(&self, name: String, parent_id: String) -> CoreResult<FolderItem> {
        let inner = self.inner.clone();
        on_rt(async move { inner.create_folder(name, parent_id).await }).await
    }

    pub async fn update_folder(
        &self,
        id: String,
        name: String,
        parent_id: String,
    ) -> CoreResult<FolderItem> {
        let inner = self.inner.clone();
        on_rt(async move { inner.update_folder(id, name, parent_id).await }).await
    }

    pub async fn delete_folder(&self, id: String) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.delete_folder(id).await }).await
    }

    pub async fn move_file(
        &self,
        host: String,
        id: String,
        new_name: String,
        folder_id: String,
    ) -> CoreResult<FileItem> {
        let inner = self.inner.clone();
        on_rt(async move { inner.move_file(host, id, new_name, folder_id).await }).await
    }

    pub async fn remove_file_entry(
        &self,
        host: String,
        id: String,
        delete_hosted_data: bool,
    ) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.remove_file_entry(host, id, delete_hosted_data).await }).await
    }

    pub async fn empty_trash(&self) -> CoreResult<u32> {
        let inner = self.inner.clone();
        on_rt(async move { inner.empty_trash().await }).await
    }

    pub async fn list_file_grants(&self, id: String) -> CoreResult<Vec<FileGrantItem>> {
        let inner = self.inner.clone();
        on_rt(async move { inner.list_file_grants(id).await }).await
    }

    pub async fn grant_file_access(&self, id: String, grantees: Vec<String>) -> CoreResult<bool> {
        let inner = self.inner.clone();
        on_rt(async move { inner.grant_file_access(id, grantees).await }).await
    }

    pub async fn revoke_file_access(&self, id: String, grantees: Vec<String>) -> CoreResult<bool> {
        let inner = self.inner.clone();
        on_rt(async move { inner.revoke_file_access(id, grantees).await }).await
    }

    pub async fn request_file_copy(&self, host: String, id: String) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.request_file_copy(host, id).await }).await
    }

    pub async fn rehost_file(&self, host: String, id: String, source_path: String) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.rehost_file(host, id, source_path).await }).await
    }

    pub fn enable_local_keeper(&self, directory: String) -> CoreResult<()> {
        std::fs::create_dir_all(&directory)?;
        // The SDK spawns its first sync immediately, including on a JVM caller thread.
        let _runtime = runtime().enter();
        self.inner.client.files().keep(Path::new(&directory));
        Ok(())
    }

    pub fn disable_local_keeper(&self) {
        self.inner.client.files().stop_keeping();
    }

    pub fn is_local_keeper(&self) -> bool {
        self.inner.client.files().is_keeper()
    }

    pub async fn update_local_copies(&self) -> CoreResult<u32> {
        let client = self.inner.client.clone();
        on_rt(async move { Ok(count(client.files().update_copies().await?.len())) }).await
    }

    pub async fn reconcile_files(&self) -> CoreResult<FileReconciliationItem> {
        let inner = self.inner.clone();
        on_rt(async move { inner.reconcile_files().await }).await
    }

    pub async fn cleanup_unnamed_files(&self, ids: Vec<String>) -> CoreResult<u32> {
        let inner = self.inner.clone();
        on_rt(async move { inner.cleanup_unnamed_files(ids).await }).await
    }

    pub fn local_cache_info(&self, cache_dir: String, limit_bytes: u64) -> CoreResult<LocalCacheInfo> {
        let dir = PathBuf::from(&cache_dir);
        let mut bytes: u64 = 0;
        let mut files: usize = 0;
        if dir.try_exists()? {
            for entry in std::fs::read_dir(&dir)? {
                let entry = entry?;
                let kind = entry.file_type()?;
                if kind.is_file() {
                    bytes = bytes.saturating_add(entry.metadata()?.len());
                    files += 1;
                } else if kind.is_dir() {
                    // rSocialbox stores encrypted copies below the account's hex ID.
                    let name = entry.file_name();
                    let name = name.to_string_lossy();
                    if name.len() != 32 || !name.bytes().all(|b| b.is_ascii_hexdigit()) {
                        continue;
                    }
                    for copy in std::fs::read_dir(entry.path())? {
                        let copy = copy?;
                        if copy.file_type()?.is_file()
                            && copy.path().extension().is_some_and(|ext| ext == "sbx")
                        {
                            bytes = bytes.saturating_add(copy.metadata()?.len());
                            files += 1;
                        }
                    }
                }
            }
        }
        Ok(LocalCacheInfo {
            bytes,
            limit_bytes,
            files: count(files),
        })
    }

    pub fn clear_local_cache(&self, cache_dir: String) -> CoreResult<()> {
        let dir = PathBuf::from(&cache_dir);
        if dir.file_name().is_none_or(|name| name != "file-cache") {
            return Err(err("Choose the account's file cache."));
        }
        if dir.try_exists()? {
            if !dir.symlink_metadata()?.is_dir() {
                return Err(err("Invalid file cache directory."));
            }
            for entry in std::fs::read_dir(&dir)? {
                let entry = entry?;
                if entry.file_type()?.is_file() {
                    std::fs::remove_file(entry.path())?;
                }
            }
        }
        Ok(())
    }

    pub async fn boards(&self) -> CoreResult<Vec<SpaceSummary>> {
        let inner = self.inner.clone();
        on_rt(async move { inner.boards().await }).await
    }

    pub async fn board_directory(&self, domain: String, query: String, page: i64) -> CoreResult<Vec<SpaceSummary>> {
        let inner = self.inner.clone();
        on_rt(async move { inner.board_directory(domain, query, page).await }).await
    }

    pub async fn follow_board(&self, address: String, subscribe: bool) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.follow_board(address, subscribe).await }).await
    }

    pub async fn create_board(&self, name: String, title: String, description: String) -> CoreResult<SpaceSummary> {
        let inner = self.inner.clone();
        on_rt(async move { inner.create_board(name, title, description).await }).await
    }

    pub async fn board_timeline(&self, limit: u32) -> CoreResult<Vec<BoardPost>> {
        let inner = self.inner.clone();
        on_rt(async move { inner.board_timeline(limit).await }).await
    }

    pub async fn board_posts(&self, address: String, sort: String, page: i64) -> CoreResult<Vec<BoardPost>> {
        let inner = self.inner.clone();
        on_rt(async move { inner.board_posts(address, sort, page).await }).await
    }

    pub async fn post_comments(&self, address: String, post_id: String) -> CoreResult<Vec<BoardPost>> {
        let inner = self.inner.clone();
        on_rt(async move { inner.post_comments(address, post_id).await }).await
    }

    pub async fn write_post(&self, address: String, parent_id: String, title: String, text: String) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.write_post(address, parent_id, title, text).await }).await
    }

    pub async fn vote_item(&self, address: String, item_id: String, value: i32) -> CoreResult<BoardPost> {
        let inner = self.inner.clone();
        on_rt(async move { inner.vote_item(address, item_id, value).await }).await
    }

    pub async fn export_post(&self, address: String, post_id: String, password: String) -> CoreResult<Vec<u8>> {
        let inner = self.inner.clone();
        on_rt(async move { inner.export_post(address, post_id, password).await }).await
    }

    pub async fn bots(&self) -> CoreResult<Vec<BotSummary>> {
        let inner = self.inner.clone();
        on_rt(async move { inner.bots().await }).await
    }

    pub async fn create_bot(
        &self,
        username: String,
        display_name: String,
        password: String,
    ) -> CoreResult<CreatedBot> {
        let inner = self.inner.clone();
        on_rt(async move { inner.create_bot(username, display_name, password).await }).await
    }

    pub async fn delete_bot(&self, address: String) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.delete_bot(address).await }).await
    }

    pub async fn set_discoverable(&self, discoverable: bool) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.set_discoverable(discoverable).await }).await
    }

    pub async fn disconnect(&self) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.disconnect().await }).await
    }

    pub async fn sign_out(&self) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.sign_out().await }).await
    }
}

impl AccountInner {
    pub fn save_session(&self, password: String) -> CoreResult<Vec<u8>> {
        if password.chars().count() < 12 {
            return Err(err("Choose a passphrase with at least 12 characters."));
        }
        Ok(self.client.export_session(true)?.export(Some(&password))?)
    }

    pub fn session_id(&self) -> String {
        self.client
            .session_uuid()
            .map(|u| u.to_string())
            .unwrap_or_default()
    }

    pub fn connection_generation(&self) -> i64 {
        self.client.connection_generation() as i64
    }

    pub fn profile(&self) -> AccountProfile {
        let parts = self.client.traffic().parts();
        let total_sent = parts.iter().map(|p| p.sent).sum();
        let total_received = parts.iter().map(|p| p.received).sum();
        AccountProfile {
            address: self
                .client
                .address()
                .map(|a| a.to_string())
                .unwrap_or_default(),
            domain: self.client.domain().to_owned(),
            total_sent,
            total_received,
            parts: parts
                .into_iter()
                .map(|p| TrafficPart {
                    domain: p.domain,
                    transport: format!("{:?}", p.transport),
                    sent: p.sent,
                    received: p.received,
                })
                .collect(),
        }
    }

    pub async fn verify_portable_file(
        &self,
        bytes: Vec<u8>,
        password: String,
    ) -> CoreResult<PortablePreview> {
        check_size(bytes.len())?;
        let file =
            PortableFile::read(&bytes, (!password.is_empty()).then_some(password.as_str()))?;
        self.verify_portable(&file).await
    }

    async fn verify_portable(&self, file: &PortableFile) -> CoreResult<PortablePreview> {
        if !file.check() {
            return preview_portable(file, "Signature check failed", false);
        }
        let status = self.client.archive().check(file).await;
        let (label, verified) = match status {
            PortableStatus::Confirmed => ("Confirmed by authors' servers", true),
            PortableStatus::Offline => ("Signatures valid (offline proof)", true),
            PortableStatus::Revoked => ("Signed by a revoked session", false),
            PortableStatus::Forked => ("Conflicting author log detected", false),
        };
        preview_portable(file, label, verified)
    }

    pub async fn refresh_chats(&self) -> CoreResult<Vec<Conversation>> {
        let chats = self.client.chats();
        let synced = self.sync_direct().await;
        let mut rows = chats.list_direct_chats().await?;
        if rows.is_empty() && synced.is_err() && self.client.is_connected() {
            synced?;
        }
        rows.sort_by_key(|c| std::cmp::Reverse(c.created));
        let mut result: Vec<Conversation> = rows
            .into_iter()
            .map(|c| {
                let peer = c.peer.to_string();
                Conversation {
                    id: c.chat_uuid.to_string(),
                    peer: peer.clone(),
                    title: peer,
                    is_group: false,
                    state: c.state,
                }
            })
            .collect();
        let groups = match chats.list_subscriptions().await {
            Ok(g) => g,
            Err(_) if !self.client.is_connected() => Vec::new(),
            Err(e) => return Err(e.into()),
        };
        let mut titles = vec![None; groups.len()];
        let slots = Arc::new(Semaphore::new(GROUPS_AT_ONCE));
        let mut lookups = JoinSet::new();
        for (index, sub) in groups.iter().enumerate() {
            let (client, chat, slots) = (self.client.clone(), sub.chat.clone(), slots.clone());
            lookups.spawn(async move {
                let _slot = slots.acquire_owned().await;
                let title = if chat.is_private() {
                    client
                        .chats()
                        .read_private(&chat)
                        .await
                        .ok()
                        .and_then(|v| v.state.settings.and_then(|s| s.title().map(str::to_owned)))
                } else {
                    client
                        .chats()
                        .resolve(&chat)
                        .await
                        .ok()
                        .and_then(|i| i.settings.and_then(|s| s.title().map(str::to_owned)))
                };
                (index, title)
            });
        }
        while let Some(done) = lookups.join_next().await {
            if let Ok((index, title)) = done {
                titles[index] = title;
            }
        }
        for (sub, title) in groups.into_iter().zip(titles) {
            let addr = sub.chat.to_string();
            let title = title.unwrap_or_else(|| addr.clone());
            result.push(Conversation {
                id: addr.clone(),
                peer: addr,
                title,
                is_group: true,
                state: "group".into(),
            });
        }
        Ok(result)
    }

    pub async fn start_chat(&self, address: String) -> CoreResult<Conversation> {
        let peer = PeerAddress::parse(&address)?;
        let chats = self.client.chats();
        let chat = match chats.direct_with(&peer).await? {
            Some(existing) => existing,
            None => chats.start_direct(&peer, None).await?,
        };
        let label = peer.to_string();
        Ok(Conversation {
            id: chat.chat_uuid.to_string(),
            peer: label.clone(),
            title: label,
            is_group: false,
            state: chat.state,
        })
    }

    pub async fn messages(&self, id: String) -> CoreResult<Vec<ChatMessage>> {
        let chats = self.client.chats();
        let views = if let Ok(uuid) = Uuid::parse_str(&id) {
            let synced = self.sync_direct().await;
            let kept = chats
                .direct(&uuid)
                .await?
                .ok_or_else(|| err("Unknown chat"))?
                .messages;
            if kept.is_empty() {
                synced?;
            }
            kept
        } else {
            let space = SpaceAddress::parse(&id)?;
            if space.is_private() {
                chats.read_private(&space).await?.messages
            } else {
                let mut page = chats.list_history(&space, None, 100).await?;
                page.sort_by_key(|r| r.seq);
                page
            }
        };
        let me = self.client.address();
        Ok(views
            .into_iter()
            .filter_map(|row| map_message(row, me, &self.file_refs))
            .collect())
    }

    pub async fn download_chat_file(
        &self,
        chat_id: String,
        file_id: String,
    ) -> CoreResult<Vec<u8>> {
        let reference = self
            .shared_file(&file_id)
            .ok_or_else(|| err("Unknown file reference"))?;
        check_size(usize::try_from(reference.size).unwrap_or(usize::MAX))?;
        let space = SpaceAddress::parse(&chat_id).ok();
        Ok(self
            .client
            .chats()
            .download_file(space.as_ref(), &reference)
            .await?)
    }

    pub async fn send_text(&self, id: String, text: String, reply_to: String) -> CoreResult<()> {
        if text.trim().is_empty() {
            return Err(err("Empty message"));
        }
        let reply = if reply_to.trim().is_empty() {
            None
        } else {
            Some(Uuid::parse_str(reply_to.trim())?)
        };
        let chats = self.client.chats();
        if let Ok(uuid) = Uuid::parse_str(&id) {
            chats
                .send_direct(&uuid, ChatContent::text(&text), reply)
                .await?;
        } else {
            chats
                .send(&SpaceAddress::parse(&id)?, ChatContent::text(&text), reply)
                .await?;
        }
        Ok(())
    }

    pub async fn send_chat_file(
        &self,
        id: String,
        name: String,
        content_type: String,
        data: Vec<u8>,
        caption: String,
        reply_to: String,
        voice_duration: Option<i64>,
    ) -> CoreResult<()> {
        check_size(data.len())?;
        let mime = if content_type.trim().is_empty() {
            guess_mime(&name)
        } else {
            content_type.trim().to_owned()
        };
        let reply = if reply_to.trim().is_empty() {
            None
        } else {
            Some(Uuid::parse_str(reply_to.trim())?)
        };
        let media_desc = if let Some(duration) = voice_duration {
            Some((MediaInfo {
                kind: MediaType::Voice,
                width: None,
                height: None,
                duration_ms: Some(duration),
                preview: None,
                placeholder: None,
            }, None))
        } else {
            MediaInfo::describe_with_preview(&data, &mime)
        };
        let media_kind = media_desc.as_ref().map(|(info, _)| info.kind);
        let chats = self.client.chats();

        let (file_ref, preview_ref) = if let Ok(uuid) = Uuid::parse_str(&id) {
            let main_ref = chats
                .upload_direct_file_as(&uuid, &data, &name, &mime, media_kind)
                .await?;
            let preview_ref = if let Some((_, Some(prev_bytes))) = media_desc.as_ref() {
                let prev_name = format!("preview_{name}.jpg");
                chats
                    .upload_direct_file_as(&uuid, prev_bytes, &prev_name, "image/jpeg", Some(MediaType::Image))
                    .await
                    .ok()
            } else {
                None
            };
            (main_ref, preview_ref)
        } else {
            let space = SpaceAddress::parse(&id)?;
            let main_ref = chats
                .upload_file_as(&space, &data, &name, &mime, media_kind)
                .await?;
            let preview_ref = if let Some((_, Some(prev_bytes))) = media_desc.as_ref() {
                let prev_name = format!("preview_{name}.jpg");
                chats
                    .upload_file_as(&space, prev_bytes, &prev_name, "image/jpeg", Some(MediaType::Image))
                    .await
                    .ok()
            } else {
                None
            };
            (main_ref, preview_ref)
        };

        let shareable = match media_desc {
            Some((mut info, _)) => {
                info.preview = preview_ref;
                Shareable::media(file_ref, info)
            }
            None => Shareable::file(file_ref),
        };
        let content = ChatContent {
            text: (!caption.trim().is_empty()).then(|| escape_markup(caption.trim())),
            items: vec![shareable],
            ..Default::default()
        };
        if let Ok(uuid) = Uuid::parse_str(&id) {
            chats.send_direct(&uuid, content, reply).await?;
        } else {
            chats.send(&SpaceAddress::parse(&id)?, content, reply).await?;
        }
        Ok(())
    }

    pub async fn edit_message(
        &self,
        id: String,
        message_id: String,
        text: String,
    ) -> CoreResult<()> {
        if text.trim().is_empty() {
            return Err(err("Empty message"));
        }
        let target = Uuid::parse_str(&message_id)?;
        let chats = self.client.chats();
        if let Ok(uuid) = Uuid::parse_str(&id) {
            chats
                .edit_direct(&uuid, target, ChatContent::text(&text))
                .await?;
        } else {
            chats
                .edit(&SpaceAddress::parse(&id)?, target, ChatContent::text(&text))
                .await?;
        }
        Ok(())
    }

    pub async fn delete_message(&self, id: String, message_id: String) -> CoreResult<()> {
        let target = Uuid::parse_str(&message_id)?;
        let chats = self.client.chats();
        if let Ok(uuid) = Uuid::parse_str(&id) {
            chats.delete_direct(&uuid, target).await?;
        } else {
            chats
                .delete_message(&SpaceAddress::parse(&id)?, target)
                .await?;
        }
        Ok(())
    }

    pub async fn react_message(
        &self,
        id: String,
        message_id: String,
        emoji: String,
    ) -> CoreResult<()> {
        let target = Uuid::parse_str(&message_id)?;
        let chats = self.client.chats();
        if let Ok(uuid) = Uuid::parse_str(&id) {
            chats.react_direct(&uuid, target, &emoji).await?;
        } else {
            chats
                .react(&SpaceAddress::parse(&id)?, target, &emoji)
                .await?;
        }
        Ok(())
    }

    pub async fn export_chat(&self, id: String, password: String) -> CoreResult<ChatExport> {
        let pass = (!password.is_empty()).then_some(password.as_str());
        let chats = self.client.chats();
        let archive = self.client.archive();
        let (space, views, mut file, older_missing) = if let Ok(uuid) = Uuid::parse_str(&id) {
            let synced = self.sync_direct().await.is_ok();
            let views = chats
                .direct(&uuid)
                .await?
                .ok_or_else(|| err("Unknown chat"))?
                .messages;
            let file = archive.direct(&uuid, None, false).await?;
            let older = !synced || views.len() >= CACHED_MESSAGES || self.has_older_direct()?;
            (None, views, file, older)
        } else {
            let space = SpaceAddress::parse(&id)?;
            if space.is_private() {
                let views = chats.read_private(&space).await?.messages;
                let file = archive.chat(&space, None, false).await?;
                let older = views.len() >= CACHED_MESSAGES;
                (Some(space), views, file, older)
            } else {
                let views = self.whole_history(&space).await?;
                let file = self.public_chat_file(&space, &views).await?;
                (Some(space), views, file, false)
            }
        };

        let shown = |v: &&ChatMessageView| {
            v.message.is_some() && v.content.is_some() && !v.deleted && !v.removed
        };
        let unproven = views.iter().filter(shown).filter(|v| !is_proven(v)).count();
        let times = || {
            views
                .iter()
                .filter(shown)
                .filter(|v| is_proven(v))
                .filter_map(|v| v.message.as_ref().map(|m| m.time))
        };
        let (from, to) = (times().min().unwrap_or(0), times().max().unwrap_or(0));

        let mut references: Vec<FileReference> = Vec::new();
        for reference in views
            .iter()
            .filter(shown)
            .filter(|v| is_proven(v))
            .flat_map(|v| v.content.iter().flat_map(|c| c.files()))
        {
            if !references.iter().any(|r| r.file_uuid == reference.file_uuid) {
                references.push(reference.clone());
            }
        }
        // The app opens files of up to MAX_FILE_SIZE, so what does not fit is left out and counted
        let mut room = MAX_FILE_SIZE
            .saturating_sub(PortableFile::Chat(file.clone()).to_bytes(None)?.len())
            .saturating_sub(EXPORT_MARGIN);
        let mut missing_files = 0;
        for reference in references {
            let fits = usize::try_from(reference.size).is_ok_and(|size| size <= room);
            let data = if fits {
                chats.download_file(space.as_ref(), &reference).await.ok()
            } else {
                None
            };
            match data {
                Some(data) => {
                    room = room.saturating_sub(data.len());
                    file.files.push(EmbeddedFile {
                        reference,
                        data: Some(Bytes(data)),
                    });
                }
                None => missing_files += 1,
            }
        }

        let messages = count(file.messages.len());
        let data = PortableFile::Chat(file).to_bytes(pass)?;
        if data.len() > MAX_FILE_SIZE {
            return Err(err("This chat is too large to export."));
        }
        Ok(ChatExport {
            data,
            messages,
            from,
            to,
            older_missing,
            missing_files,
            unproven: count(unproven),
        })
    }

    /// Whether the local history holds more direct events than are read back.
    fn has_older_direct(&self) -> CoreResult<bool> {
        let history = self
            .client
            .history()
            .ok_or_else(|| err("The account is closed."))?;
        if !history.has(stream::DIRECT)? {
            return Ok(false);
        }
        let kept = history.with_archive(stream::DIRECT, |a| {
            a.before(i64::MAX, KEPT_DIRECT_EVENTS + 1)
        })?;
        Ok(kept.len() > KEPT_DIRECT_EVENTS)
    }

    /// All messages of a public chat, oldest first.
    async fn whole_history(&self, chat: &SpaceAddress) -> CoreResult<Vec<ChatMessageView>> {
        let chats = self.client.chats();
        let mut views = Vec::new();
        let mut before = None;
        loop {
            let page = chats.list_history(chat, before, HISTORY_PAGE).await?;
            let Some(oldest) = page.iter().map(|v| v.seq).min() else {
                break;
            };
            if before.is_some_and(|b| oldest >= b) {
                return Err(err("The server repeats the chat’s history, so it can’t be exported."));
            }
            before = Some(oldest);
            views.extend(page);
        }
        views.sort_by_key(|v| v.seq);
        Ok(views)
    }

    /// The messages of a public chat as a file. The archive only takes the newest 500.
    async fn public_chat_file(
        &self,
        chat: &SpaceAddress,
        views: &[ChatMessageView],
    ) -> CoreResult<ChatFile> {
        if views.iter().any(|v| v.author == Some(AuthorStatus::Unavailable)) {
            return Err(err("The server of an author does not answer, so not everything can be exported now."));
        }
        let mut messages = Vec::new();
        let mut authors: Vec<PeerAddress> = Vec::new();
        for view in views {
            let (Some(signed), Some(content)) = (&view.message, &view.content) else {
                continue;
            };
            if view.deleted || view.removed || !is_proven(view) {
                continue;
            }
            let message = Bytes(encode_typed(Encoding::Msgpack, signed)?);
            let content = Some(Bytes(ChatContent::encode(Some(content))?));
            messages.push(match &view.edit {
                None => SignedChatMessage {
                    message,
                    content,
                    edit: None,
                    edit_content: None,
                },
                Some(edit) => SignedChatMessage {
                    message,
                    content: None,
                    edit: Some(Bytes(encode_typed(Encoding::Msgpack, edit)?)),
                    edit_content: content,
                },
            });
            if !authors.contains(&signed.author) {
                authors.push(signed.author.clone());
            }
        }
        if messages.is_empty() {
            return Err(err("No messages to export."));
        }
        Ok(ChatFile {
            chat: chat.to_string(),
            kind: ChatType::Public,
            messages,
            authors: self.client.author_proofs(&authors).await?,
            files: Vec::new(),
            exported: now_ms(),
        })
    }

    pub async fn group_directory(
        &self,
        domain: String,
        query: String,
        page: i64,
    ) -> CoreResult<Vec<SpaceSummary>> {
        let domain = if domain.trim().is_empty() {
            self.client.domain()
        } else {
            domain.trim()
        };
        let q = (!query.trim().is_empty()).then_some(query.trim());
        let rows = self
            .client
            .chats()
            .list_directory(domain, q, page)
            .await?
            .items;
        Ok(rows
            .into_iter()
            .map(|c| {
                let addr = c.chat.to_string();
                let title = c
                    .settings
                    .as_ref()
                    .and_then(|s| s.title().map(str::to_owned))
                    .unwrap_or_else(|| addr.clone());
                let description = c
                    .settings
                    .as_ref()
                    .and_then(|s| s.description().map(str::to_owned))
                    .unwrap_or_default();
                SpaceSummary {
                    address: addr,
                    title,
                    description,
                    count: c.members,
                    is_group: true,
                }
            })
            .collect())
    }

    pub async fn join_group(&self, address: String) -> CoreResult<Conversation> {
        let space = SpaceAddress::parse(&address)?;
        let info = self.client.chats().join(&space).await?;
        let addr = info.chat.to_string();
        let title = info
            .settings
            .as_ref()
            .and_then(|s| s.title().map(str::to_owned))
            .unwrap_or_else(|| addr.clone());
        Ok(Conversation {
            id: addr.clone(),
            peer: addr,
            title,
            is_group: true,
            state: "group".into(),
        })
    }

    pub async fn leave_group(&self, address: String) -> CoreResult<()> {
        self.client
            .chats()
            .leave(&SpaceAddress::parse(&address)?)
            .await?;
        Ok(())
    }

    pub async fn create_group(
        &self,
        name: String,
        title: String,
        description: String,
    ) -> CoreResult<Conversation> {
        let desc = (!description.trim().is_empty()).then_some(description.trim());
        let info = self
            .client
            .chats()
            .create_group(&name, ChatSettings::group(&title, desc))
            .await?;
        let addr = info.chat.to_string();
        let resolved_title = info
            .settings
            .as_ref()
            .and_then(|s| s.title().map(str::to_owned))
            .unwrap_or_else(|| title.clone());
        Ok(Conversation {
            id: addr.clone(),
            peer: addr,
            title: resolved_title,
            is_group: true,
            state: "group".into(),
        })
    }

    pub async fn group_details(&self, address: String) -> CoreResult<SpaceDetails> {
        let space = SpaceAddress::parse(&address)?;
        let chats = self.client.chats();
        if space.is_private() {
            let view = chats.read_private(&space).await?;
            let settings = view.state.settings.as_ref();
            let title = settings
                .and_then(|s| s.title().map(str::to_owned))
                .unwrap_or_else(|| address.clone());
            let description = settings
                .and_then(|s| s.description().map(str::to_owned))
                .unwrap_or_default();
            let mut members = Vec::new();
            let mut seen = std::collections::BTreeSet::new();
            if let Some(owner) = &view.state.membership.owner {
                if seen.insert(owner.clone()) {
                    members.push(owner.to_string());
                }
            }
            for admin in view.state.membership.admins.keys() {
                if seen.insert(admin.clone()) {
                    members.push(admin.to_string());
                }
            }
            for m in &view.state.membership.members {
                if seen.insert(m.clone()) {
                    members.push(m.to_string());
                }
            }
            return Ok(SpaceDetails {
                address,
                title,
                description,
                owner: view
                    .state
                    .membership
                    .owner
                    .map(|o| o.to_string())
                    .unwrap_or_default(),
                members_count: members.len() as i64,
                members,
            });
        }
        let info = chats.resolve(&space).await?;
        let members = chats
            .list_members(&space, 1)
            .await
            .map(|p| p.items.into_iter().map(|m| m.to_string()).collect())
            .unwrap_or_default();
        let addr = info.chat.to_string();
        let title = info
            .settings
            .as_ref()
            .and_then(|s| s.title().map(str::to_owned))
            .unwrap_or_else(|| addr.clone());
        let description = info
            .settings
            .as_ref()
            .and_then(|s| s.description().map(str::to_owned))
            .unwrap_or_default();
        Ok(SpaceDetails {
            address: addr,
            title,
            description,
            owner: info.owner.map(|o| o.to_string()).unwrap_or_default(),
            members_count: info.members,
            members,
        })
    }

    pub async fn contacts(&self) -> CoreResult<Vec<ContactItem>> {
        let contacts = self.client.contacts();
        let mut rows = contacts.list().await?;
        rows.sort_by(|a, b| {
            let an = a.display_name.as_deref().unwrap_or_default().to_lowercase();
            let bn = b.display_name.as_deref().unwrap_or_default().to_lowercase();
            an.cmp(&bn)
                .then_with(|| a.address.to_string().cmp(&b.address.to_string()))
        });
        Ok(rows
            .into_iter()
            .map(|c| {
                let addr = c.address.to_string();
                let trust = match c.trust {
                    ContactTrust::Trusted => "trusted",
                    ContactTrust::Blocked => "blocked",
                    ContactTrust::Known => "known",
                };
                ContactItem {
                    display_name: c.display_name.unwrap_or_else(|| addr.clone()),
                    address: addr,
                    notes: c.notes.unwrap_or_default(),
                    trust: trust.into(),
                    verified: matches!(c.trust, ContactTrust::Trusted),
                    blocked: matches!(c.trust, ContactTrust::Blocked),
                }
            })
            .collect())
    }

    pub async fn request_contact(&self, address: String) -> CoreResult<()> {
        self.client
            .contacts()
            .request(&PeerAddress::parse(&address)?, None)
            .await?;
        Ok(())
    }

    pub async fn update_contact(
        &self,
        address: String,
        display_name: String,
        notes: String,
    ) -> CoreResult<()> {
        let peer = PeerAddress::parse(&address)?;
        let contacts = self.client.contacts();
        let mut contact = contacts
            .get(&peer)
            .await?
            .ok_or_else(|| err("Contact not found"))?;
        contact.display_name =
            (!display_name.trim().is_empty()).then_some(display_name.trim().to_owned());
        contact.notes = (!notes.trim().is_empty()).then_some(notes.trim().to_owned());
        contacts.put(&contact).await?;
        Ok(())
    }

    pub async fn set_contact_trust(&self, address: String, trusted: bool) -> CoreResult<()> {
        let peer = PeerAddress::parse(&address)?;
        let trust = if trusted {
            ContactTrust::Trusted
        } else {
            ContactTrust::Known
        };
        self.client.contacts().set_trust(&peer, trust).await?;
        Ok(())
    }

    pub async fn set_contact_blocked(&self, address: String, blocked: bool) -> CoreResult<()> {
        let peer = PeerAddress::parse(&address)?;
        let contacts = self.client.contacts();
        if blocked {
            contacts.block(&peer).await?;
        } else {
            contacts.unblock(&peer).await?;
        }
        Ok(())
    }

    pub async fn delete_contact(&self, address: String) -> CoreResult<()> {
        self.client
            .contacts()
            .delete(&PeerAddress::parse(&address)?)
            .await?;
        Ok(())
    }

    pub async fn mailbox(&self, folder: String) -> CoreResult<Vec<MailSummary>> {
        let mail = self.client.inbox();
        let online = mail.sync().await.is_ok();
        let states = if online {
            mail.get_states().await.unwrap_or_default()
        } else {
            Default::default()
        };
        let label_filter = folder.strip_prefix("label:");
        let mut list = if !online || folder == "All" || folder == "Flagged" || label_filter.is_some() {
            mail.list_entries().await
        } else {
            let folder_uuid = if let Ok(uuid) = Uuid::parse_str(&folder) {
                uuid
            } else if let Some(f) = mail_folder::standard_folders()
                .into_iter()
                .find(|f| f.name == folder)
            {
                f.folder_uuid
            } else {
                mail.list_folders()
                    .await?
                    .into_iter()
                    .find(|f| f.name == folder)
                    .map(|f| f.folder_uuid)
                    .ok_or_else(|| err("Unknown folder"))?
            };
            mail.list_entries_in(&folder_uuid).await?
        };
        if !online || folder == "All" || folder == "Flagged" || label_filter.is_some() {
            list.extend(mail.list_kept_entries().await?);
        }
        if folder == "Flagged" {
            list.retain(|e| {
                states
                    .get(&e.state_name())
                    .is_some_and(|st| st.has_flag(mail_folder::FLAG_FLAGGED))
            });
        } else if let Some(label_id) = label_filter {
            list.retain(|e| {
                states
                    .get(&e.state_name())
                    .is_some_and(|st| st.labels.iter().any(|l| l == label_id))
            });
        }
        list.sort_by_key(|e| std::cmp::Reverse(e.summary.as_ref().map(|s| s.time).unwrap_or(0)));
        Ok(list
            .iter()
            .filter_map(|m| {
                let s = m.summary.as_ref()?;
                let st = states.get(&m.state_name());
                let seen = st.is_some_and(|x| x.has_flag(mail_folder::FLAG_SEEN));
                let flagged = st.is_some_and(|x| x.has_flag(mail_folder::FLAG_FLAGGED));
                let labels = st.map(|x| x.labels.clone()).unwrap_or_default();
                let thread_id = s
                    .thread_uuid
                    .or(s.message_uuid)
                    .map(|u| u.to_string())
                    .unwrap_or_default();
                Some(MailSummary {
                    id: m.state_name(),
                    subject: s
                        .subject
                        .clone()
                        .unwrap_or_else(|| format!("{:?}", s.kind)),
                    from: s.from.to_string(),
                    snippet: s.snippet.clone().unwrap_or_default(),
                    time: s.time,
                    unread: !seen,
                    flagged,
                    kind: format!("{:?}", s.kind),
                    attachments: s.attachments,
                    labels,
                    thread_id,
                })
            })
            .collect())
    }

    pub async fn open_mail(&self, id: String) -> CoreResult<MailDetail> {
        let mail = self.client.inbox();
        let entry = self.find_mail(&id).await?;
        let verified = matches!(entry.verification.status, VerificationStatus::Verified);
        let opened = mail.open(&entry).await?;
        let kind = if self.client.chats().read_invite(&opened).is_some() {
            "chat_invite"
        } else if self.client.boards().read_invite(&opened).is_some() {
            "board_invite"
        } else if self
            .client
            .contacts()
            .open_request(&entry)
            .await
            .ok()
            .flatten()
            .is_some()
        {
            "contact_request"
        } else {
            "mail"
        };
        let _ = mail.set_flag(&entry, mail_folder::FLAG_SEEN, true).await;
        let state = mail.get_state(&entry).await.ok();
        let shareables: Vec<Shareable> = opened
            .attachments
            .iter()
            .cloned()
            .map(Shareable::file)
            .collect();
        let attachments = opened
            .attachments
            .into_iter()
            .map(|a| {
                FileItem {
                    id: remember_ref(&self.file_refs, &a),
                    host: a.host().to_owned(),
                    name: a.name,
                    size: a.size,
                    content_type: a.content_type,
                    starred: false,
                    trashed: false,
                    folder_id: String::new(),
                }
            })
            .collect();
        let raw_text = opened
            .mail
            .as_ref()
            .and_then(|m| m.text.as_deref())
            .or_else(|| {
                opened
                    .message
                    .content
                    .get("note")
                    .or_else(|| opened.message.content.get("text"))
                    .and_then(|v| v.as_str())
            });
        let body_nodes = raw_text
            .map(|text| {
                flatten_markup(render_markup(
                    Some(text),
                    TextFormat::Rich,
                    &shareables,
                    Some(&opened.message.from),
                ))
            })
            .unwrap_or_default();
        let body = raw_text
            .and_then(|text| markup_plain_text(Some(text), TextFormat::Rich))
            .unwrap_or_default();
        let read_receipt_requested = opened.mail.as_ref().is_some_and(|m| m.read_receipt);
        let thread_id = opened
            .message
            .thread_uuid
            .unwrap_or(opened.message.message_uuid)
            .to_string();
        Ok(MailDetail {
            id,
            kind: kind.into(),
            subject: opened
                .message
                .subject
                .unwrap_or_else(|| format!("{:?}", opened.message.kind)),
            from: opened.message.from.to_string(),
            body,
            body_nodes,
            time: opened.message.time,
            verified,
            attachments,
            to: opened.message.to.iter().map(ToString::to_string).collect(),
            cc: opened.message.cc.iter().map(ToString::to_string).collect(),
            bcc: opened.message.bcc.iter().map(ToString::to_string).collect(),
            thread_id,
            read_receipt_requested,
            labels: state.map(|s| s.labels).unwrap_or_default(),
        })
    }

    pub async fn answer_invite(&self, id: String, accept: bool) -> CoreResult<()> {
        let entry = self.find_mail(&id).await?;
        let opened = self.client.inbox().open(&entry).await?;
        let chats = self.client.chats();
        let boards = self.client.boards();
        if chats.read_invite(&opened).is_some() {
            if accept {
                chats.accept_invite(&opened).await?;
            } else {
                chats.decline_invite(&opened).await?;
            }
        } else if boards.read_invite(&opened).is_some() {
            if accept {
                boards.accept_invite(&opened).await?;
            } else {
                boards.decline_invite(&opened).await?;
            }
        } else if accept {
            self.client.contacts().accept_request(&entry).await?;
        } else {
            self.client.contacts().decline_request(&entry).await?;
        }
        Ok(())
    }

    pub async fn move_mail(&self, id: String, folder: String) -> CoreResult<()> {
        let inbox = self.client.inbox();
        let folder_uuid = if let Ok(uuid) = Uuid::parse_str(&folder) {
            uuid
        } else if let Some(f) = mail_folder::standard_folders()
            .into_iter()
            .find(|f| f.name == folder)
        {
            f.folder_uuid
        } else {
            inbox
                .list_folders()
                .await?
                .into_iter()
                .find(|f| f.name == folder)
                .map(|f| f.folder_uuid)
                .ok_or_else(|| err("Unknown folder"))?
        };
        inbox
            .move_to(&self.find_mail(&id).await?, Some(folder_uuid))
            .await?;
        Ok(())
    }

    pub async fn set_mail_flag(&self, id: String, flag: String, value: bool) -> CoreResult<()> {
        self.client
            .inbox()
            .set_flag(&self.find_mail(&id).await?, &flag, value)
            .await?;
        Ok(())
    }

    pub async fn export_mail(&self, id: String, password: String) -> CoreResult<Vec<u8>> {
        Ok(self
            .client
            .inbox()
            .export_message(
                &self.find_mail(&id).await?,
                true,
                (!password.is_empty()).then_some(password.as_str()),
            )
            .await?)
    }

    pub async fn send_mail(
        &self,
        to: String,
        subject: String,
        text: String,
        reply_to_id: String,
    ) -> CoreResult<()> {
        let mail = self.client.inbox();
        let draft = if reply_to_id.trim().is_empty() {
            MailDraft::mail(vec![PeerAddress::parse(&to)?], &subject, &text)
        } else {
            let opened = mail.open(&self.find_mail(reply_to_id.trim()).await?).await?;
            let me = self
                .client
                .address()
                .ok_or_else(|| err("Account required"))?;
            MailDraft::reply_to(&opened.message, me, false, Some("Re: "), &text)
        };
        let result = mail.send(&draft).await?;
        if !result
            .results
            .iter()
            .all(|r| matches!(r.status, DeliveryStatus::Delivered | DeliveryStatus::Queued))
        {
            return Err(err("Delivery failed"));
        }
        Ok(())
    }

    pub async fn files(&self, include_trash: bool) -> CoreResult<Vec<FileItem>> {
        let entries = if include_trash {
            self.client.files().list_trash().await?
        } else {
            self.client
                .files()
                .list_entries()
                .await?
                .into_iter()
                .filter(|f| f.trashed.is_none())
                .collect()
        };
        Ok(entries.into_iter().map(map_file_entry).collect())
    }

    pub async fn upload_file(&self, name: String, data: Vec<u8>) -> CoreResult<()> {
        check_size(data.len())?;
        let mime = guess_mime(&name);
        self.client
            .files()
            .upload_bytes(&data, &name, &mime, None)
            .await?;
        Ok(())
    }

    pub async fn upload_file_path(
        &self,
        path: String,
        name: String,
        content_type: String,
        folder_id: String,
    ) -> CoreResult<FileItem> {
        let src = Path::new(&path);
        if !src.is_file() {
            return Err(err("Source file does not exist."));
        }
        let file_name = if name.trim().is_empty() {
            src.file_name()
                .and_then(|n| n.to_str())
                .unwrap_or("file")
                .to_owned()
        } else {
            name.trim().to_owned()
        };
        let mime = if content_type.trim().is_empty() {
            guess_mime(&file_name)
        } else {
            content_type.trim().to_owned()
        };
        let folder = if folder_id.trim().is_empty() {
            None
        } else {
            Some(Uuid::parse_str(folder_id.trim())?)
        };
        let entry = self
            .client
            .files()
            .upload(src, &file_name, &mime, folder)
            .await?;
        Ok(map_file_entry(entry))
    }

    pub async fn resume_file_upload(
        &self,
        host: String,
        id: String,
        path: String,
    ) -> CoreResult<FileItem> {
        let files = self.client.files();
        let entry = files
            .get_entry(&host, &Uuid::parse_str(&id)?)
            .await?
            .ok_or_else(|| err("File entry missing"))?;
        files.resume(&entry, Path::new(&path)).await?;
        Ok(map_file_entry(entry))
    }

    pub async fn download_file_to_path(
        &self,
        host: String,
        id: String,
        target_path: String,
    ) -> CoreResult<()> {
        let files = self.client.files();
        let reference = match self.shared_file(&id) {
            Some(reference) => reference,
            None => {
                files
                    .get_entry(&host, &Uuid::parse_str(&id)?)
                    .await?
                    .ok_or_else(|| err("File missing"))?
                    .reference
            }
        };
        let target = Path::new(&target_path);
        if let Some(parent) = target.parent().filter(|p| !p.as_os_str().is_empty()) {
            std::fs::create_dir_all(parent)?;
        }
        let mut last_err = None;
        for attempt in 0..3u32 {
            match files.download(&reference, target).await {
                Ok(()) => return Ok(()),
                Err(e) => {
                    // The SDK stages each attempt and renames it only on success.
                    let retryable = !matches!(
                        e,
                        rsocialbox::Error::Protocol { .. } | rsocialbox::Error::Verification { .. }
                    );
                    last_err = Some(e);
                    if !retryable || attempt == 2 {
                        break;
                    }
                    tokio::time::sleep(Duration::from_millis(500 * u64::from(attempt + 1))).await;
                }
            }
        }
        Err(last_err.map(CoreError::from).unwrap_or_else(|| err("Download failed")))
    }

    pub async fn list_folders(&self) -> CoreResult<Vec<FolderItem>> {
        let mut folders = self.client.files().list_folders().await?;
        folders.sort_by_key(|a| a.name.to_lowercase());
        Ok(folders
            .into_iter()
            .map(|f| FolderItem {
                id: f.folder_uuid.to_string(),
                name: f.name,
                parent_id: f.parent_uuid.map(|u| u.to_string()).unwrap_or_default(),
                created: f.created,
                modified: f.modified,
            })
            .collect())
    }

    pub async fn create_folder(&self, name: String, parent_id: String) -> CoreResult<FolderItem> {
        let parent = if parent_id.trim().is_empty() {
            None
        } else {
            Some(Uuid::parse_str(parent_id.trim())?)
        };
        let f = self.client.files().create_folder(name.trim(), parent).await?;
        Ok(FolderItem {
            id: f.folder_uuid.to_string(),
            name: f.name,
            parent_id: f.parent_uuid.map(|u| u.to_string()).unwrap_or_default(),
            created: f.created,
            modified: f.modified,
        })
    }

    pub async fn update_folder(
        &self,
        id: String,
        name: String,
        parent_id: String,
    ) -> CoreResult<FolderItem> {
        let uuid = Uuid::parse_str(id.trim())?;
        let parent = if parent_id.trim().is_empty() {
            None
        } else {
            Some(Uuid::parse_str(parent_id.trim())?)
        };
        let files = self.client.files();
        let existing = files
            .list_folders()
            .await?
            .into_iter()
            .find(|f| f.folder_uuid == uuid)
            .ok_or_else(|| err("Folder not found"))?;
        let f = files.update_folder(&existing, name.trim(), parent).await?;
        Ok(FolderItem {
            id: f.folder_uuid.to_string(),
            name: f.name,
            parent_id: f.parent_uuid.map(|u| u.to_string()).unwrap_or_default(),
            created: f.created,
            modified: f.modified,
        })
    }

    pub async fn delete_folder(&self, id: String) -> CoreResult<()> {
        let uuid = Uuid::parse_str(id.trim())?;
        let files = self.client.files();
        let existing = files
            .list_folders()
            .await?
            .into_iter()
            .find(|f| f.folder_uuid == uuid)
            .ok_or_else(|| err("Folder not found"))?;
        files.delete_folder(&existing).await?;
        Ok(())
    }

    pub async fn move_file(
        &self,
        host: String,
        id: String,
        new_name: String,
        folder_id: String,
    ) -> CoreResult<FileItem> {
        let files = self.client.files();
        let entry = files
            .get_entry(&host, &Uuid::parse_str(&id)?)
            .await?
            .ok_or_else(|| err("File missing"))?;
        let name = if new_name.trim().is_empty() {
            entry.reference.name.clone()
        } else {
            new_name.trim().to_owned()
        };
        let folder = if folder_id.trim().is_empty() {
            None
        } else {
            Some(Uuid::parse_str(folder_id.trim())?)
        };
        let updated = files.move_entry(&entry, &name, folder).await?;
        Ok(map_file_entry(updated))
    }

    pub async fn remove_file_entry(
        &self,
        host: String,
        id: String,
        delete_hosted_data: bool,
    ) -> CoreResult<()> {
        let uuid = Uuid::parse_str(&id)?;
        let files = self.client.files();
        let entry = files
            .get_entry(&host, &uuid)
            .await?
            .ok_or_else(|| err("File missing"))?;
        if delete_hosted_data {
            files.delete_entry(&entry).await?;
        } else {
            let key = format!("{}/{}", entry.reference.host(), entry.reference.file_uuid);
            self.client
                .sync()
                .delete(rsocialbox::client::files::ENTRIES, &key)
                .await?;
        }
        Ok(())
    }

    pub async fn empty_trash(&self) -> CoreResult<u32> {
        Ok(count(self.client.files().empty_trash().await?))
    }

    pub async fn list_file_grants(&self, id: String) -> CoreResult<Vec<FileGrantItem>> {
        let uuid = Uuid::parse_str(&id)?;
        Ok(self
            .client
            .files()
            .list_grants(&uuid)
            .await?
            .into_iter()
            .map(|g| FileGrantItem {
                grantee: g.grantee.to_string(),
                created: g.created,
                expires: g.expires,
            })
            .collect())
    }

    pub async fn grant_file_access(&self, id: String, grantees: Vec<String>) -> CoreResult<bool> {
        let uuid = Uuid::parse_str(&id)?;
        let peers: Vec<PeerAddress> = grantees
            .iter()
            .map(|g| PeerAddress::parse(g.trim()))
            .collect::<Result<_, _>>()?;
        Ok(self.client.files().grant(&uuid, &peers).await?)
    }

    pub async fn revoke_file_access(&self, id: String, grantees: Vec<String>) -> CoreResult<bool> {
        let uuid = Uuid::parse_str(&id)?;
        let peers: Vec<PeerAddress> = grantees
            .iter()
            .map(|g| PeerAddress::parse(g.trim()))
            .collect::<Result<_, _>>()?;
        Ok(self.client.files().revoke(&uuid, &peers).await?)
    }

    pub async fn request_file_copy(&self, host: String, id: String) -> CoreResult<()> {
        let files = self.client.files();
        let entry = files
            .get_entry(&host, &Uuid::parse_str(&id)?)
            .await?
            .ok_or_else(|| err("File missing"))?;
        files.request(&entry.reference).await?;
        Ok(())
    }

    pub async fn rehost_file(&self, host: String, id: String, source_path: String) -> CoreResult<()> {
        let files = self.client.files();
        let entry = files
            .get_entry(&host, &Uuid::parse_str(&id)?)
            .await?
            .ok_or_else(|| err("File missing"))?;
        files.rehost(&entry.reference, Path::new(&source_path)).await?;
        Ok(())
    }

    pub async fn reconcile_files(&self) -> CoreResult<FileReconciliationItem> {
        let rec = self.client.files().reconcile().await?;
        let missing_ids: Vec<String> = rec
            .missing
            .iter()
            .map(|e| e.reference.file_uuid.to_string())
            .collect();
        let unnamed_ids: Vec<String> = rec
            .unnamed
            .iter()
            .map(|f| f.file_uuid.to_string())
            .collect();
        Ok(FileReconciliationItem {
            missing_count: count(missing_ids.len()),
            unnamed_count: count(unnamed_ids.len()),
            missing_ids,
            unnamed_ids,
        })
    }

    pub async fn cleanup_unnamed_files(&self, ids: Vec<String>) -> CoreResult<u32> {
        let uuids: Vec<Uuid> = ids
            .iter()
            .map(|s| Uuid::parse_str(s.trim()))
            .collect::<Result<_, _>>()?;
        if uuids.is_empty() {
            return Ok(0);
        }
        let deleted = self.client.files().delete(&uuids).await?;
        Ok(count(deleted.len()))
    }

    pub async fn download_file(&self, host: String, id: String) -> CoreResult<Vec<u8>> {
        let files = self.client.files();
        let reference = match self.shared_file(&id) {
            Some(reference) => reference,
            None => {
                files
                    .get_entry(&host, &Uuid::parse_str(&id)?)
                    .await?
                    .ok_or_else(|| err("File missing"))?
                    .reference
            }
        };
        check_size(usize::try_from(reference.size).unwrap_or(usize::MAX))?;
        Ok(files.download_bytes(&reference).await?)
    }

    pub async fn set_file_starred(&self, host: String, id: String, starred: bool) -> CoreResult<()> {
        let files = self.client.files();
        let entry = files
            .get_entry(&host, &Uuid::parse_str(&id)?)
            .await?
            .ok_or_else(|| err("File missing"))?;
        files.set_starred(&entry, starred).await?;
        Ok(())
    }

    pub async fn set_file_trashed(&self, host: String, id: String, trashed: bool) -> CoreResult<()> {
        let files = self.client.files();
        let entry = files
            .get_entry(&host, &Uuid::parse_str(&id)?)
            .await?
            .ok_or_else(|| err("File missing"))?;
        files.set_trashed(&entry, trashed).await?;
        Ok(())
    }

    pub async fn boards(&self) -> CoreResult<Vec<SpaceSummary>> {
        let boards = self.client.boards();
        let subs = boards.list_subscriptions().await?;
        let mut out = Vec::with_capacity(subs.len());
        for s in subs {
            let addr = s.board.to_string();
            if s.board.is_private() {
                let view = boards.read_private(&s.board).await.ok();
                let settings = view.as_ref().and_then(|v| v.state.settings.as_ref());
                let title = settings
                    .and_then(|st| st.title().map(str::to_owned))
                    .unwrap_or_else(|| addr.clone());
                let description = settings
                    .and_then(|st| st.description().map(str::to_owned))
                    .unwrap_or_default();
                let count = view
                    .as_ref()
                    .map(|v| v.items.iter().filter(|i| i.depth == 0 && !i.deleted && !i.removed).count() as i64)
                    .unwrap_or(0);
                out.push(SpaceSummary {
                    address: addr,
                    title,
                    description,
                    count,
                    is_group: false,
                });
                continue;
            }
            let info = boards.resolve(&s.board).await.ok();
            let title = info
                .as_ref()
                .and_then(|i| {
                    i.settings
                        .as_ref()
                        .and_then(|st| st.title().map(str::to_owned))
                })
                .unwrap_or_else(|| addr.clone());
            let description = info
                .as_ref()
                .and_then(|i| {
                    i.settings
                        .as_ref()
                        .and_then(|st| st.description().map(str::to_owned))
                })
                .unwrap_or_default();
            let count = info.map(|i| i.posts).unwrap_or(0);
            out.push(SpaceSummary {
                address: addr,
                title,
                description,
                count,
                is_group: false,
            });
        }
        Ok(out)
    }

    pub async fn board_directory(
        &self,
        domain: String,
        query: String,
        page: i64,
    ) -> CoreResult<Vec<SpaceSummary>> {
        let domain = if domain.trim().is_empty() {
            self.client.domain()
        } else {
            domain.trim()
        };
        let q = (!query.trim().is_empty()).then_some(query.trim());
        let rows = self
            .client
            .boards()
            .list_directory(domain, q, page)
            .await?
            .items;
        Ok(rows
            .into_iter()
            .map(|b| {
                let addr = b.board.to_string();
                let title = b
                    .settings
                    .as_ref()
                    .and_then(|s| s.title().map(str::to_owned))
                    .unwrap_or_else(|| addr.clone());
                let description = b
                    .settings
                    .as_ref()
                    .and_then(|s| s.description().map(str::to_owned))
                    .unwrap_or_default();
                SpaceSummary {
                    address: addr,
                    title,
                    description,
                    count: b.posts,
                    is_group: false,
                }
            })
            .collect())
    }

    pub async fn follow_board(&self, address: String, subscribe: bool) -> CoreResult<()> {
        let boards = self.client.boards();
        let space = SpaceAddress::parse(&address)?;
        if subscribe {
            boards.subscribe(&space).await?;
        } else {
            boards.unsubscribe(&space).await?;
        }
        Ok(())
    }

    pub async fn create_board(
        &self,
        name: String,
        title: String,
        description: String,
    ) -> CoreResult<SpaceSummary> {
        let desc = (!description.trim().is_empty()).then_some(description.trim());
        let info = self
            .client
            .boards()
            .create(&name, BoardSettings::community(&title, desc))
            .await?;
        let addr = info.board.to_string();
        let resolved_title = info
            .settings
            .as_ref()
            .and_then(|s| s.title().map(str::to_owned))
            .unwrap_or_else(|| title.clone());
        Ok(SpaceSummary {
            address: addr,
            title: resolved_title,
            description,
            count: info.posts,
            is_group: false,
        })
    }

    pub async fn board_timeline(&self, limit: u32) -> CoreResult<Vec<BoardPost>> {
        let items = self.client.boards().get_timeline(limit as usize).await?;
        Ok(items
            .into_iter()
            .filter(|i| !i.view.deleted && !i.view.removed)
            .map(|i| map_post(i.view, &self.file_refs))
            .collect())
    }

    pub async fn board_posts(
        &self,
        address: String,
        sort: String,
        page: i64,
    ) -> CoreResult<Vec<BoardPost>> {
        let space = SpaceAddress::parse(&address)?;
        let items = if space.is_private() {
            let all = self.client.boards().read_private(&space).await?.items;
            all.into_iter().filter(|p| p.depth == 0).collect()
        } else {
            let sort = match sort.as_str() {
                "Top" => BoardSort::Top,
                "Hot" => BoardSort::Hot,
                _ => BoardSort::New,
            };
            self.client
                .boards()
                .list_posts(&space, sort, page)
                .await?
                .items
        };
        Ok(items
            .into_iter()
            .filter(|p| !p.removed && !p.deleted)
            .map(|p| map_post(p, &self.file_refs))
            .collect())
    }

    pub async fn post_comments(&self, address: String, post_id: String) -> CoreResult<Vec<BoardPost>> {
        let space = SpaceAddress::parse(&address)?;
        let post_uuid = Uuid::parse_str(&post_id)?;
        let items = if space.is_private() {
            self.client
                .boards()
                .read_private(&space)
                .await?
                .items
                .into_iter()
                .filter(|p| {
                    p.depth > 0
                        && (p.item.root_uuid == Some(post_uuid)
                            || p.item.parent_uuid == Some(post_uuid))
                })
                .collect()
        } else {
            self.client.boards().list_comments(&space, &post_uuid).await?
        };
        Ok(items
            .into_iter()
            .filter(|p| !p.removed && !p.deleted)
            .map(|p| map_post(p, &self.file_refs))
            .collect())
    }

    pub async fn write_post(
        &self,
        address: String,
        parent_id: String,
        title: String,
        text: String,
    ) -> CoreResult<()> {
        let boards = self.client.boards();
        let space = SpaceAddress::parse(&address)?;
        if parent_id.trim().is_empty() {
            if title.trim().is_empty() {
                return Err(err("Add a title first"));
            }
            if space.is_private() {
                boards
                    .post_private(
                        &space,
                        title.trim(),
                        (!text.trim().is_empty()).then_some(text.as_str()),
                        vec![],
                    )
                    .await?;
            } else {
                boards
                    .post(
                        &space,
                        title.trim(),
                        (!text.trim().is_empty()).then_some(text.as_str()),
                        vec![],
                    )
                    .await?;
            }
        } else {
            if text.trim().is_empty() {
                return Err(err("Empty comment"));
            }
            let target_uuid = Uuid::parse_str(parent_id.trim())?;
            if space.is_private() {
                let item = boards
                    .read_private(&space)
                    .await?
                    .items
                    .into_iter()
                    .find(|i| i.item.item_uuid == target_uuid)
                    .ok_or_else(|| err("Post missing"))?;
                boards.comment_private(&space, &item, &text).await?;
            } else {
                let item = boards
                    .get_items(&space, &[target_uuid])
                    .await?
                    .pop()
                    .ok_or_else(|| err("Post missing"))?;
                boards.comment(&space, &item, &text).await?;
            }
        }
        Ok(())
    }

    pub async fn vote_item(
        &self,
        address: String,
        item_id: String,
        value: i32,
    ) -> CoreResult<BoardPost> {
        let space = SpaceAddress::parse(&address)?;
        let uuid = Uuid::parse_str(&item_id)?;
        if space.is_private() {
            self.client.boards().vote_private(&space, uuid, value).await?;
            let item = self
                .client
                .boards()
                .read_private(&space)
                .await?
                .items
                .into_iter()
                .find(|i| i.item.item_uuid == uuid)
                .ok_or_else(|| err("Item not found"))?;
            return Ok(map_post(item, &self.file_refs));
        }
        let updated = self.client.boards().vote(&space, uuid, value).await?;
        Ok(map_post(updated, &self.file_refs))
    }

    pub async fn export_post(
        &self,
        address: String,
        post_id: String,
        password: String,
    ) -> CoreResult<Vec<u8>> {
        let pass = (!password.is_empty()).then_some(password.as_str());
        let file = self
            .client
            .archive()
            .post(
                &SpaceAddress::parse(&address)?,
                &Uuid::parse_str(&post_id)?,
                None,
                true,
            )
            .await?;
        Ok(PortableFile::Post(file).to_bytes(pass)?)
    }

    pub async fn bots(&self) -> CoreResult<Vec<BotSummary>> {
        Ok(self
            .client
            .bots()
            .list()
            .await?
            .into_iter()
            .map(|b| BotSummary {
                address: b.address.to_string(),
                created: b.created,
                commands: b.commands.len() as i32,
            })
            .collect())
    }

    pub async fn create_bot(
        &self,
        username: String,
        display_name: String,
        password: String,
    ) -> CoreResult<CreatedBot> {
        let name = (!display_name.trim().is_empty()).then_some(display_name.trim());
        let pass = (!password.is_empty()).then_some(password.as_str());
        let created = self.client.bots().create(username.trim(), name).await?;
        let key = Bots::export(&created.key, pass)?;
        Ok(CreatedBot {
            bot: BotSummary {
                address: created.bot.address.to_string(),
                created: created.bot.created,
                commands: created.bot.commands.len() as i32,
            },
            key,
        })
    }

    pub async fn delete_bot(&self, address: String) -> CoreResult<()> {
        self.client
            .bots()
            .delete(&PeerAddress::parse(&address)?)
            .await?;
        Ok(())
    }

    pub async fn set_discoverable(&self, discoverable: bool) -> CoreResult<()> {
        self.client.set_discoverable(discoverable).await?;
        Ok(())
    }

    async fn map_stacks(&self, stacks: Vec<NotificationStack>) -> Vec<NotificationStackItem> {
        let notifications = self.client.notifications();
        let mut out = Vec::with_capacity(stacks.len());
        for stack in stacks {
            let key = stack.key();
            let unread_count = count(stack.unread());
            let latest_time = stack.entries.first().map_or(0, NotificationEntry::time);
            let mut entries = Vec::with_capacity(stack.entries.len());
            for entry in &stack.entries {
                let answered = notifications.answer_of(entry).await.ok().flatten();
                entries.push(map_notification_item(entry, answered));
            }
            out.push(NotificationStackItem {
                key,
                sender: stack.sender.to_string(),
                thread_id: stack
                    .thread_uuid
                    .map(|u| u.to_string())
                    .unwrap_or_default(),
                muted: stack.muted,
                unread_count,
                latest_time,
                entries,
            });
        }
        out
    }

    async fn all_notification_entries(&self) -> CoreResult<Vec<NotificationEntry>> {
        let notifications = self.client.notifications();
        let mut entries = notifications.list_entries().await.unwrap_or_default();
        entries.extend(notifications.list_alerts());
        Ok(entries)
    }

    fn matches_notification_id(entry: &NotificationEntry, id: &str) -> bool {
        entry.entry.item.item_uuid.to_string() == id || entry.id() == id
    }

    pub async fn sync_notifications(&self) -> CoreResult<Vec<NotificationStackItem>> {
        let notifications = self.client.notifications();
        let stacks = if self.client.is_connected() {
            let _ = notifications.sync_alerts().await;
            match notifications.sync().await {
                Ok(s) => s,
                Err(_) => notifications.list_stacks().await?,
            }
        } else {
            notifications.list_stacks().await?
        };
        Ok(self.map_stacks(stacks).await)
    }

    pub async fn list_notification_stacks(&self) -> CoreResult<Vec<NotificationStackItem>> {
        let stacks = self.client.notifications().list_stacks().await?;
        Ok(self.map_stacks(stacks).await)
    }

    pub async fn unread_notifications(&self) -> CoreResult<u32> {
        let notifications = self.client.notifications();
        let unread_mail = notifications.unread().await.unwrap_or(0);
        let alerts = notifications.list_alerts().len();
        Ok(count(unread_mail.saturating_add(alerts)))
    }

    pub async fn set_notifications_read(&self, ids: Vec<String>, read: bool) -> CoreResult<()> {
        let all = self.all_notification_entries().await?;
        let matched: Vec<NotificationEntry> = all
            .into_iter()
            .filter(|e| ids.iter().any(|id| Self::matches_notification_id(e, id)))
            .collect();
        if matched.is_empty() {
            return Ok(());
        }
        self.client.notifications().set_read(&matched, read).await?;
        Ok(())
    }

    pub async fn delete_notifications(&self, ids: Vec<String>) -> CoreResult<()> {
        let all = self.all_notification_entries().await?;
        let matched: Vec<NotificationEntry> = all
            .into_iter()
            .filter(|e| ids.iter().any(|id| Self::matches_notification_id(e, id)))
            .collect();
        if matched.is_empty() {
            return Ok(());
        }
        self.client.notifications().delete(&matched).await?;
        Ok(())
    }

    pub async fn set_notification_muted(&self, id: String, muted: bool) -> CoreResult<()> {
        let all = self.all_notification_entries().await?;
        let target = all
            .into_iter()
            .find(|e| Self::matches_notification_id(e, &id))
            .ok_or_else(|| err("Notification not found"))?;
        self.client.notifications().set_muted(&target, muted).await?;
        Ok(())
    }

    pub async fn list_alerts(&self, sync: bool) -> CoreResult<Vec<NotificationItem>> {
        let notifications = self.client.notifications();
        if sync && self.client.is_connected() {
            let _ = notifications.sync_alerts().await;
        }
        let alerts = notifications.list_alerts();
        Ok(alerts
            .iter()
            .map(|e| map_notification_item(e, None))
            .collect())
    }

    pub async fn dismiss_alerts(&self, ids: Vec<String>) -> CoreResult<()> {
        let notifications = self.client.notifications();
        let all = notifications.list_alerts();
        let matched: Vec<NotificationEntry> = if ids.is_empty() {
            all
        } else {
            all.into_iter()
                .filter(|e| ids.iter().any(|id| Self::matches_notification_id(e, id)))
                .collect()
        };
        if matched.is_empty() {
            return Ok(());
        }
        notifications.dismiss_alerts(&matched).await?;
        Ok(())
    }

    pub async fn mark_chat_read(&self, chat_id: String) -> CoreResult<()> {
        let trimmed = chat_id.trim();
        if trimmed.is_empty() {
            return Ok(());
        }
        let chats = self.client.chats();
        let notifications = self.client.notifications();
        if let Ok(space) = SpaceAddress::parse(trimmed) {
            let latest = if space.is_private() {
                chats
                    .read_private(&space)
                    .await
                    .ok()
                    .and_then(|v| v.messages.iter().map(|m| m.seq).max())
            } else {
                chats
                    .list_history(&space, None, 1)
                    .await
                    .ok()
                    .and_then(|page| page.iter().map(|m| m.seq).max())
            };
            if let Some(seq) = latest {
                let _ = chats.mark_read(trimmed, seq).await;
            }
            let matching_alerts: Vec<NotificationEntry> = notifications
                .list_alerts()
                .into_iter()
                .filter(|a| {
                    a.content
                        .as_ref()
                        .and_then(|c| c.link.as_ref())
                        .is_some_and(|l| match l.target() {
                            Address::Space(s) => s == &space,
                            _ => false,
                        })
                })
                .collect();
            if !matching_alerts.is_empty() {
                let _ = notifications.dismiss_alerts(&matching_alerts).await;
            }
        } else if let Ok(uuid) = Uuid::parse_str(trimmed) {
            if let Ok(Some(view)) = chats.direct(&uuid).await {
                if let Some(latest) = view.messages.iter().map(|m| m.seq).max() {
                    chats.mark_read(&rsocialbox::objects::direct_chat(&uuid), latest).await?;
                }
            }
        }
        Ok(())
    }

    pub async fn set_chat_muted(&self, chat_id: String, muted: bool) -> CoreResult<()> {
        let trimmed = chat_id.trim();
        if let Ok(uuid) = Uuid::parse_str(trimmed) {
            self.client
                .notifications()
                .set_direct_muted(&uuid, muted)
                .await?;
        } else {
            let space = SpaceAddress::parse(trimmed)?;
            self.client
                .notifications()
                .set_alerts_muted(&space, muted)
                .await?;
        }
        Ok(())
    }

    pub async fn is_chat_muted(&self, chat_id: String) -> CoreResult<bool> {
        let trimmed = chat_id.trim();
        if let Ok(uuid) = Uuid::parse_str(trimmed) {
            Ok(self.client.notifications().is_direct_muted(&uuid).await?)
        } else {
            let space = SpaceAddress::parse(trimmed)?;
            Ok(self.client.notifications().is_alerts_muted(&space).await?)
        }
    }

    pub async fn act_on_notification(&self, id: String, action_id: String) -> CoreResult<()> {
        let all = self.all_notification_entries().await?;
        let target = all
            .into_iter()
            .find(|e| Self::matches_notification_id(e, &id))
            .ok_or_else(|| err("Notification not found"))?;
        let action = target
            .content
            .as_ref()
            .and_then(|c| c.action(action_id.trim()))
            .cloned()
            .ok_or_else(|| err("Action not found on this notification"))?;
        self.client.notifications().act(&target, &action).await?;
        Ok(())
    }

    pub async fn set_push_endpoint(&self, endpoint: Option<String>) -> CoreResult<bool> {
        let cleaned = endpoint
            .as_deref()
            .map(str::trim)
            .filter(|s| !s.is_empty());
        Ok(self.client.set_push(cleaned).await?)
    }

    fn load_matching_identity(&self, key: &[u8], password: &str) -> CoreResult<IdentityFile> {
        let identity =
            IdentityFile::from_bytes(key, (!password.is_empty()).then_some(password))
                .map_err(|_| err("Check the account key file and its passphrase."))?;
        if self.client.address() != Some(&identity.address) {
            return Err(err("Choose the current account’s identity key."));
        }
        Ok(identity)
    }

    pub async fn inspect_link_code(&self, code: String) -> CoreResult<PendingLinkInspection> {
        let trimmed = code.trim();
        let parsed = LinkCode::parse(trimmed)?;
        let req = self.client.read_link(&parsed).await?;
        let safety = crypto_safety_code(&req.identity_key.to_string());
        let fp = device_fingerprint(&req.identity_key);
        let domain = parsed.domain.clone();
        {
            let mut map = locked(&self.pending_links);
            if map.len() >= 64 && !map.contains_key(trimmed) {
                map.clear();
            }
            map.insert(trimmed.to_owned(), (parsed, req));
        }
        Ok(PendingLinkInspection {
            code: trimmed.to_owned(),
            domain,
            safety_code: safety,
            identity_fingerprint: fp,
        })
    }

    pub async fn approve_link_code(
        &self,
        code: String,
        key: Vec<u8>,
        password: String,
    ) -> CoreResult<()> {
        let identity = self.load_matching_identity(&key, &password)?;
        let trimmed = code.trim();
        let cached = locked(&self.pending_links).remove(trimmed);
        let (parsed, req) = match cached {
            Some(entry) => entry,
            None => {
                let parsed = LinkCode::parse(trimmed)?;
                let req = self.client.read_link(&parsed).await?;
                (parsed, req)
            }
        };
        self.client.link_device(&identity, &parsed, &req).await?;
        let _ = self.client.chats().answer_handoffs().await;
        if let Some(history) = self.client.history() {
            let _ = history.answer_handoffs().await;
        }
        Ok(())
    }

    pub async fn export_identity_file(
        &self,
        key: Vec<u8>,
        password: String,
        export_password: String,
    ) -> CoreResult<Vec<u8>> {
        let identity = self.load_matching_identity(&key, &password)?;
        let exported = self.client.export_identity(identity).await?;
        let pass = (!export_password.is_empty()).then_some(export_password.as_str());
        Ok(exported.export(pass)?)
    }

    pub async fn replace_recovery_code_with_key(
        &self,
        key: Vec<u8>,
        password: String,
    ) -> CoreResult<String> {
        let identity = self.load_matching_identity(&key, &password)?;
        let code = self.client.moving().set_recovery_key(&identity).await?;
        Ok(code.to_string())
    }

    pub async fn replace_recovery_code_with_old(&self, old_code: String) -> CoreResult<String> {
        let code = self
            .client
            .moving()
            .replace_recovery_key(old_code.trim())
            .await?;
        Ok(code.to_string())
    }

    pub async fn preview_recovery(&self, code: String) -> CoreResult<RecoveryPreview> {
        let plan = self.client.moving().plan_recovery(code.trim()).await?;
        let current_key = self.client.identity_key().map(|k| k.public_key().clone());
        let mut sessions: Vec<DeviceInfo> = plan
            .state
            .active_sessions()
            .map(|s| DeviceInfo {
                fingerprint: device_fingerprint(&s.signing_key),
                added: s.added,
                current: current_key.as_ref() == Some(&s.signing_key),
            })
            .collect();
        sessions.sort_by_key(|s| (!s.current, std::cmp::Reverse(s.added)));
        let undoable = plan
            .undoable
            .into_iter()
            .map(|e| {
                let kind = match e.kind {
                    AccountLogEntryType::RecoveryKeySet => "Recovery key changed",
                    AccountLogEntryType::Move => "Account moved",
                    AccountLogEntryType::AccountKeyRotate => "Account key rotated",
                    _ => "Account log change",
                };
                UndoableChangeItem {
                    seq: e.seq,
                    kind: kind.into(),
                    address: e.address.to_string(),
                    time: e.time,
                }
            })
            .collect();
        Ok(RecoveryPreview {
            address: plan.state.address().to_string(),
            origin: plan.state.origin().to_string(),
            current_seq: plan.state.seq(),
            replaced_at: plan.replaced_at,
            undoable,
            active_sessions: sessions,
        })
    }

    async fn resolve_revoke_keys(&self, fingerprints: &[String]) -> CoreResult<Vec<TypedKey>> {
        if fingerprints.is_empty() {
            return Ok(Vec::new());
        }
        let state = self.client.fetch_own_state().await?;
        let mut out = Vec::new();
        for fp in fingerprints {
            let matched = state
                .active_sessions()
                .find(|s| device_fingerprint(&s.signing_key) == *fp)
                .ok_or_else(|| err("One of the selected sessions is no longer active. Refresh and try again."))?;
            out.push(matched.signing_key.clone());
        }
        Ok(out)
    }

    async fn finish_transition(
        &self,
        new_client: SocialboxClient,
        identity: IdentityFile,
        seal_password: String,
        directory: String,
    ) -> CoreResult<AccountTransitionResult> {
        let new_address = new_client
            .address()
            .cloned()
            .unwrap_or_else(|| identity.address.clone());
        let exported = new_client
            .export_identity(identity.clone())
            .await
            .unwrap_or(identity);
        let pass = (!seal_password.is_empty()).then_some(seal_password.as_str());
        let identity_key = exported.export(pass)?;

        // Release old history, active transfers and directory locks before opening the transitioned account.
        self.active_transfers.cancel("");
        self.keeper.stop().await;
        close_history(&self.client).await;
        self.client.close();
        self.keeper.release();

        let lock = match lock_account(&directory, &new_address).await {
            Ok(lock) => lock,
            Err(e) => {
                new_client.close();
                return Err(e);
            }
        };
        let account = attach_new(new_client.clone(), &directory, lock).await?;

        // Reconcile sync state, contacts, relationships, active sessions, files and history on the transitioned account.
        let _ = new_client.sync().pull().await;
        let _ = new_client.contacts().check_relationships(true).await;
        let reconciled_contacts = new_client
            .contacts()
            .list()
            .await
            .map(|c| count(c.len()))
            .unwrap_or(0);
        let reconciled_sessions = new_client
            .fetch_own_state()
            .await
            .map(|st| count(st.active_sessions().count()))
            .unwrap_or(1);
        let _ = new_client.files().list_entries().await;
        let _ = new_client.chats().sync_direct().await;
        let _ = new_client.chats().complete_handoffs().await;
        if let Some(history) = new_client.history() {
            let _ = history.complete_handoffs().await;
        }

        Ok(AccountTransitionResult {
            account,
            identity_key,
            new_address: new_address.to_string(),
            reconciled_contacts,
            reconciled_sessions,
        })
    }

    #[allow(clippy::too_many_arguments)]
    pub async fn recover_same_server(
        &self,
        code: String,
        key: Vec<u8>,
        password: String,
        seal_password: String,
        override_from: Option<i64>,
        revoke_fingerprints: Vec<String>,
        directory: String,
        questions: Arc<dyn Questions>,
    ) -> CoreResult<AccountTransitionResult> {
        let identity =
            IdentityFile::from_bytes(&key, (!password.is_empty()).then_some(password.as_str()))
                .map_err(|_| err("Check the account key file and its passphrase."))?;
        let revoke = self.resolve_revoke_keys(&revoke_fingerprints).await?;
        let override_idx = match override_from {
            Some(v) if v < 0 => return Err(err("Invalid recovery rollback sequence.")),
            Some(v) => Some(usize::try_from(v).map_err(|_| err("Invalid recovery rollback sequence."))?),
            None => None,
        };
        let addr = self
            .client
            .address()
            .cloned()
            .unwrap_or_else(|| identity.address.clone());
        let handler = SessionChallenges::new(&addr, questions);
        let recovered = self
            .client
            .moving()
            .recover_here(
                code.trim(),
                &identity,
                override_idx,
                &revoke,
                Some(handler.as_ref()),
            )
            .await?;
        self.finish_transition(recovered.client, recovered.identity, seal_password, directory)
            .await
    }

    #[allow(clippy::too_many_arguments)]
    pub async fn recover_to_new_server(
        &self,
        code: String,
        key: Vec<u8>,
        password: String,
        seal_password: String,
        new_address: String,
        override_from: Option<i64>,
        revoke_fingerprints: Vec<String>,
        directory: String,
        questions: Arc<dyn Questions>,
    ) -> CoreResult<AccountTransitionResult> {
        let identity =
            IdentityFile::from_bytes(&key, (!password.is_empty()).then_some(password.as_str()))
                .map_err(|_| err("Check the account key file and its passphrase."))?;
        let target = PeerAddress::parse(new_address.trim())?;
        if self.client.address().is_some_and(|a| a.domain() == target.domain()) {
            return Err(err("Choose an address on a different server."));
        }
        let revoke = self.resolve_revoke_keys(&revoke_fingerprints).await?;
        let override_idx = match override_from {
            Some(v) if v < 0 => return Err(err("Invalid recovery rollback sequence.")),
            Some(v) => Some(usize::try_from(v).map_err(|_| err("Invalid recovery rollback sequence."))?),
            None => None,
        };
        let handler = SessionChallenges::new(&target, questions);
        let recovered = self
            .client
            .moving()
            .recover(
                code.trim(),
                &identity,
                target,
                override_idx,
                &revoke,
                handler,
            )
            .await?;
        self.finish_transition(recovered.client, recovered.identity, seal_password, directory)
            .await
    }

    pub async fn move_account(
        &self,
        key: Vec<u8>,
        password: String,
        seal_password: String,
        new_address: String,
        directory: String,
        questions: Arc<dyn Questions>,
    ) -> CoreResult<AccountTransitionResult> {
        let identity = self.load_matching_identity(&key, &password)?;
        let target = PeerAddress::parse(new_address.trim())?;
        if identity.address.domain() == target.domain() {
            return Err(err("Choose an address on a different server."));
        }
        let handler = SessionChallenges::new(&target, questions);
        let moved_identity = identity.moved_to(target.clone());
        let moved_client = self
            .client
            .moving()
            .move_to(&identity, target, handler)
            .await?;
        self.finish_transition(moved_client, moved_identity, seal_password, directory)
            .await
    }

    pub async fn rotate_account_key(
        &self,
        key: Vec<u8>,
        password: String,
        seal_password: String,
        current_account_password: String,
    ) -> CoreResult<Vec<u8>> {
        let current = self.load_matching_identity(&key, &password)?;
        let next = current.next();
        self.client.rotate_account_key(&current, &next).await?;
        // Key rotation is irreversible once accepted on the server; never discard `next`
        // if password re-keying fails afterward.
        if !current_account_password.is_empty() {
            let _ = self
                .client
                .renew_password(&current_account_password, &current)
                .await;
        }
        let exported = self
            .client
            .export_identity(next.clone())
            .await
            .unwrap_or(next);
        let pass = (!seal_password.is_empty()).then_some(seal_password.as_str());
        Ok(exported.export(pass)?)
    }

    pub async fn rotate_root_secret(&self) -> CoreResult<i64> {
        let head = self.client.rotate_root_secret(&[]).await?;
        Ok(head.seq)
    }

    pub async fn disconnect(&self) -> CoreResult<()> {
        self.active_transfers.cancel("");
        self.keeper.stop().await;
        close_history(&self.client).await;
        self.client.close();
        self.keeper.release();
        Ok(())
    }

    pub async fn sign_out(&self) -> CoreResult<()> {
        self.active_transfers.cancel("");
        self.keeper.stop().await;
        close_history(&self.client).await;
        let closed = self.client.close_session().await;
        self.keeper.release();
        Ok(closed?)
    }
}

impl AccountInner {
    async fn sync_direct(&self) -> CoreResult<()> {
        let _syncing = restore_direct(&self.client, &self.keeper.restored).await?;
        if keep_direct(&self.client).await? {
            self.client.chats().sync_direct().await?;
        }
        Ok(())
    }

    fn shared_file(&self, id: &str) -> Option<FileReference> {
        locked(&self.file_refs).get(id).cloned()
    }

    async fn find_mail(&self, id: &str) -> CoreResult<MailboxEntry> {
        let mail = self.client.inbox();
        if let Some(entry) = mail.list_entries().await.into_iter().find(|m| m.state_name() == id) {
            return Ok(entry);
        }
        mail.list_kept_entries().await?.into_iter().find(|m| m.state_name() == id)
            .ok_or_else(|| err("Message missing"))
    }
}

fn map_file_entry(f: rsocialbox::objects::FileEntry) -> FileItem {
    FileItem {
        id: f.reference.file_uuid.to_string(),
        host: f.reference.host().to_owned(),
        name: f.reference.name,
        size: f.reference.size,
        content_type: f.reference.content_type,
        starred: f.starred,
        trashed: f.trashed.is_some(),
        folder_id: f.folder_uuid.map(|u| u.to_string()).unwrap_or_default(),
    }
}

/// Only the recorder's fixed 16 kHz mono PCM format is eligible for voice-note metadata.
fn voice_duration_ms(wave: &[u8]) -> CoreResult<i64> {
    const RATE: usize = 32_000;
    let bytes = wave.len().saturating_sub(44);
    if !(RATE / 4..=RATE * 120).contains(&bytes)
        || !bytes.is_multiple_of(2)
        || &wave[..4] != b"RIFF"
        || wave[4..8] != ((bytes + 36) as u32).to_le_bytes()
        || &wave[8..16] != b"WAVEfmt "
        || wave[16..24] != [16, 0, 0, 0, 1, 0, 1, 0]
        || wave[24..28] != 16_000u32.to_le_bytes()
        || wave[28..32] != (RATE as u32).to_le_bytes()
        || wave[32..36] != [2, 0, 16, 0]
        || &wave[36..40] != b"data"
        || wave[40..44] != (bytes as u32).to_le_bytes()
    {
        return Err(err("Invalid voice recording."));
    }
    Ok((bytes / 32) as i64)
}

fn guess_mime(name: &str) -> String {
    let ext = Path::new(name)
        .extension()
        .and_then(|e| e.to_str())
        .map(|s| s.to_ascii_lowercase())
        .unwrap_or_default();
    match ext.as_str() {
        "png" => "image/png",
        "jpg" | "jpeg" => "image/jpeg",
        "gif" => "image/gif",
        "webp" => "image/webp",
        "bmp" => "image/bmp",
        "jxl" => "image/jxl",
        "mp4" => "video/mp4",
        "webm" => "video/webm",
        "mov" => "video/quicktime",
        "mp3" => "audio/mpeg",
        "ogg" | "opus" => "audio/ogg",
        "wav" => "audio/wav",
        "flac" => "audio/flac",
        "pdf" => "application/pdf",
        "txt" | "md" => "text/plain",
        "json" => "application/json",
        _ => "application/octet-stream",
    }
    .into()
}

#[cfg(test)]
mod tests {
    use super::*;

    struct Answers(Mutex<Vec<&'static str>>, Mutex<Vec<(QuestionKind, bool)>>);

    #[async_trait::async_trait]
    impl Questions for Answers {
        async fn answer(&self, question: ServerQuestion) -> Option<String> {
            match question.kind {
                QuestionKind::Document => return Some(String::new()),
                QuestionKind::ProfileField => return Some("Test User".to_owned()),
                _ => {}
            }
            locked(&self.1).push((question.kind, question.refused));
            locked(&self.0).pop().map(str::to_owned)
        }
    }

    fn answers(last_first: &[&'static str]) -> Arc<Answers> {
        Arc::new(Answers(Mutex::new(last_first.to_vec()), Mutex::default()))
    }

    #[test]
    #[ignore = "needs the test servers"]
    fn portable_backup_preserves_records_beyond_display_limits() {
        use rsocialbox::files::archive::ArchiveRecord;

        let mocks = std::env::var("SOCIALBOX_E2E_DNS_MOCKS").unwrap();
        assert!(Path::new(&mocks).is_file());
        let root = tempfile::tempdir().unwrap();
        let path = |name: &str| root.path().join(name).to_string_lossy().into_owned();
        let pass = "portable backup test";
        let rt = runtime();
        let owner = rt.block_on(async {
            let new = prepare_registration(
                format!("history{}@coffee.com", now_ms()),
                path("original"),
                mocks.clone(),
                ConnectionPrefs::default(),
            ).await.unwrap();
            complete_registration(
                new.key, new.recovery, path("original"), mocks.clone(),
                ConnectionPrefs::default(), answers(&[]),
            ).await.unwrap()
        });
        // Separate fixture archives keep synthetic records out of the live event streams.
        let streams = [("public-test", 501_i64), ("direct-test", 5001_i64)];
        let history = owner.inner.client.history().unwrap();
        for (name, count) in streams {
            for i in 1..=count {
                let record = ArchiveRecord::of(&format!("entry-{i}"), name, i, &i).unwrap();
                history.append(name, record, vec![]).unwrap();
            }
        }
        drop(history);
        let target = path("full.sbbackup");
        let saved = owner.write_backup_file(target.clone(), pass.into()).unwrap();
        for (name, _) in streams {
            assert!(saved.archives.iter().any(|s| s == name));
        }
        rt.block_on(owner.disconnect()).unwrap();
        let backup = backups::open_backup_file(target.clone(), path(""), pass.into()).unwrap();
        let restored = rt.block_on(resume_session(
            backup.session_bytes().unwrap(), pass.into(), path("restored"),
            mocks, ConnectionPrefs::default(),
        )).unwrap();
        assert!(backup.merge(restored.clone(), pass.into()).unwrap() >= 5502);
        assert_eq!(backup.merge(restored.clone(), pass.into()).unwrap(), 0);
        let history = restored.inner.client.history().unwrap();
        for (name, count) in streams {
            history.with_archive(name, |archive| {
                let records = archive.latest()?;
                assert_eq!(records.len(), count as usize);
                for i in [1, count] {
                    assert_eq!(archive.get(&format!("entry-{i}"))?.unwrap().object::<i64>()?, Some(i));
                }
                Ok(())
            }).unwrap();
        }
        drop(history);
        rt.block_on(restored.sign_out()).unwrap();
        let file = File::options().write(true).open(&target).unwrap();
        file.set_len(file.metadata().unwrap().len() - 1).unwrap();
        drop(file);
        assert!(backups::open_backup_file(target, path(""), pass.into()).is_err());
    }

    struct PingBot;

    impl rsocialbox::BotHandler for PingBot {
        fn on_command(
            &self,
            command: rsocialbox::client::bot::BotCommandCall,
        ) -> rsocialbox::BoxFuture<'_, rsocialbox::Result<()>> {
            Box::pin(async move {
                if command.name == "ping" {
                    command.reply(&format!("pong {}", command.arguments)).await?;
                }
                Ok(())
            })
        }
    }

    async fn expect_pong(account: &Account, chat: &str, argument: &str) {
        let reply = format!("pong {argument}");
        tokio::time::timeout(std::time::Duration::from_secs(45), async {
            loop {
                let messages = account.messages(chat.to_owned()).await.unwrap();
                if messages.iter().any(|m| !m.mine && m.text == reply) {
                    break;
                }
                tokio::time::sleep(std::time::Duration::from_millis(500)).await;
            }
        })
        .await
        .unwrap_or_else(|_| panic!("bot did not send {reply}"));
    }

    #[test]
    #[ignore = "needs the test servers"]
    fn bot_answers_direct_commands_across_a_disconnect() {
        let mocks = std::env::var("SOCIALBOX_E2E_DNS_MOCKS").expect("missing test resolver");
        assert!(std::path::Path::new(&mocks).is_file());
        let root = tempfile::tempdir().unwrap();
        let dir = root.path().join("owner").to_string_lossy().into_owned();
        let stamp = now_ms();
        runtime().block_on(async {
            let prefs = ConnectionPrefs::default();
            let new = prepare_registration(
                format!("owner{stamp}@coffee.com"), dir.clone(), mocks.clone(), prefs.clone(),
            )
            .await
            .unwrap();
            let owner = complete_registration(
                new.key, new.recovery, dir, mocks.clone(), prefs, answers(&[]),
            )
            .await
            .unwrap();
            let password = "test bot key";
            let created = owner
                .create_bot(format!("ping{stamp}bot"), "Ping".into(), password.into())
                .await
                .unwrap();
            let address = created.bot.address;
            owner
                .bot_set_features(address.clone(), vec!["direct_chats".into()])
                .await
                .unwrap();
            owner
                .bot_set_commands(
                    address.clone(),
                    vec![bots_ext::BotCommandItem {
                        command: "ping".into(),
                        description: "Reply with pong".into(),
                    }],
                )
                .await
                .unwrap();
            let key = Bots::load(&created.key, Some(password)).unwrap();
            let bot = rsocialbox::SocialboxBot::builder(key, PingBot)
                .resolver(build_resolver("", "", &mocks).unwrap())
                .history(root.path().join("bot"))
                .start()
                .await
                .unwrap();
            let chat = owner.start_chat(address.clone()).await.unwrap().id;
            owner.send_text(chat.clone(), "/ping online".into(), String::new()).await.unwrap();
            expect_pong(&owner, &chat, "online").await;

            let connection = bot.client();
            connection.close();
            assert!(!connection.is_connected());
            owner.send_text(chat.clone(), "/ping missed".into(), String::new()).await.unwrap();
            expect_pong(&owner, &chat, "missed").await;
            assert!(bot.client().is_connected());
            owner.send_text(chat.clone(), "/ping back".into(), String::new()).await.unwrap();
            expect_pong(&owner, &chat, "back").await;
            bot.close().await;
            owner.delete_bot(address).await.unwrap();
            owner.sign_out().await.unwrap();
        });
    }

    /// Run it with `--ignored` and SOCIALBOX_E2E_DNS_MOCKS set.
    #[test]
    #[ignore = "needs the test servers"]
    fn account_password_is_asked_for_until_it_is_right() {
        let mocks = std::env::var("SOCIALBOX_E2E_DNS_MOCKS").expect("SOCIALBOX_E2E_DNS_MOCKS is not set");
        let directory = std::env::temp_dir().join(format!("socialapp-password-{}", std::process::id()));
        let dir = directory.to_string_lossy().into_owned();
        let address = format!("pass{}@coffee.com", std::process::id());
        runtime().block_on(async {
            let new = prepare_registration(address, dir.clone(), mocks.clone(), ConnectionPrefs::default())
                .await
                .unwrap();
            let none = answers(&[]);
            let account = complete_registration(
                new.key.clone(),
                new.recovery,
                dir.clone(),
                mocks.clone(),
                ConnectionPrefs::default(),
                none.clone(),
            )
            .await
            .unwrap();
            assert!(account.inner.client.set_password("right").await.unwrap());
            account.sign_out().await.unwrap();

            let asked = answers(&["right", "wrong"]);
            let account = sign_in(
                new.key.clone(),
                String::new(),
                dir.clone(),
                mocks.clone(),
                ConnectionPrefs::default(),
                asked.clone(),
            )
            .await
            .unwrap();
            assert_eq!(
                *locked(&asked.1),
                [(QuestionKind::Password, false), (QuestionKind::Password, true)]
            );
            account.sign_out().await.unwrap();
            assert!(sign_in(
                new.key,
                String::new(),
                dir,
                mocks,
                ConnectionPrefs::default(),
                answers(&[]),
            )
            .await
            .is_err());
        });
        let _ = std::fs::remove_dir_all(directory);
    }

    struct InviteAnswers(String);

    #[async_trait::async_trait]
    impl Questions for InviteAnswers {
        async fn answer(&self, question: ServerQuestion) -> Option<String> {
            match question.kind {
                QuestionKind::Document => Some(String::new()),
                QuestionKind::Invitation => Some(self.0.clone()),
                QuestionKind::ProfileField => Some("Alice".to_owned()),
                _ => None,
            }
        }
    }

    #[test]
    #[ignore = "needs the test servers"]
    fn cross_server_move_to_teapot_reconciles_contacts() {
        use rsocialbox::client::SessionIdentity;
        use rsocialbox::crypto::{KexKeyPair, SigningKeyPair};

        let mocks = std::env::var("SOCIALBOX_E2E_DNS_MOCKS")
            .expect("SOCIALBOX_E2E_DNS_MOCKS is not set");
        let root = std::env::temp_dir().join(format!("socialapp-move-{}", now_ms()));
        let dir_alice = root.join("alice").to_string_lossy().into_owned();
        let dir_bob = root.join("bob").to_string_lossy().into_owned();
        let dir_moved = root.join("moved").to_string_lossy().into_owned();
        let dir_admin = root.join("admin").to_string_lossy().into_owned();
        let stamp = now_ms();
        let alice_addr = format!("mva{stamp}@coffee.com");
        let bob_addr = format!("mvb{stamp}@coffee.com");
        let moved_addr = format!("mvt{stamp}@teapot.com");

        runtime().block_on(async {
            // Mint a teapot.com test invitation via the isolated test administrator
            let resolver = build_resolver(&dir_admin, "", &mocks).unwrap();
            let seed = |purpose: &str| {
                rsocialbox::crypto::hash(
                    format!("socialbox test administrator teapot.com {purpose}").as_bytes(),
                )
            };
            let admin_addr = PeerAddress::new("keeper", "teapot.com").unwrap();
            let mut admin_id = IdentityFile::generate(admin_addr.clone());
            admin_id.account_key = SigningKeyPair::from_seed(&seed("account"));
            let admin_pw = "the keeper of the test servers";
            let connect_admin = || {
                let r = resolver.clone();
                let id = admin_id.clone();
                let a = admin_addr.clone();
                async move {
                    struct Pw(&'static str);
                    impl ChallengeHandler for Pw {
                        fn answer<'a>(&'a self, ch: &'a Challenge) -> BoxFuture<'a, Option<String>> {
                            let pw = self.0;
                            Box::pin(async move {
                                match ch.flag {
                                    SessionFlag::VerPassword | SessionFlag::SetPassword => Some(pw.to_owned()),
                                    SessionFlag::SetDisplayName => Some("Keeper".to_owned()),
                                    SessionFlag::VerPrivacyPolicy
                                    | SessionFlag::VerTermsOfService
                                    | SessionFlag::VerCommunityGuidelines => Some(String::new()),
                                    _ => None,
                                }
                            })
                        }
                    }
                    SocialboxClient::builder()
                        .resolver(r)
                        .identity(id)
                        .session(SessionIdentity {
                            address: a,
                            signing_key: SigningKeyPair::from_seed(&seed("session")),
                            kex_key: KexKeyPair::from_seed(&seed("encryption")),
                        })
                        .recovery_key(
                            SigningKeyPair::from_seed(&seed("recovery"))
                                .public_key()
                                .clone(),
                        )
                        .challenge_handler(Arc::new(Pw(admin_pw)))
                        .connect()
                        .await
                        .unwrap()
                }
            };
            let mut keeper = connect_admin().await;
            if !keeper.management().is_available().await.unwrap() {
                keeper.set_password(admin_pw).await.unwrap();
                keeper.close();
                keeper = connect_admin().await;
            }
            let invite = keeper.invitations().create(Some(1), None).await.unwrap().code;
            keeper.close();

            // Register Alice & Bob on coffee.com, add Bob as Alice's contact
            let default_q: Arc<dyn Questions> = Arc::new(InviteAnswers(String::new()));
            let alice_reg = prepare_registration(alice_addr.clone(), dir_alice.clone(), mocks.clone(), ConnectionPrefs::default()).await.unwrap();
            let bob_reg = prepare_registration(bob_addr.clone(), dir_bob.clone(), mocks.clone(), ConnectionPrefs::default()).await.unwrap();
            let alice = complete_registration(alice_reg.key.clone(), alice_reg.recovery, dir_alice.clone(), mocks.clone(), ConnectionPrefs::default(), default_q.clone()).await.unwrap();
            let bob = complete_registration(bob_reg.key, bob_reg.recovery, dir_bob.clone(), mocks.clone(), ConnectionPrefs::default(), default_q).await.unwrap();
            alice.set_discoverable(true).await.unwrap();
            bob.set_discoverable(true).await.unwrap();
            // Exchange mutual contacts so both sides hold each other before the move
            alice.request_contact(bob_addr.clone()).await.unwrap();
            let bob_reqs = bob.mailbox("All".into()).await.unwrap();
            for m in bob_reqs {
                if bob.open_mail(m.id.clone()).await.is_ok_and(|d| d.kind == "contact_request") {
                    bob.answer_invite(m.id, true).await.unwrap();
                    break;
                }
            }
            bob.request_contact(alice_addr.clone()).await.unwrap();
            let alice_reqs = alice.mailbox("All".into()).await.unwrap();
            for m in alice_reqs {
                if alice.open_mail(m.id.clone()).await.is_ok_and(|d| d.kind == "contact_request") {
                    alice.answer_invite(m.id, true).await.unwrap();
                    break;
                }
            }

            // Move Alice from coffee.com -> teapot.com using Account::move_account
            let move_q: Arc<dyn Questions> = Arc::new(InviteAnswers(invite));
            let moved = alice
                .move_account(alice_reg.key, String::new(), String::new(), moved_addr.clone(), dir_moved, move_q)
                .await
                .unwrap();
            assert_eq!(moved.new_address, moved_addr);
            assert_eq!(moved.account.profile().address, moved_addr);
            assert!(moved.reconciled_contacts >= 1);
            assert!(!moved.identity_key.is_empty());
            let contacts = moved.account.contacts().await.unwrap();
            assert!(contacts.iter().any(|c| c.address == bob_addr));
            moved.account.set_discoverable(true).await.unwrap();

            // Bob reconciles Alice's verified move via contacts().resolve_fresh(..., true)
            let bob_sees = bob
                .inner
                .client
                .contacts()
                .resolve_fresh(&PeerAddress::parse(&alice_addr).unwrap(), true)
                .await
                .unwrap();
            assert_eq!(bob_sees.address().to_string(), moved_addr);

            moved.account.sign_out().await.unwrap();
            bob.sign_out().await.unwrap();
        });
        let _ = std::fs::remove_dir_all(root);
    }
}
