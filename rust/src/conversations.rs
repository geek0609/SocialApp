use super::{Account, ChatMessage, CoreResult, SpaceAddress, Uuid, err, map_message, on_rt};
use rsocialbox::objects::{direct_chat, parse_direct_chat};

fn sync_name(id: &str) -> String {
    Uuid::parse_str(id).map(|uuid| direct_chat(&uuid)).unwrap_or_else(|_| id.to_owned())
}

#[derive(uniffi::Record)]
pub struct ConversationDraft {
    pub text: String,
    pub reply: String,
}

#[derive(uniffi::Record)]
pub struct HistoryPage {
    pub messages: Vec<ChatMessage>,
    pub before: i64,
}

#[uniffi::export]
impl Account {
    pub async fn pinned_chats(&self) -> CoreResult<Vec<String>> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let mut pins: Vec<_> = client.chats().list_pinned().await?.into_iter().collect();
            pins.sort_by_key(|(_, time)| std::cmp::Reverse(*time));
            Ok(pins.into_iter().map(|(id, _)| parse_direct_chat(&id).map(|uuid| uuid.to_string()).unwrap_or(id)).collect())
        }).await
    }

    pub async fn pin_conversation(&self, id: String, pinned: bool) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let name = sync_name(&id);
            if pinned { client.chats().pin_chat(&name).await?; }
            else { client.chats().unpin_chat(&name).await?; }
            Ok(())
        }).await
    }

    pub async fn chat_draft(&self, id: String) -> CoreResult<Option<ConversationDraft>> {
        let client = self.inner.client.clone();
        on_rt(async move {
            Ok(client.chats().get_draft(&sync_name(&id)).await?.map(|draft| ConversationDraft {
                text: draft.text.unwrap_or_default(),
                reply: draft.reply_to_uuid.map(|uuid| uuid.to_string()).unwrap_or_default(),
            }))
        }).await
    }

    pub async fn save_chat_draft(&self, id: String, text: String, reply: String) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let target = if reply.is_empty() { None } else { Some(Uuid::parse_str(&reply)?) };
            client.chats().save_draft(&sync_name(&id), &text, target).await?;
            Ok(())
        }).await
    }

    pub async fn close_direct_chat(&self, id: String) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            client.chats().close_direct(&Uuid::parse_str(&id)?).await?;
            Ok(())
        }).await
    }

    pub async fn send_read_receipt(&self, id: String, message: String) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            client.chats().mark_read_direct(&Uuid::parse_str(&id)?, Uuid::parse_str(&message)?).await?;
            Ok(())
        }).await
    }

    pub async fn group_history(&self, id: String, before: i64) -> CoreResult<HistoryPage> {
        let inner = self.inner.clone();
        on_rt(async move {
            let space = SpaceAddress::parse(&id)?;
            let mut rows = inner.client.chats().list_history(&space, (before > 0).then_some(before), 100).await?;
            rows.sort_by_key(|row| row.seq);
            let cursor = rows.first().map_or(0, |row| row.seq);
            if before > 0 && cursor >= before { return Err(err("The server repeated the same history page.")); }
            let messages = rows.into_iter().filter_map(|row| map_message(row, inner.client.address(), &inner.file_refs)).collect();
            Ok(HistoryPage { messages, before: cursor })
        }).await
    }
}
