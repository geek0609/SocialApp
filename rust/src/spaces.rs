use super::{
    check_size, err, on_rt, Account, CoreResult, PeerAddress, SpaceAddress, SpaceSummary, Uuid,
};
use rsocialbox::client::{BoardChange, ChatChange, SpaceMethods};
use rsocialbox::objects::{
    BoardContent, BoardEntryType, BoardSettings, ChatEntryType, ChatSettings, SpaceJoin,
    SpaceMembership, SpacePermission, SpacePosting, SpacePropertyName, SpaceRole,
};

#[derive(uniffi::Record)]
pub struct SpaceMemberItem {
    pub address: String,
    pub role: String,
    pub banned: bool,
    pub muted: bool,
}

#[derive(uniffi::Record)]
pub struct SpaceJoinRequestItem {
    pub address: String,
    pub note: String,
    pub created: i64,
}

#[derive(uniffi::Record)]
pub struct SpaceRoleInfo {
    pub address: String,
    pub is_group: bool,
    pub is_private: bool,
    pub my_role: String,
    pub can_post: bool,
    pub can_moderate: bool,
    pub can_ban: bool,
    pub can_pin: bool,
    pub can_settings: bool,
    pub can_members: bool,
    pub can_promote: bool,
    pub join_mode: String,
    pub posting_mode: String,
    pub topic: String,
    pub rules: String,
    pub cleanup_ms: i64,
    pub members: Vec<SpaceMemberItem>,
    pub join_requests: Vec<SpaceJoinRequestItem>,
}

fn parse_role(role: &str) -> CoreResult<SpaceRole> {
    match role.trim().to_ascii_lowercase().as_str() {
        "owner" => Ok(SpaceRole::Owner),
        "admin" | "moderator" => Ok(SpaceRole::Admin),
        "member" => Ok(SpaceRole::Member),
        "banned" => Ok(SpaceRole::Banned),
        "visitor" => Ok(SpaceRole::Visitor),
        _ => Err(err("Unknown space role")),
    }
}

fn parse_property(name: &str) -> CoreResult<SpacePropertyName> {
    match name.trim().to_ascii_lowercase().as_str() {
        "title" => Ok(SpacePropertyName::Title),
        "description" => Ok(SpacePropertyName::Description),
        "topic" => Ok(SpacePropertyName::Topic),
        "rules" => Ok(SpacePropertyName::Rules),
        "url" => Ok(SpacePropertyName::Url),
        "location" => Ok(SpacePropertyName::Location),
        "language" => Ok(SpacePropertyName::Language),
        _ => Err(err("Unknown space property")),
    }
}

fn default_admin_permissions() -> Vec<SpacePermission> {
    vec![
        SpacePermission::Post,
        SpacePermission::Moderate,
        SpacePermission::Ban,
        SpacePermission::Pin,
        SpacePermission::Settings,
        SpacePermission::Members,
    ]
}

fn map_members(
    membership: &SpaceMembership,
    extra_members: Vec<PeerAddress>,
    now: i64,
) -> Vec<SpaceMemberItem> {
    let mut seen = std::collections::BTreeSet::new();
    let mut out = Vec::new();
    let mut push = |addr: &PeerAddress| {
        if seen.insert(addr.clone()) {
            let role = membership.role_of(Some(addr), now);
            out.push(SpaceMemberItem {
                address: addr.to_string(),
                role: role.name().to_owned(),
                banned: membership.banned_by(addr, now).is_some(),
                muted: membership.muted_by(addr, now).is_some(),
            });
        }
    };
    if let Some(owner) = &membership.owner {
        push(owner);
    }
    for admin in membership.admins.keys() {
        push(admin);
    }
    for member in &membership.members {
        push(member);
    }
    for member in &extra_members {
        push(member);
    }
    for banned in membership.bans_at(now).keys() {
        push(banned);
    }
    out
}

fn role_permissions(
    membership: &SpaceMembership,
    me: Option<&PeerAddress>,
    posting: SpacePosting,
    now: i64,
) -> (String, bool, bool, bool, bool, bool, bool, bool) {
    let role = membership.role_of(me, now);
    let is_owner = role == SpaceRole::Owner;
    let admin_perms = me.and_then(|a| membership.admins.get(a));
    let has = |p: SpacePermission| is_owner || admin_perms.is_some_and(|set| set.contains(&p));
    let can_post = match posting {
        SpacePosting::Everyone => role != SpaceRole::Banned,
        SpacePosting::Members => matches!(
            role,
            SpaceRole::Owner | SpaceRole::Admin | SpaceRole::Member
        ),
        SpacePosting::Admins => matches!(role, SpaceRole::Owner | SpaceRole::Admin),
        SpacePosting::Owners => is_owner,
    };
    (
        role.name().to_owned(),
        can_post,
        has(SpacePermission::Moderate),
        has(SpacePermission::Ban),
        has(SpacePermission::Pin),
        has(SpacePermission::Settings),
        has(SpacePermission::Members),
        has(SpacePermission::Promote),
    )
}

#[uniffi::export]
impl Account {
    pub async fn create_group_with_options(
        &self,
        domain: String,
        slug: String,
        title: String,
        description: String,
        private_space: bool,
    ) -> CoreResult<super::Conversation> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let desc = (!description.trim().is_empty()).then_some(description.trim());
            let host = if domain.trim().is_empty() {
                client.domain().to_owned()
            } else {
                domain.trim().to_owned()
            };
            let addr = if private_space {
                let settings = ChatSettings::new(
                    title.trim(),
                    desc,
                    SpacePosting::Members,
                    SpaceJoin::Invite,
                    true,
                    true,
                    0,
                    true,
                    false,
                    true,
                );
                client
                    .chats()
                    .create_private(&host, settings)
                    .await?
                    .to_string()
            } else {
                let space = SpaceAddress::chat(slug.trim(), &host)?;
                let info = client
                    .chats()
                    .create_group_at(&space, ChatSettings::group(title.trim(), desc))
                    .await?;
                info.chat.to_string()
            };
            Ok(super::Conversation {
                id: addr.clone(),
                peer: addr,
                title: title.trim().to_owned(),
                is_group: true,
                state: if private_space {
                    "private_group".into()
                } else {
                    "group".into()
                },
            })
        })
        .await
    }

    pub async fn delete_group(&self, address: String) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let space = SpaceAddress::parse(&address)?;
            client.chats().delete_chat(&space).await?;
            Ok(())
        })
        .await
    }

    pub async fn group_role_info(&self, address: String) -> CoreResult<SpaceRoleInfo> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let space = SpaceAddress::parse(&address)?;
            let now = std::time::SystemTime::now()
                .duration_since(std::time::UNIX_EPOCH)
                .map(|d| d.as_millis() as i64)
                .unwrap_or(0);
            let chats = client.chats();
            let state = if space.is_private() {
                chats.read_private(&space).await?.state
            } else {
                chats.get_state(&space).await?
            };
            let settings = state.settings.as_ref();
            let posting = settings.map(|s| s.posting).unwrap_or(SpacePosting::Members);
            let join_mode = settings
                .map(|s| s.join.name().to_owned())
                .unwrap_or_else(|| "open".to_owned());
            let topic = settings
                .and_then(|s| s.property(SpacePropertyName::Topic))
                .unwrap_or_default()
                .to_owned();
            let rules = settings
                .and_then(|s| s.property(SpacePropertyName::Rules))
                .unwrap_or_default()
                .to_owned();
            let cleanup_ms = settings.map(|s| s.cleanup).unwrap_or(0);
            let extra_members = if space.is_private() {
                Vec::new()
            } else {
                chats
                    .list_members(&space, 1)
                    .await
                    .map(|p| p.items)
                    .unwrap_or_default()
            };
            let join_requests = if space.is_private() {
                Vec::new()
            } else {
                chats
                    .list_requests(&space, 1)
                    .await
                    .map(|p| {
                        p.items
                            .into_iter()
                            .map(|r| SpaceJoinRequestItem {
                                address: r.address.to_string(),
                                note: r.note.unwrap_or_default(),
                                created: r.created,
                            })
                            .collect()
                    })
                    .unwrap_or_default()
            };
            let (
                my_role,
                can_post,
                can_moderate,
                can_ban,
                can_pin,
                can_settings,
                can_members,
                can_promote,
            ) = role_permissions(&state.membership, client.address(), posting, now);
            Ok(SpaceRoleInfo {
                address,
                is_group: true,
                is_private: space.is_private(),
                my_role,
                can_post,
                can_moderate,
                can_ban,
                can_pin,
                can_settings,
                can_members,
                can_promote,
                join_mode,
                posting_mode: posting.name().to_owned(),
                topic,
                rules,
                cleanup_ms,
                members: map_members(&state.membership, extra_members, now),
                join_requests,
            })
        })
        .await
    }

    pub async fn invite_to_group(
        &self,
        address: String,
        peer: String,
        role: String,
    ) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let space = SpaceAddress::parse(&address)?;
            let target = PeerAddress::parse(peer.trim())?;
            let parsed_role = parse_role(&role)?;
            let perms = if parsed_role == SpaceRole::Admin {
                default_admin_permissions()
            } else {
                Vec::new()
            };
            if space.is_private() {
                client
                    .chats()
                    .invite_private(&space, &target, Some(parsed_role), perms)
                    .await?;
            } else {
                client
                    .chats()
                    .invite(&space, &target, Some(parsed_role), perms)
                    .await?;
            }
            Ok(())
        })
        .await
    }

    pub async fn request_join_group(&self, address: String, note: String) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let space = SpaceAddress::parse(&address)?;
            let note_opt = (!note.trim().is_empty()).then_some(note.trim());
            client.chats().request_join(&space, note_opt, None).await?;
            Ok(())
        })
        .await
    }

    pub async fn answer_group_join_request(
        &self,
        address: String,
        peer: String,
        approve: bool,
    ) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let space = SpaceAddress::parse(&address)?;
            let target = PeerAddress::parse(peer.trim())?;
            if approve {
                if space.is_private() {
                    client
                        .chats()
                        .invite_private(&space, &target, Some(SpaceRole::Member), vec![])
                        .await?;
                } else {
                    client
                        .chats()
                        .invite(&space, &target, Some(SpaceRole::Member), vec![])
                        .await?;
                }
            }
            let _ = client.chats().delete_request(&space, &target).await;
            Ok(())
        })
        .await
    }

    pub async fn set_group_member_role(
        &self,
        address: String,
        peer: String,
        role: String,
    ) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let space = SpaceAddress::parse(&address)?;
            let target = PeerAddress::parse(peer.trim())?;
            let parsed = parse_role(&role)?;
            if parsed == SpaceRole::Owner {
                client.chats().transfer(&space, &target).await?;
            } else {
                let perms = if parsed == SpaceRole::Admin {
                    default_admin_permissions()
                } else {
                    Vec::new()
                };
                client
                    .chats()
                    .set_role(&space, &target, parsed, perms)
                    .await?;
            }
            Ok(())
        })
        .await
    }

    pub async fn moderate_group_member(
        &self,
        address: String,
        peer: String,
        action: String,
    ) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let space = SpaceAddress::parse(&address)?;
            let target = PeerAddress::parse(peer.trim())?;
            match action.trim().to_ascii_lowercase().as_str() {
                "ban" => client.chats().ban(&space, &target, 0).await?,
                "unban" => client.chats().unban(&space, &target).await?,
                "mute" => client.chats().mute(&space, &target, 0).await?,
                "unmute" => client.chats().unmute(&space, &target).await?,
                _ => return Err(err("Unknown moderation action")),
            };
            Ok(())
        })
        .await
    }

    pub async fn moderate_group_message(
        &self,
        address: String,
        message_id: String,
        action: String,
    ) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let space = SpaceAddress::parse(&address)?;
            let msg_uuid = Uuid::parse_str(message_id.trim())?;
            let kind = match action.trim().to_ascii_lowercase().as_str() {
                "pin" => ChatEntryType::Pin,
                "unpin" => ChatEntryType::Unpin,
                "remove" => ChatEntryType::RemoveMessage,
                _ => return Err(err("Unknown message moderation action")),
            };
            let mut change = ChatChange::of(kind, None);
            change.message = Some(msg_uuid);
            client.chats().append(&space, change).await?;
            Ok(())
        })
        .await
    }

    pub async fn set_group_property(
        &self,
        address: String,
        name: String,
        value: String,
    ) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let space = SpaceAddress::parse(&address)?;
            let prop = parse_property(&name)?;
            let val = (!value.trim().is_empty()).then_some(value.trim());
            client.chats().set_property(&space, prop, val).await?;
            Ok(())
        })
        .await
    }

    pub async fn set_group_picture(
        &self,
        address: String,
        bytes: Option<Vec<u8>>,
    ) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let space = SpaceAddress::parse(&address)?;
            match bytes {
                Some(data) if !data.is_empty() => {
                    check_size(data.len())?;
                    client.chats().set_picture(&space, &data).await?;
                }
                _ => {
                    client.chats().delete_picture(&space).await?;
                }
            }
            Ok(())
        })
        .await
    }

    pub async fn create_board_with_options(
        &self,
        domain: String,
        slug: String,
        title: String,
        description: String,
        private_space: bool,
    ) -> CoreResult<SpaceSummary> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let desc = (!description.trim().is_empty()).then_some(description.trim());
            let host = if domain.trim().is_empty() {
                client.domain().to_owned()
            } else {
                domain.trim().to_owned()
            };
            let (addr, count) = if private_space {
                let settings = BoardSettings::new(
                    title.trim(),
                    desc,
                    SpacePosting::Members,
                    true,
                    true,
                    true,
                    true,
                    false,
                );
                (
                    client
                        .boards()
                        .create_private(&host, settings)
                        .await?
                        .to_string(),
                    0,
                )
            } else {
                let space = SpaceAddress::board(slug.trim(), &host)?;
                let info = client
                    .boards()
                    .create_at(&space, BoardSettings::community(title.trim(), desc))
                    .await?;
                (info.board.to_string(), info.posts)
            };
            Ok(SpaceSummary {
                address: addr,
                title: title.trim().to_owned(),
                description: description.trim().to_owned(),
                count,
                is_group: false,
            })
        })
        .await
    }

    pub async fn delete_board(&self, address: String) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let space = SpaceAddress::parse(&address)?;
            client.boards().delete_board(&space).await?;
            Ok(())
        })
        .await
    }

    pub async fn board_role_info(&self, address: String) -> CoreResult<SpaceRoleInfo> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let space = SpaceAddress::parse(&address)?;
            let now = std::time::SystemTime::now()
                .duration_since(std::time::UNIX_EPOCH)
                .map(|d| d.as_millis() as i64)
                .unwrap_or(0);
            let boards = client.boards();
            let state = if space.is_private() {
                boards.read_private(&space).await?.state
            } else {
                boards.get_state(&space).await?
            };
            let settings = state.settings.as_ref();
            let posting = settings
                .map(|s| s.posting)
                .unwrap_or(SpacePosting::Everyone);
            let topic = settings
                .and_then(|s| s.property(SpacePropertyName::Topic))
                .unwrap_or_default()
                .to_owned();
            let rules = settings
                .and_then(|s| s.property(SpacePropertyName::Rules))
                .unwrap_or_default()
                .to_owned();
            let cleanup_ms = settings.map(|s| s.cleanup).unwrap_or(0);
            let (
                my_role,
                can_post,
                can_moderate,
                can_ban,
                can_pin,
                can_settings,
                can_members,
                can_promote,
            ) = role_permissions(&state.membership, client.address(), posting, now);
            Ok(SpaceRoleInfo {
                address,
                is_group: false,
                is_private: space.is_private(),
                my_role,
                can_post,
                can_moderate,
                can_ban,
                can_pin,
                can_settings,
                can_members,
                can_promote,
                join_mode: if space.is_private() {
                    "invite".into()
                } else {
                    "open".into()
                },
                posting_mode: posting.name().to_owned(),
                topic,
                rules,
                cleanup_ms,
                members: map_members(&state.membership, Vec::new(), now),
                join_requests: Vec::new(),
            })
        })
        .await
    }

    pub async fn invite_to_board(
        &self,
        address: String,
        peer: String,
        role: String,
    ) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let space = SpaceAddress::parse(&address)?;
            let target = PeerAddress::parse(peer.trim())?;
            let parsed = parse_role(&role)?;
            let perms = if parsed == SpaceRole::Admin {
                default_admin_permissions()
            } else {
                Vec::new()
            };
            if space.is_private() {
                client
                    .boards()
                    .invite_private(&space, &target, Some(parsed), perms)
                    .await?;
            } else {
                client.boards().invite(&space, &target, perms).await?;
            }
            Ok(())
        })
        .await
    }

    pub async fn request_join_board(
        &self,
        address: String,
        member: String,
        note: String,
    ) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let space = SpaceAddress::parse(&address)?;
            let target = PeerAddress::parse(member.trim())?;
            let note_opt = (!note.trim().is_empty()).then_some(note.trim());
            client
                .boards()
                .request_join(&space, note_opt, &target)
                .await?;
            Ok(())
        })
        .await
    }

    pub async fn set_board_member_role(
        &self,
        address: String,
        peer: String,
        role: String,
    ) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let space = SpaceAddress::parse(&address)?;
            let target = PeerAddress::parse(peer.trim())?;
            let parsed = parse_role(&role)?;
            if parsed == SpaceRole::Owner {
                client.boards().transfer(&space, &target).await?;
            } else {
                let perms = if parsed == SpaceRole::Admin {
                    default_admin_permissions()
                } else {
                    Vec::new()
                };
                client
                    .boards()
                    .set_role(&space, &target, parsed, perms)
                    .await?;
            }
            Ok(())
        })
        .await
    }

    pub async fn moderate_board_member(
        &self,
        address: String,
        peer: String,
        action: String,
    ) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let space = SpaceAddress::parse(&address)?;
            let target = PeerAddress::parse(peer.trim())?;
            match action.trim().to_ascii_lowercase().as_str() {
                "ban" => client.boards().ban(&space, &target, 0).await?,
                "unban" => client.boards().unban(&space, &target).await?,
                "mute" => client.boards().mute(&space, &target, 0).await?,
                "unmute" => client.boards().unmute(&space, &target).await?,
                _ => return Err(err("Unknown moderation action")),
            };
            Ok(())
        })
        .await
    }

    pub async fn moderate_board_item(
        &self,
        address: String,
        item_id: String,
        action: String,
    ) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let space = SpaceAddress::parse(&address)?;
            let uuid = Uuid::parse_str(item_id.trim())?;
            let kind = match action.trim().to_ascii_lowercase().as_str() {
                "pin" => BoardEntryType::Pin,
                "unpin" => BoardEntryType::Unpin,
                "lock" => BoardEntryType::Lock,
                "unlock" => BoardEntryType::Unlock,
                "remove" => BoardEntryType::RemoveItem,
                "restore" => BoardEntryType::RestoreItem,
                _ => return Err(err("Unknown board item moderation action")),
            };
            let author = if space.is_private() {
                client
                    .boards()
                    .read_private(&space)
                    .await?
                    .items
                    .into_iter()
                    .find(|i| i.item.item_uuid == uuid)
                    .map(|i| i.item.author)
            } else {
                client
                    .boards()
                    .get_items(&space, &[uuid])
                    .await?
                    .into_iter()
                    .next()
                    .map(|i| i.item.author)
            };
            let mut change = BoardChange::of(kind, author.as_ref());
            change.item = Some(uuid);
            if space.is_private() {
                client.boards().append_private(&space, change).await?;
            } else {
                client.boards().append(&space, change).await?;
            }
            Ok(())
        })
        .await
    }

    pub async fn edit_board_item(
        &self,
        address: String,
        item_id: String,
        title: String,
        text: String,
    ) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let space = SpaceAddress::parse(&address)?;
            let uuid = Uuid::parse_str(item_id.trim())?;
            let boards = client.boards();
            let title_opt = (!title.trim().is_empty()).then_some(title.trim());
            let text_opt = (!text.trim().is_empty()).then_some(text.as_str());
            let content = BoardContent::of(title_opt, text_opt, vec![]);
            if space.is_private() {
                let target = boards
                    .read_private(&space)
                    .await?
                    .items
                    .into_iter()
                    .find(|i| i.item.item_uuid == uuid)
                    .ok_or_else(|| err("Item not found"))?;
                boards.edit_private(&space, &target, content).await?;
            } else {
                let target = boards
                    .get_items(&space, &[uuid])
                    .await?
                    .pop()
                    .ok_or_else(|| err("Item not found"))?;
                boards.edit(&space, &target, content).await?;
            }
            Ok(())
        })
        .await
    }

    pub async fn delete_board_item(&self, address: String, item_id: String) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let space = SpaceAddress::parse(&address)?;
            let uuid = Uuid::parse_str(item_id.trim())?;
            let boards = client.boards();
            if space.is_private() {
                let target = boards
                    .read_private(&space)
                    .await?
                    .items
                    .into_iter()
                    .find(|i| i.item.item_uuid == uuid)
                    .ok_or_else(|| err("Item not found"))?;
                boards.delete_private(&space, &target).await?;
            } else {
                let target = boards
                    .get_items(&space, &[uuid])
                    .await?
                    .pop()
                    .ok_or_else(|| err("Item not found"))?;
                boards.delete_item(&space, &target).await?;
            }
            Ok(())
        })
        .await
    }

    pub async fn set_board_property(
        &self,
        address: String,
        name: String,
        value: String,
    ) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let space = SpaceAddress::parse(&address)?;
            let prop = parse_property(&name)?;
            let val = (!value.trim().is_empty()).then_some(value.trim());
            client.boards().set_property(&space, prop, val).await?;
            Ok(())
        })
        .await
    }

    pub async fn set_board_picture(
        &self,
        address: String,
        bytes: Option<Vec<u8>>,
    ) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let space = SpaceAddress::parse(&address)?;
            match bytes {
                Some(data) if !data.is_empty() => {
                    check_size(data.len())?;
                    client.boards().set_picture(&space, &data).await?;
                }
                _ => {
                    client.boards().delete_picture(&space).await?;
                }
            }
            Ok(())
        })
        .await
    }
}
