use crate::mapping::map_post;
use crate::runtime::{err, on_rt, CoreResult};
use crate::types::*;
use crate::{Account, AccountInner};
use rsocialbox::client::SpaceMethods;
use rsocialbox::files::portable::PortableFile;
use rsocialbox::objects::{BoardSettings, BoardSort, SpaceAddress};
use uuid::Uuid;

#[uniffi::export]
impl Account {
    pub async fn boards(&self) -> CoreResult<Vec<SpaceSummary>> {
        let inner = self.inner.clone();
        on_rt(async move { inner.boards().await }).await
    }

    pub async fn board_directory(
        &self,
        domain: String,
        query: String,
        page: i64,
    ) -> CoreResult<Vec<SpaceSummary>> {
        let inner = self.inner.clone();
        on_rt(async move { inner.board_directory(domain, query, page).await }).await
    }

    pub async fn follow_board(&self, address: String, subscribe: bool) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.follow_board(address, subscribe).await }).await
    }

    pub async fn create_board(
        &self,
        name: String,
        title: String,
        description: String,
    ) -> CoreResult<SpaceSummary> {
        let inner = self.inner.clone();
        on_rt(async move { inner.create_board(name, title, description).await }).await
    }

    pub async fn board_timeline(&self, limit: u32) -> CoreResult<Vec<BoardPost>> {
        let inner = self.inner.clone();
        on_rt(async move { inner.board_timeline(limit).await }).await
    }

    pub async fn board_posts(
        &self,
        address: String,
        sort: String,
        page: i64,
    ) -> CoreResult<Vec<BoardPost>> {
        let inner = self.inner.clone();
        on_rt(async move { inner.board_posts(address, sort, page).await }).await
    }

    pub async fn post_comments(
        &self,
        address: String,
        post_id: String,
    ) -> CoreResult<Vec<BoardPost>> {
        let inner = self.inner.clone();
        on_rt(async move { inner.post_comments(address, post_id).await }).await
    }

    pub async fn write_post(
        &self,
        address: String,
        parent_id: String,
        title: String,
        text: String,
    ) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.write_post(address, parent_id, title, text).await }).await
    }

    pub async fn vote_item(
        &self,
        address: String,
        item_id: String,
        value: i32,
    ) -> CoreResult<BoardPost> {
        let inner = self.inner.clone();
        on_rt(async move { inner.vote_item(address, item_id, value).await }).await
    }

    pub async fn export_post(
        &self,
        address: String,
        post_id: String,
        password: String,
    ) -> CoreResult<Vec<u8>> {
        let inner = self.inner.clone();
        on_rt(async move { inner.export_post(address, post_id, password).await }).await
    }
}

impl AccountInner {
    pub async fn boards(&self) -> CoreResult<Vec<SpaceSummary>> {
        let boards = self.client.boards();
        let subs = boards.list_subscriptions().await?;
        let mut out = Vec::with_capacity(subs.len());
        for s in subs {
            let addr = s.board.to_string();
            if s.board.is_private() {
                let view = boards.read_private(&s.board).await.ok();
                let settings = view.as_ref().and_then(|v| v.state.settings.as_ref());
                let title = settings
                    .and_then(|st| st.title().map(str::to_owned))
                    .unwrap_or_else(|| addr.clone());
                let description = settings
                    .and_then(|st| st.description().map(str::to_owned))
                    .unwrap_or_default();
                let count = view
                    .as_ref()
                    .map(|v| {
                        v.items
                            .iter()
                            .filter(|i| i.depth == 0 && !i.deleted && !i.removed)
                            .count() as i64
                    })
                    .unwrap_or(0);
                out.push(SpaceSummary {
                    address: addr,
                    title,
                    description,
                    count,
                    is_group: false,
                });
                continue;
            }
            let info = boards.resolve(&s.board).await.ok();
            let title = info
                .as_ref()
                .and_then(|i| {
                    i.settings
                        .as_ref()
                        .and_then(|st| st.title().map(str::to_owned))
                })
                .unwrap_or_else(|| addr.clone());
            let description = info
                .as_ref()
                .and_then(|i| {
                    i.settings
                        .as_ref()
                        .and_then(|st| st.description().map(str::to_owned))
                })
                .unwrap_or_default();
            let count = info.map(|i| i.posts).unwrap_or(0);
            out.push(SpaceSummary {
                address: addr,
                title,
                description,
                count,
                is_group: false,
            });
        }
        Ok(out)
    }

    pub async fn board_directory(
        &self,
        domain: String,
        query: String,
        page: i64,
    ) -> CoreResult<Vec<SpaceSummary>> {
        let domain = if domain.trim().is_empty() {
            self.client.domain()
        } else {
            domain.trim()
        };
        let q = (!query.trim().is_empty()).then_some(query.trim());
        let rows = self
            .client
            .boards()
            .list_directory(domain, q, page)
            .await?
            .items;
        Ok(rows
            .into_iter()
            .map(|b| {
                let addr = b.board.to_string();
                let title = b
                    .settings
                    .as_ref()
                    .and_then(|s| s.title().map(str::to_owned))
                    .unwrap_or_else(|| addr.clone());
                let description = b
                    .settings
                    .as_ref()
                    .and_then(|s| s.description().map(str::to_owned))
                    .unwrap_or_default();
                SpaceSummary {
                    address: addr,
                    title,
                    description,
                    count: b.posts,
                    is_group: false,
                }
            })
            .collect())
    }

    pub async fn follow_board(&self, address: String, subscribe: bool) -> CoreResult<()> {
        let boards = self.client.boards();
        let space = SpaceAddress::parse(&address)?;
        if subscribe {
            boards.subscribe(&space).await?;
        } else {
            boards.unsubscribe(&space).await?;
        }
        Ok(())
    }

    pub async fn create_board(
        &self,
        name: String,
        title: String,
        description: String,
    ) -> CoreResult<SpaceSummary> {
        let desc = (!description.trim().is_empty()).then_some(description.trim());
        let info = self
            .client
            .boards()
            .create(&name, BoardSettings::community(&title, desc))
            .await?;
        let addr = info.board.to_string();
        let resolved_title = info
            .settings
            .as_ref()
            .and_then(|s| s.title().map(str::to_owned))
            .unwrap_or_else(|| title.clone());
        Ok(SpaceSummary {
            address: addr,
            title: resolved_title,
            description,
            count: info.posts,
            is_group: false,
        })
    }

    pub async fn board_timeline(&self, limit: u32) -> CoreResult<Vec<BoardPost>> {
        let items = self.client.boards().get_timeline(limit as usize).await?;
        Ok(items
            .into_iter()
            .filter(|i| !i.view.deleted && !i.view.removed)
            .map(|i| map_post(i.view, &self.file_refs))
            .collect())
    }

    pub async fn board_posts(
        &self,
        address: String,
        sort: String,
        page: i64,
    ) -> CoreResult<Vec<BoardPost>> {
        let space = SpaceAddress::parse(&address)?;
        let items = if space.is_private() {
            let all = self.client.boards().read_private(&space).await?.items;
            all.into_iter().filter(|p| p.depth == 0).collect()
        } else {
            let sort = match sort.as_str() {
                "Top" => BoardSort::Top,
                "Hot" => BoardSort::Hot,
                _ => BoardSort::New,
            };
            self.client
                .boards()
                .list_posts(&space, sort, page)
                .await?
                .items
        };
        Ok(items
            .into_iter()
            .filter(|p| !p.removed && !p.deleted)
            .map(|p| map_post(p, &self.file_refs))
            .collect())
    }

    pub async fn post_comments(
        &self,
        address: String,
        post_id: String,
    ) -> CoreResult<Vec<BoardPost>> {
        let space = SpaceAddress::parse(&address)?;
        let post_uuid = Uuid::parse_str(&post_id)?;
        let items = if space.is_private() {
            self.client
                .boards()
                .read_private(&space)
                .await?
                .items
                .into_iter()
                .filter(|p| {
                    p.depth > 0
                        && (p.item.root_uuid == Some(post_uuid)
                            || p.item.parent_uuid == Some(post_uuid))
                })
                .collect()
        } else {
            self.client
                .boards()
                .list_comments(&space, &post_uuid)
                .await?
        };
        Ok(items
            .into_iter()
            .filter(|p| !p.removed && !p.deleted)
            .map(|p| map_post(p, &self.file_refs))
            .collect())
    }

    pub async fn write_post(
        &self,
        address: String,
        parent_id: String,
        title: String,
        text: String,
    ) -> CoreResult<()> {
        let boards = self.client.boards();
        let space = SpaceAddress::parse(&address)?;
        if parent_id.trim().is_empty() {
            if title.trim().is_empty() {
                return Err(err("Add a title first"));
            }
            if space.is_private() {
                boards
                    .post_private(
                        &space,
                        title.trim(),
                        (!text.trim().is_empty()).then_some(text.as_str()),
                        vec![],
                    )
                    .await?;
            } else {
                boards
                    .post(
                        &space,
                        title.trim(),
                        (!text.trim().is_empty()).then_some(text.as_str()),
                        vec![],
                    )
                    .await?;
            }
        } else {
            if text.trim().is_empty() {
                return Err(err("Empty comment"));
            }
            let target_uuid = Uuid::parse_str(parent_id.trim())?;
            if space.is_private() {
                let item = boards
                    .read_private(&space)
                    .await?
                    .items
                    .into_iter()
                    .find(|i| i.item.item_uuid == target_uuid)
                    .ok_or_else(|| err("Post missing"))?;
                boards.comment_private(&space, &item, &text).await?;
            } else {
                let item = boards
                    .get_items(&space, &[target_uuid])
                    .await?
                    .pop()
                    .ok_or_else(|| err("Post missing"))?;
                boards.comment(&space, &item, &text).await?;
            }
        }
        Ok(())
    }

    pub async fn vote_item(
        &self,
        address: String,
        item_id: String,
        value: i32,
    ) -> CoreResult<BoardPost> {
        let space = SpaceAddress::parse(&address)?;
        let uuid = Uuid::parse_str(&item_id)?;
        if space.is_private() {
            self.client
                .boards()
                .vote_private(&space, uuid, value)
                .await?;
            let item = self
                .client
                .boards()
                .read_private(&space)
                .await?
                .items
                .into_iter()
                .find(|i| i.item.item_uuid == uuid)
                .ok_or_else(|| err("Item not found"))?;
            return Ok(map_post(item, &self.file_refs));
        }
        let updated = self.client.boards().vote(&space, uuid, value).await?;
        Ok(map_post(updated, &self.file_refs))
    }

    pub async fn export_post(
        &self,
        address: String,
        post_id: String,
        password: String,
    ) -> CoreResult<Vec<u8>> {
        let pass = (!password.is_empty()).then_some(password.as_str());
        let file = self
            .client
            .archive()
            .post(
                &SpaceAddress::parse(&address)?,
                &Uuid::parse_str(&post_id)?,
                None,
                true,
            )
            .await?;
        Ok(PortableFile::Post(file).to_bytes(pass)?)
    }
}
