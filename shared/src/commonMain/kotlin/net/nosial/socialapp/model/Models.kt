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
    val labels: List<String> = emptyList(),
    val threadId: String = "",
)

data class FileItem(
    val id: String,
    val host: String,
    val name: String,
    val size: Long,
    val contentType: String,
    val starred: Boolean,
    val trashed: Boolean,
    val folderId: String = "",
)

data class FolderItem(
    val id: String,
    val name: String,
    val parentId: String = "",
    val created: Long = 0L,
    val modified: Long = 0L,
)

data class TransferProgressItem(
    val id: String,
    val name: String,
    val upload: Boolean,
    val done: Long,
    val total: Long,
)

data class FileGrantItem(
    val grantee: String,
    val created: Long,
    val expires: Long,
)

data class FileReconciliationItem(
    val missingCount: Int,
    val unnamedCount: Int,
    val missingIds: List<String>,
    val unnamedIds: List<String>,
)

data class LocalCacheInfo(
    val bytes: Long,
    val limitBytes: Long,
    val files: Int,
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
    val to: List<String> = emptyList(),
    val cc: List<String> = emptyList(),
    val bcc: List<String> = emptyList(),
    val threadId: String = "",
    val readReceiptRequested: Boolean = false,
    val labels: List<String> = emptyList(),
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

data class ConnectionPrefs(
    val transport: String = "auto",
    val timeoutSecs: Int = 30,
    val proxyRemote: Boolean = false,
    val dnsServer: String = "",
)

data class ServerProbeInfo(
    val domain: String,
    val protocol: String,
    val hostTitle: String,
    val hostDescription: String,
    val transports: List<String>,
    val capabilities: List<String>,
    val registrationOpen: Boolean,
    val registrationInvitation: Boolean,
    val accountExists: Boolean,
    val firstContact: Boolean,
)

data class HostKeyChangeInfo(
    val domain: String,
    val pinnedCount: Int,
    val publishedCount: Int,
    val expired: Boolean,
)

data class ServerDetails(
    val domain: String,
    val protocol: String,
    val activeTransport: String,
    val connected: Boolean,
    val transports: List<String>,
    val capabilities: List<String>,
    val allowedMethodsCount: Int,
    val eraseAt: Long?,
    val sessionLifetimeSecs: Long,
    val hostKeyChanges: List<HostKeyChangeInfo>,
)

data class ServerDoc(
    val kind: String,
    val title: String,
    val contentType: String,
    val content: String,
    val updated: Long,
)

data class StorageUsage(
    val scope: String,
    val bytes: Long,
    val bytesLimit: Long,
    val items: Long,
    val itemsLimit: Long,
)

data class AccountDelta(
    val seq: Long,
    val kind: String,
    val stream: String,
    val cursor: Long,
    val reset: Boolean,
)

data class OutboxItem(
    val id: String,
    val domain: String,
    val method: String,
    val created: Long,
)

data class SyncStatus(
    val connected: Boolean,
    val historyUnlocked: Boolean,
    val lastSyncedMs: Long,
    val pendingOutbox: Int,
    val directGapDays: Int,
    val retainedMailCount: Int,
)

data class NotificationActionItem(
    val id: String,
    val label: String,
    val style: String,
    val kind: String,
    val command: String = "",
)

data class NotificationItem(
    val id: String,
    val messageId: String,
    val threadId: String,
    val sender: String,
    val category: String,
    val title: String,
    val text: String,
    val link: String = "",
    val targetChat: String = "",
    val participants: List<String> = emptyList(),
    val count: Long = 1L,
    val time: Long = 0L,
    val read: Boolean = false,
    val verified: Boolean = true,
    val isAlert: Boolean = false,
    val unsubscribable: Boolean = true,
    val answeredAction: String = "",
    val actions: List<NotificationActionItem> = emptyList(),
)

data class NotificationStackItem(
    val key: String,
    val sender: String,
    val threadId: String,
    val muted: Boolean,
    val unreadCount: Int,
    val latestTime: Long,
    val entries: List<NotificationItem>,
)

data class PendingLinkInspection(
    val code: String,
    val domain: String,
    val safetyCode: String,
    val identityFingerprint: String,
)

data class UndoableChangeItem(
    val seq: Long,
    val kind: String,
    val address: String,
    val time: Long,
)

data class RecoveryPreview(
    val address: String,
    val origin: String,
    val currentSeq: Long,
    val replacedAt: Long?,
    val undoable: List<UndoableChangeItem>,
    val activeSessions: List<DeviceInfo>,
)

data class AccountTransitionResult(
    val account: SocialAccount,
    val identityKey: ByteArray,
    val newAddress: String,
    val reconciledContacts: Int,
    val reconciledSessions: Int,
)

interface PendingLinkHandle {
    val code: String
    val safetyCode: String
    val createdAtMs: Long
    suspend fun pollAndConnect(answer: AnswerQuestion = { null }): SocialAccount?
    suspend fun cancel()
}

data class ContactList(val id: String, val name: String, val members: List<String>)
data class ContactInvite(val id: String, val link: String)
data class ContactRequestItem(val id: String, val from: String, val note: String, val time: Long)
data class ContactAccess(
    val fingerprint: String,
    val previousAddresses: List<String>,
    val issued: List<String>,
    val received: String,
    val gone: Boolean,
    val newFingerprint: String = "",
    val currentAddress: String = "",
    val keyChanged: Boolean = false,
    val replaced: Boolean = false,
    val deleted: Boolean = false,
    val compromisedSessions: Int = 0,
    val conflict: String = "",
)

data class ProfileValue(val field: String, val value: String, val visibility: String, val present: Boolean)

data class ConversationDraft(val text: String, val reply: String)
data class HistoryPage(val messages: List<ChatMessage>, val before: Long)

data class Letter(
    val id: String = "",
    val to: String = "",
    val cc: String = "",
    val bcc: String = "",
    val subject: String = "",
    val body: String = "",
    val requestReceipt: Boolean = false,
    val files: List<String> = emptyList(),
)
data class DeliveryOutcome(val recipient: String, val status: String, val reason: String)
data class MailReceiptItem(val recipient: String, val readAt: Long)
data class MailFolderItem(val id: String, val name: String, val parentId: String = "", val standard: Boolean = false)
data class MailLabelItem(val id: String, val name: String, val color: String = "")
data class MailRuleItem(
    val id: String = "",
    val name: String,
    val position: Int = 0,
    val enabled: Boolean = true,
    val matchAll: Boolean = true,
    val field: String = "subject",
    val value: String,
    val folderId: String = "",
    val labels: List<String> = emptyList(),
    val flags: List<String> = emptyList(),
    val stop: Boolean = false,
)
data class MailContactRuleItem(val address: String, val blockedCategories: List<String> = emptyList(), val folderId: String = "")
data class MailRouteItem(val category: String, val folderId: String)

data class SpaceMemberItem(val address: String, val role: String, val banned: Boolean = false, val muted: Boolean = false)
data class SpaceJoinRequestItem(val address: String, val note: String = "", val created: Long = 0L)
data class SpaceRoleInfo(
    val address: String,
    val isGroup: Boolean,
    val isPrivate: Boolean,
    val myRole: String,
    val canPost: Boolean,
    val canModerate: Boolean,
    val canBan: Boolean,
    val canPin: Boolean,
    val canSettings: Boolean,
    val canMembers: Boolean,
    val canPromote: Boolean,
    val joinMode: String = "open",
    val postingMode: String = "members",
    val topic: String = "",
    val rules: String = "",
    val cleanupMs: Long = 0L,
    val members: List<SpaceMemberItem> = emptyList(),
    val joinRequests: List<SpaceJoinRequestItem> = emptyList(),
)

data class KeyFileInspection(
    val kind: String,
    val address: String,
    val locked: Boolean,
    val isSession: Boolean,
    val fingerprint: String,
)
data class HistoryArchiveItem(val name: String, val fileName: String, val bytes: Long, val parts: Int)

interface CheckedBackup : AutoCloseable {
    val address: String
    fun sealedIdentity(): ByteArray?
    fun sessionBytes(): ByteArray
    suspend fun mergeInto(account: SocialAccount, password: String): Long
}

data class BackupManifestSummary(
    val directory: String,
    val sessionExported: Boolean,
    val archives: List<String>,
    val totalBytes: Long,
    val note: String,
)

data class IceServerItem(val urls: List<String>, val username: String, val credential: String, val expires: Long)
data class CallParticipantItem(val address: String, val muted: Boolean)
data class ActiveCallInfo(val scope: String, val callId: String, val started: Long, val participants: List<CallParticipantItem>)

data class BotCommandItem(val command: String, val description: String = "")
data class BotDetail(
    val address: String,
    val created: Long,
    val enabledFeatures: List<String>,
    val allowedFeatures: List<String>,
    val commands: List<BotCommandItem>,
    val keyFingerprints: List<String>,
    val rawKeys: List<String>,
)

data class AdminServerSummary(
    val domain: String,
    val version: String,
    val started: Long,
    val databaseLatencyMs: Long,
    val activeAccounts: Long,
    val capabilities: List<String>,
    val administrators: List<String>,
)
data class AdminAccountRow(val address: String, val accountId: String, val status: String, val flags: List<String>)
data class AdminReportRow(val subject: String, val reporters: Long, val reasons: List<String>)
data class AdminReportDetailRow(val reporter: String, val reason: String, val note: String)
data class AdminLogRow(val actor: String, val method: String, val target: String, val detail: String)
data class AdminBlockRow(val subject: String, val note: String, val actor: String, val created: Long)
data class AdminRoleRow(val address: String, val permissions: List<String>, val configured: Boolean)
data class AdminSpaceRow(val address: String, val privateSpace: Boolean, val owner: String, val listed: Boolean)
data class AdminInvitationRow(val id: String, val code: String, val creator: String)
data class AdminHostKeysInfo(val domain: String, val known: List<String>, val published: List<String>)

interface SocialAccount {
    // M11 Portable & history backups
    suspend fun listHistoryArchives(): List<HistoryArchiveItem> = emptyList()
    suspend fun exportHistoryArchive(name: String, targetDir: String, password: String = "", replace: Boolean = true): String =
        error("History export unavailable")
    suspend fun importHistoryArchive(name: String, sourceDir: String, password: String = ""): Int =
        error("History import unavailable")
    suspend fun exportFullBackup(targetDir: String, password: String = ""): BackupManifestSummary =
        error("Account backup unavailable")
    suspend fun writeBackupFile(path: String, password: String): BackupManifestSummary =
        error("Account backup unavailable")
    suspend fun writeDesktopBackup(path: String, key: ByteArray, keyPassword: String, password: String): BackupManifestSummary =
        error("SocialDesktop export unavailable")
    suspend fun importMailFile(bytes: ByteArray, password: String = ""): PortablePreview =
        error("Mail import unavailable")

    // M12 P2P calls signaling
    suspend fun p2pIceServers(): List<IceServerItem> = emptyList()
    suspend fun p2pRing(chatId: String, media: List<String> = listOf("audio")): String = error("Calls unavailable")
    suspend fun p2pAccept(chatId: String, callId: String, media: List<String> = listOf("audio")): Unit = error("Calls unavailable")
    suspend fun p2pSignalDirect(chatId: String, callId: String, kind: String, sdpOrCandidate: String = ""): Unit = error("Calls unavailable")
    suspend fun p2pJoinGroupCall(spaceAddress: String, callId: String = "", media: List<String> = listOf("audio")): String = error("Group calls unavailable")
    suspend fun p2pSignalGroup(spaceAddress: String, callId: String, kind: String): Unit = error("Group calls unavailable")
    suspend fun p2pGetCall(spaceAddress: String, callId: String): ActiveCallInfo? = null
    suspend fun p2pRecordCall(chatId: String, callId: String, outcome: String, durationSecs: Long = 0L, media: List<String> = listOf("audio")): Unit =
        error("Call history unavailable")
    fun p2pMediaCapability(): String = "This build cannot send or receive audio or video."

    // M13 Bots management
    suspend fun botDetail(address: String): BotDetail = error("Bot details unavailable")
    suspend fun botSetCommands(address: String, commands: List<BotCommandItem>): Unit = error("Bot commands unavailable")
    suspend fun botSetFeatures(address: String, features: List<String>): BotDetail = error("Bot features unavailable")
    suspend fun botSetRequirements(address: String, permissions: List<String>, scopes: List<String>): Unit = error("Bot requirements unavailable")
    suspend fun botIssueKey(address: String, password: String = ""): ByteArray = error("Bot key issuance unavailable")
    suspend fun botRevokeKey(address: String, rawKey: String): Boolean = error("Bot key revocation unavailable")
    suspend fun botPutPicture(bytes: ByteArray): Unit = error("Bot picture unavailable")
    suspend fun botPressButton(botAddress: String, action: String, messageId: String, chatId: String = "", space: String = ""): Unit =
        error("Bot interaction unavailable")

    // M14 Reports & server administration
    suspend fun reportChatMessage(chatId: String, messageId: String, reason: String, note: String = ""): Unit = error("Reporting unavailable")
    suspend fun reportMailMessage(mailId: String, reason: String, note: String = ""): Unit = error("Reporting unavailable")
    suspend fun reportBoardItem(boardAddress: String, itemId: String, reason: String, note: String = ""): Unit = error("Reporting unavailable")
    suspend fun reportLink(link: String, reason: String, note: String = ""): Unit = error("Reporting unavailable")
    suspend fun reportHost(domain: String, reason: String, note: String = ""): Unit = error("Reporting unavailable")
    suspend fun adminIsAvailable(): Boolean = false
    suspend fun adminServerSummary(): AdminServerSummary = error("Administration unavailable")
    suspend fun adminListAccounts(query: String = "", page: Int = 1): List<AdminAccountRow> = emptyList()
    suspend fun adminSetAccountStatus(address: String, active: Boolean, reason: String = ""): Boolean = error("Administration unavailable")
    suspend fun adminSetVerified(address: String, verified: Boolean, reason: String = ""): Boolean = error("Administration unavailable")
    suspend fun adminCloseSessions(address: String, reason: String = ""): Boolean = error("Administration unavailable")
    suspend fun adminResetFactors(address: String, password: Boolean, otp: Boolean, reason: String = ""): Boolean = error("Administration unavailable")
    suspend fun adminDeleteAccount(address: String, reason: String = ""): Boolean = error("Administration unavailable")
    suspend fun adminModerateProfile(address: String, field: String, deletePicture: Boolean = false, reason: String = ""): Boolean = error("Administration unavailable")
    suspend fun adminTransferBot(botAddress: String, newOwner: String, reason: String = ""): Boolean = error("Administration unavailable")
    suspend fun adminListSpaces(kind: String, privateSpaces: Boolean = false, query: String = "", page: Int = 1): List<AdminSpaceRow> = emptyList()
    suspend fun adminWithholdSpace(space: String, reason: String = ""): Boolean = error("Administration unavailable")
    suspend fun adminListReports(page: Int = 1): List<AdminReportRow> = emptyList()
    suspend fun adminGetReportEntries(subject: String): List<AdminReportDetailRow> = emptyList()
    suspend fun adminDeleteReports(subject: String, reason: String = ""): Boolean = error("Administration unavailable")
    suspend fun adminListLog(page: Int = 1): List<AdminLogRow> = emptyList()
    suspend fun adminListBlocks(page: Int = 1): List<AdminBlockRow> = emptyList()
    suspend fun adminBlock(subject: String, note: String = "", reason: String = ""): Boolean = error("Administration unavailable")
    suspend fun adminUnblock(subject: String, reason: String = ""): Boolean = error("Administration unavailable")
    suspend fun adminListAdministrators(): List<AdminRoleRow> = emptyList()
    suspend fun adminPromote(address: String, permissions: List<String>, reason: String = ""): Boolean = error("Administration unavailable")
    suspend fun adminDemote(address: String, reason: String = ""): Boolean = error("Administration unavailable")
    suspend fun adminSetRegistration(open: Boolean?, invitations: String?): Boolean = error("Administration unavailable")
    suspend fun adminListInvitations(page: Int = 1): List<AdminInvitationRow> = emptyList()
    suspend fun adminDeleteInvitation(id: String): Boolean = error("Administration unavailable")
    suspend fun adminHostKeys(domain: String): AdminHostKeysInfo = error("Administration unavailable")
    suspend fun adminAcceptHostKeys(domain: String): Boolean = error("Administration unavailable")
    suspend fun adminAnnounce(title: String, text: String): Boolean = error("Administration unavailable")
    suspend fun createGroupWithOptions(domain: String, slug: String, title: String, description: String, privateSpace: Boolean): Conversation =
        if (!privateSpace && domain.isBlank()) createGroup(slug, title, description) else error("Private/cross-server group creation unavailable")
    suspend fun deleteGroup(address: String): Unit = error("Group deletion unavailable")
    suspend fun groupRoleInfo(address: String): SpaceRoleInfo = error("Group roles unavailable")
    suspend fun inviteToGroup(address: String, peer: String, role: String = "member"): Unit = error("Invitations unavailable")
    suspend fun requestJoinGroup(address: String, note: String = ""): Unit = error("Join requests unavailable")
    suspend fun answerGroupJoinRequest(address: String, peer: String, approve: Boolean): Unit = error("Join requests unavailable")
    suspend fun setGroupMemberRole(address: String, peer: String, role: String): Unit = error("Role management unavailable")
    suspend fun moderateGroupMember(address: String, peer: String, action: String): Unit = error("Moderation unavailable")
    suspend fun moderateGroupMessage(address: String, messageId: String, action: String): Unit = error("Moderation unavailable")
    suspend fun setGroupProperty(address: String, name: String, value: String): Unit = error("Group settings unavailable")
    suspend fun setGroupPicture(address: String, bytes: ByteArray?): Unit = error("Group picture unavailable")
    suspend fun createBoardWithOptions(domain: String, slug: String, title: String, description: String, privateSpace: Boolean): SpaceSummary =
        if (!privateSpace && domain.isBlank()) createBoard(slug, title, description) else error("Private/cross-server board creation unavailable")
    suspend fun deleteBoard(address: String): Unit = error("Board deletion unavailable")
    suspend fun boardRoleInfo(address: String): SpaceRoleInfo = error("Board roles unavailable")
    suspend fun inviteToBoard(address: String, peer: String, role: String = "member"): Unit = error("Board invitations unavailable")
    suspend fun requestJoinBoard(address: String, member: String, note: String = ""): Unit = error("Board join requests unavailable")
    suspend fun setBoardMemberRole(address: String, peer: String, role: String): Unit = error("Board roles unavailable")
    suspend fun moderateBoardMember(address: String, peer: String, action: String): Unit = error("Board moderation unavailable")
    suspend fun moderateBoardItem(address: String, itemId: String, action: String): Unit = error("Board moderation unavailable")
    suspend fun editBoardItem(address: String, itemId: String, title: String, text: String): Unit = error("Board editing unavailable")
    suspend fun deleteBoardItem(address: String, itemId: String): Unit = error("Board deletion unavailable")
    suspend fun setBoardProperty(address: String, name: String, value: String): Unit = error("Board settings unavailable")
    suspend fun setBoardPicture(address: String, bytes: ByteArray?): Unit = error("Board picture unavailable")
    suspend fun letterDrafts(): List<Letter> = emptyList()
    suspend fun saveLetter(letter: Letter): String = error("Drafts unavailable")
    suspend fun deleteLetter(id: String): Unit = error("Drafts unavailable")
    suspend fun sendLetter(letter: Letter, replyAllTo: String = "", forwardOf: String = ""): List<DeliveryOutcome> {
        require(replyAllTo.isEmpty() && forwardOf.isEmpty() && letter.cc.isBlank() && letter.bcc.isBlank() && letter.files.isEmpty() && !letter.requestReceipt)
        sendMail(letter.to, letter.subject, letter.body)
        return emptyList()
    }
    suspend fun mailDeliveryStatus(id: String): List<DeliveryOutcome> = emptyList()
    suspend fun mailReadReceipts(id: String): List<MailReceiptItem> = emptyList()
    suspend fun sendMailReadReceipt(id: String): Boolean = false
    suspend fun mailThread(id: String): List<MailSummary> = emptyList()
    suspend fun setMailThreadMuted(id: String, muted: Boolean): Unit = error("Thread mute unavailable")
    suspend fun isMailThreadMuted(id: String): Boolean = false
    suspend fun deleteMailPermanently(ids: List<String>): Unit = error("Permanent delete unavailable")
    suspend fun mailFolders(): List<MailFolderItem> = emptyList()
    suspend fun createMailFolder(name: String, parentId: String = ""): MailFolderItem = error("Mail folders unavailable")
    suspend fun renameMailFolder(id: String, name: String, parentId: String = ""): MailFolderItem = error("Mail folders unavailable")
    suspend fun deleteMailFolder(id: String): Unit = error("Mail folders unavailable")
    suspend fun mailLabels(): List<MailLabelItem> = emptyList()
    suspend fun saveMailLabel(id: String, name: String, color: String): MailLabelItem = error("Mail labels unavailable")
    suspend fun deleteMailLabel(id: String): Unit = error("Mail labels unavailable")
    suspend fun setMailLabel(mailId: String, labelId: String, applied: Boolean): Unit = error("Mail labels unavailable")
    suspend fun mailRules(): List<MailRuleItem> = emptyList()
    suspend fun saveMailRule(rule: MailRuleItem): MailRuleItem = error("Mail rules unavailable")
    suspend fun deleteMailRule(id: String): Unit = error("Mail rules unavailable")
    suspend fun mailContactRules(): List<MailContactRuleItem> = emptyList()
    suspend fun setMailContactRule(address: String, blockedCategories: List<String>, folderId: String): Unit = error("Contact rules unavailable")
    suspend fun mailRouting(): List<MailRouteItem> = emptyList()
    suspend fun setMailRoute(category: String, folderId: String): Unit = error("Mail routing unavailable")
    suspend fun shareMailFiles(recipients: String, fileIds: List<String>, note: String = ""): List<DeliveryOutcome> = error("Sharing unavailable")
    suspend fun pinnedChats(): List<String> = emptyList()
    suspend fun pinConversation(id: String, pinned: Boolean): Unit = error("Pinning unavailable")
    suspend fun chatDraft(id: String): ConversationDraft? = null
    suspend fun saveChatDraft(id: String, text: String, reply: String) {}
    suspend fun closeDirectChat(id: String): Unit = error("Closing unavailable")
    suspend fun sendReadReceipt(id: String, message: String): Unit = error("Receipt unavailable")
    suspend fun sendTyping(id: String) {}
    suspend fun chatTypists(id: String): List<String> = emptyList()
    suspend fun forwardChatMessage(fromChat: String, messageId: String, toChat: String): Unit = error("Forwarding unavailable")
    suspend fun directChatsWithPeer(peer: String): List<Conversation> = emptyList()
    suspend fun directHistoryPage(id: String, beforeIndex: Long, limit: Int = 100): HistoryPage = HistoryPage(messages(id), 0)
    suspend fun sharedChatFiles(id: String): List<ChatAttachment> = messages(id).flatMap { it.attachments }
    suspend fun groupHistory(id: String, before: Long): HistoryPage = HistoryPage(messages(id), 0)
    suspend fun contactRequests(): List<ContactRequestItem> = emptyList()
    suspend fun answerContactRequest(id: String, accept: Boolean): Unit = error("Requests unavailable")
    suspend fun acceptContactKeyChange(address: String): Unit = error("Key review unavailable")
    suspend fun relationshipsProblem(): String = ""
    suspend fun profileValues(): List<ProfileValue> = error("Profile unavailable")
    suspend fun saveProfileValue(original: ProfileValue, value: String, audience: String): Unit = error("Profile unavailable")
    suspend fun deleteProfileValue(name: String): Unit = error("Profile unavailable")
    suspend fun profileImage(): ByteArray? = null
    suspend fun setProfileImage(bytes: ByteArray?): Unit = error("Pictures unavailable")
    suspend fun resolveSocialLink(text: String): String = error("Link lookup unavailable")
    suspend fun contactLists(): List<ContactList> = error("Contact lists unavailable")
    suspend fun saveContactList(list: ContactList): Unit = error("Contact lists unavailable")
    suspend fun deleteContactList(id: String): Unit = error("Contact lists unavailable")
    suspend fun contactInvites(): List<ContactInvite> = error("Contact links unavailable")
    suspend fun createContactInvite(): String = error("Contact links unavailable")
    suspend fun revokeContactInvite(id: String): Unit = error("Contact links unavailable")
    fun contactInviteAddress(link: String): String = error("Contact links unavailable")
    suspend fun openContactInvite(link: String): Unit = error("Contact links unavailable")
    suspend fun exportContactCard(address: String, password: String): ByteArray = error("Contact cards unavailable")
    suspend fun importContactCard(bytes: ByteArray, password: String): String = error("Contact cards unavailable")
    suspend fun contactAccess(address: String): ContactAccess = error("Contact verification unavailable")
    suspend fun revokeContactGrant(address: String): Unit = error("Contact grants unavailable")
    suspend fun waitUpdates(afterSeq: Long, timeoutMs: Int = 20_000): List<AccountDelta> = emptyList()
    suspend fun syncStatus(): SyncStatus = SyncStatus(
        connected = true,
        historyUnlocked = true,
        lastSyncedMs = 0L,
        pendingOutbox = 0,
        directGapDays = 0,
        retainedMailCount = 0,
    )
    fun pendingOutbox(): List<OutboxItem> = emptyList()
    suspend fun retryOutbox(): Int = 0
    suspend fun reconcileHistory(): Int = 0
    suspend fun serverDetails(): ServerDetails = ServerDetails(
        domain = profile().domain,
        protocol = "1.0",
        activeTransport = "Tcp",
        connected = true,
        transports = listOf("tcp", "ws", "http"),
        capabilities = emptyList(),
        allowedMethodsCount = 0,
        eraseAt = null,
        sessionLifetimeSecs = 0L,
        hostKeyChanges = emptyList(),
    )
    suspend fun serverDocument(kind: String): ServerDoc = error("Server document unavailable")
    suspend fun acceptServerDocument(kind: String): Boolean = true
    suspend fun setPassword(password: String): Boolean = true
    suspend fun updatePassword(current: String, newPassword: String): Boolean = true
    suspend fun deletePassword(current: String): Boolean = true
    suspend fun enableOtp(password: String): String = error("OTP unavailable")
    suspend fun disableOtp(code: String, password: String): Boolean = true
    suspend fun sessionLifetime(): Long = 0L
    suspend fun setSessionLifetime(seconds: Long) {}
    suspend fun eraseStatus(): Long? = null
    suspend fun scheduleErase(password: String, code: String): Long = 0L
    suspend fun cancelErase(): Boolean = true
    suspend fun storageUsage(): List<StorageUsage> = emptyList()
    suspend fun acceptHostKeyChange(domain: String) {}
    fun setProxyRemote(enabled: Boolean) {}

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
    suspend fun sendVoiceMessage(id: String, wave: ByteArray, replyTo: String = ""): Unit =
        error("Voice messages are unavailable")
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
    suspend fun uploadFilePath(
        path: String,
        name: String,
        contentType: String = "",
        folderId: String = "",
        transferId: String = "",
    ): FileItem = error("Streaming upload unavailable")
    suspend fun resumeFileUpload(
        host: String,
        id: String,
        path: String,
        transferId: String = "",
    ): FileItem = error("Upload resume unavailable")
    suspend fun downloadFileToPath(
        host: String,
        id: String,
        targetPath: String,
        transferId: String = "",
    ) {
        error("Streaming download unavailable")
    }
    fun activeTransfers(): List<TransferProgressItem> = emptyList()
    fun cancelTransfer(transferId: String = ""): Boolean = false
    suspend fun listFolders(): List<FolderItem> = emptyList()
    suspend fun createFolder(name: String, parentId: String = ""): FolderItem = error("Folders unavailable")
    suspend fun updateFolder(id: String, name: String, parentId: String = ""): FolderItem = error("Folders unavailable")
    suspend fun deleteFolder(id: String) {}
    suspend fun moveFile(host: String, id: String, newName: String, folderId: String): FileItem = error("Move unavailable")
    suspend fun removeFileEntry(host: String, id: String, deleteHostedData: Boolean) {}
    suspend fun emptyTrash(): Int = 0
    suspend fun listFileGrants(id: String): List<FileGrantItem> = emptyList()
    suspend fun grantFileAccess(id: String, grantees: List<String>): Boolean = true
    suspend fun revokeFileAccess(id: String, grantees: List<String>): Boolean = true
    suspend fun requestFileCopy(host: String, id: String) {}
    suspend fun rehostFile(host: String, id: String, sourcePath: String) {}
    fun enableLocalKeeper(directory: String) {}
    fun disableLocalKeeper() {}
    fun isLocalKeeper(): Boolean = false
    suspend fun updateLocalCopies(): Int = 0
    suspend fun reconcileFiles(): FileReconciliationItem = FileReconciliationItem(0, 0, emptyList(), emptyList())
    suspend fun cleanupUnnamedFiles(ids: List<String>): Int = 0
    fun localCacheInfo(cacheDir: String, limitBytes: Long = 256L * 1024 * 1024): LocalCacheInfo =
        LocalCacheInfo(0L, limitBytes, 0)
    fun clearLocalCache(cacheDir: String) {}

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

    suspend fun syncNotifications(): List<NotificationStackItem> = emptyList()
    suspend fun listNotificationStacks(): List<NotificationStackItem> = emptyList()
    suspend fun unreadNotifications(): Int = 0
    suspend fun setNotificationsRead(ids: List<String>, read: Boolean) {}
    suspend fun deleteNotifications(ids: List<String>) {}
    suspend fun setNotificationMuted(id: String, muted: Boolean) {}
    suspend fun listAlerts(sync: Boolean = false): List<NotificationItem> = emptyList()
    suspend fun dismissAlerts(ids: List<String>) {}
    suspend fun markChatRead(chatId: String) {}
    suspend fun setChatMuted(chatId: String, muted: Boolean) {}
    suspend fun isChatMuted(chatId: String): Boolean = false
    suspend fun actOnNotification(id: String, actionId: String) {}
    suspend fun setPushEndpoint(endpoint: String?): Boolean = true

    suspend fun inspectLinkCode(code: String): PendingLinkInspection = error("Device linking unavailable")
    suspend fun approveLinkCode(code: String, key: ByteArray, password: String) {
        error("Device linking unavailable")
    }
    fun cancelLinkInspection(code: String) {}
    suspend fun exportIdentityFile(key: ByteArray, password: String, exportPassword: String): ByteArray =
        error("Identity export unavailable")
    suspend fun replaceRecoveryCodeWithKey(key: ByteArray, password: String): String =
        error("Recovery key replacement unavailable")
    suspend fun replaceRecoveryCodeWithOld(oldCode: String): String =
        error("Recovery key replacement unavailable")
    suspend fun previewRecovery(code: String): RecoveryPreview = error("Recovery preview unavailable")
    suspend fun recoverSameServer(
        code: String,
        key: ByteArray,
        password: String,
        sealPassword: String,
        overrideFrom: Long?,
        revokeFingerprints: List<String>,
        directory: String,
        answer: AnswerQuestion = { null },
    ): AccountTransitionResult = error("Recovery unavailable")
    suspend fun recoverToNewServer(
        code: String,
        key: ByteArray,
        password: String,
        sealPassword: String,
        newAddress: String,
        overrideFrom: Long?,
        revokeFingerprints: List<String>,
        directory: String,
        answer: AnswerQuestion = { null },
    ): AccountTransitionResult = error("Recovery unavailable")
    suspend fun moveAccount(
        key: ByteArray,
        password: String,
        sealPassword: String,
        newAddress: String,
        directory: String,
        answer: AnswerQuestion = { null },
    ): AccountTransitionResult = error("Account move unavailable")
    suspend fun rotateAccountKey(
        key: ByteArray,
        password: String,
        sealPassword: String,
        newAccountPassword: String = "",
    ): ByteArray = error("Key rotation unavailable")
    suspend fun rotateRootSecret(): Long = 0L

    suspend fun disconnect()
    suspend fun signOut()
}

enum class QuestionKind { Password, NewPassword, Code, Invitation, Document, ProfileField, Text }

/** What a server asks before it lets a session in; [refused] when the last answer was wrong. */
data class ServerQuestion(
    val kind: QuestionKind,
    val refused: Boolean = false,
    val optional: Boolean = false,
    val label: String = "",
    val detail: String = "",
)

/** The user's answer, or null when they cancel or skip an optional challenge. */
typealias AnswerQuestion = suspend (ServerQuestion) -> String?

interface SocialBackend {
    suspend fun probeServer(
        address: String,
        directory: String,
        dnsMocks: String = "",
        prefs: ConnectionPrefs = ConnectionPrefs(),
    ): ServerProbeInfo = ServerProbeInfo(
        domain = address.substringAfter('@', address),
        protocol = "1.0",
        hostTitle = "",
        hostDescription = "",
        transports = listOf("tcp", "ws", "http"),
        capabilities = emptyList(),
        registrationOpen = true,
        registrationInvitation = false,
        accountExists = false,
        firstContact = false,
    )

    suspend fun signIn(
        key: ByteArray,
        password: String,
        directory: String,
        dnsMocks: String = "",
        answer: AnswerQuestion = { null },
        prefs: ConnectionPrefs = ConnectionPrefs(),
    ): SocialAccount

    /** Makes the account's key, unprotected; [sealKey] protects it for saving. */
    suspend fun prepareRegistration(
        address: String,
        directory: String,
        dnsMocks: String = "",
        prefs: ConnectionPrefs = ConnectionPrefs(),
    ): RegistrationResult

    suspend fun completeRegistration(
        key: ByteArray,
        recovery: String,
        directory: String,
        dnsMocks: String = "",
        answer: AnswerQuestion = { null },
        prefs: ConnectionPrefs = ConnectionPrefs(),
    ): SocialAccount

    /** The key sealed under a passphrase, or as it is when that is empty. */
    fun sealKey(key: ByteArray, password: String): ByteArray

    /** Reads the account address from an identity file without connecting, or null when unavailable. */
    fun peekIdentityAddress(key: ByteArray, password: String): String? = null

    /** Inspects any Socialbox .sbkey file (account, bot, host, or saved session). */
    fun inspectKeyFile(bytes: ByteArray, password: String = ""): KeyFileInspection =
        error("Key inspection unavailable")

    fun openBackupFile(path: String, stagingDir: String, password: String): CheckedBackup =
        error("Backup restore unavailable")

    suspend fun resumeSession(
        bytes: ByteArray,
        password: String,
        directory: String,
        dnsMocks: String = "",
        prefs: ConnectionPrefs = ConnectionPrefs(),
    ): SocialAccount

    suspend fun openOfflineSession(
        bytes: ByteArray,
        password: String,
        directory: String,
        dnsMocks: String = "",
        prefs: ConnectionPrefs = ConnectionPrefs(),
    ): SocialAccount = resumeSession(bytes, password, directory, dnsMocks, prefs)

    suspend fun openKeptHistory(
        key: ByteArray,
        password: String,
        directory: String,
        dnsMocks: String = "",
        prefs: ConnectionPrefs = ConnectionPrefs(),
    ): SocialAccount = error("Offline history is unavailable")

    suspend fun startDeviceLink(
        domain: String,
        directory: String,
        dnsMocks: String = "",
        prefs: ConnectionPrefs = ConnectionPrefs(),
    ): PendingLinkHandle = error("Device linking unavailable")

    suspend fun probeHttps(
        address: String,
        directory: String,
        dnsMocks: String = "",
    ): Boolean

    fun inspectPortableFile(bytes: ByteArray, password: String): PortablePreview
}

expect fun defaultBackend(): SocialBackend
