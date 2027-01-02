use super::{
    archive_list, err, file_name, key_file_is_locked, require_passphrase, Account, ArchiveSet,
    BackupManifestSummary, CheckedBackup, CoreResult, FileKey, SocialboxFile,
};
use rsocialbox::files::{FileBlob, IdentityFile};
use serde::{Deserialize, Serialize};
use std::collections::{BTreeMap, BTreeSet};
use std::fs::{self, File};
use std::io::{Read, Seek, Write};
use std::path::Path;
use std::sync::Arc;

const MIME: &str = "socialbox/x-account-archive";
// The desktop container API materializes the file and its decoded blobs in memory.
const LIMIT: usize = 32 * 1024 * 1024;
const TOO_LARGE: &str =
    "SocialDesktop archives are limited to 32 MB. Use a .sbbackup for larger histories.";

fn private_staging(parent: &Path) -> CoreResult<tempfile::TempDir> {
    let mut builder = tempfile::Builder::new();
    builder.prefix(".sbxa-");
    #[cfg(unix)]
    {
        use std::os::unix::fs::PermissionsExt;
        builder.permissions(fs::Permissions::from_mode(0o700));
    }
    Ok(builder.tempdir_in(parent)?)
}

#[derive(Serialize, Deserialize)]
struct Inventory {
    address: String,
    exported: i64,
    archives: Vec<(String, Vec<String>)>,
}

fn read_bounded(input: &mut File, limit: usize) -> CoreResult<Vec<u8>> {
    if input.metadata()?.len() > limit as u64 {
        return Err(err(TOO_LARGE));
    }
    let mut bytes = Vec::new();
    input.take(limit as u64 + 1).read_to_end(&mut bytes)?;
    if bytes.len() > limit {
        return Err(err(TOO_LARGE));
    }
    Ok(bytes)
}

pub(super) fn open(input: &mut File, parent: &Path, password: String) -> CoreResult<CheckedBackup> {
    input.rewind()?;
    let bytes = read_bounded(input, LIMIT)?;
    if password.is_empty() || !key_file_is_locked(&bytes)? {
        return Err(err(
            "A sealed SocialDesktop archive and its passphrase are required.",
        ));
    }
    let key = FileKey::Password(password.clone());
    let file = SocialboxFile::from_bytes(&bytes, Some(&key))
        .map_err(|_| err("Wrong passphrase or damaged SocialDesktop archive."))?
        .require(MIME)?;
    let inventory: Inventory = file.object()?;
    let mut blobs = BTreeMap::new();
    for blob in file.blobs {
        if blobs.insert(blob.name, blob.data).is_some() {
            return Err(err("The archive has duplicate files."));
        }
    }
    let identity = IdentityFile::from_bytes(
        &blobs
            .remove("identity")
            .ok_or_else(|| err("Missing account identity."))?,
        None,
    )?;
    if identity.address.to_string() != inventory.address {
        return Err(err("The account key does not match the archive."));
    }
    let staging = private_staging(parent)?;
    let mut names = BTreeSet::new();
    let mut missing_attachments = 0u32;
    for (name, parts) in inventory.archives {
        if name.is_empty() || !names.insert(name.clone()) {
            return Err(err("Invalid or duplicate archive name."));
        }
        let base = file_name(&name);
        let mut remaining = BTreeSet::new();
        for part in parts {
            if !remaining.insert(part) {
                return Err(err("Duplicate archive part."));
            }
        }
        // Some desktop builds include an empty writer lock alongside the parts.
        let lock = format!("{base}.sba.lock");
        if remaining.remove(&lock) {
            blobs.remove(&format!("archive/{name}/{lock}"));
        }
        if remaining.is_empty() || remaining.len() > 999_999 {
            return Err(err("Invalid archive part count."));
        }
        let count = remaining.len();
        for number in 1..=count as u32 {
            // Derive local paths from the SDK, never from container-supplied paths.
            let path = ArchiveSet::part_path(staging.path(), &base, number);
            let part = path
                .file_name()
                .ok_or_else(|| err("Invalid archive part filename."))?
                .to_string_lossy();
            if !remaining.remove(part.as_ref()) {
                return Err(err("Missing or incorrectly named archive part."));
            }
            let data = blobs
                .remove(&format!("archive/{name}/{part}"))
                .ok_or_else(|| err("Missing history data in the archive."))?;
            File::create_new(&path)?.write_all(&data)?;
        }
        let set = ArchiveSet::read(staging.path(), &base, Arc::new(|_| None))?;
        if set.parts().len() != count {
            return Err(err("Incorrect archive part count."));
        }
        missing_attachments = missing_attachments
            .saturating_add(super::count_missing_attachments_in_set(&set, &name));
    }
    if !blobs.is_empty() {
        return Err(err("Unlisted files in the archive."));
    }
    Ok(CheckedBackup {
        staging,
        address: inventory.address,
        names: names.into_iter().collect(),
        identity: Some(identity.export(Some(&password))?),
        missing_attachments,
    })
}

#[uniffi::export]
impl Account {
    pub async fn write_desktop_backup(
        &self,
        path: String,
        key: Vec<u8>,
        key_password: String,
        password: String,
    ) -> CoreResult<BackupManifestSummary> {
        require_passphrase(&password)?;
        super::super::check_size(key.len())?;
        let inner = self.inner.clone();
        super::on_rt(async move {
            let target = Path::new(&path);
            let parent = target
                .parent()
                .filter(|p| !p.as_os_str().is_empty())
                .unwrap_or_else(|| Path::new("."));
            fs::create_dir_all(parent)?;
            let history = inner.client.history().ok_or_else(|| err("Local history is not open."))?;
            let private_root = history.directory().join("tmp");
            fs::create_dir_all(&private_root)?;
            let entries = archive_list(&history)?;
            let identity = inner.export_identity_file(key, key_password, String::new()).await?;
            let mut budget = LIMIT.checked_sub(identity.len()).ok_or_else(|| err(TOO_LARGE))?;
            let mut blobs = vec![FileBlob { name: "identity".into(), data: identity, content_type: None }];
            let mut inventory = Inventory {
                address: inner.client.address().ok_or_else(|| err("Account required."))?.to_string(),
                exported: rsocialbox::protocol::now_ms(),
                archives: Vec::new(),
            };
            let mut missing_attachments = 0u32;
            for item in entries {
                let missing = history
                    .with_archive(&item.name, |set| {
                        Ok(super::count_missing_attachments_in_set(set, &item.name))
                    })
                    .unwrap_or(0);
                missing_attachments = missing_attachments.saturating_add(missing);
                let temp = private_staging(&private_root)?;
                let base = history.export(&item.name, temp.path(), None, false)?;
                let mut parts = Vec::new();
                for number in 1.. {
                    let path = ArchiveSet::part_path(temp.path(), &base, number);
                    if number > 1 && !path.try_exists()? { break; }
                    let part = path
                        .file_name()
                        .ok_or_else(|| err("Invalid archive part filename."))?
                        .to_string_lossy()
                        .into_owned();
                    let data = read_bounded(&mut File::open(&path)?, budget)?;
                    budget -= data.len();
                    blobs.push(FileBlob {
                        name: format!("archive/{}/{part}", item.name), data, content_type: None,
                    });
                    parts.push(part);
                }
                inventory.archives.push((item.name, parts));
            }
            let mut file = SocialboxFile::of(MIME, vec![], &inventory)?;
            file.blobs = blobs;
            let sealed = file.to_bytes(&[FileKey::Password(password)])?;
            if sealed.len() > LIMIT { return Err(err(TOO_LARGE)); }
            let mut out = tempfile::NamedTempFile::new_in(parent)?;
            out.write_all(&sealed)?;
            out.as_file().sync_all()?;
            out.persist(target).map_err(|e| e.error)?;
            let base_note = "Includes your account key, local history and embedded files. Sign in again to restore.";
            let note = if missing_attachments > 0 {
                format!(
                    "{base_note} {missing_attachments} attachment(s) were unavailable locally and could not be embedded."
                )
            } else {
                base_note.into()
            };
            Ok(BackupManifestSummary {
                directory: path,
                session_exported: false,
                archives: inventory.archives.into_iter().map(|(name, _)| name).collect(),
                total_bytes: sealed.len() as u64,
                missing_attachments,
                note,
            })
        }).await
    }
}
