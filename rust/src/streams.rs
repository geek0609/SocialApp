use crate::runtime::{err, locked, CoreResult, HISTORY_RETRY, KEPT_DIRECT_EVENTS};
use crate::types::AccountDelta;
use rsocialbox::client::history::LocalHistory;
use rsocialbox::client::StreamUpdate;
use rsocialbox::objects::{stream, UpdateCursor};
use rsocialbox::protocol::now_ms;
use rsocialbox::SocialboxClient;
use std::collections::VecDeque;
use std::fs::File;
use std::sync::{Arc, Mutex};
use std::time::{Duration, Instant};
use tokio::sync::Notify;
use tokio::task::JoinHandle;

pub(crate) const DELTA_CAPACITY: usize = 128;

struct DeltaState {
    next_seq: u64,
    items: VecDeque<AccountDelta>,
    closed: bool,
    last_synced_ms: i64,
}

pub(crate) struct DeltaHub {
    state: Mutex<DeltaState>,
    notify: Notify,
}

impl DeltaHub {
    pub(crate) fn new() -> Self {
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

    pub(crate) fn publish(&self, kind: &str, stream_name: String, cursor: i64, reset: bool) {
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

    pub(crate) fn last_synced_ms(&self) -> i64 {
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
                let latest = st
                    .items
                    .back()
                    .map(|d| d.seq)
                    .unwrap_or(st.next_seq.saturating_sub(1));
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

    pub(crate) async fn wait_after(&self, after_seq: u64, timeout: Duration) -> Vec<AccountDelta> {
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
pub(crate) struct Keeper {
    task: Mutex<Option<JoinHandle<()>>>,
    lock: Mutex<Option<File>>,
    pub(crate) hub: Arc<DeltaHub>,
    /// Whether this run read the kept direct events back yet. Held while syncing, so syncs do not overlap.
    pub(crate) restored: Arc<tokio::sync::Mutex<bool>>,
}

impl Keeper {
    pub(crate) fn start(client: SocialboxClient, history: LocalHistory, lock: File) -> Self {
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

    pub(crate) async fn stop(&self) {
        self.hub.close();
        let task = locked(&self.task).take();
        if let Some(task) = task {
            task.abort();
            let _ = task.await;
        }
    }

    pub(crate) fn release(&self) {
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

pub(crate) fn classify_stream(name: &str) -> &'static str {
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

pub(crate) async fn keep_streams(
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
pub(crate) async fn restore_direct<'a>(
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
pub(crate) async fn keep_direct(client: &SocialboxClient) -> CoreResult<bool> {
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
