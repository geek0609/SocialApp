use crate::mapping::map_notification_item;
use crate::runtime::{count, err, on_rt, CoreResult};
use crate::types::*;
use crate::{Account, AccountInner};
use rsocialbox::client::notifications::{NotificationEntry, NotificationStack};
use rsocialbox::objects::{Address, SpaceAddress};
use uuid::Uuid;

#[uniffi::export]
impl Account {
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
}

impl AccountInner {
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
                thread_id: stack.thread_uuid.map(|u| u.to_string()).unwrap_or_default(),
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
        self.client
            .notifications()
            .set_muted(&target, muted)
            .await?;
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
                    chats
                        .mark_read(&rsocialbox::objects::direct_chat(&uuid), latest)
                        .await?;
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
        let cleaned = endpoint.as_deref().map(str::trim).filter(|s| !s.is_empty());
        Ok(self.client.set_push(cleaned).await?)
    }
}
