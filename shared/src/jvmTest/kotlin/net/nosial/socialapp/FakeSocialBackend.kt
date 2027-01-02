package net.nosial.socialapp

import kotlinx.coroutines.delay
import net.nosial.socialapp.model.AccountDelta
import net.nosial.socialapp.model.AccountProfile
import net.nosial.socialapp.model.AccountTransitionResult
import net.nosial.socialapp.model.AnswerQuestion
import net.nosial.socialapp.model.BackupApi
import net.nosial.socialapp.model.BoardApi
import net.nosial.socialapp.model.BoardPost
import net.nosial.socialapp.model.BotApi
import net.nosial.socialapp.model.BotSummary
import net.nosial.socialapp.model.ChatApi
import net.nosial.socialapp.model.ChatAttachment
import net.nosial.socialapp.model.ChatExport
import net.nosial.socialapp.model.ChatMessage
import net.nosial.socialapp.model.ConnectionPrefs
import net.nosial.socialapp.model.ContactApi
import net.nosial.socialapp.model.ContactItem
import net.nosial.socialapp.model.Conversation
import net.nosial.socialapp.model.CreatedBot
import net.nosial.socialapp.model.DeviceInfo
import net.nosial.socialapp.model.DriveApi
import net.nosial.socialapp.model.FileGrantItem
import net.nosial.socialapp.model.FileItem
import net.nosial.socialapp.model.FileReconciliationItem
import net.nosial.socialapp.model.FolderItem
import net.nosial.socialapp.model.HostKeyChangeInfo
import net.nosial.socialapp.model.MailApi
import net.nosial.socialapp.model.MailDetail
import net.nosial.socialapp.model.MailSummary
import net.nosial.socialapp.model.MarkupNode
import net.nosial.socialapp.model.NotificationApi
import net.nosial.socialapp.model.NotificationItem
import net.nosial.socialapp.model.NotificationStackItem
import net.nosial.socialapp.model.PendingLinkHandle
import net.nosial.socialapp.model.PendingLinkInspection
import net.nosial.socialapp.model.PortablePreview
import net.nosial.socialapp.model.ProfileApi
import net.nosial.socialapp.model.RecoveryApi
import net.nosial.socialapp.model.RecoveryPreview
import net.nosial.socialapp.model.RegistrationResult
import net.nosial.socialapp.model.SecurityApi
import net.nosial.socialapp.model.ServerDetails
import net.nosial.socialapp.model.ServerProbeInfo
import net.nosial.socialapp.model.ServerQuestion
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.model.SocialBackend
import net.nosial.socialapp.model.SpaceApi
import net.nosial.socialapp.model.SpaceDetails
import net.nosial.socialapp.model.SpaceSummary
import net.nosial.socialapp.model.SyncStatus
import net.nosial.socialapp.model.TrafficPart
import net.nosial.socialapp.model.UndoableChangeItem
import net.nosial.socialapp.platform.DeviceKeychain

internal class FakeKeychain(private val available: Boolean = true) : DeviceKeychain {
    var key: String? = null

    override fun key(create: Boolean): String? {
        check(available) { "no keychain" }
        if (key == null && create) key = "key-from-the-system-keychain"
        return key
    }
}

internal class FakeBackend(
    private val resumedAccount: SocialAccount = FakeAccount(initialSessionId = "sess-resumed"),
    private val question: ServerQuestion? = null,
    private val onResumeAccount: ((String) -> SocialAccount)? = null,
    private val onSignInAccount: (() -> SocialAccount)? = null,
    private val probeResult: ServerProbeInfo? = null,
) : SocialBackend {
    val answers = mutableListOf<String?>()

    override suspend fun probeServer(
        address: String,
        directory: String,
        dnsMocks: String,
        prefs: ConnectionPrefs,
    ): ServerProbeInfo = probeResult ?: super.probeServer(address, directory, dnsMocks, prefs)

    override suspend fun signIn(
        key: ByteArray,
        password: String,
        directory: String,
        dnsMocks: String,
        answer: AnswerQuestion,
        prefs: ConnectionPrefs,
    ): SocialAccount = onSignInAccount?.invoke() ?: FakeAccount()

    override suspend fun prepareRegistration(
        address: String,
        directory: String,
        dnsMocks: String,
        prefs: ConnectionPrefs,
    ): RegistrationResult = RegistrationResult(ByteArray(4), "REC-1234")

    override suspend fun completeRegistration(
        key: ByteArray,
        recovery: String,
        directory: String,
        dnsMocks: String,
        answer: AnswerQuestion,
        prefs: ConnectionPrefs,
    ): SocialAccount {
        question?.let { asked ->
            answers += answer(asked)
            if (!asked.optional && answers.last() == null) error("not answered")
        }
        return FakeAccount()
    }

    override fun sealKey(key: ByteArray, password: String): ByteArray = key

    override suspend fun resumeSession(
        bytes: ByteArray,
        password: String,
        directory: String,
        dnsMocks: String,
        prefs: ConnectionPrefs,
    ): SocialAccount = onResumeAccount?.invoke(directory) ?: resumedAccount

    override suspend fun probeHttps(address: String, directory: String, dnsMocks: String): Boolean = true

    var startDeviceLinkCalls = 0
    var fakeLinkHandle: PendingLinkHandle? = null

    override suspend fun startDeviceLink(
        domain: String,
        directory: String,
        dnsMocks: String,
        prefs: ConnectionPrefs,
    ): PendingLinkHandle {
        startDeviceLinkCalls++
        return fakeLinkHandle ?: error("No fake link configured")
    }

    override fun inspectPortableFile(bytes: ByteArray, password: String): PortablePreview =
        PortablePreview("chat", true, "Offline signatures valid", "Test", "1 message", "Hello")
}

internal class FakeAccount(
    private val failSend: Boolean = false,
    private val failSignOut: Boolean = false,
    initialSessionId: String = "sess-initial",
    initialGeneration: Long = 1L,
    private val onMessages: (suspend (String) -> List<ChatMessage>)? = null,
    private val botKeyBytes: ByteArray = "bot-secret-key".encodeToByteArray(),
    private val accountAddress: String = "ashwin@nosial.net",
) : SocialAccount {
    var disconnectCalls = 0
    var signOutCalls = 0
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

    var devicesList: MutableList<DeviceInfo> = mutableListOf(
        DeviceInfo("111122223333", 0, true),
        DeviceInfo("444455556666", 0, false),
    )
    var failDevicesOnce = false
    var failRevokeOnce = false
    var lastRevokedCompromised: Boolean? = null
    var acceptedHostKeyDomain: String? = null
    var lastProxyRemote: Boolean? = null
    var otpEnabledCount = 0
    var scheduledEraseAt: Long? = null
    var pendingHostKeyChanges: MutableList<HostKeyChangeInfo> = mutableListOf()
    var notificationStacks: MutableList<NotificationStackItem> = mutableListOf()
    var activeAlerts: MutableList<NotificationItem> = mutableListOf()
    val actedActions: MutableList<Pair<String, String>> = mutableListOf()
    val mutedChats: MutableSet<String> = mutableSetOf()
    val readChats: MutableList<String> = mutableListOf()
    val registeredPushEndpoints: MutableList<String?> = mutableListOf()
    var inspectedLinkCodes: MutableList<String> = mutableListOf()
    var approvedLinkCodes: MutableList<String> = mutableListOf()
    var cancelledLinkCodes: MutableList<String> = mutableListOf()
    var replacedRecoveryCalls = 0
    var recoveredSameServerCalls = 0
    var movedToAddress: String? = null
    var rotatedRootSecretCalls = 0
    var fakeTransitionTarget: SocialAccount? = null
    val driveFolders: MutableList<FolderItem> = mutableListOf()
    val driveFiles: MutableList<FileItem> = mutableListOf()
    val fileGrants: MutableMap<String, MutableList<FileGrantItem>> = mutableMapOf()
    val removedEntryOnly: MutableList<String> = mutableListOf()
    val removedWithData: MutableList<String> = mutableListOf()
    var emptiedTrashCalls = 0
    var revocations = 0
    var retryOutboxCalls = 0
    var reconcileHistoryCalls = 0
    var fakeSyncStatus = SyncStatus(
        connected = true,
        historyUnlocked = true,
        lastSyncedMs = 0L,
        pendingOutbox = 0,
        directGapDays = 0,
        retainedMailCount = 0,
    )
    var pendingDeltas: MutableList<AccountDelta> = mutableListOf()
    var refreshChatsCalls = 0

    override val profile: ProfileApi = object : ProfileApi {
        override fun summary(): AccountProfile = AccountProfile(
            address = accountAddress,
            domain = accountAddress.substringAfter('@', "nosial.net"),
            totalSent = 4096,
            totalReceived = 8192,
            parts = listOf(TrafficPart(accountAddress.substringAfter('@', "nosial.net"), "Quic", 4096, 8192)),
        )
    }

    override val chats: ChatApi = object : ChatApi {
        override suspend fun refresh(): List<Conversation> {
            refreshChatsCalls++
            return chatsList
        }

        override suspend fun start(address: String): Conversation = chatsList.first()

        override suspend fun messages(id: String): List<ChatMessage> = onMessages?.invoke(id) ?: chatMessages

        override suspend fun sendText(id: String, text: String, replyTo: String) {
            if (failSend) error("Network unreachable")
        }

        override suspend fun export(id: String, password: String): ChatExport = ChatExport(ByteArray(4), 1, 1L, 1L)

        override suspend fun joinGroup(address: String): Conversation = chatsList.first()

        override suspend fun createGroup(name: String, title: String, description: String): Conversation =
            chatsList.first()

        override suspend fun groupDetails(address: String): SpaceDetails = SpaceDetails(
            "#lounge@nosial.net",
            "Lounge Chat",
            "Public",
            "netkas@nosial.net",
            2,
            listOf("netkas@nosial.net"),
        )
    }

    override val spaces: SpaceApi = object : SpaceApi {
        override suspend fun createGroupWithOptions(
            domain: String,
            slug: String,
            title: String,
            description: String,
            privateSpace: Boolean,
        ): Conversation = if (!privateSpace && domain.isBlank()) {
            chats.createGroup(slug, title, description)
        } else {
            super.createGroupWithOptions(domain, slug, title, description, privateSpace)
        }

        override suspend fun createBoardWithOptions(
            domain: String,
            slug: String,
            title: String,
            description: String,
            privateSpace: Boolean,
        ): SpaceSummary = if (!privateSpace && domain.isBlank()) {
            boards.create(slug, title, description)
        } else {
            super.createBoardWithOptions(domain, slug, title, description, privateSpace)
        }
    }

    override val mail: MailApi = object : MailApi {
        override suspend fun mailbox(folder: String): List<MailSummary> = listOf(
            MailSummary(
                "mail1",
                "Welcome",
                "netkas@nosial.net",
                "Hello there",
                1_798_500_000_000L,
                true,
                false,
                "Mail",
                0,
            ),
        )

        override suspend fun open(id: String): MailDetail = MailDetail(
            "mail1",
            "mail",
            "Welcome",
            "netkas@nosial.net",
            "Hello there",
            emptyList(),
            1_798_500_000_000L,
            true,
        )

        override suspend fun export(id: String, password: String): ByteArray = ByteArray(4)
    }

    override val boards: BoardApi = object : BoardApi {
        override suspend fun list(): List<SpaceSummary> = listOf(
            SpaceSummary("!technology@nosial.net", "technology", "Tech board", 3, false),
        )

        override suspend fun directory(domain: String, query: String, page: Long): List<SpaceSummary> = list()

        override suspend fun create(name: String, title: String, description: String): SpaceSummary = list().first()

        override suspend fun timeline(limit: Int): List<BoardPost> = listOf(
            BoardPost(
                "p1",
                "!technology@nosial.net",
                "ashwin@nosial.net",
                "Compose Multiplatform",
                "Works great",
                emptyList(),
                emptyList(),
                5,
                0,
                0,
                null,
                1_798_500_000_000L,
            ),
        )

        override suspend fun posts(address: String, sort: String, page: Long): List<BoardPost> = timeline(10)

        override suspend fun vote(address: String, itemId: String, value: Int): BoardPost = timeline(1).first()

        override suspend fun exportPost(address: String, postId: String, password: String): ByteArray = ByteArray(4)
    }

    override val contacts: ContactApi = object : ContactApi {
        override suspend fun list(): List<ContactItem> = listOf(
            ContactItem("netkas@nosial.net", "Netkas", "", "trusted", verified = true, blocked = false),
        )
    }

    override val drive: DriveApi = object : DriveApi {
        override suspend fun files(includeTrash: Boolean): List<FileItem> =
            if (includeTrash) driveFiles.filter { it.trashed } else driveFiles.filter { !it.trashed }

        override suspend fun folders(): List<FolderItem> = driveFolders.toList()

        override suspend fun createFolder(name: String, parentId: String): FolderItem {
            val f = FolderItem(id = "fld-${driveFolders.size + 1}", name = name, parentId = parentId)
            driveFolders += f
            return f
        }

        override suspend fun uploadPath(
            path: String,
            name: String,
            contentType: String,
            folderId: String,
            transferId: String,
        ): FileItem {
            val f = FileItem(
                id = "file-${driveFiles.size + 1}",
                host = "coffee.com",
                name = name,
                size = 1024L,
                contentType = contentType.ifBlank { "application/octet-stream" },
                starred = false,
                trashed = false,
                folderId = folderId,
            )
            driveFiles += f
            return f
        }

        override suspend fun moveFile(host: String, id: String, newName: String, folderId: String): FileItem {
            val idx = driveFiles.indexOfFirst { it.id == id }
            val updated = driveFiles[idx].copy(name = newName, folderId = folderId)
            driveFiles[idx] = updated
            return updated
        }

        override suspend fun removeEntry(host: String, id: String, deleteHostedData: Boolean) {
            if (deleteHostedData) removedWithData += id else removedEntryOnly += id
            driveFiles.removeAll { it.id == id }
        }

        override suspend fun emptyTrash(): Int {
            emptiedTrashCalls++
            val n = driveFiles.count { it.trashed }
            driveFiles.removeAll { it.trashed }
            return n
        }

        override suspend fun grants(id: String): List<FileGrantItem> = fileGrants[id]?.toList().orEmpty()

        override suspend fun grantAccess(id: String, grantees: List<String>): Boolean {
            val list = fileGrants.getOrPut(id) { mutableListOf() }
            grantees.forEach { g -> if (list.none { it.grantee == g }) list += FileGrantItem(g, 1L, 0L) }
            return true
        }

        override suspend fun revokeAccess(id: String, grantees: List<String>): Boolean {
            fileGrants[id]?.removeAll { it.grantee in grantees }
            return true
        }

        override suspend fun reconcile(): FileReconciliationItem =
            FileReconciliationItem(0, 1, emptyList(), listOf("orphan-1"))

        override suspend fun cleanupUnnamed(ids: List<String>): Int = ids.size
    }

    override val notifications: NotificationApi = object : NotificationApi {
        override suspend fun sync(): List<NotificationStackItem> = notificationStacks.toList()

        override suspend fun stacks(): List<NotificationStackItem> = notificationStacks.toList()

        override suspend fun unreadCount(): Int = notificationStacks.sumOf { it.unreadCount } + activeAlerts.size

        override suspend fun setRead(ids: List<String>, read: Boolean) {
            notificationStacks = notificationStacks.map { st ->
                val updated = st.entries.map { if (it.id in ids) it.copy(read = read) else it }
                st.copy(entries = updated, unreadCount = updated.count { !it.read })
            }.toMutableList()
        }

        override suspend fun delete(ids: List<String>) {
            notificationStacks = notificationStacks.mapNotNull { st ->
                val rem = st.entries.filterNot { it.id in ids }
                if (rem.isEmpty()) null else st.copy(entries = rem, unreadCount = rem.count { !it.read })
            }.toMutableList()
        }

        override suspend fun setMuted(id: String, muted: Boolean) {
            notificationStacks = notificationStacks.map { st ->
                if (st.entries.any { it.id == id }) st.copy(muted = muted) else st
            }.toMutableList()
        }

        override suspend fun alerts(sync: Boolean): List<NotificationItem> = activeAlerts.toList()

        override suspend fun dismissAlerts(ids: List<String>) {
            if (ids.isEmpty()) activeAlerts.clear() else activeAlerts.removeAll { it.id in ids }
        }

        override suspend fun markChatRead(chatId: String) {
            readChats += chatId
            activeAlerts.removeAll { it.targetChat == chatId }
        }

        override suspend fun setChatMuted(chatId: String, muted: Boolean) {
            if (muted) mutedChats += chatId else mutedChats -= chatId
        }

        override suspend fun isChatMuted(chatId: String): Boolean = chatId in mutedChats

        override suspend fun act(id: String, actionId: String) {
            actedActions += id to actionId
            notificationStacks = notificationStacks.map { st ->
                val updated = st.entries.map {
                    if (it.id == id) it.copy(answeredAction = actionId, read = true) else it
                }
                st.copy(entries = updated, unreadCount = updated.count { !it.read })
            }.toMutableList()
        }

        override suspend fun setPushEndpoint(endpoint: String?): Boolean {
            registeredPushEndpoints += endpoint
            return true
        }
    }

    override val security: SecurityApi = object : SecurityApi {
        override suspend fun serverDetails(): ServerDetails = ServerDetails(
            domain = accountAddress.substringAfter('@', "nosial.net"),
            protocol = "1.0",
            activeTransport = "Tcp",
            connected = true,
            transports = listOf("tcp", "ws", "http"),
            capabilities = listOf("chats", "inbox", "boards"),
            allowedMethodsCount = 42,
            eraseAt = scheduledEraseAt,
            sessionLifetimeSecs = 2_592_000L,
            hostKeyChanges = pendingHostKeyChanges.toList(),
        )

        override suspend fun acceptHostKeyChange(domain: String) {
            acceptedHostKeyDomain = domain
            pendingHostKeyChanges.removeAll { it.domain == domain }
        }

        override fun setProxyRemote(enabled: Boolean) {
            lastProxyRemote = enabled
        }

        override suspend fun enableOtp(password: String): String {
            otpEnabledCount++
            return "JBSWY3DPEHPK3PXP"
        }

        override suspend fun scheduleErase(password: String, code: String): Long {
            scheduledEraseAt = 1_800_000_000_000L
            return scheduledEraseAt!!
        }

        override suspend fun cancelErase(): Boolean {
            scheduledEraseAt = null
            return true
        }

        override suspend fun devices(): List<DeviceInfo> {
            if (failDevicesOnce) {
                failDevicesOnce = false
                error("Unable to fetch devices")
            }
            return devicesList.toList()
        }

        override suspend fun revokeDevice(
            fingerprint: String,
            key: ByteArray,
            password: String,
            compromised: Boolean,
        ) {
            if (failRevokeOnce) {
                failRevokeOnce = false
                error("Check the account key file and its passphrase.")
            }
            revocations++
            lastRevokedCompromised = compromised
            devicesList.removeAll { it.fingerprint == fingerprint }
        }
    }

    override val recovery: RecoveryApi = object : RecoveryApi {
        override suspend fun inspectLinkCode(code: String): PendingLinkInspection {
            inspectedLinkCodes += code
            return PendingLinkInspection(
                code = code,
                domain = "coffee.com",
                safetyCode = "1234-5678-9012",
                identityFingerprint = "abcdef1234567890abcdef1234567890",
            )
        }

        override suspend fun approveLinkCode(code: String, key: ByteArray, password: String) {
            approvedLinkCodes += code
        }

        override fun cancelLinkInspection(code: String) {
            cancelledLinkCodes += code
        }

        override suspend fun exportIdentityFile(
            key: ByteArray,
            password: String,
            exportPassword: String,
        ): ByteArray = "pinned-identity".encodeToByteArray()

        override suspend fun replaceRecoveryCodeWithOld(oldCode: String): String {
            replacedRecoveryCalls++
            return "AAAA BBBB CCCC DDDD EEEE FFFF GGGG HHHH IIII JJJJ KKKK LLLL MMMM"
        }

        override suspend fun preview(code: String): RecoveryPreview = RecoveryPreview(
            address = accountAddress,
            origin = accountAddress,
            currentSeq = 7L,
            replacedAt = 5L,
            undoable = listOf(UndoableChangeItem(5L, "Recovery key changed", accountAddress, 1_798_500_000_000L)),
            activeSessions = devicesList.toList(),
        )

        override suspend fun recoverSameServer(
            code: String,
            key: ByteArray,
            password: String,
            sealPassword: String,
            overrideFrom: Long?,
            revokeFingerprints: List<String>,
            directory: String,
            answer: AnswerQuestion,
        ): AccountTransitionResult {
            recoveredSameServerCalls++
            return AccountTransitionResult(
                account = fakeTransitionTarget ?: this@FakeAccount,
                identityKey = "recovered-key".encodeToByteArray(),
                newAddress = accountAddress,
                reconciledContacts = 2,
                reconciledSessions = 1,
            )
        }

        override suspend fun moveAccount(
            key: ByteArray,
            password: String,
            sealPassword: String,
            newAddress: String,
            directory: String,
            answer: AnswerQuestion,
        ): AccountTransitionResult {
            movedToAddress = newAddress
            return AccountTransitionResult(
                account = fakeTransitionTarget ?: this@FakeAccount,
                identityKey = "moved-key".encodeToByteArray(),
                newAddress = newAddress,
                reconciledContacts = 3,
                reconciledSessions = 1,
            )
        }

        override suspend fun rotateRootSecret(): Long {
            rotatedRootSecretCalls++
            return 9L
        }
    }

    override val bots: BotApi = object : BotApi {
        override suspend fun create(username: String, displayName: String, password: String): CreatedBot = CreatedBot(
            bot = BotSummary("$username@nosial.net", 1_798_500_000_000L, 0),
            key = botKeyBytes,
        )
    }

    override val backups: BackupApi = object : BackupApi {
        override suspend fun verifyPortableFile(bytes: ByteArray, password: String): PortablePreview =
            PortablePreview("mail", true, "Confirmed", "Hello", "From alice", "Body")
    }

    override fun saveSession(password: String): ByteArray {
        saveSessionCalls += 1
        return "session:$currentSessionId:$currentGeneration:$password".encodeToByteArray()
    }

    override fun sessionId(): String = currentSessionId

    override fun connectionGeneration(): Long = currentGeneration

    override suspend fun waitUpdates(afterSeq: Long, timeoutMs: Int): List<AccountDelta> {
        val next = pendingDeltas.filter { it.seq > afterSeq }
        if (next.isNotEmpty()) {
            pendingDeltas.removeAll { it.seq <= next.maxOf { d -> d.seq } }
            return next
        }
        delay(50)
        return emptyList()
    }

    override suspend fun syncStatus(): SyncStatus = fakeSyncStatus

    override suspend fun retryOutbox(): Int {
        retryOutboxCalls++
        fakeSyncStatus = fakeSyncStatus.copy(pendingOutbox = 0)
        return 2
    }

    override suspend fun reconcileHistory(): Int {
        reconcileHistoryCalls++
        fakeSyncStatus = fakeSyncStatus.copy(directGapDays = 0)
        return 1
    }

    override suspend fun disconnect() {
        disconnectCalls++
    }

    override suspend fun signOut() {
        signOutCalls++
        if (failSignOut) error("Network unreachable")
    }
}
