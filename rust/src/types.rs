use crate::Account;
use std::sync::Arc;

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

#[derive(Debug, Clone, uniffi::Record)]
pub struct DeviceInfo {
    pub fingerprint: String,
    pub added: i64,
    pub current: bool,
}
