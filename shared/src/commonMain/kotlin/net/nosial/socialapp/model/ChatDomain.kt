package net.nosial.socialapp.model

data class Conversation(
    val id: String,
    val peer: String,
    val title: String,
    val isGroup: Boolean,
    val state: String,
)

data class ReactionCount(
    val emoji: String,
    val count: Long,
)

data class MarkupAttr(
    val key: String,
    val value: String,
)

data class MarkupNode(
    val tag: String,
    val text: String,
    val attrs: List<MarkupAttr> = emptyList(),
    val children: List<MarkupNode> = emptyList(),
) {
    val isText: Boolean get() = tag.isEmpty()

    fun attr(name: String): String? = attrs.firstOrNull { it.key == name }?.value
}

data class FlatMarkupEntry(
    val id: Int,
    val parentId: Int,
    val tag: String,
    val text: String,
    val attrs: List<MarkupAttr>,
)

fun buildMarkupTree(entries: List<FlatMarkupEntry>): List<MarkupNode> {
    if (entries.isEmpty()) return emptyList()
    val byParent = HashMap<Int, MutableList<FlatMarkupEntry>>()
    for (entry in entries) {
        byParent.getOrPut(entry.parentId) { ArrayList() }.add(entry)
    }

    fun build(parentId: Int): List<MarkupNode> {
        val list = byParent[parentId] ?: return emptyList()
        return list.map { e ->
            MarkupNode(
                tag = e.tag,
                text = e.text,
                attrs = e.attrs,
                children = build(e.id),
            )
        }
    }
    return build(-1)
}

data class ChatAttachment(
    val kind: String,
    val fileId: String,
    val previewId: String,
    val name: String,
    val subtitle: String,
    val size: Long,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val placeholder: ByteArray = ByteArray(0),
)

data class ChatMessage(
    val id: String,
    val author: String,
    val text: String,
    val body: List<MarkupNode> = emptyList(),
    val attachments: List<ChatAttachment> = emptyList(),
    val forwardAuthor: String = "",
    val forwardChat: String = "",
    val callSummary: String = "",
    val mine: Boolean,
    val time: Long,
    val edited: Boolean = false,
    val pinned: Boolean = false,
    val replyTo: String? = null,
    val reactions: List<ReactionCount> = emptyList(),
) {
    fun previewSummary(): String {
        if (text.isNotBlank()) return text
        if (callSummary.isNotBlank()) return callSummary
        val first = attachments.firstOrNull() ?: return ""
        return when (first.kind) {
            "image" -> if (first.name.isNotBlank()) "[Image: ${first.name}]" else "[Image]"
            "video" -> if (first.name.isNotBlank()) "[Video: ${first.name}]" else "[Video]"
            "audio" -> if (first.name.isNotBlank()) "[Audio: ${first.name}]" else "[Audio]"
            "voice" -> "[Voice message]"
            "contact" -> "[Contact: ${first.name}]"
            "link" -> "[Link: ${first.name}]"
            else -> if (first.name.isNotBlank()) "[File: ${first.name}]" else "[File]"
        }
    }
}

/** A chat as a file, and what it lacks. */
class ChatExport(
    val data: ByteArray,
    val messages: Int,
    val from: Long,
    val to: Long,
    val olderMissing: Boolean = false,
    val missingFiles: Int = 0,
    val unproven: Int = 0,
)

data class ConversationDraft(
    val text: String,
    val reply: String,
)

data class HistoryPage(
    val messages: List<ChatMessage>,
    val before: Long,
)

interface ChatApi {
    suspend fun refresh(): List<Conversation> = emptyList()

    suspend fun start(address: String): Conversation = error("Direct chats unavailable")

    suspend fun messages(id: String): List<ChatMessage> = emptyList()

    suspend fun downloadFile(chatId: String, fileId: String): ByteArray = ByteArray(0)

    suspend fun sendText(id: String, text: String, replyTo: String = "") {}

    suspend fun sendVoice(id: String, wave: ByteArray, replyTo: String = ""): Unit =
        error("Voice messages are unavailable")

    suspend fun sendFile(
        id: String,
        name: String,
        contentType: String,
        data: ByteArray,
        caption: String = "",
        replyTo: String = "",
    ) {}

    suspend fun editMessage(id: String, messageId: String, text: String) {}

    suspend fun deleteMessage(id: String, messageId: String) {}

    suspend fun reactMessage(id: String, messageId: String, emoji: String) {}

    suspend fun export(id: String, password: String): ChatExport = error("Chat export unavailable")

    suspend fun groupDirectory(domain: String, query: String, page: Long): List<SpaceSummary> = emptyList()

    suspend fun joinGroup(address: String): Conversation = error("Groups unavailable")

    suspend fun leaveGroup(address: String) {}

    suspend fun createGroup(name: String, title: String, description: String): Conversation =
        error("Groups unavailable")

    suspend fun groupDetails(address: String): SpaceDetails = error("Groups unavailable")

    suspend fun pinned(): List<String> = emptyList()

    suspend fun pin(id: String, pinned: Boolean): Unit = error("Pinning unavailable")

    suspend fun draft(id: String): ConversationDraft? = null

    suspend fun saveDraft(id: String, text: String, reply: String) {}

    suspend fun closeDirect(id: String): Unit = error("Closing unavailable")

    suspend fun sendReadReceipt(id: String, message: String): Unit = error("Receipt unavailable")

    suspend fun sendTyping(id: String) {}

    suspend fun typists(id: String): List<String> = emptyList()

    suspend fun forwardMessage(fromChat: String, messageId: String, toChat: String): Unit =
        error("Forwarding unavailable")

    suspend fun directChatsWithPeer(peer: String): List<Conversation> = emptyList()

    suspend fun directHistoryPage(id: String, beforeIndex: Long, limit: Int = 100): HistoryPage =
        HistoryPage(messages(id), 0)

    suspend fun sharedFiles(id: String): List<ChatAttachment> = messages(id).flatMap { it.attachments }

    suspend fun groupHistory(id: String, before: Long): HistoryPage = HistoryPage(messages(id), 0)
}

internal object DefaultChatApi : ChatApi
