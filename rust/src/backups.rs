use super::{check_size, device_fingerprint, err, on_rt, Account, CoreResult, PortablePreview};
use rsocialbox::client::history::{file_name, LocalHistory, MAIL};
use rsocialbox::crypto::SigningKeyPair;
use rsocialbox::files::archive::{ArchiveRecord, BlobSource};
use rsocialbox::files::portable::{MailFile, PortableFile, MAIL_MIME};
use rsocialbox::files::{
    archive::ArchiveSet, key_file_is_locked, AuthKey, FileKey, SessionFile, SocialboxFile,
};
use rsocialbox::objects::stream;
use serde::{Deserialize, Serialize};
use sha2::{Digest, Sha256};
use std::fs::{self, File};
use std::io::{self, Read, Write};
use std::path::Path;
use std::sync::Arc;

mod desktop;

#[derive(uniffi::Record)]
pub struct KeyFileInspection {
    pub kind: String,
    pub address: String,
    pub locked: bool,
    pub is_session: bool,
    pub fingerprint: String,
}

#[derive(uniffi::Record)]
pub struct HistoryArchiveItem {
    pub name: String,
    pub file_name: String,
    pub bytes: u64,
    pub parts: u32,
}

#[derive(uniffi::Record)]
pub struct BackupManifestSummary {
    pub directory: String,
    pub session_exported: bool,
    pub archives: Vec<String>,
    pub total_bytes: u64,
    pub missing_attachments: u32,
    pub note: String,
}

#[uniffi::export]
pub fn inspect_key_file(bytes: Vec<u8>, password: String) -> CoreResult<KeyFileInspection> {
    check_size(bytes.len())?;
    let locked = key_file_is_locked(&bytes).unwrap_or(false);
    if locked && password.is_empty() {
        return Ok(KeyFileInspection {
            kind: "locked".into(),
            address: String::new(),
            locked: true,
            is_session: false,
            fingerprint: String::new(),
        });
    }
    let file_key = (!password.is_empty()).then(|| FileKey::Password(password.clone()));
    if let Ok(auth) = AuthKey::from_bytes_with(&bytes, file_key.as_ref()) {
        let (kind, address, fingerprint) = match auth {
            AuthKey::Account(id) => (
                "account",
                id.address.to_string(),
                device_fingerprint(id.account_key.public_key()),
            ),
            AuthKey::Bot(bot) => (
                "bot",
                bot.address.to_string(),
                device_fingerprint(
                    SigningKeyPair::from_private_string(&bot.signing_key)?.public_key(),
                ),
            ),
            AuthKey::Host(host) => (
                "host",
                host.address.to_string(),
                device_fingerprint(host.host_key.public_key()),
            ),
        };
        return Ok(KeyFileInspection {
            kind: kind.into(),
            address,
            locked,
            is_session: false,
            fingerprint,
        });
    }
    let pass = (!password.is_empty()).then_some(password.as_str());
    if let Ok(sf) = SessionFile::from_bytes(&bytes, pass) {
        return Ok(KeyFileInspection {
            kind: "session".into(),
            address: sf
                .address
                .map(|a| a.to_string())
                .unwrap_or_else(|| sf.domain.clone()),
            locked,
            is_session: true,
            fingerprint: sf.session_uuid.to_string(),
        });
    }
    Err(err(if locked {
        "This passphrase doesn’t open the key file."
    } else {
        "This is not a valid Socialbox key or session file."
    }))
}

const BACKUP_MAGIC: &[u8; 8] = b"SBAPP\0\0\x01";
const BACKUP_MIME: &str = "socialapp/backup-index";
const MAX_INDEX: usize = 8 * 1024 * 1024;

#[derive(Serialize, Deserialize)]
struct Part {
    size: u64,
    sha256: String,
}

impl Part {
    fn measure(path: &Path) -> CoreResult<Self> {
        let mut hash = Sha256::new();
        let mut file = File::open(path)?;
        let mut buffer = [0; 16384];
        let mut size = 0;
        loop {
            let n = file.read(&mut buffer)?;
            if n == 0 {
                break;
            }
            hash.update(&buffer[..n]);
            size += n as u64;
        }
        Ok(Self {
            size,
            sha256: super::hex(&hash.finalize()),
        })
    }

    fn extract(&self, input: &mut File, path: &Path) -> CoreResult<()> {
        let mut out = File::create_new(path)?;
        if io::copy(&mut input.take(self.size), &mut out)? != self.size {
            return Err(err("Incomplete backup. No history was imported."));
        }
        drop(out);
        if Self::measure(path)?.sha256 != self.sha256 {
            return Err(err("A backup file was damaged. No history was imported."));
        }
        Ok(())
    }
}

#[derive(Serialize, Deserialize)]
struct Archive {
    name: String,
    parts: Vec<Part>,
}

#[derive(Serialize, Deserialize)]
struct Index {
    address: String,
    session: Part,
    archives: Vec<Archive>,
    #[serde(default)]
    missing_attachments: u32,
}

pub(super) fn count_missing_attachments_in_set(set: &ArchiveSet, name: &str) -> u32 {
    let mut missing: u32 = 0;
    for part in set.parts() {
        if part.damage().is_some() {
            missing = missing.saturating_add(1);
        }
    }
    if name != MAIL {
        return missing;
    }
    if let Ok(records) = set.latest() {
        for rec in records {
            if rec.deleted {
                continue;
            }
            if let Ok(container) = SocialboxFile::from_bytes(&rec.object, None) {
                if container.mime == MAIL_MIME {
                    if let Ok(mail) = container.object::<MailFile>() {
                        if let Ok(summary) = mail.decode_summary() {
                            let expected = summary.attachments.max(0) as u32;
                            let embedded = rec.blobs.len() as u32;
                            if expected > embedded {
                                missing = missing.saturating_add(expected - embedded);
                            }
                        }
                    }
                }
            }
        }
    }
    missing
}

fn require_passphrase(password: &str) -> CoreResult<()> {
    if password.chars().count() < 12 {
        return Err(err(
            "Choose a backup passphrase with at least 12 characters.",
        ));
    }
    Ok(())
}

fn archive_list(history: &LocalHistory) -> CoreResult<Vec<HistoryArchiveItem>> {
    history.flush()?;
    history
        .list()?
        .into_iter()
        .map(|name| {
            let (bytes, parts) = history.with_archive(&name, |set| {
                Ok((
                    set.parts().iter().map(|p| p.size()).sum(),
                    set.parts().len() as u32,
                ))
            })?;
            Ok(HistoryArchiveItem {
                file_name: format!("{}.sba", file_name(&name)),
                name,
                bytes,
                parts,
            })
        })
        .collect()
}

fn snapshot(account: &super::AccountInner, dir: &Path, password: String) -> CoreResult<Index> {
    require_passphrase(&password)?;
    let history = account
        .client
        .history()
        .ok_or_else(|| err("Local history is not open."))?;
    let address = account
        .client
        .address()
        .ok_or_else(|| err("Account required."))?
        .to_string();
    let names = archive_list(&history)?;
    let session_path = dir.join("session.sbkey");
    fs::write(&session_path, account.save_session(password.clone())?)?;
    let session = Part::measure(&session_path)?;
    let mut archives = Vec::new();
    let mut missing_attachments = 0u32;
    for item in names {
        let missing = history
            .with_archive(&item.name, |set| {
                Ok(count_missing_attachments_in_set(set, &item.name))
            })
            .unwrap_or(0);
        missing_attachments = missing_attachments.saturating_add(missing);
        let base = history.export(&item.name, dir, Some(&password), false)?;
        let mut parts = Vec::new();
        for n in 1.. {
            let path = ArchiveSet::part_path(dir, &base, n);
            if n > 1 && !path.try_exists()? {
                break;
            }
            parts.push(Part::measure(&path)?);
        }
        archives.push(Archive {
            name: item.name,
            parts,
        });
    }
    Ok(Index {
        address,
        session,
        archives,
        missing_attachments,
    })
}

impl Index {
    fn summary(&self, path: &Path) -> BackupManifestSummary {
        let base_note = "Includes this session, local history and embedded files. Keep your account key separately. Revoking the session prevents sign-in from this backup.";
        let note = if self.missing_attachments > 0 {
            format!(
                "{base_note} {} attachment(s) were unavailable locally and could not be embedded.",
                self.missing_attachments
            )
        } else {
            base_note.into()
        };
        BackupManifestSummary {
            directory: path.to_string_lossy().into_owned(),
            session_exported: true,
            archives: self.archives.iter().map(|a| a.name.clone()).collect(),
            total_bytes: self.session.size
                + self
                    .archives
                    .iter()
                    .flat_map(|a| &a.parts)
                    .map(|p| p.size)
                    .sum::<u64>(),
            missing_attachments: self.missing_attachments,
            note,
        }
    }

    // The sealed inventory authenticates file order, lengths, digests and account.
    // Data follows in inventory order so no archive contents cross the UI bridge.
    fn write(&self, dir: &Path, output: &mut File, password: String) -> CoreResult<()> {
        let index = SocialboxFile::of(BACKUP_MIME, vec![], self)?
            .to_bytes(&[FileKey::Password(password)])?;
        if index.len() > MAX_INDEX {
            return Err(err("Backup inventory is too large."));
        }
        output.write_all(BACKUP_MAGIC)?;
        output.write_all(&(index.len() as u32).to_le_bytes())?;
        output.write_all(&index)?;
        io::copy(&mut File::open(dir.join("session.sbkey"))?, output)?;
        for archive in &self.archives {
            let base = file_name(&archive.name);
            for n in 1..=archive.parts.len() as u32 {
                io::copy(
                    &mut File::open(ArchiveSet::part_path(dir, &base, n))?,
                    output,
                )?;
            }
        }
        output.sync_all()?;
        Ok(())
    }
}

#[derive(uniffi::Object)]
pub struct CheckedBackup {
    staging: tempfile::TempDir,
    address: String,
    names: Vec<String>,
    identity: Option<Vec<u8>>,
    missing_attachments: u32,
}

fn unpack(input: &mut File, parent: &Path, password: String) -> CoreResult<CheckedBackup> {
    let mut magic = [0; 8];
    input.read_exact(&mut magic)?;
    if magic == rsocialbox::files::MAGIC {
        return desktop::open(input, parent, password);
    }
    if &magic != BACKUP_MAGIC {
        return Err(err("Choose a .sbbackup or .sbxa file."));
    }
    let mut length = [0; 4];
    input.read_exact(&mut length)?;
    let size = u32::from_le_bytes(length) as usize;
    if size > MAX_INDEX {
        return Err(err("Invalid backup inventory size."));
    }
    let mut data = vec![0; size];
    input.read_exact(&mut data)?;
    if !key_file_is_locked(&data)? {
        return Err(err("The backup inventory is not sealed."));
    }
    let key = FileKey::Password(password.clone());
    let index: Index = SocialboxFile::from_bytes(&data, Some(&key))
        .map_err(|_| err("Wrong passphrase or damaged backup."))?
        .require(BACKUP_MIME)?
        .object()?;
    let staging = tempfile::tempdir_in(parent)?;
    let dir = staging.path();
    let session_path = dir.join("session.sbkey");
    if index.session.size > super::MAX_FILE_SIZE as u64 {
        return Err(err("Invalid session size."));
    }
    index.session.extract(input, &session_path)?;
    let session = SessionFile::from_bytes(&fs::read(session_path)?, Some(&password))?;
    if session.address.map(|a| a.to_string()).as_ref() != Some(&index.address) {
        return Err(err("The backup session belongs to another account."));
    }
    for archive in &index.archives {
        if archive.parts.is_empty() || archive.name.is_empty() {
            return Err(err("Invalid archive inventory."));
        }
        let base = file_name(&archive.name);
        for (i, part) in archive.parts.iter().enumerate() {
            part.extract(input, &ArchiveSet::part_path(dir, &base, i as u32 + 1))?;
        }
    }
    if input.read(&mut [0])? != 0 {
        return Err(err("Unexpected data after the backup."));
    }
    let mut missing_attachments = index.missing_attachments;
    for archive in &index.archives {
        let file_key = key.clone();
        let set = ArchiveSet::read(
            dir,
            &file_name(&archive.name),
            Arc::new(move |_| Some(file_key.clone())),
        )?;
        if set.parts().len() != archive.parts.len() {
            return Err(err("Archive part count mismatch."));
        }
        let scanned = count_missing_attachments_in_set(&set, &archive.name);
        missing_attachments = missing_attachments.max(scanned);
    }
    Ok(CheckedBackup {
        staging,
        address: index.address,
        names: index.archives.into_iter().map(|a| a.name).collect(),
        identity: None,
        missing_attachments,
    })
}

#[uniffi::export]
pub fn open_backup_file(
    path: String,
    staging_dir: String,
    password: String,
) -> CoreResult<Arc<CheckedBackup>> {
    Ok(Arc::new(unpack(
        &mut File::open(path)?,
        Path::new(&staging_dir),
        password,
    )?))
}

#[uniffi::export]
impl CheckedBackup {
    pub fn address(&self) -> String {
        self.address.clone()
    }

    pub fn sealed_identity(&self) -> Option<Vec<u8>> {
        self.identity.clone()
    }

    pub fn missing_attachments(&self) -> u32 {
        self.missing_attachments
    }

    pub fn session_bytes(&self) -> CoreResult<Vec<u8>> {
        Ok(fs::read(self.staging.path().join("session.sbkey"))?)
    }

    pub fn merge(&self, account: Arc<Account>, password: String) -> CoreResult<u64> {
        if account
            .inner
            .client
            .address()
            .map(ToString::to_string)
            .as_ref()
            != Some(&self.address)
        {
            return Err(err("Sign in to the account that created this backup."));
        }
        let history = account
            .inner
            .client
            .history()
            .ok_or_else(|| err("Local history is not open."))?;
        let mut count = 0;
        let pass = self.identity.is_none().then_some(password.as_str());
        for name in &self.names {
            let mut direct = (name == stream::DIRECT).then(|| {
                if tokio::runtime::Handle::try_current().is_ok() {
                    tokio::task::block_in_place(|| account.inner.keeper.restored.blocking_lock())
                } else {
                    account.inner.keeper.restored.blocking_lock()
                }
            });
            let imported = history.import(name, self.staging.path(), pass)?;
            if let Some(restored) = direct.as_mut() {
                **restored = false;
            }
            count += imported as u64;
        }
        account
            .inner
            .keeper
            .hub
            .publish("direct", stream::DIRECT.into(), count as i64, false);
        account
            .inner
            .keeper
            .hub
            .publish("inbox", stream::INBOX.into(), count as i64, false);
        Ok(count)
    }
}

#[uniffi::export]
impl Account {
    pub async fn list_history_archives(&self) -> CoreResult<Vec<HistoryArchiveItem>> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let Some(history) = client.history() else {
                return Ok(Vec::new());
            };
            archive_list(&history)
        })
        .await
    }

    pub async fn export_history_archive(
        &self,
        name: String,
        target_dir: String,
        password: String,
        replace: bool,
    ) -> CoreResult<String> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let history = client
                .history()
                .ok_or_else(|| err("Local history is not open for this session."))?;
            let target = Path::new(target_dir.trim());
            std::fs::create_dir_all(target)
                .map_err(|e| err(format!("Could not create export directory: {e}")))?;
            require_passphrase(&password)?;
            Ok(history.export(name.trim(), target, Some(&password), replace)?)
        })
        .await
    }

    pub async fn import_history_archive(
        &self,
        name: String,
        source_dir: String,
        password: String,
    ) -> CoreResult<u32> {
        let inner = self.inner.clone();
        on_rt(async move {
            let history = inner
                .client
                .history()
                .ok_or_else(|| err("Local history is not open for this session."))?;
            let source = Path::new(source_dir.trim());
            let pass = (!password.is_empty()).then_some(password.as_str());
            let trimmed = name.trim();
            let imported = if trimmed == stream::DIRECT {
                let mut restored = inner.keeper.restored.lock().await;
                let count = history.import(trimmed, source, pass)?;
                *restored = false;
                inner
                    .keeper
                    .hub
                    .publish("direct", stream::DIRECT.into(), count as i64, false);
                count
            } else {
                let count = history.import(trimmed, source, pass)?;
                let kind = super::classify_stream(trimmed);
                inner
                    .keeper
                    .hub
                    .publish(kind, trimmed.to_owned(), count as i64, false);
                count
            };
            Ok(imported as u32)
        })
        .await
    }

    pub async fn export_full_backup(
        &self,
        target_dir: String,
        password: String,
    ) -> CoreResult<BackupManifestSummary> {
        let inner = self.inner.clone();
        on_rt(async move {
            let parent = Path::new(target_dir.trim());
            require_passphrase(&password)?;
            fs::create_dir_all(parent)?;
            let staging = tempfile::Builder::new()
                .prefix(".partial-")
                .tempdir_in(parent)?;
            let index = snapshot(&inner, staging.path(), password)?;
            let name = staging
                .path()
                .file_name()
                .ok_or_else(|| err("Could not create backup directory."))?
                .to_string_lossy()
                .into_owned();
            let target = parent.join(format!("backup-{}", name.trim_start_matches(".partial-")));
            let summary = index.summary(&target);
            let manifest = serde_json::json!({
                "address": index.address,
                "session_exported": true,
                "archives": summary.archives,
                "total_bytes": summary.total_bytes
            });
            fs::write(
                staging.path().join("backup-manifest.json"),
                manifest.to_string(),
            )?;
            fs::rename(staging.path(), &target)?;
            let _ = staging.keep();
            Ok(summary)
        })
        .await
    }

    pub fn write_backup_file(
        &self,
        path: String,
        password: String,
    ) -> CoreResult<BackupManifestSummary> {
        let target = Path::new(&path);
        let parent = target
            .parent()
            .filter(|p| !p.as_os_str().is_empty())
            .unwrap_or_else(|| Path::new("."));
        fs::create_dir_all(parent)?;
        let staging = tempfile::tempdir_in(parent)?;
        let index = snapshot(&self.inner, staging.path(), password.clone())?;
        let mut output = tempfile::NamedTempFile::new_in(parent)?;
        index.write(staging.path(), output.as_file_mut(), password)?;
        output.persist(target).map_err(|e| e.error)?;
        Ok(index.summary(target))
    }

    pub async fn import_mail_file(
        &self,
        bytes: Vec<u8>,
        password: String,
    ) -> CoreResult<PortablePreview> {
        let inner = self.inner.clone();
        on_rt(async move {
            check_size(bytes.len())?;
            let file =
                PortableFile::read(&bytes, (!password.is_empty()).then_some(password.as_str()))?;
            let preview = inner.verify_portable(&file).await?;
            let PortableFile::Mail(mut mail) = file else {
                return Err(err("Choose a .sbmail file."));
            };
            if !preview.verified {
                return Err(err(preview.status));
            }
            if inner.client.address() != Some(&mail.recipient) {
                return Err(err(
                    "Only the recipient can import this mail. Use Open file to inspect it.",
                ));
            }
            let stamp = mail
                .stamp
                .as_ref()
                .ok_or_else(|| err("Mail has no delivery stamp."))?;
            let id = stamp.delivery_uuid;
            let history = inner
                .client
                .history()
                .ok_or_else(|| err("Local history is not open."))?;
            if let Some(existing) = history.mail(&id)? {
                if existing.summary != mail.summary || existing.message != mail.message {
                    return Err(err("This delivery already exists with different contents."));
                }
                return Ok(preview);
            }
            let blobs = std::mem::take(&mut mail.files)
                .into_iter()
                .filter_map(|f| {
                    f.data.map(|data| {
                        BlobSource::of_bytes(
                            &f.reference.file_uuid.to_string(),
                            Some(&f.reference.content_type),
                            data.0,
                        )
                    })
                })
                .collect();
            let received = mail.received;
            mail.verified = true;
            let object = PortableFile::Mail(mail).to_bytes(None)?;
            let record = ArchiveRecord::new(&id.to_string(), MAIL, received, false, object)?;
            history.append(MAIL, record, blobs)?;
            history.flush()?;
            inner
                .keeper
                .hub
                .publish("inbox", stream::INBOX.into(), 1, false);
            Ok(preview)
        })
        .await
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn parts_are_length_delimited_and_checked_before_import() {
        let root = tempfile::tempdir().unwrap();
        let input = root.path().join("part");
        let output = root.path().join("restored");
        fs::write(&input, b"first").unwrap();
        let part = Part::measure(&input).unwrap();
        fs::write(&input, b"firstsecond").unwrap();
        let mut stream = File::open(&input).unwrap();
        part.extract(&mut stream, &output).unwrap();
        assert_eq!(fs::read(&output).unwrap(), b"first");
        let mut next = String::new();
        stream.read_to_string(&mut next).unwrap();
        assert_eq!(next, "second");
        assert!(part
            .extract(&mut File::open(&input).unwrap(), &output)
            .is_err());
        for (i, bytes) in [b"firs".as_slice(), b"FIRST"].iter().enumerate() {
            fs::write(&input, bytes).unwrap();
            assert!(part
                .extract(
                    &mut File::open(&input).unwrap(),
                    &root.path().join(i.to_string())
                )
                .is_err());
        }
    }

    #[test]
    fn refuse_insecure_exports_and_unbounded_inventories() {
        assert!(require_passphrase("").is_err());
        assert!(require_passphrase("short").is_err());
        let root = tempfile::tempdir().unwrap();
        let input = root.path().join("damaged");
        fs::write(
            &input,
            [BACKUP_MAGIC.as_slice(), &u32::MAX.to_le_bytes()].concat(),
        )
        .unwrap();
        let error = unpack(&mut File::open(&input).unwrap(), root.path(), String::new())
            .err()
            .unwrap();
        assert!(error.to_string().contains("inventory size"));
        assert_eq!(fs::read_dir(root.path()).unwrap().count(), 1);
    }

    #[test]
    fn reject_oversized_desktop_archive_and_count_missing_mail_attachments() {
        let root = tempfile::tempdir().unwrap();
        let oversized = root.path().join("huge.sbxa");
        {
            let f = File::create(&oversized).unwrap();
            f.set_len(33 * 1024 * 1024).unwrap();
        }
        let mut handle = File::open(&oversized).unwrap();
        let err = desktop::open(&mut handle, root.path(), "passphrase-long".into())
            .err()
            .unwrap();
        assert!(err.to_string().contains("32 MB"));
        // Oversized rejection must not leave any staging directories behind.
        assert_eq!(fs::read_dir(root.path()).unwrap().count(), 1);

        // Verify missing attachment detection on a MAIL archive with summary attachments > embedded blobs.
        let arch_dir = root.path().join("hist");
        fs::create_dir_all(&arch_dir).unwrap();
        let base = file_name(MAIL);
        let mail = rsocialbox::files::portable::MailFile {
            recipient: rsocialbox::objects::PeerAddress::parse("alice@coffee.com").unwrap(),
            origin: None,
            received: 1_798_500_000_000,
            summary: rsocialbox::encoding::Bytes(
                rsocialbox::encoding::schema::encode_typed(
                    "objects/inbox.capnp:MessageSummary",
                    &rsocialbox::objects::MessageSummary {
                        kind: rsocialbox::objects::InboxMessageType::Mail,
                        from: rsocialbox::objects::PeerAddress::parse("bob@teapot.com").unwrap(),
                        subject: Some("With missing attachments".into()),
                        time: 1_798_500_000_000,
                        snippet: Some("hi".into()),
                        attachments: 3,
                        thread_uuid: None,
                        message_uuid: Some(uuid::Uuid::new_v4()),
                        shared: None,
                        pass: None,
                        importance: None,
                    },
                )
                .unwrap(),
            ),
            stamp: None,
            message: rsocialbox::encoding::Bytes(vec![]),
            verified: true,
            exported: 0,
            files: vec![],
            authors: vec![],
        };
        let bytes = PortableFile::Mail(mail).to_bytes(None).unwrap();
        let mut set = ArchiveSet::open(
            &arch_dir,
            &base,
            rsocialbox::files::archive::ArchiveOptions::of(MAIL, vec![]),
            Arc::new(|_| None),
        )
        .unwrap();
        let rec = ArchiveRecord::new("delivery-1", MAIL, 1_798_500_000_000, false, bytes).unwrap();
        set.append(
            rec,
            vec![BlobSource::of_bytes(
                "att-1",
                Some("text/plain"),
                b"ok".to_vec(),
            )],
        )
        .unwrap();
        set.flush().unwrap();
        // 3 expected attachments, 1 embedded blob -> 2 missing attachments reported.
        assert_eq!(count_missing_attachments_in_set(&set, MAIL), 2);
    }
}
