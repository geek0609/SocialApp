use crate::mapping::preview_portable;
use crate::runtime::{check_size, err, hex, locked, on_rt, CoreResult, LOCK_WAIT};
use crate::streams::Keeper;
use crate::types::*;
use crate::{Account, AccountInner};
use rsocialbox::client::linking::DeviceLink;
use rsocialbox::client::{ChallengeHandler, Document, RecoveryCode};
use rsocialbox::files::{portable::PortableFile, IdentityFile, SessionFile};
use rsocialbox::objects::{Challenge, InputType, PeerAddress, SessionFlag};
use rsocialbox::protocol::{now_ms, TransportType};
use rsocialbox::resolver::{
    DnsResolver, FileHostKeyStore, HostKeyStore, MemoryHostKeyStore, ServerResolver,
    SystemDnsResolver,
};
use rsocialbox::{BoxFuture, SocialboxClient};
use std::collections::HashMap;
use std::fs::{File, OpenOptions, TryLockError};
use std::path::{Path, PathBuf};
use std::sync::{Arc, Mutex};
use std::time::{Duration, Instant};

#[derive(uniffi::Object)]
pub struct PendingDeviceLink {
    link: Arc<tokio::sync::Mutex<Option<DeviceLink>>>,
    directory: String,
    dns_mocks: String,
    prefs: ConnectionPrefs,
    code_str: String,
    safety: String,
    created_at_ms: i64,
}

pub(crate) fn parse_transports(transport: &str) -> Vec<TransportType> {
    match transport.trim().to_ascii_lowercase().as_str() {
        "tcp" => vec![TransportType::Tcp],
        "ws" | "websocket" => vec![TransportType::WebSocket],
        "http" | "https" => vec![TransportType::Http],
        "h3" | "http3" | "quic" => vec![TransportType::Http3],
        _ => SocialboxClient::preference_starting_with(TransportType::Tcp),
    }
}

pub(crate) fn timeout_duration(timeout_secs: u32) -> Duration {
    let secs = if timeout_secs == 0 {
        30
    } else {
        timeout_secs.clamp(5, 120)
    };
    Duration::from_secs(secs as u64)
}

pub(crate) fn parse_document(kind: &str) -> CoreResult<Document> {
    match kind.trim().to_ascii_lowercase().as_str() {
        "terms" | "terms_of_service" | "tos" => Ok(Document::TermsOfService),
        "privacy" | "privacy_policy" => Ok(Document::PrivacyPolicy),
        "guidelines" | "community_guidelines" => Ok(Document::CommunityGuidelines),
        _ => Err(err("Unknown server document type.")),
    }
}

pub(crate) fn build_resolver(
    directory: &str,
    dns_server: &str,
    dns_mocks: &str,
) -> CoreResult<Arc<ServerResolver>> {
    let pins: Arc<dyn HostKeyStore> = if directory.is_empty() {
        Arc::new(MemoryHostKeyStore::default())
    } else {
        let dir = PathBuf::from(directory);
        std::fs::create_dir_all(&dir)?;
        Arc::new(FileHostKeyStore::open(dir.join("pins.json"))?)
    };
    let custom_dns = dns_server.trim();
    let dns: Option<Arc<dyn DnsResolver>> = if !custom_dns.is_empty() {
        let resolver = SystemDnsResolver::new(Some(custom_dns))
            .map_err(|e| err(format!("Invalid custom DNS server '{custom_dns}': {e}")))?;
        Some(Arc::new(resolver) as Arc<dyn DnsResolver>)
    } else {
        SystemDnsResolver::new(None)
            .or_else(|_| SystemDnsResolver::new(Some("1.1.1.1")))
            .ok()
            .map(|r| Arc::new(r) as Arc<dyn DnsResolver>)
    };
    let resolver = ServerResolver::new(dns, pins);
    let mocks_path = if !dns_mocks.trim().is_empty() {
        Some(dns_mocks.trim().to_owned())
    } else {
        std::env::var("SOCIALBOX_DNS_MOCKS")
            .ok()
            .filter(|v| !v.trim().is_empty())
    };
    if let Some(path) = mocks_path {
        resolver.load_mocks(Path::new(&path))?;
    }
    Ok(Arc::new(resolver))
}

pub(crate) fn history_directory(directory: &str, address: &PeerAddress) -> PathBuf {
    let folder = hex(&rsocialbox::crypto::hash(address.to_string().as_bytes()));
    Path::new(directory).join("history").join(folder)
}

/// Takes the account for this client. Only one can write its history, and a second one would renew its session away.
pub(crate) async fn lock_account(directory: &str, address: &PeerAddress) -> CoreResult<File> {
    let history = history_directory(directory, address);
    std::fs::create_dir_all(&history)?;
    let file = OpenOptions::new()
        .create(true)
        .truncate(false)
        .write(true)
        .open(history.join("account.lock"))?;
    let started = Instant::now();
    loop {
        match file.try_lock() {
            Ok(()) => return Ok(file),
            Err(TryLockError::Error(error)) => return Err(error.into()),
            Err(TryLockError::WouldBlock) if started.elapsed() < LOCK_WAIT => {
                tokio::time::sleep(Duration::from_millis(100)).await;
            }
            Err(TryLockError::WouldBlock) => {
                return Err(err("This account is already open in another window."));
            }
        }
    }
}

pub(crate) fn register_notification_commands(client: &SocialboxClient) {
    let notifications = client.notifications();
    client.chats().register_commands(&notifications);
    client.boards().register_commands(&notifications);
}

pub(crate) async fn attach(
    client: SocialboxClient,
    directory: &str,
    lock: File,
) -> CoreResult<Arc<Account>> {
    let address = client.address().ok_or_else(|| err("Account required"))?;
    let history = client
        .open_history(&history_directory(directory, address))
        .await?;
    register_notification_commands(&client);
    Ok(Arc::new(Account {
        inner: AccountInner {
            keeper: Arc::new(Keeper::start(client.clone(), history, lock)),
            client,
            file_refs: Arc::new(Mutex::new(HashMap::new())),
            pending_links: Arc::new(Mutex::new(HashMap::new())),
            active_transfers: Arc::default(),
        },
    }))
}

/// [`attach`] for a session that was just opened and is saved nowhere, so it is ended when that fails.
pub(crate) async fn attach_new(
    client: SocialboxClient,
    directory: &str,
    lock: File,
) -> CoreResult<Arc<Account>> {
    let result = attach(client.clone(), directory, lock).await;
    if result.is_err() {
        close_history(&client).await;
        let _ = client.close_session().await;
    }
    result
}

pub(crate) async fn close_history(client: &SocialboxClient) {
    if let Some(history) = client.history() {
        let _ = history.close().await;
    }
}

#[uniffi::export(with_foreign)]
#[async_trait::async_trait]
pub trait Questions: Send + Sync {
    /// The user's answer, or `None` when they cancel or skip an optional challenge.
    async fn answer(&self, question: ServerQuestion) -> Option<String>;
}

pub(crate) struct SessionChallenges {
    display_name: String,
    questions: Arc<dyn Questions>,
    refused: Mutex<Option<SessionFlag>>,
}

impl SessionChallenges {
    pub(crate) fn new(address: &PeerAddress, questions: Arc<dyn Questions>) -> Arc<Self> {
        Arc::new(Self {
            display_name: address.username().to_owned(),
            questions,
            refused: Mutex::new(None),
        })
    }
}

pub(crate) fn describe_challenge(challenge: &Challenge) -> Option<(QuestionKind, String, String)> {
    let url = challenge
        .input
        .as_ref()
        .and_then(|i| i.url.clone())
        .unwrap_or_default();
    match challenge.flag {
        SessionFlag::VerPassword => Some((
            QuestionKind::Password,
            "Account password".into(),
            String::new(),
        )),
        SessionFlag::SetPassword => Some((
            QuestionKind::NewPassword,
            "Choose an account password".into(),
            String::new(),
        )),
        SessionFlag::VerOtp => Some((QuestionKind::Code, "One-time code".into(), String::new())),
        SessionFlag::VerInvitation => Some((
            QuestionKind::Invitation,
            "Invitation code".into(),
            String::new(),
        )),
        SessionFlag::VerPrivacyPolicy => Some((
            QuestionKind::Document,
            "Privacy policy".into(),
            "privacy".into(),
        )),
        SessionFlag::VerTermsOfService => Some((
            QuestionKind::Document,
            "Terms of service".into(),
            "terms".into(),
        )),
        SessionFlag::VerCommunityGuidelines => Some((
            QuestionKind::Document,
            "Community guidelines".into(),
            "guidelines".into(),
        )),
        SessionFlag::SetDisplayName => Some((
            QuestionKind::ProfileField,
            "Display name".into(),
            String::new(),
        )),
        SessionFlag::SetFirstName => Some((
            QuestionKind::ProfileField,
            "First name".into(),
            String::new(),
        )),
        SessionFlag::SetMiddleName => Some((
            QuestionKind::ProfileField,
            "Middle name".into(),
            String::new(),
        )),
        SessionFlag::SetLastName => Some((
            QuestionKind::ProfileField,
            "Last name".into(),
            String::new(),
        )),
        SessionFlag::SetEmail => Some((
            QuestionKind::ProfileField,
            "Email address".into(),
            String::new(),
        )),
        SessionFlag::SetPhone => Some((
            QuestionKind::ProfileField,
            "Phone number".into(),
            String::new(),
        )),
        SessionFlag::SetBirthday => {
            Some((QuestionKind::ProfileField, "Birthday".into(), String::new()))
        }
        SessionFlag::SetUrl => Some((
            QuestionKind::ProfileField,
            "Website URL".into(),
            String::new(),
        )),
        SessionFlag::VerEmail => Some((QuestionKind::Text, "Email verification code".into(), url)),
        SessionFlag::VerSms => Some((QuestionKind::Text, "SMS verification code".into(), url)),
        SessionFlag::VerPhoneCall => {
            Some((QuestionKind::Text, "Phone verification code".into(), url))
        }
        SessionFlag::VerTextCaptcha => {
            Some((QuestionKind::Text, "Verification challenge".into(), url))
        }
        SessionFlag::VerExternalUrl => {
            Some((QuestionKind::Text, "External verification".into(), url))
        }
        _ => None,
    }
}

impl ChallengeHandler for SessionChallenges {
    fn answer<'a>(&'a self, challenge: &'a Challenge) -> BoxFuture<'a, Option<String>> {
        Box::pin(async move {
            // Keep automatic display_name fallback only if optional and no interactive answer is provided;
            // Proof of work, LogSession and LogImport are handled automatically by rSocialbox.
            if let Some((kind, label, detail)) = describe_challenge(challenge) {
                let refused = *locked(&self.refused) == Some(challenge.flag);
                let reply = self
                    .questions
                    .answer(ServerQuestion {
                        kind,
                        refused,
                        optional: challenge.optional,
                        label,
                        detail,
                    })
                    .await;
                if reply.is_none()
                    && challenge.flag == SessionFlag::SetDisplayName
                    && !challenge.optional
                {
                    return Some(self.display_name.clone());
                }
                return reply;
            }
            let input = challenge.input.as_ref()?;
            match input.kind {
                InputType::None => Some(String::new()),
                InputType::Text => {
                    let field = challenge
                        .parameters
                        .as_ref()
                        .and_then(|p| rsocialbox::encoding::map_get(p, "field"))
                        .and_then(|f| f.as_str());
                    if field == Some("display_name") {
                        Some(self.display_name.clone())
                    } else {
                        let refused = *locked(&self.refused) == Some(challenge.flag);
                        self.questions
                            .answer(ServerQuestion {
                                kind: QuestionKind::Text,
                                refused,
                                optional: challenge.optional,
                                label: field.unwrap_or("Server verification").to_owned(),
                                detail: input.url.clone().unwrap_or_default(),
                            })
                            .await
                    }
                }
                _ => None,
            }
        })
    }

    fn on_result(&self, challenge: &Challenge, accepted: bool) {
        *locked(&self.refused) = (!accepted).then_some(challenge.flag);
    }
}

/// Reads the account address from an identity file so its isolated storage directory can be selected before connecting.
#[uniffi::export]
pub fn peek_identity_address(key: Vec<u8>, password: String) -> CoreResult<String> {
    let identity =
        IdentityFile::from_bytes(&key, (!password.is_empty()).then_some(password.as_str()))
            .map_err(|e| {
                match e {
        rsocialbox::Error::Cryptography(_) if password.is_empty() => {
            err("This key file is locked. Enter its passphrase.")
        }
        rsocialbox::Error::Cryptography(_) => {
            err("This passphrase doesn’t open the key file. Use the one the file was saved with.")
        }
        _ => err("This is not an account key file, or it is damaged."),
    }
            })?;
    Ok(identity.address.to_string())
}

/// An identity file sealed under a passphrase, or open when it is empty.
#[uniffi::export]
pub fn seal_identity(key: Vec<u8>, password: String) -> CoreResult<Vec<u8>> {
    let identity = IdentityFile::from_bytes(&key, None)?;
    Ok(identity.export((!password.is_empty()).then_some(password.as_str()))?)
}

#[uniffi::export]
pub async fn probe_server(
    address: String,
    directory: String,
    dns_mocks: String,
    prefs: ConnectionPrefs,
) -> CoreResult<ServerProbeInfo> {
    on_rt(async move {
        let trimmed = address.trim();
        let addr = if trimmed.contains('@') {
            PeerAddress::parse(trimmed)?
        } else {
            PeerAddress::host(trimmed)?
        };
        let resolver = build_resolver(&directory, &prefs.dns_server, &dns_mocks)?;
        let probe = SocialboxClient::builder()
            .resolver(resolver)
            .client("SocialApp", env!("CARGO_PKG_VERSION"))
            .transports(parse_transports(&prefs.transport))
            .timeout(timeout_duration(prefs.timeout_secs))
            .proxy_remote(prefs.proxy_remote)
            .probe(&addr)
            .await?;
        let host_title = probe
            .host
            .as_ref()
            .and_then(|h| h.display_name().map(str::to_owned))
            .unwrap_or_default();
        let host_description = probe
            .host
            .as_ref()
            .and_then(|h| {
                h.information
                    .iter()
                    .find(|f| f.name == rsocialbox::objects::InformationFieldName::Biography)
                    .map(|f| f.value.clone())
            })
            .unwrap_or_default();
        Ok(ServerProbeInfo {
            domain: probe.server.domain,
            protocol: probe.server.protocol,
            host_title,
            host_description,
            transports: probe.server.transports,
            capabilities: probe.server.capabilities,
            registration_open: probe.registration_open,
            registration_invitation: probe.registration_invitation,
            account_exists: !addr.is_host() && probe.peer.is_some(),
            first_contact: probe.first_contact,
        })
    })
    .await
}

#[uniffi::export]
pub async fn sign_in(
    key: Vec<u8>,
    password: String,
    directory: String,
    dns_mocks: String,
    prefs: ConnectionPrefs,
    questions: Arc<dyn Questions>,
) -> CoreResult<Arc<Account>> {
    on_rt(async move {
        let file_key = (!password.is_empty()).then(|| rsocialbox::files::FileKey::Password(password.clone()));
        let auth = rsocialbox::files::AuthKey::from_bytes_with(&key, file_key.as_ref()).map_err(|e| match e {
            rsocialbox::Error::Cryptography(_) if password.is_empty() => {
                err("This key file is locked. Enter its passphrase.")
            }
            rsocialbox::Error::Cryptography(_) => {
                err("This passphrase doesn’t open the key file. Use the one the file was saved with.")
            }
            _ => err("This is not an account, bot or host key file, or it is damaged."),
        })?;
        let address = auth.address().clone();
        let lock = lock_account(&directory, &address).await?;
        let challenges = SessionChallenges::new(&address, questions);
        let resolver = build_resolver(&directory, &prefs.dns_server, &dns_mocks)?;
        let base_builder = SocialboxClient::builder()
            .resolver(resolver)
            .client("SocialApp", env!("CARGO_PKG_VERSION"))
            .transports(parse_transports(&prefs.transport))
            .timeout(timeout_duration(prefs.timeout_secs))
            .proxy_remote(prefs.proxy_remote)
            .challenge_handler(challenges);
        let builder = match auth {
            rsocialbox::files::AuthKey::Account(identity) => base_builder.identity(*identity),
            rsocialbox::files::AuthKey::Bot(bot_key) => base_builder.bot(*bot_key)?,
            rsocialbox::files::AuthKey::Host(host_key) => {
                let dom = host_key.address.domain().to_owned();
                base_builder.host(&dom, host_key.host_key)?
            }
        };
        let client = builder.connect().await?;
        if !client.session_info().is_some_and(|s| s.authenticated) {
            let _ = client.close_session().await;
            client.close();
            return Err(err("Authentication did not complete."));
        }
        attach_new(client, &directory, lock).await
    })
    .await
}

#[uniffi::export]
pub async fn prepare_registration(
    address: String,
    directory: String,
    dns_mocks: String,
    prefs: ConnectionPrefs,
) -> CoreResult<Registration> {
    on_rt(async move {
        let address = PeerAddress::parse(&address)?;
        let resolver = build_resolver(&directory, &prefs.dns_server, &dns_mocks)?;
        let probe = SocialboxClient::builder()
            .resolver(resolver)
            .client("SocialApp", env!("CARGO_PKG_VERSION"))
            .transports(parse_transports(&prefs.transport))
            .timeout(timeout_duration(prefs.timeout_secs))
            .proxy_remote(prefs.proxy_remote)
            .probe(&address)
            .await?;
        if probe.peer.is_some() || (!probe.registration_open && !probe.registration_invitation) {
            return Err(err("Registration is unavailable for this address."));
        }
        let identity = IdentityFile::generate(address);
        Ok(Registration {
            key: identity.export(None)?,
            recovery: RecoveryCode::generate().to_string(),
        })
    })
    .await
}

#[uniffi::export]
pub async fn complete_registration(
    key: Vec<u8>,
    recovery: String,
    directory: String,
    dns_mocks: String,
    prefs: ConnectionPrefs,
    questions: Arc<dyn Questions>,
) -> CoreResult<Arc<Account>> {
    on_rt(async move {
        let identity = IdentityFile::from_bytes(&key, None)?;
        let lock = lock_account(&directory, &identity.address).await?;
        let challenges = SessionChallenges::new(&identity.address, questions);
        let recovery_key = RecoveryCode::parse(&recovery)?.public_key();
        let resolver = build_resolver(&directory, &prefs.dns_server, &dns_mocks)?;
        let client = SocialboxClient::builder()
            .resolver(resolver)
            .client("SocialApp", env!("CARGO_PKG_VERSION"))
            .transports(parse_transports(&prefs.transport))
            .timeout(timeout_duration(prefs.timeout_secs))
            .proxy_remote(prefs.proxy_remote)
            .identity(identity)
            .recovery_key(recovery_key)
            .challenge_handler(challenges)
            .connect()
            .await?;
        if !client.session_info().is_some_and(|s| s.authenticated) {
            let _ = client.close_session().await;
            client.close();
            return Err(err("Registration did not complete."));
        }
        attach_new(client, &directory, lock).await
    })
    .await
}

#[uniffi::export]
pub async fn resume_session(
    bytes: Vec<u8>,
    password: String,
    directory: String,
    dns_mocks: String,
    prefs: ConnectionPrefs,
) -> CoreResult<Arc<Account>> {
    on_rt(async move {
        if password.is_empty() {
            return Err(err("Enter the device passphrase."));
        }
        let file = SessionFile::from_bytes(&bytes, Some(&password))
            .map_err(|_| err("Check the device passphrase."))?;
        let address = file
            .address
            .clone()
            .ok_or_else(|| err("Account required"))?;
        let lock = lock_account(&directory, &address).await?;
        let resolver = build_resolver(&directory, &prefs.dns_server, &dns_mocks)?;
        let client = SocialboxClient::restore(file, Some(resolver)).await?;
        client.set_proxy_remote(prefs.proxy_remote);
        let result = attach(client.clone(), &directory, lock).await;
        if result.is_err() {
            // the session is still saved on this device, so it stays open on the server for the next try
            close_history(&client).await;
            client.close();
        }
        result
    })
    .await
}

pub(crate) async fn attach_existing_history(
    client: SocialboxClient,
    lock: File,
) -> CoreResult<Arc<Account>> {
    let history = client
        .history()
        .ok_or_else(|| err("Local history is not open for this account."))?;
    register_notification_commands(&client);
    Ok(Arc::new(Account {
        inner: AccountInner {
            keeper: Arc::new(Keeper::start(client.clone(), history, lock)),
            client,
            file_refs: Arc::new(Mutex::new(HashMap::new())),
            pending_links: Arc::new(Mutex::new(HashMap::new())),
            active_transfers: Arc::default(),
        },
    }))
}

#[uniffi::export]
pub async fn open_offline_session(
    bytes: Vec<u8>,
    password: String,
    directory: String,
    dns_mocks: String,
    prefs: ConnectionPrefs,
) -> CoreResult<Arc<Account>> {
    on_rt(async move {
        if password.is_empty() {
            return Err(err("Enter the device passphrase."));
        }
        let file = SessionFile::from_bytes(&bytes, Some(&password))
            .map_err(|_| err("Check the device passphrase."))?;
        let address = file
            .address
            .clone()
            .ok_or_else(|| err("Account required"))?;
        let lock = lock_account(&directory, &address).await?;
        let resolver = build_resolver(&directory, &prefs.dns_server, &dns_mocks)?;
        let history_dir = history_directory(&directory, &address);
        let client = SocialboxClient::open(file, &history_dir, Some(resolver)).await?;
        client.set_proxy_remote(prefs.proxy_remote);
        attach_existing_history(client, lock).await
    })
    .await
}

#[uniffi::export]
pub async fn open_kept_history(
    key: Vec<u8>,
    password: String,
    directory: String,
    dns_mocks: String,
    prefs: ConnectionPrefs,
) -> CoreResult<Arc<Account>> {
    on_rt(async move {
        let identity =
            IdentityFile::from_bytes(&key, (!password.is_empty()).then_some(password.as_str()))
                .map_err(|_| err("Check the account key file and its passphrase."))?;
        let address = identity.address.clone();
        let lock = lock_account(&directory, &address).await?;
        let resolver = build_resolver(&directory, &prefs.dns_server, &dns_mocks)?;
        let history_dir = history_directory(&directory, &address);
        let client = SocialboxClient::open_kept(identity, &history_dir, Some(resolver)).await?;
        client.set_proxy_remote(prefs.proxy_remote);
        attach_existing_history(client, lock).await
    })
    .await
}

#[uniffi::export]
pub async fn probe_https(
    address: String,
    directory: String,
    dns_mocks: String,
) -> CoreResult<bool> {
    on_rt(async move {
        let address = PeerAddress::parse(&address)?;
        let resolver = build_resolver(&directory, "", &dns_mocks)?;
        let probe = SocialboxClient::builder()
            .resolver(resolver)
            .client("SocialApp", env!("CARGO_PKG_VERSION"))
            .transports(vec![TransportType::Http])
            .probe(&address)
            .await?;
        Ok(probe.peer.is_some() || probe.registration_open)
    })
    .await
}

#[uniffi::export]
pub fn inspect_portable_file(bytes: Vec<u8>, password: String) -> CoreResult<PortablePreview> {
    check_size(bytes.len())?;
    let file = PortableFile::read(&bytes, (!password.is_empty()).then_some(password.as_str()))?;
    let valid = file.check();
    let status = if valid {
        "Offline signatures valid"
    } else {
        "Signature check failed"
    };
    preview_portable(&file, status, valid)
}

#[uniffi::export]
pub async fn start_device_link(
    domain: String,
    directory: String,
    dns_mocks: String,
    prefs: ConnectionPrefs,
) -> CoreResult<Arc<PendingDeviceLink>> {
    on_rt(async move {
        let trimmed = domain.trim();
        if trimmed.is_empty() {
            return Err(err("Enter your server domain."));
        }
        let resolver = build_resolver(&directory, &prefs.dns_server, &dns_mocks)?;
        let link = DeviceLink::new(trimmed, Some(resolver)).await?;
        let code_str = link.code().to_string();
        let safety = link.safety_code();
        Ok(Arc::new(PendingDeviceLink {
            link: Arc::new(tokio::sync::Mutex::new(Some(link))),
            directory,
            dns_mocks,
            prefs,
            code_str,
            safety,
            created_at_ms: now_ms(),
        }))
    })
    .await
}

#[uniffi::export]
impl PendingDeviceLink {
    pub fn code(&self) -> String {
        self.code_str.clone()
    }

    pub fn safety_code(&self) -> String {
        self.safety.clone()
    }

    pub fn created_at(&self) -> i64 {
        self.created_at_ms
    }

    pub async fn cancel(&self) {
        let link = Arc::clone(&self.link);
        let _ = on_rt(async move {
            let mut guard = link.lock().await;
            guard.take();
            Ok(())
        })
        .await;
    }

    pub async fn poll_and_connect(
        &self,
        questions: Arc<dyn Questions>,
    ) -> CoreResult<Option<Arc<Account>>> {
        let link_slot = Arc::clone(&self.link);
        let directory = self.directory.clone();
        let dns_mocks = self.dns_mocks.clone();
        let prefs = self.prefs.clone();
        on_rt(async move {
            let linked = {
                let mut guard = link_slot.lock().await;
                let Some(active) = guard.as_ref() else {
                    return Err(err("Device linking was cancelled."));
                };
                match active.poll().await? {
                    Some(found) => {
                        guard.take();
                        found
                    }
                    None => return Ok(None),
                }
            };
            let address = linked.session.address.clone();
            let lock = lock_account(&directory, &address).await?;
            let resolver = build_resolver(&directory, &prefs.dns_server, &dns_mocks)?;
            let mut builder = SocialboxClient::builder()
                .resolver(resolver)
                .client("SocialApp", env!("CARGO_PKG_VERSION"))
                .timeout(timeout_duration(prefs.timeout_secs))
                .proxy_remote(prefs.proxy_remote)
                .linked(linked);
            let transports = parse_transports(&prefs.transport);
            if !transports.is_empty() {
                builder = builder.transports(transports);
            }
            let client = builder.connect().await?;
            let handler = SessionChallenges::new(&address, questions);
            if let Err(e) = client.complete_challenges(handler.as_ref()).await {
                let _ = client.close_session().await;
                client.close();
                return Err(e.into());
            }
            if !client.session_info().is_some_and(|s| s.authenticated) {
                let _ = client.close_session().await;
                client.close();
                return Err(err("Device linking did not complete authentication."));
            }
            let account = attach_new(client, &directory, lock).await?;
            // Request missing history from existing devices immediately after linking.
            let _ = account.inner.client.chats().sync_direct().await;
            if let Some(history) = account.inner.client.history() {
                let _ = history.check_direct_arrivals().await;
                let _ = history.check_arrivals(true).await;
                let _ = history.complete_handoffs().await;
            }
            let _ = account.inner.client.chats().complete_handoffs().await;
            Ok(Some(account))
        })
        .await
    }
}

#[uniffi::export]
impl Account {
    pub fn save_session(&self, password: String) -> CoreResult<Vec<u8>> {
        self.inner.save_session(password)
    }

    pub fn session_id(&self) -> String {
        self.inner.session_id()
    }

    pub fn connection_generation(&self) -> i64 {
        self.inner.connection_generation()
    }

    pub fn profile(&self) -> AccountProfile {
        self.inner.profile()
    }

    pub async fn disconnect(&self) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.disconnect().await }).await
    }

    pub async fn sign_out(&self) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.sign_out().await }).await
    }
}

impl AccountInner {
    pub fn save_session(&self, password: String) -> CoreResult<Vec<u8>> {
        if password.chars().count() < 12 {
            return Err(err("Choose a passphrase with at least 12 characters."));
        }
        Ok(self.client.export_session(true)?.export(Some(&password))?)
    }

    pub fn session_id(&self) -> String {
        self.client
            .session_uuid()
            .map(|u| u.to_string())
            .unwrap_or_default()
    }

    pub fn connection_generation(&self) -> i64 {
        self.client.connection_generation() as i64
    }

    pub fn profile(&self) -> AccountProfile {
        let parts = self.client.traffic().parts();
        let total_sent = parts.iter().map(|p| p.sent).sum();
        let total_received = parts.iter().map(|p| p.received).sum();
        AccountProfile {
            address: self
                .client
                .address()
                .map(|a| a.to_string())
                .unwrap_or_default(),
            domain: self.client.domain().to_owned(),
            total_sent,
            total_received,
            parts: parts
                .into_iter()
                .map(|p| TrafficPart {
                    domain: p.domain,
                    transport: format!("{:?}", p.transport),
                    sent: p.sent,
                    received: p.received,
                })
                .collect(),
        }
    }

    pub async fn disconnect(&self) -> CoreResult<()> {
        self.active_transfers.cancel("");
        self.keeper.stop().await;
        close_history(&self.client).await;
        self.client.close();
        self.keeper.release();
        Ok(())
    }

    pub async fn sign_out(&self) -> CoreResult<()> {
        self.active_transfers.cancel("");
        self.keeper.stop().await;
        close_history(&self.client).await;
        let closed = self.client.close_session().await;
        self.keeper.release();
        Ok(closed?)
    }
}
