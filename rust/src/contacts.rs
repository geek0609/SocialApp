use super::{Account, CoreResult, PeerAddress, Uuid, check_size, device_fingerprint, err, on_rt};
use rsocialbox::{client::ContactGroup, objects::ContactLink};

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
pub struct ContactAccess {
    pub fingerprint: String,
    pub previous_addresses: Vec<String>,
    pub issued: Vec<String>,
    pub received: String,
    pub gone: bool,
}

#[uniffi::export]
impl Account {
    pub async fn contact_lists(&self) -> CoreResult<Vec<ContactList>> {
        let client = self.inner.client.clone();
        on_rt(async move {
            client.sync().pull().await?;
            Ok(client.contacts().list_groups().await?.into_iter().map(|group| ContactList {
                id: group.group_uuid.to_string(),
                name: group.name,
                members: group.members.iter().map(ToString::to_string).collect(),
            }).collect())
        }).await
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
            client.contacts().save_group(&ContactGroup {
                group_uuid: if list.id.is_empty() { Uuid::new_v4() } else { Uuid::parse_str(&list.id)? },
                name: list.name.trim().to_owned(),
                members,
            }).await?;
            Ok(())
        }).await
    }

    pub async fn delete_contact_list(&self, id: String) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            client.sync().pull().await?;
            client.contacts().delete_group(&Uuid::parse_str(&id)?).await?;
            Ok(())
        }).await
    }

    pub async fn contact_invites(&self) -> CoreResult<Vec<ContactInvite>> {
        let client = self.inner.client.clone();
        on_rt(async move {
            client.sync().pull().await?;
            Ok(client.contacts().links().await?.into_iter().map(|link| ContactInvite {
                id: link.pass.pass_uuid.to_string(),
                link: link.to_string(),
            }).collect())
        }).await
    }

    pub async fn create_contact_invite(&self) -> CoreResult<String> {
        let client = self.inner.client.clone();
        on_rt(async move { Ok(client.contacts().create_link().await?.to_string()) }).await
    }

    pub async fn revoke_contact_invite(&self, id: String) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            client.contacts().revoke_link(&Uuid::parse_str(&id)?).await?;
            Ok(())
        }).await
    }

    pub fn contact_invite_address(&self, link: String) -> CoreResult<String> {
        Ok(ContactLink::parse(link.trim())?.address.to_string())
    }

    pub async fn open_contact_invite(&self, link: String) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            client.contacts().open_link(&ContactLink::parse(link.trim())?).await?;
            Ok(())
        }).await
    }

    pub async fn export_contact_card(&self, address: String, password: String) -> CoreResult<Vec<u8>> {
        let client = self.inner.client.clone();
        on_rt(async move {
            Ok(client.contacts().export_card(&PeerAddress::parse(&address)?, (!password.is_empty()).then_some(password.as_str())).await?)
        }).await
    }

    pub async fn import_contact_card(&self, bytes: Vec<u8>, password: String) -> CoreResult<String> {
        let client = self.inner.client.clone();
        on_rt(async move {
            check_size(bytes.len())?;
            let contact = client.contacts().import_card(&bytes, (!password.is_empty()).then_some(password.as_str())).await?;
            Ok(contact.address.to_string())
        }).await
    }

    pub async fn contact_access(&self, address: String) -> CoreResult<ContactAccess> {
        let client = self.inner.client.clone();
        on_rt(async move {
            client.sync().pull().await?;
            let peer = PeerAddress::parse(&address)?;
            let contacts = client.contacts();
            let contact = contacts.get(&peer).await?.ok_or_else(|| err("Contact not found"))?;
            let gone = contact.is_gone();
            let fingerprint = if gone {
                String::new()
            } else {
                let state = contacts.resolve_fresh(&peer, true).await?;
                let key = state.account_key().ok_or_else(|| err("Account key missing"))?;
                if contact.account_key.as_ref().is_some_and(|pinned| pinned != key) {
                    return Err(err("Account key changed. Verify the new identity before trusting it."));
                }
                device_fingerprint(key)
            };
            let issued = contacts.issued(&peer).await?.map(|mut grant| {
                grant.scopes.push("reach".into());
                grant.scopes.sort();
                grant.scopes.dedup();
                grant.scopes
            }).unwrap_or_default();
            let received = if gone { "Unavailable".to_owned() } else {
                contacts.check(&peer).await?.map(|check| format!("{:?}", check.status)).unwrap_or_else(|| "None".to_owned())
            };
            Ok(ContactAccess {
                fingerprint, gone, issued, received,
                previous_addresses: contact.addresses.iter().map(ToString::to_string).collect(),
            })
        }).await
    }

    pub async fn revoke_contact_grant(&self, address: String) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            client.contacts().revoke(&PeerAddress::parse(&address)?).await?;
            Ok(())
        }).await
    }
}
