use super::{Account, CoreResult, PeerAddress, Uuid, device_fingerprint, err, on_rt};
use rsocialbox::client::Bots;
use rsocialbox::crypto::TypedKey;
use rsocialbox::objects::{BotCommand, BotFeature, BotRequirements, SpacePermission};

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
        enabled_features: info.enabled.iter().map(|f| feature_name(f).to_owned()).collect(),
        allowed_features: info.features.iter().map(|f| feature_name(f).to_owned()).collect(),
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
            let info = client.bots().get(&PeerAddress::parse(address.trim())?).await?;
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
                    command: c.command.trim().trim_start_matches('/').to_ascii_lowercase(),
                    description: (!c.description.trim().is_empty()).then_some(c.description.trim().to_owned()),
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
            let native: Vec<BotFeature> = features.iter().filter_map(|f| parse_feature(f)).collect();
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
            let perms: Vec<SpacePermission> = permissions
                .iter()
                .filter_map(|p| SpacePermission::from_name(p.trim().to_ascii_lowercase().as_str()))
                .collect();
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

    pub async fn bot_issue_key(
        &self,
        address: String,
        password: String,
    ) -> CoreResult<Vec<u8>> {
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
            let parsed = TypedKey::parse(raw_key.trim())
                .map_err(|e| err(format!("Invalid key: {e}")))?;
            Ok(client.bots().revoke_key(&peer, &parsed).await?)
        })
        .await
    }

    pub async fn bot_put_picture(&self, bytes: Vec<u8>) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            client.bots().put_picture(&bytes).await?;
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
        let client = self.inner.client.clone();
        on_rt(async move {
            let bot = PeerAddress::parse(bot_address.trim())?;
            let msg_uuid = Uuid::parse_str(message_id.trim())?;
            let chat_uuid = (!chat_id.trim().is_empty())
                .then(|| Uuid::parse_str(chat_id.trim()))
                .transpose()?;
            let space_opt = (!space.trim().is_empty()).then_some(space.trim());
            client
                .bots()
                .press(&bot, action.trim(), &msg_uuid, chat_uuid.as_ref(), space_opt, None)
                .await?;
            Ok(())
        })
        .await
    }
}
