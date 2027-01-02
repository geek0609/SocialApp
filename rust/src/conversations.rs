use super::{
    err, map_message, on_rt, Account, ChatAttachment, ChatMessage, Conversation, CoreResult,
    PeerAddress, SpaceAddress, Uuid,
};
use rsocialbox::objects::{direct_chat, parse_direct_chat, ChatContent, ChatForward};

fn sync_name(id: &str) -> String {
    Uuid::parse_str(id)
        .map(|uuid| direct_chat(&uuid))
        .unwrap_or_else(|_| id.to_owned())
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
            Ok(pins
                .into_iter()
                .map(|(id, _)| {
                    parse_direct_chat(&id)
                        .map(|uuid| uuid.to_string())
                        .unwrap_or(id)
                })
                .collect())
        })
        .await
    }

    pub async fn pin_conversation(&self, id: String, pinned: bool) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let name = sync_name(&id);
            if pinned {
                client.chats().pin_chat(&name).await?;
            } else {
                client.chats().unpin_chat(&name).await?;
            }
            Ok(())
        })
        .await
    }

    pub async fn chat_draft(&self, id: String) -> CoreResult<Option<ConversationDraft>> {
        let client = self.inner.client.clone();
        on_rt(async move {
            Ok(client
                .chats()
                .get_draft(&sync_name(&id))
                .await?
                .map(|draft| ConversationDraft {
                    text: draft.text.unwrap_or_default(),
                    reply: draft
                        .reply_to_uuid
                        .map(|uuid| uuid.to_string())
                        .unwrap_or_default(),
                }))
        })
        .await
    }

    pub async fn save_chat_draft(&self, id: String, text: String, reply: String) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let target = if reply.is_empty() {
                None
            } else {
                Some(Uuid::parse_str(&reply)?)
            };
            client
                .chats()
                .save_draft(&sync_name(&id), &text, target)
                .await?;
            Ok(())
        })
        .await
    }

    pub async fn close_direct_chat(&self, id: String) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            client.chats().close_direct(&Uuid::parse_str(&id)?).await?;
            Ok(())
        })
        .await
    }

    pub async fn send_read_receipt(&self, id: String, message: String) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            client
                .chats()
                .mark_read_direct(&Uuid::parse_str(&id)?, Uuid::parse_str(&message)?)
                .await?;
            Ok(())
        })
        .await
    }

    pub async fn send_typing(&self, id: String) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            if let Ok(uuid) = Uuid::parse_str(&id) {
                client.chats().typing_direct(&uuid).await?;
            } else {
                client.chats().typing(&SpaceAddress::parse(&id)?).await?;
            }
            Ok(())
        })
        .await
    }

    pub async fn chat_typists(&self, id: String) -> CoreResult<Vec<String>> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let name = sync_name(&id);
            Ok(client
                .chats()
                .get_typists(&name)
                .into_iter()
                .map(|p| p.to_string())
                .collect())
        })
        .await
    }

    pub async fn forward_chat_message(
        &self,
        from_chat: String,
        message_id: String,
        to_chat: String,
    ) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move {
            let target_uuid = Uuid::parse_str(&message_id)?;
            let chats = inner.client.chats();
            let source = if let Ok(uuid) = Uuid::parse_str(&from_chat) {
                let _ = inner.sync_direct().await;
                chats
                    .direct(&uuid)
                    .await?
                    .ok_or_else(|| err("Source chat not found"))?
                    .messages
                    .into_iter()
                    .find(|m| {
                        m.message
                            .as_ref()
                            .is_some_and(|msg| msg.message_uuid == target_uuid)
                    })
                    .ok_or_else(|| err("Message not found"))?
            } else {
                let space = SpaceAddress::parse(&from_chat)?;
                if space.is_private() {
                    chats
                        .read_private(&space)
                        .await?
                        .messages
                        .into_iter()
                        .find(|m| {
                            m.message
                                .as_ref()
                                .is_some_and(|msg| msg.message_uuid == target_uuid)
                        })
                        .ok_or_else(|| err("Message not found"))?
                } else {
                    chats
                        .get_messages(&space, &[target_uuid])
                        .await?
                        .into_iter()
                        .next()
                        .ok_or_else(|| err("Message not found"))?
                }
            };
            let content = ChatContent {
                forward: Some(Box::new(ChatForward {
                    chat: Some(sync_name(&from_chat)),
                    original: source.edit.clone().or(source.message.clone()),
                    content: source.content.clone(),
                })),
                ..Default::default()
            };
            if let Ok(dest_uuid) = Uuid::parse_str(&to_chat) {
                chats.send_direct(&dest_uuid, content, None).await?;
            } else {
                chats
                    .send(&SpaceAddress::parse(&to_chat)?, content, None)
                    .await?;
            }
            Ok(())
        })
        .await
    }

    pub async fn direct_chats_with_peer(&self, peer: String) -> CoreResult<Vec<Conversation>> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let addr = PeerAddress::parse(peer.trim())?;
            let list = client.chats().list_direct_chats_with(&addr).await?;
            Ok(list
                .into_iter()
                .map(|d| {
                    let state = d.state;
                    Conversation {
                        id: d.chat_uuid.to_string(),
                        title: if state.eq_ignore_ascii_case("closed") {
                            format!("{} (closed)", d.peer)
                        } else {
                            d.peer.to_string()
                        },
                        peer: d.peer.to_string(),
                        is_group: false,
                        state,
                    }
                })
                .collect())
        })
        .await
    }

    pub async fn direct_history_page(
        &self,
        id: String,
        before_index: i64,
        limit: u32,
    ) -> CoreResult<HistoryPage> {
        let inner = self.inner.clone();
        on_rt(async move {
            let uuid = Uuid::parse_str(&id)?;
            let _ = inner.sync_direct().await;
            let all = inner
                .client
                .chats()
                .direct(&uuid)
                .await?
                .ok_or_else(|| err("Unknown chat"))?
                .messages;
            let me = inner.client.address();
            let mapped: Vec<ChatMessage> = all
                .into_iter()
                .filter_map(|row| map_message(row, me, &inner.file_refs))
                .collect();
            let total = mapped.len();
            let end = if before_index <= 0 || (before_index as usize) > total {
                total
            } else {
                before_index as usize
            };
            let take = (limit as usize).clamp(1, 500);
            let start = end.saturating_sub(take);
            Ok(HistoryPage {
                messages: mapped[start..end].to_vec(),
                before: start as i64,
            })
        })
        .await
    }

    pub async fn shared_chat_files(&self, id: String) -> CoreResult<Vec<ChatAttachment>> {
        let inner = self.inner.clone();
        on_rt(async move {
            let msgs = inner.messages(id).await?;
            let mut files = Vec::new();
            for m in msgs.into_iter().rev() {
                files.extend(m.attachments);
            }
            Ok(files)
        })
        .await
    }

    pub async fn group_history(&self, id: String, before: i64) -> CoreResult<HistoryPage> {
        let inner = self.inner.clone();
        on_rt(async move {
            let space = SpaceAddress::parse(&id)?;
            if space.is_private() {
                let rows = inner.client.chats().read_private(&space).await?.messages;
                let messages = rows
                    .into_iter()
                    .filter_map(|row| map_message(row, inner.client.address(), &inner.file_refs))
                    .collect();
                return Ok(HistoryPage {
                    messages,
                    before: 0,
                });
            }
            let mut rows = inner
                .client
                .chats()
                .list_history(&space, (before > 0).then_some(before), 100)
                .await?;
            rows.sort_by_key(|row| row.seq);
            let cursor = rows.first().map_or(0, |row| row.seq);
            if before > 0 && cursor >= before {
                return Err(err("The server repeated the same history page."));
            }
            let messages = rows
                .into_iter()
                .filter_map(|row| map_message(row, inner.client.address(), &inner.file_refs))
                .collect();
            Ok(HistoryPage {
                messages,
                before: cursor,
            })
        })
        .await
    }
}
