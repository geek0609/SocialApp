package net.nosial.socialapp.model

data class RegistrationResult(
    val key: ByteArray,
    val recovery: String,
)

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

data class SpaceSummary(
    val address: String,
    val title: String,
    val description: String,
    val count: Long,
    val isGroup: Boolean,
)

data class SpaceDetails(
    val address: String,
    val title: String,
    val description: String,
    val owner: String,
    val membersCount: Long,
    val members: List<String>,
)

data class ContactItem(
    val address: String,
    val displayName: String,
    val notes: String,
    val trust: String,
    val verified: Boolean,
    val blocked: Boolean,
)

data class MailSummary(
    val id: String,
    val subject: String,
    val from: String,
    val snippet: String,
    val time: Long,
    val unread: Boolean,
    val flagged: Boolean,
    val kind: String,
    val attachments: Long,
)

data class FileItem(
    val id: String,
    val host: String,
    val name: String,
    val size: Long,
    val contentType: String,
    val starred: Boolean,
    val trashed: Boolean,
)

data class MailDetail(
    val id: String,
    val kind: String,
    val subject: String,
    val from: String,
    val body: String,
    val bodyNodes: List<MarkupNode> = emptyList(),
    val time: Long,
    val verified: Boolean,
    val attachments: List<FileItem> = emptyList(),
)

data class BoardPost(
    val id: String,
    val board: String,
    val author: String,
    val title: String,
    val text: String,
    val bodyNodes: List<MarkupNode> = emptyList(),
    val attachments: List<ChatAttachment> = emptyList(),
    val score: Long,
    val comments: Long,
    val depth: Int,
    val parentId: String? = null,
    val time: Long,
    val pinned: Boolean = false,
    val locked: Boolean = false,
)

data class BotSummary(
    val address: String,
    val created: Long,
    val commands: Int,
)

data class CreatedBot(
    val bot: BotSummary,
    val key: ByteArray,
)

data class TrafficPart(
    val domain: String,
    val transport: String,
    val sent: Long,
    val received: Long,
)

data class AccountProfile(
    val address: String,
    val domain: String,
    val totalSent: Long,
    val totalReceived: Long,
    val parts: List<TrafficPart> = emptyList(),
)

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

data class PortablePreview(
    val kind: String,
    val verified: Boolean,
    val status: String,
    val title: String,
    val summary: String,
    val body: String,
)

data class DeviceInfo(val fingerprint: String, val added: Long, val current: Boolean)

interface SocialAccount {
    suspend fun devices(): List<DeviceInfo>
    suspend fun revokeDevice(fingerprint: String, key: ByteArray, password: String, compromised: Boolean)
    fun saveSession(password: String): ByteArray
    fun sessionId(): String
    fun connectionGeneration(): Long
    fun profile(): AccountProfile
    suspend fun verifyPortableFile(bytes: ByteArray, password: String): PortablePreview

    suspend fun refreshChats(): List<Conversation>
    suspend fun startChat(address: String): Conversation
    suspend fun messages(id: String): List<ChatMessage>
    suspend fun downloadChatFile(chatId: String, fileId: String): ByteArray
    suspend fun sendText(id: String, text: String, replyTo: String = "")
    suspend fun sendChatFile(
        id: String,
        name: String,
        contentType: String,
        data: ByteArray,
        caption: String = "",
        replyTo: String = "",
    )
    suspend fun editMessage(id: String, messageId: String, text: String)
    suspend fun deleteMessage(id: String, messageId: String)
    suspend fun reactMessage(id: String, messageId: String, emoji: String)
    suspend fun exportChat(id: String, password: String): ChatExport
    suspend fun groupDirectory(domain: String, query: String, page: Long): List<SpaceSummary>
    suspend fun joinGroup(address: String): Conversation
    suspend fun leaveGroup(address: String)
    suspend fun createGroup(name: String, title: String, description: String): Conversation
    suspend fun groupDetails(address: String): SpaceDetails

    suspend fun contacts(): List<ContactItem>
    suspend fun requestContact(address: String)
    suspend fun updateContact(address: String, displayName: String, notes: String)
    suspend fun setContactTrust(address: String, trusted: Boolean)
    suspend fun setContactBlocked(address: String, blocked: Boolean)
    suspend fun deleteContact(address: String)

    suspend fun mailbox(folder: String): List<MailSummary>
    suspend fun openMail(id: String): MailDetail
    suspend fun answerInvite(id: String, accept: Boolean)
    suspend fun moveMail(id: String, folder: String)
    suspend fun setMailFlag(id: String, flag: String, value: Boolean)
    suspend fun exportMail(id: String, password: String): ByteArray
    suspend fun sendMail(to: String, subject: String, text: String, replyToId: String = "")

    suspend fun files(includeTrash: Boolean): List<FileItem>
    suspend fun uploadFile(name: String, data: ByteArray)
    suspend fun downloadFile(host: String, id: String): ByteArray
    suspend fun setFileStarred(host: String, id: String, starred: Boolean)
    suspend fun setFileTrashed(host: String, id: String, trashed: Boolean)

    suspend fun boards(): List<SpaceSummary>
    suspend fun boardDirectory(domain: String, query: String, page: Long): List<SpaceSummary>
    suspend fun followBoard(address: String, subscribe: Boolean)
    suspend fun createBoard(name: String, title: String, description: String): SpaceSummary
    suspend fun boardTimeline(limit: Int): List<BoardPost>
    suspend fun boardPosts(address: String, sort: String, page: Long): List<BoardPost>
    suspend fun postComments(address: String, postId: String): List<BoardPost>
    suspend fun writePost(address: String, parentId: String, title: String, text: String)
    suspend fun voteItem(address: String, itemId: String, value: Int): BoardPost
    suspend fun exportPost(address: String, postId: String, password: String): ByteArray

    suspend fun bots(): List<BotSummary>
    suspend fun createBot(username: String, displayName: String, password: String = ""): CreatedBot
    suspend fun deleteBot(address: String)

    suspend fun setDiscoverable(discoverable: Boolean)
    suspend fun disconnect()
    suspend fun signOut()
}

enum class QuestionKind { Password, NewPassword, Code }

/** What a server asks before it lets a session in; [refused] when the last answer was wrong. */
data class ServerQuestion(val kind: QuestionKind, val refused: Boolean = false)

/** The user's answer, or null when they cancel. */
typealias AnswerQuestion = suspend (ServerQuestion) -> String?

interface SocialBackend {
    suspend fun signIn(
        key: ByteArray,
        password: String,
        directory: String,
        dnsMocks: String = "",
        answer: AnswerQuestion = { null },
    ): SocialAccount

    /** Makes the account's key, unprotected; [sealKey] protects it for saving. */
    suspend fun prepareRegistration(
        address: String,
        directory: String,
        dnsMocks: String = "",
    ): RegistrationResult

    suspend fun completeRegistration(
        key: ByteArray,
        recovery: String,
        directory: String,
        dnsMocks: String = "",
        answer: AnswerQuestion = { null },
    ): SocialAccount

    /** The key sealed under a passphrase, or as it is when that is empty. */
    fun sealKey(key: ByteArray, password: String): ByteArray

    /** Reads the account address from an identity file without connecting, or null when unavailable. */
    fun peekIdentityAddress(key: ByteArray, password: String): String? = null

    suspend fun resumeSession(
        bytes: ByteArray,
        password: String,
        directory: String,
        dnsMocks: String = "",
    ): SocialAccount

    suspend fun probeHttps(
        address: String,
        directory: String,
        dnsMocks: String = "",
    ): Boolean

    fun inspectPortableFile(bytes: ByteArray, password: String): PortablePreview
}

expect fun defaultBackend(): SocialBackend
