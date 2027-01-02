package net.nosial.socialapp.ui.chats

import net.nosial.socialapp.ui.admin.ReportAbuseDialog
import net.nosial.socialapp.ui.common.Avatar
import net.nosial.socialapp.ui.common.ComposerField
import net.nosial.socialapp.ui.common.CreateSpaceOptionsDialog
import net.nosial.socialapp.ui.common.EmptyView
import net.nosial.socialapp.ui.common.MarkupView
import net.nosial.socialapp.ui.common.MediaCache
import net.nosial.socialapp.ui.common.ResizableSplitPane
import net.nosial.socialapp.ui.common.SearchPill
import net.nosial.socialapp.ui.common.SectionTabRow
import net.nosial.socialapp.ui.common.SendButton
import net.nosial.socialapp.ui.common.SpaceManagementDialog
import net.nosial.socialapp.ui.common.TextPromptDialog
import net.nosial.socialapp.ui.common.VideoPlayerDialog
import net.nosial.socialapp.ui.common.VoiceMessageDialog
import net.nosial.socialapp.ui.common.attempt
import net.nosial.socialapp.ui.common.formatBytes
import net.nosial.socialapp.ui.common.formatDuration
import net.nosial.socialapp.ui.common.matches
import net.nosial.socialapp.ui.common.pickFile
import net.nosial.socialapp.ui.common.saveFile
import net.nosial.socialapp.ui.common.senderColor
import net.nosial.socialapp.ui.common.startLine

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.GroupAdd
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shortcut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.nosial.socialapp.model.ChatAttachment
import net.nosial.socialapp.model.ChatExport
import net.nosial.socialapp.model.ChatMessage
import net.nosial.socialapp.model.Conversation
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.model.SpaceDetails
import net.nosial.socialapp.model.SpaceSummary
import net.nosial.socialapp.model.SyncStatus
import net.nosial.socialapp.platform.PlatformBackHandler
import net.nosial.socialapp.platform.PlatformEnv
import net.nosial.socialapp.platform.OnMediaBackground
import net.nosial.socialapp.platform.playAudio
import net.nosial.socialapp.theme.LocalAppUiSettings
import net.nosial.socialapp.theme.SocialColors

/** Longest side of an image shown in a message bubble. */
private const val BUBBLE_IMAGE_SIDE = 1280

/** Downloaded attachments up to this size may stay in memory while the account is open. */
private const val KEPT_FILE_SIZE = 4 * 1024 * 1024

/** What decoded images and downloaded files may take up in memory. */
private const val IMAGE_BUDGET = 96L * 1024 * 1024
private const val FILE_BUDGET = 32L * 1024 * 1024

private val QuickEmojis = listOf("👍", "❤️", "😂", "🎉", "😮", "🙏")

private fun counted(count: Int, what: String) = if (count == 1) "1 $what" else "$count ${what}s"

private fun ChatExport.contents(): String =
    "${counted(messages, "message")} from ${PlatformEnv.formatTimestamp(from)} to ${PlatformEnv.formatTimestamp(to)}"

internal fun ChatExport.gaps(): List<String> = buildList {
    if (olderMissing) add("Older messages may be missing.")
    if (missingFiles > 0) add("${counted(missingFiles, "attachment")} could not be included.")
    if (unproven > 0) add("${counted(unproven, "message")} left out, because the author could not be verified.")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ChatsTab(
    account: SocialAccount,
    wide: Boolean,
    accountAvatar: (@Composable () -> Unit)?,
    pendingPeer: String?,
    onConsumedPendingPeer: () -> Unit,
    pendingChatId: String? = null,
    onConsumedPendingChatId: () -> Unit = {},
    liveRevision: Int = 0,
    syncStatus: SyncStatus? = null,
    onVisibleChatChange: (String?) -> Unit = {},
    onRetryOutbox: (() -> Unit)? = null,
    onReconcileHistory: (() -> Unit)? = null,
    onToast: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val accent = LocalAppUiSettings.current.accent
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    var search by remember { mutableStateOf("") }
    var domainSearch by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("All") }

    var conversations by remember { mutableStateOf<List<Conversation>>(emptyList()) }
    var chatsLoadedOnce by remember { mutableStateOf(false) }
    var discoveredGroups by remember { mutableStateOf<List<SpaceSummary>>(emptyList()) }
    var selected by remember { mutableStateOf<Conversation?>(null) }
    var messages by remember { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var pins by remember(account) { mutableStateOf(emptyList<String>()) }
    var historyBefore by remember { mutableStateOf(0L) }
    var paging by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf<Conversation?>(null) }
    var directoryPage by remember { mutableStateOf(0L) }
    var directoryQuery by remember { mutableStateOf("" to "") }
    var moreGroups by remember { mutableStateOf(false) }
    var composer by remember { mutableStateOf("") }
    var replyingTo by remember { mutableStateOf<ChatMessage?>(null) }
    var editingMessage by remember { mutableStateOf<ChatMessage?>(null) }

    var busy by remember { mutableStateOf(false) }
    var loadingDirectory by remember { mutableStateOf(false) }
    var loadingMessages by remember { mutableStateOf(false) }
    var messagesError by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var deliveryError by remember { mutableStateOf<String?>(null) }
    var generation by remember { mutableIntStateOf(0) }

    // Session cache for decoded bubble images and small downloaded files
    val imageCache = remember(account) { MediaCache<ImageBitmap>(IMAGE_BUDGET) { it.width * it.height * 4L } }
    val rawBytesCache = remember(account) { MediaCache<ByteArray>(FILE_BUDGET) { it.size.toLong() } }

    var showNewChatSheet by remember { mutableStateOf(false) }
    var showDirectPrompt by remember { mutableStateOf(false) }
    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var sheetMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var exportTarget by remember { mutableStateOf<Conversation?>(null) }
    var exportGaps by remember { mutableStateOf<String?>(null) }
    var infoChat by remember { mutableStateOf<Conversation?>(null) }
    var infoGroupDetails by remember { mutableStateOf<SpaceDetails?>(null) }
    var selectedChatMuted by remember { mutableStateOf(false) }
    var viewerImage by remember { mutableStateOf<Pair<Conversation, ChatAttachment>?>(null) }
    var video by remember(account, selected?.id) { mutableStateOf<ChatAttachment?>(null) }
    var voiceDialog by remember(account, selected?.id) { mutableStateOf(false) }
    var playingId by remember(account, selected?.id) { mutableStateOf<String?>(null) }
    var unreadChatIds by remember(account) { mutableStateOf<Set<String>>(emptySet()) }
    var typists by remember { mutableStateOf<List<String>>(emptyList()) }
    var forwardTargetMsg by remember { mutableStateOf<ChatMessage?>(null) }
    var sharedFilesDialog by remember { mutableStateOf<List<ChatAttachment>?>(null) }
    var peerHistoryDialog by remember { mutableStateOf<List<Conversation>?>(null) }
    var manageGroupAddress by remember { mutableStateOf<String?>(null) }
    var callChat by remember { mutableStateOf<Conversation?>(null) }
    var reportMsgTarget by remember { mutableStateOf<Pair<Conversation, ChatMessage>?>(null) }
    var lastTypingMark by remember { mutableStateOf<kotlin.time.TimeMark?>(null) }

    suspend fun loadMessagesFor(chat: Conversation?, showLoading: Boolean = false) {
        val id = chat?.id ?: return
        val current = ++generation
        if (showLoading) {
            loadingMessages = true
            messagesError = null
        }
        try {
            val page = if (chat.isGroup) {
                account.chats.groupHistory(id, 0)
            } else {
                account.chats.directHistoryPage(id, 0, 100)
            }
            val list = page.messages
            if (selected?.id == id && current == generation) {
                if (messages.isEmpty()) historyBefore = page.before
                val overlap = list.firstOrNull()?.id?.let { first -> messages.indexOfFirst { it.id == first } } ?: -1
                messages = if (overlap > 0) messages.take(overlap) + list else list
                if (overlap < 0) historyBefore = page.before
                loadingMessages = false
                messagesError = null
                unreadChatIds = unreadChatIds - id - chat.peer
                scope.launch { runCatching { account.notifications.markChatRead(id) } }
            }
        } catch (e: Throwable) {
            if (selected?.id == id && current == generation) {
                loadingMessages = false
                messagesError = e.message?.takeIf { it.isNotBlank() } ?: "Could not load messages."
            }
        }
    }

    suspend fun refreshAll() {
        try {
            val updated = account.chats.refresh()
            conversations = updated
            chatsLoadedOnce = true
            attempt { account.chats.pinned() }.onSuccess { pins = it }
            val ids = mutableSetOf<String>()
            attempt { account.notifications.stacks() }.onSuccess { stacks ->
                for (st in stacks) {
                    if (st.unreadCount > 0) {
                        if (st.threadId.isNotBlank()) ids += st.threadId
                        if (st.key.isNotBlank()) ids += st.key
                        if (st.sender.isNotBlank()) ids += st.sender
                        for (entry in st.entries) {
                            if (entry.targetChat.isNotBlank()) ids += entry.targetChat
                        }
                    }
                }
            }
            attempt { account.notifications.alerts(sync = false) }.onSuccess { alerts ->
                for (alert in alerts) {
                    if (alert.targetChat.isNotBlank()) ids += alert.targetChat
                    if (alert.sender.isNotBlank()) ids += alert.sender
                }
            }
            unreadChatIds = ids
            error = null
        } catch (_: Throwable) {
            error = "Unable to sync chats. Retrying…"
        }
        if (selected != null) {
            loadMessagesFor(selected, showLoading = false)
        }
    }

    fun selectChat(row: Conversation?) {
        if (busy) return
        if (selected?.id != row?.id) {
            composer = ""
            deliveryError = null
            replyingTo = null
            editingMessage = null
        }
        selected = row
        onVisibleChatChange(row?.id)
        historyBefore = 0L
        messages = emptyList()
        messagesError = null
        loadingMessages = row != null
        selectedChatMuted = false
        if (row != null) {
            scope.launch {
                val muted = attempt { account.notifications.isChatMuted(row.id) }.getOrDefault(false)
                if (selected?.id == row.id) selectedChatMuted = muted
            }
            scope.launch {
                loadMessagesFor(row, showLoading = true)
                val saved = attempt { account.chats.draft(row.id) }.getOrNull()
                if (saved != null && selected?.id == row.id && composer.isEmpty() && editingMessage == null && replyingTo == null) {
                    composer = saved.text
                    replyingTo = messages.find { it.id == saved.reply }
                }
            }
        }
    }

    fun toggleMuteFor(chat: Conversation) {
        scope.launch {
            val next = !selectedChatMuted
            runCatching { account.notifications.setChatMuted(chat.id, next) }
                .onSuccess {
                    selectedChatMuted = next
                    onToast(if (next) "Muted ${chat.title}" else "Unmuted ${chat.title}")
                }
                .onFailure { e -> onToast("Could not update mute: ${e.message}") }
        }
    }

    closing?.let { chat ->
        AlertDialog(
            onDismissRequest = { closing = null },
            title = { Text("Close direct chat?") },
            text = { Text("End this conversation with ${chat.title}?") },
            dismissButton = { TextButton(onClick = { closing = null }) { Text("Cancel") } },
            confirmButton = { TextButton(onClick = {
                closing = null
                scope.launch {
                    attempt { account.chats.closeDirect(chat.id) }
                        .onSuccess { if (selected?.id == chat.id) selectChat(null); refreshAll() }
                        .onFailure { onToast("Could not close chat.") }
                }
            }) { Text("Close chat") } },
        )
    }

    PlatformBackHandler(enabled = !wide && selected != null) {
        selectChat(null)
    }

    fun startDirectWith(address: String) {
        val trimmed = address.trim()
        if (trimmed.isEmpty() || busy) return
        scope.launch {
            busy = true
            try {
                val row = account.chats.start(trimmed)
                busy = false
                selectChat(row)
                refreshAll()
            } catch (_: Throwable) {
                busy = false
                error = "Could not start chat with $trimmed."
            }
        }
    }

    fun searchGroups(next: Boolean = false) {
        if (loadingDirectory) return
        val query = if (next) directoryQuery else domainSearch.trim() to search.trim()
        val page = if (next) directoryPage + 1 else 1L
        loadingDirectory = true
        scope.launch {
            try {
                attempt { account.chats.groupDirectory(query.first, query.second, page) }
                    .onSuccess { rows ->
                        val prior = if (next) discoveredGroups else emptyList()
                        val combined = (prior + rows).distinctBy { it.address }
                        moreGroups = combined.size > prior.size
                        discoveredGroups = combined
                        directoryPage = page
                        directoryQuery = query
                    }
                    .onFailure { onToast("Could not search group directory.") }
            } finally {
                loadingDirectory = false
            }
        }
    }

    fun sendCurrentMessage() {
        val chat = selected ?: return
        val text = composer.trim()
        if (busy || text.isEmpty()) return
        scope.launch {
            busy = true
            deliveryError = null
            val ok = try {
                val edit = editingMessage
                if (edit != null) {
                    account.chats.editMessage(chat.id, edit.id, text)
                } else {
                    account.chats.sendText(chat.id, text, replyingTo?.id.orEmpty())
                    scope.launch { runCatching { account.chats.saveDraft(chat.id, "", "") } }
                }
                composer = ""
                replyingTo = null
                editingMessage = null
                true
            } catch (_: Throwable) {
                deliveryError = "Delivery unconfirmed. Check the chat before retrying."
                false
            } finally {
                busy = false
            }
            if (ok) {
                runCatching { loadMessagesFor(chat) }
                    .onFailure { error = "Could not refresh the conversation." }
            }
        }
    }

    fun attachAndSendFile() {
        val chat = selected ?: return
        if (busy) return
        scope.launch {
            val picked = pickFile("Attach file or image", onToast) ?: return@launch
            busy = true
            deliveryError = null
            val caption = composer.trim()
            val ok = try {
                account.chats.sendFile(
                    id = chat.id,
                    name = picked.name,
                    contentType = "",
                    data = picked.bytes,
                    caption = caption,
                    replyTo = replyingTo?.id.orEmpty(),
                )
                scope.launch { runCatching { account.chats.saveDraft(chat.id, "", "") } }
                composer = ""
                replyingTo = null
                editingMessage = null
                true
            } catch (e: Throwable) {
                deliveryError = "Could not send ${picked.name}: ${e.message ?: "failed"}"
                false
            } finally {
                busy = false
            }
            if (ok) {
                runCatching { loadMessagesFor(chat) }
            }
        }
    }

    suspend fun loadChatFileBytes(chatId: String, fileId: String): ByteArray? {
        if (fileId.isBlank()) return null
        val key = "$chatId:$fileId"
        rawBytesCache[key]?.let { return it }
        return attempt { account.chats.downloadFile(chatId, fileId) }
            .onSuccess { bytes -> if (bytes.size <= KEPT_FILE_SIZE) rawBytesCache[key] = bytes }
            .getOrNull()
    }

    OnMediaBackground { playingId = null }
    LaunchedEffect(account, selected?.id, playingId) {
        val chat = selected ?: return@LaunchedEffect
        val id = playingId ?: return@LaunchedEffect
        attempt {
            val data = loadChatFileBytes(chat.id, id) ?: error("Could not download audio.")
            playAudio(data)
        }.onFailure { onToast("Could not play this audio. Use Save audio to open it in another player.") }
        if (playingId == id) playingId = null
    }

    suspend fun loadChatImage(chatId: String, fileId: String): ImageBitmap? {
        val key = "$chatId:$fileId"
        imageCache[key]?.let { return it }
        val bytes = loadChatFileBytes(chatId, fileId) ?: return null
        return withContext(Dispatchers.Default) { PlatformEnv.decodeImage(bytes, BUBBLE_IMAGE_SIDE) }
            ?.also { imageCache[key] = it }
    }

    fun saveAttachment(chat: Conversation, att: ChatAttachment) {
        scope.launch {
            val bytes = loadChatFileBytes(chat.id, att.fileId)
            if (bytes == null) {
                onToast("Could not download ${att.name}")
                return@launch
            }
            val saved = saveFile(att.name.ifBlank { "attachment" }, bytes, onToast)
            if (saved != null) {
                onToast("Saved ${att.name} to $saved")
            }
        }
    }

    LaunchedEffect(account, liveRevision) {
        refreshAll()
    }

    LaunchedEffect(pendingPeer) {
        val peer = pendingPeer
        if (!peer.isNullOrBlank()) {
            onConsumedPendingPeer()
            startDirectWith(peer)
        }
    }

    LaunchedEffect(pendingChatId, conversations, chatsLoadedOnce) {
        val chatId = pendingChatId
        if (!chatId.isNullOrBlank()) {
            val match = conversations.firstOrNull { it.id == chatId || it.peer == chatId }
            if (match != null) {
                onConsumedPendingChatId()
                selectChat(match)
            } else if (chatsLoadedOnce) {
                onConsumedPendingChatId()
            }
        }
    }

    val filteredConversations = remember(conversations, filter, search, pins, unreadChatIds) {
        val q = search.trim().lowercase()
        val ranks = pins.withIndex().associate { it.value to it.index }
        conversations.sortedBy { ranks[it.id] ?: Int.MAX_VALUE }.filter { c ->
            when {
                filter == "Unread" && c.id !in unreadChatIds && c.peer !in unreadChatIds -> false
                filter == "Direct" && c.isGroup -> false
                filter == "Groups" && !c.isGroup -> false
                q.isEmpty() -> true
                else -> c.title.lowercase().contains(q) || c.peer.lowercase().contains(q)
            }
        }
    }

    val listPane: @Composable () -> Unit = {
        Scaffold(
            containerColor = SocialColors.SurfaceBg,
            floatingActionButton = {
                FloatingActionButton(
                    onClick = { if (!busy) showNewChatSheet = true },
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ) {
                    Icon(Icons.Outlined.Edit, contentDescription = "New chat")
                }
            },
        ) { innerPadding ->
            Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                SearchPill(
                    value = search,
                    onValueChange = { search = it },
                    hint = if (filter == "Discover") "Filter groups" else "Search chats",
                    trailing = accountAvatar,
                )
                SectionTabRow(
                    tabs = listOf("All", "Unread", "Direct", "Groups", "Discover"),
                    selected = filter,
                    onSelect = { t ->
                        filter = t
                        if (t == "Discover") searchGroups()
                    },
                )
                if (syncStatus != null && (!syncStatus.connected || syncStatus.pendingOutbox > 0 || syncStatus.directGapDays > 0)) {
                    Surface(
                        color = SocialColors.CardBg,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = buildString {
                                        if (!syncStatus.connected) append("Offline — showing local history")
                                        if (syncStatus.pendingOutbox > 0) {
                                            if (isNotEmpty()) append(" · ")
                                            append("${syncStatus.pendingOutbox} queued send(s)")
                                        }
                                        if (syncStatus.directGapDays > 0) {
                                            if (isNotEmpty()) append(" · ")
                                            append("History gaps detected")
                                        }
                                    },
                                    color = SocialColors.TextSecondary,
                                    fontSize = 12.sp,
                                    modifier = Modifier.weight(1f),
                                )
                                if (syncStatus.pendingOutbox > 0 && onRetryOutbox != null) {
                                    TextButton(onClick = onRetryOutbox, contentPadding = PaddingValues(horizontal = 8.dp)) {
                                        Text("Retry", fontSize = 12.sp)
                                    }
                                }
                                if (syncStatus.directGapDays > 0 && onReconcileHistory != null) {
                                    TextButton(onClick = onReconcileHistory, contentPadding = PaddingValues(horizontal = 8.dp)) {
                                        Text("Sync devices", fontSize = 12.sp)
                                    }
                                }
                            }
                            if (syncStatus.lastSyncedMs > 0L) {
                                Text(
                                    "Last synced ${PlatformEnv.formatTimestamp(syncStatus.lastSyncedMs)}",
                                    color = SocialColors.TextMuted,
                                    fontSize = 11.sp,
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = SocialColors.Divider)
                }
                if (error != null) {
                    Surface(
                        color = SocialColors.Danger.copy(alpha = 0.12f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = error!!,
                            color = SocialColors.Danger,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        )
                    }
                }
                if (busy || loadingDirectory) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                if (filter == "Discover") {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = domainSearch,
                            onValueChange = { domainSearch = it },
                            placeholder = { Text("Server domain (empty = yours)", maxLines = 1) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        Button(enabled = !loadingDirectory, onClick = { searchGroups() }) {
                            Text("Search")
                        }
                    }
                    if (discoveredGroups.isEmpty()) {
                        EmptyView(
                            icon = Icons.Outlined.Groups,
                            title = "No public groups found",
                            subtitle = "Search another server domain or create a group.",
                            action = {
                                OutlinedButton(onClick = { showCreateGroupDialog = true }) {
                                    Text("Create group")
                                }
                            },
                        )
                    } else {
                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                            itemsIndexed(discoveredGroups, key = { _, g -> g.address }) { _, g ->
                                val already = conversations.any { it.id == g.address }
                                ListItem(
                                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                    leadingContent = { Avatar(g.address, isGroup = true) },
                                    headlineContent = { Text(g.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    supportingContent = {
                                        Text(
                                            text = buildString {
                                                append("${g.address} · ${g.count} members")
                                                if (g.description.isNotBlank()) append("\n${g.description}")
                                            },
                                            color = SocialColors.TextMuted,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                    trailingContent = {
                                        if (already) {
                                            AssistChip(onClick = {}, label = { Text("Joined") })
                                        } else {
                                            Button(
                                                enabled = !busy,
                                                onClick = {
                                                    scope.launch {
                                                        busy = true
                                                        runCatching { account.chats.joinGroup(g.address) }
                                                            .onSuccess { joined ->
                                                                busy = false
                                                                filter = "All"
                                                                onToast("Joined ${joined.title}")
                                                                selectChat(joined)
                                                                refreshAll()
                                                            }
                                                            .onFailure { e ->
                                                                busy = false
                                                                onToast("Could not join group: ${e.message}")
                                                            }
                                                    }
                                                },
                                            ) {
                                                Text("Join")
                                            }
                                        }
                                    },
                                )
                            }
                            if (moreGroups) item {
                                TextButton(enabled = !loadingDirectory, onClick = { searchGroups(true) }) {
                                    Text("Load more groups")
                                }
                            }
                        }
                    }
                } else {
                    if (filteredConversations.isEmpty()) {
                        EmptyView(
                            icon = Icons.Outlined.Forum,
                            title = "No chats yet",
                            subtitle = "Start a direct chat or browse groups on your server.",
                            action = {
                                Button(onClick = { showNewChatSheet = true }) {
                                    Text("New chat")
                                }
                            },
                        )
                    } else {
                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                            itemsIndexed(filteredConversations, key = { _, c -> c.id }) { _, row ->
                                val isSelected = row.id == selected?.id
                                val bg = if (isSelected) lerp(SocialColors.SurfaceBg, accent, 0.2f) else Color.Transparent
                                ListItem(
                                    colors = ListItemDefaults.colors(containerColor = bg),
                                    leadingContent = { Avatar(row.title, isGroup = row.isGroup) },
                                    headlineContent = {
                                        Text(
                                            text = row.title,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                    supportingContent = {
                                        Text(
                                            text = (if (row.id in pins) "Pinned · " else "") + if (row.isGroup) row.peer else row.state,
                                            color = SocialColors.TextMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                    modifier = Modifier.clickable { selectChat(row) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val transcriptPane: @Composable () -> Unit = {
        val chat = selected
        if (chat == null) {
            EmptyView(
                icon = Icons.Outlined.Forum,
                title = "Select a conversation",
                subtitle = "Choose a direct chat or group from the list.",
            )
        } else {
            val byId = remember(messages) { messages.associateBy { it.id } }
            val bubbleMe = lerp(SocialColors.BubbleMeBase, accent, 0.38f)
            var overflowOpen by remember { mutableStateOf(false) }
            val listState = androidx.compose.runtime.key(chat.id) { rememberLazyListState() }
            var searching by remember(chat.id) { mutableStateOf(false) }
            var query by remember(chat.id) { mutableStateOf("") }

            Scaffold(
                containerColor = SocialColors.BarBg,
                topBar = {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = SocialColors.BarBg),
                        navigationIcon = {
                            if (!wide) {
                                IconButton(onClick = { selectChat(null) }) {
                                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                                }
                            }
                        },
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        infoChat = chat
                                        infoGroupDetails = null
                                        if (chat.isGroup) {
                                            scope.launch {
                                                infoGroupDetails = runCatching { account.chats.groupDetails(chat.id) }.getOrNull()
                                            }
                                        }
                                    },
                            ) {
                                Avatar(chat.title, size = 36.dp, isGroup = chat.isGroup)
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = chat.title,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (selectedChatMuted) {
                                            Spacer(Modifier.width(6.dp))
                                            Icon(
                                                imageVector = Icons.Outlined.NotificationsOff,
                                                contentDescription = "Muted",
                                                tint = SocialColors.TextMuted,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                    Text(
                                        text = if (chat.isGroup) chat.peer else chat.state,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Normal,
                                        color = SocialColors.TextMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        },
                        actions = {
                            IconButton(onClick = { callChat = chat }) {
                                Icon(Icons.Outlined.Call, contentDescription = "Call")
                            }
                            Box {
                                IconButton(onClick = { overflowOpen = true }) {
                                    Icon(Icons.Outlined.MoreVert, contentDescription = "More")
                                }
                                DropdownMenu(
                                    expanded = overflowOpen,
                                    onDismissRequest = { overflowOpen = false },
                                ) {
                                    DropdownMenuItem(text = { Text(if (chat.id in pins) "Unpin chat" else "Pin chat") }, onClick = {
                                        overflowOpen = false
                                        val pinned = chat.id !in pins
                                        scope.launch {
                                            attempt { account.chats.pin(chat.id, pinned) }
                                                .onSuccess { pins = if (pinned) listOf(chat.id) + (pins - chat.id) else pins - chat.id }
                                                .onFailure { onToast("Could not update pinned chats.") }
                                        }
                                    })
                                    DropdownMenuItem(text = { Text("Search messages") }, onClick = {
                                        overflowOpen = false
                                        searching = true
                                    })
                                    if (editingMessage == null) DropdownMenuItem(text = { Text("Sync draft") }, onClick = {
                                        overflowOpen = false
                                        val draft = composer
                                        val reply = replyingTo?.id.orEmpty()
                                        scope.launch {
                                            attempt { account.chats.saveDraft(chat.id, draft, reply) }
                                                .onSuccess { onToast(if (draft.isEmpty() && reply.isEmpty()) "Draft cleared" else "Draft saved") }
                                                .onFailure { onToast("Could not save draft.") }
                                        }
                                    })
                                    if (!chat.isGroup) {
                                        val lastReceived = messages.lastOrNull { !it.mine }
                                        if (lastReceived != null) DropdownMenuItem(text = { Text("Send read receipt") }, onClick = {
                                            overflowOpen = false
                                            scope.launch {
                                                attempt { account.chats.sendReadReceipt(chat.id, lastReceived.id) }
                                                    .onSuccess { onToast("Receipt sent") }
                                                    .onFailure { onToast("Could not send receipt.") }
                                            }
                                        })
                                        DropdownMenuItem(text = { Text("Previous chats") }, onClick = {
                                            overflowOpen = false
                                            scope.launch {
                                                attempt { account.chats.directChatsWithPeer(chat.peer) }
                                                    .onSuccess { peerHistoryDialog = it }
                                                    .onFailure { onToast("Could not load chat history.") }
                                            }
                                        })
                                        DropdownMenuItem(text = { Text("Close direct chat") }, onClick = {
                                            overflowOpen = false
                                            closing = chat
                                        })
                                    }
                                    DropdownMenuItem(text = { Text("Shared files & media") }, onClick = {
                                        overflowOpen = false
                                        scope.launch {
                                            attempt { account.chats.sharedFiles(chat.id) }
                                                .onSuccess { sharedFilesDialog = it }
                                                .onFailure { onToast("Could not load shared files.") }
                                        }
                                    })
                                    if (chat.isGroup) {
                                        DropdownMenuItem(text = { Text("Manage group") }, onClick = {
                                            overflowOpen = false
                                            manageGroupAddress = chat.id
                                        })
                                    }
                                    DropdownMenuItem(
                                        text = { Text("Details") },
                                        onClick = {
                                            overflowOpen = false
                                            infoChat = chat
                                            infoGroupDetails = null
                                            if (chat.isGroup) {
                                                scope.launch {
                                                    infoGroupDetails = runCatching { account.chats.groupDetails(chat.id) }.getOrNull()
                                                }
                                            }
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(if (selectedChatMuted) "Unmute notifications" else "Mute notifications") },
                                        leadingIcon = {
                                            Icon(
                                                if (selectedChatMuted) Icons.Outlined.NotificationsActive else Icons.Outlined.NotificationsOff,
                                                contentDescription = null,
                                            )
                                        },
                                        onClick = {
                                            overflowOpen = false
                                            toggleMuteFor(chat)
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Refresh") },
                                        onClick = {
                                            overflowOpen = false
                                            scope.launch { loadMessagesFor(chat, showLoading = true) }
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Export .sbchat") },
                                        onClick = {
                                            overflowOpen = false
                                            exportTarget = chat
                                        },
                                    )
                                }
                            }
                        },
                    )
                },
            ) { innerPadding ->
                Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                    if (loadingMessages && messages.isNotEmpty()) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    if (messagesError != null && messages.isNotEmpty()) {
                        Surface(
                            color = SocialColors.Danger.copy(alpha = 0.12f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = messagesError!!,
                                    color = SocialColors.Danger,
                                    fontSize = 13.sp,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(
                                    onClick = {
                                        scope.launch { loadMessagesFor(chat, showLoading = true) }
                                    },
                                ) {
                                    Text("Retry")
                                }
                            }
                        }
                    }
                    if (searching) OutlinedTextField(
                        value = query, onValueChange = { query = it }, singleLine = true,
                        label = { Text("Search loaded messages") }, modifier = Modifier.fillMaxWidth(),
                        trailingIcon = { TextButton(onClick = { searching = false; query = "" }) { Text("Done") } },
                    )
                    Box(modifier = Modifier.weight(1f).fillMaxWidth().background(SocialColors.SurfaceBg)) {
                        when {
                            loadingMessages && messages.isEmpty() -> {
                                Column(
                                    modifier = Modifier.fillMaxSize().testTag("chat_messages_loading"),
                                    verticalArrangement = Arrangement.Center,
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    CircularProgressIndicator()
                                    Spacer(Modifier.height(12.dp))
                                    Text("Loading messages…", color = SocialColors.TextMuted, fontSize = 14.sp)
                                }
                            }
                            messagesError != null && messages.isEmpty() -> {
                                EmptyView(
                                    icon = Icons.Outlined.ErrorOutline,
                                    title = "Could not load messages",
                                    subtitle = messagesError,
                                    action = {
                                        Button(
                                            onClick = {
                                                scope.launch { loadMessagesFor(chat, showLoading = true) }
                                            },
                                        ) {
                                            Text("Retry")
                                        }
                                    },
                                )
                            }
                            messages.isEmpty() -> {
                                EmptyView(
                                    icon = Icons.Outlined.ChatBubbleOutline,
                                    title = "No messages yet",
                                    subtitle = "Send the first message below.",
                                )
                            }
                            else -> {
                                val reversed = remember(messages, query) {
                                    val all = messages.asReversed()
                                    if (query.isBlank()) all else all.filter { it.text.contains(query, ignoreCase = true) }
                                }
                                LazyColumn(
                                    state = listState,
                                    reverseLayout = true,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    modifier = Modifier.fillMaxSize(),
                                ) {
                                    if (reversed.isEmpty()) item { Text("No matches in loaded messages") }
                                    itemsIndexed(reversed, key = { _, m -> m.id }) { revIdx, msg ->
                                        val prev = reversed.getOrNull(revIdx + 1)
                                        val firstInGroup = prev == null || prev.author != msg.author
                                        val quoted = msg.replyTo?.let { byId[it] }

                                        MessageBubbleRow(
                                            chat = chat,
                                            msg = msg,
                                            firstInGroup = firstInGroup,
                                            quoted = quoted,
                                            bubbleMe = bubbleMe,
                                            accent = accent,
                                            imageCache = imageCache,
                                            loadChatImage = ::loadChatImage,
                                            onOpenSheet = { sheetMessage = msg },
                                            onJumpToReply = { targetId ->
                                                val targetIdx = reversed.indexOfFirst { it.id == targetId }
                                                if (targetIdx >= 0) {
                                                    scope.launch { listState.animateScrollToItem(targetIdx) }
                                                }
                                            },
                                            onReact = { emoji ->
                                                scope.launch {
                                                    runCatching {
                                                        account.chats.reactMessage(chat.id, msg.id, emoji)
                                                        loadMessagesFor(chat)
                                                    }.onFailure { onToast("Could not add reaction.") }
                                                }
                                            },
                                            onOpenImage = { att -> viewerImage = chat to att },
                                            onPlayVideo = { att -> playingId = null; video = att },
                                            playingId = playingId,
                                            onPlayAudio = { id -> playingId = if (id == playingId) null else id },
                                            onSaveAttachment = { att -> saveAttachment(chat, att) },
                                            onStartDirect = ::startDirectWith,
                                            onCopyLink = { link ->
                                                clipboard.setText(AnnotatedString(link))
                                                onToast("Copied link: $link")
                                            },
                                            onPressButton = { action ->
                                                scope.launch {
                                                    attempt {
                                                        account.bots.pressButton(
                                                            botAddress = msg.author,
                                                            action = action,
                                                            messageId = msg.id,
                                                            chatId = if (chat.isGroup) "" else chat.id,
                                                            space = if (chat.isGroup) chat.id else "",
                                                        )
                                                    }.onSuccess {
                                                        onToast("Sent action: $action")
                                                        loadMessagesFor(chat)
                                                    }.onFailure { e ->
                                                        onToast("Button failed: ${e.message ?: "unknown error"}")
                                                    }
                                                }
                                            },
                                        )
                                    }
                                    if ((chat.isGroup && historyBefore > 1) || (!chat.isGroup && historyBefore > 0)) item {
                                        TextButton(enabled = !paging, onClick = {
                                            val cursor = historyBefore
                                            paging = true
                                            scope.launch {
                                                try {
                                                    val page = if (chat.isGroup) {
                                                        account.chats.groupHistory(chat.id, cursor)
                                                    } else {
                                                        account.chats.directHistoryPage(chat.id, cursor, 100)
                                                    }
                                                    if (selected?.id == chat.id && cursor == historyBefore) {
                                                        messages = (page.messages + messages).distinctBy { it.id }
                                                        historyBefore = page.before
                                                    }
                                                } catch (e: Exception) {
                                                    onToast("Could not load older messages.")
                                                } finally { paging = false }
                                            }
                                        }) { Text("Load older messages") }
                                    }
                                }
                            }
                        }
                    }

                    LaunchedEffect(chat.id, liveRevision) {
                        typists = runCatching { account.chats.typists(chat.id) }.getOrDefault(emptyList())
                        if (typists.isNotEmpty()) {
                            kotlinx.coroutines.delay(5_000L)
                            typists = runCatching { account.chats.typists(chat.id) }.getOrDefault(emptyList())
                        }
                    }
                    if (typists.isNotEmpty()) {
                        Text(
                            text = "${typists.joinToString()} typing…",
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }

                    if (deliveryError != null) {
                        Surface(
                            color = SocialColors.Danger.copy(alpha = 0.14f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = deliveryError!!,
                                color = SocialColors.Danger,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            )
                        }
                    }

                    if (replyingTo != null || editingMessage != null) {
                        Surface(color = SocialColors.BarBg, modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = if (editingMessage != null) Icons.Outlined.Edit else Icons.AutoMirrored.Outlined.Reply,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (editingMessage != null) "Edit message"
                                        else "Replying to ${replyingTo!!.author}",
                                        color = MaterialTheme.colorScheme.primary,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = (editingMessage ?: replyingTo)!!.previewSummary(),
                                        color = SocialColors.TextMuted,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (editingMessage != null) composer = ""
                                        replyingTo = null
                                        editingMessage = null
                                    },
                                ) {
                                    Icon(Icons.Outlined.Close, contentDescription = "Cancel", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }

                    Surface(color = SocialColors.BarBg, modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            if (editingMessage == null) {
                                IconButton(
                                    enabled = !busy,
                                    onClick = { attachAndSendFile() },
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.AttachFile,
                                        contentDescription = "Attach file or image",
                                        tint = SocialColors.TextMuted,
                                    )
                                }
                            }
                            ComposerField(
                                value = composer,
                                onValueChange = { nextText ->
                                    composer = nextText
                                    if (nextText.isNotBlank() && editingMessage == null) {
                                        val elapsed = lastTypingMark?.elapsedNow()?.inWholeMilliseconds ?: Long.MAX_VALUE
                                        if (elapsed > 4_000L) {
                                            lastTypingMark = kotlin.time.TimeSource.Monotonic.markNow()
                                            scope.launch { runCatching { account.chats.sendTyping(chat.id) } }
                                        }
                                    }
                                },
                                hint = "Message",
                                readOnly = busy,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("chat_composer")
                                    .onPreviewKeyEvent { event ->
                                        if (event.type == KeyEventType.KeyDown &&
                                            (event.key == Key.Enter || event.key == Key.NumPadEnter) &&
                                            !event.isShiftPressed
                                        ) {
                                            sendCurrentMessage()
                                            true
                                        } else {
                                            false
                                        }
                                    },
                            )
                            Spacer(Modifier.width(4.dp))
                            if (composer.isBlank() && editingMessage == null) {
                                IconButton(enabled = !busy, onClick = {
                                    playingId = null
                                    voiceDialog = true
                                }) {
                                    Icon(Icons.Outlined.Mic, contentDescription = "Record voice message", tint = accent)
                                }
                            } else {
                                SendButton(
                                    enabled = !busy && composer.trim().isNotEmpty(),
                                    description = "Send",
                                    onClick = { sendCurrentMessage() },
                                    modifier = Modifier.testTag("chat_send_button"),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    ResizableSplitPane(
        wide = wide,
        showDetail = selected != null,
        master = listPane,
        detail = transcriptPane,
    )

    // Bottom sheet: New chat
    if (showNewChatSheet) {
        ModalBottomSheet(
            onDismissRequest = { showNewChatSheet = false },
            containerColor = SocialColors.CardBg,
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
                Text(
                    "New chat",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                )
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Icon(Icons.Outlined.Person, null) },
                    headlineContent = { Text("Direct chat") },
                    supportingContent = { Text("Start a conversation by Socialbox address", color = SocialColors.TextMuted) },
                    modifier = Modifier.clickable {
                        showNewChatSheet = false
                        showDirectPrompt = true
                    },
                )
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Icon(Icons.Outlined.GroupAdd, null) },
                    headlineContent = { Text("Create group") },
                    supportingContent = { Text("Create a new group on your server", color = SocialColors.TextMuted) },
                    modifier = Modifier.clickable {
                        showNewChatSheet = false
                        showCreateGroupDialog = true
                    },
                )
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Icon(Icons.Outlined.Explore, null) },
                    headlineContent = { Text("Find a group") },
                    supportingContent = { Text("Browse public groups in a server directory", color = SocialColors.TextMuted) },
                    modifier = Modifier.clickable {
                        showNewChatSheet = false
                        selectChat(null)
                        filter = "Discover"
                        searchGroups()
                    },
                )
            }
        }
    }

    if (showDirectPrompt) {
        TextPromptDialog(
            title = "Direct chat",
            label = "Address",
            hint = "name@server",
            confirmLabel = "Start chat",
            onDismiss = { showDirectPrompt = false },
            onConfirm = { addr ->
                showDirectPrompt = false
                if (addr.isNotBlank()) startDirectWith(addr)
            },
        )
    }

    if (showCreateGroupDialog) {
        CreateSpaceOptionsDialog(
            title = "New group",
            handleLabel = "Group handle",
            handleHint = "weekend-rides",
            nameHint = "Weekend rides",
            onDismiss = { showCreateGroupDialog = false },
            onCreate = { domain, slug, name, desc, privateSpace ->
                showCreateGroupDialog = false
                scope.launch {
                    busy = true
                    runCatching { account.spaces.createGroupWithOptions(domain, slug, name, desc, privateSpace) }
                        .onSuccess { row ->
                            busy = false
                            selectChat(row)
                            refreshAll()
                        }
                        .onFailure { e ->
                            busy = false
                            onToast("Could not create group: ${e.message}")
                        }
                }
            },
        )
    }

    manageGroupAddress?.let { addr ->
        SpaceManagementDialog(
            account = account,
            address = addr,
            isGroup = true,
            onDeleted = {
                selectChat(null)
                scope.launch { refreshAll() }
            },
            onDismiss = { manageGroupAddress = null },
            onToast = onToast,
        )
    }

    callChat?.let { target ->
        CallSignalingDialog(
            account = account,
            chat = target,
            onDismiss = { callChat = null },
            onToast = onToast,
        )
    }

    reportMsgTarget?.let { (chat, msg) ->
        ReportAbuseDialog(
            targetLabel = "Message by ${msg.author}",
            destinationServer = msg.author.substringAfter('@', "author's server"),
            evidenceSummary = msg.previewSummary().take(120),
            onDismiss = { reportMsgTarget = null },
            onSubmit = { reason, note -> account.admin.reportChatMessage(chat.id, msg.id, reason, note) },
            onToast = onToast,
        )
    }

    // Bottom sheet: Message actions
    sheetMessage?.let { msg ->
        val chat = selected
        ModalBottomSheet(
            onDismissRequest = { sheetMessage = null },
            containerColor = SocialColors.CardBg,
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    for (emoji in QuickEmojis) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    sheetMessage = null
                                    if (chat != null) {
                                        scope.launch {
                                            runCatching {
                                                account.chats.reactMessage(chat.id, msg.id, emoji)
                                                loadMessagesFor(chat)
                                            }.onFailure { onToast("Could not add reaction.") }
                                        }
                                    }
                                }
                                .padding(10.dp),
                        ) {
                            Text(emoji, fontSize = 24.sp)
                        }
                    }
                }
                HorizontalDivider(color = SocialColors.Divider)
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Icon(Icons.AutoMirrored.Outlined.Reply, null) },
                    headlineContent = { Text("Reply") },
                    modifier = Modifier.clickable {
                        sheetMessage = null
                        replyingTo = msg
                        editingMessage = null
                    },
                )
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Icon(Icons.Outlined.Shortcut, null) },
                    headlineContent = { Text("Forward") },
                    modifier = Modifier.clickable {
                        sheetMessage = null
                        forwardTargetMsg = msg
                    },
                )
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Icon(Icons.Outlined.ContentCopy, null) },
                    headlineContent = { Text("Copy text") },
                    modifier = Modifier.clickable {
                        sheetMessage = null
                        clipboard.setText(AnnotatedString(msg.previewSummary()))
                        onToast("Copied to clipboard")
                    },
                )
                if (chat != null && chat.isGroup) {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { Icon(Icons.Outlined.PushPin, null) },
                        headlineContent = { Text(if (msg.pinned) "Unpin message" else "Pin message") },
                        modifier = Modifier.clickable {
                            sheetMessage = null
                            val action = if (msg.pinned) "unpin" else "pin"
                            scope.launch {
                                attempt { account.spaces.moderateGroupMessage(chat.id, msg.id, action) }
                                    .onSuccess { loadMessagesFor(chat); onToast(if (msg.pinned) "Unpinned" else "Pinned") }
                                    .onFailure { onToast("Moderation failed: ${it.message}") }
                            }
                        },
                    )
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { Icon(Icons.Outlined.Delete, null, tint = SocialColors.Danger) },
                        headlineContent = { Text("Remove message (moderator)", color = SocialColors.Danger) },
                        modifier = Modifier.clickable {
                            sheetMessage = null
                            scope.launch {
                                attempt { account.spaces.moderateGroupMessage(chat.id, msg.id, "remove") }
                                    .onSuccess { loadMessagesFor(chat); onToast("Message removed") }
                                    .onFailure { onToast("Remove failed: ${it.message}") }
                            }
                        },
                    )
                }
                if (chat != null && !msg.mine) {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { Icon(Icons.Outlined.ErrorOutline, null, tint = SocialColors.Danger) },
                        headlineContent = { Text("Report message", color = SocialColors.Danger) },
                        modifier = Modifier.clickable {
                            sheetMessage = null
                            reportMsgTarget = chat to msg
                        },
                    )
                }
                if (msg.mine) {
                    if (msg.text.isNotBlank()) {
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            leadingContent = { Icon(Icons.Outlined.Edit, null) },
                            headlineContent = { Text("Edit") },
                            modifier = Modifier.clickable {
                                sheetMessage = null
                                editingMessage = msg
                                replyingTo = null
                                composer = msg.text
                            },
                        )
                    }
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { Icon(Icons.Outlined.Delete, null, tint = SocialColors.Danger) },
                        headlineContent = { Text("Delete", color = SocialColors.Danger) },
                        modifier = Modifier.clickable {
                            sheetMessage = null
                            if (chat != null) {
                                scope.launch {
                                    runCatching {
                                        account.chats.deleteMessage(chat.id, msg.id)
                                        loadMessagesFor(chat)
                                        onToast("Message deleted")
                                    }.onFailure { onToast("Could not delete message.") }
                                }
                            }
                        },
                    )
                }
            }
        }
    }

    exportTarget?.let { chat ->
        TextPromptDialog(
            title = "Export chat",
            message = if (chat.isGroup) {
                "Saves the group’s messages and attachments to a file."
            } else {
                "Saves the messages this device has, with their attachments, to a file."
            },
            label = "Passphrase (optional)",
            confirmFieldLabel = "Confirm passphrase",
            obscure = true,
            confirmLabel = "Export",
            onDismiss = { exportTarget = null },
            onConfirm = { pass ->
                exportTarget = null
                scope.launch {
                    runCatching { account.chats.export(chat.id, pass) }
                        .onSuccess { export ->
                            val safe = chat.title.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                            val saved = saveFile("$safe.sbchat", export.data, onToast) ?: return@onSuccess
                            val gaps = export.gaps()
                            if (gaps.isEmpty()) {
                                onToast("Exported ${export.contents()} to $saved")
                            } else {
                                exportGaps = "The file has ${export.contents()}.\n\n" + gaps.joinToString("\n")
                            }
                        }
                        .onFailure { e -> onToast("Export failed: ${e.message}") }
                }
            },
        )
    }

    exportGaps?.let { gaps ->
        AlertDialog(
            onDismissRequest = { exportGaps = null },
            title = { Text("The export is incomplete") },
            text = { Text(gaps) },
            confirmButton = { Button(onClick = { exportGaps = null }) { Text("Close") } },
        )
    }

    infoChat?.let { chat ->
        val details = infoGroupDetails
        AlertDialog(
            onDismissRequest = { infoChat = null },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Avatar(details?.title ?: chat.title, size = 36.dp, isGroup = chat.isGroup)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = details?.title ?: chat.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(chat.peer, color = SocialColors.TextMuted)
                    if (!chat.isGroup) {
                        Text("State: ${chat.state}", color = SocialColors.TextMuted, fontSize = 13.sp)
                        Text("Chat ID: ${chat.id}", color = SocialColors.TextMuted, fontSize = 12.sp)
                    } else if (details != null) {
                        if (details.description.isNotBlank()) Text(details.description)
                        Text(
                            "Owner: ${details.owner.ifBlank { "Unknown" }}",
                            fontSize = 13.5.sp,
                        )
                        Text(
                            "Members (${details.membersCount})",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                        )
                        for (member in details.members) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Avatar(member, size = 26.dp)
                                Spacer(Modifier.width(8.dp))
                                Text(member, fontSize = 13.5.sp)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { infoChat = null }) { Text("Close") }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = { toggleMuteFor(chat) },
                    ) { Text(if (selectedChatMuted) "Unmute" else "Mute") }
                    TextButton(
                        onClick = {
                            infoChat = null
                            exportTarget = chat
                        },
                    ) { Text("Export") }
                    if (chat.isGroup) {
                        TextButton(
                            onClick = {
                                infoChat = null
                                scope.launch {
                                    runCatching { account.chats.leaveGroup(chat.id) }
                                        .onSuccess {
                                            selectChat(null)
                                            onToast("Left ${chat.title}")
                                            refreshAll()
                                        }
                                        .onFailure { e -> onToast("Could not leave group: ${e.message}") }
                                }
                            },
                        ) { Text("Leave group", color = SocialColors.Danger) }
                    }
                }
            },
        )
    }

    if (voiceDialog) selected?.let { chat ->
        VoiceMessageDialog(
            recipient = chat.title,
            onDismiss = { voiceDialog = false },
            onSend = { wave ->
                account.chats.sendVoice(chat.id, wave, replyingTo?.id.orEmpty())
                replyingTo = null
                scope.launch { loadMessagesFor(chat) }
            },
        )
    }

    video?.let { attachment ->
        selected?.let { chat ->
            VideoPlayerDialog(
                attachment = attachment,
                load = { loadChatFileBytes(chat.id, attachment.fileId) },
                onSave = { saveAttachment(chat, attachment) },
                onDismiss = { video = null },
            )
        }
    }

    viewerImage?.let { (chat, att) ->
        ImageViewerDialog(
            chat = chat,
            attachment = att,
            imageCache = imageCache,
            loadBytes = ::loadChatFileBytes,
            onSave = { saveAttachment(chat, att) },
            onDismiss = { viewerImage = null },
        )
    }

    forwardTargetMsg?.let { msg ->
        val fromChat = selected
        AlertDialog(
            onDismissRequest = { forwardTargetMsg = null },
            title = { Text("Forward message") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    for (dest in conversations) {
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            leadingContent = { Avatar(dest.title, isGroup = dest.isGroup, size = 34.dp) },
                            headlineContent = { Text(dest.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            modifier = Modifier.clickable {
                                forwardTargetMsg = null
                                if (fromChat != null) {
                                    scope.launch {
                                        attempt { account.chats.forwardMessage(fromChat.id, msg.id, dest.id) }
                                            .onSuccess { onToast("Forwarded to ${dest.title}") }
                                            .onFailure { onToast("Forward failed: ${it.message}") }
                                    }
                                }
                            },
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { forwardTargetMsg = null }) { Text("Cancel") } },
        )
    }

    sharedFilesDialog?.let { files ->
        val chat = selected
        AlertDialog(
            onDismissRequest = { sharedFilesDialog = null },
            title = { Text("Shared files & media (${files.size})") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (files.isEmpty()) {
                        Text("No files or media shared in this conversation yet.", color = SocialColors.TextMuted)
                    } else {
                        for (att in files) {
                            ListItem(
                                colors = ListItemDefaults.colors(containerColor = SocialColors.CardBg),
                                headlineContent = { Text(att.name.ifBlank { att.kind }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                supportingContent = { Text("${att.kind} · ${formatBytes(att.size)}", color = SocialColors.TextMuted, fontSize = 12.sp) },
                                trailingContent = {
                                    IconButton(onClick = {
                                        if (chat != null) {
                                            if (att.kind == "image") viewerImage = chat to att else saveAttachment(chat, att)
                                        }
                                    }) {
                                        Icon(Icons.Outlined.Download, "Open or save")
                                    }
                                },
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { sharedFilesDialog = null }) { Text("Close") } },
        )
    }

    peerHistoryDialog?.let { hist ->
        AlertDialog(
            onDismissRequest = { peerHistoryDialog = null },
            title = { Text("Direct chat history (${hist.size})") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    for (conv in hist) {
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            headlineContent = { Text(conv.title) },
                            supportingContent = { Text(conv.state, color = SocialColors.TextMuted, fontSize = 12.sp) },
                            modifier = Modifier.clickable {
                                peerHistoryDialog = null
                                selectChat(conv)
                            },
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { peerHistoryDialog = null }) { Text("Close") } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MessageBubbleRow(
    chat: Conversation,
    msg: ChatMessage,
    firstInGroup: Boolean,
    quoted: ChatMessage?,
    bubbleMe: Color,
    accent: Color,
    imageCache: MediaCache<ImageBitmap>,
    loadChatImage: suspend (String, String) -> ImageBitmap?,
    onOpenSheet: () -> Unit,
    onJumpToReply: (String) -> Unit = {},
    onReact: (String) -> Unit,
    onOpenImage: (ChatAttachment) -> Unit,
    onPlayVideo: (ChatAttachment) -> Unit,
    playingId: String?,
    onPlayAudio: (String) -> Unit,
    onSaveAttachment: (ChatAttachment) -> Unit,
    onStartDirect: (String) -> Unit,
    onCopyLink: (String) -> Unit,
    onPressButton: (String) -> Unit,
) {
    val alignment = if (msg.mine) Alignment.End else Alignment.Start
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = if (msg.mine) 44.dp else 0.dp, end = if (msg.mine) 0.dp else 44.dp),
        horizontalAlignment = alignment,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 540.dp),
            horizontalAlignment = alignment,
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (msg.mine) bubbleMe else SocialColors.BubbleOther,
                modifier = Modifier
                    .padding(top = if (firstInGroup) 8.dp else 2.dp, bottom = 2.dp)
                    .combinedClickable(
                        onClick = onOpenSheet,
                        onLongClick = onOpenSheet,
                    ),
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    if (chat.isGroup && !msg.mine && firstInGroup) {
                        Text(
                            text = msg.author,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = senderColor(msg.author),
                            modifier = Modifier.padding(bottom = 3.dp),
                        )
                    }

                    if (msg.forwardAuthor.isNotBlank() || msg.forwardChat.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(bottom = 4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Shortcut,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Forwarded from ${msg.forwardAuthor.ifBlank { msg.forwardChat }}",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }

                    if (quoted != null) {
                        Row(
                            modifier = Modifier
                                .padding(bottom = 6.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color.White.copy(alpha = 0.08f))
                                .clickable { onJumpToReply(quoted.id) }
                                .startLine(accent, 3.dp),
                        ) {
                            Column(modifier = Modifier.padding(start = 11.dp, end = 10.dp, top = 4.dp, bottom = 5.dp)) {
                                Text(
                                    text = quoted.author,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = quoted.previewSummary(),
                                    fontSize = 12.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    if (msg.callSummary.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.White.copy(alpha = 0.07f),
                            modifier = Modifier.padding(bottom = 4.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Call,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(msg.callSummary, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }

                    if (msg.attachments.isNotEmpty()) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(bottom = if (msg.body.isNotEmpty() || msg.text.isNotBlank()) 6.dp else 2.dp),
                        ) {
                            for (att in msg.attachments) {
                                ChatAttachmentView(
                                    chatId = chat.id,
                                    attachment = att,
                                    imageCache = imageCache,
                                    loadImage = loadChatImage,
                                    onOpenImage = { onOpenImage(att) },
                                    onPlayVideo = { onPlayVideo(att) },
                                    playing = playingId == att.fileId,
                                    onPlayAudio = { onPlayAudio(att.fileId) },
                                    onDownload = { onSaveAttachment(att) },
                                    onStartDirect = onStartDirect,
                                    onCopyLink = onCopyLink,
                                )
                            }
                        }
                    }

                    if (msg.body.isNotEmpty() || msg.text.isNotBlank()) {
                        MarkupView(
                            nodes = msg.body,
                            fallbackText = msg.text,
                            fontSize = 15.sp,
                            onLinkClick = onCopyLink,
                            onButtonClick = onPressButton,
                            inlineImageLoader = { src ->
                                val fileUuid = src.substringAfterLast('/')
                                // File ids are the server's id plus a suffix for the exact file
                                msg.attachments.firstOrNull { it.fileId.substringBefore('.') == fileUuid }
                                    ?.let { loadChatImage(chat.id, it.previewId.ifBlank { it.fileId }) }
                            },
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.align(Alignment.End),
                    ) {
                        if (msg.pinned) {
                            Icon(
                                imageVector = Icons.Outlined.PushPin,
                                contentDescription = "Pinned",
                                tint = SocialColors.TextMuted,
                                modifier = Modifier.size(12.dp),
                            )
                        }
                        if (msg.edited) {
                            Text("edited", fontSize = 11.sp, color = SocialColors.TextMuted)
                        }
                        Text(
                            text = PlatformEnv.formatTimestamp(msg.time),
                            fontSize = 11.sp,
                            color = SocialColors.TimestampText,
                        )
                    }
                }
            }

            if (msg.reactions.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(bottom = 4.dp),
                ) {
                    for (r in msg.reactions) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = SocialColors.ReactionChipBg,
                            modifier = Modifier.clickable { onReact(r.emoji) },
                        ) {
                            Text(
                                text = "${r.emoji} ${r.count}",
                                fontSize = 12.5.sp,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatAttachmentView(
    chatId: String,
    attachment: ChatAttachment,
    imageCache: MediaCache<ImageBitmap>,
    loadImage: suspend (String, String) -> ImageBitmap?,
    onOpenImage: () -> Unit,
    onPlayVideo: () -> Unit,
    playing: Boolean,
    onPlayAudio: () -> Unit,
    onDownload: () -> Unit,
    onStartDirect: (String) -> Unit,
    onCopyLink: (String) -> Unit,
) {
    when (attachment.kind) {
        "image" -> {
            val targetId = attachment.previewId.ifBlank { attachment.fileId }
            val cacheKey = "$chatId:$targetId"
            var loaded by remember(cacheKey) { mutableStateOf(imageCache[cacheKey]) }
            val placeholder = remember(attachment.fileId, attachment.placeholder.size) {
                if (attachment.placeholder.isNotEmpty()) PlatformEnv.decodeImage(attachment.placeholder, BUBBLE_IMAGE_SIDE) else null
            }
            var loading by remember(cacheKey) { mutableStateOf(loaded == null) }

            LaunchedEffect(cacheKey) {
                loaded = loadImage(chatId, targetId)
                loading = false
            }

            val ratio = if (attachment.width > 0 && attachment.height > 0) {
                (attachment.width.toFloat() / attachment.height.toFloat()).coerceIn(0.6f, 2.2f)
            } else {
                1.4f
            }
            val displayBitmap = loaded ?: placeholder

            Box(
                modifier = Modifier
                    .widthIn(min = 160.dp, max = 340.dp)
                    .heightIn(max = 280.dp)
                    .aspectRatio(ratio, matchHeightConstraintsFirst = false)
                    .clip(RoundedCornerShape(10.dp))
                    .background(SocialColors.MediaPlaceholderBg)
                    .clickable(onClick = onOpenImage),
                contentAlignment = Alignment.Center,
            ) {
                if (displayBitmap != null) {
                    Image(
                        bitmap = displayBitmap,
                        contentDescription = attachment.name.ifBlank { "Image" },
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                if (loading) {
                    Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.55f)) {
                        CircularProgressIndicator(
                            modifier = Modifier.padding(8.dp).size(20.dp),
                            strokeWidth = 2.dp,
                        )
                    }
                } else if (displayBitmap == null) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(12.dp)) {
                        Icon(Icons.Outlined.InsertDriveFile, null, tint = SocialColors.TextMuted)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = attachment.name.ifBlank { "Image" },
                            color = SocialColors.TextMuted,
                            fontSize = 12.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (attachment.size > 0) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color.Black.copy(alpha = 0.6f),
                        modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp),
                    ) {
                        Text(
                            text = formatBytes(attachment.size),
                            fontSize = 11.sp,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }

        "video" -> {
            val previewId = attachment.previewId
            val cacheKey = "$chatId:$previewId"
            val placeholder = remember(attachment.fileId, attachment.placeholder.size) {
                if (attachment.placeholder.isNotEmpty()) PlatformEnv.decodeImage(attachment.placeholder, BUBBLE_IMAGE_SIDE) else null
            }
            var preview by remember(cacheKey) { mutableStateOf(imageCache[cacheKey]) }
            LaunchedEffect(cacheKey) {
                if (previewId.isNotBlank()) preview = loadImage(chatId, previewId)
            }
            val shown = preview ?: placeholder
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = SocialColors.AttachmentBg,
                border = BorderStroke(1.dp, SocialColors.Divider),
                modifier = Modifier.widthIn(min = 220.dp, max = 340.dp),
            ) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp)
                            .background(SocialColors.VideoStageBg)
                            .clickable(onClick = onPlayVideo),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (shown != null) {
                            Image(
                                bitmap = shown,
                                contentDescription = attachment.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.65f)) {
                            Icon(
                                imageVector = Icons.Outlined.PlayArrow,
                                contentDescription = "Play video",
                                tint = Color.White,
                                modifier = Modifier.padding(10.dp).size(28.dp),
                            )
                        }
                        val dur = formatDuration(attachment.durationMs)
                        if (dur.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color.Black.copy(alpha = 0.65f),
                                modifier = Modifier.align(Alignment.BottomStart).padding(6.dp),
                            ) {
                                Text(dur, fontSize = 11.sp, color = Color.White, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(attachment.name.ifBlank { "Video" }, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(formatBytes(attachment.size), fontSize = 11.5.sp, color = SocialColors.TextMuted)
                        }
                        IconButton(onClick = onDownload, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Outlined.Download, contentDescription = "Save video", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        "audio", "voice" -> {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = SocialColors.AttachmentBg,
                border = BorderStroke(1.dp, SocialColors.Divider),
                modifier = Modifier.widthIn(min = 220.dp, max = 340.dp).clickable(onClick = onPlayAudio),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                        modifier = Modifier.size(36.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (playing) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                                contentDescription = if (playing) "Stop audio" else "Play audio",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (attachment.kind == "voice") "Voice message" else attachment.name.ifBlank { "Audio" },
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val dur = formatDuration(attachment.durationMs)
                        val meta = listOfNotNull(
                            dur.takeIf { it.isNotEmpty() },
                            attachment.size.takeIf { it > 0 }?.let(::formatBytes),
                        ).joinToString(" · ")
                        if (meta.isNotEmpty()) {
                            Text(meta, fontSize = 11.5.sp, color = SocialColors.TextMuted)
                        }
                    }
                    IconButton(onClick = onDownload, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Outlined.Download, contentDescription = "Save audio", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        "contact" -> {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = SocialColors.AttachmentBg,
                border = BorderStroke(1.dp, SocialColors.Divider),
                modifier = Modifier.widthIn(min = 210.dp, max = 340.dp),
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Avatar(attachment.name, size = 34.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(attachment.name, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(attachment.subtitle, fontSize = 12.sp, color = SocialColors.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    TextButton(onClick = { onStartDirect(attachment.subtitle) }) {
                        Text("Chat")
                    }
                }
            }
        }

        "link" -> {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = SocialColors.AttachmentBg,
                border = BorderStroke(1.dp, SocialColors.Divider),
                modifier = Modifier
                    .widthIn(min = 210.dp, max = 340.dp)
                    .clickable { onCopyLink(attachment.subtitle) },
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.Link, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(attachment.name, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(attachment.subtitle, fontSize = 12.sp, color = SocialColors.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        else -> {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = SocialColors.AttachmentBg,
                border = BorderStroke(1.dp, SocialColors.Divider),
                modifier = Modifier.widthIn(min = 220.dp, max = 340.dp).clickable(onClick = onDownload),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.InsertDriveFile, null, tint = SocialColors.TextMuted, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(attachment.name.ifBlank { "File" }, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = "${formatBytes(attachment.size)} · ${attachment.subtitle.ifBlank { "file" }}",
                            fontSize = 11.5.sp,
                            color = SocialColors.TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = onDownload, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Outlined.Download, contentDescription = "Save file", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun ImageViewerDialog(
    chat: Conversation,
    attachment: ChatAttachment,
    imageCache: MediaCache<ImageBitmap>,
    loadBytes: suspend (String, String) -> ByteArray?,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    val fullKey = "${chat.id}:${attachment.fileId}"
    val prevKey = "${chat.id}:${attachment.previewId}"
    var full by remember(fullKey) { mutableStateOf<ImageBitmap?>(null) }
    var loading by remember(fullKey) { mutableStateOf(true) }
    var tries by remember(fullKey) { mutableIntStateOf(0) }
    val bitmap = full ?: imageCache[fullKey] ?: imageCache[prevKey]

    LaunchedEffect(fullKey, tries) {
        loading = true
        full = loadBytes(chat.id, attachment.fileId)?.let {
            withContext(Dispatchers.Default) { PlatformEnv.decodeImage(it) }
        }
        loading = false
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            color = SocialColors.MediaOverlayScrim,
            modifier = Modifier.fillMaxSize(),
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(attachment.name.ifBlank { "Image" }, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        if (attachment.size > 0) {
                            Text(
                                text = buildString {
                                    append(formatBytes(attachment.size))
                                    if (attachment.width > 0 && attachment.height > 0) {
                                        append(" · ${attachment.width}×${attachment.height}")
                                    }
                                },
                                color = SocialColors.TextMuted,
                                fontSize = 12.sp,
                            )
                        }
                    }
                    IconButton(onClick = onSave) {
                        Icon(Icons.Outlined.Download, contentDescription = "Save")
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close")
                    }
                }
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap,
                            contentDescription = attachment.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().padding(12.dp),
                        )
                    }
                    if (loading) {
                        CircularProgressIndicator()
                    } else if (full == null) {
                        Surface(shape = RoundedCornerShape(12.dp), color = Color.Black.copy(alpha = 0.7f)) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(16.dp),
                            ) {
                                Text("Could not load the full image")
                                TextButton(onClick = { tries += 1 }) { Text("Retry") }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CreateSpaceDialog(
    title: String,
    handleLabel: String,
    handleHint: String,
    nameHint: String,
    onDismiss: () -> Unit,
    onCreate: (handle: String, displayTitle: String, description: String) -> Unit,
) {
    var slug by remember { mutableStateOf("") }
    var displayTitle by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = slug,
                    onValueChange = { slug = it },
                    label = { Text(handleLabel) },
                    placeholder = { Text(handleHint) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = displayTitle,
                    onValueChange = { displayTitle = it },
                    label = { Text("Title") },
                    placeholder = { Text(nameHint) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text("Description (optional)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                enabled = slug.trim().isNotEmpty(),
                onClick = {
                    val h = slug.trim()
                    val t = displayTitle.trim().ifEmpty { h }
                    onCreate(h, t, desc.trim())
                },
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
