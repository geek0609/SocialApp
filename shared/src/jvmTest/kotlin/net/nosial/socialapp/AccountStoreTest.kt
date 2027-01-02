package net.nosial.socialapp

import kotlinx.coroutines.runBlocking
import net.nosial.socialapp.model.*
import net.nosial.socialapp.platform.AccountPrefs
import net.nosial.socialapp.platform.AccountStore
import net.nosial.socialapp.platform.DeviceKeychain
import java.io.File
import java.nio.file.Files
import kotlin.test.*

private class MapKeychain : (String) -> DeviceKeychain {
    val keys = mutableMapOf<String, String>()
    val deleted = mutableSetOf<String>()

    override fun invoke(directory: String): DeviceKeychain = object : DeviceKeychain {
        override fun key(create: Boolean): String? =
            keys[directory] ?: if (create) "key-${directory.hashCode()}".also { keys[directory] = it } else null

        override fun delete() {
            keys.remove(directory)
            deleted += directory
        }
    }
}

private class MigrationStubAccount(
    private val addr: String,
    private val sid: String = "sess-1",
) : SocialAccount {
    var disconnected = false
    override suspend fun devices() = emptyList<DeviceInfo>()
    override suspend fun revokeDevice(fingerprint: String, key: ByteArray, password: String, compromised: Boolean) {}
    override fun saveSession(password: String): ByteArray = "exported:$addr:$password".encodeToByteArray()
    override fun sessionId(): String = sid
    override fun connectionGeneration(): Long = 1L
    override fun profile(): AccountProfile = AccountProfile(addr, addr.substringAfter('@'), 0, 0, emptyList())
    override suspend fun verifyPortableFile(bytes: ByteArray, password: String) = error("unused")
    override suspend fun refreshChats() = emptyList<Conversation>()
    override suspend fun startChat(address: String) = error("unused")
    override suspend fun messages(id: String) = emptyList<ChatMessage>()
    override suspend fun downloadChatFile(chatId: String, fileId: String) = ByteArray(0)
    override suspend fun sendText(id: String, text: String, replyTo: String) {}
    override suspend fun sendChatFile(id: String, name: String, contentType: String, data: ByteArray, caption: String, replyTo: String) {}
    override suspend fun editMessage(id: String, messageId: String, text: String) {}
    override suspend fun deleteMessage(id: String, messageId: String) {}
    override suspend fun reactMessage(id: String, messageId: String, emoji: String) {}
    override suspend fun exportChat(id: String, password: String) = error("unused")
    override suspend fun groupDirectory(domain: String, query: String, page: Long) = emptyList<SpaceSummary>()
    override suspend fun joinGroup(address: String) = error("unused")
    override suspend fun leaveGroup(address: String) {}
    override suspend fun createGroup(name: String, title: String, description: String) = error("unused")
    override suspend fun groupDetails(address: String) = error("unused")
    override suspend fun contacts() = emptyList<ContactItem>()
    override suspend fun requestContact(address: String) {}
    override suspend fun updateContact(address: String, displayName: String, notes: String) {}
    override suspend fun setContactTrust(address: String, trusted: Boolean) {}
    override suspend fun setContactBlocked(address: String, blocked: Boolean) {}
    override suspend fun deleteContact(address: String) {}
    override suspend fun mailbox(folder: String) = emptyList<MailSummary>()
    override suspend fun openMail(id: String) = error("unused")
    override suspend fun answerInvite(id: String, accept: Boolean) {}
    override suspend fun moveMail(id: String, folder: String) {}
    override suspend fun setMailFlag(id: String, flag: String, value: Boolean) {}
    override suspend fun exportMail(id: String, password: String) = ByteArray(0)
    override suspend fun sendMail(to: String, subject: String, text: String, replyToId: String) {}
    override suspend fun files(includeTrash: Boolean) = emptyList<FileItem>()
    override suspend fun uploadFile(name: String, data: ByteArray) {}
    override suspend fun downloadFile(host: String, id: String) = ByteArray(0)
    override suspend fun setFileStarred(host: String, id: String, starred: Boolean) {}
    override suspend fun setFileTrashed(host: String, id: String, trashed: Boolean) {}
    override suspend fun boards() = emptyList<SpaceSummary>()
    override suspend fun boardDirectory(domain: String, query: String, page: Long) = emptyList<SpaceSummary>()
    override suspend fun followBoard(address: String, subscribe: Boolean) {}
    override suspend fun createBoard(name: String, title: String, description: String) = error("unused")
    override suspend fun boardTimeline(limit: Int) = emptyList<BoardPost>()
    override suspend fun boardPosts(address: String, sort: String, page: Long) = emptyList<BoardPost>()
    override suspend fun postComments(address: String, postId: String) = emptyList<BoardPost>()
    override suspend fun writePost(address: String, parentId: String, title: String, text: String) {}
    override suspend fun voteItem(address: String, itemId: String, value: Int) = error("unused")
    override suspend fun exportPost(address: String, postId: String, password: String) = ByteArray(0)
    override suspend fun bots() = emptyList<BotSummary>()
    override suspend fun createBot(username: String, displayName: String, password: String) = error("unused")
    override suspend fun deleteBot(address: String) {}
    override suspend fun setDiscoverable(discoverable: Boolean) {}
    override suspend fun disconnect() { disconnected = true }
    override suspend fun signOut() {}
}

private class MigrationStubBackend(
    private val onResume: (ByteArray, String, String) -> SocialAccount,
) : SocialBackend {
    override suspend fun signIn(key: ByteArray, password: String, directory: String, dnsMocks: String, answer: AnswerQuestion, prefs: ConnectionPrefs) = error("unused")
    override suspend fun prepareRegistration(address: String, directory: String, dnsMocks: String, prefs: ConnectionPrefs) = error("unused")
    override suspend fun completeRegistration(key: ByteArray, recovery: String, directory: String, dnsMocks: String, answer: AnswerQuestion, prefs: ConnectionPrefs) = error("unused")
    override fun sealKey(key: ByteArray, password: String) = key
    override suspend fun resumeSession(bytes: ByteArray, password: String, directory: String, dnsMocks: String, prefs: ConnectionPrefs) =
        onResume(bytes, password, directory)
    override suspend fun probeHttps(address: String, directory: String, dnsMocks: String) = true
    override fun inspectPortableFile(bytes: ByteArray, password: String) = error("unused")
}

class AccountStoreTest {
    @Test
    fun legacySessionMigratesOnceAndVerifiesReopen() = runBlocking {
        val root = Files.createTempDirectory("socialapp-migrate-").toFile()
        try {
            val keychains = MapKeychain()
            val store = AccountStore(root.path, keychains)
            val legacySession = store.sessionFor(AccountStore.LEGACY_SLOT)
            legacySession.save("legacy-bytes".encodeToByteArray(), "correct-horse-pass", inKeychain = false)
            File(root, "history.db").writeText("kept-direct-history")

            assertEquals(listOf(AccountStore.LEGACY_SLOT), store.listAccounts().map { it.slotId })

            var resumedDir = ""
            var resumedBytes = ByteArray(0)
            val legacyAccount = MigrationStubAccount("alice@coffee.com")
            val backend = MigrationStubBackend { bytes, _, dir ->
                resumedBytes = bytes
                resumedDir = dir
                assertTrue(File(dir, "history.db").isFile)
                assertEquals("kept-direct-history", File(dir, "history.db").readText())
                MigrationStubAccount("alice@coffee.com", sid = "sess-2")
            }

            val (slot, reopened) = store.migrateLegacy(
                legacyAccount = legacyAccount,
                secret = "correct-horse-pass",
                inKeychain = false,
                dnsMocks = "",
                backend = backend,
            )

            assertTrue(legacyAccount.disconnected)
            assertEquals("alice@coffee.com", slot.address)
            assertEquals(slot.directory, resumedDir)
            assertTrue(resumedBytes.decodeToString().contains("alice@coffee.com"))
            assertEquals("sess-2", reopened.sessionId())
            assertFalse(File(root, "session.sbkey").exists())

            val reloaded = AccountStore(root.path, keychains)
            val listed = reloaded.listAccounts()
            assertEquals(1, listed.size)
            assertEquals("alice@coffee.com", listed.single().address)
            assertFalse(listed.single().legacy)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun failedLegacyMigrationPreservesRecoverableOriginal() = runBlocking {
        val root = Files.createTempDirectory("socialapp-migrate-fail-").toFile()
        try {
            val keychains = MapKeychain()
            val store = AccountStore(root.path, keychains)
            val original = "original-legacy-session".encodeToByteArray()
            store.sessionFor(AccountStore.LEGACY_SLOT).save(original, "correct-horse-pass", inKeychain = false)

            val backend = MigrationStubBackend { _, _, _ -> error("Reopen verification failed") }
            assertFails {
                store.migrateLegacy(
                    legacyAccount = MigrationStubAccount("alice@coffee.com"),
                    secret = "correct-horse-pass",
                    inKeychain = false,
                    dnsMocks = "",
                    backend = backend,
                )
            }

            val legacyFile = File(root, "session.sbkey")
            assertTrue(legacyFile.isFile)
            assertContentEquals(original, legacyFile.readBytes())
            val listed = AccountStore(root.path, keychains).listAccounts()
            assertEquals(1, listed.size)
            assertTrue(listed.single().legacy)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun twoAccountsIsolateStorageKeysPreferencesAndForgetIndividually() {
        val root = Files.createTempDirectory("socialapp-multi-").toFile()
        try {
            val keychains = MapKeychain()
            val store = AccountStore(root.path, keychains)
            val alice = store.registerAccount("alice@coffee.com")
            val bob = store.registerAccount("bob@teapot.com")
            assertNotEquals(alice.slotId, bob.slotId)
            assertNotEquals(alice.directory, bob.directory)

            val aliceKey = store.sessionFor(alice.slotId).newKey()!!
            val bobKey = store.sessionFor(bob.slotId).newKey()!!
            assertNotEquals(aliceKey, bobKey)

            store.sessionFor(alice.slotId).save("alice-sess".encodeToByteArray(), aliceKey, inKeychain = true)
            store.sessionFor(bob.slotId).save("bob-sess".encodeToByteArray(), bobKey, inKeychain = true)
            store.savePrefs(
                alice.slotId,
                AccountPrefs(
                    accentName = "Blue",
                    idleTimeoutMinutes = 15,
                    transport = "ws",
                    timeoutSecs = 60,
                    proxyRemote = true,
                    dnsServer = "9.9.9.9",
                ),
            )
            store.savePrefs(bob.slotId, AccountPrefs(accentName = "Teal", idleTimeoutMinutes = 30, keepDriveCopies = true))
            val ledger1 = store.recordTraffic(
                alice.slotId,
                AccountProfile("alice@coffee.com", "coffee.com", 1000, 2000, listOf(TrafficPart("coffee.com", "Tcp", 1000, 2000))),
            )
            assertEquals(1000L, ledger1.todaySent)
            assertEquals(2000L, ledger1.allTimeReceived)
            val ledger2 = store.recordTraffic(
                alice.slotId,
                AccountProfile("alice@coffee.com", "coffee.com", 1500, 2600, listOf(TrafficPart("coffee.com", "Tcp", 1500, 2600))),
            )
            assertEquals(1500L, ledger2.todaySent)
            assertEquals(2600L, ledger2.allTimeReceived)
            assertEquals(1500L to 2600L, ledger2.byServer["coffee.com"])
            File(alice.directory, "local-history.dat").writeText("alice-only")
            File(bob.directory, "local-history.dat").writeText("bob-only")

            // Simulate restart with a fresh AccountStore instance
            val reopened = AccountStore(root.path, keychains)
            val accounts = reopened.listAccounts()
            assertEquals(setOf("alice@coffee.com", "bob@teapot.com"), accounts.map { it.address }.toSet())
            assertEquals(
                AccountPrefs("Blue", 15, "ws", 60, true, "9.9.9.9"),
                reopened.prefsFor(alice.slotId),
            )
            assertEquals(AccountPrefs("Teal", 30, keepDriveCopies = true), reopened.prefsFor(bob.slotId))
            assertEquals(1500L, reopened.trafficLedger(alice.slotId).allTimeSent)
            assertEquals("alice-only", File(alice.directory, "local-history.dat").readText())
            assertEquals("bob-only", File(bob.directory, "local-history.dat").readText())

            // Forget Alice locally and verify Bob stays untouched
            reopened.forgetAccount(alice.slotId, eraseLocalData = true)
            assertFalse(File(alice.directory).exists())
            assertTrue(alice.directory in keychains.deleted)
            assertTrue(File(bob.directory, "local-history.dat").isFile)
            assertEquals(listOf("bob@teapot.com"), reopened.listAccounts().map { it.address })
            assertEquals(bob.slotId, reopened.activeSlotId())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun trafficAccountingSeparatesTransportsAndInstances() {
        val rootA = Files.createTempDirectory("socialapp-traffic-a-").toFile()
        val rootB = Files.createTempDirectory("socialapp-traffic-b-").toFile()
        try {
            val storeA = AccountStore(rootA.path, MapKeychain())
            val storeB = AccountStore(rootB.path, MapKeychain())
            val slotA = storeA.registerAccount("alice@coffee.com")
            val slotB = storeB.registerAccount("alice@coffee.com")

            val first = storeA.recordTraffic(
                slotA.slotId,
                AccountProfile(
                    "alice@coffee.com",
                    "coffee.com",
                    300,
                    700,
                    listOf(
                        TrafficPart("coffee.com", "Tcp", 200, 500),
                        TrafficPart("coffee.com", "Http", 100, 200),
                    ),
                ),
            )
            assertEquals(300L to 700L, first.byServer["coffee.com"])

            val second = storeA.recordTraffic(
                slotA.slotId,
                AccountProfile(
                    "alice@coffee.com",
                    "coffee.com",
                    350,
                    780,
                    listOf(
                        TrafficPart("coffee.com", "Tcp", 230, 550),
                        TrafficPart("coffee.com", "Http", 120, 230),
                    ),
                ),
            )
            assertEquals(350L to 780L, second.byServer["coffee.com"])

            // A separate AccountStore instance with the same slotId must not share in-memory deltas.
            val other = storeB.recordTraffic(
                slotB.slotId,
                AccountProfile(
                    "alice@coffee.com",
                    "coffee.com",
                    350,
                    780,
                    listOf(TrafficPart("coffee.com", "Tcp", 350, 780)),
                ),
            )
            assertEquals(350L, other.todaySent)
            assertEquals(780L, other.todayReceived)
        } finally {
            rootA.deleteRecursively()
            rootB.deleteRecursively()
        }
    }
}
