use super::{
    err, mail_folder, on_rt, Account, AccountInner, CoreResult, DeliveryStatus, MailDraft,
    MailSummary, PeerAddress, Shareable, Uuid,
};
use rsocialbox::client::inbox::{
    ContactRule, MailLabel, MailRule, RuleCondition, RuleField, RuleMatch,
};
use rsocialbox::objects::{AccentColor, InboxCategory};

#[derive(uniffi::Record)]
pub struct Letter {
    pub id: String,
    pub to: String,
    pub cc: String,
    pub bcc: String,
    pub subject: String,
    pub body: String,
    pub request_receipt: bool,
    pub files: Vec<String>,
}

#[derive(uniffi::Record)]
pub struct DeliveryOutcome {
    pub recipient: String,
    pub status: String,
    pub reason: String,
}

#[derive(uniffi::Record)]
pub struct MailReceiptItem {
    pub recipient: String,
    pub read_at: i64,
}

#[derive(uniffi::Record)]
pub struct MailFolderItem {
    pub id: String,
    pub name: String,
    pub parent_id: String,
    pub standard: bool,
}

#[derive(uniffi::Record)]
pub struct MailLabelItem {
    pub id: String,
    pub name: String,
    pub color: String,
}

#[derive(uniffi::Record)]
pub struct MailRuleItem {
    pub id: String,
    pub name: String,
    pub position: i32,
    pub enabled: bool,
    pub match_all: bool,
    pub field: String,
    pub value: String,
    pub folder_id: String,
    pub labels: Vec<String>,
    pub flags: Vec<String>,
    pub stop: bool,
}

#[derive(uniffi::Record)]
pub struct MailContactRuleItem {
    pub address: String,
    pub blocked_categories: Vec<String>,
    pub folder_id: String,
}

#[derive(uniffi::Record)]
pub struct MailRouteItem {
    pub category: String,
    pub folder_id: String,
}

fn recipients(text: &str, seen: &mut Vec<PeerAddress>) -> CoreResult<Vec<PeerAddress>> {
    let mut result = Vec::new();
    for addr in text
        .split([',', ';', '\n'])
        .map(str::trim)
        .filter(|s| !s.is_empty())
    {
        let peer = PeerAddress::parse(addr)?;
        if seen.contains(&peer) {
            return Err(err("List each recipient once, including blind copies."));
        }
        seen.push(peer.clone());
        result.push(peer);
    }
    Ok(result)
}

fn joined(peers: &[PeerAddress]) -> String {
    peers
        .iter()
        .map(ToString::to_string)
        .collect::<Vec<_>>()
        .join(", ")
}

fn map_delivery(row: rsocialbox::objects::DeliveryResult) -> DeliveryOutcome {
    DeliveryOutcome {
        recipient: row.recipient.to_string(),
        status: match row.status {
            DeliveryStatus::Delivered => "Delivered",
            DeliveryStatus::Queued => "Queued",
            DeliveryStatus::Failed => "Failed",
            _ => "Unknown",
        }
        .to_owned(),
        reason: row.message.unwrap_or_default(),
    }
}

fn parse_category(name: &str) -> CoreResult<InboxCategory> {
    match name.trim().to_ascii_lowercase().as_str() {
        "message" | "mail" => Ok(InboxCategory::Message),
        "share" | "shared" => Ok(InboxCategory::Share),
        "invitation" | "invitations" => Ok(InboxCategory::Invitation),
        "notification" | "notifications" => Ok(InboxCategory::Notification),
        "system" => Ok(InboxCategory::System),
        "alert" | "alerts" => Ok(InboxCategory::Alert),
        _ => Err(err("Unknown inbox category")),
    }
}

impl AccountInner {
    async fn resolve_file_refs(
        &self,
        items: &[String],
    ) -> CoreResult<Vec<rsocialbox::objects::FileReference>> {
        let mut files = Vec::new();
        for item in items {
            let (host, id) = item
                .rsplit_once('/')
                .ok_or_else(|| err("Invalid attachment"))?;
            let entry = self
                .client
                .files()
                .get_entry(host, &Uuid::parse_str(id)?)
                .await?
                .ok_or_else(|| err("Attachment no longer available"))?;
            if entry.trashed.is_some() {
                return Err(err("Restore the attachment from trash before sending."));
            }
            files.push(entry.reference);
        }
        Ok(files)
    }

    async fn letter_draft(&self, letter: &Letter) -> CoreResult<MailDraft> {
        let mut seen = Vec::new();
        let to = recipients(&letter.to, &mut seen)?;
        let mut draft = MailDraft::mail(to, &letter.subject, &letter.body);
        draft.cc = recipients(&letter.cc, &mut seen)?;
        draft.bcc = recipients(&letter.bcc, &mut seen)?;
        draft.read_receipt = letter.request_receipt;
        let files = self.resolve_file_refs(&letter.files).await?;
        Ok(draft.with_attachments(files))
    }
}

#[uniffi::export]
impl Account {
    pub async fn letter_drafts(&self) -> CoreResult<Vec<Letter>> {
        let client = self.inner.client.clone();
        on_rt(async move {
            client.sync().pull().await?;
            Ok(client
                .inbox()
                .list_drafts()
                .await?
                .into_iter()
                .rev()
                .filter(|(_, draft)| {
                    draft.in_reply_to.is_none()
                        && draft.references.is_empty()
                        && draft.aliases.is_empty()
                        && draft.items.len() == draft.attachments().len()
                })
                .map(|(id, draft)| Letter {
                    id,
                    to: joined(&draft.to),
                    cc: joined(&draft.cc),
                    bcc: joined(&draft.bcc),
                    files: draft
                        .attachments()
                        .iter()
                        .map(|f| format!("{}/{}", f.host(), f.file_uuid))
                        .collect(),
                    subject: draft.subject.unwrap_or_default(),
                    body: draft.text.unwrap_or_default(),
                    request_receipt: draft.read_receipt,
                })
                .collect())
        })
        .await
    }

    pub async fn save_letter(&self, letter: Letter) -> CoreResult<String> {
        let inner = self.inner.clone();
        on_rt(async move {
            let draft = inner.letter_draft(&letter).await?;
            Ok(inner
                .client
                .inbox()
                .save_draft(
                    (!letter.id.is_empty()).then_some(letter.id.as_str()),
                    &draft,
                )
                .await?)
        })
        .await
    }

    pub async fn delete_letter(&self, id: String) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            client.inbox().delete_draft(&id).await?;
            Ok(())
        })
        .await
    }

    pub async fn send_letter(
        &self,
        letter: Letter,
        reply_all_to: String,
        forward_of: String,
    ) -> CoreResult<Vec<DeliveryOutcome>> {
        let inner = self.inner.clone();
        on_rt(async move {
            let inbox = inner.client.inbox();
            let draft = if !forward_of.is_empty() {
                let original = inbox.open(&inner.find_mail(&forward_of).await?).await?;
                let me = inner
                    .client
                    .address()
                    .ok_or_else(|| err("Sign in again."))?;
                let mut seen = Vec::new();
                let to = recipients(&letter.to, &mut seen)?;
                let cc = recipients(&letter.cc, &mut seen)?;
                let bcc = recipients(&letter.bcc, &mut seen)?;
                let mut files = Vec::new();
                let staging_parent = inner
                    .client
                    .history()
                    .map(|h| h.directory().join("tmp"))
                    .unwrap_or_else(std::env::temp_dir);
                let _ = std::fs::create_dir_all(&staging_parent);
                for a in original.attachments {
                    if a.is_at(me) {
                        files.push(a);
                    } else {
                        let tmp = tempfile::Builder::new()
                            .prefix("socialapp-fwd-")
                            .suffix(".bin")
                            .tempfile_in(&staging_parent)?;
                        let tmp_path = tmp.path().to_path_buf();
                        inner.client.files().download(&a, &tmp_path).await?;
                        let uploaded = inner
                            .client
                            .files()
                            .upload(&tmp_path, &a.name, &a.content_type, None)
                            .await?;
                        drop(tmp);
                        files.push(uploaded.reference);
                    }
                }
                files.extend(inner.resolve_file_refs(&letter.files).await?);
                let mut fwd =
                    MailDraft::forward_of(&original.message, Some("Fwd: "), &letter.body, files);
                if !letter.subject.trim().is_empty() {
                    fwd.subject = Some(letter.subject.clone());
                }
                fwd.to = to;
                fwd.cc = cc;
                fwd.bcc = bcc;
                fwd.read_receipt = letter.request_receipt;
                fwd
            } else if !reply_all_to.is_empty() {
                let original = inbox.open(&inner.find_mail(&reply_all_to).await?).await?;
                let me = inner
                    .client
                    .address()
                    .ok_or_else(|| err("Sign in again."))?;
                let mut reply =
                    MailDraft::reply_to(&original.message, me, true, Some("Re: "), &letter.body);
                if !letter.to.trim().is_empty()
                    || !letter.cc.trim().is_empty()
                    || !letter.bcc.trim().is_empty()
                {
                    let mut seen = Vec::new();
                    let to = recipients(&letter.to, &mut seen)?;
                    let cc = recipients(&letter.cc, &mut seen)?;
                    let bcc = recipients(&letter.bcc, &mut seen)?;
                    if !to.is_empty() {
                        reply.to = to;
                    }
                    if !cc.is_empty() {
                        reply.cc = cc;
                    }
                    if !bcc.is_empty() {
                        reply.bcc = bcc;
                    }
                }
                if !letter.subject.trim().is_empty() {
                    reply.subject = Some(letter.subject.trim().to_owned());
                }
                reply.read_receipt = letter.request_receipt;
                let extra = inner.resolve_file_refs(&letter.files).await?;
                if !extra.is_empty() {
                    reply = reply.with_attachments(extra);
                }
                reply
            } else {
                inner.letter_draft(&letter).await?
            };
            if draft.to.is_empty() && draft.cc.is_empty() && draft.bcc.is_empty() {
                return Err(err("Enter at least one recipient."));
            }
            let result = inbox.send(&draft).await?;
            Ok(result.results.into_iter().map(map_delivery).collect())
        })
        .await
    }

    pub async fn mail_delivery_status(&self, id: String) -> CoreResult<Vec<DeliveryOutcome>> {
        let inner = self.inner.clone();
        on_rt(async move {
            let entry = inner.find_mail(&id).await?;
            let rows = inner.client.inbox().list_sent_deliveries(&entry).await?;
            Ok(rows.into_iter().map(map_delivery).collect())
        })
        .await
    }

    pub async fn mail_read_receipts(&self, id: String) -> CoreResult<Vec<MailReceiptItem>> {
        let inner = self.inner.clone();
        on_rt(async move {
            let entry = inner.find_mail(&id).await?;
            let Some(receipts) = inner.client.inbox().get_read_receipts(&entry).await? else {
                return Ok(Vec::new());
            };
            let mut items: Vec<MailReceiptItem> = receipts
                .recipients
                .iter()
                .map(|r| {
                    let key = r.to_string();
                    let read_at = receipts.read.get(&key).copied().unwrap_or(0);
                    MailReceiptItem {
                        recipient: key,
                        read_at,
                    }
                })
                .collect();
            for (reader, read_at) in receipts.read {
                if !items.iter().any(|i| i.recipient == reader) {
                    items.push(MailReceiptItem {
                        recipient: reader,
                        read_at,
                    });
                }
            }
            Ok(items)
        })
        .await
    }

    pub async fn send_mail_read_receipt(&self, id: String) -> CoreResult<bool> {
        let inner = self.inner.clone();
        on_rt(async move {
            let inbox = inner.client.inbox();
            let entry = inner.find_mail(&id).await?;
            let opened = inbox.open(&entry).await?;
            Ok(inbox.send_read_receipt(&opened).await?)
        })
        .await
    }

    pub async fn mail_thread(&self, id: String) -> CoreResult<Vec<MailSummary>> {
        let inner = self.inner.clone();
        on_rt(async move {
            let inbox = inner.client.inbox();
            let entry = inner.find_mail(&id).await?;
            let states = inbox.get_states().await.unwrap_or_default();
            let list = if let Some(tid) = entry
                .summary
                .as_ref()
                .and_then(|s| s.thread_uuid.or(s.message_uuid))
            {
                let thread = inbox.thread(&tid).await?;
                if thread.is_empty() {
                    vec![entry]
                } else {
                    thread
                }
            } else {
                vec![entry]
            };
            Ok(list
                .iter()
                .filter_map(|m| {
                    let s = m.summary.as_ref()?;
                    let st = states.get(&m.state_name());
                    Some(MailSummary {
                        id: m.state_name(),
                        subject: s.subject.clone().unwrap_or_else(|| format!("{:?}", s.kind)),
                        from: s.from.to_string(),
                        snippet: s.snippet.clone().unwrap_or_default(),
                        time: s.time,
                        unread: !st.is_some_and(|x| x.has_flag(mail_folder::FLAG_SEEN)),
                        flagged: st.is_some_and(|x| x.has_flag(mail_folder::FLAG_FLAGGED)),
                        kind: format!("{:?}", s.kind),
                        attachments: s.attachments,
                        labels: st.map(|x| x.labels.clone()).unwrap_or_default(),
                        thread_id: s
                            .thread_uuid
                            .or(s.message_uuid)
                            .map(|u| u.to_string())
                            .unwrap_or_default(),
                    })
                })
                .collect())
        })
        .await
    }

    pub async fn set_mail_thread_muted(&self, id: String, muted: bool) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move {
            let inbox = inner.client.inbox();
            let entry = inner.find_mail(&id).await?;
            let s = entry
                .summary
                .as_ref()
                .ok_or_else(|| err("Message summary unavailable"))?;
            let tid = s
                .thread_uuid
                .or(s.message_uuid)
                .ok_or_else(|| err("Message has no thread identifier"))?;
            inbox.set_thread_muted(&tid, &s.from, muted).await?;
            Ok(())
        })
        .await
    }

    pub async fn is_mail_thread_muted(&self, id: String) -> CoreResult<bool> {
        let inner = self.inner.clone();
        on_rt(async move {
            let inbox = inner.client.inbox();
            let entry = inner.find_mail(&id).await?;
            let Some(s) = entry.summary.as_ref() else {
                return Ok(false);
            };
            let Some(tid) = s.thread_uuid.or(s.message_uuid) else {
                return Ok(false);
            };
            Ok(inbox.is_thread_muted(&tid, &s.from).await?)
        })
        .await
    }

    pub async fn delete_mail_permanently(&self, ids: Vec<String>) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move {
            let mut entries = Vec::with_capacity(ids.len());
            for id in ids {
                entries.push(inner.find_mail(&id).await?);
            }
            if !entries.is_empty() {
                inner.client.inbox().delete_for_good(&entries).await?;
            }
            Ok(())
        })
        .await
    }

    pub async fn mail_folders(&self) -> CoreResult<Vec<MailFolderItem>> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let _ = client.sync().pull().await;
            let folders = client.inbox().list_folders().await?;
            Ok(folders
                .into_iter()
                .map(|f| MailFolderItem {
                    id: f.folder_uuid.to_string(),
                    name: f.name,
                    parent_id: f.parent_uuid.map(|u| u.to_string()).unwrap_or_default(),
                    standard: mail_folder::is_standard(&f.folder_uuid),
                })
                .collect())
        })
        .await
    }

    pub async fn create_mail_folder(
        &self,
        name: String,
        parent_id: String,
    ) -> CoreResult<MailFolderItem> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let parent = if parent_id.trim().is_empty() {
                None
            } else {
                Some(Uuid::parse_str(parent_id.trim())?)
            };
            let f = client.inbox().create_folder(name.trim(), parent).await?;
            Ok(MailFolderItem {
                id: f.folder_uuid.to_string(),
                name: f.name,
                parent_id: f.parent_uuid.map(|u| u.to_string()).unwrap_or_default(),
                standard: false,
            })
        })
        .await
    }

    pub async fn rename_mail_folder(
        &self,
        id: String,
        name: String,
        parent_id: String,
    ) -> CoreResult<MailFolderItem> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let uuid = Uuid::parse_str(id.trim())?;
            let existing = client
                .inbox()
                .list_folders()
                .await?
                .into_iter()
                .find(|f| f.folder_uuid == uuid)
                .ok_or_else(|| err("Folder not found"))?;
            let parent = if parent_id.trim().is_empty() {
                None
            } else {
                Some(Uuid::parse_str(parent_id.trim())?)
            };
            let updated = client
                .inbox()
                .update_folder(&existing, name.trim(), parent)
                .await?;
            Ok(MailFolderItem {
                id: updated.folder_uuid.to_string(),
                name: updated.name,
                parent_id: updated
                    .parent_uuid
                    .map(|u| u.to_string())
                    .unwrap_or_default(),
                standard: mail_folder::is_standard(&updated.folder_uuid),
            })
        })
        .await
    }

    pub async fn delete_mail_folder(&self, id: String) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let uuid = Uuid::parse_str(id.trim())?;
            let existing = client
                .inbox()
                .list_folders()
                .await?
                .into_iter()
                .find(|f| f.folder_uuid == uuid)
                .ok_or_else(|| err("Folder not found"))?;
            client.inbox().delete_folder(&existing).await?;
            Ok(())
        })
        .await
    }

    pub async fn mail_labels(&self) -> CoreResult<Vec<MailLabelItem>> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let _ = client.sync().pull().await;
            Ok(client
                .inbox()
                .list_labels()
                .await?
                .into_iter()
                .map(|l| MailLabelItem {
                    id: l.label_uuid.to_string(),
                    name: l.name,
                    color: l.color.map(|c| c.name().to_owned()).unwrap_or_default(),
                })
                .collect())
        })
        .await
    }

    pub async fn save_mail_label(
        &self,
        id: String,
        name: String,
        color: String,
    ) -> CoreResult<MailLabelItem> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let label = MailLabel {
                label_uuid: if id.trim().is_empty() {
                    Uuid::new_v4()
                } else {
                    Uuid::parse_str(id.trim())?
                },
                name: name.trim().to_owned(),
                color: AccentColor::from_name(color.trim().to_ascii_lowercase().as_str()),
            };
            client.inbox().save_label(&label).await?;
            Ok(MailLabelItem {
                id: label.label_uuid.to_string(),
                name: label.name,
                color: label.color.map(|c| c.name().to_owned()).unwrap_or_default(),
            })
        })
        .await
    }

    pub async fn delete_mail_label(&self, id: String) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            client
                .inbox()
                .delete_label(&Uuid::parse_str(id.trim())?)
                .await?;
            Ok(())
        })
        .await
    }

    pub async fn set_mail_label(
        &self,
        mail_id: String,
        label_id: String,
        applied: bool,
    ) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move {
            let entry = inner.find_mail(&mail_id).await?;
            let label_uuid = Uuid::parse_str(label_id.trim())?;
            inner
                .client
                .inbox()
                .set_label(&entry, &label_uuid, applied)
                .await?;
            Ok(())
        })
        .await
    }

    pub async fn mail_rules(&self) -> CoreResult<Vec<MailRuleItem>> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let _ = client.sync().pull().await;
            let mut rules = client.inbox().list_rules().await?;
            MailRule::order(&mut rules);
            Ok(rules
                .into_iter()
                .map(|r| {
                    let first = r.conditions.first();
                    MailRuleItem {
                        id: r.rule_uuid.to_string(),
                        name: r.name,
                        position: r.position,
                        enabled: r.enabled,
                        match_all: r.matching == RuleMatch::All,
                        field: first
                            .map(|c| c.field.name().to_owned())
                            .unwrap_or_else(|| "subject".into()),
                        value: first.map(|c| c.value.clone()).unwrap_or_default(),
                        folder_id: r.folder_uuid.map(|u| u.to_string()).unwrap_or_default(),
                        labels: r.labels,
                        flags: r.flags,
                        stop: r.stop,
                    }
                })
                .collect())
        })
        .await
    }

    pub async fn save_mail_rule(&self, rule: MailRuleItem) -> CoreResult<MailRuleItem> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let field = RuleField::from_name(rule.field.trim().to_ascii_lowercase().as_str())
                .ok_or_else(|| err("Unknown mail rule field"))?;
            let folder_uuid = if rule.folder_id.trim().is_empty() {
                None
            } else {
                Some(Uuid::parse_str(rule.folder_id.trim())?)
            };
            let trimmed_name = rule.name.trim().to_owned();
            let trimmed_value = rule.value.trim().to_owned();
            let native = MailRule {
                rule_uuid: if rule.id.trim().is_empty() {
                    Uuid::new_v4()
                } else {
                    Uuid::parse_str(rule.id.trim())?
                },
                name: trimmed_name.clone(),
                position: rule.position,
                enabled: rule.enabled,
                matching: if rule.match_all {
                    RuleMatch::All
                } else {
                    RuleMatch::Any
                },
                conditions: vec![RuleCondition {
                    field,
                    value: trimmed_value.clone(),
                }],
                folder_uuid,
                labels: rule.labels.clone(),
                flags: rule.flags.clone(),
                stop: rule.stop,
            };
            client.inbox().save_rule(&native).await?;
            Ok(MailRuleItem {
                id: native.rule_uuid.to_string(),
                name: trimmed_name,
                field: field.name().to_owned(),
                value: trimmed_value,
                folder_id: folder_uuid.map(|u| u.to_string()).unwrap_or_default(),
                ..rule
            })
        })
        .await
    }

    pub async fn delete_mail_rule(&self, id: String) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            client
                .inbox()
                .delete_rule(&Uuid::parse_str(id.trim())?)
                .await?;
            Ok(())
        })
        .await
    }

    pub async fn mail_contact_rules(&self) -> CoreResult<Vec<MailContactRuleItem>> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let _ = client.sync().pull().await;
            let mut list: Vec<_> = client
                .inbox()
                .list_contact_rules()
                .await?
                .into_values()
                .map(|r| MailContactRuleItem {
                    address: r.address.to_string(),
                    blocked_categories: r
                        .blocked_categories
                        .into_iter()
                        .map(|c| c.name().to_owned())
                        .collect(),
                    folder_id: r.folder_uuid.map(|u| u.to_string()).unwrap_or_default(),
                })
                .collect();
            list.sort_by(|a, b| a.address.cmp(&b.address));
            Ok(list)
        })
        .await
    }

    pub async fn set_mail_contact_rule(
        &self,
        address: String,
        blocked_categories: Vec<String>,
        folder_id: String,
    ) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let mut blocked = Vec::new();
            for c in blocked_categories {
                if !c.trim().is_empty() {
                    blocked.push(parse_category(&c)?);
                }
            }
            let rule = ContactRule {
                address: PeerAddress::parse(address.trim())?,
                blocked_categories: blocked,
                folder_uuid: if folder_id.trim().is_empty() {
                    None
                } else {
                    Some(Uuid::parse_str(folder_id.trim())?)
                },
            };
            client.inbox().set_contact_rule(&rule).await?;
            Ok(())
        })
        .await
    }

    pub async fn mail_routing(&self) -> CoreResult<Vec<MailRouteItem>> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let _ = client.sync().pull().await;
            let prefs = client.inbox().get_preferences().await?;
            let cats = [
                InboxCategory::Message,
                InboxCategory::Share,
                InboxCategory::Invitation,
                InboxCategory::Notification,
                InboxCategory::System,
            ];
            Ok(cats
                .into_iter()
                .map(|c| MailRouteItem {
                    category: c.name().to_owned(),
                    folder_id: prefs.folder_for(c).to_string(),
                })
                .collect())
        })
        .await
    }

    pub async fn set_mail_route(&self, category: String, folder_id: String) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let cat = parse_category(&category)?;
            let folder_uuid = if folder_id.trim().is_empty() {
                None
            } else {
                Some(Uuid::parse_str(folder_id.trim())?)
            };
            client.inbox().set_route(cat, folder_uuid).await?;
            Ok(())
        })
        .await
    }

    pub async fn share_mail_files(
        &self,
        recipients_text: String,
        file_ids: Vec<String>,
        note: String,
    ) -> CoreResult<Vec<DeliveryOutcome>> {
        let inner = self.inner.clone();
        on_rt(async move {
            let mut seen = Vec::new();
            let to = recipients(&recipients_text, &mut seen)?;
            if to.is_empty() {
                return Err(err("Enter at least one recipient."));
            }
            let files = inner.resolve_file_refs(&file_ids).await?;
            let items: Vec<Shareable> = files.into_iter().map(Shareable::file).collect();
            let note_opt = (!note.trim().is_empty()).then_some(note.trim());
            let result = inner.client.inbox().share(to, items, note_opt).await?;
            Ok(result.results.into_iter().map(map_delivery).collect())
        })
        .await
    }
}
