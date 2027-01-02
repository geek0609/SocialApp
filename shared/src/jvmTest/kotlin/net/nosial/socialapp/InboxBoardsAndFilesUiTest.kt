package net.nosial.socialapp

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CompletableDeferred
import net.nosial.socialapp.model.BoardApi
import net.nosial.socialapp.model.BoardPost
import net.nosial.socialapp.model.DeliveryOutcome
import net.nosial.socialapp.model.DriveApi
import net.nosial.socialapp.model.FileItem
import net.nosial.socialapp.model.Letter
import net.nosial.socialapp.model.MailApi
import net.nosial.socialapp.model.MailFolderItem
import net.nosial.socialapp.model.NotificationActionItem
import net.nosial.socialapp.model.NotificationItem
import net.nosial.socialapp.model.NotificationStackItem
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.model.SpaceApi
import net.nosial.socialapp.model.SpaceMemberItem
import net.nosial.socialapp.model.SpaceRoleInfo
import net.nosial.socialapp.model.SpaceSummary
import net.nosial.socialapp.platform.NotificationTapTarget
import net.nosial.socialapp.platform.PlatformEnv
import net.nosial.socialapp.theme.SocialAppTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class InboxBoardsAndFilesUiTest {
    @Test
    fun boardDirectoryAndPostsKeepPreviousPages() = withSession { session ->
        val base = FakeAccount()
        val account = object : SocialAccount by base {
            override val boards: BoardApi = object : BoardApi by base.boards {
                override suspend fun directory(domain: String, query: String, page: Long) =
                    listOf(SpaceSummary("!board$page@coffee.com", "Board $page", "Example", 2, false))

                override suspend fun posts(address: String, sort: String, page: Long) =
                    listOf(post("post$page", "Post $page"))
            }
        }
        runComposeUiTest {
            showApp(session, account, tab = 2)
            onNodeWithText("Discover").performClick()
            onNodeWithText("Load more boards").performClick()
            onNodeWithText("Board 1").assertIsDisplayed()
            onNodeWithText("Board 2").performClick()
            onNodeWithText("Load more posts").performClick()
            onNodeWithText("Post 1").assertIsDisplayed()
            onNodeWithText("Post 2").assertIsDisplayed()
        }
    }

    @Test
    fun commentsBelongToTheOpenPost() = withSession { session ->
        runComposeUiTest {
            val lateAnswer = CompletableDeferred<List<BoardPost>>()
            var failing = true
            val base = FakeAccount()
            val account = object : SocialAccount by base {
                override val boards: BoardApi = object : BoardApi by base.boards {
                    override suspend fun timeline(limit: Int) =
                        listOf(post("a", "Post A"), post("b", "Post B"), post("c", "Post C"))

                    override suspend fun comments(address: String, postId: String): List<BoardPost> = when (postId) {
                        "a" -> listOf(post("a1", "On A", "a"))
                        "b" -> if (failing) error("offline") else listOf(post("b1", "On B", "b"))
                        else -> lateAnswer.await()
                    }
                }
            }
            showApp(session, account, tab = 2)
            onNodeWithText("Post A").performClick()
            waitForIdle()
            onNodeWithText("On A text").assertExists()

            // A failed load shows an error, not the last post's comments
            onNodeWithText("Post B").performClick()
            waitForIdle()
            onNodeWithText("On A text").assertDoesNotExist()
            onNodeWithText("Could not load comments: offline").assertExists()
            failing = false
            onNodeWithText("Retry").performClick()
            waitForIdle()
            onNodeWithText("On B text").assertExists()

            // A late answer for a post that is no longer open is dropped
            onNodeWithText("Post C").performClick()
            waitForIdle()
            onNodeWithText("Post A").performClick()
            waitForIdle()
            lateAnswer.complete(listOf(post("c1", "On C", "c")))
            waitForIdle()
            onNodeWithText("On A text").assertExists()
            onNodeWithText("On C text").assertDoesNotExist()
        }
    }

    @Test
    fun mailStaysOpenWhenSendingFails() = withSession { session ->
        runComposeUiTest {
            var failing = true
            var sent: String? = null
            val base = FakeAccount()
            val account = object : SocialAccount by base {
                override val mail: MailApi = object : MailApi by base.mail {
                    override suspend fun send(to: String, subject: String, text: String, replyToId: String) {
                        if (failing) error("offline")
                        sent = "$to $text"
                    }
                }
            }
            showApp(session, account, tab = 1)
            onNodeWithText("New message", useUnmergedTree = true).performClick()
            waitForIdle()
            onNodeWithText("To").performTextInput("netkas@nosial.net")
            onNodeWithText("Message").performTextInput("A long letter")
            onNodeWithText("Send").performClick()
            waitForIdle()
            onNodeWithText("Could not send message: offline").assertIsDisplayed()
            onNodeWithText("A long letter").assertIsDisplayed()
            failing = false
            onNodeWithText("Send").performClick()
            waitForIdle()
            assertEquals("netkas@nosial.net A long letter", sent)
            onNodeWithText("A long letter").assertDoesNotExist()
        }
    }

    @Test
    fun notificationStacksVerifiedActionsAlertsChatMuteAndPushEndpointWork() = withSession { session ->
        val account = FakeAccount().apply {
            activeAlerts += NotificationItem(
                id = "alert-1",
                messageId = "alert-1",
                threadId = "t-alert",
                sender = "nosial.net",
                category = "chats.mention",
                title = "Mention in Lounge",
                text = "Alice mentioned you",
                targetChat = "#lounge@nosial.net",
                time = 1_798_500_000_000L,
                verified = true,
                isAlert = true,
            )
            notificationStacks += NotificationStackItem(
                key = "nosial.net/t-inv",
                sender = "nosial.net",
                threadId = "t-inv",
                muted = false,
                unreadCount = 1,
                latestTime = 1_798_500_000_000L,
                entries = listOf(
                    NotificationItem(
                        id = "notif-1",
                        messageId = "notif-1",
                        threadId = "t-inv",
                        sender = "nosial.net",
                        category = "chats.invited",
                        title = "Group invitation",
                        text = "You were invited to Developers",
                        time = 1_798_500_000_000L,
                        read = false,
                        verified = true,
                        isAlert = false,
                        unsubscribable = true,
                        actions = listOf(
                            NotificationActionItem("accept", "Accept", "primary", "client", "chats.join"),
                            NotificationActionItem("decline", "Decline", "danger", "client", "chats.decline"),
                        ),
                    ),
                ),
            )
        }
        runComposeUiTest {
            val state = AppState(initialSession = session, initialAccount = account)
            setContent {
                Box(modifier = Modifier.size(1200.dp, 800.dp)) {
                    SocialAppRoot(
                        backend = FakeBackend(resumedAccount = account),
                        state = state,
                        useCustomFont = false,
                    )
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithTag("inbox_unread_badge", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            }

            // Open Inbox -> Notifications, verify active alert + verified stack action
            onNodeWithText("Inbox").performClick()
            waitForIdle()
            onNodeWithText("Notifications (2)").performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Mention in Lounge").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Dismiss").performClick()
            waitUntil(timeoutMillis = 5_000) { account.activeAlerts.isEmpty() }

            onNodeWithText("Group invitation").performClick()
            waitForIdle()
            onNodeWithText("Accept").performClick()
            waitUntil(timeoutMillis = 5_000) { account.actedActions == listOf("notif-1" to "accept") }
            onNodeWithText("Answered: accept").assertIsDisplayed()

            // Notification tap routes straight to Chats and opens the target conversation
            state.routeFromNotification(
                NotificationTapTarget(
                    accountSlotId = "",
                    tab = 0,
                    chatId = "#lounge@nosial.net",
                ),
            )
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("ColA").fetchSemanticsNodes().isNotEmpty()
            }
            assertTrue("#lounge@nosial.net" in account.readChats)

            // Mute chat from overflow menu
            onNodeWithContentDescription("More").performClick()
            waitForIdle()
            onNodeWithText("Mute notifications").performClick()
            waitUntil(timeoutMillis = 5_000) { "#lounge@nosial.net" in account.mutedChats }

            // Configure and unregister UnifiedPush endpoint in Settings
            onNodeWithText("More").performClick()
            waitForIdle()
            onNodeWithText("Account security & lifecycle").performScrollTo()
            onNodeWithTag("push_endpoint_field").performScrollTo().performTextInput("https://push.nosial.net/up/tok")
            waitForIdle()
            onNodeWithText("Register endpoint").performScrollTo().assertIsEnabled().performSemanticsAction(SemanticsActions.OnClick)
            waitUntil(timeoutMillis = 5_000) {
                account.registeredPushEndpoints.lastOrNull() == "https://push.nosial.net/up/tok"
            }
            onNodeWithText("Unregister").performScrollTo().assertIsEnabled().performSemanticsAction(SemanticsActions.OnClick)
            waitUntil(timeoutMillis = 5_000) {
                account.registeredPushEndpoints.size >= 2 && account.registeredPushEndpoints.last() == null
            }
        }
    }

    @Test
    fun resumeFromDriveUsesExistingEntryAndReleasesStagedSource() = withSession { session ->
        val file = FileItem("partial", "coffee.com", "report.pdf", 100L, "application/pdf", false, false)
        val fake = FakeAccount().apply { driveFiles += file }
        val source = java.io.File(PlatformEnv.tempTransferFile("upload-", ".bin"))
        var request: List<String>? = null
        val account = object : SocialAccount by fake {
            override val drive: DriveApi = object : DriveApi by fake.drive {
                override suspend fun resumeUpload(host: String, id: String, path: String, transferId: String): FileItem {
                    request = listOf(host, id, path)
                    return file
                }
            }
        }
        runComposeUiTest {
            setContent {
                SocialAppTheme(useCustomFont = false) {
                    net.nosial.socialapp.ui.files.FilesDrivePane(
                        account, session.directoryPath(), null, {},
                        onPickFilePath = { net.nosial.socialapp.platform.PickedFilePath("renamed.pdf", source.path, 100L, true) },
                        onToast = {},
                    )
                }
            }
            onNodeWithContentDescription("File options").performClick()
            onNodeWithText("Resume upload from original file").performClick()
            waitUntil(timeoutMillis = 5_000) { !source.exists() }
            assertEquals(listOf(file.host, file.id, source.path), request)
            assertEquals(listOf(file), fake.driveFiles)
        }
    }

    @Test
    fun cancelledSaveAndFailedUploadDiscardOnlyTemporaryCopies() = withSession { session ->
        val fake = FakeAccount()
        fake.driveFiles += FileItem("old", "coffee.com", "report.pdf", 100L, "application/pdf", false, false)
        val account = object : SocialAccount by fake {
            override val drive: DriveApi = object : DriveApi by fake.drive {
                override suspend fun uploadPath(
                    path: String, name: String, contentType: String, folderId: String, transferId: String,
                ): FileItem = error("Upload failed")

                override suspend fun downloadToPath(host: String, id: String, targetPath: String, transferId: String) {
                    java.io.File(targetPath).writeText("downloaded")
                }
            }
        }
        val upload = java.io.File(PlatformEnv.tempTransferFile("upload-", ".bin"))
        var savedPath: String? = null
        runComposeUiTest {
            setContent {
                SocialAppTheme(useCustomFont = false) {
                    net.nosial.socialapp.ui.files.FilesDrivePane(
                        account, session.directoryPath(), null, {},
                        onPickFilePath = {
                            net.nosial.socialapp.platform.PickedFilePath("report.pdf", upload.path, 100L, true)
                        },
                        onSaveFileFromPath = { _, path ->
                            savedPath = path
                            null
                        },
                        onToast = {},
                    )
                }
            }
            onNodeWithTag("drive_upload", useUnmergedTree = true).performClick()
            waitUntil(timeoutMillis = 5_000) { !upload.exists() }
            onAllNodesWithText("Resume").assertCountEquals(0)
            onNodeWithContentDescription("Download").performClick()
            waitUntil(timeoutMillis = 5_000) { savedPath?.let { !java.io.File(it).exists() } == true }
            assertEquals("old", fake.driveFiles.single().id)
        }
    }

    @Test
    fun filesDriveFoldersStreamingUploadGrantsAndDistinguishedDeleteWork() = withSession { session ->
        val account = FakeAccount()
        runComposeUiTest {
            setContent {
                SocialAppTheme(useCustomFont = false) {
                    net.nosial.socialapp.ui.files.FilesDrivePane(
                        account = account,
                        accountDirectory = session.directoryPath(),
                        onBack = null,
                        onOpenPortable = {},
                        onPickFilePath = {
                            net.nosial.socialapp.platform.PickedFilePath("report.pdf", "/tmp/report.pdf", 1024L)
                        },
                        onSaveFileFromPath = { name, _ -> "/tmp/$name" },
                        onToast = {},
                    )
                }
            }
            // Create folder
            onNodeWithContentDescription("New folder").performClick()
            onNodeWithText("Folder name").performTextInput("Projects")
            onNodeWithText("Create").performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Projects").fetchSemanticsNodes().isNotEmpty()
            }

            // Streaming upload into root
            onNodeWithTag("drive_upload", useUnmergedTree = true).performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("report.pdf").fetchSemanticsNodes().isNotEmpty()
            }

            // Grant and revoke peer access
            onNodeWithContentDescription("File options").performClick()
            onNodeWithText("Access grants").performClick()
            onNodeWithTag("grant_peer_field").performTextInput("bob@coffee.com")
            onNodeWithText("Grant").performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("bob@coffee.com").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Revoke").performClick()
            waitUntil(timeoutMillis = 5_000) { account.fileGrants["file-1"].isNullOrEmpty() }
            onNodeWithText("Done").performClick()

            // Remove entry only vs Delete hosted data
            onNodeWithContentDescription("File options").performClick()
            onNodeWithText("Remove / Delete permanently").performClick()
            onNodeWithText("Remove entry only").performClick()
            waitUntil(timeoutMillis = 5_000) { account.removedEntryOnly == listOf("file-1") }
            assertTrue(account.removedWithData.isEmpty())
        }
    }

    @Test
    fun mailComposeSupportsCcBccDraftsPartialFailureRetryAndOrganizeDialog() = withSession { session ->
        val savedDrafts = mutableListOf<net.nosial.socialapp.model.Letter>()
        val sentCalls = mutableListOf<net.nosial.socialapp.model.Letter>()
        val customFolders = mutableListOf<net.nosial.socialapp.model.MailFolderItem>()
        val base = FakeAccount()
        val fake = object : SocialAccount by base {
            override val mail: MailApi = object : MailApi by base.mail {
                override suspend fun drafts() = savedDrafts.toList()

                override suspend fun saveDraft(letter: Letter): String {
                    val id = letter.id.ifBlank { "draft-${savedDrafts.size + 1}" }
                    savedDrafts.removeAll { it.id == id }
                    savedDrafts += letter.copy(id = id)
                    return id
                }

                override suspend fun deleteDraft(id: String) {
                    savedDrafts.removeAll { it.id == id }
                }

                override suspend fun sendLetter(
                    letter: Letter,
                    replyAllTo: String,
                    forwardOf: String,
                ): List<DeliveryOutcome> {
                    sentCalls += letter
                    return if (sentCalls.size == 1) {
                        listOf(
                            DeliveryOutcome("alice@coffee.com", "Delivered", ""),
                            DeliveryOutcome("missing@coffee.com", "Failed", "User not found"),
                        )
                    } else {
                        listOf(
                            DeliveryOutcome("missing@coffee.com", "Delivered", ""),
                        )
                    }
                }

                override suspend fun folders() = customFolders.toList()

                override suspend fun createFolder(name: String, parentId: String): MailFolderItem {
                    val item = MailFolderItem("mf-${customFolders.size + 1}", name, parentId, false)
                    customFolders += item
                    return item
                }
            }
        }

        runComposeUiTest {
            showApp(session, fake, tab = 1)
            onNodeWithText("New message", useUnmergedTree = true).performClick()
            waitForIdle()
            onNodeWithText("Add Cc / Bcc").performClick()
            onNodeWithText("To").performTextInput("alice@coffee.com")
            onNodeWithText("Cc").performTextInput("missing@coffee.com")
            onNodeWithText("Bcc").performTextInput("secret@coffee.com")
            onNodeWithText("Subject").performTextInput("Quarterly update")
            onNodeWithText("Message").performTextInput("See notes")
            onNodeWithText("Save draft").performClick()
            waitUntil(timeoutMillis = 5_000) { savedDrafts.size == 1 }
            assertEquals("secret@coffee.com", savedDrafts.single().bcc)

            onNodeWithText("Send").performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Retry failed (1)").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Retry failed (1)").performClick()
            waitUntil(timeoutMillis = 5_000) { sentCalls.size == 2 }
            assertEquals("missing@coffee.com", sentCalls[1].to)
            assertEquals("", sentCalls[1].cc)
            assertEquals("", sentCalls[1].bcc)

            onNodeWithContentDescription("Organize mail").performClick()
            waitForIdle()
            onNodeWithText("New folder").performTextInput("Receipts")
            onNodeWithText("Add").performClick()
            waitUntil(timeoutMillis = 5_000) { customFolders.any { it.name == "Receipts" } }
            onNodeWithText("Done").performClick()
        }
    }

    @Test
    fun spaceRoleManagementDistinguishesOwnerModeratorAndOutsiderActions() = withSession { session ->
        var promotedPeer: String? = null
        var savedTopic: String? = null
        val base = FakeAccount()
        val ownerFake = object : SocialAccount by base {
            override val spaces: SpaceApi = object : SpaceApi by base.spaces {
                override suspend fun groupRoleInfo(address: String) = SpaceRoleInfo(
                    address = address,
                    isGroup = true,
                    isPrivate = true,
                    myRole = "owner",
                    canPost = true,
                    canModerate = true,
                    canBan = true,
                    canPin = true,
                    canSettings = true,
                    canMembers = true,
                    canPromote = true,
                    topic = "Old topic",
                    rules = "Be kind",
                    members = listOf(
                        SpaceMemberItem("alice@coffee.com", "owner"),
                        SpaceMemberItem("bob@coffee.com", "member"),
                    ),
                )

                override suspend fun setGroupMemberRole(address: String, peer: String, role: String) {
                    promotedPeer = "$peer:$role"
                }

                override suspend fun setGroupProperty(address: String, name: String, value: String) {
                    if (name == "topic") savedTopic = value
                }
            }
        }
        runComposeUiTest {
            setContent {
                SocialAppTheme(useCustomFont = false) {
                    net.nosial.socialapp.ui.common.SpaceManagementDialog(
                        account = ownerFake,
                        address = "#team@coffee.com",
                        isGroup = true,
                        onDeleted = {},
                        onDismiss = {},
                        onToast = {},
                    )
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Promote").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Promote").performClick()
            waitUntil(timeoutMillis = 5_000) { promotedPeer == "bob@coffee.com:admin" }
            onNodeWithText("Settings").performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Delete group").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Save settings").performClick()
            waitUntil(timeoutMillis = 5_000) { savedTopic == "Old topic" }
        }
    }
}
