use super::{
    check_size, device_fingerprint, err, on_rt, Account, BotSummary, CoreResult, CreatedBot,
    PeerAddress, SpaceAddress, Uuid,
};
use rsocialbox::client::{Bots, Pictures};
use rsocialbox::crypto::TypedKey;
use rsocialbox::objects::{BotCommand, BotFeature, BotRequirements, SpacePermission, SpaceType};

#[derive(uniffi::Record)]
pub struct BotCommandItem {
    pub command: String,
    pub description: String,
}

#[derive(uniffi::Record)]
pub struct BotDetail {
    pub address: String,
    pub created: i64,
    pub enabled_features: Vec<String>,
    pub allowed_features: Vec<String>,
    pub commands: Vec<BotCommandItem>,
    pub key_fingerprints: Vec<String>,
    pub raw_keys: Vec<String>,
}

fn feature_name(f: &BotFeature) -> &'static str {
    match f {
        BotFeature::Inbox => "inbox",
        BotFeature::Notifications => "notifications",
        BotFeature::DirectChats => "direct_chats",
        BotFeature::Groups => "groups",
        BotFeature::Boards => "boards",
        BotFeature::Files => "files",
        BotFeature::Remote => "remote",
        BotFeature::Admin => "admin",
        BotFeature::Aliases => "aliases",
        BotFeature::Calls => "calls",
        BotFeature::Unknown => "unknown",
    }
}

fn parse_feature(name: &str) -> Option<BotFeature> {
    match name.trim().to_ascii_lowercase().as_str() {
        "inbox" => Some(BotFeature::Inbox),
        "notifications" => Some(BotFeature::Notifications),
        "direct_chats" => Some(BotFeature::DirectChats),
        "groups" => Some(BotFeature::Groups),
        "boards" => Some(BotFeature::Boards),
        "files" => Some(BotFeature::Files),
        "remote" => Some(BotFeature::Remote),
        "admin" => Some(BotFeature::Admin),
        "aliases" => Some(BotFeature::Aliases),
        "calls" => Some(BotFeature::Calls),
        _ => None,
    }
}

fn map_bot_info(info: rsocialbox::objects::BotInfo) -> BotDetail {
    BotDetail {
        address: info.address.to_string(),
        created: info.created,
        enabled_features: info
            .enabled
            .iter()
            .map(|f| feature_name(f).to_owned())
            .collect(),
        allowed_features: info
            .features
            .iter()
            .map(|f| feature_name(f).to_owned())
            .collect(),
        commands: info
            .commands
            .into_iter()
            .map(|c| BotCommandItem {
                command: c.command,
                description: c.description.unwrap_or_default(),
            })
            .collect(),
        key_fingerprints: info.keys.iter().map(device_fingerprint).collect(),
        raw_keys: info.keys.into_iter().map(|k| k.to_string()).collect(),
    }
}

#[uniffi::export]
impl Account {
    pub async fn bot_detail(&self, address: String) -> CoreResult<BotDetail> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let info = client
                .bots()
                .get(&PeerAddress::parse(address.trim())?)
                .await?;
            Ok(map_bot_info(info))
        })
        .await
    }

    pub async fn bot_set_commands(
        &self,
        address: String,
        commands: Vec<BotCommandItem>,
    ) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let peer = PeerAddress::parse(address.trim())?;
            let native: Vec<BotCommand> = commands
                .into_iter()
                .map(|c| BotCommand {
                    command: c
                        .command
                        .trim()
                        .trim_start_matches('/')
                        .to_ascii_lowercase(),
                    description: (!c.description.trim().is_empty())
                        .then_some(c.description.trim().to_owned()),
                })
                .collect();
            client.bots().set_commands(&peer, &native).await?;
            Ok(())
        })
        .await
    }

    pub async fn bot_set_features(
        &self,
        address: String,
        features: Vec<String>,
    ) -> CoreResult<BotDetail> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let peer = PeerAddress::parse(address.trim())?;
            let mut native = Vec::with_capacity(features.len());
            for f in &features {
                let parsed = parse_feature(f)
                    .ok_or_else(|| err(format!("Unknown bot feature: {}", f.trim())))?;
                native.push(parsed);
            }
            let info = client.bots().set_features(&peer, &native).await?;
            Ok(map_bot_info(info))
        })
        .await
    }

    pub async fn bot_set_requirements(
        &self,
        address: String,
        permissions: Vec<String>,
        scopes: Vec<String>,
    ) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let peer = PeerAddress::parse(address.trim())?;
            let mut perms = Vec::with_capacity(permissions.len());
            for p in &permissions {
                let trimmed = p.trim();
                if trimmed.is_empty() {
                    continue;
                }
                let parsed = SpacePermission::from_name(trimmed.to_ascii_lowercase().as_str())
                    .ok_or_else(|| err(format!("Unknown space permission: {trimmed}")))?;
                perms.push(parsed);
            }
            let req = BotRequirements {
                permissions: perms,
                scopes: scopes
                    .into_iter()
                    .map(|s| s.trim().to_owned())
                    .filter(|s| !s.is_empty())
                    .collect(),
            };
            client.bots().set_requirements(&peer, &req).await?;
            Ok(())
        })
        .await
    }

    pub async fn bot_issue_key(&self, address: String, password: String) -> CoreResult<Vec<u8>> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let peer = PeerAddress::parse(address.trim())?;
            let key = client.bots().issue_key(&peer).await?;
            let pass = (!password.is_empty()).then_some(password.as_str());
            Ok(Bots::export(&key, pass)?)
        })
        .await
    }

    pub async fn bot_revoke_key(&self, address: String, raw_key: String) -> CoreResult<bool> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let peer = PeerAddress::parse(address.trim())?;
            let parsed =
                TypedKey::parse(raw_key.trim()).map_err(|e| err(format!("Invalid key: {e}")))?;
            Ok(client.bots().revoke_key(&peer, &parsed).await?)
        })
        .await
    }

    pub async fn bot_put_picture(&self, bytes: Vec<u8>) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            check_size(bytes.len())?;
            let prepared = Pictures::prepare_alias(&bytes)?;
            client.bots().put_picture(&prepared).await?;
            Ok(())
        })
        .await
    }

    pub async fn bot_press_button(
        &self,
        bot_address: String,
        action: String,
        message_id: String,
        chat_id: String,
        space: String,
    ) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move {
            let bot = PeerAddress::parse(bot_address.trim())?;
            let msg_uuid = Uuid::parse_str(message_id.trim())?;
            let chat_uuid = (!chat_id.trim().is_empty())
                .then(|| Uuid::parse_str(chat_id.trim()))
                .transpose()?;
            let space_trimmed = space.trim();
            let space_opt = (!space_trimmed.is_empty()).then_some(space_trimmed);
            let content_sha256 = if let Some(cid) = chat_uuid.as_ref() {
                let _ = inner.sync_direct().await;
                let direct = inner
                    .client
                    .chats()
                    .direct(cid)
                    .await?
                    .ok_or_else(|| err("Chat not found"))?;
                let view = direct
                    .messages
                    .into_iter()
                    .find(|m| {
                        m.message
                            .as_ref()
                            .is_some_and(|msg| msg.message_uuid == msg_uuid)
                    })
                    .ok_or_else(|| err("Message not found"))?;
                view.edit
                    .as_ref()
                    .or(view.message.as_ref())
                    .map(|m| m.content_sha256.clone())
            } else if let Some(sp) = space_opt {
                let addr = SpaceAddress::parse(sp)?;
                if addr.kind() == SpaceType::Board {
                    let item = if addr.is_private() {
                        inner
                            .client
                            .boards()
                            .read_private(&addr)
                            .await?
                            .items
                            .into_iter()
                            .find(|i| i.item.item_uuid == msg_uuid)
                    } else {
                        inner
                            .client
                            .boards()
                            .get_items(&addr, &[msg_uuid])
                            .await?
                            .into_iter()
                            .next()
                    };
                    let view = item.ok_or_else(|| err("Post not found"))?;
                    Some(
                        view.edit
                            .as_ref()
                            .unwrap_or(&view.item)
                            .content_sha256
                            .clone(),
                    )
                } else {
                    let msg = if addr.is_private() {
                        inner
                            .client
                            .chats()
                            .read_private(&addr)
                            .await?
                            .messages
                            .into_iter()
                            .find(|m| {
                                m.message
                                    .as_ref()
                                    .is_some_and(|x| x.message_uuid == msg_uuid)
                            })
                    } else {
                        inner
                            .client
                            .chats()
                            .get_messages(&addr, &[msg_uuid])
                            .await?
                            .into_iter()
                            .next()
                    };
                    let view = msg.ok_or_else(|| err("Message not found"))?;
                    view.edit
                        .as_ref()
                        .or(view.message.as_ref())
                        .map(|m| m.content_sha256.clone())
                }
            } else {
                None
            };
            inner
                .client
                .bots()
                .press(
                    &bot,
                    action.trim(),
                    &msg_uuid,
                    chat_uuid.as_ref(),
                    space_opt,
                    content_sha256.as_ref(),
                )
                .await?;
            Ok(())
        })
        .await
    }
}

#[uniffi::export]
impl Account {
    pub async fn bots(&self) -> CoreResult<Vec<BotSummary>> {
        let inner = self.inner.clone();
        on_rt(async move { inner.bots().await }).await
    }

    pub async fn create_bot(
        &self,
        username: String,
        display_name: String,
        password: String,
    ) -> CoreResult<CreatedBot> {
        let inner = self.inner.clone();
        on_rt(async move { inner.create_bot(username, display_name, password).await }).await
    }

    pub async fn delete_bot(&self, address: String) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.delete_bot(address).await }).await
    }
}

impl super::AccountInner {
    pub async fn bots(&self) -> CoreResult<Vec<BotSummary>> {
        Ok(self
            .client
            .bots()
            .list()
            .await?
            .into_iter()
            .map(|b| BotSummary {
                address: b.address.to_string(),
                created: b.created,
                commands: b.commands.len() as i32,
            })
            .collect())
    }

    pub async fn create_bot(
        &self,
        username: String,
        display_name: String,
        password: String,
    ) -> CoreResult<CreatedBot> {
        let name = (!display_name.trim().is_empty()).then_some(display_name.trim());
        let pass = (!password.is_empty()).then_some(password.as_str());
        let created = self.client.bots().create(username.trim(), name).await?;
        let key = Bots::export(&created.key, pass)?;
        Ok(CreatedBot {
            bot: BotSummary {
                address: created.bot.address.to_string(),
                created: created.bot.created,
                commands: created.bot.commands.len() as i32,
            },
            key,
        })
    }

    pub async fn delete_bot(&self, address: String) -> CoreResult<()> {
        self.client
            .bots()
            .delete(&PeerAddress::parse(&address)?)
            .await?;
        Ok(())
    }
}
