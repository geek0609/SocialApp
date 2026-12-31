use super::{
    Account, CoreResult, PortablePreview, check_size, device_fingerprint, err, on_rt,
};
use rsocialbox::files::{AuthKey, FileKey, SessionFile, key_file_is_locked};
use std::path::Path;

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
    let file_key = (!password.is_empty()).then(|| FileKey::Password(password.clone().into()));
    if let Ok(auth) = AuthKey::from_bytes_with(&bytes, file_key.as_ref()) {
        let (kind, address, fingerprint) = match auth {
            AuthKey::Account(id) => (
                "account",
                id.address.to_string(),
                device_fingerprint(&id.account_key.public_key()),
            ),
            AuthKey::Bot(bot) => (
                "bot",
                bot.address.to_string(),
                bot.signing_key.chars().take(24).collect(),
            ),
            AuthKey::Host(host) => (
                "host",
                host.address.to_string(),
                device_fingerprint(&host.host_key.public_key()),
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

#[uniffi::export]
impl Account {
    pub async fn list_history_archives(&self) -> CoreResult<Vec<HistoryArchiveItem>> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let Some(history) = client.history() else {
                return Ok(Vec::new());
            };
            let dir = history.directory();
            let mut by_base: std::collections::BTreeMap<String, (u64, u32)> =
                std::collections::BTreeMap::new();
            if let Ok(entries) = std::fs::read_dir(dir) {
                for entry in entries.flatten() {
                    let path = entry.path();
                    if !path.is_file() {
                        continue;
                    }
                    let fname = entry.file_name().to_string_lossy().to_string();
                    if !fname.ends_with(".sba") {
                        continue;
                    }
                    let size = entry.metadata().map(|m| m.len()).unwrap_or(0);
                    let stem = fname.trim_end_matches(".sba");
                    let base = stem
                        .rsplit_once('.')
                        .filter(|(_, suffix)| suffix.chars().all(|c| c.is_ascii_digit()))
                        .map(|(prefix, _)| prefix)
                        .unwrap_or(stem)
                        .to_owned();
                    let slot = by_base.entry(base).or_insert((0, 0));
                    slot.0 = slot.0.saturating_add(size);
                    slot.1 = slot.1.saturating_add(1);
                }
            }
            Ok(by_base
                .into_iter()
                .map(|(name, (bytes, parts))| HistoryArchiveItem {
                    file_name: format!("{name}.sba"),
                    name,
                    bytes,
                    parts,
                })
                .collect())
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
            let pass = (!password.is_empty()).then_some(password.as_str());
            Ok(history.export(name.trim(), target, pass, replace)?)
        })
        .await
    }

    pub async fn import_history_archive(
        &self,
        name: String,
        source_dir: String,
        password: String,
    ) -> CoreResult<u32> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let history = client
                .history()
                .ok_or_else(|| err("Local history is not open for this session."))?;
            let source = Path::new(source_dir.trim());
            let pass = (!password.is_empty()).then_some(password.as_str());
            let imported = history.import(name.trim(), source, pass)?;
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
            let target = Path::new(target_dir.trim());
            std::fs::create_dir_all(target)
                .map_err(|e| err(format!("Could not create backup directory: {e}")))?;
            let pass = (!password.is_empty()).then_some(password.as_str());
            let mut total_bytes = 0u64;
            let mut session_exported = false;
            if let Ok(sf) = inner.client.export_session(true) {
                if let Ok(session_bytes) = sf.export(pass) {
                    let key_path = target.join("session.sbkey");
                    std::fs::write(&key_path, &session_bytes)
                        .map_err(|e| err(format!("Could not write session backup: {e}")))?;
                    total_bytes = total_bytes.saturating_add(session_bytes.len() as u64);
                    session_exported = true;
                }
            }
            let mut archives = Vec::new();
            if let Some(history) = inner.client.history() {
                let mut names = std::collections::BTreeSet::new();
                if let Ok(entries) = std::fs::read_dir(history.directory()) {
                    for entry in entries.flatten() {
                        let fname = entry.file_name().to_string_lossy().to_string();
                        if fname.ends_with(".sba") {
                            let stem = fname.trim_end_matches(".sba");
                            let base = stem
                                .rsplit_once('.')
                                .filter(|(_, s)| s.chars().all(|c| c.is_ascii_digit()))
                                .map(|(p, _)| p)
                                .unwrap_or(stem);
                            names.insert(base.to_owned());
                        }
                    }
                }
                for name in names {
                    if let Ok(file) = history.export(&name, target, pass, true) {
                        let p = target.join(&file);
                        if let Ok(meta) = std::fs::metadata(&p) {
                            total_bytes = total_bytes.saturating_add(meta.len());
                        }
                        archives.push(file);
                    }
                }
            }
            let manifest = format!(
                "{{\"address\":\"{}\",\"session_exported\":{},\"archives\":{:?},\"total_bytes\":{}}}",
                inner
                    .client
                    .address()
                    .map(ToString::to_string)
                    .unwrap_or_default(),
                session_exported,
                archives,
                total_bytes
            );
            let _ = std::fs::write(target.join("backup-manifest.json"), manifest.as_bytes());
            Ok(BackupManifestSummary {
                directory: target_dir,
                session_exported,
                archives,
                total_bytes,
                note: "Contains encrypted session.sbkey and .sba history archives. SocialDesktop .sbxa interop bundle format pending shared fixture.".into(),
            })
        })
        .await
    }

    pub async fn import_mail_file(
        &self,
        bytes: Vec<u8>,
        password: String,
    ) -> CoreResult<PortablePreview> {
        let inner = self.inner.clone();
        on_rt(async move {
            check_size(bytes.len())?;
            inner.verify_portable_file(bytes, password).await
        })
        .await
    }
}
