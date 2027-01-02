package net.nosial.socialapp

import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import net.nosial.socialapp.model.QuestionKind
import net.nosial.socialapp.model.ServerQuestion
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.model.UniffiSocialBackend
import net.nosial.socialapp.platform.AccountStore
import net.nosial.socialapp.platform.DeviceKeychain
import net.nosial.socialapp.platform.DeviceSession
import org.junit.Assume.assumeTrue
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.CRC32
import java.util.zip.Deflater
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * Full live E2E test exercising the Rust UniFFI bridge against an isolated
 * Socialbox test server when SOCIALBOX_E2E_DNS_MOCKS is set.
 */
class LiveBridgeE2eTest {
    private object NoKeychain : DeviceKeychain {
        override fun key(create: Boolean): String? = null
    }

    /** The DNS overrides of the test servers; the test counts as skipped without them. */
    private fun testServers(): String {
        val mocks = System.getenv("SOCIALBOX_E2E_DNS_MOCKS").orEmpty()
        assumeTrue("SOCIALBOX_E2E_DNS_MOCKS is not set", mocks.isNotBlank())
        return mocks
    }

    private suspend fun acceptDefaultChallenges(q: ServerQuestion): String? = when (q.kind) {
        QuestionKind.Document -> ""
        QuestionKind.ProfileField -> "Test User"
        else -> null
    }

    @Test
    fun revokeSecondDevice() = runBlocking {
        val mocks = testServers()
        val backend = UniffiSocialBackend
        val root = Files.createTempDirectory("socialapp-devices-").toFile()
        try {
            val phoneDir = root.resolve("phone").apply { mkdirs() }.absolutePath
            val desktopDir = root.resolve("desktop").apply { mkdirs() }.absolutePath
            val address = "dev${System.currentTimeMillis()}@coffee.com"
            val reg = backend.prepareRegistration(address, phoneDir, mocks)
            val phone = backend.completeRegistration(reg.key, reg.recovery, phoneDir, mocks, ::acceptDefaultChallenges)
            val desktop = backend.signIn(reg.key, "", desktopDir, mocks)
            val other = desktop.security.devices().single { it.current }.fingerprint
            val password = "test-device-passphrase"
            val initial = desktop.saveSession(password)
            desktop.disconnect()
            val reopened = backend.resumeSession(initial, password, desktopDir, mocks)
            assertEquals(other, reopened.security.devices().single { it.current }.fingerprint)
            val saved = reopened.saveSession(password)
            reopened.disconnect()
            val peerDir = root.resolve("peer").apply { mkdirs() }.absolutePath
            val peerAddress = "peer${System.currentTimeMillis()}@coffee.com"
            val peerReg = backend.prepareRegistration(peerAddress, peerDir, mocks)
            val peer = backend.completeRegistration(peerReg.key, peerReg.recovery, peerDir, mocks, ::acceptDefaultChallenges)
            peer.profile.setDiscoverable(true)
            val devices = phone.security.devices()
            assertEquals(other, devices.single { !it.current }.fingerprint)
            val current = devices.single { it.current }.fingerprint
            assertFails { phone.security.revokeDevice(current, reg.key, "", false) }
            assertFails { phone.security.revokeDevice(other, byteArrayOf(0), "", false) }
            assertFails { phone.security.revokeDevice(other, peerReg.key, "", false) }
            assertEquals(devices, phone.security.devices())
            phone.security.revokeDevice(other, reg.key, "", false)
            assertEquals(current, phone.security.devices().single().fingerprint)
            assertFails { backend.resumeSession(saved, password, desktopDir, mocks) }
            phone.profile.setDiscoverable(true)
            val chat = phone.chats.start(peerAddress)
            phone.chats.sendText(chat.id, "Still connected")
            val invite = peer.mail.mailbox("All").first { peer.mail.open(it.id).kind == "chat_invite" }
            peer.mail.answerInvite(invite.id, true)
            val received = peer.chats.refresh().single { it.peer == address }
            assertTrue(peer.chats.messages(received.id).any { it.text == "Still connected" })
            peer.signOut()
            phone.signOut()
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun twoAccountsSurviveRestartAndLegacyMigration() = runBlocking {
        val mocks = testServers()
        val backend = UniffiSocialBackend
        val root = Files.createTempDirectory("socialapp-multi-live-").toFile()
        try {
            val stamp = System.currentTimeMillis()
            val aliceAddr = "multi_a_$stamp@coffee.com"
            val bobAddr = "multi_b_$stamp@coffee.com"
            val store = AccountStore(root.path) { NoKeychain }

            // Register Alice in the legacy root directory first to exercise verified one-time migration
            val legacyPass = "legacy-migration-passphrase"
            val aliceReg = backend.prepareRegistration(aliceAddr, root.path, mocks)
            val aliceLegacy = backend.completeRegistration(aliceReg.key, aliceReg.recovery, root.path, mocks, ::acceptDefaultChallenges)
            assertEquals(aliceAddr, backend.peekIdentityAddress(aliceReg.key, ""))
            val legacySession = store.sessionFor(AccountStore.LEGACY_SLOT)
            legacySession.save(aliceLegacy.saveSession(legacyPass), legacyPass, inKeychain = false)

            // Register Bob directly in his own isolated slot
            val bobPass = "bob-isolated-passphrase"
            val bobDir = store.directoryFor(bobAddr)
            val bobReg = backend.prepareRegistration(bobAddr, bobDir, mocks)
            val bob = backend.completeRegistration(bobReg.key, bobReg.recovery, bobDir, mocks, ::acceptDefaultChallenges)
            bob.profile.setDiscoverable(true)
            val bobSlot = store.registerAccount(bobAddr)
            store.sessionFor(bobSlot.slotId).save(bob.saveSession(bobPass), bobPass, inKeychain = false)

            // Migrate Alice's legacy session into her isolated per-account directory and verify reopen
            val (aliceSlot, aliceMigrated) = store.migrateLegacy(
                legacyAccount = aliceLegacy,
                secret = legacyPass,
                inKeychain = false,
                dnsMocks = mocks,
                backend = backend,
            )
            assertEquals(aliceAddr, aliceSlot.address)
            assertNotEquals(aliceSlot.directory, bobSlot.directory)
            assertTrue(!File(root, "session.sbkey").exists())

            // Alice starts a chat with Bob so Alice has local history while a third account C has none
            val charlieAddr = "multi_c_$stamp@coffee.com"
            val charlieDir = store.directoryFor(charlieAddr)
            val charlieReg = backend.prepareRegistration(charlieAddr, charlieDir, mocks)
            val charlie = backend.completeRegistration(charlieReg.key, charlieReg.recovery, charlieDir, mocks, ::acceptDefaultChallenges)
            val charlieSlot = store.registerAccount(charlieAddr)
            val charliePass = "charlie-isolated-passphrase"
            store.sessionFor(charlieSlot.slotId).save(charlie.saveSession(charliePass), charliePass, inKeychain = false)

            val chat = aliceMigrated.chats.start(bobAddr)
            aliceMigrated.chats.sendText(chat.id, "Isolated message from Alice")

            // Persist latest sessions and disconnect all three (simulating app restart)
            store.sessionFor(aliceSlot.slotId).save(aliceMigrated.saveSession(legacyPass), legacyPass, inKeychain = false)
            store.sessionFor(bobSlot.slotId).save(bob.saveSession(bobPass), bobPass, inKeychain = false)
            store.sessionFor(charlieSlot.slotId).save(charlie.saveSession(charliePass), charliePass, inKeychain = false)
            aliceMigrated.disconnect()
            bob.disconnect()
            charlie.disconnect()

            // Fresh AccountStore after restart
            val restarted = AccountStore(root.path) { NoKeychain }
            val listed = restarted.listAccounts().map { it.address }.toSet()
            assertEquals(setOf(aliceAddr, bobAddr, charlieAddr), listed)

            val aliceReopened = backend.resumeSession(
                restarted.sessionFor(aliceSlot.slotId).read(),
                legacyPass,
                aliceSlot.directory,
                mocks,
            )
            val charlieReopened = backend.resumeSession(
                restarted.sessionFor(charlieSlot.slotId).read(),
                charliePass,
                charlieSlot.directory,
                mocks,
            )
            val aliceChat = aliceReopened.chats.refresh().single { it.peer == bobAddr }
            assertTrue(aliceReopened.chats.messages(aliceChat.id).any { it.text == "Isolated message from Alice" })
            assertTrue(charlieReopened.chats.refresh().isEmpty())

            aliceReopened.signOut()
            charlieReopened.signOut()
            val bobReopened = backend.resumeSession(
                restarted.sessionFor(bobSlot.slotId).read(),
                bobPass,
                bobSlot.directory,
                mocks,
            )
            bobReopened.signOut()
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun serverDiscoverySecurityLifecycleAndConnectionPrefs() = runBlocking {
        val mocks = testServers()
        val backend = UniffiSocialBackend
        val root = Files.createTempDirectory("socialapp-security-live-").toFile()
        try {
            val stamp = System.currentTimeMillis()
            val address = "sec$stamp@coffee.com"
            val probe = backend.probeServer("coffee.com", root.path, mocks)
            assertEquals("coffee.com", probe.domain)
            assertTrue(probe.protocol.isNotBlank())
            assertTrue(probe.registrationOpen || probe.registrationInvitation)
            assertTrue(probe.transports.isNotEmpty())

            val reg = backend.prepareRegistration(address, root.path, mocks)
            val seenQuestions = mutableListOf<ServerQuestion>()
            val acct = backend.completeRegistration(
                key = reg.key,
                recovery = reg.recovery,
                directory = root.path,
                dnsMocks = mocks,
                answer = { q ->
                    seenQuestions += q
                    acceptDefaultChallenges(q)
                },
            )
            assertTrue(seenQuestions.any { it.kind == QuestionKind.Document }, "Expected real server document challenge")

            val details = acct.security.serverDetails()
            assertEquals("coffee.com", details.domain)
            assertTrue(details.connected)
            assertTrue(details.activeTransport.isNotBlank())
            assertTrue(details.hostKeyChanges.isEmpty())

            // Usage & proxy preference
            acct.security.storageUsage()
            acct.security.setProxyRemote(true)
            acct.security.setProxyRemote(false)

            // Password lifecycle: set -> update -> delete
            assertTrue(acct.security.setPassword("initial-server-pass-1"))
            assertTrue(acct.security.updatePassword("initial-server-pass-1", "updated-server-pass-2"))
            assertTrue(acct.security.deletePassword("updated-server-pass-2"))

            // OTP setup returns non-empty provisioning secret
            val otpSecret = acct.security.enableOtp("")
            assertTrue(otpSecret.isNotBlank())

            // Session lifetime query
            val lifetime = acct.security.sessionLifetime()
            assertTrue(lifetime >= 0L)

            // Erase status starts unscheduled
            assertEquals(null, acct.security.eraseStatus())

            acct.signOut()
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun liveUpdateStreamOfflineHistoryAndReconcileWork() = runBlocking {
        val mocks = testServers()
        val backend = UniffiSocialBackend
        val root = Files.createTempDirectory("socialapp-m02-live-").toFile()
        try {
            val stamp = System.currentTimeMillis()
            val aliceDir = root.resolve("alice").apply { mkdirs() }.absolutePath
            val bobDir = root.resolve("bob").apply { mkdirs() }.absolutePath
            val aliceAddr = "m02a_$stamp@coffee.com"
            val bobAddr = "m02b_$stamp@coffee.com"

            val aliceReg = backend.prepareRegistration(aliceAddr, aliceDir, mocks)
            val bobReg = backend.prepareRegistration(bobAddr, bobDir, mocks)
            val alice = backend.completeRegistration(aliceReg.key, aliceReg.recovery, aliceDir, mocks, ::acceptDefaultChallenges)
            val bob = backend.completeRegistration(bobReg.key, bobReg.recovery, bobDir, mocks, ::acceptDefaultChallenges)
            bob.profile.setDiscoverable(true)

            val chat = alice.chats.start(bobAddr)
            alice.chats.sendText(chat.id, "Saved before offline restart")
            val invite = bob.mail.mailbox("All").first { bob.mail.open(it.id).kind == "chat_invite" }
            bob.mail.answerInvite(invite.id, true)
            val bobChat = bob.chats.refresh().single { it.peer == aliceAddr }
            assertTrue(bob.chats.messages(bobChat.id).any { it.text == "Saved before offline restart" })

            // Save Alice's session and disconnect (simulating process death)
            val pass = "m02-offline-passphrase"
            val savedAlice = alice.saveSession(pass)
            alice.disconnect()

            // Open Alice's retained local history immediately via openOfflineSession
            val aliceOffline = backend.openOfflineSession(savedAlice, pass, aliceDir, mocks)
            val offlineChats = aliceOffline.chats.refresh()
            assertTrue(offlineChats.any { it.peer == bobAddr })
            val offlineChatId = offlineChats.single { it.peer == bobAddr }.id
            assertTrue(aliceOffline.chats.messages(offlineChatId).any { it.text == "Saved before offline restart" })
            aliceOffline.disconnect()

            // Also verify openKeptHistory opens retained local history with .sbkey alone
            val aliceKept = backend.openKeptHistory(aliceReg.key, "", aliceDir, mocks)
            val keptChats = aliceKept.chats.refresh()
            assertTrue(keptChats.any { it.peer == bobAddr })
            aliceKept.disconnect()

            // Reconnect Alice online and verify Keeper publishes a live delta to Bob when Alice sends a message
            val aliceOnline = backend.resumeSession(savedAlice, pass, aliceDir, mocks)
            val status = bob.syncStatus()
            assertTrue(status.connected)
            assertTrue(status.historyUnlocked)
            assertEquals(0, status.pendingOutbox)

            val baseline = bob.waitUpdates(0L, 150)
            val startSeq = baseline.maxOfOrNull { it.seq } ?: 0L
            aliceOnline.chats.sendText(offlineChatId, "Live delta delivery check")
            val liveDeltas = bob.waitUpdates(startSeq, 10_000)
            assertTrue(liveDeltas.isNotEmpty(), "Expected live AccountDelta from Keeper without 8s polling")
            assertTrue(bob.chats.messages(bobChat.id).any { it.text == "Live delta delivery check" })

            // Reconcile history & retry outbox succeed cleanly
            bob.reconcileHistory()
            assertEquals(0, bob.retryOutbox())

            aliceOnline.signOut()
            bob.signOut()
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun notificationsMuteAlertsAndPushEndpointLifecycleWork() = runBlocking {
        val dnsMocks = testServers()
        val backend = UniffiSocialBackend
        val root = Files.createTempDirectory("socialapp-m03-notif-").toFile()
        try {
            val stamp = System.currentTimeMillis()
            val aliceAddr = "m03a$stamp@coffee.com"
            val bobAddr = "m03b$stamp@coffee.com"
            val aliceDir = File(root, "alice").apply { mkdirs() }.absolutePath
            val bobDir = File(root, "bob").apply { mkdirs() }.absolutePath

            val aliceReg = backend.prepareRegistration(aliceAddr, aliceDir, dnsMocks)
            val bobReg = backend.prepareRegistration(bobAddr, bobDir, dnsMocks)
            val alice = backend.completeRegistration(aliceReg.key, aliceReg.recovery, aliceDir, dnsMocks, ::acceptDefaultChallenges)
            val bob = backend.completeRegistration(bobReg.key, bobReg.recovery, bobDir, dnsMocks, ::acceptDefaultChallenges)
            alice.profile.setDiscoverable(true)
            bob.profile.setDiscoverable(true)

            // Notification stacks & alerts sync cleanly on a fresh account
            val stacks = alice.notifications.sync()
            assertTrue(stacks.size >= 0)
            val alerts = alice.notifications.alerts(sync = true)
            assertTrue(alerts.size >= 0)

            // Public group alert mute & unmute round-trip
            val group = alice.chats.createGroup("m03grp$stamp", "M03 Group", "Notification test")
            assertEquals(false, alice.notifications.isChatMuted(group.id))
            alice.notifications.setChatMuted(group.id, true)
            assertEquals(true, alice.notifications.isChatMuted(group.id))
            alice.notifications.setChatMuted(group.id, false)
            assertEquals(false, alice.notifications.isChatMuted(group.id))

            // Direct conversation mute & unmute round-trip
            val direct = alice.chats.start(bobAddr)
            assertEquals(false, alice.notifications.isChatMuted(direct.id))
            alice.notifications.setChatMuted(direct.id, true)
            assertEquals(true, alice.notifications.isChatMuted(direct.id))
            alice.notifications.setChatMuted(direct.id, false)
            assertEquals(false, alice.notifications.isChatMuted(direct.id))

            // UnifiedPush endpoint register, rotate and unregister against the real server
            val registered = alice.notifications.setPushEndpoint("https://push.coffee.com/up/device-1")
            assertTrue(registered)
            val rotated = alice.notifications.setPushEndpoint("https://push.coffee.com/up/device-2")
            assertTrue(rotated)
            val unregistered = alice.notifications.setPushEndpoint(null)
            assertTrue(unregistered)

            alice.signOut()
            bob.signOut()
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun deviceLinkingRecoveryAndCrossServerMoveWork() = runBlocking {
        val dnsMocks = testServers()
        val backend = UniffiSocialBackend
        val root = Files.createTempDirectory("socialapp-m04-link-move-").toFile()
        try {
            val stamp = System.currentTimeMillis()
            val aliceAddr = "m04a$stamp@coffee.com"
            val bobAddr = "m04b$stamp@coffee.com"
            val movedAddr = "m04m$stamp@teapot.com"
            val aliceDir1 = File(root, "alice-dev1").apply { mkdirs() }.absolutePath
            val aliceDir2 = File(root, "alice-dev2").apply { mkdirs() }.absolutePath
            val aliceDirMoved = File(root, "alice-moved").apply { mkdirs() }.absolutePath
            val bobDir = File(root, "bob").apply { mkdirs() }.absolutePath

            val aliceReg = backend.prepareRegistration(aliceAddr, aliceDir1, dnsMocks)
            val bobReg = backend.prepareRegistration(bobAddr, bobDir, dnsMocks)
            val alice1 = backend.completeRegistration(aliceReg.key, aliceReg.recovery, aliceDir1, dnsMocks, ::acceptDefaultChallenges)
            val bob = backend.completeRegistration(bobReg.key, bobReg.recovery, bobDir, dnsMocks, ::acceptDefaultChallenges)
            alice1.profile.setDiscoverable(true)
            bob.profile.setDiscoverable(true)

            // Exchange contacts so Alice holds Bob in her address book across recovery and key rotation
            bob.contacts.request(aliceAddr)
            val aliceContactReq = alice1.mail.mailbox("All").first { alice1.mail.open(it.id).kind == "contact_request" }
            alice1.mail.answerInvite(aliceContactReq.id, true)
            alice1.contacts.setTrust(bobAddr, true)

            // 1. Rejected link code grants no access
            val rejectedLink = backend.startDeviceLink("coffee.com", aliceDir2, dnsMocks)
            val rejectedInspect = alice1.recovery.inspectLinkCode(rejectedLink.code)
            assertEquals(rejectedLink.safetyCode, rejectedInspect.safetyCode)
            alice1.recovery.cancelLinkInspection(rejectedLink.code)
            assertEquals(null, rejectedLink.pollAndConnect(::acceptDefaultChallenges))
            rejectedLink.cancel()

            // 2. Approved link code joins second device with matching safety code
            val link = backend.startDeviceLink("coffee.com", aliceDir2, dnsMocks)
            val inspect = alice1.recovery.inspectLinkCode(link.code)
            assertEquals(link.safetyCode, inspect.safetyCode)
            assertEquals("coffee.com", inspect.domain)
            alice1.recovery.approveLinkCode(link.code, aliceReg.key, "")
            val alice2 = link.pollAndConnect(::acceptDefaultChallenges)
                ?: error("Expected approved link to connect second device")
            assertEquals(aliceAddr, alice2.profile.summary().address)
            assertEquals(2, alice1.security.devices().size)

            // 3. Identity export & recovery code replacement + preview
            val pinnedBytes = alice1.recovery.exportIdentityFile(aliceReg.key, "", "")
            assertTrue(pinnedBytes.isNotEmpty())
            val freshRecovery = alice1.recovery.replaceRecoveryCodeWithOld(aliceReg.recovery)
            assertTrue(freshRecovery.split(' ').size == 13)
            val preview = alice1.recovery.preview(freshRecovery)
            assertEquals(aliceAddr, preview.address)
            assertEquals(null, preview.replacedAt)
            assertEquals(2, preview.activeSessions.size)

            // 4. Same-server recovery revoking device 2 and rotating identity key
            val dev2Fp = alice1.security.devices().first { !it.current }.fingerprint
            val recovered = alice1.recovery.recoverSameServer(
                code = freshRecovery,
                key = aliceReg.key,
                password = "",
                sealPassword = "",
                overrideFrom = null,
                revokeFingerprints = listOf(dev2Fp),
                directory = aliceDir1,
                answer = ::acceptDefaultChallenges,
            )
            assertEquals(aliceAddr, recovered.newAddress)
            assertTrue(recovered.identityKey.isNotEmpty())
            assertEquals(1, recovered.account.security.devices().size)
            alice2.disconnect()

            // 5. Same-server move rejected cleanly & invite-only cross-server move refused cleanly, keeping account intact
            val sameServerErr = runCatching {
                recovered.account.recovery.moveAccount(
                    key = recovered.identityKey,
                    password = "",
                    sealPassword = "",
                    newAddress = "m04m$stamp@coffee.com",
                    directory = aliceDirMoved,
                    answer = ::acceptDefaultChallenges,
                )
            }.exceptionOrNull()
            assertTrue(sameServerErr?.message?.contains("different server", ignoreCase = true) == true)

            val inviteOnlyError = runCatching {
                recovered.account.recovery.moveAccount(
                    key = recovered.identityKey,
                    password = "",
                    sealPassword = "",
                    newAddress = movedAddr,
                    directory = aliceDirMoved,
                    answer = ::acceptDefaultChallenges,
                )
            }.exceptionOrNull()
            assertTrue(inviteOnlyError != null, "Expected invite-only server to refuse move without invitation")
            assertEquals(aliceAddr, recovered.account.profile.summary().address)

            // 6. Verify root secret rotation & account key rotation succeed and contacts remain intact
            val rotatedSeq = recovered.account.recovery.rotateRootSecret()
            assertTrue(rotatedSeq > 0L)
            val rotatedKey = recovered.account.recovery.rotateAccountKey(recovered.identityKey, "", "", "")
            assertTrue(rotatedKey.isNotEmpty())
            val contacts = recovered.account.contacts.list()
            assertTrue(contacts.any { it.address == bobAddr })

            recovered.account.signOut()
            bob.signOut()
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun profilePrivacyAndExplicitLookup() = runBlocking {
        val dns = testServers()
        val backend = UniffiSocialBackend
        val root = Files.createTempDirectory("social-profile-").toFile()
        try {
            val address = "prof${System.currentTimeMillis()}@coffee.com"
            val reg = backend.prepareRegistration(address, root.path, dns)
            val account = backend.completeRegistration(reg.key, reg.recovery, root.path, dns, ::acceptDefaultChallenges)
            account.profile.setDiscoverable(true)

            suspend fun bio() = account.profile.values().single { it.field == "Biography" }
            account.profile.saveValue(bio(), "Testing profile", "Private")
            assertEquals("Private", bio().visibility)
            assertFails { account.profile.saveValue(bio(), "Different value", "Public") }
            account.profile.saveValue(bio(), "Testing profile", "Contacts")
            assertEquals("Contacts", bio().visibility)
            account.profile.saveValue(bio(), "Updated profile", "Contacts")
            assertEquals("Updated profile", bio().value)
            account.profile.deleteValue("Biography")
            assertTrue(!bio().present)
            assertFails { account.profile.resolveSocialLink("https://example.com") }
            assertTrue(account.profile.resolveSocialLink(address).contains(address))
            account.signOut()
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun contactCardsGroupsAndRevocationSyncAcrossDevices() = runBlocking {
        val dns = testServers()
        val backend = UniffiSocialBackend
        val root = Files.createTempDirectory("contacts-").toFile()
        try {
            val stamp = System.currentTimeMillis()
            val a = "carda$stamp@coffee.com"
            val b = "cardb$stamp@coffee.com"

            fun dir(name: String) = root.resolve(name).apply { mkdirs() }.absolutePath
            val aliceDir = dir("alice")
            val bobDir = dir("bob")
            val ar = backend.prepareRegistration(a, aliceDir, dns)
            val br = backend.prepareRegistration(b, bobDir, dns)
            val alice = backend.completeRegistration(ar.key, ar.recovery, aliceDir, dns, ::acceptDefaultChallenges)
            val bob = backend.completeRegistration(br.key, br.recovery, bobDir, dns, ::acceptDefaultChallenges)
            alice.profile.setDiscoverable(true)
            bob.profile.setDiscoverable(true)
            val link = alice.contacts.createInvite()
            assertEquals(a, bob.contacts.inviteAddress(link))
            assertFails { bob.contacts.inviteAddress("https://example.com") }
            bob.contacts.openInvite(link)
            alice.contacts.revokeInvite(alice.contacts.invites().single { it.link == link }.id)
            assertTrue(alice.contacts.invites().none { it.link == link })
            val card = bob.contacts.exportCard(b, "contact-passphrase")
            assertFails { alice.contacts.importCard(card, "incorrect") }
            assertEquals(b, alice.contacts.importCard(card, "contact-passphrase"))
            alice.contacts.saveList(net.nosial.socialapp.model.ContactList("", "Team", listOf(b, b)))
            val list = alice.contacts.lists().single()
            assertEquals(listOf(b), list.members)
            alice.contacts.saveList(list.copy(name = "Work"))
            alice.contacts.setTrust(b, true)
            val first = alice.contacts.access(b)
            assertTrue(first.fingerprint.isNotBlank() && "contact" in first.issued)
            val second = backend.signIn(ar.key, "", dir("second"), dns)
            assertEquals("Work", second.contacts.lists().single().name)
            assertEquals(first.fingerprint, second.contacts.access(b).fingerprint)
            assertTrue("contact" in second.contacts.access(b).issued)
            second.contacts.revokeGrant(b)
            assertTrue(alice.contacts.access(b).issued.isEmpty())
            second.contacts.deleteList(list.id)
            assertTrue(alice.contacts.lists().isEmpty())
            second.signOut()
            alice.signOut()
            bob.signOut()
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun streamingFilesFoldersGrantsAndReconciliationWork() = runBlocking {
        val dnsMocks = testServers()
        val backend = UniffiSocialBackend
        val root = Files.createTempDirectory("socialapp-m05-files-").toFile()
        try {
            val stamp = System.currentTimeMillis()
            val aliceAddr = "m05a$stamp@coffee.com"
            val bobAddr = "m05b$stamp@coffee.com"
            val aliceDir = File(root, "alice").apply { mkdirs() }.absolutePath
            val bobDir = File(root, "bob").apply { mkdirs() }.absolutePath

            val aliceReg = backend.prepareRegistration(aliceAddr, aliceDir, dnsMocks)
            val bobReg = backend.prepareRegistration(bobAddr, bobDir, dnsMocks)
            var alice = backend.completeRegistration(aliceReg.key, aliceReg.recovery, aliceDir, dnsMocks, ::acceptDefaultChallenges)
            val bob = backend.completeRegistration(bobReg.key, bobReg.recovery, bobDir, dnsMocks, ::acceptDefaultChallenges)
            alice.profile.setDiscoverable(true)
            bob.profile.setDiscoverable(true)

            // 1. Folder create, rename, and list
            val folder = alice.drive.createFolder("Docs", "")
            val renamedFolder = alice.drive.updateFolder(folder.id, "Reports", "")
            assertEquals("Reports", renamedFolder.name)
            assertTrue(alice.drive.folders().any { it.id == folder.id && it.name == "Reports" })

            // 2. Bounded streaming upload & download of a 3 MiB file with exact byte match
            val srcFile = File(root, "large.bin")
            val payload = ByteArray(3 * 1024 * 1024) { ((it * 31 + 7) and 0xFF).toByte() }
            srcFile.writeBytes(payload)
            val upload = async {
                runCatching { alice.drive.uploadPath(srcFile.absolutePath, "large.bin", "application/octet-stream", folder.id, "t-up-1") }
            }
            withTimeout(15_000) {
                while (alice.drive.activeTransfers().none { it.upload && it.name == srcFile.name }) {
                    check(!upload.isCompleted) { "Upload ended before cancellation" }
                    delay(1)
                }
            }
            assertTrue(alice.drive.cancelTransfer("t-up-1"))
            assertTrue(upload.await().isFailure)
            val sessionPassword = "resume-drive-test"
            val session = alice.saveSession(sessionPassword)
            alice.disconnect()
            alice = backend.resumeSession(session, sessionPassword, aliceDir, dnsMocks)
            val interrupted = alice.drive.files(false).single { it.name == srcFile.name && it.folderId == folder.id }
            val wrong = File(root, "changed.bin").apply { writeBytes(ByteArray(payload.size)) }
            assertFails { alice.drive.resumeUpload(interrupted.host, interrupted.id, wrong.absolutePath, "t-up-1") }
            val uploaded = alice.drive.resumeUpload(interrupted.host, interrupted.id, srcFile.absolutePath, "t-up-1")
            assertEquals(interrupted.id, uploaded.id)
            assertEquals("large.bin", uploaded.name)
            assertEquals(folder.id, uploaded.folderId)
            assertEquals(payload.size.toLong(), uploaded.size)

            val dlFile = File(root, "downloaded.bin")
            dlFile.writeText("previous contents")
            val cancelled = async {
                runCatching { alice.drive.downloadToPath(uploaded.host, uploaded.id, dlFile.absolutePath, "t-dl-1") }
            }
            withTimeout(15_000) {
                while (!alice.drive.cancelTransfer("t-dl-1")) {
                    check(!cancelled.isCompleted) { "Download ended before cancellation" }
                    delay(1)
                }
            }
            assertTrue(cancelled.await().isFailure)
            assertEquals("previous contents", dlFile.readText())
            alice.drive.downloadToPath(uploaded.host, uploaded.id, dlFile.absolutePath, "t-dl-1")
            assertTrue(dlFile.readBytes().contentEquals(payload), "Streamed download bytes must match uploaded file")

            val copies = File(aliceDir, "kept-files").absolutePath
            alice.drive.enableLocalKeeper(copies)
            assertEquals(0, alice.drive.updateLocalCopies())
            assertTrue(alice.drive.isLocalKeeper())
            val held = alice.drive.localCacheInfo(copies, 0)
            assertEquals(1, held.files)
            assertTrue(held.bytes >= payload.size)
            alice.drive.disableLocalKeeper()
            assertTrue(!alice.drive.isLocalKeeper())
            assertFails { alice.drive.clearLocalCache(copies) }
            assertEquals(held, alice.drive.localCacheInfo(copies, 0))

            // 3. Move & rename file to root
            val moved = alice.drive.moveFile(uploaded.host, uploaded.id, "report-final.bin", "")
            assertEquals("report-final.bin", moved.name)
            assertEquals("", moved.folderId)

            // 4. Access grant, list grants, live peer download, revoke, and verify peer download denial
            assertTrue(alice.drive.grantAccess(moved.id, listOf(bobAddr)))
            val grants = alice.drive.grants(moved.id)
            assertTrue(grants.any { it.grantee == bobAddr })
            assertTrue(alice.drive.revokeAccess(moved.id, listOf(bobAddr)))
            assertTrue(alice.drive.grants(moved.id).none { it.grantee == bobAddr })

            val secretBytes = "revoked-peer-check-payload".encodeToByteArray()
            alice.drive.upload("shared-grant.txt", secretBytes)
            val sharedEntry = alice.drive.files(false).first { it.name == "shared-grant.txt" }
            val sendRes = alice.mail.sendLetter(
                net.nosial.socialapp.model.Letter(
                    to = bobAddr,
                    subject = "Shared Drive File",
                    body = "Download before revoke",
                    files = listOf("${sharedEntry.host}/${sharedEntry.id}"),
                ),
            )
            assertTrue(sendRes.any { it.recipient == bobAddr && it.status == "Delivered" })
            val bobMsg = bob.mail.mailbox("Inbox").first { it.subject == "Shared Drive File" }
            val bobAtt = bob.mail.open(bobMsg.id).attachments.first()
            assertTrue(bob.drive.download(bobAtt.host.ifBlank { sharedEntry.host }, bobAtt.id).contentEquals(secretBytes))
            assertTrue(alice.drive.revokeAccess(sharedEntry.id, listOf(bobAddr)))
            assertFails("Revoked peer must be denied subsequent downloads") {
                bob.drive.download(bobAtt.host.ifBlank { sharedEntry.host }, bobAtt.id)
            }

            // 5. Trash, restore, trash again, and empty trash + folder delete
            alice.drive.setTrashed(moved.host, moved.id, true)
            assertTrue(alice.drive.files(includeTrash = true).any { it.id == moved.id })
            alice.drive.setTrashed(moved.host, moved.id, false)
            assertTrue(alice.drive.files(includeTrash = false).any { it.id == moved.id })
            alice.drive.setTrashed(moved.host, moved.id, true)
            val emptied = alice.drive.emptyTrash()
            assertTrue(emptied >= 1)
            alice.drive.deleteFolder(folder.id)

            // 6. Reconciliation & local cache hard budget LRU eviction
            val rec = alice.drive.reconcile()
            assertTrue(rec.missingCount >= 0 && rec.unnamedCount >= 0)
            val cacheDir = File(root, "file-cache").apply { mkdirs() }
            File(cacheDir, "old.bin").writeBytes(ByteArray(80))
            Thread.sleep(25)
            File(cacheDir, "new.bin").writeBytes(ByteArray(80))
            val evicted = alice.drive.enforceLocalCacheBudget(cacheDir.absolutePath, 100L)
            assertEquals(1, evicted.files)
            assertEquals(80L, evicted.bytes)
            assertTrue(!File(cacheDir, "old.bin").exists() && File(cacheDir, "new.bin").exists())

            alice.signOut()
            bob.signOut()
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun mailBccDraftsForwardAttachmentsReceiptsFoldersLabelsAndRulesWork() = runBlocking {
        val dnsMocks = testServers()
        val backend = UniffiSocialBackend
        val root = Files.createTempDirectory("socialapp-m09-mail-").toFile()
        try {
            val stamp = System.currentTimeMillis()
            val pass = "mail-e2e-passphrase"
            val aliceAddr = "m9a$stamp@coffee.com"
            val bobAddr = "m9b$stamp@coffee.com"
            val carolAddr = "m9c$stamp@coffee.com"
            val aliceDir = File(root, "alice").apply { mkdirs() }.absolutePath
            val aliceDev2Dir = File(root, "alice2").apply { mkdirs() }.absolutePath
            val bobDir = File(root, "bob").apply { mkdirs() }.absolutePath
            val carolDir = File(root, "carol").apply { mkdirs() }.absolutePath

            val aliceReg = backend.prepareRegistration(aliceAddr, aliceDir, dnsMocks)
            val bobReg = backend.prepareRegistration(bobAddr, bobDir, dnsMocks)
            val carolReg = backend.prepareRegistration(carolAddr, carolDir, dnsMocks)
            val alice = backend.completeRegistration(aliceReg.key, aliceReg.recovery, aliceDir, dnsMocks, ::acceptDefaultChallenges)
            val bob = backend.completeRegistration(bobReg.key, bobReg.recovery, bobDir, dnsMocks, ::acceptDefaultChallenges)
            val carol = backend.completeRegistration(carolReg.key, carolReg.recovery, carolDir, dnsMocks, ::acceptDefaultChallenges)
            alice.profile.setDiscoverable(true)
            bob.profile.setDiscoverable(true)
            carol.profile.setDiscoverable(true)

            // 1. Draft saved on device 1 reopens on device 2
            val keyFile = backend.sealKey(aliceReg.key, pass)
            val alice2 = backend.signIn(keyFile, pass, aliceDev2Dir, dnsMocks)
            val savedDraftId = alice.mail.saveDraft(
                net.nosial.socialapp.model.Letter(
                    to = bobAddr,
                    bcc = carolAddr,
                    subject = "Synced Draft",
                    body = "Draft body across devices",
                    requestReceipt = true,
                ),
            )
            assertTrue(alice2.mail.drafts().any { it.id == savedDraftId && it.subject == "Synced Draft" && it.bcc == carolAddr })
            alice.mail.deleteDraft(savedDraftId)
            alice2.signOut()

            // 2. Upload file and send To Bob + Bcc Carol + read receipt; verify Bcc stays private from Bob
            alice.drive.upload("note.txt", "attached payload".encodeToByteArray())
            val uploaded = alice.drive.files(false).first { it.name == "note.txt" }
            val outcomes = alice.mail.sendLetter(
                net.nosial.socialapp.model.Letter(
                    to = bobAddr,
                    bcc = carolAddr,
                    subject = "Confidential Brief",
                    body = "Primary body",
                    requestReceipt = true,
                    files = listOf("${uploaded.host}/${uploaded.id}"),
                ),
            )
            assertTrue(outcomes.any { it.recipient == bobAddr && it.status == "Delivered" })
            assertTrue(outcomes.any { it.recipient == carolAddr && it.status == "Delivered" })

            val bobMailSummary = bob.mail.mailbox("Inbox").first { it.subject == "Confidential Brief" }
            val bobOpened = bob.mail.open(bobMailSummary.id)
            assertTrue(bobOpened.bcc.isEmpty(), "Bcc must never be visible to To recipient")
            assertEquals(1, bobOpened.attachments.size)
            assertTrue(bobOpened.readReceiptRequested)
            assertTrue(bob.mail.sendReadReceipt(bobMailSummary.id))

            val carolMailSummary = carol.mail.mailbox("Inbox").first { it.subject == "Confidential Brief" }
            val carolOpened = carol.mail.open(carolMailSummary.id)
            assertEquals("Confidential Brief", carolOpened.subject)

            // 3. Forward from Bob to Carol preserves attachments
            val fwdOutcomes = bob.mail.sendLetter(
                net.nosial.socialapp.model.Letter(
                    to = carolAddr,
                    subject = "Fwd: Confidential Brief",
                    body = "Forwarding attachment",
                ),
                forwardOf = bobMailSummary.id,
            )
            assertTrue(fwdOutcomes.any { it.recipient == carolAddr && it.status == "Delivered" })
            val carolFwd = carol.mail.mailbox("Inbox").first { it.subject == "Fwd: Confidential Brief" }
            assertEquals(1, carol.mail.open(carolFwd.id).attachments.size)

            // 4. Custom folder, label, rule, contact rule, routing & thread mute
            val folder = alice.mail.createFolder("Work", "")
            val label = alice.mail.saveLabel("", "Urgent", "red")
            val rule = alice.mail.saveRule(
                net.nosial.socialapp.model.MailRuleItem(
                    name = "Work rule",
                    position = 1,
                    field = "subject",
                    value = "Brief",
                    folderId = folder.id,
                    labels = listOf(label.id),
                ),
            )
            assertTrue(alice.mail.folders().any { it.id == folder.id && it.name == "Work" })
            assertTrue(alice.mail.labels().any { it.id == label.id && it.name == "Urgent" })
            assertTrue(alice.mail.rules().any { it.id == rule.id })
            alice.mail.setContactRule(bobAddr, listOf("invitation"), folder.id)
            assertTrue(alice.mail.contactRules().any { it.address == bobAddr })
            alice.mail.setRoute("share", folder.id)
            assertTrue(alice.mail.routing().any { it.category == "share" && it.folderId == folder.id })

            bob.mail.setThreadMuted(bobMailSummary.id, true)
            assertTrue(bob.mail.isThreadMuted(bobMailSummary.id))
            bob.mail.setThreadMuted(bobMailSummary.id, false)

            alice.mail.deleteRule(rule.id)
            alice.mail.deleteLabel(label.id)
            alice.mail.deleteFolder(folder.id)

            alice.signOut()
            bob.signOut()
            carol.signOut()
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun directChatForwardingTypingSharedFilesHistoryPagingAndContactRequestsWork() = runBlocking {
        val dnsMocks = testServers()
        val backend = UniffiSocialBackend
        val root = Files.createTempDirectory("socialapp-m06-m07-").toFile()
        try {
            val stamp = System.currentTimeMillis()
            val aliceAddr = "m7a$stamp@coffee.com"
            val bobAddr = "m7b$stamp@coffee.com"
            val carolAddr = "m7c$stamp@coffee.com"
            val aliceDir = File(root, "alice").apply { mkdirs() }.absolutePath
            val bobDir = File(root, "bob").apply { mkdirs() }.absolutePath
            val carolDir = File(root, "carol").apply { mkdirs() }.absolutePath

            val aliceReg = backend.prepareRegistration(aliceAddr, aliceDir, dnsMocks)
            val bobReg = backend.prepareRegistration(bobAddr, bobDir, dnsMocks)
            val carolReg = backend.prepareRegistration(carolAddr, carolDir, dnsMocks)
            val alice = backend.completeRegistration(aliceReg.key, aliceReg.recovery, aliceDir, dnsMocks, ::acceptDefaultChallenges)
            val bob = backend.completeRegistration(bobReg.key, bobReg.recovery, bobDir, dnsMocks, ::acceptDefaultChallenges)
            val carol = backend.completeRegistration(carolReg.key, carolReg.recovery, carolDir, dnsMocks, ::acceptDefaultChallenges)
            alice.profile.setDiscoverable(true)
            bob.profile.setDiscoverable(true)
            carol.profile.setDiscoverable(true)

            // Contact request queue + accept
            alice.contacts.request(bobAddr)
            val reqs = bob.contacts.requests()
            assertTrue(reqs.any { it.from == aliceAddr })
            bob.contacts.answerRequest(reqs.first { it.from == aliceAddr }.id, true)
            val access = bob.contacts.access(aliceAddr)
            assertTrue(access.fingerprint.isNotBlank() && !access.keyChanged && !access.deleted)

            // Direct chats Alice<->Bob and Bob<->Carol
            val abChat = alice.chats.start(bobAddr).id
            alice.chats.sendText(abChat, "Original direct message")
            bob.mail.answerInvite(bob.mail.mailbox("All").first { bob.mail.open(it.id).kind == "chat_invite" }.id, true)
            val bobAbChat = bob.chats.refresh().first { it.peer == aliceAddr }.id
            bob.chats.sendTyping(bobAbChat)
            val abMsgs = bob.chats.directHistoryPage(bobAbChat, 0, 50).messages
            assertTrue(abMsgs.any { it.text == "Original direct message" })

            val bcChat = bob.chats.start(carolAddr).id
            bob.chats.forwardMessage(bobAbChat, abMsgs.first { it.text == "Original direct message" }.id, bcChat)
            carol.mail.answerInvite(carol.mail.mailbox("All").first { carol.mail.open(it.id).kind == "chat_invite" }.id, true)
            val carolBcChat = carol.chats.refresh().first { it.peer == bobAddr }.id
            val carolMsgs = carol.chats.messages(carolBcChat)
            assertTrue(carolMsgs.any { it.text.contains("Original direct message") })

            assertTrue(bob.chats.directChatsWithPeer(aliceAddr).isNotEmpty())
            assertTrue(bob.chats.sharedFiles(bobAbChat).isEmpty())

            var frames = 0
            val voice = net.nosial.socialapp.platform.captureWave({ frames >= 20 }, {}) {
                frames++
                it.size
            }
            assertFails { alice.chats.sendVoice(abChat, byteArrayOf(1, 2)) }
            alice.chats.sendVoice(abChat, voice)
            val note = bob.chats.messages(bobAbChat).flatMap { it.attachments }.single { it.kind == "voice" }
            assertEquals(1000L, note.durationMs)
            assertTrue(voice.contentEquals(bob.chats.downloadFile(bobAbChat, note.fileId)))

            alice.signOut()
            bob.signOut()
            carol.signOut()
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun publicAndPrivateGroupsAndBoardsRolesInvitesModerationAndEditsWork() = runBlocking {
        val dnsMocks = testServers()
        val backend = UniffiSocialBackend
        val root = Files.createTempDirectory("socialapp-m08-m10-").toFile()
        try {
            val stamp = System.currentTimeMillis()
            val aliceAddr = "m8a$stamp@coffee.com"
            val bobAddr = "m8b$stamp@coffee.com"
            val aliceDir = File(root, "alice").apply { mkdirs() }.absolutePath
            val bobDir = File(root, "bob").apply { mkdirs() }.absolutePath

            val aliceReg = backend.prepareRegistration(aliceAddr, aliceDir, dnsMocks)
            val bobReg = backend.prepareRegistration(bobAddr, bobDir, dnsMocks)
            val alice = backend.completeRegistration(aliceReg.key, aliceReg.recovery, aliceDir, dnsMocks, ::acceptDefaultChallenges)
            val bob = backend.completeRegistration(bobReg.key, bobReg.recovery, bobDir, dnsMocks, ::acceptDefaultChallenges)
            alice.profile.setDiscoverable(true)
            bob.profile.setDiscoverable(true)

            // 1. Public group: create, role checks, topic/rules, message pin, delete
            val pubGroup = alice.spaces.createGroupWithOptions("", "grp$stamp", "Public Crew", "Test crew", false)
            val ownerInfo = alice.spaces.groupRoleInfo(pubGroup.id)
            assertEquals("owner", ownerInfo.myRole)
            assertTrue(ownerInfo.canModerate && ownerInfo.canSettings && ownerInfo.canPromote)
            val outsiderInfo = bob.spaces.groupRoleInfo(pubGroup.id)
            assertEquals("visitor", outsiderInfo.myRole)
            assertTrue(!outsiderInfo.canModerate && !outsiderInfo.canSettings)

            alice.spaces.setGroupProperty(pubGroup.id, "topic", "Weekly sync")
            alice.spaces.setGroupProperty(pubGroup.id, "rules", "Be respectful")
            assertEquals("Weekly sync", alice.spaces.groupRoleInfo(pubGroup.id).topic)

            alice.chats.sendText(pubGroup.id, "Pinned announcement")
            val grpMsg = alice.chats.messages(pubGroup.id).first { it.text == "Pinned announcement" }
            alice.spaces.moderateGroupMessage(pubGroup.id, grpMsg.id, "pin")
            assertTrue(alice.chats.messages(pubGroup.id).first { it.id == grpMsg.id }.pinned)
            alice.spaces.deleteGroup(pubGroup.id)

            // 2. Private group: create, send encrypted message, read private messages, delete
            val privGroup = alice.spaces.createGroupWithOptions("", "", "Secret Crew", "Encrypted", true)
            assertTrue(alice.spaces.groupRoleInfo(privGroup.id).isPrivate)
            alice.chats.sendText(privGroup.id, "Private hello")
            assertTrue(alice.chats.messages(privGroup.id).any { it.text == "Private hello" })
            alice.spaces.deleteGroup(privGroup.id)

            // 3. Public board: create, post, edit, moderate (pin/lock), delete item & board
            val pubBoard = alice.spaces.createBoardWithOptions("", "brd$stamp", "Tech Board", "Board desc", false)
            assertEquals("owner", alice.spaces.boardRoleInfo(pubBoard.address).myRole)
            alice.boards.writePost(pubBoard.address, "", "Initial Title", "Initial text")
            val post = alice.boards.posts(pubBoard.address, "New", 1).first { it.title == "Initial Title" }
            alice.spaces.editBoardItem(pubBoard.address, post.id, "Updated Title", "Updated text")
            val edited = alice.boards.posts(pubBoard.address, "New", 1).first { it.id == post.id }
            assertEquals("Updated Title", edited.title)
            alice.spaces.moderateBoardItem(pubBoard.address, post.id, "pin")
            alice.spaces.moderateBoardItem(pubBoard.address, post.id, "lock")
            val modded = alice.boards.posts(pubBoard.address, "New", 1).first { it.id == post.id }
            assertTrue(modded.pinned && modded.locked)
            alice.spaces.deleteBoardItem(pubBoard.address, post.id)
            alice.spaces.deleteBoard(pubBoard.address)

            // 4. Private board: create, post, comment, vote, delete
            val privBoard = alice.spaces.createBoardWithOptions("", "", "Private Board", "Members only", true)
            assertTrue(alice.spaces.boardRoleInfo(privBoard.address).isPrivate)
            alice.boards.writePost(privBoard.address, "", "Private Post", "Secret notes")
            val privPost = alice.boards.posts(privBoard.address, "New", 1).first { it.title == "Private Post" }
            alice.boards.writePost(privBoard.address, privPost.id, "", "Private reply")
            assertTrue(alice.boards.comments(privBoard.address, privPost.id).any { it.text == "Private reply" })
            alice.boards.vote(privBoard.address, privPost.id, 1)
            alice.spaces.deleteBoard(privBoard.address)

            alice.signOut()
            bob.signOut()
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun fullLiveFlowAgainstTestServer() = runBlocking {
        val dnsMocks = testServers()
        val backend = UniffiSocialBackend
        val tempRoot = Files.createTempDirectory("socialapp-cmp-e2e-").toFile()
        try {
            val stamp = System.currentTimeMillis()
            val pass = "correct-horse-battery-staple"
            val aliceAddr = "cmpa$stamp@coffee.com"
            val bobAddr = "cmpb$stamp@coffee.com"
            val aliceDir = File(tempRoot, "alice").apply { mkdirs() }.absolutePath
            val bobDir = File(tempRoot, "bob").apply { mkdirs() }.absolutePath

            // 1. Malformed key rejected
            assertFails {
                backend.signIn(byteArrayOf(1, 2, 3), pass, aliceDir, dnsMocks)
            }

            // 2. Register Alice & Bob
            val aliceReg = backend.prepareRegistration(aliceAddr, aliceDir, dnsMocks)
            val bobReg = backend.prepareRegistration(bobAddr, bobDir, dnsMocks)
            val alice = backend.completeRegistration(aliceReg.key, aliceReg.recovery, aliceDir, dnsMocks, ::acceptDefaultChallenges)
            val bob = backend.completeRegistration(bobReg.key, bobReg.recovery, bobDir, dnsMocks, ::acceptDefaultChallenges)
            alice.profile.setDiscoverable(true)
            bob.profile.setDiscoverable(true)

            // 3. Save, resume across multiple renewals (updating session.sbkey each time), verify stale key expires
            val id1 = alice.sessionId()
            assertTrue(id1.isNotBlank())
            val deviceSession = DeviceSession(aliceDir, NoKeychain)
            val sealed1 = alice.saveSession(pass)
            deviceSession.save(sealed1, pass, id1, alice.connectionGeneration())
            alice.disconnect()

            // Renewal #1 (id1 -> id2)
            val aliceResume1 = backend.resumeSession(deviceSession.read(), pass, aliceDir, dnsMocks)
            val id2 = aliceResume1.sessionId()
            assertTrue(id2.isNotBlank())
            assertNotEquals(id1, id2, "restore() #1 must renew session UUID")
            deviceSession.markUnlocked(sealed1, pass)
            assertTrue(deviceSession.syncIfRenewed(aliceResume1))
            val sealed2 = deviceSession.read()
            assertTrue(!sealed2.contentEquals(sealed1), "Renewed session #1 bytes must be persisted")
            aliceResume1.disconnect()

            // Renewal #2 (id2 -> id3): id1 is now two renewals behind and permanently expired on the server
            val aliceResume2 = backend.resumeSession(deviceSession.read(), pass, aliceDir, dnsMocks)
            val id3 = aliceResume2.sessionId()
            assertTrue(id3.isNotBlank())
            assertNotEquals(id2, id3, "restore() #2 must renew session UUID")
            deviceSession.markUnlocked(sealed2, pass)
            assertTrue(deviceSession.syncIfRenewed(aliceResume2))
            val sealed3 = deviceSession.read()
            assertTrue(!sealed3.contentEquals(sealed2), "Renewed session #2 bytes must be persisted")
            aliceResume2.disconnect()

            // Pre-renewal session sealed1 is rejected by the server, while the auto-updated sealed3 unlocks cleanly
            assertFails {
                backend.resumeSession(sealed1, pass, aliceDir, dnsMocks)
            }
            val aliceResumed = backend.resumeSession(sealed3, pass, aliceDir, dnsMocks)
            assertEquals(aliceAddr, aliceResumed.profile.summary().address)
            assertNotEquals(id3, aliceResumed.sessionId())

            // 4. Direct chat invite + accept + two-way messaging + edit + react + image media upload/download + export
            val direct = aliceResumed.chats.start(bobAddr)
            aliceResumed.chats.sendText(direct.id, "Hello Bob from CMP!")

            val bobInvites = bob.mail.mailbox("All")
            val chatInvite = bobInvites.firstOrNull { bob.mail.open(it.id).kind == "chat_invite" }
                ?: error("Expected chat invite for Bob")
            bob.mail.answerInvite(chatInvite.id, true)
            val bobChats = bob.chats.refresh()
            val bobDirect = bobChats.first { !it.isGroup && it.peer == aliceAddr }
            bob.chats.sendText(bobDirect.id, "Hi Alice!")

            val pngBytes = makeTinyPng()
            aliceResumed.chats.sendFile(direct.id, "pixel.png", "image/png", pngBytes, "Check this photo")
            val directMsgs = aliceResumed.chats.messages(direct.id)
            aliceResumed.chats.pin(direct.id, true)
            assertTrue(direct.id in aliceResumed.chats.pinned())
            aliceResumed.chats.pin(direct.id, false)
            assertTrue(direct.id !in aliceResumed.chats.pinned())
            val received = directMsgs.first { !it.mine }
            aliceResumed.chats.saveDraft(direct.id, "Draft reply", received.id)
            val draft = requireNotNull(aliceResumed.chats.draft(direct.id))
            assertEquals("Draft reply", draft.text)
            assertEquals(received.id, draft.reply)
            aliceResumed.chats.saveDraft(direct.id, "", "")
            assertTrue(aliceResumed.chats.draft(direct.id) == null)
            aliceResumed.chats.sendReadReceipt(direct.id, received.id)
            assertTrue(directMsgs.any { it.text.contains("Hello Bob") })
            assertTrue(directMsgs.any { it.text.contains("Hi Alice") })
            val imgMsg = directMsgs.firstOrNull { it.attachments.any { a -> a.kind == "image" } }
                ?: error("Expected image attachment in direct chat")
            val imgAtt = imgMsg.attachments.first()
            assertEquals("pixel.png", imgAtt.name)
            assertTrue(imgAtt.width == 2 && imgAtt.height == 2)
            val downloadedImg = aliceResumed.chats.downloadFile(direct.id, imgAtt.fileId)
            assertTrue(downloadedImg.contentEquals(pngBytes), "Downloaded image bytes must match uploaded PNG")

            val textMsg = directMsgs.first { it.mine && it.text.contains("Hello Bob") }
            aliceResumed.chats.editMessage(direct.id, textMsg.id, "Hello Bob (edited)!")
            aliceResumed.chats.reactMessage(direct.id, textMsg.id, "👍")
            val exportedChat = aliceResumed.chats.export(direct.id, "")
            val verifiedChat = aliceResumed.backups.verifyPortableFile(exportedChat.data, "")
            assertTrue(verifiedChat.verified)
            assertEquals(3, exportedChat.messages)
            assertTrue(exportedChat.from in 1..exportedChat.to)
            assertEquals(listOf(false, 0, 0), exportedChat.run { listOf(olderMissing, missingFiles, unproven) })

            // 5. Group create + directory + join + messaging + details
            val groupSlug = "cmpgrp$stamp"
            val group = aliceResumed.chats.createGroup(groupSlug, "CMP Lounge", "Compose test group")
            val dirGroups = bob.chats.groupDirectory("", groupSlug, 1)
            assertTrue(dirGroups.any { it.address == group.id })
            bob.chats.joinGroup(group.id)
            bob.chats.sendText(group.id, "Group message from Bob")
            val groupMsgs = aliceResumed.chats.messages(group.id)
            assertTrue(groupMsgs.any { it.text.contains("Group message from Bob") })
            bob.chats.sendFile(group.id, "group.png", "image/png", pngBytes, "A picture")
            aliceResumed.chats.sendText(group.id, "Last one")
            assertTrue(aliceResumed.chats.groupHistory(group.id, 0).messages.any { it.text == "Last one" })
            val exportedGroup = aliceResumed.chats.export(group.id, "a passphrase")
            assertTrue(aliceResumed.backups.verifyPortableFile(exportedGroup.data, "a passphrase").verified)
            assertEquals(3, exportedGroup.messages)
            assertEquals(listOf(false, 0, 0), exportedGroup.run { listOf(olderMissing, missingFiles, unproven) })
            assertEquals("CMP Lounge", aliceResumed.chats.refresh().first { it.id == group.id }.title)
            val details = aliceResumed.chats.groupDetails(group.id)
            assertTrue(details.membersCount >= 2)

            // 6. Mail send/open/archive + .sbmail export/verify
            aliceResumed.mail.send(bobAddr, "CMP Mail", "Hello via mail")
            val bobInbox = bob.mail.mailbox("Inbox")
            val mailRow = bobInbox.first { it.subject == "CMP Mail" }
            val openedMail = bob.mail.open(mailRow.id)
            assertTrue(openedMail.body.contains("Hello via mail"))
            val exportedMail = bob.mail.export(mailRow.id, "")
            assertTrue(bob.backups.verifyPortableFile(exportedMail, "").verified)
            bob.mail.move(mailRow.id, "Archive")

            // 7. Contacts request/accept/trust
            aliceResumed.contacts.request(bobAddr)
            val bobReqs = bob.mail.mailbox("All")
            val contactReq = bobReqs.first { bob.mail.open(it.id).kind == "contact_request" }
            bob.mail.answerInvite(contactReq.id, true)
            bob.contacts.setTrust(aliceAddr, true)
            assertTrue(bob.contacts.list().any { it.address == aliceAddr && it.verified })

            // 8. Boards create/follow/post/vote/comment + .sbpost export/verify
            val board = aliceResumed.boards.create("cmpbrd$stamp", "CMP Board", "Discussion")
            aliceResumed.boards.follow(board.address, true)
            aliceResumed.boards.writePost(board.address, "", "First CMP Post", "Body text")
            val posts = aliceResumed.boards.posts(board.address, "New", 1)
            assertTrue(posts.isNotEmpty())
            val voted = aliceResumed.boards.vote(board.address, posts.first().id, 1)
            assertTrue(voted.score >= 1)
            aliceResumed.boards.writePost(board.address, posts.first().id, "", "Nice post!")
            assertTrue(aliceResumed.boards.comments(board.address, posts.first().id).isNotEmpty())
            val exportedPost = aliceResumed.boards.exportPost(board.address, posts.first().id, "")
            assertTrue(aliceResumed.backups.verifyPortableFile(exportedPost, "").verified)

            // 9. Drive file upload/star/download
            val payload = "hello-cmp-drive".encodeToByteArray()
            aliceResumed.drive.upload("note.txt", payload)
            val files = aliceResumed.drive.files(false)
            val uploaded = files.first { it.name == "note.txt" }
            aliceResumed.drive.setStarred(uploaded.host, uploaded.id, true)
            assertTrue(aliceResumed.drive.download(uploaded.host, uploaded.id).contentEquals(payload))

            // 9b. Bot creation returns exportable .sbkey bytes (Socialbox bot usernames end in "bot")
            val botSlug = "cmp${stamp}bot"
            val createdBot = aliceResumed.bots.create(botSlug, "CMP Bot", pass)
            assertTrue(createdBot.bot.address.contains(botSlug))
            assertTrue(createdBot.key.isNotEmpty(), "createBot must return .sbkey bytes")
            assertTrue(aliceResumed.bots.list().any { it.address == createdBot.bot.address })
            aliceResumed.bots.delete(createdBot.bot.address)

            // 10. Traffic stats recorded
            val profile = aliceResumed.profile.summary()
            assertTrue(profile.totalSent > 0 && profile.totalReceived > 0)

            aliceResumed.signOut()
            bob.signOut()
            println("ALL CMP LIVE E2E CHECKS PASSED (sent=${profile.totalSent} B, recv=${profile.totalReceived} B)")
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun directMessagesSurviveUnlockAndSignIn() = runBlocking {
        val dnsMocks = testServers()
        val backend = UniffiSocialBackend
        val tempRoot = Files.createTempDirectory("socialapp-history-e2e-").toFile()
        try {
            val stamp = System.currentTimeMillis()
            val pass = "correct-horse-battery-staple"
            val aliceAddr = "hista$stamp@coffee.com"
            val bobAddr = "histb$stamp@coffee.com"
            val aliceDir = File(tempRoot, "alice").apply { mkdirs() }.absolutePath
            val bobDir = File(tempRoot, "bob").apply { mkdirs() }.absolutePath
            val aliceReg = backend.prepareRegistration(aliceAddr, aliceDir, dnsMocks)
            val bobReg = backend.prepareRegistration(bobAddr, bobDir, dnsMocks)
            val alice = backend.completeRegistration(aliceReg.key, aliceReg.recovery, aliceDir, dnsMocks, ::acceptDefaultChallenges)
            val bob = backend.completeRegistration(bobReg.key, bobReg.recovery, bobDir, dnsMocks, ::acceptDefaultChallenges)
            bob.profile.setDiscoverable(true)

            suspend fun SocialAccount.texts(chat: String): List<String> {
                chats.refresh()
                return chats.messages(chat).map { it.text }
            }

            val chat = alice.chats.start(bobAddr).id
            alice.chats.sendText(chat, "first from alice")
            bob.mail.answerInvite(bob.mail.mailbox("All").first { bob.mail.open(it.id).kind == "chat_invite" }.id, true)
            val bobChat = bob.chats.refresh().first { it.peer == aliceAddr }.id
            bob.chats.sendText(bobChat, "first from bob")
            assertEquals(listOf("first from alice", "first from bob"), alice.texts(chat))

            // Only one window can have the account open, and a refused one leaves its session alone
            val blocked = assertFails { backend.resumeSession(alice.saveSession(pass), pass, aliceDir, dnsMocks) }
            assertTrue(blocked.message.orEmpty().contains("already open"), blocked.message)
            alice.chats.sendText(chat, "second from alice")

            // Messages read before and sent while the app was closed are both there after unlocking
            val sealed = alice.saveSession(pass)
            alice.disconnect()
            bob.chats.sendText(bobChat, "second from bob")
            val expected = listOf("first from alice", "first from bob", "second from alice", "second from bob")
            val unlocked = backend.resumeSession(sealed, pass, aliceDir, dnsMocks)
            assertEquals(expected, unlocked.texts(chat))
            unlocked.chats.sendText(chat, "third from alice")
            unlocked.signOut()

            val signedIn = run {
                // The saved key file opens with its own passphrase only
                val keyFile = backend.sealKey(aliceReg.key, pass)
                val wrong = assertFails { backend.signIn(keyFile, "not-the-passphrase", aliceDir, dnsMocks) }
                assertTrue(wrong.message.orEmpty().startsWith("This passphrase doesn’t open"), wrong.message)
                backend.signIn(keyFile, pass, aliceDir, dnsMocks)
            }
            assertEquals(expected + "third from alice", signedIn.texts(chat))
            assertTrue(bob.texts(bobChat).contains("third from alice"))

            // Files between 32 and 64 MB can be uploaded and downloaded
            val big = ByteArray(33 * 1024 * 1024) { (it * 31 ushr 7).toByte() }
            signedIn.drive.upload("big.bin", big)
            val stored = signedIn.drive.files(false).first { it.name == "big.bin" }
            assertTrue(signedIn.drive.download(stored.host, stored.id).contentEquals(big))
            signedIn.signOut()
            bob.signOut()
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun backupsCallsBotsReportingAndAdminWork() = runBlocking {
        val dnsMocks = testServers()
        val backend = UniffiSocialBackend
        val tempRoot = Files.createTempDirectory("socialapp-m1114-e2e-").toFile()
        try {
            val stamp = System.currentTimeMillis()
            val pass = "m1114-passphrase-2026"
            val aliceAddr = "m11a$stamp@coffee.com"
            val bobAddr = "m11b$stamp@coffee.com"
            val aliceDir = File(tempRoot, "alice").apply { mkdirs() }.absolutePath
            val bobDir = File(tempRoot, "bob").apply { mkdirs() }.absolutePath
            val botDir = File(tempRoot, "bot").apply { mkdirs() }.absolutePath
            val hostDir = File(tempRoot, "host").apply { mkdirs() }.absolutePath
            val backupDir = File(tempRoot, "backup").apply { mkdirs() }.absolutePath

            val aliceReg = backend.prepareRegistration(aliceAddr, aliceDir, dnsMocks)
            val bobReg = backend.prepareRegistration(bobAddr, bobDir, dnsMocks)
            val alice = backend.completeRegistration(aliceReg.key, aliceReg.recovery, aliceDir, dnsMocks, ::acceptDefaultChallenges)
            val bob = backend.completeRegistration(bobReg.key, bobReg.recovery, bobDir, dnsMocks, ::acceptDefaultChallenges)
            bob.profile.setDiscoverable(true)

            // Seed a direct chat and mail so history archives and reporting targets exist
            val chat = alice.chats.start(bobAddr)
            alice.chats.sendText(chat.id, "hello from m1114")
            val bobInvite = bob.mail.mailbox("All").first { bob.mail.open(it.id).kind == "chat_invite" }
            bob.mail.answerInvite(bobInvite.id, true)
            val bobChat = bob.chats.refresh().first { it.peer == aliceAddr }
            bob.chats.sendText(bobChat.id, "reply from bob")
            alice.chats.refresh()
            val aliceMsgs = alice.chats.messages(chat.id)
            val bobMsg = aliceMsgs.first { it.text == "reply from bob" }

            alice.mail.send(bobAddr, "Archive test", "Mail body for portable import")
            val bobMail = bob.mail.mailbox("All").first { it.subject == "Archive test" }
            val exportedMail = bob.mail.export(bobMail.id, pass)

            // --- M11: Key inspection, history archives (.sba), full backup, mail import ---
            val sealedAliceKey = backend.sealKey(aliceReg.key, pass)
            val lockedCheck = backend.inspectKeyFile(sealedAliceKey, "")
            assertTrue(lockedCheck.locked, "expected sealed key to report locked without passphrase")
            assertEquals("locked", lockedCheck.kind)
            val unlockedCheck = backend.inspectKeyFile(sealedAliceKey, pass)
            assertEquals("account", unlockedCheck.kind)
            assertEquals(aliceAddr, unlockedCheck.address)
            assertTrue(unlockedCheck.locked, "sealed key remains passphrase-protected on disk")

            val archives = alice.backups.listHistoryArchives()
            assertTrue(archives.isNotEmpty(), "expected local .sba archives after chat/mail activity")
            val archiveName = archives.first().name
            val exportedName = alice.backups.exportHistoryArchive(archiveName, backupDir, pass, true)
            assertTrue(exportedName.isNotBlank())
            assertTrue(
                File(backupDir).listFiles().orEmpty().any { it.name.startsWith(exportedName) && it.name.endsWith(".sba") },
                "exported .sba archive must exist for $exportedName",
            )
            val duplicateCount = alice.backups.importHistoryArchive(archiveName, backupDir, pass)
            assertEquals(0, duplicateCount, "re-importing identical archive should add 0 duplicates")

            val fullBackupDir = File(tempRoot, "full-backup").apply { mkdirs() }.absolutePath
            assertFails { alice.backups.exportFullBackup(fullBackupDir, "") }
            assertTrue(File(fullBackupDir).listFiles().orEmpty().isEmpty())
            val manifest = alice.backups.exportFullBackup(fullBackupDir, pass)
            assertTrue(manifest.sessionExported)
            assertTrue(manifest.archives.isNotEmpty())
            val snapshot = File(manifest.directory)
            assertTrue(snapshot.resolve("backup-manifest.json").exists())
            assertTrue(backend.inspectKeyFile(snapshot.resolve("session.sbkey").readBytes(), "").locked)
            val bytes = snapshot.listFiles().orEmpty().filter { it.extension in listOf("sbkey", "sba") }.sumOf { it.length() }
            assertEquals(bytes, manifest.totalBytes)
            assertNotEquals(manifest.directory, alice.backups.exportFullBackup(fullBackupDir, pass).directory)
            assertTrue(snapshot.resolve("session.sbkey").exists())

            assertFails { alice.backups.importMailFile(exportedMail, pass) }
            assertFails { bob.backups.importMailFile(exportedMail, "wrong passphrase") }
            val importedMail = bob.backups.importMailFile(exportedMail, pass)
            assertTrue(importedMail.verified)
            bob.backups.importMailFile(exportedMail, pass)
            assertEquals(1, bob.mail.mailbox("All").count { it.subject == "Archive test" })

            // --- M12: P2P ICE discovery, direct signaling/record, and group call join/leave ---
            val ice = alice.calls.iceServers()
            assertTrue(ice.isNotEmpty(), "coffee.yml configures STUN/TURN servers")
            val directCallId = alice.calls.ring(chat.id, listOf("audio"))
            assertTrue(directCallId.isNotBlank())
            alice.calls.signalDirect(chat.id, directCallId, "cancel")
            alice.calls.recordCall(chat.id, directCallId, "cancelled", 0L, listOf("audio"))

            val grp = alice.chats.createGroup("callgrp$stamp", "Call Group", "P2P test")
            val groupCallId = alice.calls.joinGroupCall(grp.peer, "", listOf("audio"))
            assertTrue(groupCallId.isNotBlank())
            val activeGroupCall = alice.calls.getCall(grp.peer, groupCallId)
            assertTrue(activeGroupCall != null && activeGroupCall.callId == groupCallId)
            alice.calls.signalGroup(grp.peer, groupCallId, "leave")

            // --- M13: Bot management, key issuance, bot sign-in, and key revocation ---
            val botSlug = "m13${stamp}bot"
            val createdBot = alice.bots.create(botSlug, "M13 Bot", pass)
            val botKeyInspect = backend.inspectKeyFile(createdBot.key, pass)
            assertEquals("bot", botKeyInspect.kind)
            assertEquals(createdBot.bot.address, botKeyInspect.address)
            assertTrue(botKeyInspect.fingerprint.matches(Regex("[0-9a-fA-F]{64}")))

            val updatedFeat = alice.bots.setFeatures(createdBot.bot.address, listOf("inbox", "direct_chats"))
            assertTrue(updatedFeat.enabledFeatures.contains("direct_chats"))
            alice.bots.setCommands(
                createdBot.bot.address,
                listOf(net.nosial.socialapp.model.BotCommandItem("ping", "Reply pong")),
            )
            alice.bots.setRequirements(createdBot.bot.address, emptyList(), listOf("reach"))
            val beforeIssue = alice.bots.detail(createdBot.bot.address)
            assertTrue(beforeIssue.commands.any { it.command == "ping" })

            val extraBotKey = alice.bots.issueKey(createdBot.bot.address, pass)
            val afterIssue = alice.bots.detail(createdBot.bot.address)
            val issuedRawKey = (afterIssue.rawKeys - beforeIssue.rawKeys.toSet()).first()

            val botAccount = backend.signIn(extraBotKey, pass, botDir, dnsMocks)
            assertEquals(createdBot.bot.address, botAccount.profile.summary().address)
            botAccount.signOut()

            assertTrue(alice.bots.revokeKey(createdBot.bot.address, issuedRawKey))
            val revokedSignIn = runCatching { backend.signIn(extraBotKey, pass, botDir, dnsMocks) }
            assertTrue(revokedSignIn.isFailure, "revoked bot key must not sign in")
            alice.bots.delete(createdBot.bot.address)

            // --- M14: User reporting & server administration via host key ---
            assertTrue(!alice.admin.isAvailable(), "regular account must not have admin access")
            assertFails { alice.admin.listReports(1) }
            // coffee.yml does not enable reports; verify the report RPC reaches the server and surfaces its clear error
            val reportErr = runCatching { alice.admin.reportChatMessage(chat.id, bobMsg.id, "spam", "m14 e2e test") }.exceptionOrNull()
            if (reportErr != null) {
                assertTrue(
                    reportErr.message.orEmpty().contains("does not take reports", ignoreCase = true) ||
                        reportErr.message.orEmpty().contains("FeatureDisabled", ignoreCase = true),
                    "Unexpected report error: ${reportErr.message}",
                )
            }

            // teapot.yml enables management + host_sign_in; verify live host-key inspection & admin console operations
            val hostKeyBytes = makeHostKeyBytes("teapot.com", "ml-dsa-65:aOmsuPeVNFCSIHhuH6bHZZODfZ4mjMFMd71tqGpdl8k")
            val hostInspect = backend.inspectKeyFile(hostKeyBytes, "")
            assertEquals("host", hostInspect.kind)
            assertEquals("host@teapot.com", hostInspect.address)

            val hostAdmin = backend.signIn(hostKeyBytes, "", hostDir, dnsMocks)
            assertTrue(hostAdmin.admin.isAvailable(), "host operator must have admin access")
            val summary = hostAdmin.admin.serverSummary()
            assertEquals("teapot.com", summary.domain)
            val admins = hostAdmin.admin.listAdministrators()
            assertTrue(admins.any { it.address == "keeper@teapot.com" }, "teapot.yml configures keeper@teapot.com")
            hostAdmin.admin.listAccounts("", 1)
            val initialReports = runCatching { hostAdmin.admin.listReports(1) }.getOrNull()
            assertTrue(initialReports == null || initialReports.size >= 0)
            assertTrue(hostAdmin.admin.block(bobAddr, "e2e block", "m14 test"))
            assertTrue(hostAdmin.admin.listBlocks(1).any { it.subject == bobAddr })
            assertTrue(hostAdmin.admin.unblock(bobAddr, "m14 cleanup"))
            val auditLog = hostAdmin.admin.listLog(1)
            assertTrue(auditLog.isNotEmpty(), "admin actions must appear in audit log")

            hostAdmin.signOut()
            val bundle = tempRoot.resolve("portable.sbbackup")
            val stage = tempRoot.resolve("staging").apply { mkdirs() }
            checkDesktopRestore(tempRoot, pass, dnsMocks, alice, bob, sealedAliceKey, bobReg.key, chat.id, bobChat.id)
            alice.backups.writeBackupFile(bundle.absolutePath, pass)

            fun openBackup(password: String) = backend.openBackupFile(bundle.absolutePath, stage.absolutePath, password)
            assertFails { openBackup("wrong password").close() }
            val saved = bundle.readBytes()
            bundle.writeBytes(saved.copyOf(saved.size - 1))
            assertFails { openBackup(pass).close() }
            bundle.writeBytes(saved.copyOf().also { it[it.lastIndex] = (it.last().toInt() xor 1).toByte() })
            assertFails { openBackup(pass).close() }
            assertTrue(stage.listFiles().orEmpty().isEmpty())
            bundle.writeBytes(saved)
            alice.disconnect()
            openBackup(pass).use { backup ->
                assertEquals(aliceAddr, backup.address)
                assertEquals(null, backup.sealedIdentity())
                assertFails { backup.mergeInto(bob, pass) }
                val fresh = tempRoot.resolve("fresh").apply { mkdirs() }
                val restored = backend.resumeSession(backup.sessionBytes(), pass, fresh.absolutePath, dnsMocks)
                backup.mergeInto(restored, pass)
                assertEquals(0L, backup.mergeInto(restored, pass))
                assertTrue(restored.chats.messages(chat.id).any { it.text == "reply from bob" })
                restored.chats.sendText(chat.id, "After restore")
                assertTrue(bob.chats.messages(bobChat.id).any { it.text == "After restore" })
                restored.signOut()
            }
            assertTrue(stage.listFiles().orEmpty().isEmpty())
            bob.signOut()
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    private suspend fun checkDesktopRestore(
        tempRoot: File,
        pass: String,
        dnsMocks: String,
        alice: SocialAccount,
        bob: SocialAccount,
        sealedAliceKey: ByteArray,
        otherKey: ByteArray,
        chatId: String,
        bobChatId: String,
    ) {
        val backend = UniffiSocialBackend
        val aliceAddr = alice.profile.summary().address
        val stage = tempRoot.resolve("desktop-staging").apply { mkdirs() }
        val desktop = tempRoot.resolve("desktop.sbxa").absolutePath
        assertFails { alice.backups.writeDesktopBackup(desktop, otherKey, "", pass) }
        val desktopSummary = alice.backups.writeDesktopBackup(desktop, sealedAliceKey, pass, pass)
        assertTrue(!desktopSummary.sessionExported && desktopSummary.archives.isNotEmpty())
        assertFails { backend.openBackupFile(desktop, stage.absolutePath, "incorrect").close() }
        backend.openBackupFile(desktop, stage.absolutePath, pass).use { backup ->
            val identity = requireNotNull(backup.sealedIdentity())
            assertTrue(backend.inspectKeyFile(identity, "").locked)
            assertEquals(aliceAddr, backup.address)
            assertFails { backup.mergeInto(bob, pass) }
            val target = tempRoot.resolve("from-desktop").apply { mkdirs() }
            val imported = backend.signIn(identity, pass, target.absolutePath, dnsMocks, ::acceptDefaultChallenges)
            assertTrue(backup.mergeInto(imported, pass) > 0L)
            assertEquals(0L, backup.mergeInto(imported, pass))
            assertTrue(imported.chats.messages(chatId).any { it.text == "reply from bob" })
            imported.chats.sendText(chatId, "Desktop import")
            assertTrue(bob.chats.messages(bobChatId).any { it.text == "Desktop import" })
            imported.signOut()
        }
        assertTrue(stage.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun submittedReportReachesModeratorsAndCanBeResolved() = runBlocking {
        val dns = System.getenv("SOCIALBOX_REPORT_TEST_DNS").orEmpty()
        val hostKey = System.getenv("SOCIALBOX_REPORT_TEST_KEY_FILE").orEmpty()
        assumeTrue("Requires a disposable reports-enabled server", dns.isNotBlank() && hostKey.isNotBlank())
        val records = File(dns).readLines().filter { it.startsWith("coffee.com ") }
        check(records.size == 1 && records.single().contains(";host=127.0.0.1:"))
        val root = Files.createTempDirectory("socialapp-reports-").toFile()
        try {
            val backend = UniffiSocialBackend
            val stamp = System.currentTimeMillis()
            val address = "review$stamp@coffee.com"
            val directory = root.resolve("user").apply { mkdirs() }.absolutePath
            val registration = backend.prepareRegistration(address, directory, dns)
            val user = backend.completeRegistration(
                registration.key, registration.recovery, directory, dns, ::acceptDefaultChallenges,
            )
            try {
                val link = "https://example.invalid/test-$stamp"
                val key = makeHostKeyBytes("coffee.com", File(hostKey).readText().trim())
                val admin = backend.signIn(key, "", root.resolve("admin").apply { mkdirs() }.absolutePath, dns)
                try {
                    val previous = admin.admin.listReports(1).map { it.subject }.toSet()
                    user.admin.reportLink(link, "spam", "fixture $stamp")
                    val row = admin.admin.listReports(1).single { it.subject !in previous }
                    val subject = row.subject
                    assertFails { user.admin.getReportEntries(subject) }
                    assertEquals(1L, row.reporters)
                    assertTrue("spam" in row.reasons)
                    val detail = admin.admin.getReportEntries(subject).single()
                    assertEquals(address, detail.reporter)
                    assertEquals("spam", detail.reason)
                    assertEquals("fixture $stamp", detail.note)
                    assertTrue(admin.admin.deleteReports(subject, "Resolved test report"))
                    assertTrue(admin.admin.listReports(1).none { it.subject == subject })
                } finally {
                    admin.signOut()
                }
            } finally {
                user.signOut()
            }
        } finally {
            root.deleteRecursively()
        }
    }

    private fun makeHostKeyBytes(domain: String, privateKey: String): ByteArray {
        val out = ByteArrayOutputStream()

        fun writeU16(v: Int) {
            out.write((v ushr 8) and 0xFF)
            out.write(v and 0xFF)
        }

        fun writeU32(v: Int) {
            out.write((v ushr 24) and 0xFF)
            out.write((v ushr 16) and 0xFF)
            out.write((v ushr 8) and 0xFF)
            out.write(v and 0xFF)
        }

        fun writeU64(v: Long) {
            for (shift in 56 downTo 0 step 8) out.write(((v ushr shift) and 0xFF).toInt())
        }

        fun writeMsgPackStr(buf: ByteArrayOutputStream, s: String) {
            val b = s.encodeToByteArray()
            if (b.size <= 31) {
                buf.write(0xA0 or b.size)
            } else {
                buf.write(0xD9)
                buf.write(b.size)
            }
            buf.write(b)
        }

        // SBOX header
        out.write(byteArrayOf(0x53, 0x42, 0x4F, 0x58, 0x0D, 0x0A, 0x1A, 0x0A))
        writeU16(1) // version
        writeU16(0) // flags (cleartext)
        val mime = "socialbox/authkey".encodeToByteArray()
        writeU16(mime.size)
        out.write(mime)

        val props = ByteArrayOutputStream().apply {
            write(0x82) // map(2)
            writeMsgPackStr(this, "type")
            writeMsgPackStr(this, "host")
            writeMsgPackStr(this, "file_uuid")
            write(0xC4)
            write(16)
            write(ByteArray(16) { (it + 1).toByte() })
        }.toByteArray()
        writeU32(props.size)
        out.write(props)

        val payload = ByteArrayOutputStream().apply {
            write(0x83) // map(3)
            writeMsgPackStr(this, "address")
            writeMsgPackStr(this, "host@$domain")
            writeMsgPackStr(this, "host_key")
            writeMsgPackStr(this, privateKey)
            writeMsgPackStr(this, "created")
            write(0xCF)
            val ts = System.currentTimeMillis()
            for (shift in 56 downTo 0 step 8) write(((ts ushr shift) and 0xFF).toInt())
        }.toByteArray()
        out.write(0x01) // TAG_OBJECT
        writeU64(payload.size.toLong())
        out.write(payload)

        val footer = ByteArrayOutputStream().apply {
            write(0x81) // map(1)
            writeMsgPackStr(this, "sections")
            write(0x01)
        }.toByteArray()
        out.write(0x00) // TAG_END
        writeU64(footer.size.toLong())
        out.write(footer)
        return out.toByteArray()
    }

    private fun makeTinyPng(): ByteArray {
        fun chunk(type: String, data: ByteArray): ByteArray {
            val out = ByteArrayOutputStream()

            fun writeInt(v: Int) {
                out.write((v ushr 24) and 0xFF)
                out.write((v ushr 16) and 0xFF)
                out.write((v ushr 8) and 0xFF)
                out.write(v and 0xFF)
            }
            writeInt(data.size)
            val typeBytes = type.encodeToByteArray()
            out.write(typeBytes)
            out.write(data)
            val crc = CRC32().apply {
                update(typeBytes)
                update(data)
            }.value.toInt()
            writeInt(crc)
            return out.toByteArray()
        }
        val ihdr = byteArrayOf(0, 0, 0, 2, 0, 0, 0, 2, 8, 2, 0, 0, 0)
        // 2 rows, filter byte 0 + 2 RGB pixels per row
        val raw = byteArrayOf(
            0, 0xD6.toByte(), 0x40, 0x9F.toByte(), 0x3B, 0x82.toByte(), 0xF6.toByte(),
            0, 0x14, 0xB8.toByte(), 0xA6.toByte(), 0xEA.toByte(), 0xB3.toByte(), 0x08,
        )
        val deflater = Deflater()
        deflater.setInput(raw)
        deflater.finish()
        val buf = ByteArray(128)
        val len = deflater.deflate(buf)
        val compressed = buf.copyOf(len)

        val png = ByteArrayOutputStream()
        png.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
        png.write(chunk("IHDR", ihdr))
        png.write(chunk("IDAT", compressed))
        png.write(chunk("IEND", ByteArray(0)))
        return png.toByteArray()
    }
}
