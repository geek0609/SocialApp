use super::{
    check_size, device_fingerprint, err, on_rt, Account, ContactItem, CoreResult, PeerAddress, Uuid,
};
use rsocialbox::objects::ContactTrust;
use rsocialbox::{client::ContactGroup, error::VerificationReason, objects::ContactLink};

#[derive(uniffi::Record)]
pub struct ContactList {
    pub id: String,
    pub name: String,
    pub members: Vec<String>,
}

#[derive(uniffi::Record)]
pub struct ContactInvite {
    pub id: String,
    pub link: String,
}

#[derive(uniffi::Record)]
pub struct ContactRequestItem {
    pub id: String,
    pub from: String,
    pub note: String,
    pub time: i64,
}

#[derive(uniffi::Record)]
pub struct ContactAccess {
    pub fingerprint: String,
    pub new_fingerprint: String,
    pub previous_addresses: Vec<String>,
    pub current_address: String,
    pub issued: Vec<String>,
    pub received: String,
    pub gone: bool,
    pub key_changed: bool,
    pub replaced: bool,
    pub deleted: bool,
    pub compromised_sessions: u32,
    pub conflict: String,
}

#[uniffi::export]
impl Account {
    pub async fn contact_lists(&self) -> CoreResult<Vec<ContactList>> {
        let client = self.inner.client.clone();
        on_rt(async move {
            client.sync().pull().await?;
            Ok(client
                .contacts()
                .list_groups()
                .await?
                .into_iter()
                .map(|group| ContactList {
                    id: group.group_uuid.to_string(),
                    name: group.name,
                    members: group.members.iter().map(ToString::to_string).collect(),
                })
                .collect())
        })
        .await
    }

    pub async fn save_contact_list(&self, list: ContactList) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let mut members = Vec::new();
            for text in list.members {
                let address = PeerAddress::parse(text.trim())?;
                if !members.contains(&address) {
                    members.push(address);
                }
            }
            client
                .contacts()
                .save_group(&ContactGroup {
                    group_uuid: if list.id.is_empty() {
                        Uuid::new_v4()
                    } else {
                        Uuid::parse_str(&list.id)?
                    },
                    name: list.name.trim().to_owned(),
                    members,
                })
                .await?;
            Ok(())
        })
        .await
    }

    pub async fn delete_contact_list(&self, id: String) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            client.sync().pull().await?;
            client
                .contacts()
                .delete_group(&Uuid::parse_str(&id)?)
                .await?;
            Ok(())
        })
        .await
    }

    pub async fn contact_invites(&self) -> CoreResult<Vec<ContactInvite>> {
        let client = self.inner.client.clone();
        on_rt(async move {
            client.sync().pull().await?;
            Ok(client
                .contacts()
                .links()
                .await?
                .into_iter()
                .map(|link| ContactInvite {
                    id: link.pass.pass_uuid.to_string(),
                    link: link.to_string(),
                })
                .collect())
        })
        .await
    }

    pub async fn create_contact_invite(&self) -> CoreResult<String> {
        let client = self.inner.client.clone();
        on_rt(async move { Ok(client.contacts().create_link().await?.to_string()) }).await
    }

    pub async fn revoke_contact_invite(&self, id: String) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            client
                .contacts()
                .revoke_link(&Uuid::parse_str(&id)?)
                .await?;
            Ok(())
        })
        .await
    }

    pub fn contact_invite_address(&self, link: String) -> CoreResult<String> {
        Ok(ContactLink::parse(link.trim())?.address.to_string())
    }

    pub async fn open_contact_invite(&self, link: String) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            client
                .contacts()
                .open_link(&ContactLink::parse(link.trim())?)
                .await?;
            Ok(())
        })
        .await
    }

    pub async fn contact_requests(&self) -> CoreResult<Vec<ContactRequestItem>> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let _ = client.inbox().sync().await;
            let contacts = client.contacts();
            let entries = contacts.list_requests().await;
            let mut out = Vec::new();
            for entry in entries {
                let opened = contacts.open_request(&entry).await.ok().flatten();
                let from = opened
                    .as_ref()
                    .and_then(|r| r.pass.grant.as_ref().map(|g| g.grantor.to_string()))
                    .or_else(|| entry.summary.as_ref().map(|s| s.from.to_string()))
                    .unwrap_or_default();
                let time = entry.summary.as_ref().map(|s| s.time).unwrap_or(0);
                let note = opened.and_then(|r| r.note).unwrap_or_default();
                out.push(ContactRequestItem {
                    id: entry.state_name(),
                    from,
                    note,
                    time,
                });
            }
            Ok(out)
        })
        .await
    }

    pub async fn answer_contact_request(&self, id: String, accept: bool) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move {
            let entry = inner.find_mail(&id).await?;
            if accept {
                inner.client.contacts().accept_request(&entry).await?;
            } else {
                inner.client.contacts().decline_request(&entry).await?;
            }
            Ok(())
        })
        .await
    }

    pub async fn export_contact_card(
        &self,
        address: String,
        password: String,
    ) -> CoreResult<Vec<u8>> {
        let client = self.inner.client.clone();
        on_rt(async move {
            Ok(client
                .contacts()
                .export_card(
                    &PeerAddress::parse(&address)?,
                    (!password.is_empty()).then_some(password.as_str()),
                )
                .await?)
        })
        .await
    }

    pub async fn import_contact_card(
        &self,
        bytes: Vec<u8>,
        password: String,
    ) -> CoreResult<String> {
        let client = self.inner.client.clone();
        on_rt(async move {
            check_size(bytes.len())?;
            let contact = client
                .contacts()
                .import_card(&bytes, (!password.is_empty()).then_some(password.as_str()))
                .await?;
            Ok(contact.address.to_string())
        })
        .await
    }

    pub async fn contact_access(&self, address: String) -> CoreResult<ContactAccess> {
        let client = self.inner.client.clone();
        on_rt(async move {
            client.sync().pull().await?;
            let peer = PeerAddress::parse(&address)?;
            let contacts = client.contacts();
            let contact = contacts
                .get(&peer)
                .await?
                .ok_or_else(|| err("Contact not found"))?;
            let gone = contact.is_gone();
            let mut replaced = contacts.is_replaced(&peer).await.unwrap_or(false);
            let deleted = contacts.is_deleted(&peer).await.unwrap_or(false);
            let mut key_changed = contacts.is_key_changed(&peer).await.unwrap_or(false);
            let mut fingerprint = contact
                .account_key
                .as_ref()
                .map(device_fingerprint)
                .unwrap_or_default();
            let mut new_fingerprint = String::new();
            let mut current_address = peer.to_string();
            let mut compromised_sessions = 0u32;
            let mut conflict = contacts.relationships_problem().unwrap_or_default();

            if !gone {
                match contacts.resolve_fresh(&peer, true).await {
                    Ok(state) => {
                        current_address = state.address().to_string();
                        compromised_sessions =
                            state.sessions().iter().filter(|s| s.compromised).count() as u32;
                        if let Some(key) = state.account_key() {
                            // A verified account key rotation already updated the pinned contact.
                            fingerprint = device_fingerprint(key);
                        }
                    }
                    Err(e) => {
                        if let rsocialbox::Error::Verification { reason, .. } = &e {
                            match reason {
                                VerificationReason::AccountReplaced => replaced = true,
                                VerificationReason::KeyChanged => key_changed = true,
                                _ => {}
                            }
                            if replaced || key_changed {
                                if let Ok(unpinned) = client.resolve_account_state(&peer).await {
                                    if let Some(key) = unpinned.account_key() {
                                        new_fingerprint = device_fingerprint(key);
                                    }
                                }
                            }
                        }
                        if contacts.is_replaced(&peer).await.unwrap_or(false) {
                            replaced = true;
                        }
                        if conflict.is_empty() {
                            conflict = e.to_string();
                        }
                    }
                }
            }
            let issued = contacts
                .issued(&peer)
                .await?
                .map(|mut grant| {
                    grant.scopes.push("reach".into());
                    grant.scopes.sort();
                    grant.scopes.dedup();
                    grant.scopes
                })
                .unwrap_or_default();
            let received = if gone {
                "Unavailable".to_owned()
            } else {
                contacts
                    .check(&peer)
                    .await?
                    .map(|check| format!("{:?}", check.status))
                    .unwrap_or_else(|| "None".to_owned())
            };
            Ok(ContactAccess {
                fingerprint,
                new_fingerprint,
                gone,
                issued,
                received,
                previous_addresses: contact.addresses.iter().map(ToString::to_string).collect(),
                current_address,
                key_changed,
                replaced,
                deleted,
                compromised_sessions,
                conflict,
            })
        })
        .await
    }

    pub async fn accept_contact_key_change(&self, address: String) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let peer = PeerAddress::parse(&address)?;
            client.contacts().replace(&peer).await?;
            Ok(())
        })
        .await
    }

    pub async fn revoke_contact_grant(&self, address: String) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            client
                .contacts()
                .revoke(&PeerAddress::parse(&address)?)
                .await?;
            Ok(())
        })
        .await
    }

    pub async fn relationships_problem(&self) -> CoreResult<String> {
        let client = self.inner.client.clone();
        on_rt(async move {
            Ok(client
                .contacts()
                .relationships_problem()
                .unwrap_or_default())
        })
        .await
    }
}

#[uniffi::export]
impl Account {
    pub async fn contacts(&self) -> CoreResult<Vec<ContactItem>> {
        let inner = self.inner.clone();
        on_rt(async move { inner.contacts().await }).await
    }

    pub async fn request_contact(&self, address: String) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.request_contact(address).await }).await
    }

    pub async fn update_contact(
        &self,
        address: String,
        display_name: String,
        notes: String,
    ) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.update_contact(address, display_name, notes).await }).await
    }

    pub async fn set_contact_trust(&self, address: String, trusted: bool) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.set_contact_trust(address, trusted).await }).await
    }

    pub async fn set_contact_blocked(&self, address: String, blocked: bool) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.set_contact_blocked(address, blocked).await }).await
    }

    pub async fn delete_contact(&self, address: String) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.delete_contact(address).await }).await
    }
}

impl super::AccountInner {
    pub async fn contacts(&self) -> CoreResult<Vec<ContactItem>> {
        let contacts = self.client.contacts();
        let mut rows = contacts.list().await?;
        rows.sort_by(|a, b| {
            let an = a.display_name.as_deref().unwrap_or_default().to_lowercase();
            let bn = b.display_name.as_deref().unwrap_or_default().to_lowercase();
            an.cmp(&bn)
                .then_with(|| a.address.to_string().cmp(&b.address.to_string()))
        });
        Ok(rows
            .into_iter()
            .map(|c| {
                let addr = c.address.to_string();
                let trust = match c.trust {
                    ContactTrust::Trusted => "trusted",
                    ContactTrust::Blocked => "blocked",
                    ContactTrust::Known => "known",
                };
                ContactItem {
                    display_name: c.display_name.unwrap_or_else(|| addr.clone()),
                    address: addr,
                    notes: c.notes.unwrap_or_default(),
                    trust: trust.into(),
                    verified: matches!(c.trust, ContactTrust::Trusted),
                    blocked: matches!(c.trust, ContactTrust::Blocked),
                }
            })
            .collect())
    }

    pub async fn request_contact(&self, address: String) -> CoreResult<()> {
        self.client
            .contacts()
            .request(&PeerAddress::parse(&address)?, None)
            .await?;
        Ok(())
    }

    pub async fn update_contact(
        &self,
        address: String,
        display_name: String,
        notes: String,
    ) -> CoreResult<()> {
        let peer = PeerAddress::parse(&address)?;
        let contacts = self.client.contacts();
        let mut contact = contacts
            .get(&peer)
            .await?
            .ok_or_else(|| err("Contact not found"))?;
        contact.display_name =
            (!display_name.trim().is_empty()).then_some(display_name.trim().to_owned());
        contact.notes = (!notes.trim().is_empty()).then_some(notes.trim().to_owned());
        contacts.put(&contact).await?;
        Ok(())
    }

    pub async fn set_contact_trust(&self, address: String, trusted: bool) -> CoreResult<()> {
        let peer = PeerAddress::parse(&address)?;
        let trust = if trusted {
            ContactTrust::Trusted
        } else {
            ContactTrust::Known
        };
        self.client.contacts().set_trust(&peer, trust).await?;
        Ok(())
    }

    pub async fn set_contact_blocked(&self, address: String, blocked: bool) -> CoreResult<()> {
        let peer = PeerAddress::parse(&address)?;
        let contacts = self.client.contacts();
        if blocked {
            contacts.block(&peer).await?;
        } else {
            contacts.unblock(&peer).await?;
        }
        Ok(())
    }

    pub async fn delete_contact(&self, address: String) -> CoreResult<()> {
        self.client
            .contacts()
            .delete(&PeerAddress::parse(&address)?)
            .await?;
        Ok(())
    }
}
