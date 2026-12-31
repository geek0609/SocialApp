package org.socialbox.socialapp

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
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
import org.socialbox.socialapp.model.*
import org.socialbox.socialapp.theme.AppUiSettings
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private class FakeBackend : SocialBackend {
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
    ): SocialAccount = FakeAccount()

    override fun inspectPortableFile(bytes: ByteArray, password: String): PortablePreview =
        PortablePreview("chat", true, "Offline signatures valid", "Test", "1 message", "Hello")
}

private class FakeAccount(
    private val failSend: Boolean = false,
) : SocialAccount {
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

    override fun saveSession(password: String): ByteArray = ByteArray(16)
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
    override suspend fun messages(id: String): List<ChatMessage> = chatMessages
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
    override suspend fun createBot(username: String, displayName: String): BotSummary = BotSummary("b@nosial.net", 0, 0)
    override suspend fun deleteBot(address: String) {}

    override suspend fun setDiscoverable(discoverable: Boolean) {}
    override suspend fun disconnect() {}
    override suspend fun signOut() {}
}

@OptIn(ExperimentalTestApi::class)
class SocialAppUiTest {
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
