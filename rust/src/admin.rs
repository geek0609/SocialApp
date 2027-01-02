use super::{err, on_rt, Account, CoreResult, PeerAddress, SpaceAddress, Uuid};
use rsocialbox::objects::{
    ChatContent, HostKeyFingerprint, InformationFieldName, ManagementPermission, StandingStatus,
};

#[derive(uniffi::Record)]
pub struct AdminServerSummary {
    pub domain: String,
    pub version: String,
    pub started: i64,
    pub database_latency_ms: i64,
    pub active_accounts: i64,
    pub capabilities: Vec<String>,
    pub administrators: Vec<String>,
}

#[derive(uniffi::Record)]
pub struct AdminAccountRow {
    pub address: String,
    pub account_id: String,
    pub status: String,
    pub flags: Vec<String>,
}

#[derive(uniffi::Record)]
pub struct AdminReportRow {
    pub subject: String,
    pub reporters: i64,
    pub reasons: Vec<String>,
}

#[derive(uniffi::Record)]
pub struct AdminReportDetailRow {
    pub reporter: String,
    pub reason: String,
    pub note: String,
}

#[derive(uniffi::Record)]
pub struct AdminLogRow {
    pub actor: String,
    pub method: String,
    pub target: String,
    pub detail: String,
}

#[derive(uniffi::Record)]
pub struct AdminBlockRow {
    pub subject: String,
    pub note: String,
    pub actor: String,
    pub created: i64,
}

#[derive(uniffi::Record)]
pub struct AdminRoleRow {
    pub address: String,
    pub permissions: Vec<String>,
    pub configured: bool,
}

#[derive(uniffi::Record)]
pub struct AdminSpaceRow {
    pub address: String,
    pub private_space: bool,
    pub owner: String,
    pub listed: bool,
}

#[derive(uniffi::Record)]
pub struct AdminInvitationRow {
    pub id: String,
    pub code: String,
    pub creator: String,
}

#[derive(uniffi::Record)]
pub struct AdminHostKeysInfo {
    pub domain: String,
    pub known: Vec<String>,
    pub published: Vec<String>,
}

fn parse_mgmt_perm(s: &str) -> Option<ManagementPermission> {
    ManagementPermission::from_name(s.trim().to_ascii_lowercase().as_str())
}

#[uniffi::export]
impl Account {
    // --- User abuse reporting (M14 part 1) ---

    pub async fn report_chat_message(
        &self,
        chat_id: String,
        message_id: String,
        reason: String,
        note: String,
    ) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move {
            let target_uuid = Uuid::parse_str(message_id.trim())?;
            let chats = inner.client.chats();
            let view = if let Ok(uuid) = Uuid::parse_str(chat_id.trim()) {
                let _ = inner.sync_direct().await;
                chats
                    .direct(&uuid)
                    .await?
                    .ok_or_else(|| err("Chat not found"))?
                    .messages
                    .into_iter()
                    .find(|m| {
                        m.message
                            .as_ref()
                            .is_some_and(|msg| msg.message_uuid == target_uuid)
                    })
                    .ok_or_else(|| err("Message not found"))?
            } else {
                let space = SpaceAddress::parse(chat_id.trim())?;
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
            let source = view
                .edit
                .as_ref()
                .or(view.message.as_ref())
                .ok_or_else(|| err("Message not found"))?;
            let encoded_content = view
                .content
                .as_ref()
                .map(|c| ChatContent::encode(Some(c)))
                .transpose()?;
            let note_opt = (!note.trim().is_empty()).then_some(note.trim());
            inner
                .client
                .reports()
                .report_message(source, encoded_content.as_deref(), reason.trim(), note_opt)
                .await?;
            Ok(())
        })
        .await
    }

    pub async fn report_mail_message(
        &self,
        mail_id: String,
        reason: String,
        note: String,
    ) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move {
            let entry = inner.find_mail(mail_id.trim()).await?;
            let note_opt = (!note.trim().is_empty()).then_some(note.trim());
            inner
                .client
                .reports()
                .report_mail(&entry, reason.trim(), note_opt)
                .await?;
            Ok(())
        })
        .await
    }

    pub async fn report_board_item(
        &self,
        board_address: String,
        item_id: String,
        reason: String,
        note: String,
    ) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let space = SpaceAddress::parse(board_address.trim())?;
            let uuid = Uuid::parse_str(item_id.trim())?;
            let note_opt = (!note.trim().is_empty()).then_some(note.trim());
            client
                .reports()
                .report_item(&space, uuid, reason.trim(), note_opt)
                .await?;
            Ok(())
        })
        .await
    }

    pub async fn report_link(&self, link: String, reason: String, note: String) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let note_opt = (!note.trim().is_empty()).then_some(note.trim());
            client
                .reports()
                .report_link(link.trim(), reason.trim(), note_opt)
                .await?;
            Ok(())
        })
        .await
    }

    pub async fn report_host(
        &self,
        domain: String,
        reason: String,
        note: String,
    ) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let note_opt = (!note.trim().is_empty()).then_some(note.trim());
            client
                .reports()
                .report_host(domain.trim(), None, reason.trim(), note_opt)
                .await?;
            Ok(())
        })
        .await
    }

    // --- Server administration (M14 part 2) ---

    pub async fn admin_is_available(&self) -> CoreResult<bool> {
        let client = self.inner.client.clone();
        on_rt(async move { Ok(client.management().is_available().await?) }).await
    }

    pub async fn admin_server_summary(&self) -> CoreResult<AdminServerSummary> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let mgmt = client.management();
            let info = mgmt.get_server().await?;
            let status = mgmt.get_status().await.ok();
            Ok(AdminServerSummary {
                domain: info.domain,
                version: status
                    .as_ref()
                    .map(|s| s.version.clone())
                    .unwrap_or_default(),
                started: status.as_ref().map(|s| s.started).unwrap_or(0),
                database_latency_ms: status.as_ref().map(|s| s.database_latency).unwrap_or(0),
                active_accounts: info.accounts,
                capabilities: info.capabilities,
                administrators: info
                    .administrators
                    .into_iter()
                    .map(|a| a.to_string())
                    .collect(),
            })
        })
        .await
    }

    pub async fn admin_list_accounts(
        &self,
        query: String,
        page: i32,
    ) -> CoreResult<Vec<AdminAccountRow>> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let q = (!query.trim().is_empty()).then_some(query.trim());
            let list = client
                .management()
                .list_accounts(q, None, page.max(1))
                .await?
                .items;
            Ok(list
                .into_iter()
                .map(|a| AdminAccountRow {
                    address: a.address.to_string(),
                    account_id: a.account_uuid.to_string(),
                    status: a
                        .status
                        .map(|s| format!("{s:?}"))
                        .unwrap_or_else(|| "Unknown".into()),
                    flags: a.flags.into_iter().map(|f| format!("{f:?}")).collect(),
                })
                .collect())
        })
        .await
    }

    pub async fn admin_set_account_status(
        &self,
        address: String,
        active: bool,
        reason: String,
    ) -> CoreResult<bool> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let peer = PeerAddress::parse(address.trim())?;
            let status = if active {
                StandingStatus::Active
            } else {
                StandingStatus::Disabled
            };
            let mgmt = if reason.trim().is_empty() {
                client.management()
            } else {
                client.management().because(reason.trim())
            };
            Ok(mgmt.set_account_status(&peer, status).await?)
        })
        .await
    }

    pub async fn admin_set_verified(
        &self,
        address: String,
        verified: bool,
        reason: String,
    ) -> CoreResult<bool> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let peer = PeerAddress::parse(address.trim())?;
            let mgmt = if reason.trim().is_empty() {
                client.management()
            } else {
                client.management().because(reason.trim())
            };
            Ok(mgmt.set_verified(&peer, verified).await?)
        })
        .await
    }

    pub async fn admin_close_sessions(&self, address: String, reason: String) -> CoreResult<bool> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let peer = PeerAddress::parse(address.trim())?;
            let mgmt = if reason.trim().is_empty() {
                client.management()
            } else {
                client.management().because(reason.trim())
            };
            Ok(mgmt.close_sessions(&peer).await?)
        })
        .await
    }

    pub async fn admin_reset_factors(
        &self,
        address: String,
        password: bool,
        otp: bool,
        reason: String,
    ) -> CoreResult<bool> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let peer = PeerAddress::parse(address.trim())?;
            let mgmt = if reason.trim().is_empty() {
                client.management()
            } else {
                client.management().because(reason.trim())
            };
            Ok(mgmt.delete_factors(&peer, password, otp).await?)
        })
        .await
    }

    pub async fn admin_delete_account(&self, address: String, reason: String) -> CoreResult<bool> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let peer = PeerAddress::parse(address.trim())?;
            let mgmt = if reason.trim().is_empty() {
                client.management()
            } else {
                client.management().because(reason.trim())
            };
            Ok(mgmt.delete_account(&peer).await?)
        })
        .await
    }

    pub async fn admin_moderate_profile(
        &self,
        address: String,
        field: String,
        delete_picture: bool,
        reason: String,
    ) -> CoreResult<bool> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let peer = PeerAddress::parse(address.trim())?;
            let mgmt = if reason.trim().is_empty() {
                client.management()
            } else {
                client.management().because(reason.trim())
            };
            if delete_picture {
                return Ok(mgmt.delete_picture(&peer).await?);
            }
            let parsed = match field.trim().to_ascii_lowercase().as_str() {
                "display_name" | "displayname" => InformationFieldName::DisplayName,
                "first_name" | "firstname" => InformationFieldName::FirstName,
                "middle_name" | "middlename" => InformationFieldName::MiddleName,
                "last_name" | "lastname" => InformationFieldName::LastName,
                "email_address" | "emailaddress" => InformationFieldName::EmailAddress,
                "phone_number" | "phonenumber" => InformationFieldName::PhoneNumber,
                "birthday" => InformationFieldName::Birthday,
                "url" => InformationFieldName::Url,
                "status" => InformationFieldName::Status,
                "accent_color" | "accentcolor" => InformationFieldName::AccentColor,
                "biography" => InformationFieldName::Biography,
                "location" => InformationFieldName::Location,
                _ => return Err(err("Unknown profile field")),
            };
            Ok(mgmt.delete_information_field(&peer, parsed).await?)
        })
        .await
    }

    pub async fn admin_transfer_bot(
        &self,
        bot_address: String,
        new_owner: String,
        reason: String,
    ) -> CoreResult<bool> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let bot = PeerAddress::parse(bot_address.trim())?;
            let owner = PeerAddress::parse(new_owner.trim())?;
            let mgmt = if reason.trim().is_empty() {
                client.management()
            } else {
                client.management().because(reason.trim())
            };
            Ok(mgmt.transfer_bot(&bot, &owner).await?)
        })
        .await
    }

    pub async fn admin_list_spaces(
        &self,
        kind: String,
        private_spaces: bool,
        query: String,
        page: i32,
    ) -> CoreResult<Vec<AdminSpaceRow>> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let normalized = match kind.trim().to_ascii_lowercase().as_str() {
                "chat" | "chats" => "chats",
                "board" | "boards" => "boards",
                _ => return Err(err("Unknown space kind; expected chats or boards.")),
            };
            let q = (!query.trim().is_empty()).then_some(query.trim());
            let list = client
                .management()
                .list_spaces(normalized, private_spaces, q, page.max(1))
                .await?
                .items;
            Ok(list
                .into_iter()
                .map(|s| AdminSpaceRow {
                    address: s.address,
                    private_space: s.private_space,
                    owner: s.owner.map(|o| o.to_string()).unwrap_or_default(),
                    listed: s.listed,
                })
                .collect())
        })
        .await
    }

    pub async fn admin_withhold_space(&self, space: String, reason: String) -> CoreResult<bool> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let addr = SpaceAddress::parse(space.trim())?;
            let mgmt = if reason.trim().is_empty() {
                client.management()
            } else {
                client.management().because(reason.trim())
            };
            Ok(mgmt.withhold_space(&addr).await?)
        })
        .await
    }

    pub async fn admin_list_reports(&self, page: i32) -> CoreResult<Vec<AdminReportRow>> {
        let client = self.inner.client.clone();
        on_rt(async move {
            Ok(client
                .management()
                .list_reports(page.max(1))
                .await?
                .items
                .into_iter()
                .map(|r| AdminReportRow {
                    subject: r.subject,
                    reporters: r.reporters,
                    reasons: r.reasons,
                })
                .collect())
        })
        .await
    }

    pub async fn admin_get_report_entries(
        &self,
        subject: String,
    ) -> CoreResult<Vec<AdminReportDetailRow>> {
        let client = self.inner.client.clone();
        on_rt(async move {
            Ok(client
                .management()
                .get_reports(subject.trim())
                .await?
                .into_iter()
                .map(|r| AdminReportDetailRow {
                    reporter: r.reporter.to_string(),
                    reason: r.reason,
                    note: r.note.unwrap_or_default(),
                })
                .collect())
        })
        .await
    }

    pub async fn admin_delete_reports(&self, subject: String, reason: String) -> CoreResult<bool> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let mgmt = if reason.trim().is_empty() {
                client.management()
            } else {
                client.management().because(reason.trim())
            };
            Ok(mgmt.delete_reports(subject.trim()).await?)
        })
        .await
    }

    pub async fn admin_list_log(&self, page: i32) -> CoreResult<Vec<AdminLogRow>> {
        let client = self.inner.client.clone();
        on_rt(async move {
            Ok(client
                .management()
                .list_log(None, None, None, page.max(1))
                .await?
                .items
                .into_iter()
                .map(|l| AdminLogRow {
                    actor: l.actor.to_string(),
                    method: l.method,
                    target: l.target.unwrap_or_default(),
                    detail: l.detail.unwrap_or_default(),
                })
                .collect())
        })
        .await
    }

    pub async fn admin_list_blocks(&self, page: i32) -> CoreResult<Vec<AdminBlockRow>> {
        let client = self.inner.client.clone();
        on_rt(async move {
            Ok(client
                .management()
                .list_blocks(page.max(1))
                .await?
                .items
                .into_iter()
                .map(|b| AdminBlockRow {
                    subject: b.subject.to_string(),
                    note: b.note.unwrap_or_default(),
                    actor: b.actor.to_string(),
                    created: b.created,
                })
                .collect())
        })
        .await
    }

    pub async fn admin_block(
        &self,
        subject: String,
        note: String,
        reason: String,
    ) -> CoreResult<bool> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let peer = PeerAddress::parse(subject.trim())?;
            let note_opt = (!note.trim().is_empty()).then_some(note.trim());
            let mgmt = if reason.trim().is_empty() {
                client.management()
            } else {
                client.management().because(reason.trim())
            };
            Ok(mgmt.block(&peer, note_opt).await?)
        })
        .await
    }

    pub async fn admin_unblock(&self, subject: String, reason: String) -> CoreResult<bool> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let peer = PeerAddress::parse(subject.trim())?;
            let mgmt = if reason.trim().is_empty() {
                client.management()
            } else {
                client.management().because(reason.trim())
            };
            Ok(mgmt.unblock(&peer).await?)
        })
        .await
    }

    pub async fn admin_list_administrators(&self) -> CoreResult<Vec<AdminRoleRow>> {
        let client = self.inner.client.clone();
        on_rt(async move {
            Ok(client
                .management()
                .list_administrators()
                .await?
                .into_iter()
                .map(|a| AdminRoleRow {
                    address: a.address.to_string(),
                    permissions: a
                        .permissions
                        .into_iter()
                        .map(|p| p.name().to_owned())
                        .collect(),
                    configured: a.configured,
                })
                .collect())
        })
        .await
    }

    pub async fn admin_promote(
        &self,
        address: String,
        permissions: Vec<String>,
        reason: String,
    ) -> CoreResult<bool> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let peer = PeerAddress::parse(address.trim())?;
            let mut perms = Vec::with_capacity(permissions.len());
            for p in &permissions {
                let trimmed = p.trim();
                if trimmed.is_empty() {
                    continue;
                }
                let parsed = parse_mgmt_perm(trimmed)
                    .ok_or_else(|| err(format!("Unknown management permission: {trimmed}")))?;
                perms.push(parsed);
            }
            let mgmt = if reason.trim().is_empty() {
                client.management()
            } else {
                client.management().because(reason.trim())
            };
            Ok(mgmt.promote(&peer, &perms).await?)
        })
        .await
    }

    pub async fn admin_demote(&self, address: String, reason: String) -> CoreResult<bool> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let peer = PeerAddress::parse(address.trim())?;
            let mgmt = if reason.trim().is_empty() {
                client.management()
            } else {
                client.management().because(reason.trim())
            };
            Ok(mgmt.demote(&peer).await?)
        })
        .await
    }

    pub async fn admin_set_registration(
        &self,
        open: Option<bool>,
        invitations: Option<String>,
    ) -> CoreResult<bool> {
        let client = self.inner.client.clone();
        on_rt(async move {
            Ok(client
                .management()
                .set_registration(open, invitations.as_deref())
                .await?)
        })
        .await
    }

    pub async fn admin_list_invitations(&self, page: i32) -> CoreResult<Vec<AdminInvitationRow>> {
        let client = self.inner.client.clone();
        on_rt(async move {
            Ok(client
                .management()
                .list_invitations(page.max(1))
                .await?
                .items
                .into_iter()
                .map(|i| AdminInvitationRow {
                    id: i.invitation.invitation_uuid.to_string(),
                    code: format!("{}/{} uses", i.invitation.uses, i.invitation.max_uses),
                    creator: i.creator.map(|c| c.to_string()).unwrap_or_default(),
                })
                .collect())
        })
        .await
    }

    pub async fn admin_delete_invitation(&self, id: String) -> CoreResult<bool> {
        let client = self.inner.client.clone();
        on_rt(async move {
            Ok(client
                .management()
                .delete_invitation(Uuid::parse_str(id.trim())?)
                .await?)
        })
        .await
    }

    pub async fn admin_host_keys(&self, domain: String) -> CoreResult<AdminHostKeysInfo> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let hk = client.management().get_host_keys(domain.trim()).await?;
            Ok(AdminHostKeysInfo {
                domain: hk.domain,
                known: hk
                    .known
                    .into_iter()
                    .map(|k| k.fingerprint.iter().map(|b| format!("{b:02x}")).collect())
                    .collect(),
                published: hk
                    .published
                    .into_iter()
                    .map(|k| k.fingerprint.iter().map(|b| format!("{b:02x}")).collect())
                    .collect(),
            })
        })
        .await
    }

    pub async fn admin_accept_host_keys(&self, domain: String) -> CoreResult<bool> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let hk = client.management().get_host_keys(domain.trim()).await?;
            let keys: Vec<HostKeyFingerprint> = hk.published;
            if keys.is_empty() {
                return Err(err("No published host keys are available to accept."));
            }
            Ok(client
                .management()
                .accept_host_keys(domain.trim(), &keys)
                .await?)
        })
        .await
    }

    pub async fn admin_announce(&self, title: String, text: String) -> CoreResult<bool> {
        let client = self.inner.client.clone();
        on_rt(async move {
            Ok(client
                .management()
                .announce(title.trim(), text.trim())
                .await?)
        })
        .await
    }
}
