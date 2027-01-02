use crate::mapping::{guess_mime, is_proven, map_message, voice_duration_ms};
use crate::runtime::{
    check_size, count, err, locked, on_rt, CoreResult, CACHED_MESSAGES, EXPORT_MARGIN,
    GROUPS_AT_ONCE, HISTORY_PAGE, KEPT_DIRECT_EVENTS, MAX_FILE_SIZE,
};
use crate::streams::{keep_direct, restore_direct};
use crate::types::*;
use crate::{Account, AccountInner};
use rsocialbox::client::SpaceMethods;
use rsocialbox::encoding::{encode_typed, Bytes, Encoding};
use rsocialbox::files::portable::{ChatFile, EmbeddedFile, PortableFile, SignedChatMessage};
use rsocialbox::objects::markup::escape as escape_markup;
use rsocialbox::objects::{
    stream, AuthorStatus, ChatContent, ChatMessageView, ChatSettings, ChatType, FileReference,
    MediaInfo, MediaType, PeerAddress, Shareable, SpaceAddress,
};
use rsocialbox::protocol::now_ms;
use std::sync::Arc;
use tokio::sync::Semaphore;
use tokio::task::JoinSet;
use uuid::Uuid;

#[uniffi::export]
impl Account {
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

    pub async fn download_chat_file(
        &self,
        chat_id: String,
        file_id: String,
    ) -> CoreResult<Vec<u8>> {
        let inner = self.inner.clone();
        on_rt(async move { inner.download_chat_file(chat_id, file_id).await }).await
    }

    pub async fn send_text(&self, id: String, text: String, reply_to: String) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.send_text(id, text, reply_to).await }).await
    }

    #[allow(clippy::too_many_arguments)]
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
            inner
                .send_chat_file(
                    id,
                    "voice.wav".into(),
                    "audio/wav".into(),
                    wave,
                    String::new(),
                    reply_to,
                    Some(duration),
                )
                .await
        })
        .await
    }

    pub async fn edit_message(
        &self,
        id: String,
        message_id: String,
        text: String,
    ) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.edit_message(id, message_id, text).await }).await
    }

    pub async fn delete_message(&self, id: String, message_id: String) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.delete_message(id, message_id).await }).await
    }

    pub async fn react_message(
        &self,
        id: String,
        message_id: String,
        emoji: String,
    ) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.react_message(id, message_id, emoji).await }).await
    }

    pub async fn export_chat(&self, id: String, password: String) -> CoreResult<ChatExport> {
        let inner = self.inner.clone();
        on_rt(async move { inner.export_chat(id, password).await }).await
    }

    pub async fn group_directory(
        &self,
        domain: String,
        query: String,
        page: i64,
    ) -> CoreResult<Vec<SpaceSummary>> {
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

    pub async fn create_group(
        &self,
        name: String,
        title: String,
        description: String,
    ) -> CoreResult<Conversation> {
        let inner = self.inner.clone();
        on_rt(async move { inner.create_group(name, title, description).await }).await
    }

    pub async fn group_details(&self, address: String) -> CoreResult<SpaceDetails> {
        let inner = self.inner.clone();
        on_rt(async move { inner.group_details(address).await }).await
    }
}

impl AccountInner {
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
                let title =
                    if chat.is_private() {
                        client.chats().read_private(&chat).await.ok().and_then(|v| {
                            v.state.settings.and_then(|s| s.title().map(str::to_owned))
                        })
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

    #[allow(clippy::too_many_arguments)]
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
            Some((
                MediaInfo {
                    kind: MediaType::Voice,
                    width: None,
                    height: None,
                    duration_ms: Some(duration),
                    preview: None,
                    placeholder: None,
                },
                None,
            ))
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
                    .upload_direct_file_as(
                        &uuid,
                        prev_bytes,
                        &prev_name,
                        "image/jpeg",
                        Some(MediaType::Image),
                    )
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
                    .upload_file_as(
                        &space,
                        prev_bytes,
                        &prev_name,
                        "image/jpeg",
                        Some(MediaType::Image),
                    )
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
            chats
                .send(&SpaceAddress::parse(&id)?, content, reply)
                .await?;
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
            if !references
                .iter()
                .any(|r| r.file_uuid == reference.file_uuid)
            {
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
                return Err(err(
                    "The server repeats the chat’s history, so it can’t be exported.",
                ));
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
        if views
            .iter()
            .any(|v| v.author == Some(AuthorStatus::Unavailable))
        {
            return Err(err(
                "The server of an author does not answer, so not everything can be exported now.",
            ));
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

    pub(crate) async fn sync_direct(&self) -> CoreResult<()> {
        let _syncing = restore_direct(&self.client, &self.keeper.restored).await?;
        if keep_direct(&self.client).await? {
            self.client.chats().sync_direct().await?;
        }
        Ok(())
    }

    pub(crate) fn shared_file(&self, id: &str) -> Option<FileReference> {
        locked(&self.file_refs).get(id).cloned()
    }
}
