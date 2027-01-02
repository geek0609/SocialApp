package net.nosial.socialapp

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CompletableDeferred
import net.nosial.socialapp.model.AccountDelta
import net.nosial.socialapp.model.ActiveCallInfo
import net.nosial.socialapp.model.CallApi
import net.nosial.socialapp.model.ChatApi
import net.nosial.socialapp.model.ChatExport
import net.nosial.socialapp.model.ChatMessage
import net.nosial.socialapp.model.ContactAccess
import net.nosial.socialapp.model.ContactApi
import net.nosial.socialapp.model.ContactItem
import net.nosial.socialapp.model.Conversation
import net.nosial.socialapp.model.FlatMarkupEntry
import net.nosial.socialapp.model.HistoryPage
import net.nosial.socialapp.model.MarkupAttr
import net.nosial.socialapp.model.MarkupNode
import net.nosial.socialapp.model.NotificationApi
import net.nosial.socialapp.model.NotificationStackItem
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.model.SpaceSummary
import net.nosial.socialapp.model.SyncStatus
import net.nosial.socialapp.model.buildMarkupTree
import net.nosial.socialapp.platform.PlatformEnv
import net.nosial.socialapp.theme.AppUiSettings
import net.nosial.socialapp.theme.SocialAppTheme
import net.nosial.socialapp.ui.chats.gaps
import net.nosial.socialapp.ui.common.MediaCache
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class ChatsAndMediaUiTest {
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

    @Test
    fun groupDirectoryKeepsPageOne() = withSession { session ->
        val base = FakeAccount()
        val account = object : SocialAccount by base {
            override val chats: ChatApi = object : ChatApi by base.chats {
                override suspend fun groupDirectory(domain: String, query: String, page: Long) =
                    listOf(SpaceSummary("#group$page@coffee.com", "Group $page", "Example", 2, false))
            }
        }
        runComposeUiTest {
            showApp(session, account)
            onNodeWithText("Discover").performClick()
            onNodeWithText("Load more groups").performClick()
            onNodeWithText("Group 1").assertIsDisplayed()
            onNodeWithText("Group 2").assertIsDisplayed()
        }
    }

    @Test
    fun openChatAndDraftSurviveResize() = withSession { session ->
        runComposeUiTest {
            var width by mutableStateOf(410.dp)
            showApp(session) { width }
            onNodeWithText("Lounge Chat").performClick()
            waitForIdle()
            onNodeWithTag("chat_composer").performTextInput("my draft")
            for (next in listOf(900.dp, 410.dp)) {
                width = next
                waitForIdle()
                onNodeWithText("my draft").assertIsDisplayed()
            }
        }
    }

    @Test
    fun failedAttachmentDownloadCanBeRetried() = withSession { session ->
        runComposeUiTest {
            var calls = 0
            val base = FakeAccount()
            val account = object : SocialAccount by base {
                override val chats: ChatApi = object : ChatApi by base.chats {
                    override suspend fun downloadFile(chatId: String, fileId: String): ByteArray {
                        calls += 1
                        error("offline")
                    }
                }
            }
            showApp(session, account)
            onNodeWithText("Lounge Chat").performClick()
            waitForIdle()
            for (expected in 1..2) {
                onNodeWithText("screenshot.png").performClick()
                waitForIdle()
                assertEquals(expected, calls)
            }
        }
    }

    @Test
    fun incompleteExportSaysWhatIsMissing() {
        assertEquals(
            listOf("Older messages may be missing.", "1 attachment could not be included."),
            ChatExport(ByteArray(4), 2, 1L, 2L, olderMissing = true, missingFiles = 1).gaps(),
        )
        assertEquals(emptyList(), ChatExport(ByteArray(4), 2, 1L, 2L).gaps())
    }

    @Test
    fun mediaCacheDropsWhatWasUsedLongestAgo() {
        val cache = MediaCache<String>(budget = 10) { it.length.toLong() }
        cache["a"] = "aaaa"
        cache["b"] = "bbbb"
        assertEquals("aaaa", cache["a"])
        cache["c"] = "cccc"
        assertEquals(listOf("aaaa", null, "cccc"), listOf(cache["a"], cache["b"], cache["c"]))
        cache["d"] = "d".repeat(11)
        assertEquals(listOf("aaaa", null), listOf(cache["a"], cache["d"]))
    }

    @Test
    fun largeImagesAreScaledDown() {
        val png = ByteArrayOutputStream().also { out ->
            ImageIO.write(BufferedImage(4000, 1000, BufferedImage.TYPE_INT_RGB), "png", out)
        }.toByteArray()
        val image = assertNotNull(PlatformEnv.decodeImage(png, 1280))
        assertEquals(1280 to 320, image.width to image.height)
        val full = assertNotNull(PlatformEnv.decodeImage(png, 4000))
        assertEquals(4000 to 1000, full.width to full.height)
    }

    @Test
    fun liveUpdatesRefreshChatsAndShowOfflineOutboxControls() = withSession { session ->
        val account = FakeAccount().apply {
            fakeSyncStatus = SyncStatus(
                connected = false,
                historyUnlocked = true,
                lastSyncedMs = 1_798_500_000_000L,
                pendingOutbox = 2,
                directGapDays = 1,
                retainedMailCount = 3,
            )
        }
        runComposeUiTest {
            setContent {
                SocialAppRoot(
                    backend = FakeBackend(resumedAccount = account),
                    initialAccount = account,
                    session = session,
                    useCustomFont = false,
                )
            }
            waitUntil(timeoutMillis = 5_000) { account.refreshChatsCalls >= 1 }
            account.pendingDeltas.add(AccountDelta(seq = 1L, kind = "direct", stream = "direct", cursor = 10L, reset = false))
            waitUntil(timeoutMillis = 5_000) { account.refreshChatsCalls >= 2 }
            onNodeWithText("Offline — showing local history · 2 queued send(s) · History gaps detected").assertIsDisplayed()
            onNodeWithText("Retry").performClick()
            waitUntil(timeoutMillis = 5_000) { account.retryOutboxCalls == 1 }
            onNodeWithText("Sync devices").performClick()
            waitUntil(timeoutMillis = 5_000) { account.reconcileHistoryCalls == 1 }
        }
    }

    @Test
    fun contactsChangedKeyReviewAndDirectChat10kPagingUnreadAndForwardWork() = withSession { session ->
        var acceptedKeyChange = false
        var forwardedTo: String? = null
        val totalMsgs = 10_000
        val base = FakeAccount()
        val fake = object : SocialAccount by base {
            override val contacts: ContactApi = object : ContactApi by base.contacts {
                override suspend fun list() = listOf(
                    ContactItem(address = "bob@coffee.com", displayName = "Bob", notes = "", trust = "Trusted", verified = true, blocked = false),
                )

                override suspend fun access(address: String) = ContactAccess(
                    fingerprint = "1111222233334444",
                    previousAddresses = emptyList(),
                    issued = listOf("reach"),
                    received = "Valid",
                    gone = false,
                    newFingerprint = "9999888877776666",
                    currentAddress = address,
                    keyChanged = !acceptedKeyChange,
                    compromisedSessions = 1,
                )

                override suspend fun acceptKeyChange(address: String) {
                    acceptedKeyChange = true
                }
            }
            override val chats: ChatApi = object : ChatApi by base.chats {
                override suspend fun refresh() = listOf(
                    Conversation("direct-1", "bob@coffee.com", "Bob", false, "Open"),
                    Conversation("direct-2", "carol@coffee.com", "Carol", false, "Open"),
                )

                override suspend fun directHistoryPage(id: String, beforeIndex: Long, limit: Int): HistoryPage {
                    val end = if (beforeIndex <= 0L) totalMsgs else beforeIndex.toInt()
                    val start = (end - limit).coerceAtLeast(0)
                    val slice = (start until end).map { i ->
                        ChatMessage(id = "m-$i", author = "bob@coffee.com", text = "Message #$i", time = 1_798_500_000_000L + i, mine = i % 2 == 0)
                    }
                    return HistoryPage(slice, start.toLong())
                }

                override suspend fun forwardMessage(fromChat: String, messageId: String, toChat: String) {
                    forwardedTo = "$fromChat:$messageId->$toChat"
                }
            }
            override val notifications: NotificationApi = object : NotificationApi by base.notifications {
                override suspend fun stacks() = listOf(
                    NotificationStackItem("direct-1", "bob@coffee.com", "direct-1", false, 1, 1_798_500_000_000L, emptyList()),
                )
            }
        }

        runComposeUiTest {
            // 1. M06 changed key explicit review + compromised session warning
            showApp(session, fake, tab = 3)
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Bob").fetchSemanticsNodes().isNotEmpty()
            }
            onAllNodesWithText("Bob")[0].performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Review").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Review").performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Accept new identity").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("1 compromised session(s) recorded on this account.").assertIsDisplayed()
            onNodeWithText("Accept new identity").performClick()
            waitUntil(timeoutMillis = 5_000) { acceptedKeyChange }
            onNodeWithText("Close").performClick()

            // 2. M07 Unread filter, 10,000-message direct paging, and message forwarding
            onNodeWithText("Chats", useUnmergedTree = true).performClick()
            waitForIdle()
            onNodeWithText("Unread").performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Bob").fetchSemanticsNodes().isNotEmpty()
            }
            onAllNodesWithText("Carol").assertCountEquals(0)
            onAllNodesWithText("Bob")[0].performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Message #9999").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Message #9999").performClick()
            waitForIdle()
            onNodeWithText("Forward").performClick()
            waitForIdle()
            onAllNodesWithText("Carol")[0].performClick()
            waitUntil(timeoutMillis = 5_000) { forwardedTo == "direct-1:m-9999->direct-2" }
        }
    }

    @Test
    fun voiceMessageNeedsConfirmationAndCanRetryWithoutRecordingAgain() = runComposeUiTest {
        var sent = 0
        var heard = false
        var dismissed = false
        val clip = byteArrayOf(1, 2, 3)
        setContent {
            SocialAppTheme(useCustomFont = false) {
                net.nosial.socialapp.ui.common.VoiceMessageDialog(
                    recipient = "Bob",
                    onDismiss = { dismissed = true },
                    onSend = {
                        assertContentEquals(clip, it)
                        if (++sent == 1) error("Network unavailable")
                    },
                    capture = { _, tick ->
                        tick(2)
                        clip
                    },
                    play = { heard = it.contentEquals(clip) },
                )
            }
        }
        onNodeWithText("Start recording").performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Listen").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Listen").performClick()
        waitUntil(timeoutMillis = 5_000) { heard }
        assertEquals(0, sent)
        onNodeWithText("Send voice message").performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Network unavailable").fetchSemanticsNodes().isNotEmpty() }
        assertFalse(dismissed)
        onNodeWithText("Send voice message").performClick()
        waitUntil(timeoutMillis = 5_000) { dismissed }
        assertEquals(2, sent)
    }

    @Test
    fun groupCallMustBeJoinedBeforeItCanBeLeft() = runComposeUiTest {
        val events = mutableListOf<String>()
        val base = FakeAccount()
        val fake = object : SocialAccount by base {
            override val calls: CallApi = object : CallApi by base.calls {
                override suspend fun getCall(spaceAddress: String, callId: String): ActiveCallInfo {
                    assertEquals("!team@coffee.com", spaceAddress)
                    return ActiveCallInfo("group", "ongoing", 1L, emptyList())
                }

                override suspend fun joinGroupCall(spaceAddress: String, callId: String, media: List<String>): String {
                    events += "join $spaceAddress $callId"
                    return callId
                }

                override suspend fun signalGroup(spaceAddress: String, callId: String, kind: String) {
                    events += "$kind $spaceAddress $callId"
                }
            }
        }
        setContent {
            SocialAppTheme(useCustomFont = false) {
                net.nosial.socialapp.ui.chats.CallSignalingDialog(
                    fake, Conversation("id", "!team@coffee.com", "Team", true, "Open"),
                    onDismiss = { events += "close" }, onToast = {},
                )
            }
        }
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Join call").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Leave call").assertDoesNotExist()
        assertTrue(events.isEmpty())
        onNodeWithText("Join call").performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("End and close").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("End and close").performClick()
        waitForIdle()
        assertEquals(listOf("join !team@coffee.com ongoing", "leave !team@coffee.com ongoing", "close"), events)
    }

    @Test
    fun hiddenSpoilerDoesNotLeakNestedColorsOrLinksAndFormatBytesClampsNegative() {
        val spoiler = MarkupNode(
            tag = "spoiler",
            text = "",
            children = listOf(
                MarkupNode(
                    tag = "span",
                    text = "",
                    attrs = listOf(net.nosial.socialapp.model.MarkupAttr("color", "red")),
                    children = listOf(MarkupNode(tag = "", text = "secret")),
                ),
                MarkupNode(
                    tag = "a",
                    text = "",
                    attrs = listOf(net.nosial.socialapp.model.MarkupAttr("href", "https://example.invalid")),
                    children = listOf(MarkupNode(tag = "", text = "link")),
                ),
            ),
        )
        val hidden = net.nosial.socialapp.ui.common.buildInlineMarkupString(
            nodes = listOf(spoiler),
            primary = androidx.compose.ui.graphics.Color(0xFFE93D82),
            revealSpoilers = false,
            onLinkClick = {},
        )
        val hiddenColor = androidx.compose.ui.graphics.Color(0xFF3A3A3A)
        assertTrue(hidden.spanStyles.all { it.item.color == hiddenColor })
        assertTrue(hidden.getLinkAnnotations(0, hidden.length).isEmpty())

        val revealed = net.nosial.socialapp.ui.common.buildInlineMarkupString(
            nodes = listOf(spoiler),
            primary = androidx.compose.ui.graphics.Color(0xFFE93D82),
            revealSpoilers = true,
            onLinkClick = {},
        )
        assertTrue(revealed.spanStyles.any { it.item.color == androidx.compose.ui.graphics.Color(0xFFFF7B7B) })
        assertEquals(1, revealed.getLinkAnnotations(0, revealed.length).size)
        assertEquals("0 B", net.nosial.socialapp.ui.common.formatBytes(-42L))
    }
}
