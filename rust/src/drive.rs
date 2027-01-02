use crate::mapping::{guess_mime, map_file_entry};
use crate::runtime::{check_size, count, err, on_rt, runtime, CoreError, CoreResult};
use crate::types::*;
use crate::{Account, AccountInner};
use rsocialbox::objects::PeerAddress;
use std::path::{Path, PathBuf};
use std::time::Duration;
use uuid::Uuid;

#[uniffi::export]
impl Account {
    pub async fn files(&self, include_trash: bool) -> CoreResult<Vec<FileItem>> {
        let inner = self.inner.clone();
        on_rt(async move { inner.files(include_trash).await }).await
    }

    pub async fn upload_file(&self, name: String, data: Vec<u8>) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.upload_file(name, data).await }).await
    }

    pub async fn download_file(&self, host: String, id: String) -> CoreResult<Vec<u8>> {
        let inner = self.inner.clone();
        on_rt(async move { inner.download_file(host, id).await }).await
    }

    pub async fn set_file_starred(
        &self,
        host: String,
        id: String,
        starred: bool,
    ) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.set_file_starred(host, id, starred).await }).await
    }

    pub async fn set_file_trashed(
        &self,
        host: String,
        id: String,
        trashed: bool,
    ) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.set_file_trashed(host, id, trashed).await }).await
    }

    pub async fn upload_file_path(
        &self,
        path: String,
        name: String,
        content_type: String,
        folder_id: String,
        transfer_id: String,
    ) -> CoreResult<FileItem> {
        let inner = self.inner.clone();
        self.inner
            .active_transfers
            .run(&transfer_id, async move {
                inner
                    .upload_file_path(path, name, content_type, folder_id)
                    .await
            })
            .await
    }

    pub async fn resume_file_upload(
        &self,
        host: String,
        id: String,
        path: String,
        transfer_id: String,
    ) -> CoreResult<FileItem> {
        let inner = self.inner.clone();
        self.inner
            .active_transfers
            .run(&transfer_id, async move {
                inner.resume_file_upload(host, id, path).await
            })
            .await
    }

    pub async fn download_file_to_path(
        &self,
        host: String,
        id: String,
        target_path: String,
        transfer_id: String,
    ) -> CoreResult<()> {
        let inner = self.inner.clone();
        self.inner
            .active_transfers
            .run(&transfer_id, async move {
                inner.download_file_to_path(host, id, target_path).await
            })
            .await
    }

    pub fn active_transfers(&self) -> Vec<TransferProgressItem> {
        self.inner
            .client
            .files()
            .transfers()
            .into_iter()
            .map(|t| TransferProgressItem {
                id: t.file_uuid.to_string(),
                name: t.name,
                upload: t.upload,
                done: t.done,
                total: t.total,
            })
            .collect()
    }

    pub fn cancel_transfer(&self, transfer_id: String) -> bool {
        let aborted = self.inner.active_transfers.cancel(&transfer_id);
        if aborted {
            self.inner.client.files().close_data();
        }
        aborted
    }

    pub async fn list_folders(&self) -> CoreResult<Vec<FolderItem>> {
        let inner = self.inner.clone();
        on_rt(async move { inner.list_folders().await }).await
    }

    pub async fn create_folder(&self, name: String, parent_id: String) -> CoreResult<FolderItem> {
        let inner = self.inner.clone();
        on_rt(async move { inner.create_folder(name, parent_id).await }).await
    }

    pub async fn update_folder(
        &self,
        id: String,
        name: String,
        parent_id: String,
    ) -> CoreResult<FolderItem> {
        let inner = self.inner.clone();
        on_rt(async move { inner.update_folder(id, name, parent_id).await }).await
    }

    pub async fn delete_folder(&self, id: String) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.delete_folder(id).await }).await
    }

    pub async fn move_file(
        &self,
        host: String,
        id: String,
        new_name: String,
        folder_id: String,
    ) -> CoreResult<FileItem> {
        let inner = self.inner.clone();
        on_rt(async move { inner.move_file(host, id, new_name, folder_id).await }).await
    }

    pub async fn remove_file_entry(
        &self,
        host: String,
        id: String,
        delete_hosted_data: bool,
    ) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.remove_file_entry(host, id, delete_hosted_data).await }).await
    }

    pub async fn empty_trash(&self) -> CoreResult<u32> {
        let inner = self.inner.clone();
        on_rt(async move { inner.empty_trash().await }).await
    }

    pub async fn list_file_grants(&self, id: String) -> CoreResult<Vec<FileGrantItem>> {
        let inner = self.inner.clone();
        on_rt(async move { inner.list_file_grants(id).await }).await
    }

    pub async fn grant_file_access(&self, id: String, grantees: Vec<String>) -> CoreResult<bool> {
        let inner = self.inner.clone();
        on_rt(async move { inner.grant_file_access(id, grantees).await }).await
    }

    pub async fn revoke_file_access(&self, id: String, grantees: Vec<String>) -> CoreResult<bool> {
        let inner = self.inner.clone();
        on_rt(async move { inner.revoke_file_access(id, grantees).await }).await
    }

    pub async fn request_file_copy(&self, host: String, id: String) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.request_file_copy(host, id).await }).await
    }

    pub async fn rehost_file(
        &self,
        host: String,
        id: String,
        source_path: String,
    ) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.rehost_file(host, id, source_path).await }).await
    }

    pub fn enable_local_keeper(&self, directory: String) -> CoreResult<()> {
        std::fs::create_dir_all(&directory)?;
        // The SDK spawns its first sync immediately, including on a JVM caller thread.
        let _runtime = runtime().enter();
        self.inner.client.files().keep(Path::new(&directory));
        Ok(())
    }

    pub fn disable_local_keeper(&self) {
        self.inner.client.files().stop_keeping();
    }

    pub fn is_local_keeper(&self) -> bool {
        self.inner.client.files().is_keeper()
    }

    pub async fn update_local_copies(&self) -> CoreResult<u32> {
        let client = self.inner.client.clone();
        on_rt(async move { Ok(count(client.files().update_copies().await?.len())) }).await
    }

    pub async fn reconcile_files(&self) -> CoreResult<FileReconciliationItem> {
        let inner = self.inner.clone();
        on_rt(async move { inner.reconcile_files().await }).await
    }

    pub async fn cleanup_unnamed_files(&self, ids: Vec<String>) -> CoreResult<u32> {
        let inner = self.inner.clone();
        on_rt(async move { inner.cleanup_unnamed_files(ids).await }).await
    }

    pub fn local_cache_info(
        &self,
        cache_dir: String,
        limit_bytes: u64,
    ) -> CoreResult<LocalCacheInfo> {
        let dir = PathBuf::from(&cache_dir);
        let mut bytes: u64 = 0;
        let mut files: usize = 0;
        if dir.try_exists()? {
            for entry in std::fs::read_dir(&dir)? {
                let entry = entry?;
                let kind = entry.file_type()?;
                if kind.is_file() {
                    bytes = bytes.saturating_add(entry.metadata()?.len());
                    files += 1;
                } else if kind.is_dir() {
                    // rSocialbox stores encrypted copies below the account's hex ID.
                    let name = entry.file_name();
                    let name = name.to_string_lossy();
                    if name.len() != 32 || !name.bytes().all(|b| b.is_ascii_hexdigit()) {
                        continue;
                    }
                    for copy in std::fs::read_dir(entry.path())? {
                        let copy = copy?;
                        if copy.file_type()?.is_file()
                            && copy.path().extension().is_some_and(|ext| ext == "sbx")
                        {
                            bytes = bytes.saturating_add(copy.metadata()?.len());
                            files += 1;
                        }
                    }
                }
            }
        }
        Ok(LocalCacheInfo {
            bytes,
            limit_bytes,
            files: count(files),
        })
    }

    pub fn clear_local_cache(&self, cache_dir: String) -> CoreResult<()> {
        let dir = PathBuf::from(&cache_dir);
        if dir.file_name().is_none_or(|name| name != "file-cache") {
            return Err(err("Choose the account's file cache."));
        }
        if dir.try_exists()? {
            if !dir.symlink_metadata()?.is_dir() {
                return Err(err("Invalid file cache directory."));
            }
            for entry in std::fs::read_dir(&dir)? {
                let entry = entry?;
                if entry.file_type()?.is_file() {
                    std::fs::remove_file(entry.path())?;
                }
            }
        }
        Ok(())
    }

    pub fn enforce_local_cache_budget(
        &self,
        cache_dir: String,
        limit_bytes: u64,
    ) -> CoreResult<LocalCacheInfo> {
        evict_local_cache_dir(Path::new(&cache_dir), limit_bytes)
    }
}

fn evict_local_cache_dir(dir: &Path, limit_bytes: u64) -> CoreResult<LocalCacheInfo> {
    if dir.file_name().is_none_or(|name| name != "file-cache") {
        return Err(err("Choose the account's file cache."));
    }
    if !dir.try_exists()? {
        return Ok(LocalCacheInfo {
            bytes: 0,
            limit_bytes,
            files: 0,
        });
    }
    if !dir.symlink_metadata()?.is_dir() {
        return Err(err("Invalid file cache directory."));
    }

    let mut plain_files: Vec<(PathBuf, u64, std::time::SystemTime)> = Vec::new();
    let mut active_bytes: u64 = 0;
    let mut active_count: usize = 0;
    let mut keeper_bytes: u64 = 0;
    let mut keeper_count: usize = 0;

    for entry in std::fs::read_dir(dir)? {
        let entry = entry?;
        let kind = entry.file_type()?;
        let path = entry.path();
        if kind.is_file() {
            let meta = entry.metadata()?;
            let len = meta.len();
            let name = entry.file_name();
            let name = name.to_string_lossy();
            if name.ends_with(".part") || name.ends_with(".tmp") {
                active_bytes = active_bytes.saturating_add(len);
                active_count += 1;
            } else {
                let modified = meta.modified().unwrap_or(std::time::UNIX_EPOCH);
                plain_files.push((path, len, modified));
            }
        } else if kind.is_dir() {
            let name = entry.file_name();
            let name = name.to_string_lossy();
            if name.len() != 32 || !name.bytes().all(|b| b.is_ascii_hexdigit()) {
                continue;
            }
            for copy in std::fs::read_dir(path)? {
                let copy = copy?;
                if copy.file_type()?.is_file()
                    && copy.path().extension().is_some_and(|ext| ext == "sbx")
                {
                    keeper_bytes = keeper_bytes.saturating_add(copy.metadata()?.len());
                    keeper_count += 1;
                }
            }
        }
    }

    plain_files.sort_by_key(|(_, _, modified)| *modified);
    let mut plain_bytes: u64 = plain_files.iter().map(|(_, len, _)| *len).sum();
    let mut remaining_plain = plain_files.len();

    for (path, len, _) in plain_files {
        if plain_bytes <= limit_bytes {
            break;
        }
        if std::fs::remove_file(&path).is_ok() {
            plain_bytes = plain_bytes.saturating_sub(len);
            remaining_plain = remaining_plain.saturating_sub(1);
        }
    }

    Ok(LocalCacheInfo {
        bytes: plain_bytes
            .saturating_add(active_bytes)
            .saturating_add(keeper_bytes),
        limit_bytes,
        files: count(remaining_plain + active_count + keeper_count),
    })
}

impl AccountInner {
    pub async fn files(&self, include_trash: bool) -> CoreResult<Vec<FileItem>> {
        let entries = if include_trash {
            self.client.files().list_trash().await?
        } else {
            self.client
                .files()
                .list_entries()
                .await?
                .into_iter()
                .filter(|f| f.trashed.is_none())
                .collect()
        };
        Ok(entries.into_iter().map(map_file_entry).collect())
    }

    pub async fn upload_file(&self, name: String, data: Vec<u8>) -> CoreResult<()> {
        check_size(data.len())?;
        let mime = guess_mime(&name);
        self.client
            .files()
            .upload_bytes(&data, &name, &mime, None)
            .await?;
        Ok(())
    }

    pub async fn upload_file_path(
        &self,
        path: String,
        name: String,
        content_type: String,
        folder_id: String,
    ) -> CoreResult<FileItem> {
        let src = Path::new(&path);
        if !src.is_file() {
            return Err(err("Source file does not exist."));
        }
        let file_name = if name.trim().is_empty() {
            src.file_name()
                .and_then(|n| n.to_str())
                .unwrap_or("file")
                .to_owned()
        } else {
            name.trim().to_owned()
        };
        let mime = if content_type.trim().is_empty() {
            guess_mime(&file_name)
        } else {
            content_type.trim().to_owned()
        };
        let folder = if folder_id.trim().is_empty() {
            None
        } else {
            Some(Uuid::parse_str(folder_id.trim())?)
        };
        let entry = self
            .client
            .files()
            .upload(src, &file_name, &mime, folder)
            .await?;
        Ok(map_file_entry(entry))
    }

    pub async fn resume_file_upload(
        &self,
        host: String,
        id: String,
        path: String,
    ) -> CoreResult<FileItem> {
        let files = self.client.files();
        let entry = files
            .get_entry(&host, &Uuid::parse_str(&id)?)
            .await?
            .ok_or_else(|| err("File entry missing"))?;
        files.resume(&entry, Path::new(&path)).await?;
        Ok(map_file_entry(entry))
    }

    pub async fn download_file_to_path(
        &self,
        host: String,
        id: String,
        target_path: String,
    ) -> CoreResult<()> {
        let files = self.client.files();
        let reference = match self.shared_file(&id) {
            Some(reference) => reference,
            None => {
                files
                    .get_entry(&host, &Uuid::parse_str(&id)?)
                    .await?
                    .ok_or_else(|| err("File missing"))?
                    .reference
            }
        };
        let target = Path::new(&target_path);
        if let Some(parent) = target.parent().filter(|p| !p.as_os_str().is_empty()) {
            std::fs::create_dir_all(parent)?;
        }
        let mut last_err = None;
        for attempt in 0..3u32 {
            match files.download(&reference, target).await {
                Ok(()) => return Ok(()),
                Err(e) => {
                    // The SDK stages each attempt and renames it only on success.
                    let retryable = !matches!(
                        e,
                        rsocialbox::Error::Protocol { .. } | rsocialbox::Error::Verification { .. }
                    );
                    last_err = Some(e);
                    if !retryable || attempt == 2 {
                        break;
                    }
                    tokio::time::sleep(Duration::from_millis(500 * u64::from(attempt + 1))).await;
                }
            }
        }
        Err(last_err
            .map(CoreError::from)
            .unwrap_or_else(|| err("Download failed")))
    }

    pub async fn list_folders(&self) -> CoreResult<Vec<FolderItem>> {
        let mut folders = self.client.files().list_folders().await?;
        folders.sort_by_key(|a| a.name.to_lowercase());
        Ok(folders
            .into_iter()
            .map(|f| FolderItem {
                id: f.folder_uuid.to_string(),
                name: f.name,
                parent_id: f.parent_uuid.map(|u| u.to_string()).unwrap_or_default(),
                created: f.created,
                modified: f.modified,
            })
            .collect())
    }

    pub async fn create_folder(&self, name: String, parent_id: String) -> CoreResult<FolderItem> {
        let parent = if parent_id.trim().is_empty() {
            None
        } else {
            Some(Uuid::parse_str(parent_id.trim())?)
        };
        let f = self
            .client
            .files()
            .create_folder(name.trim(), parent)
            .await?;
        Ok(FolderItem {
            id: f.folder_uuid.to_string(),
            name: f.name,
            parent_id: f.parent_uuid.map(|u| u.to_string()).unwrap_or_default(),
            created: f.created,
            modified: f.modified,
        })
    }

    pub async fn update_folder(
        &self,
        id: String,
        name: String,
        parent_id: String,
    ) -> CoreResult<FolderItem> {
        let uuid = Uuid::parse_str(id.trim())?;
        let parent = if parent_id.trim().is_empty() {
            None
        } else {
            Some(Uuid::parse_str(parent_id.trim())?)
        };
        let files = self.client.files();
        let existing = files
            .list_folders()
            .await?
            .into_iter()
            .find(|f| f.folder_uuid == uuid)
            .ok_or_else(|| err("Folder not found"))?;
        let f = files.update_folder(&existing, name.trim(), parent).await?;
        Ok(FolderItem {
            id: f.folder_uuid.to_string(),
            name: f.name,
            parent_id: f.parent_uuid.map(|u| u.to_string()).unwrap_or_default(),
            created: f.created,
            modified: f.modified,
        })
    }

    pub async fn delete_folder(&self, id: String) -> CoreResult<()> {
        let uuid = Uuid::parse_str(id.trim())?;
        let files = self.client.files();
        let existing = files
            .list_folders()
            .await?
            .into_iter()
            .find(|f| f.folder_uuid == uuid)
            .ok_or_else(|| err("Folder not found"))?;
        files.delete_folder(&existing).await?;
        Ok(())
    }

    pub async fn move_file(
        &self,
        host: String,
        id: String,
        new_name: String,
        folder_id: String,
    ) -> CoreResult<FileItem> {
        let files = self.client.files();
        let entry = files
            .get_entry(&host, &Uuid::parse_str(&id)?)
            .await?
            .ok_or_else(|| err("File missing"))?;
        let name = if new_name.trim().is_empty() {
            entry.reference.name.clone()
        } else {
            new_name.trim().to_owned()
        };
        let folder = if folder_id.trim().is_empty() {
            None
        } else {
            Some(Uuid::parse_str(folder_id.trim())?)
        };
        let updated = files.move_entry(&entry, &name, folder).await?;
        Ok(map_file_entry(updated))
    }

    pub async fn remove_file_entry(
        &self,
        host: String,
        id: String,
        delete_hosted_data: bool,
    ) -> CoreResult<()> {
        let uuid = Uuid::parse_str(&id)?;
        let files = self.client.files();
        let entry = files
            .get_entry(&host, &uuid)
            .await?
            .ok_or_else(|| err("File missing"))?;
        if delete_hosted_data {
            files.delete_entry(&entry).await?;
        } else {
            let key = format!("{}/{}", entry.reference.host(), entry.reference.file_uuid);
            self.client
                .sync()
                .delete(rsocialbox::client::files::ENTRIES, &key)
                .await?;
        }
        Ok(())
    }

    pub async fn empty_trash(&self) -> CoreResult<u32> {
        Ok(count(self.client.files().empty_trash().await?))
    }

    pub async fn list_file_grants(&self, id: String) -> CoreResult<Vec<FileGrantItem>> {
        let uuid = Uuid::parse_str(&id)?;
        Ok(self
            .client
            .files()
            .list_grants(&uuid)
            .await?
            .into_iter()
            .map(|g| FileGrantItem {
                grantee: g.grantee.to_string(),
                created: g.created,
                expires: g.expires,
            })
            .collect())
    }

    pub async fn grant_file_access(&self, id: String, grantees: Vec<String>) -> CoreResult<bool> {
        let uuid = Uuid::parse_str(&id)?;
        let peers: Vec<PeerAddress> = grantees
            .iter()
            .map(|g| PeerAddress::parse(g.trim()))
            .collect::<Result<_, _>>()?;
        Ok(self.client.files().grant(&uuid, &peers).await?)
    }

    pub async fn revoke_file_access(&self, id: String, grantees: Vec<String>) -> CoreResult<bool> {
        let uuid = Uuid::parse_str(&id)?;
        let peers: Vec<PeerAddress> = grantees
            .iter()
            .map(|g| PeerAddress::parse(g.trim()))
            .collect::<Result<_, _>>()?;
        Ok(self.client.files().revoke(&uuid, &peers).await?)
    }

    pub async fn request_file_copy(&self, host: String, id: String) -> CoreResult<()> {
        let files = self.client.files();
        let entry = files
            .get_entry(&host, &Uuid::parse_str(&id)?)
            .await?
            .ok_or_else(|| err("File missing"))?;
        files.request(&entry.reference).await?;
        Ok(())
    }

    pub async fn rehost_file(
        &self,
        host: String,
        id: String,
        source_path: String,
    ) -> CoreResult<()> {
        let files = self.client.files();
        let entry = files
            .get_entry(&host, &Uuid::parse_str(&id)?)
            .await?
            .ok_or_else(|| err("File missing"))?;
        files
            .rehost(&entry.reference, Path::new(&source_path))
            .await?;
        Ok(())
    }

    pub async fn reconcile_files(&self) -> CoreResult<FileReconciliationItem> {
        let rec = self.client.files().reconcile().await?;
        let missing_ids: Vec<String> = rec
            .missing
            .iter()
            .map(|e| e.reference.file_uuid.to_string())
            .collect();
        let unnamed_ids: Vec<String> = rec
            .unnamed
            .iter()
            .map(|f| f.file_uuid.to_string())
            .collect();
        Ok(FileReconciliationItem {
            missing_count: count(missing_ids.len()),
            unnamed_count: count(unnamed_ids.len()),
            missing_ids,
            unnamed_ids,
        })
    }

    pub async fn cleanup_unnamed_files(&self, ids: Vec<String>) -> CoreResult<u32> {
        let uuids: Vec<Uuid> = ids
            .iter()
            .map(|s| Uuid::parse_str(s.trim()))
            .collect::<Result<_, _>>()?;
        if uuids.is_empty() {
            return Ok(0);
        }
        let deleted = self.client.files().delete(&uuids).await?;
        Ok(count(deleted.len()))
    }

    pub async fn download_file(&self, host: String, id: String) -> CoreResult<Vec<u8>> {
        let files = self.client.files();
        let reference = match self.shared_file(&id) {
            Some(reference) => reference,
            None => {
                files
                    .get_entry(&host, &Uuid::parse_str(&id)?)
                    .await?
                    .ok_or_else(|| err("File missing"))?
                    .reference
            }
        };
        check_size(usize::try_from(reference.size).unwrap_or(usize::MAX))?;
        Ok(files.download_bytes(&reference).await?)
    }

    pub async fn set_file_starred(
        &self,
        host: String,
        id: String,
        starred: bool,
    ) -> CoreResult<()> {
        let files = self.client.files();
        let entry = files
            .get_entry(&host, &Uuid::parse_str(&id)?)
            .await?
            .ok_or_else(|| err("File missing"))?;
        files.set_starred(&entry, starred).await?;
        Ok(())
    }

    pub async fn set_file_trashed(
        &self,
        host: String,
        id: String,
        trashed: bool,
    ) -> CoreResult<()> {
        let files = self.client.files();
        let entry = files
            .get_entry(&host, &Uuid::parse_str(&id)?)
            .await?
            .ok_or_else(|| err("File missing"))?;
        files.set_trashed(&entry, trashed).await?;
        Ok(())
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::fs;
    use std::thread;

    #[test]
    fn evict_local_cache_enforces_budget_lru_and_preserves_active_and_keeper_files() {
        let root = tempfile::tempdir().unwrap();
        let wrong = root.path().join("other-dir");
        fs::create_dir_all(&wrong).unwrap();
        assert!(evict_local_cache_dir(&wrong, 10).is_err());

        let cache = root.path().join("file-cache");
        fs::create_dir_all(&cache).unwrap();

        let oldest = cache.join("a-old.bin");
        fs::write(&oldest, vec![1u8; 60]).unwrap();
        thread::sleep(Duration::from_millis(30));

        let middle = cache.join("b-mid.bin");
        fs::write(&middle, vec![2u8; 60]).unwrap();
        thread::sleep(Duration::from_millis(30));

        let newest = cache.join("c-new.bin");
        fs::write(&newest, vec![3u8; 60]).unwrap();

        // Active temp file and encrypted keeper copy must never be evicted.
        let active = cache.join("inflight.part");
        fs::write(&active, vec![4u8; 40]).unwrap();
        let keeper_dir = cache.join("0123456789abcdef0123456789abcdef");
        fs::create_dir_all(&keeper_dir).unwrap();
        let keeper_copy = keeper_dir.join("kept.sbx");
        fs::write(&keeper_copy, vec![5u8; 50]).unwrap();

        let info = evict_local_cache_dir(&cache, 100).unwrap();
        assert!(!oldest.exists(), "oldest cached file must be evicted first");
        assert!(
            !middle.exists(),
            "second-oldest file must be evicted to fit budget"
        );
        assert!(newest.exists(), "newest cached file must be preserved");
        assert!(
            active.exists(),
            "active .part transfer file must be preserved"
        );
        assert!(
            keeper_copy.exists(),
            "encrypted keeper .sbx copy must be preserved"
        );
        assert_eq!(info.files, 3);
        assert_eq!(info.bytes, 60 + 40 + 50);
    }
}
