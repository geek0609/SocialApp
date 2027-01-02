use crate::runtime::{count, device_fingerprint, err, on_rt, CoreResult};
use crate::session::parse_document;
use crate::types::*;
use crate::{Account, AccountInner};
use rsocialbox::files::IdentityFile;
use rsocialbox::objects::stream;
use std::sync::Arc;
use std::time::Duration;

#[uniffi::export]
impl Account {
    pub async fn wait_updates(
        &self,
        after_seq: u64,
        timeout_ms: u32,
    ) -> CoreResult<Vec<AccountDelta>> {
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
            let session_lifetime_secs = client
                .session_lifetime()
                .await
                .map(|ms| ms / 1000)
                .unwrap_or(0);
            let resolver = client.resolver();
            let host_key_changes = resolver
                .changed_domains()
                .into_iter()
                .filter_map(|domain| {
                    resolver
                        .host_key_change(&domain)
                        .map(|c| HostKeyChangeInfo {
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
            let current = client
                .identity_key()
                .ok_or_else(|| err("Sign in again."))?
                .public_key();
            let mut rows: Vec<_> = state
                .active_sessions()
                .map(|s| DeviceInfo {
                    fingerprint: device_fingerprint(&s.signing_key),
                    added: s.added,
                    current: &s.signing_key == current,
                })
                .collect();
            rows.sort_by_key(|s| (!s.current, std::cmp::Reverse(s.added)));
            Ok(rows)
        })
        .await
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
            let identity =
                IdentityFile::from_bytes(&key, (!password.is_empty()).then_some(password.as_str()))
                    .map_err(|_| err("Check the account key file and its passphrase."))?;
            client.invalidate_own_state();
            let state = client.fetch_own_state().await?;
            if client.address() != Some(&identity.address)
                || state.account_key() != Some(identity.account_key.public_key())
            {
                return Err(err("Choose the current account’s identity key."));
            }
            let target = state
                .active_sessions()
                .find(|s| device_fingerprint(&s.signing_key) == fingerprint)
                .ok_or_else(|| err("This session is no longer active."))?;
            let current = client.identity_key().ok_or_else(|| err("Sign in again."))?;
            if &target.signing_key == current.public_key() {
                return Err(err("Use Sign out on this device."));
            }
            client
                .revoke_session(&identity, &target.signing_key, compromised)
                .await?;
            Ok(())
        })
        .await
    }

    pub async fn set_discoverable(&self, discoverable: bool) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.set_discoverable(discoverable).await }).await
    }
}

impl AccountInner {
    pub async fn set_discoverable(&self, discoverable: bool) -> CoreResult<()> {
        self.client.set_discoverable(discoverable).await?;
        Ok(())
    }
}
