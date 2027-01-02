use crate::mapping::{flatten_markup, preview_portable, remember_ref};
use crate::runtime::{check_size, err, on_rt, CoreResult};
use crate::types::*;
use crate::{Account, AccountInner};
use rsocialbox::client::inbox::{mail_folder, MailDraft, MailboxEntry, VerificationStatus};
use rsocialbox::client::PortableStatus;
use rsocialbox::files::portable::PortableFile;
use rsocialbox::objects::markup::{plain_text as markup_plain_text, render as render_markup};
use rsocialbox::objects::{DeliveryStatus, PeerAddress, Shareable, TextFormat};
use uuid::Uuid;

#[uniffi::export]
impl Account {
    pub async fn verify_portable_file(
        &self,
        bytes: Vec<u8>,
        password: String,
    ) -> CoreResult<PortablePreview> {
        let inner = self.inner.clone();
        on_rt(async move { inner.verify_portable_file(bytes, password).await }).await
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

    pub async fn send_mail(
        &self,
        to: String,
        subject: String,
        text: String,
        reply_to_id: String,
    ) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.send_mail(to, subject, text, reply_to_id).await }).await
    }
}

impl AccountInner {
    pub async fn verify_portable_file(
        &self,
        bytes: Vec<u8>,
        password: String,
    ) -> CoreResult<PortablePreview> {
        check_size(bytes.len())?;
        let file = PortableFile::read(&bytes, (!password.is_empty()).then_some(password.as_str()))?;
        self.verify_portable(&file).await
    }

    pub(crate) async fn verify_portable(&self, file: &PortableFile) -> CoreResult<PortablePreview> {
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

    pub async fn mailbox(&self, folder: String) -> CoreResult<Vec<MailSummary>> {
        let mail = self.client.inbox();
        let online = mail.sync().await.is_ok();
        let states = if online {
            mail.get_states().await.unwrap_or_default()
        } else {
            Default::default()
        };
        let label_filter = folder.strip_prefix("label:");
        let mut list =
            if !online || folder == "All" || folder == "Flagged" || label_filter.is_some() {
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
                    subject: s.subject.clone().unwrap_or_else(|| format!("{:?}", s.kind)),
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
            .map(|a| FileItem {
                id: remember_ref(&self.file_refs, &a),
                host: a.host().to_owned(),
                name: a.name,
                size: a.size,
                content_type: a.content_type,
                starred: false,
                trashed: false,
                folder_id: String::new(),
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
            let opened = mail
                .open(&self.find_mail(reply_to_id.trim()).await?)
                .await?;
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

    pub(crate) async fn find_mail(&self, id: &str) -> CoreResult<MailboxEntry> {
        let mail = self.client.inbox();
        if let Some(entry) = mail
            .list_entries()
            .await
            .into_iter()
            .find(|m| m.state_name() == id)
        {
            return Ok(entry);
        }
        mail.list_kept_entries()
            .await?
            .into_iter()
            .find(|m| m.state_name() == id)
            .ok_or_else(|| err("Message missing"))
    }
}
