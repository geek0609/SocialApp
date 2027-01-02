package net.nosial.socialapp.ui.chats

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.nosial.socialapp.model.ChatAttachment
import net.nosial.socialapp.model.ChatExport
import net.nosial.socialapp.model.ChatMessage
import net.nosial.socialapp.model.Conversation
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.model.SpaceDetails
import net.nosial.socialapp.model.SpaceSummary
import net.nosial.socialapp.platform.PlatformEnv
import net.nosial.socialapp.platform.ignoreFailure
import net.nosial.socialapp.ui.common.MediaCache
import net.nosial.socialapp.ui.common.attempt
import net.nosial.socialapp.ui.common.pickFile
import net.nosial.socialapp.ui.common.saveFile
import kotlin.time.TimeMark
import kotlin.time.TimeSource

internal val QuickEmojis = listOf("👍", "❤️", "😂", "😮", "😢", "🙏", "🎉")
internal const val IMAGE_BUDGET = 48L * 1024L * 1024L
internal const val FILE_BUDGET = 16L * 1024L * 1024L
internal const val KEPT_FILE_SIZE = 2 * 1024 * 1024
internal const val BUBBLE_IMAGE_SIDE = 1024

private fun counted(count: Int, what: String) = if (count == 1) "1 $what" else "$count ${what}s"

internal fun ChatExport.contents(): String =
    "${counted(messages, "message")} from ${PlatformEnv.formatTimestamp(from)} to ${PlatformEnv.formatTimestamp(to)}"

/** Plain-language summary of what an export lacks, empty when nothing is missing. */
internal fun ChatExport.gaps(): List<String> = buildList {
    if (olderMissing) add("Older messages may be missing.")
    if (missingFiles > 0) add("${counted(missingFiles, "attachment")} could not be included.")
    if (unproven > 0) add("${counted(unproven, "message")} left out, because the author could not be verified.")
}

@Stable
internal class ChatsState(
    val account: SocialAccount,
    private val scope: CoroutineScope,
    private val onVisibleChatChange: (String?) -> Unit,
    private val onToast: (String) -> Unit,
) {
    var search by mutableStateOf("")
    var domainSearch by mutableStateOf("")
    var filter by mutableStateOf("All")

    var conversations by mutableStateOf<List<Conversation>>(emptyList())
    var chatsLoadedOnce by mutableStateOf(false)
    var discoveredGroups by mutableStateOf<List<SpaceSummary>>(emptyList())
    var selected by mutableStateOf<Conversation?>(null)
    var messages by mutableStateOf<List<ChatMessage>>(emptyList())
    var pins by mutableStateOf<List<String>>(emptyList())
    var historyBefore by mutableStateOf(0L)
    var paging by mutableStateOf(false)
    var closing by mutableStateOf<Conversation?>(null)
    var directoryPage by mutableStateOf(0L)
    var directoryQuery by mutableStateOf("" to "")
    var moreGroups by mutableStateOf(false)
    var composer by mutableStateOf("")
    var replyingTo by mutableStateOf<ChatMessage?>(null)
    var editingMessage by mutableStateOf<ChatMessage?>(null)

    var busy by mutableStateOf(false)
    var loadingDirectory by mutableStateOf(false)
    var loadingMessages by mutableStateOf(false)
    var messagesError by mutableStateOf<String?>(null)
    var error by mutableStateOf<String?>(null)
    var deliveryError by mutableStateOf<String?>(null)
    private var generation by mutableIntStateOf(0)

    val imageCache = MediaCache<ImageBitmap>(IMAGE_BUDGET) { it.width * it.height * 4L }
    val rawBytesCache = MediaCache<ByteArray>(FILE_BUDGET) { it.size.toLong() }

    var showNewChatSheet by mutableStateOf(false)
    var showDirectPrompt by mutableStateOf(false)
    var showCreateGroupDialog by mutableStateOf(false)
    var sheetMessage by mutableStateOf<ChatMessage?>(null)
    var exportTarget by mutableStateOf<Conversation?>(null)
    var exportGaps by mutableStateOf<String?>(null)
    var infoChat by mutableStateOf<Conversation?>(null)
    var infoGroupDetails by mutableStateOf<SpaceDetails?>(null)
    var selectedChatMuted by mutableStateOf(false)
    var viewerImage by mutableStateOf<Pair<Conversation, ChatAttachment>?>(null)
    var video by mutableStateOf<ChatAttachment?>(null)
    var voiceDialog by mutableStateOf(false)
    var playingId by mutableStateOf<String?>(null)
    var unreadChatIds by mutableStateOf<Set<String>>(emptySet())
    var typists by mutableStateOf<List<String>>(emptyList())
    var forwardTargetMsg by mutableStateOf<ChatMessage?>(null)
    var sharedFilesDialog by mutableStateOf<List<ChatAttachment>?>(null)
    var peerHistoryDialog by mutableStateOf<List<Conversation>?>(null)
    var manageGroupAddress by mutableStateOf<String?>(null)
    var callChat by mutableStateOf<Conversation?>(null)
    var reportMsgTarget by mutableStateOf<Pair<Conversation, ChatMessage>?>(null)
    private var lastTypingMark: TimeMark? = null

    val filteredConversations: List<Conversation>
        get() {
            val q = search.trim().lowercase()
            val ranks = pins.withIndex().associate { it.value to it.index }
            return conversations.sortedBy { ranks[it.id] ?: Int.MAX_VALUE }.filter { c ->
                when {
                    filter == "Unread" && c.id !in unreadChatIds && c.peer !in unreadChatIds -> false
                    filter == "Direct" && c.isGroup -> false
                    filter == "Groups" && !c.isGroup -> false
                    q.isEmpty() -> true
                    else -> c.title.lowercase().contains(q) || c.peer.lowercase().contains(q)
                }
            }
        }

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
                scope.launch { ignoreFailure { account.notifications.markChatRead(id) } }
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

    private fun isComposerIdle(): Boolean = composer.isEmpty() && editingMessage == null && replyingTo == null

    fun selectChat(row: Conversation?) {
        if (busy) return
        if (selected?.id != row?.id) {
            composer = ""
            deliveryError = null
            replyingTo = null
            editingMessage = null
            video = null
            voiceDialog = false
            playingId = null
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
                if (saved != null && selected?.id == row.id && isComposerIdle()) {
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

    fun openDetails(chat: Conversation) {
        infoChat = chat
        infoGroupDetails = null
        if (chat.isGroup) {
            scope.launch {
                infoGroupDetails = runCatching { account.chats.groupDetails(chat.id) }.getOrNull()
            }
        }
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

    fun joinDiscoveredGroup(address: String) {
        scope.launch {
            busy = true
            runCatching { account.chats.joinGroup(address) }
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
    }

    fun onComposerChanged(nextText: String) {
        composer = nextText
        val chat = selected ?: return
        if (nextText.isNotBlank() && editingMessage == null) {
            val elapsed = lastTypingMark?.elapsedNow()?.inWholeMilliseconds ?: Long.MAX_VALUE
            if (elapsed > 4_000L) {
                lastTypingMark = TimeSource.Monotonic.markNow()
                scope.launch { ignoreFailure { account.chats.sendTyping(chat.id) } }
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
                    scope.launch { ignoreFailure { account.chats.saveDraft(chat.id, "", "") } }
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
                scope.launch { ignoreFailure { account.chats.saveDraft(chat.id, "", "") } }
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
                ignoreFailure { loadMessagesFor(chat) }
            }
        }
    }

    fun loadOlderMessages(chat: Conversation) {
        val cursor = historyBefore
        if (paging) return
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
            } catch (_: Exception) {
                onToast("Could not load older messages.")
            } finally {
                paging = false
            }
        }
    }

    suspend fun refreshTypists(chatId: String) {
        typists = runCatching { account.chats.typists(chatId) }.getOrDefault(emptyList())
        if (typists.isNotEmpty()) {
            delay(5_000L)
            typists = runCatching { account.chats.typists(chatId) }.getOrDefault(emptyList())
        }
    }

    fun togglePin(chat: Conversation) {
        val pinned = chat.id !in pins
        scope.launch {
            attempt { account.chats.pin(chat.id, pinned) }
                .onSuccess { pins = if (pinned) listOf(chat.id) + (pins - chat.id) else pins - chat.id }
                .onFailure { onToast("Could not update pinned chats.") }
        }
    }

    fun syncDraft(chat: Conversation) {
        val draft = composer
        val reply = replyingTo?.id.orEmpty()
        scope.launch {
            attempt { account.chats.saveDraft(chat.id, draft, reply) }
                .onSuccess { onToast(if (draft.isEmpty() && reply.isEmpty()) "Draft cleared" else "Draft saved") }
                .onFailure { onToast("Could not save draft.") }
        }
    }

    fun sendReadReceipt(chat: Conversation, messageId: String) {
        scope.launch {
            attempt { account.chats.sendReadReceipt(chat.id, messageId) }
                .onSuccess { onToast("Receipt sent") }
                .onFailure { onToast("Could not send receipt.") }
        }
    }

    fun openPeerHistory(chat: Conversation) {
        scope.launch {
            attempt { account.chats.directChatsWithPeer(chat.peer) }
                .onSuccess { peerHistoryDialog = it }
                .onFailure { onToast("Could not load chat history.") }
        }
    }

    fun openSharedFiles(chat: Conversation) {
        scope.launch {
            attempt { account.chats.sharedFiles(chat.id) }
                .onSuccess { sharedFilesDialog = it }
                .onFailure { onToast("Could not load shared files.") }
        }
    }

    fun confirmCloseDirect(chat: Conversation) {
        closing = null
        scope.launch {
            attempt { account.chats.closeDirect(chat.id) }
                .onSuccess {
                    if (selected?.id == chat.id) selectChat(null)
                    refreshAll()
                }
                .onFailure { onToast("Could not close chat.") }
        }
    }

    fun react(chat: Conversation, messageId: String, emoji: String) {
        scope.launch {
            runCatching {
                account.chats.reactMessage(chat.id, messageId, emoji)
                loadMessagesFor(chat)
            }.onFailure { onToast("Could not add reaction.") }
        }
    }

    fun pressBotButton(chat: Conversation, msg: ChatMessage, action: String) {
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
    }

    fun moderateMessage(chat: Conversation, msg: ChatMessage, action: String, successLabel: String) {
        scope.launch {
            attempt { account.spaces.moderateGroupMessage(chat.id, msg.id, action) }
                .onSuccess {
                    loadMessagesFor(chat)
                    onToast(successLabel)
                }
                .onFailure { onToast("Moderation failed: ${it.message}") }
        }
    }

    fun deleteMessage(chat: Conversation, msg: ChatMessage) {
        scope.launch {
            runCatching {
                account.chats.deleteMessage(chat.id, msg.id)
                loadMessagesFor(chat)
                onToast("Message deleted")
            }.onFailure { onToast("Could not delete message.") }
        }
    }

    fun createGroup(domain: String, slug: String, name: String, desc: String, privateSpace: Boolean) {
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
    }

    fun leaveGroup(chat: Conversation) {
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
    }

    fun exportChat(chat: Conversation, pass: String) {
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
    }

    fun forwardMessage(fromChat: Conversation, msg: ChatMessage, dest: Conversation) {
        forwardTargetMsg = null
        scope.launch {
            attempt { account.chats.forwardMessage(fromChat.id, msg.id, dest.id) }
                .onSuccess { onToast("Forwarded to ${dest.title}") }
                .onFailure { onToast("Forward failed: ${it.message}") }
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
}
