use crate::runtime::{err, hex, locked, CoreResult};
use crate::types::*;
use rsocialbox::client::notifications::NotificationEntry;
use rsocialbox::files::portable::{ChatFile, PortableFile, PostFile};
use rsocialbox::objects::markup::{plain_text as markup_plain_text, Node as SbMarkupNode};
use rsocialbox::objects::{
    Address, AuthorStatus, BoardItemView, ChatCall, ChatMessageType, ChatMessageView,
    FileReference, MailContent, MediaType, NotificationActionStyle, NotificationActionType,
    P2pCallOutcome, P2pMediaType, PeerAddress, Shareable, ShareableType, SpaceType, TextFormat,
};
use std::collections::HashMap;
use std::path::Path;
use std::sync::Mutex;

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

pub(crate) fn flatten_markup(nodes: Vec<SbMarkupNode>) -> Vec<MarkupEntry> {
    let mut out = Vec::new();
    flatten_markup_into(nodes, -1, &mut out);
    out
}

/// Remembers a file someone shared and returns the id to download it by. Whoever shares a file picks its UUID, so the id
/// covers the rest of the reference too: another file under the same UUID gets an id of its own.
pub(crate) fn remember_ref(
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

pub(crate) fn is_proven(view: &ChatMessageView) -> bool {
    view.author.is_some_and(AuthorStatus::is_proven)
}

pub(crate) fn map_shareables(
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

pub(crate) fn format_call(call: &ChatCall) -> String {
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

pub(crate) fn map_message(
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

pub(crate) fn map_post(
    row: BoardItemView,
    refs: &Mutex<HashMap<String, FileReference>>,
) -> BoardPost {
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

pub(crate) fn preview_portable(
    file: &PortableFile,
    status: &str,
    verified: bool,
) -> CoreResult<PortablePreview> {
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

pub(crate) fn map_notification_item(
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
        title: content.and_then(|c| c.title.clone()).unwrap_or_default(),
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

pub(crate) fn map_file_entry(f: rsocialbox::objects::FileEntry) -> FileItem {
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
pub(crate) fn voice_duration_ms(wave: &[u8]) -> CoreResult<i64> {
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

pub(crate) fn guess_mime(name: &str) -> String {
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
