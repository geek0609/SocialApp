package org.socialbox.socialapp

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CompletableDeferred
import org.socialbox.socialapp.model.*
import org.socialbox.socialapp.platform.DeviceSession
import org.socialbox.socialapp.theme.AppUiSettings
import org.socialbox.socialapp.theme.SocialAppTheme
import org.socialbox.socialapp.ui.MoreTab
import org.socialbox.socialapp.ui.TextPromptDialog
import java.nio.file.Files
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private class FakeBackend(
    private val resumedAccount: SocialAccount = FakeAccount(initialSessionId = "sess-resumed"),
) : SocialBackend {
    override suspend fun signIn(key: ByteArray, password: String, directory: String, dnsMocks: String): SocialAccount =
        FakeAccount()

    override suspend fun prepareRegistration(
        address: String,
        password: String,
        directory: String,
        dnsMocks: String,
    ): RegistrationResult = RegistrationResult(ByteArray(4), "REC-1234")

    override suspend fun completeRegistration(
        key: ByteArray,
        password: String,
        recovery: String,
        directory: String,
        dnsMocks: String,
    ): SocialAccount = FakeAccount()

    override suspend fun resumeSession(
        bytes: ByteArray,
        password: String,
        directory: String,
        dnsMocks: String,
    ): SocialAccount = resumedAccount

    override suspend fun probeHttps(address: String, directory: String, dnsMocks: String): Boolean = true

    override fun inspectPortableFile(bytes: ByteArray, password: String): PortablePreview =
        PortablePreview("chat", true, "Offline signatures valid", "Test", "1 message", "Hello")
}

private class FakeAccount(
    private val failSend: Boolean = false,
    private val failSignOut: Boolean = false,
    initialSessionId: String = "sess-initial",
    initialGeneration: Long = 1L,
    private val onMessages: (suspend (String) -> List<ChatMessage>)? = null,
    private val botKeyBytes: ByteArray = "bot-secret-key".encodeToByteArray(),
) : SocialAccount {
    var currentSessionId: String = initialSessionId
    var currentGeneration: Long = initialGeneration
    var saveSessionCalls: Int = 0
        private set

    val chatsList = listOf(
        Conversation(
            id = "#lounge@nosial.net",
            peer = "#lounge@nosial.net",
            title = "Lounge Chat",
            isGroup = true,
            state = "group",
        ),
    )

    val chatMessages = listOf(
        ChatMessage(
            id = "m1",
            author = "netkas@nosial.net",
            text = "ColA ColB",
            body = listOf(
                MarkupNode(
                    tag = "table",
                    text = "",
                    children = listOf(
                        MarkupNode(
                            tag = "thead",
                            text = "",
                            children = listOf(
                                MarkupNode(
                                    tag = "tr",
                                    text = "",
                                    children = listOf(
                                        MarkupNode("th", "", children = listOf(MarkupNode("", "ColA"))),
                                        MarkupNode("th", "", children = listOf(MarkupNode("", "ColB"))),
                                    ),
                                ),
                            ),
                        ),
                    ),
                ),
            ),
            mine = false,
            time = 1_798_500_000_000L,
        ),
        ChatMessage(
            id = "m2",
            author = "netkas@nosial.net",
            text = "",
            attachments = listOf(
                ChatAttachment(
                    kind = "file",
                    fileId = "file-1",
                    previewId = "",
                    name = "screenshot.png",
                    subtitle = "image/png",
                    size = 42_000,
                    width = 800,
                    height = 600,
                    durationMs = 0,
                ),
            ),
            mine = false,
            time = 1_798_500_060_000L,
        ),
    )

    override fun saveSession(password: String): ByteArray {
        saveSessionCalls += 1
        return "session:$currentSessionId:$currentGeneration:$password".encodeToByteArray()
    }

    override fun sessionId(): String = currentSessionId
    override fun connectionGeneration(): Long = currentGeneration

    override fun profile(): AccountProfile = AccountProfile(
        address = "ashwin@nosial.net",
        domain = "nosial.net",
        totalSent = 4096,
        totalReceived = 8192,
        parts = listOf(TrafficPart("nosial.net", "Quic", 4096, 8192)),
    )

    override suspend fun verifyPortableFile(bytes: ByteArray, password: String): PortablePreview =
        PortablePreview("mail", true, "Confirmed", "Hello", "From alice", "Body")

    override suspend fun refreshChats(): List<Conversation> = chatsList
    override suspend fun startChat(address: String): Conversation = chatsList.first()
    override suspend fun messages(id: String): List<ChatMessage> = onMessages?.invoke(id) ?: chatMessages
    override suspend fun downloadChatFile(chatId: String, fileId: String): ByteArray = ByteArray(0)
    override suspend fun sendText(id: String, text: String, replyTo: String) {
        if (failSend) error("Network unreachable")
    }

    override suspend fun sendChatFile(
        id: String,
        name: String,
        contentType: String,
        data: ByteArray,
        caption: String,
        replyTo: String,
    ) {}

    override suspend fun editMessage(id: String, messageId: String, text: String) {}
    override suspend fun deleteMessage(id: String, messageId: String) {}
    override suspend fun reactMessage(id: String, messageId: String, emoji: String) {}
    override suspend fun exportChat(id: String, password: String): ByteArray = ByteArray(4)
    override suspend fun groupDirectory(domain: String, query: String, page: Long): List<SpaceSummary> = emptyList()
    override suspend fun joinGroup(address: String): Conversation = chatsList.first()
    override suspend fun leaveGroup(address: String) {}
    override suspend fun createGroup(name: String, title: String, description: String): Conversation = chatsList.first()
    override suspend fun groupDetails(address: String): SpaceDetails =
        SpaceDetails("#lounge@nosial.net", "Lounge Chat", "Public", "netkas@nosial.net", 2, listOf("netkas@nosial.net"))

    override suspend fun contacts(): List<ContactItem> = listOf(
        ContactItem("netkas@nosial.net", "Netkas", "", "trusted", verified = true, blocked = false),
    )

    override suspend fun requestContact(address: String) {}
    override suspend fun updateContact(address: String, displayName: String, notes: String) {}
    override suspend fun setContactTrust(address: String, trusted: Boolean) {}
    override suspend fun setContactBlocked(address: String, blocked: Boolean) {}
    override suspend fun deleteContact(address: String) {}

    override suspend fun mailbox(folder: String): List<MailSummary> = listOf(
        MailSummary("mail1", "Welcome", "netkas@nosial.net", "Hello there", 1_798_500_000_000L, true, false, "Mail", 0),
    )

    override suspend fun openMail(id: String): MailDetail =
        MailDetail("mail1", "mail", "Welcome", "netkas@nosial.net", "Hello there", emptyList(), 1_798_500_000_000L, true)

    override suspend fun answerInvite(id: String, accept: Boolean) {}
    override suspend fun moveMail(id: String, folder: String) {}
    override suspend fun setMailFlag(id: String, flag: String, value: Boolean) {}
    override suspend fun exportMail(id: String, password: String): ByteArray = ByteArray(4)
    override suspend fun sendMail(to: String, subject: String, text: String, replyToId: String) {}

    override suspend fun files(includeTrash: Boolean): List<FileItem> = emptyList()
    override suspend fun uploadFile(name: String, data: ByteArray) {}
    override suspend fun downloadFile(host: String, id: String): ByteArray = ByteArray(0)
    override suspend fun setFileStarred(host: String, id: String, starred: Boolean) {}
    override suspend fun setFileTrashed(host: String, id: String, trashed: Boolean) {}

    override suspend fun boards(): List<SpaceSummary> = listOf(
        SpaceSummary("!technology@nosial.net", "technology", "Tech board", 3, false),
    )

    override suspend fun boardDirectory(domain: String, query: String, page: Long): List<SpaceSummary> = boards()
    override suspend fun followBoard(address: String, subscribe: Boolean) {}
    override suspend fun createBoard(name: String, title: String, description: String): SpaceSummary = boards().first()
    override suspend fun boardTimeline(limit: Int): List<BoardPost> = listOf(
        BoardPost("p1", "!technology@nosial.net", "ashwin@nosial.net", "Compose Multiplatform", "Works great", emptyList(), emptyList(), 5, 0, 0, null, 1_798_500_000_000L),
    )

    override suspend fun boardPosts(address: String, sort: String, page: Long): List<BoardPost> = boardTimeline(10)
    override suspend fun postComments(address: String, postId: String): List<BoardPost> = emptyList()
    override suspend fun writePost(address: String, parentId: String, title: String, text: String) {}
    override suspend fun voteItem(address: String, itemId: String, value: Int): BoardPost = boardTimeline(1).first()
    override suspend fun exportPost(address: String, postId: String, password: String): ByteArray = ByteArray(4)

    override suspend fun bots(): List<BotSummary> = emptyList()
    override suspend fun createBot(username: String, displayName: String, password: String): CreatedBot = CreatedBot(
        bot = BotSummary("$username@nosial.net", 1_798_500_000_000L, 0),
        key = botKeyBytes,
    )
    override suspend fun deleteBot(address: String) {}

    override suspend fun setDiscoverable(discoverable: Boolean) {}
    override suspend fun disconnect() {}
    override suspend fun signOut() {
        if (failSignOut) error("Network unreachable")
    }
}

@OptIn(ExperimentalTestApi::class)
class SocialAppUiTest {
    private fun SemanticsNodeInteraction.assertMasked(length: Int) {
        val config = fetchSemanticsNode().config
        assertTrue(SemanticsProperties.Password in config)
        assertFalse(SemanticsActions.CopyText in config)
        assertFalse(SemanticsActions.CutText in config)
        val layouts = mutableListOf<TextLayoutResult>()
        performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertEquals("•".repeat(length), layouts.single().layoutInput.text.text)
    }

    @Test
    fun encryptedFilePromptMasksInputAndSubmitsExactValue() = runComposeUiTest {
        var submitted: String? = null
        setContent {
            SocialAppTheme(useCustomFont = false) {
                TextPromptDialog(
                    title = "Open file",
                    label = "File passphrase",
                    obscure = true,
                    onDismiss = {},
                    onConfirm = { submitted = it },
                )
            }
        }
        val input = " wOrD! "
        onNodeWithText("File passphrase").performTextInput(input)
        onNodeWithText("File passphrase").assertMasked(input.length)
        onNodeWithText("Save").performClick()
        assertEquals(input, submitted)
    }

    @Test
    fun desktopMasksSignInAndRegistrationImmediately() = runComposeUiTest {
        val directory = Files.createTempDirectory("socialapp-access").toFile()
        try {
            val session = DeviceSession(directory.path)
            setContent {
                Box(modifier = Modifier.size(1200.dp, 800.dp)) {
                    SocialAppRoot(backend = FakeBackend(), session = session, useCustomFont = false)
                }
            }
            onNodeWithText("Passphrase").performTextInput("a")
            onNodeWithText("Passphrase").assertMasked(1)
            onNodeWithText("Create account").performClick()
            onNodeWithText("Passphrase (12+ characters)").performTextInput("aB3!")
            onNodeWithText("Passphrase (12+ characters)").assertMasked(4)
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun signOutRemovesUnlockedSessionEvenIfServerIsUnreachable() = runComposeUiTest {
        val directory = Files.createTempDirectory("socialapp-session").toFile()
        try {
            val session = DeviceSession(directory.path)
            session.save(byteArrayOf(1, 2, 3))
            setContent {
                Box(modifier = Modifier.size(410.dp, 800.dp)) {
                    SocialAppRoot(
                        backend = FakeBackend(),
                        initialAccount = FakeAccount(failSignOut = true),
                        initialTab = 4,
                        session = session,
                        useCustomFont = false,
                    )
                }
            }
            onNodeWithText("Sign out").performClick()
            waitForIdle()
            assertFalse(session.exists())
            onNodeWithText("Sign in with identity file").assertIsDisplayed()
            onNodeWithText("Server sign-out was not confirmed.").assertIsDisplayed()
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun signOutPreservesUnrelatedSavedSessions() {
        val directory = Files.createTempDirectory("socialapp-session").toFile()
        try {
            val first = DeviceSession(directory.path)
            val other = DeviceSession(directory.path)
            first.save(byteArrayOf(1))
            other.forgetCurrent()
            assertContentEquals(byteArrayOf(1), first.read())
            other.save(byteArrayOf(2))
            first.forgetCurrent()
            assertContentEquals(byteArrayOf(2), other.read())
            first.markUnlocked(first.read())
            first.forgetCurrent()
            assertFalse(other.exists())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun deviceSessionResavesAutomaticallyAfterRenewal() {
        val directory = Files.createTempDirectory("socialapp-renewal").toFile()
        try {
            val pass = "correct-horse-battery-staple"
            val account = FakeAccount(initialSessionId = "sess-1", initialGeneration = 1L)
            val session = DeviceSession(directory.path)
            val initialBytes = account.saveSession(pass)
            session.save(initialBytes, pass, account.sessionId(), account.connectionGeneration())

            // No-op when unchanged
            assertFalse(session.syncIfRenewed(account))
            assertEquals(1, account.saveSessionCalls)

            // Simulate background key renewal after ~1 day
            account.currentSessionId = "sess-2"
            account.currentGeneration = 2L
            assertTrue(session.syncIfRenewed(account))
            assertEquals(2, account.saveSessionCalls)
            assertTrue(session.read().decodeToString().contains("sess-2"))

            // Subsequent check with same renewed ID does not rewrite
            assertFalse(session.syncIfRenewed(account))

            // Sign-out still deletes the updated renewed file cleanly
            session.forgetCurrent()
            assertFalse(session.exists())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun unlockRewritesRenewedSessionFileImmediately() = runComposeUiTest {
        val directory = Files.createTempDirectory("socialapp-unlock").toFile()
        try {
            val pass = "correct-horse-battery-staple"
            val session = DeviceSession(directory.path)
            val staleBytes = "stale-session-sess-1".encodeToByteArray()
            session.save(staleBytes)

            val renewedAccount = FakeAccount(initialSessionId = "sess-renewed-2", initialGeneration = 2L)
            setContent {
                Box(modifier = Modifier.size(410.dp, 800.dp)) {
                    SocialAppRoot(
                        backend = FakeBackend(resumedAccount = renewedAccount),
                        session = session,
                        useCustomFont = false,
                    )
                }
            }
            waitForIdle()
            onNodeWithText("Device passphrase").performTextInput(pass)
            onNodeWithText("Device passphrase").assertMasked(pass.length)
            onNodeWithTag("unlock_submit_button").performClick()
            waitUntil(timeoutMillis = 5_000) {
                session.exists() && session.read().decodeToString().contains("sess-renewed-2")
            }
            assertTrue(session.read().decodeToString().contains("sess-renewed-2"))
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun createBotRequiresSavingKeyBeforeClosingDialog() = runComposeUiTest {
        val directory = Files.createTempDirectory("socialapp-bot").toFile()
        try {
            val expectedKey = "bot-key-bytes-123".encodeToByteArray()
            var savedName: String? = null
            var savedBytes: ByteArray? = null
            val account = FakeAccount(botKeyBytes = expectedKey)
            val session = DeviceSession(directory.path)

            setContent {
                SocialAppTheme(useCustomFont = false) {
                    Box(modifier = Modifier.size(900.dp, 700.dp)) {
                        MoreTab(
                            account = account,
                            session = session,
                            backend = FakeBackend(),
                            wide = true,
                            profile = account.profile(),
                            onRefreshProfile = {},
                            onOpenAccountSheet = {},
                            onSignOut = {},
                            onToast = {},
                            onSaveFile = { name, bytes ->
                                savedName = name
                                savedBytes = bytes
                                "/tmp/$name"
                            },
                        )
                    }
                }
            }
            waitForIdle()
            onNodeWithText("Bots").performClick()
            waitForIdle()
            onNodeWithTag("new_bot_fab").performClick()
            waitForIdle()
            onNodeWithTag("bot_username_field").performTextInput("backup-bot")
            onNodeWithText("Key passphrase (optional)").performTextInput("aB3!")
            onNodeWithText("Key passphrase (optional)").assertMasked(4)
            onNodeWithText("Create").performClick()
            waitForIdle()

            // Save dialog appears and Done is disabled until key is saved
            onNodeWithText("Save bot key").assertIsDisplayed()
            onNodeWithText("backup-bot@nosial.net").assertIsDisplayed()
            onNodeWithTag("bot_key_done_button").assertIsNotEnabled()

            // Save .sbkey unlocks Done
            onNodeWithText("Save .sbkey").performClick()
            waitForIdle()
            assertEquals("backup-bot@nosial.net.sbkey", savedName)
            assertContentEquals(expectedKey, savedBytes)
            onNodeWithTag("bot_key_done_button").assertIsEnabled()

            onNodeWithTag("bot_key_done_button").performClick()
            waitForIdle()
            onAllNodesWithTag("bot_key_done_button").assertCountEquals(0)
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun mobileChatDistinguishesLoadingErrorWithRetryAndEmpty() = runComposeUiTest {
        val gate = CompletableDeferred<List<ChatMessage>>()
        var attempts = 0
        lateinit var fake: FakeAccount
        fake = FakeAccount(
            onMessages = {
                attempts += 1
                when (attempts) {
                    1 -> error("Server unreachable")
                    2 -> gate.await()
                    else -> fake.chatMessages
                }
            },
        )
        setContent {
            Box(modifier = Modifier.size(410.dp, 800.dp)) {
                SocialAppRoot(
                    backend = FakeBackend(),
                    initialAccount = fake,
                    useCustomFont = false,
                )
            }
        }
        waitForIdle()
        onNodeWithText("Lounge Chat").performClick()
        waitForIdle()

        // First load failed: must show error + Retry, NOT "No messages yet"
        onNodeWithText("Could not load messages").assertIsDisplayed()
        onNodeWithText("Server unreachable").assertIsDisplayed()
        onNodeWithText("Retry").assertIsDisplayed()
        assertEquals(0, onAllNodesWithTag("chat_messages_loading").fetchSemanticsNodes().size)

        // Retry enters loading state while awaiting gate
        onNodeWithText("Retry").performClick()
        waitForIdle()
        onNodeWithTag("chat_messages_loading").assertIsDisplayed()

        // Resolving empty shows "No messages yet"
        gate.complete(emptyList())
        waitForIdle()
        onNodeWithText("No messages yet").assertIsDisplayed()
    }

    @Test
    fun wideDesktopHasSingleProfileIconAndUnifiedResizableSidebarAcrossTabs() = runComposeUiTest {
        val uiSettings = AppUiSettings()
        setContent {
            Box(modifier = Modifier.size(1200.dp, 800.dp)) {
                SocialAppRoot(
                    backend = FakeBackend(),
                    initialAccount = FakeAccount(),
                    uiSettings = uiSettings,
                    useCustomFont = false,
                )
            }
        }
        waitForIdle()

        // Only one profile avatar on desktop (NavigationRail header, never duplicated in SearchPill)
        onAllNodesWithTag("profile_avatar_button").assertCountEquals(1)

        val chatsWidth = onNodeWithTag("split_pane_master").getUnclippedBoundsInRoot().run { right - left }

        // Drag the divider right by 80px and verify width grows and persists across all tabs
        onNodeWithTag("split_pane_handle").performTouchInput {
            swipe(start = center, end = Offset(center.x + 80f, center.y))
        }
        waitForIdle()
        val resizedChatsWidth = onNodeWithTag("split_pane_master").getUnclippedBoundsInRoot().run { right - left }
        assertTrue(resizedChatsWidth > chatsWidth + 30.dp, "Expected split pane to grow after drag")

        for (tabLabel in listOf("Inbox", "Boards", "Contacts", "More")) {
            onNodeWithText(tabLabel).performClick()
            waitForIdle()
            onAllNodesWithTag("profile_avatar_button").assertCountEquals(1)
            val width = onNodeWithTag("split_pane_master").getUnclippedBoundsInRoot().run { right - left }
            assertTrue(
                abs((width - resizedChatsWidth).value) < 1.5f,
                "Expected unified pane width on $tabLabel ($width) to match resized width ($resizedChatsWidth)",
            )
        }
    }

    @Test
    fun chatRendersRichTableMarkupAndAttachmentsAndPreservesDraftOnFailure() = runComposeUiTest {
        setContent {
            Box(modifier = Modifier.size(1200.dp, 800.dp)) {
                SocialAppRoot(
                    backend = FakeBackend(),
                    initialAccount = FakeAccount(failSend = true),
                    useCustomFont = false,
                )
            }
        }
        waitForIdle()

        onNodeWithText("Lounge Chat").performClick()
        waitForIdle()

        // Table cells render without raw <table> tags, and attachment renders its name instead of [Non-text message]
        onNodeWithText("ColA").assertIsDisplayed()
        onNodeWithText("ColB").assertIsDisplayed()
        onNodeWithText("screenshot.png").assertIsDisplayed()

        // Draft stays intact when send fails
        onNodeWithTag("chat_composer").performTextInput("Unsent draft message")
        onNodeWithTag("chat_send_button").performClick()
        waitForIdle()
        onNodeWithText("Delivery unconfirmed. Check the chat before retrying.").assertIsDisplayed()
        onNodeWithText("Unsent draft message").assertIsDisplayed()
    }

    @Test
    fun flatMarkupTreeReconstructsNestedNodes() {
        val flat = listOf(
            FlatMarkupEntry(0, -1, "table", "", emptyList()),
            FlatMarkupEntry(1, 0, "tr", "", emptyList()),
            FlatMarkupEntry(2, 1, "td", "", emptyList()),
            FlatMarkupEntry(3, 2, "", "CellValue", emptyList()),
        )
        val tree = buildMarkupTree(flat)
        assertEquals(1, tree.size)
        assertEquals("table", tree[0].tag)
        assertEquals("CellValue", tree[0].children[0].children[0].children[0].text)
    }
}
