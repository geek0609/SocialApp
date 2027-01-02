use super::{check_size, err, on_rt, Account, CoreResult};
use rsocialbox::{
    client::Pictures,
    objects::{Hotlink, InformationFieldName as Field, PrivacyState},
};

const FIELDS: &[Field] = &[
    Field::DisplayName,
    Field::FirstName,
    Field::MiddleName,
    Field::LastName,
    Field::EmailAddress,
    Field::PhoneNumber,
    Field::Birthday,
    Field::Url,
    Field::Status,
    Field::AccentColor,
    Field::Biography,
    Field::Location,
];

#[derive(uniffi::Record)]
pub struct ProfileValue {
    pub field: String,
    pub value: String,
    pub visibility: String,
    pub present: bool,
}

fn field(name: &str) -> CoreResult<Field> {
    FIELDS
        .iter()
        .copied()
        .find(|f| format!("{f:?}") == name)
        .ok_or_else(|| err("Unsupported field"))
}

fn visibility(name: &str) -> CoreResult<PrivacyState> {
    match name {
        "Public" => Ok(PrivacyState::Public),
        "Contacts" => Ok(PrivacyState::Contacts),
        "Private" => Ok(PrivacyState::Private),
        _ => Err(err("Choose who can see this field.")),
    }
}

#[uniffi::export]
impl Account {
    pub async fn profile_values(&self) -> CoreResult<Vec<ProfileValue>> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let fields = client.list_information_fields().await?;
            Ok(FIELDS
                .iter()
                .map(|name| {
                    let found = fields.iter().find(|row| row.name == *name);
                    ProfileValue {
                        field: format!("{name:?}"),
                        value: found.map(|row| row.value.clone()).unwrap_or_default(),
                        visibility: found
                            .and_then(|row| row.privacy)
                            .map(|p| format!("{p:?}"))
                            .unwrap_or_default(),
                        present: found.is_some(),
                    }
                })
                .collect())
        })
        .await
    }

    pub async fn save_profile_value(
        &self,
        original: ProfileValue,
        value: String,
        audience: String,
    ) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let key = field(&original.field)?;
            let desired = visibility(&audience)?;
            let changed = if !original.present {
                client
                    .add_information_field(key, value.trim(), Some(desired))
                    .await?
            } else if audience != original.visibility {
                if original.value.trim() != value.trim() {
                    return Err(err("Save the audience separately from the value."));
                }
                client.update_information_privacy(key, desired).await?
            } else {
                client.update_information_field(key, value.trim()).await?
            };
            if !changed {
                return Err(err("The server did not confirm the change."));
            }
            Ok(())
        })
        .await
    }

    pub async fn delete_profile_value(&self, name: String) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            if !client.delete_information_field(field(&name)?).await? {
                return Err(err("The server did not remove the field."));
            }
            Ok(())
        })
        .await
    }

    pub async fn profile_image(&self) -> CoreResult<Option<Vec<u8>>> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let peer = client
                .resolve_peer(client.address().ok_or_else(|| err("Sign in again."))?)
                .await?;
            client
                .pictures()
                .of_peer(&peer)
                .await?
                .map(|bytes| Pictures::to_png(&bytes).map_err(Into::into))
                .transpose()
        })
        .await
    }

    pub async fn set_profile_image(&self, bytes: Option<Vec<u8>>) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            if let Some(image) = bytes {
                check_size(image.len())?;
                client.set_picture(&Pictures::prepare(&image)?).await?;
            } else if !client.delete_picture().await? {
                return Err(err("Picture removal failed."));
            }
            Ok(())
        })
        .await
    }

    pub async fn resolve_social_link(&self, text: String) -> CoreResult<String> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let link = Hotlink::parse(text.trim())?;
            let result = client
                .links()
                .resolve(&link)
                .await?
                .ok_or_else(|| err("The origin could not verify this link."))?;
            if let Some(file) = result.file {
                Ok(format!(
                    "{} · {} bytes\n{}",
                    file.name, file.size, file.content_type
                ))
            } else if let Some(peer) = result.peer {
                Ok(format!("Account · {}", peer.address))
            } else if let Some(post) = result.board_item {
                let content = post.content.ok_or_else(|| err("Post unavailable."))?;
                Ok(format!(
                    "{}\n{}",
                    content.title.unwrap_or_default(),
                    content.text.unwrap_or_default()
                ))
            } else if let Some(message) = result.chat_message {
                Ok(message
                    .content
                    .and_then(|c| c.text)
                    .unwrap_or_else(|| "No message text".into()))
            } else if let Some(board) = result.board {
                Ok(format!("{} · {} posts", board.board, board.posts))
            } else if let Some(chat) = result.chat {
                Ok(format!("{} · {} members", chat.chat, chat.members))
            } else {
                Err(err("Unsupported link."))
            }
        })
        .await
    }
}
