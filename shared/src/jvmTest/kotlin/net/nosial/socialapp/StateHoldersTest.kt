package net.nosial.socialapp

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import net.nosial.socialapp.model.BoardPost
import net.nosial.socialapp.model.Conversation
import net.nosial.socialapp.model.FileItem
import net.nosial.socialapp.model.FolderItem
import net.nosial.socialapp.model.Letter
import net.nosial.socialapp.model.MailSummary
import net.nosial.socialapp.model.NotificationActionItem
import net.nosial.socialapp.model.NotificationItem
import net.nosial.socialapp.model.NotificationStackItem
import net.nosial.socialapp.model.SpaceSummary
import net.nosial.socialapp.ui.boards.BoardsState
import net.nosial.socialapp.ui.chats.ChatsState
import net.nosial.socialapp.ui.files.FilesDriveState
import net.nosial.socialapp.ui.inbox.InboxState
import net.nosial.socialapp.ui.notifications.NotificationsState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StateHoldersTest {

    @Test
    fun chatsStateFiltersAndHandlesSendFailurePreservingComposer() = runTest {
        val visibleChats = mutableListOf<String?>()
        val account = FakeAccount(failSend = true)
        val state = ChatsState(
            account = account,
            scope = this,
            onVisibleChatChange = { visibleChats += it },
            onToast = {},
        )

        state.refreshAll()
        advanceUntilIdle()
        assertEquals(1, state.conversations.size)
        assertEquals("#lounge@nosial.net", state.conversations.first().id)

        state.filter = "Direct"
        assertTrue(state.filteredConversations.isEmpty())
        state.filter = "Groups"
        assertEquals(1, state.filteredConversations.size)
        state.search = "lounge"
        assertEquals(1, state.filteredConversations.size)
        state.search = "nonexistent"
        assertTrue(state.filteredConversations.isEmpty())

        state.selectChat(state.conversations.first())
        advanceUntilIdle()
        assertEquals(listOf("#lounge@nosial.net"), visibleChats)
        assertEquals(2, state.messages.size)
        assertNull(state.messagesError)

        state.composer = "hello world"
        state.sendCurrentMessage()
        advanceUntilIdle()
        // Failed send preserves composer text and sets deliveryError.
        assertEquals("hello world", state.composer)
        assertNotNull(state.deliveryError)
        assertFalse(state.busy)
    }

    @Test
    fun chatsStateSurfacesMessageLoadFailureSeparatelyFromEmpty() = runTest {
        val account = FakeAccount(onMessages = { error("timed out") })
        val state = ChatsState(
            account = account,
            scope = this,
            onVisibleChatChange = {},
            onToast = {},
        )
        val chat = Conversation("#lounge@nosial.net", "#lounge@nosial.net", "Lounge", isGroup = true, state = "group")

        state.selectChat(chat)
        advanceUntilIdle()

        assertTrue(state.messages.isEmpty())
        assertEquals("timed out", state.messagesError)
        assertFalse(state.loadingMessages)
    }

    @Test
    fun inboxStateFiltersEntriesAndSupportsUndoSendCancel() = runTest {
        val toasts = mutableListOf<String>()
        val account = FakeAccount()
        val state = InboxState(account, this, onToast = { toasts += it })

        state.entries = listOf(
            MailSummary("1", "Invoice", "billing@acme.test", "Due today", 10L, unread = true, flagged = false, kind = "mail", attachments = 1),
            MailSummary("2", "Hello", "alice@acme.test", "Catch up", 20L, unread = false, flagged = true, kind = "mail", attachments = 0),
        )

        state.chip = "Unread"
        assertEquals(listOf("1"), state.filteredEntries.map { it.id })
        state.chip = "Flagged"
        assertEquals(listOf("2"), state.filteredEntries.map { it.id })
        state.chip = "Attachments"
        assertEquals(listOf("1"), state.filteredEntries.map { it.id })
        state.chip = "All"
        state.search = "alice"
        assertEquals(listOf("2"), state.filteredEntries.map { it.id })

        // Undo send delays 5 seconds and cancelling restores the compose request.
        state.undoSendEnabled = true
        val letter = Letter(to = "bob@acme.test", subject = "Hi", body = "Draft text")
        state.queueSend(letter, "", "", "")
        assertNotNull(state.pendingSend)
        assertNull(state.composeRequest)

        advanceTimeBy(2_000L)
        state.cancelPendingSend()
        advanceUntilIdle()

        assertNull(state.pendingSend)
        assertEquals("Draft text", state.composeRequest?.initialLetter?.body)
        assertTrue(toasts.contains("Send cancelled"))
    }

    @Test
    fun boardsStateCollapsesCommentSubtreesAndUpdatesPostsEverywhere() = runTest {
        val account = FakeAccount()
        val state = BoardsState(account, this, onToast = {})

        state.loadTimeline()
        advanceUntilIdle()
        assertEquals(1, state.followed.size)
        assertEquals(1, state.timeline.size)

        val parent = BoardPost("c1", "!tech@x", "a@x", "", "Top", emptyList(), emptyList(), 1, 0, 1, null, 1L)
        val child = BoardPost("c2", "!tech@x", "b@x", "", "Nested", emptyList(), emptyList(), 1, 0, 2, "c1", 2L)
        val grandChild = BoardPost("c3", "!tech@x", "c@x", "", "Deep", emptyList(), emptyList(), 1, 0, 3, "c2", 3L)
        val sibling = BoardPost("c4", "!tech@x", "d@x", "", "Sibling", emptyList(), emptyList(), 1, 0, 1, null, 4L)
        state.comments = listOf(parent, child, grandChild, sibling)

        assertEquals(listOf("c1", "c2", "c3", "c4"), state.visibleComments.map { it.id })
        state.toggleCollapsed("c1")
        assertEquals(listOf("c1", "c4"), state.visibleComments.map { it.id })
        state.toggleCollapsed("c1")
        assertEquals(listOf("c1", "c2", "c3", "c4"), state.visibleComments.map { it.id })

        val updated = state.timeline.first().copy(pinned = true)
        state.activePost = state.timeline.first()
        state.updatePostEverywhere(updated)
        assertTrue(state.timeline.first().pinned)
        assertTrue(state.activePost?.pinned == true)

        state.activeBoard = SpaceSummary("!tech@x", "Tech", "", 1, false)
        state.navigateBack()
        assertNull(state.activePost)
        assertNotNull(state.activeBoard)
        state.navigateBack()
        assertNull(state.activeBoard)
    }

    @Test
    fun filesDriveStateTracksBreadcrumbsFiltersAndFolderNavigation() = runTest {
        val account = FakeAccount()
        account.driveFolders += listOf(
            FolderItem(id = "root-docs", name = "Docs", parentId = ""),
            FolderItem(id = "sub-2027", name = "2027", parentId = "root-docs"),
        )
        account.driveFiles += listOf(
            FileItem(id = "f1", host = "coffee.com", name = "notes.txt", size = 100L, contentType = "text/plain", starred = true, trashed = false, folderId = ""),
            FileItem(id = "f2", host = "coffee.com", name = "plan.pdf", size = 200L, contentType = "application/pdf", starred = false, trashed = false, folderId = "sub-2027"),
            FileItem(id = "f3", host = "coffee.com", name = "old.bin", size = 300L, contentType = "application/octet-stream", starred = false, trashed = true, folderId = ""),
        )
        val state = FilesDriveState(
            account = account,
            accountDirectory = "/tmp/acct",
            scope = this,
            onPickFilePath = { null },
            onSaveFileFromPath = { _, _ -> null },
            onToast = {},
        )

        state.loadDrive()
        advanceUntilIdle()
        assertEquals(listOf("root-docs"), state.childFolders.map { it.id })
        assertEquals(listOf("f1"), state.visibleFiles.map { it.id })

        state.openFolder("sub-2027")
        assertEquals(listOf("Docs", "2027"), state.breadcrumbs.map { it.name })
        assertEquals(listOf("f2"), state.visibleFiles.map { it.id })

        state.navigateUp()
        assertEquals("root-docs", state.currentFolderId)
        assertEquals(listOf("sub-2027"), state.childFolders.map { it.id })

        state.selectFilter("Starred")
        advanceUntilIdle()
        assertEquals("", state.currentFolderId)
        assertEquals(listOf("f1"), state.visibleFiles.map { it.id })

        state.selectFilter("Trash")
        advanceUntilIdle()
        assertEquals(listOf("f3"), state.visibleFiles.map { it.id })
    }

    @Test
    fun notificationsStateBlocksActionsOnUnverifiedItemsAndTracksUnreadCount() = runTest {
        val toasts = mutableListOf<String>()
        val openedChats = mutableListOf<String>()
        var lastUnread = -1
        val account = FakeAccount()
        val unverified = NotificationItem(
            id = "n1",
            messageId = "m1",
            threadId = "t1",
            sender = "mallory@evil.test",
            category = "invite",
            title = "Suspicious invite",
            text = "Click here",
            time = 100L,
            read = false,
            verified = false,
            actions = listOf(NotificationActionItem("accept", "Accept", "primary", "action")),
        )
        val verified = NotificationItem(
            id = "n2",
            messageId = "m2",
            threadId = "t2",
            sender = "alice@nosial.net",
            category = "mention",
            title = "Mentioned you",
            text = "Check this out",
            targetChat = "#lounge@nosial.net",
            time = 200L,
            read = false,
            verified = true,
            actions = listOf(
                NotificationActionItem("open", "Open", "primary", "open"),
                NotificationActionItem("ack", "Acknowledge", "secondary", "action"),
            ),
        )
        account.notificationStacks += listOf(
            NotificationStackItem("k1", "mallory@evil.test", "t1", muted = false, unreadCount = 1, latestTime = 100L, entries = listOf(unverified)),
            NotificationStackItem("k2", "alice@nosial.net", "t2", muted = false, unreadCount = 1, latestTime = 200L, entries = listOf(verified)),
        )

        val state = NotificationsState(
            account = account,
            scope = this,
            onOpenChat = { openedChats += it },
            onOpenLink = {},
            onUnreadChanged = { lastUnread = it },
            onToast = { toasts += it },
        )

        state.refresh(syncRemote = true)
        advanceUntilIdle()
        assertEquals(2, lastUnread)
        assertEquals(1, state.filteredStacks("alice").size)

        // Unverified action is refused without calling backend act()
        state.runAction(unverified, unverified.actions.first())
        advanceUntilIdle()
        assertTrue(account.actedActions.isEmpty())
        assertTrue(toasts.any { it.contains("Unverified") })

        // Verified open action routes to chat and marks read
        state.runAction(verified, verified.actions.first())
        advanceUntilIdle()
        assertEquals(listOf("#lounge@nosial.net"), openedChats)
        assertEquals(1, lastUnread)

        // Verified backend action succeeds
        state.runAction(verified, verified.actions.last())
        advanceUntilIdle()
        assertEquals(listOf("n2" to "ack"), account.actedActions)
    }
}
