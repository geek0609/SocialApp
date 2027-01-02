use crate::runtime::{count, device_fingerprint, err, locked, on_rt, CoreResult};
use crate::session::{attach_new, close_history, lock_account, SessionChallenges};
use crate::types::*;
use crate::{Account, AccountInner, Questions};
use rsocialbox::crypto::{safety_code as crypto_safety_code, TypedKey};
use rsocialbox::files::IdentityFile;
use rsocialbox::objects::{AccountLogEntryType, LinkCode, PeerAddress};
use rsocialbox::SocialboxClient;
use std::sync::Arc;

#[uniffi::export]
impl Account {
    pub async fn inspect_link_code(&self, code: String) -> CoreResult<PendingLinkInspection> {
        let inner = self.inner.clone();
        on_rt(async move { inner.inspect_link_code(code).await }).await
    }

    pub async fn approve_link_code(
        &self,
        code: String,
        key: Vec<u8>,
        password: String,
    ) -> CoreResult<()> {
        let inner = self.inner.clone();
        on_rt(async move { inner.approve_link_code(code, key, password).await }).await
    }

    pub fn cancel_link_inspection(&self, code: String) {
        locked(&self.inner.pending_links).remove(code.trim());
    }

    pub async fn export_identity_file(
        &self,
        key: Vec<u8>,
        password: String,
        export_password: String,
    ) -> CoreResult<Vec<u8>> {
        let inner = self.inner.clone();
        on_rt(async move {
            inner
                .export_identity_file(key, password, export_password)
                .await
        })
        .await
    }

    pub async fn replace_recovery_code_with_key(
        &self,
        key: Vec<u8>,
        password: String,
    ) -> CoreResult<String> {
        let inner = self.inner.clone();
        on_rt(async move { inner.replace_recovery_code_with_key(key, password).await }).await
    }

    pub async fn replace_recovery_code_with_old(&self, old_code: String) -> CoreResult<String> {
        let inner = self.inner.clone();
        on_rt(async move { inner.replace_recovery_code_with_old(old_code).await }).await
    }

    pub async fn preview_recovery(&self, code: String) -> CoreResult<RecoveryPreview> {
        let inner = self.inner.clone();
        on_rt(async move { inner.preview_recovery(code).await }).await
    }

    #[allow(clippy::too_many_arguments)]
    pub async fn recover_same_server(
        &self,
        code: String,
        key: Vec<u8>,
        password: String,
        seal_password: String,
        override_from: Option<i64>,
        revoke_fingerprints: Vec<String>,
        directory: String,
        questions: Arc<dyn Questions>,
    ) -> CoreResult<AccountTransitionResult> {
        let inner = self.inner.clone();
        on_rt(async move {
            inner
                .recover_same_server(
                    code,
                    key,
                    password,
                    seal_password,
                    override_from,
                    revoke_fingerprints,
                    directory,
                    questions,
                )
                .await
        })
        .await
    }

    #[allow(clippy::too_many_arguments)]
    pub async fn recover_to_new_server(
        &self,
        code: String,
        key: Vec<u8>,
        password: String,
        seal_password: String,
        new_address: String,
        override_from: Option<i64>,
        revoke_fingerprints: Vec<String>,
        directory: String,
        questions: Arc<dyn Questions>,
    ) -> CoreResult<AccountTransitionResult> {
        let inner = self.inner.clone();
        on_rt(async move {
            inner
                .recover_to_new_server(
                    code,
                    key,
                    password,
                    seal_password,
                    new_address,
                    override_from,
                    revoke_fingerprints,
                    directory,
                    questions,
                )
                .await
        })
        .await
    }

    pub async fn move_account(
        &self,
        key: Vec<u8>,
        password: String,
        seal_password: String,
        new_address: String,
        directory: String,
        questions: Arc<dyn Questions>,
    ) -> CoreResult<AccountTransitionResult> {
        let inner = self.inner.clone();
        on_rt(async move {
            inner
                .move_account(
                    key,
                    password,
                    seal_password,
                    new_address,
                    directory,
                    questions,
                )
                .await
        })
        .await
    }

    pub async fn rotate_account_key(
        &self,
        key: Vec<u8>,
        password: String,
        seal_password: String,
        new_account_password: String,
    ) -> CoreResult<Vec<u8>> {
        let inner = self.inner.clone();
        on_rt(async move {
            inner
                .rotate_account_key(key, password, seal_password, new_account_password)
                .await
        })
        .await
    }

    pub async fn rotate_root_secret(&self) -> CoreResult<i64> {
        let inner = self.inner.clone();
        on_rt(async move { inner.rotate_root_secret().await }).await
    }
}

impl AccountInner {
    fn load_matching_identity(&self, key: &[u8], password: &str) -> CoreResult<IdentityFile> {
        let identity = IdentityFile::from_bytes(key, (!password.is_empty()).then_some(password))
            .map_err(|_| err("Check the account key file and its passphrase."))?;
        if self.client.address() != Some(&identity.address) {
            return Err(err("Choose the current account’s identity key."));
        }
        Ok(identity)
    }

    pub async fn inspect_link_code(&self, code: String) -> CoreResult<PendingLinkInspection> {
        let trimmed = code.trim();
        let parsed = LinkCode::parse(trimmed)?;
        let req = self.client.read_link(&parsed).await?;
        let safety = crypto_safety_code(&req.identity_key.to_string());
        let fp = device_fingerprint(&req.identity_key);
        let domain = parsed.domain.clone();
        {
            let mut map = locked(&self.pending_links);
            if map.len() >= 64 && !map.contains_key(trimmed) {
                map.clear();
            }
            map.insert(trimmed.to_owned(), (parsed, req));
        }
        Ok(PendingLinkInspection {
            code: trimmed.to_owned(),
            domain,
            safety_code: safety,
            identity_fingerprint: fp,
        })
    }

    pub async fn approve_link_code(
        &self,
        code: String,
        key: Vec<u8>,
        password: String,
    ) -> CoreResult<()> {
        let identity = self.load_matching_identity(&key, &password)?;
        let trimmed = code.trim();
        let cached = locked(&self.pending_links).remove(trimmed);
        let (parsed, req) = match cached {
            Some(entry) => entry,
            None => {
                let parsed = LinkCode::parse(trimmed)?;
                let req = self.client.read_link(&parsed).await?;
                (parsed, req)
            }
        };
        self.client.link_device(&identity, &parsed, &req).await?;
        let _ = self.client.chats().answer_handoffs().await;
        if let Some(history) = self.client.history() {
            let _ = history.answer_handoffs().await;
        }
        Ok(())
    }

    pub async fn export_identity_file(
        &self,
        key: Vec<u8>,
        password: String,
        export_password: String,
    ) -> CoreResult<Vec<u8>> {
        let identity = self.load_matching_identity(&key, &password)?;
        let exported = self.client.export_identity(identity).await?;
        let pass = (!export_password.is_empty()).then_some(export_password.as_str());
        Ok(exported.export(pass)?)
    }

    pub async fn replace_recovery_code_with_key(
        &self,
        key: Vec<u8>,
        password: String,
    ) -> CoreResult<String> {
        let identity = self.load_matching_identity(&key, &password)?;
        let code = self.client.moving().set_recovery_key(&identity).await?;
        Ok(code.to_string())
    }

    pub async fn replace_recovery_code_with_old(&self, old_code: String) -> CoreResult<String> {
        let code = self
            .client
            .moving()
            .replace_recovery_key(old_code.trim())
            .await?;
        Ok(code.to_string())
    }

    pub async fn preview_recovery(&self, code: String) -> CoreResult<RecoveryPreview> {
        let plan = self.client.moving().plan_recovery(code.trim()).await?;
        let current_key = self.client.identity_key().map(|k| k.public_key().clone());
        let mut sessions: Vec<DeviceInfo> = plan
            .state
            .active_sessions()
            .map(|s| DeviceInfo {
                fingerprint: device_fingerprint(&s.signing_key),
                added: s.added,
                current: current_key.as_ref() == Some(&s.signing_key),
            })
            .collect();
        sessions.sort_by_key(|s| (!s.current, std::cmp::Reverse(s.added)));
        let undoable = plan
            .undoable
            .into_iter()
            .map(|e| {
                let kind = match e.kind {
                    AccountLogEntryType::RecoveryKeySet => "Recovery key changed",
                    AccountLogEntryType::Move => "Account moved",
                    AccountLogEntryType::AccountKeyRotate => "Account key rotated",
                    _ => "Account log change",
                };
                UndoableChangeItem {
                    seq: e.seq,
                    kind: kind.into(),
                    address: e.address.to_string(),
                    time: e.time,
                }
            })
            .collect();
        Ok(RecoveryPreview {
            address: plan.state.address().to_string(),
            origin: plan.state.origin().to_string(),
            current_seq: plan.state.seq(),
            replaced_at: plan.replaced_at,
            undoable,
            active_sessions: sessions,
        })
    }

    async fn resolve_revoke_keys(&self, fingerprints: &[String]) -> CoreResult<Vec<TypedKey>> {
        if fingerprints.is_empty() {
            return Ok(Vec::new());
        }
        let state = self.client.fetch_own_state().await?;
        let mut out = Vec::new();
        for fp in fingerprints {
            let matched = state
                .active_sessions()
                .find(|s| device_fingerprint(&s.signing_key) == *fp)
                .ok_or_else(|| {
                    err("One of the selected sessions is no longer active. Refresh and try again.")
                })?;
            out.push(matched.signing_key.clone());
        }
        Ok(out)
    }

    async fn finish_transition(
        &self,
        new_client: SocialboxClient,
        identity: IdentityFile,
        seal_password: String,
        directory: String,
    ) -> CoreResult<AccountTransitionResult> {
        let new_address = new_client
            .address()
            .cloned()
            .unwrap_or_else(|| identity.address.clone());
        let exported = new_client
            .export_identity(identity.clone())
            .await
            .unwrap_or(identity);
        let pass = (!seal_password.is_empty()).then_some(seal_password.as_str());
        let identity_key = exported.export(pass)?;

        // Release old history, active transfers and directory locks before opening the transitioned account.
        self.active_transfers.cancel("");
        self.keeper.stop().await;
        close_history(&self.client).await;
        self.client.close();
        self.keeper.release();

        let lock = match lock_account(&directory, &new_address).await {
            Ok(lock) => lock,
            Err(e) => {
                new_client.close();
                return Err(e);
            }
        };
        let account = attach_new(new_client.clone(), &directory, lock).await?;

        // Reconcile sync state, contacts, relationships, active sessions, files and history on the transitioned account.
        let _ = new_client.sync().pull().await;
        let _ = new_client.contacts().check_relationships(true).await;
        let reconciled_contacts = new_client
            .contacts()
            .list()
            .await
            .map(|c| count(c.len()))
            .unwrap_or(0);
        let reconciled_sessions = new_client
            .fetch_own_state()
            .await
            .map(|st| count(st.active_sessions().count()))
            .unwrap_or(1);
        let _ = new_client.files().list_entries().await;
        let _ = new_client.chats().sync_direct().await;
        let _ = new_client.chats().complete_handoffs().await;
        if let Some(history) = new_client.history() {
            let _ = history.complete_handoffs().await;
        }

        Ok(AccountTransitionResult {
            account,
            identity_key,
            new_address: new_address.to_string(),
            reconciled_contacts,
            reconciled_sessions,
        })
    }

    #[allow(clippy::too_many_arguments)]
    pub async fn recover_same_server(
        &self,
        code: String,
        key: Vec<u8>,
        password: String,
        seal_password: String,
        override_from: Option<i64>,
        revoke_fingerprints: Vec<String>,
        directory: String,
        questions: Arc<dyn Questions>,
    ) -> CoreResult<AccountTransitionResult> {
        let identity =
            IdentityFile::from_bytes(&key, (!password.is_empty()).then_some(password.as_str()))
                .map_err(|_| err("Check the account key file and its passphrase."))?;
        let revoke = self.resolve_revoke_keys(&revoke_fingerprints).await?;
        let override_idx = match override_from {
            Some(v) if v < 0 => return Err(err("Invalid recovery rollback sequence.")),
            Some(v) => {
                Some(usize::try_from(v).map_err(|_| err("Invalid recovery rollback sequence."))?)
            }
            None => None,
        };
        let addr = self
            .client
            .address()
            .cloned()
            .unwrap_or_else(|| identity.address.clone());
        let handler = SessionChallenges::new(&addr, questions);
        let recovered = self
            .client
            .moving()
            .recover_here(
                code.trim(),
                &identity,
                override_idx,
                &revoke,
                Some(handler.as_ref()),
            )
            .await?;
        self.finish_transition(
            recovered.client,
            recovered.identity,
            seal_password,
            directory,
        )
        .await
    }

    #[allow(clippy::too_many_arguments)]
    pub async fn recover_to_new_server(
        &self,
        code: String,
        key: Vec<u8>,
        password: String,
        seal_password: String,
        new_address: String,
        override_from: Option<i64>,
        revoke_fingerprints: Vec<String>,
        directory: String,
        questions: Arc<dyn Questions>,
    ) -> CoreResult<AccountTransitionResult> {
        let identity =
            IdentityFile::from_bytes(&key, (!password.is_empty()).then_some(password.as_str()))
                .map_err(|_| err("Check the account key file and its passphrase."))?;
        let target = PeerAddress::parse(new_address.trim())?;
        if self
            .client
            .address()
            .is_some_and(|a| a.domain() == target.domain())
        {
            return Err(err("Choose an address on a different server."));
        }
        let revoke = self.resolve_revoke_keys(&revoke_fingerprints).await?;
        let override_idx = match override_from {
            Some(v) if v < 0 => return Err(err("Invalid recovery rollback sequence.")),
            Some(v) => {
                Some(usize::try_from(v).map_err(|_| err("Invalid recovery rollback sequence."))?)
            }
            None => None,
        };
        let handler = SessionChallenges::new(&target, questions);
        let recovered = self
            .client
            .moving()
            .recover(
                code.trim(),
                &identity,
                target,
                override_idx,
                &revoke,
                handler,
            )
            .await?;
        self.finish_transition(
            recovered.client,
            recovered.identity,
            seal_password,
            directory,
        )
        .await
    }

    pub async fn move_account(
        &self,
        key: Vec<u8>,
        password: String,
        seal_password: String,
        new_address: String,
        directory: String,
        questions: Arc<dyn Questions>,
    ) -> CoreResult<AccountTransitionResult> {
        let identity = self.load_matching_identity(&key, &password)?;
        let target = PeerAddress::parse(new_address.trim())?;
        if identity.address.domain() == target.domain() {
            return Err(err("Choose an address on a different server."));
        }
        let handler = SessionChallenges::new(&target, questions);
        let moved_identity = identity.moved_to(target.clone());
        let moved_client = self
            .client
            .moving()
            .move_to(&identity, target, handler)
            .await?;
        self.finish_transition(moved_client, moved_identity, seal_password, directory)
            .await
    }

    pub async fn rotate_account_key(
        &self,
        key: Vec<u8>,
        password: String,
        seal_password: String,
        current_account_password: String,
    ) -> CoreResult<Vec<u8>> {
        let current = self.load_matching_identity(&key, &password)?;
        let next = current.next();
        self.client.rotate_account_key(&current, &next).await?;
        // Key rotation is irreversible once accepted on the server; never discard `next`
        // if password re-keying fails afterward.
        if !current_account_password.is_empty() {
            let _ = self
                .client
                .renew_password(&current_account_password, &current)
                .await;
        }
        let exported = self
            .client
            .export_identity(next.clone())
            .await
            .unwrap_or(next);
        let pass = (!seal_password.is_empty()).then_some(seal_password.as_str());
        Ok(exported.export(pass)?)
    }

    pub async fn rotate_root_secret(&self) -> CoreResult<i64> {
        let head = self.client.rotate_root_secret(&[]).await?;
        Ok(head.seq)
    }
}
