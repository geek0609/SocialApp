use super::*;
use crate::bots::BotCommandItem;
use rsocialbox::client::{Bots, ChallengeHandler};
use rsocialbox::files::IdentityFile;
use rsocialbox::objects::{Challenge, SessionFlag};
use rsocialbox::protocol::now_ms;
use rsocialbox::BoxFuture;
use std::fs::File;
use std::path::Path;

struct Answers(Mutex<Vec<&'static str>>, Mutex<Vec<(QuestionKind, bool)>>);

#[async_trait::async_trait]
impl Questions for Answers {
    async fn answer(&self, question: ServerQuestion) -> Option<String> {
        match question.kind {
            QuestionKind::Document => return Some(String::new()),
            QuestionKind::ProfileField => return Some("Test User".to_owned()),
            _ => {}
        }
        locked(&self.1).push((question.kind, question.refused));
        locked(&self.0).pop().map(str::to_owned)
    }
}

fn answers(last_first: &[&'static str]) -> Arc<Answers> {
    Arc::new(Answers(Mutex::new(last_first.to_vec()), Mutex::default()))
}

#[test]
#[ignore = "needs the test servers"]
fn portable_backup_preserves_records_beyond_display_limits() {
    use rsocialbox::files::archive::ArchiveRecord;

    let mocks = std::env::var("SOCIALBOX_E2E_DNS_MOCKS").unwrap();
    assert!(Path::new(&mocks).is_file());
    let root = tempfile::tempdir().unwrap();
    let path = |name: &str| root.path().join(name).to_string_lossy().into_owned();
    let pass = "portable backup test";
    let rt = runtime();
    let owner = rt.block_on(async {
        let new = prepare_registration(
            format!("history{}@coffee.com", now_ms()),
            path("original"),
            mocks.clone(),
            ConnectionPrefs::default(),
        )
        .await
        .unwrap();
        complete_registration(
            new.key,
            new.recovery,
            path("original"),
            mocks.clone(),
            ConnectionPrefs::default(),
            answers(&[]),
        )
        .await
        .unwrap()
    });
    // Separate fixture archives keep synthetic records out of the live event streams.
    let streams = [("public-test", 501_i64), ("direct-test", 5001_i64)];
    let history = owner.inner.client.history().unwrap();
    for (name, count) in streams {
        for i in 1..=count {
            let record = ArchiveRecord::of(&format!("entry-{i}"), name, i, &i).unwrap();
            history.append(name, record, vec![]).unwrap();
        }
    }
    drop(history);
    let target = path("full.sbbackup");
    let saved = owner
        .write_backup_file(target.clone(), pass.into())
        .unwrap();
    for (name, _) in streams {
        assert!(saved.archives.iter().any(|s| s == name));
    }
    rt.block_on(owner.disconnect()).unwrap();
    let backup = backups::open_backup_file(target.clone(), path(""), pass.into()).unwrap();
    let restored = rt
        .block_on(resume_session(
            backup.session_bytes().unwrap(),
            pass.into(),
            path("restored"),
            mocks,
            ConnectionPrefs::default(),
        ))
        .unwrap();
    assert!(backup.merge(restored.clone(), pass.into()).unwrap() >= 5502);
    assert_eq!(backup.merge(restored.clone(), pass.into()).unwrap(), 0);
    let history = restored.inner.client.history().unwrap();
    for (name, count) in streams {
        history
            .with_archive(name, |archive| {
                let records = archive.latest()?;
                assert_eq!(records.len(), count as usize);
                for i in [1, count] {
                    assert_eq!(
                        archive
                            .get(&format!("entry-{i}"))?
                            .unwrap()
                            .object::<i64>()?,
                        Some(i)
                    );
                }
                Ok(())
            })
            .unwrap();
    }
    drop(history);
    rt.block_on(restored.sign_out()).unwrap();
    let file = File::options().write(true).open(&target).unwrap();
    file.set_len(file.metadata().unwrap().len() - 1).unwrap();
    drop(file);
    assert!(backups::open_backup_file(target, path(""), pass.into()).is_err());
}

struct PingBot;

impl rsocialbox::BotHandler for PingBot {
    fn on_command(
        &self,
        command: rsocialbox::client::bot::BotCommandCall,
    ) -> rsocialbox::BoxFuture<'_, rsocialbox::Result<()>> {
        Box::pin(async move {
            if command.name == "ping" {
                command
                    .reply(&format!("pong {}", command.arguments))
                    .await?;
            }
            Ok(())
        })
    }
}

async fn expect_pong(account: &Account, chat: &str, argument: &str) {
    let reply = format!("pong {argument}");
    tokio::time::timeout(std::time::Duration::from_secs(45), async {
        loop {
            let messages = account.messages(chat.to_owned()).await.unwrap();
            if messages.iter().any(|m| !m.mine && m.text == reply) {
                break;
            }
            tokio::time::sleep(std::time::Duration::from_millis(500)).await;
        }
    })
    .await
    .unwrap_or_else(|_| panic!("bot did not send {reply}"));
}

#[test]
#[ignore = "needs the test servers"]
fn bot_answers_direct_commands_across_a_disconnect() {
    let mocks = std::env::var("SOCIALBOX_E2E_DNS_MOCKS").expect("missing test resolver");
    assert!(std::path::Path::new(&mocks).is_file());
    let root = tempfile::tempdir().unwrap();
    let dir = root.path().join("owner").to_string_lossy().into_owned();
    let stamp = now_ms();
    runtime().block_on(async {
        let prefs = ConnectionPrefs::default();
        let new = prepare_registration(
            format!("owner{stamp}@coffee.com"),
            dir.clone(),
            mocks.clone(),
            prefs.clone(),
        )
        .await
        .unwrap();
        let owner = complete_registration(
            new.key,
            new.recovery,
            dir,
            mocks.clone(),
            prefs,
            answers(&[]),
        )
        .await
        .unwrap();
        let password = "test bot key";
        let created = owner
            .create_bot(format!("ping{stamp}bot"), "Ping".into(), password.into())
            .await
            .unwrap();
        let address = created.bot.address;
        owner
            .bot_set_features(address.clone(), vec!["direct_chats".into()])
            .await
            .unwrap();
        owner
            .bot_set_commands(
                address.clone(),
                vec![BotCommandItem {
                    command: "ping".into(),
                    description: "Reply with pong".into(),
                }],
            )
            .await
            .unwrap();
        let key = Bots::load(&created.key, Some(password)).unwrap();
        let bot = rsocialbox::SocialboxBot::builder(key, PingBot)
            .resolver(build_resolver("", "", &mocks).unwrap())
            .history(root.path().join("bot"))
            .start()
            .await
            .unwrap();
        let chat = owner.start_chat(address.clone()).await.unwrap().id;
        owner
            .send_text(chat.clone(), "/ping online".into(), String::new())
            .await
            .unwrap();
        expect_pong(&owner, &chat, "online").await;

        let connection = bot.client();
        connection.close();
        assert!(!connection.is_connected());
        owner
            .send_text(chat.clone(), "/ping missed".into(), String::new())
            .await
            .unwrap();
        expect_pong(&owner, &chat, "missed").await;
        assert!(bot.client().is_connected());
        owner
            .send_text(chat.clone(), "/ping back".into(), String::new())
            .await
            .unwrap();
        expect_pong(&owner, &chat, "back").await;
        bot.close().await;
        owner.delete_bot(address).await.unwrap();
        owner.sign_out().await.unwrap();
    });
}

/// Run it with `--ignored` and SOCIALBOX_E2E_DNS_MOCKS set.
#[test]
#[ignore = "needs the test servers"]
fn account_password_is_asked_for_until_it_is_right() {
    let mocks =
        std::env::var("SOCIALBOX_E2E_DNS_MOCKS").expect("SOCIALBOX_E2E_DNS_MOCKS is not set");
    let directory = std::env::temp_dir().join(format!("socialapp-password-{}", std::process::id()));
    let dir = directory.to_string_lossy().into_owned();
    let address = format!("pass{}@coffee.com", std::process::id());
    runtime().block_on(async {
        let new = prepare_registration(
            address,
            dir.clone(),
            mocks.clone(),
            ConnectionPrefs::default(),
        )
        .await
        .unwrap();
        let none = answers(&[]);
        let account = complete_registration(
            new.key.clone(),
            new.recovery,
            dir.clone(),
            mocks.clone(),
            ConnectionPrefs::default(),
            none.clone(),
        )
        .await
        .unwrap();
        assert!(account.inner.client.set_password("right").await.unwrap());
        account.sign_out().await.unwrap();

        let asked = answers(&["right", "wrong"]);
        let account = sign_in(
            new.key.clone(),
            String::new(),
            dir.clone(),
            mocks.clone(),
            ConnectionPrefs::default(),
            asked.clone(),
        )
        .await
        .unwrap();
        assert_eq!(
            *locked(&asked.1),
            [
                (QuestionKind::Password, false),
                (QuestionKind::Password, true)
            ]
        );
        account.sign_out().await.unwrap();
        assert!(sign_in(
            new.key,
            String::new(),
            dir,
            mocks,
            ConnectionPrefs::default(),
            answers(&[]),
        )
        .await
        .is_err());
    });
    let _ = std::fs::remove_dir_all(directory);
}

struct InviteAnswers(String);

#[async_trait::async_trait]
impl Questions for InviteAnswers {
    async fn answer(&self, question: ServerQuestion) -> Option<String> {
        match question.kind {
            QuestionKind::Document => Some(String::new()),
            QuestionKind::Invitation => Some(self.0.clone()),
            QuestionKind::ProfileField => Some("Alice".to_owned()),
            _ => None,
        }
    }
}

#[test]
#[ignore = "needs the test servers"]
fn cross_server_move_to_teapot_reconciles_contacts() {
    use rsocialbox::client::SessionIdentity;
    use rsocialbox::crypto::{KexKeyPair, SigningKeyPair};

    let mocks =
        std::env::var("SOCIALBOX_E2E_DNS_MOCKS").expect("SOCIALBOX_E2E_DNS_MOCKS is not set");
    let root = std::env::temp_dir().join(format!("socialapp-move-{}", now_ms()));
    let dir_alice = root.join("alice").to_string_lossy().into_owned();
    let dir_bob = root.join("bob").to_string_lossy().into_owned();
    let dir_moved = root.join("moved").to_string_lossy().into_owned();
    let dir_admin = root.join("admin").to_string_lossy().into_owned();
    let stamp = now_ms();
    let alice_addr = format!("mva{stamp}@coffee.com");
    let bob_addr = format!("mvb{stamp}@coffee.com");
    let moved_addr = format!("mvt{stamp}@teapot.com");

    runtime().block_on(async {
        // Mint a teapot.com test invitation via the isolated test administrator
        let resolver = build_resolver(&dir_admin, "", &mocks).unwrap();
        let seed = |purpose: &str| {
            rsocialbox::crypto::hash(
                format!("socialbox test administrator teapot.com {purpose}").as_bytes(),
            )
        };
        let admin_addr = PeerAddress::new("keeper", "teapot.com").unwrap();
        let mut admin_id = IdentityFile::generate(admin_addr.clone());
        admin_id.account_key = SigningKeyPair::from_seed(&seed("account"));
        let admin_pw = "the keeper of the test servers";
        let connect_admin = || {
            let r = resolver.clone();
            let id = admin_id.clone();
            let a = admin_addr.clone();
            async move {
                struct Pw(&'static str);
                impl ChallengeHandler for Pw {
                    fn answer<'a>(&'a self, ch: &'a Challenge) -> BoxFuture<'a, Option<String>> {
                        let pw = self.0;
                        Box::pin(async move {
                            match ch.flag {
                                SessionFlag::VerPassword | SessionFlag::SetPassword => {
                                    Some(pw.to_owned())
                                }
                                SessionFlag::SetDisplayName => Some("Keeper".to_owned()),
                                SessionFlag::VerPrivacyPolicy
                                | SessionFlag::VerTermsOfService
                                | SessionFlag::VerCommunityGuidelines => Some(String::new()),
                                _ => None,
                            }
                        })
                    }
                }
                SocialboxClient::builder()
                    .resolver(r)
                    .identity(id)
                    .session(SessionIdentity {
                        address: a,
                        signing_key: SigningKeyPair::from_seed(&seed("session")),
                        kex_key: KexKeyPair::from_seed(&seed("encryption")),
                    })
                    .recovery_key(
                        SigningKeyPair::from_seed(&seed("recovery"))
                            .public_key()
                            .clone(),
                    )
                    .challenge_handler(Arc::new(Pw(admin_pw)))
                    .connect()
                    .await
                    .unwrap()
            }
        };
        let mut keeper = connect_admin().await;
        if !keeper.management().is_available().await.unwrap() {
            keeper.set_password(admin_pw).await.unwrap();
            keeper.close();
            keeper = connect_admin().await;
        }
        let invite = keeper
            .invitations()
            .create(Some(1), None)
            .await
            .unwrap()
            .code;
        keeper.close();

        // Register Alice & Bob on coffee.com, add Bob as Alice's contact
        let default_q: Arc<dyn Questions> = Arc::new(InviteAnswers(String::new()));
        let alice_reg = prepare_registration(
            alice_addr.clone(),
            dir_alice.clone(),
            mocks.clone(),
            ConnectionPrefs::default(),
        )
        .await
        .unwrap();
        let bob_reg = prepare_registration(
            bob_addr.clone(),
            dir_bob.clone(),
            mocks.clone(),
            ConnectionPrefs::default(),
        )
        .await
        .unwrap();
        let alice = complete_registration(
            alice_reg.key.clone(),
            alice_reg.recovery,
            dir_alice.clone(),
            mocks.clone(),
            ConnectionPrefs::default(),
            default_q.clone(),
        )
        .await
        .unwrap();
        let bob = complete_registration(
            bob_reg.key,
            bob_reg.recovery,
            dir_bob.clone(),
            mocks.clone(),
            ConnectionPrefs::default(),
            default_q,
        )
        .await
        .unwrap();
        alice.set_discoverable(true).await.unwrap();
        bob.set_discoverable(true).await.unwrap();
        // Exchange mutual contacts so both sides hold each other before the move
        alice.request_contact(bob_addr.clone()).await.unwrap();
        let bob_reqs = bob.mailbox("All".into()).await.unwrap();
        for m in bob_reqs {
            if bob
                .open_mail(m.id.clone())
                .await
                .is_ok_and(|d| d.kind == "contact_request")
            {
                bob.answer_invite(m.id, true).await.unwrap();
                break;
            }
        }
        bob.request_contact(alice_addr.clone()).await.unwrap();
        let alice_reqs = alice.mailbox("All".into()).await.unwrap();
        for m in alice_reqs {
            if alice
                .open_mail(m.id.clone())
                .await
                .is_ok_and(|d| d.kind == "contact_request")
            {
                alice.answer_invite(m.id, true).await.unwrap();
                break;
            }
        }

        // Move Alice from coffee.com -> teapot.com using Account::move_account
        let move_q: Arc<dyn Questions> = Arc::new(InviteAnswers(invite));
        let moved = alice
            .move_account(
                alice_reg.key,
                String::new(),
                String::new(),
                moved_addr.clone(),
                dir_moved,
                move_q,
            )
            .await
            .unwrap();
        assert_eq!(moved.new_address, moved_addr);
        assert_eq!(moved.account.profile().address, moved_addr);
        assert!(moved.reconciled_contacts >= 1);
        assert!(!moved.identity_key.is_empty());
        let contacts = moved.account.contacts().await.unwrap();
        assert!(contacts.iter().any(|c| c.address == bob_addr));
        moved.account.set_discoverable(true).await.unwrap();

        // Bob reconciles Alice's verified move via contacts().resolve_fresh(..., true)
        let bob_sees = bob
            .inner
            .client
            .contacts()
            .resolve_fresh(&PeerAddress::parse(&alice_addr).unwrap(), true)
            .await
            .unwrap();
        assert_eq!(bob_sees.address().to_string(), moved_addr);

        moved.account.sign_out().await.unwrap();
        bob.sign_out().await.unwrap();
    });
    let _ = std::fs::remove_dir_all(root);
}
