package net.nosial.socialapp

import net.nosial.socialapp.model.ServerQuestion
import net.nosial.socialapp.model.QuestionKind
import net.nosial.socialapp.model.AnswerQuestion
import net.nosial.socialapp.platform.DeviceKeychain
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import net.nosial.socialapp.model.*
import net.nosial.socialapp.platform.AccountPrefs
import net.nosial.socialapp.platform.AccountStore
import net.nosial.socialapp.platform.DeviceSession
import net.nosial.socialapp.platform.NotificationTapTarget
import net.nosial.socialapp.platform.PickedFile
import net.nosial.socialapp.platform.PlatformEnv
import net.nosial.socialapp.theme.AppUiSettings
import net.nosial.socialapp.theme.SocialAppTheme
import net.nosial.socialapp.ui.AccessScreen
import net.nosial.socialapp.ui.MediaCache
import net.nosial.socialapp.ui.gaps
import net.nosial.socialapp.ui.MoreTab
import net.nosial.socialapp.ui.PortableFileInspectorHost
import net.nosial.socialapp.ui.TextPromptDialog
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private class FakeKeychain(private val available: Boolean = true) : DeviceKeychain {
    var key: String? = null

    override fun key(create: Boolean): String? {
        check(available) { "no keychain" }
        if (key == null && create) key = "key-from-the-system-keychain"
        return key
    }
}

private class FakeBackend(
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

private class FakeAccount(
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

    override fun saveSession(password: String): ByteArray {
        saveSessionCalls += 1
        return "session:$currentSessionId:$currentGeneration:$password".encodeToByteArray()
    }

    override fun sessionId(): String = currentSessionId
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

    override suspend fun files(includeTrash: Boolean): List<FileItem> =
        if (includeTrash) driveFiles.filter { it.trashed } else driveFiles.filter { !it.trashed }

    override suspend fun listFolders(): List<FolderItem> = driveFolders.toList()

    override suspend fun createFolder(name: String, parentId: String): FolderItem {
        val f = FolderItem(id = "fld-${driveFolders.size + 1}", name = name, parentId = parentId)
        driveFolders += f
        return f
    }

    override suspend fun uploadFilePath(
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

    override suspend fun removeFileEntry(host: String, id: String, deleteHostedData: Boolean) {
        if (deleteHostedData) removedWithData += id else removedEntryOnly += id
        driveFiles.removeAll { it.id == id }
    }

    override suspend fun emptyTrash(): Int {
        emptiedTrashCalls++
        val n = driveFiles.count { it.trashed }
        driveFiles.removeAll { it.trashed }
        return n
    }

    override suspend fun listFileGrants(id: String): List<FileGrantItem> = fileGrants[id]?.toList().orEmpty()

    override suspend fun grantFileAccess(id: String, grantees: List<String>): Boolean {
        val list = fileGrants.getOrPut(id) { mutableListOf() }
        grantees.forEach { g -> if (list.none { it.grantee == g }) list += FileGrantItem(g, 1L, 0L) }
        return true
    }

    override suspend fun revokeFileAccess(id: String, grantees: List<String>): Boolean {
        fileGrants[id]?.removeAll { it.grantee in grantees }
        return true
    }

    override suspend fun reconcileFiles(): FileReconciliationItem =
        FileReconciliationItem(0, 1, emptyList(), listOf("orphan-1"))

    override suspend fun cleanupUnnamedFiles(ids: List<String>): Int = ids.size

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

    override suspend fun exportIdentityFile(key: ByteArray, password: String, exportPassword: String): ByteArray =
        "pinned-identity".encodeToByteArray()

    override suspend fun replaceRecoveryCodeWithOld(oldCode: String): String {
        replacedRecoveryCalls++
        return "AAAA BBBB CCCC DDDD EEEE FFFF GGGG HHHH IIII JJJJ KKKK LLLL MMMM"
    }

    override suspend fun previewRecovery(code: String): RecoveryPreview = RecoveryPreview(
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
            account = fakeTransitionTarget ?: this,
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
            account = fakeTransitionTarget ?: this,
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

    override suspend fun syncNotifications(): List<NotificationStackItem> = notificationStacks.toList()
    override suspend fun listNotificationStacks(): List<NotificationStackItem> = notificationStacks.toList()
    override suspend fun unreadNotifications(): Int = notificationStacks.sumOf { it.unreadCount } + activeAlerts.size
    override suspend fun setNotificationsRead(ids: List<String>, read: Boolean) {
        notificationStacks = notificationStacks.map { st ->
            val updated = st.entries.map { if (it.id in ids) it.copy(read = read) else it }
            st.copy(entries = updated, unreadCount = updated.count { !it.read })
        }.toMutableList()
    }
    override suspend fun deleteNotifications(ids: List<String>) {
        notificationStacks = notificationStacks.mapNotNull { st ->
            val rem = st.entries.filterNot { it.id in ids }
            if (rem.isEmpty()) null else st.copy(entries = rem, unreadCount = rem.count { !it.read })
        }.toMutableList()
    }
    override suspend fun setNotificationMuted(id: String, muted: Boolean) {
        notificationStacks = notificationStacks.map { st ->
            if (st.entries.any { it.id == id }) st.copy(muted = muted) else st
        }.toMutableList()
    }
    override suspend fun listAlerts(sync: Boolean): List<NotificationItem> = activeAlerts.toList()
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
    override suspend fun actOnNotification(id: String, actionId: String) {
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
    var revocations = 0
    override suspend fun revokeDevice(fingerprint: String, key: ByteArray, password: String, compromised: Boolean) {
        if (failRevokeOnce) {
            failRevokeOnce = false
            error("Check the account key file and its passphrase.")
        }
        revocations++
        lastRevokedCompromised = compromised
        devicesList.removeAll { it.fingerprint == fingerprint }
    }
    override fun connectionGeneration(): Long = currentGeneration

    override fun profile(): AccountProfile = AccountProfile(
        address = accountAddress,
        domain = accountAddress.substringAfter('@', "nosial.net"),
        totalSent = 4096,
        totalReceived = 8192,
        parts = listOf(TrafficPart(accountAddress.substringAfter('@', "nosial.net"), "Quic", 4096, 8192)),
    )

    override suspend fun verifyPortableFile(bytes: ByteArray, password: String): PortablePreview =
        PortablePreview("mail", true, "Confirmed", "Hello", "From alice", "Body")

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

    override suspend fun refreshChats(): List<Conversation> {
        refreshChatsCalls++
        return chatsList
    }
    override suspend fun startChat(address: String): Conversation = chatsList.first()
    override suspend fun messages(id: String): List<ChatMessage> = onMessages?.invoke(id) ?: chatMessages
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
    override suspend fun exportChat(id: String, password: String): ChatExport = ChatExport(ByteArray(4), 1, 1L, 1L)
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
    override suspend fun createBot(username: String, displayName: String, password: String): CreatedBot = CreatedBot(
        bot = BotSummary("$username@nosial.net", 1_798_500_000_000L, 0),
        key = botKeyBytes,
    )
    override suspend fun deleteBot(address: String) {}

    override suspend fun setDiscoverable(discoverable: Boolean) {}
    override suspend fun disconnect() {
        disconnectCalls++
    }
    override suspend fun signOut() {
        signOutCalls++
        if (failSignOut) error("Network unreachable")
    }
}

@OptIn(ExperimentalTestApi::class)
class SocialAppUiTest {
    @Test
    fun cancelDeviceRevocation() = runComposeUiTest {
        val account = FakeAccount()
        var width by mutableStateOf(380.dp)
        setContent {
            SocialAppTheme {
                Box(Modifier.size(width, 600.dp)) { net.nosial.socialapp.ui.DeviceSettings(account) }
            }
        }
        onNodeWithText("Devices").performClick()
        onNodeWithText("This device").assertIsDisplayed()
        onAllNodesWithText("Revoke").assertCountEquals(1)
        onNodeWithText("Revoke").performClick()
        width = 900.dp
        waitForIdle()
        onNodeWithText("Revoke session").assertIsNotEnabled()
        onNodeWithText("Cancel").performClick()
        onNodeWithText("4444 5555 6666").assertIsDisplayed()
        assertEquals(0, account.revocations)
    }

    @Test
    fun deviceSettingsFailureRetryAndCompromisedRevocation() = runComposeUiTest {
        val account = FakeAccount().apply {
            failDevicesOnce = true
            failRevokeOnce = true
        }
        setContent {
            SocialAppTheme {
                Box(Modifier.size(400.dp, 700.dp)) {
                    net.nosial.socialapp.ui.DeviceSettings(
                        account = account,
                        onPickFile = { _, _ -> PickedFile("identity.sbkey", byteArrayOf(1, 2, 3)) },
                    )
                }
            }
        }
        onNodeWithText("Devices").performClick()
        onNodeWithText("Unable to fetch devices").assertIsDisplayed()
        onNodeWithText("Retry").performClick()
        onNodeWithText("4444 5555 6666").assertIsDisplayed()
        onNodeWithText("Revoke").performClick()
        onNodeWithText("Choose .sbkey file").performClick()
        onNodeWithText("identity.sbkey").assertIsDisplayed()
        onNodeWithText("Revoke session").performClick()
        onNodeWithText("Check the account key file and its passphrase.").assertIsDisplayed()
        assertEquals(0, account.revocations)
        onNodeWithText("The other device was lost or compromised").performClick()
        onNodeWithText("Other devices will only trust signatures from this session that they already saved.").assertIsDisplayed()
        onNodeWithText("Revoke session").performClick()
        onNodeWithText("Session 4444 5555 6666 revoked.").assertIsDisplayed()
        onAllNodesWithText("Revoke").assertCountEquals(0)
        assertEquals(1, account.revocations)
        assertEquals(true, account.lastRevokedCompromised)
    }

    private fun SemanticsNodeInteraction.assertMasked(length: Int) {
        val config = fetchSemanticsNode().config
        assertTrue(SemanticsProperties.Password in config)
        assertFalse(SemanticsActions.CopyText in config)
        assertFalse(SemanticsActions.CutText in config)
        val layouts = mutableListOf<TextLayoutResult>()
        performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertEquals("•".repeat(length), layouts.single().layoutInput.text.text)
    }

    @Test
    fun encryptedFilePromptMasksInputAndSubmitsExactValue() = runComposeUiTest {
        var submitted: String? = null
        setContent {
            SocialAppTheme(useCustomFont = false) {
                TextPromptDialog(
                    title = "Open file",
                    label = "File passphrase",
                    obscure = true,
                    onDismiss = {},
                    onConfirm = { submitted = it },
                )
            }
        }
        val input = " wOrD! "
        onNodeWithText("File passphrase").performTextInput(input)
        onNodeWithText("File passphrase").assertMasked(input.length)
        onNodeWithText("Save").performClick()
        assertEquals(input, submitted)
    }

    @Test
    fun desktopMasksSignInAndRegistrationImmediately() = runComposeUiTest {
        val directory = Files.createTempDirectory("socialapp-access").toFile()
        try {
            val session = DeviceSession(directory.path, FakeKeychain(available = false))
            setContent {
                Box(modifier = Modifier.size(1200.dp, 800.dp)) {
                    SocialAppRoot(backend = FakeBackend(), session = session, useCustomFont = false)
                }
            }
            onNodeWithText("File passphrase (if it has one)").performTextInput("a")
            onNodeWithText("File passphrase (if it has one)").assertMasked(1)
            onNodeWithText("Create account").performClick()
            waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Confirm passphrase").fetchSemanticsNodes().isNotEmpty() }
            for (label in listOf("Device passphrase (12+ characters)", "Confirm passphrase")) {
                onNodeWithText(label).performTextInput("aB3!")
                onNodeWithText(label).assertMasked(4)
            }
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun signOutRemovesUnlockedSessionEvenIfServerIsUnreachable() = runComposeUiTest {
        val directory = Files.createTempDirectory("socialapp-session").toFile()
        try {
            val session = DeviceSession(directory.path, FakeKeychain(available = false))
            session.save(byteArrayOf(1, 2, 3))
            setContent {
                Box(modifier = Modifier.size(410.dp, 800.dp)) {
                    SocialAppRoot(
                        backend = FakeBackend(),
                        initialAccount = FakeAccount(failSignOut = true),
                        initialTab = 4,
                        session = session,
                        useCustomFont = false,
                    )
                }
            }
            onNodeWithText("Sign out").performClick()
            waitForIdle()
            assertFalse(session.exists())
            onNodeWithText("Sign in with identity file").assertIsDisplayed()
            onNodeWithText("Server sign-out was not confirmed.").assertIsDisplayed()
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun signOutPreservesUnrelatedSavedSessions() {
        val directory = Files.createTempDirectory("socialapp-session").toFile()
        try {
            val first = DeviceSession(directory.path, FakeKeychain(available = false))
            val other = DeviceSession(directory.path, FakeKeychain(available = false))
            first.save(byteArrayOf(1))
            other.forgetCurrent()
            assertContentEquals(byteArrayOf(1), first.read())
            other.save(byteArrayOf(2))
            first.forgetCurrent()
            assertContentEquals(byteArrayOf(2), other.read())
            first.markUnlocked(first.read())
            first.forgetCurrent()
            assertFalse(other.exists())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun deviceSessionResavesAutomaticallyAfterRenewal() {
        val directory = Files.createTempDirectory("socialapp-renewal").toFile()
        try {
            val pass = "correct-horse-battery-staple"
            val account = FakeAccount(initialSessionId = "sess-1", initialGeneration = 1L)
            val session = DeviceSession(directory.path, FakeKeychain(available = false))
            val initialBytes = account.saveSession(pass)
            session.save(initialBytes, pass, account.sessionId(), account.connectionGeneration())

            // No-op when unchanged
            assertFalse(session.syncIfRenewed(account))
            assertEquals(1, account.saveSessionCalls)

            // Simulate background key renewal after ~1 day
            account.currentSessionId = "sess-2"
            account.currentGeneration = 2L
            assertTrue(session.syncIfRenewed(account))
            assertEquals(2, account.saveSessionCalls)
            assertTrue(session.read().decodeToString().contains("sess-2"))

            // Subsequent check with same renewed ID does not rewrite
            assertFalse(session.syncIfRenewed(account))

            // Sign-out still deletes the updated renewed file cleanly
            session.forgetCurrent()
            assertFalse(session.exists())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun unlockRewritesRenewedSessionFileImmediately() = runComposeUiTest {
        val directory = Files.createTempDirectory("socialapp-unlock").toFile()
        try {
            val pass = "correct-horse-battery-staple"
            val session = DeviceSession(directory.path, FakeKeychain(available = false))
            val staleBytes = "stale-session-sess-1".encodeToByteArray()
            session.save(staleBytes)

            val renewedAccount = FakeAccount(initialSessionId = "sess-renewed-2", initialGeneration = 2L)
            setContent {
                Box(modifier = Modifier.size(410.dp, 800.dp)) {
                    SocialAppRoot(
                        backend = FakeBackend(resumedAccount = renewedAccount),
                        session = session,
                        useCustomFont = false,
                    )
                }
            }
            waitForIdle()
            onNodeWithText("Device passphrase").performTextInput(pass)
            onNodeWithText("Device passphrase").assertMasked(pass.length)
            onNodeWithTag("unlock_submit_button").performClick()
            waitUntil(timeoutMillis = 5_000) {
                session.exists() && session.read().decodeToString().contains("sess-renewed-2")
            }
            assertTrue(session.read().decodeToString().contains("sess-renewed-2"))
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun createBotRequiresSavingKeyBeforeClosingDialog() = runComposeUiTest {
        val directory = Files.createTempDirectory("socialapp-bot").toFile()
        try {
            val expectedKey = "bot-key-bytes-123".encodeToByteArray()
            var savedName: String? = null
            var savedBytes: ByteArray? = null
            val account = FakeAccount(botKeyBytes = expectedKey)
            val session = DeviceSession(directory.path, FakeKeychain(available = false))

            setContent {
                SocialAppTheme(useCustomFont = false) {
                    Box(modifier = Modifier.size(900.dp, 700.dp)) {
                        MoreTab(
                            account = account,
                            session = session,
                            backend = FakeBackend(),
                            wide = true,
                            profile = account.profile(),
                            onRefreshProfile = {},
                            onOpenAccountSheet = {},
                            onSignOut = {},
                            onToast = {},
                            onSaveFile = { name, bytes ->
                                savedName = name
                                savedBytes = bytes
                                "/tmp/$name"
                            },
                        )
                    }
                }
            }
            waitForIdle()
            onNodeWithText("Bots").performClick()
            waitForIdle()
            onNodeWithTag("new_bot_fab").performClick()
            waitForIdle()
            onNodeWithTag("bot_username_field").performTextInput("backup-bot")
            onNodeWithText("Key passphrase (optional)").performTextInput("aB3!")
            onNodeWithText("Key passphrase (optional)").assertMasked(4)
            onNodeWithText("Create").assertIsNotEnabled()
            onNodeWithText("Confirm passphrase").performTextInput("aB3!")
            onNodeWithText("Create").performClick()
            waitForIdle()

            // Save dialog appears and Done is disabled until key is saved
            onNodeWithText("Save bot key").assertIsDisplayed()
            onNodeWithText("backup-bot@nosial.net").assertIsDisplayed()
            onNodeWithTag("bot_key_done_button").assertIsNotEnabled()

            // Save .sbkey unlocks Done
            onNodeWithText("Save .sbkey").performClick()
            waitForIdle()
            assertEquals("backup-bot@nosial.net.sbkey", savedName)
            assertContentEquals(expectedKey, savedBytes)
            onNodeWithTag("bot_key_done_button").assertIsEnabled()

            onNodeWithTag("bot_key_done_button").performClick()
            waitForIdle()
            onAllNodesWithTag("bot_key_done_button").assertCountEquals(0)
        } finally {
            directory.deleteRecursively()
        }
    }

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

    private fun withSession(block: (DeviceSession) -> Unit) {
        val directory = Files.createTempDirectory("socialapp-test").toFile()
        try {
            block(DeviceSession(directory.path, FakeKeychain(available = false)))
        } finally {
            directory.deleteRecursively()
        }
    }

    private fun ComposeUiTest.showApp(
        session: DeviceSession,
        account: SocialAccount = FakeAccount(),
        tab: Int = 0,
        width: () -> Dp = { 1200.dp },
    ) {
        setContent {
            Box(modifier = Modifier.size(width(), 800.dp)) {
                SocialAppRoot(
                    backend = FakeBackend(),
                    initialAccount = account,
                    initialTab = tab,
                    session = session,
                    useCustomFont = false,
                )
            }
        }
        waitForIdle()
    }

    private fun post(id: String, title: String, parent: String? = null) = BoardPost(
        id, "!technology@nosial.net", "ashwin@nosial.net", title, "$title text",
        emptyList(), emptyList(), 0, 0, 0, parent, 1_798_500_000_000L,
    )

    @Test
    fun encryptedFileOpensAfterAWrongPassphrase() = runComposeUiTest {
        val account = object : SocialAccount by FakeAccount() {
            override suspend fun verifyPortableFile(bytes: ByteArray, password: String): PortablePreview {
                if (password.isEmpty()) error("password required")
                delay(300)
                if (password != "secret") error("wrong passphrase")
                return PortablePreview("mail", true, "Confirmed", "Opened title", "From alice", "Body")
            }
        }
        setContent {
            SocialAppTheme(useCustomFont = false) {
                PortableFileInspectorHost(
                    pendingBytes = remember { byteArrayOf(1) },
                    account = account,
                    backend = FakeBackend(),
                    onDone = {},
                )
            }
        }
        waitForIdle()
        onNodeWithText("Passphrase (if encrypted)").performTextInput("sec")
        onNodeWithText("Open").performClick()
        waitForIdle()
        onNodeWithText("Could not open this file: wrong passphrase").assertIsDisplayed()
        onNodeWithText("Passphrase (if encrypted)").performTextInput("ret")
        onNodeWithText("Open").performClick()
        waitForIdle()
        onNodeWithText("Opened title").assertIsDisplayed()
    }

    @Test
    fun botKeyDialogSurvivesResize() = withSession { session ->
        runComposeUiTest {
            var width by mutableStateOf(410.dp)
            showApp(session, tab = 4) { width }
            onNodeWithText("Bots").performClick()
            waitForIdle()
            onNodeWithTag("new_bot_fab").performClick()
            waitForIdle()
            onNodeWithTag("bot_username_field").performTextInput("backup-bot")
            onNodeWithText("Create").performClick()
            waitForIdle()
            for (next in listOf(900.dp, 410.dp)) {
                width = next
                waitForIdle()
                onNodeWithText("Save bot key").assertIsDisplayed()
            }
        }
    }

    @Test
    fun boardDirectoryAndPostsKeepPreviousPages() = withSession { session ->
        val account = object : SocialAccount by FakeAccount() {
            override suspend fun boardDirectory(domain: String, query: String, page: Long) =
                listOf(SpaceSummary("!board$page@coffee.com", "Board $page", "Example", 2, false))

            override suspend fun boardPosts(address: String, sort: String, page: Long) =
                listOf(post("post$page", "Post $page"))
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
    fun groupDirectoryKeepsPageOne() = withSession { session ->
        val account = object : SocialAccount by FakeAccount() {
            override suspend fun groupDirectory(domain: String, query: String, page: Long) =
                listOf(SpaceSummary("#group$page@coffee.com", "Group $page", "Example", 2, false))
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
            val account = object : SocialAccount by FakeAccount() {
                override suspend fun downloadChatFile(chatId: String, fileId: String): ByteArray {
                    calls += 1
                    error("offline")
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
    fun commentsBelongToTheOpenPost() = withSession { session ->
        runComposeUiTest {
            val lateAnswer = CompletableDeferred<List<BoardPost>>()
            var failing = true
            val account = object : SocialAccount by FakeAccount() {
                override suspend fun boardTimeline(limit: Int) =
                    listOf(post("a", "Post A"), post("b", "Post B"), post("c", "Post C"))

                override suspend fun postComments(address: String, postId: String): List<BoardPost> = when (postId) {
                    "a" -> listOf(post("a1", "On A", "a"))
                    "b" -> if (failing) error("offline") else listOf(post("b1", "On B", "b"))
                    else -> lateAnswer.await()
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
            val account = object : SocialAccount by FakeAccount() {
                override suspend fun sendMail(to: String, subject: String, text: String, replyToId: String) {
                    if (failing) error("offline")
                    sent = "$to $text"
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
    fun signInReportsWhenTheSessionIsNotSaved() = withSession { session ->
        runComposeUiTest {
            var notice: String? = null
            session.save(byteArrayOf(1, 2, 3))
            setContent {
                SocialAppTheme(useCustomFont = false) {
                    AccessScreen(
                        backend = FakeBackend(),
                        session = session,
                        initialError = null,
                        onAuthenticated = { _, message -> notice = message },
                    )
                }
            }
            onNodeWithText("Create account").performClick()
            onNodeWithText("Address").performTextInput("new@nosial.net")
            waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("Continue") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithText("Continue").performClick()
            waitForIdle()
            onNodeWithTag("recovery_saved").performScrollTo().performClick()
            onNodeWithText("Complete registration").performScrollTo().performClick()
            waitForIdle()
            assertTrue(assertNotNull(notice).startsWith("Another saved session was kept"))
            assertContentEquals(byteArrayOf(1, 2, 3), session.read())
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

    private fun ComposeUiTest.register(
        session: DeviceSession,
        backend: FakeBackend,
        onDone: (String?) -> Unit = {},
        fill: () -> Unit = {},
    ) {
        setContent {
            SocialAppTheme(useCustomFont = false) {
                AccessScreen(backend, session, initialError = null, onAuthenticated = { _, notice -> onDone(notice) })
            }
        }
        onNodeWithText("Create account").performClick()
        onNodeWithText("Address").performTextInput("new@nosial.net")
        fill()
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("Continue") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Continue").performClick()
        waitForIdle()
    }

    @Test
    fun keychainNeedsNoPassphraseAndOpensTheSavedSession() {
        val directory = Files.createTempDirectory("socialapp-keychain").toFile()
        try {
            val keychain = FakeKeychain()
            val session = DeviceSession(directory.path, keychain)
            androidx.compose.ui.test.v2.runComposeUiTest {
                var done = false
                register(session, FakeBackend(), onDone = { assertEquals(null, it); done = true })
                onNodeWithText("Device passphrase (12+ characters)").assertDoesNotExist()
                // The key file's passphrase may be left out, but has to be confirmed when there is one
                onNodeWithText("Save .sbkey").assertIsEnabled()
                onNodeWithText("Key file passphrase (optional)").performTextInput("secret")
                onNodeWithText("Save .sbkey").assertIsNotEnabled()
                onNodeWithText("Confirm passphrase").performTextInput("secreT")
                onNodeWithText("The two don’t match.").assertExists()
                onNodeWithText("Save .sbkey").assertIsNotEnabled()
                onNodeWithTag("recovery_saved").performScrollTo()
                waitForIdle()
                onNodeWithTag("recovery_saved").performClick()
                // Passphrases that differ would leave the key file unsaved without saying so
                onNodeWithText("Complete registration").assertIsNotEnabled()
                onNodeWithText("Confirm passphrase").performTextReplacement("secret")
                onNodeWithText("Complete registration").performScrollTo()
                waitForIdle()
                onNodeWithText("Complete registration").assertIsEnabled().performClick()
                waitUntil(timeoutMillis = 5_000) { done }
            }
            assertFalse(session.needsPassphrase())
            assertTrue(session.read().decodeToString().endsWith(keychain.key!!))
            androidx.compose.ui.test.v2.runComposeUiTest {
                setContent { SocialAppRoot(FakeBackend(), session = session, useCustomFont = false) }
                waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Lounge Chat").fetchSemanticsNodes().isNotEmpty() }
            }
            // Without its key the session can't be opened, and nothing replaces it
            keychain.key = null
            androidx.compose.ui.test.v2.runComposeUiTest {
                setContent { SocialAppRoot(FakeBackend(), session = session, useCustomFont = false) }
                val message = "The system keychain no longer holds the key of the saved session. Sign in with your .sbkey file."
                waitUntil(timeoutMillis = 5_000) { onAllNodesWithText(message).fetchSemanticsNodes().isNotEmpty() }
            }
            assertTrue(session.exists())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun registrationWithoutAKeychainConfirmsThePassphrase() = withSession { session ->
        runComposeUiTest {
            var done = false
            register(session, FakeBackend(), onDone = { assertEquals(null, it); done = true }) {
                waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Confirm passphrase").fetchSemanticsNodes().isNotEmpty() }
                onNodeWithText("Device passphrase (12+ characters)").performTextInput("correct-horse")
                onNodeWithText("Continue").assertIsNotEnabled()
                onNodeWithText("Confirm passphrase").performTextInput("correct-horse")
            }
            onNodeWithText("Complete registration").assertIsNotEnabled()
            onNodeWithTag("recovery_saved").performScrollTo().performClick()
            onNodeWithText("Complete registration").performScrollTo().performClick()
            waitUntil(timeoutMillis = 5_000) { done }
            assertTrue(session.needsPassphrase())
            assertTrue(session.read().decodeToString().endsWith("correct-horse"))
        }
    }

    @Test
    fun sessionMovesToTheKeychainOnlyWhenAsked() {
        val directory = Files.createTempDirectory("socialapp-move").toFile()
        try {
            DeviceSession(directory.path, FakeKeychain(available = false)).save(byteArrayOf(1))
            val keychain = FakeKeychain()
            val session = DeviceSession(directory.path, keychain)
            assertTrue(session.needsPassphrase())
            runComposeUiTest {
                setContent { SocialAppRoot(FakeBackend(), session = session, useCustomFont = false) }
                onNodeWithText("Device passphrase").performTextInput("correct-horse")
                onNodeWithTag("unlock_submit_button").performClick()
                waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Lounge Chat").fetchSemanticsNodes().isNotEmpty() }
            }
            assertTrue(session.needsPassphrase())
            runComposeUiTest {
                setContent {
                    SocialAppRoot(FakeBackend(), FakeAccount(), initialTab = 4, session = session, useCustomFont = false)
                }
                onNodeWithText("Ask for a passphrase when the app opens").performScrollTo().performClick()
                assertTrue(session.needsPassphrase())
                onNodeWithText("Stop asking").performClick()
                waitUntil(timeoutMillis = 5_000) { !session.needsPassphrase() }
            }
            assertFalse(java.io.File(directory, "session.sbkey").exists())
            session.forget()
            assertFalse(session.exists())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun serverPasswordIsAskedForAndConfirmed() = withSession { session ->
        runComposeUiTest {
            var done = false
            val backend = FakeBackend(question = ServerQuestion(QuestionKind.NewPassword))
            register(session, backend, onDone = { done = true }) {
                waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Confirm passphrase").fetchSemanticsNodes().isNotEmpty() }
                onNodeWithText("Device passphrase (12+ characters)").performTextInput("correct-horse")
                onNodeWithText("Confirm passphrase").performTextInput("correct-horse")
            }
            onNodeWithTag("recovery_saved").performScrollTo().performClick()
            onNodeWithText("Complete registration").performScrollTo().performClick()
            waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Confirm password").fetchSemanticsNodes().isNotEmpty() }
            onNodeWithText("Cancel").performClick()
            waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Registration was cancelled.").fetchSemanticsNodes().isNotEmpty() }
            onNodeWithText("Complete registration").performScrollTo().performClick()
            waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Confirm password").fetchSemanticsNodes().isNotEmpty() }
            onNodeWithText("Password").performTextInput("hunter2")
            onAllNodesWithText("Continue")[0].assertIsNotEnabled()
            onNodeWithText("Confirm password").performTextInput("hunter2")
            onAllNodesWithText("Continue")[0].performClick()
            waitUntil(timeoutMillis = 5_000) { done }
            assertEquals(listOf(null, "hunter2"), backend.answers)
        }
    }

    @Test
    fun multiAccountSwitchAndLockPreservesBothSessions() {
        val root = Files.createTempDirectory("socialapp-switch-").toFile()
        try {
            val keychains = mutableMapOf<String, FakeKeychain>()
            val store = AccountStore(root.path) { dir -> keychains.getOrPut(dir) { FakeKeychain() } }
            val aliceSlot = store.registerAccount("alice@coffee.com")
            val bobSlot = store.registerAccount("bob@teapot.com")
            store.setActiveSlot(aliceSlot.slotId)
            val aliceKey = store.sessionFor(aliceSlot.slotId).newKey()!!
            val bobKey = store.sessionFor(bobSlot.slotId).newKey()!!
            store.sessionFor(aliceSlot.slotId).save("alice".encodeToByteArray(), aliceKey, inKeychain = true)
            store.sessionFor(bobSlot.slotId).save("bob".encodeToByteArray(), bobKey, inKeychain = true)

            val aliceAccount = FakeAccount(accountAddress = "alice@coffee.com")
            val bobAccount = FakeAccount(accountAddress = "bob@teapot.com")
            var bobResumed = false
            val backend = FakeBackend(
                onResumeAccount = { dir ->
                    if (dir == bobSlot.directory) {
                        bobResumed = true
                        bobAccount
                    } else {
                        aliceAccount
                    }
                },
            )

            runComposeUiTest {
                setContent {
                    SocialAppRoot(
                        backend = backend,
                        store = store,
                        useCustomFont = false,
                    )
                }
                waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("profile_avatar_button").fetchSemanticsNodes().isNotEmpty() }
                onNodeWithTag("profile_avatar_button").performClick()
                onNodeWithText("alice@coffee.com").assertIsDisplayed()
                onNodeWithText("bob@teapot.com").performClick()
                waitUntil(timeoutMillis = 5_000) { aliceAccount.disconnectCalls >= 1 && bobResumed }
                waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("profile_avatar_button").fetchSemanticsNodes().isNotEmpty() }
                onNodeWithTag("profile_avatar_button").performClick()
                waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("bob@teapot.com").fetchSemanticsNodes().isNotEmpty() }
                onNodeWithText("bob@teapot.com").assertIsDisplayed()
                onNodeWithText("Lock account").performScrollTo().performClick()
                waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("unlock_submit_button").fetchSemanticsNodes().isNotEmpty() }
                assertEquals(0, aliceAccount.signOutCalls)
                assertEquals(0, bobAccount.signOutCalls)
                assertEquals(1, bobAccount.disconnectCalls)
                assertEquals(2, store.listAccounts().size)
            }
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun idleTimeoutAutoLocksAccountWithoutSigningOut() {
        val root = Files.createTempDirectory("socialapp-idle-").toFile()
        try {
            val store = AccountStore(root.path) { FakeKeychain() }
            val slot = store.registerAccount("alice@coffee.com")
            val key = store.sessionFor(slot.slotId).newKey()!!
            store.sessionFor(slot.slotId).save("alice".encodeToByteArray(), key, inKeychain = true)
            store.savePrefs(slot.slotId, AccountPrefs(idleTimeoutMinutes = 5))
            val account = FakeAccount(accountAddress = "alice@coffee.com")
            runComposeUiTest {
                setContent {
                    SocialAppRoot(
                        backend = FakeBackend(resumedAccount = account),
                        initialAccount = account,
                        store = store,
                        idleCheckIntervalMs = 20L,
                        idleTimeoutOverrideMs = 80L,
                        useCustomFont = false,
                    )
                }
                waitUntil(timeoutMillis = 5_000) {
                    onAllNodesWithText("Locked after 5 min of inactivity.").fetchSemanticsNodes().isNotEmpty()
                }
                assertEquals(0, account.signOutCalls)
                assertEquals(1, account.disconnectCalls)
            }
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun signInWithRememberUncheckedDoesNotSaveSession() {
        val root = Files.createTempDirectory("socialapp-noremember-").toFile()
        try {
            val store = AccountStore(root.path) { FakeKeychain() }
            val account = FakeAccount(accountAddress = "temp@coffee.com")
            var authenticated = false
            runComposeUiTest {
                setContent {
                    SocialAppTheme(useCustomFont = false) {
                        AccessScreen(
                            backend = FakeBackend(onSignInAccount = { account }),
                            session = DeviceSession(root.path, FakeKeychain()),
                            store = store,
                            initialError = null,
                            onPickFile = { _, _ -> PickedFile("temp.sbkey", byteArrayOf(1, 2, 3)) },
                            onAuthenticated = { _, _ -> authenticated = true },
                            onSlotAuthenticated = { _, _, _, _ -> authenticated = true },
                        )
                    }
                }
                onNodeWithText("Choose .sbkey file").performClick()
                onNodeWithText("Remember this account on this device").performClick()
                onAllNodesWithText("Sign in").onLast().performClick()
                waitUntil(timeoutMillis = 5_000) { authenticated }
                assertTrue(store.listAccounts().isEmpty())
            }
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun serverProbeOptionalChallengeAndSecuritySettingsWork() = withSession { session ->
        runComposeUiTest {
            var done = false
            val backend = FakeBackend(
                question = ServerQuestion(QuestionKind.ProfileField, optional = true, label = "Display name"),
                probeResult = ServerProbeInfo(
                    domain = "coffee.com",
                    protocol = "1.0",
                    hostTitle = "Coffee",
                    hostDescription = "",
                    transports = listOf("tcp", "http"),
                    capabilities = listOf("chats", "boards"),
                    registrationOpen = false,
                    registrationInvitation = true,
                    accountExists = false,
                    firstContact = true,
                ),
            )
            setContent {
                SocialAppTheme(useCustomFont = false) {
                    AccessScreen(
                        backend = backend,
                        session = session,
                        initialError = null,
                        onAuthenticated = { _, _ -> done = true },
                    )
                }
            }
            onNodeWithText("Create account").performClick()
            onNodeWithText("Address").performTextInput("newuser@coffee.com")
            onNodeWithText("Check server").performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Invitation code required").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Capabilities: chats, boards").assertIsDisplayed()
            waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Confirm passphrase").fetchSemanticsNodes().isNotEmpty() }
            onNodeWithText("Device passphrase (12+ characters)").performTextInput("correct-horse")
            onNodeWithText("Confirm passphrase").performTextInput("correct-horse")
            onNodeWithText("Continue").performScrollTo().performClick()
            waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Complete registration").fetchSemanticsNodes().isNotEmpty() }
            onNodeWithTag("recovery_saved").performScrollTo().performClick()
            onNodeWithText("Complete registration").performScrollTo().performClick()
            waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Skip").fetchSemanticsNodes().isNotEmpty() }
            onNodeWithText("Skip").performClick()
            waitUntil(timeoutMillis = 5_000) { done }
            assertEquals(listOf<String?>(null), backend.answers)
        }

        // Security, host key trust, OTP secret and connection preferences UI
        val account = FakeAccount().apply {
            pendingHostKeyChanges.add(HostKeyChangeInfo("coffee.com", 1, 2, false))
        }
        var latestPrefs by mutableStateOf(AccountPrefs())
        runComposeUiTest {
            setContent {
                SocialAppTheme(useCustomFont = false) {
                    androidx.compose.foundation.layout.Column(
                        Modifier.size(420.dp, 800.dp),
                    ) {
                        net.nosial.socialapp.ui.AccountSecuritySettings(
                            account = account,
                            prefs = latestPrefs,
                            onPrefsChange = { latestPrefs = it },
                            onToast = {},
                        )
                    }
                }
            }
            onNodeWithText("Server & capabilities").performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Host key changed for coffee.com").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Accept updated keys").performClick()
            waitUntil(timeoutMillis = 5_000) { account.acceptedHostKeyDomain == "coffee.com" }
            onNodeWithText("Server & capabilities").performClick()

            onNodeWithText("Connection preferences").performClick()
            onNodeWithText("Proxy remote servers").performClick()
            assertEquals(true, account.lastProxyRemote)
            assertEquals(true, latestPrefs.proxyRemote)
            onNodeWithText("Connection preferences").performClick()

            onNodeWithText("Account security & lifecycle").performClick()
            onNodeWithText("Enable OTP").performClick()
            onNodeWithText("Enable").performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("JBSWY3DPEHPK3PXP").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Done").performClick()
            assertEquals(1, account.otpEnabledCount)
        }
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
    fun deviceLinkingSafetyCodeRejectionRecoveryPreviewAndMoveWork() = withSession { session ->
        val linkedTarget = FakeAccount(accountAddress = "linked@coffee.com")
        var cancelledHandle = false
        var pollReady = false
        val handle = object : PendingLinkHandle {
            override val code: String = "sblink:coffee.com:test-mailbox"
            override val safetyCode: String = "1234-5678-9012"
            override val createdAtMs: Long = System.currentTimeMillis()
            override suspend fun pollAndConnect(answer: AnswerQuestion): SocialAccount? =
                if (pollReady) linkedTarget else null
            override suspend fun cancel() {
                cancelledHandle = true
            }
        }
        val backend = FakeBackend().apply { fakeLinkHandle = handle }
        var authenticatedAccount: SocialAccount? = null

        // 1. New device generates link code + safety code, cancels once, then links on approval
        runComposeUiTest {
            setContent {
                SocialAppTheme(useCustomFont = false) {
                    AccessScreen(
                        backend = backend,
                        session = session,
                        initialError = null,
                        onAuthenticated = { acct, _ -> authenticatedAccount = acct },
                    )
                }
            }
            onNodeWithText("Link").performClick()
            onNodeWithTag("link_domain_field").performTextInput("coffee.com")
            onNodeWithText("Generate link code").performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("1234-5678-9012").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Cancel").performClick()
            waitUntil(timeoutMillis = 5_000) { cancelledHandle }

            pollReady = true
            onNodeWithText("Generate link code").performClick()
            waitUntil(timeoutMillis = 5_000) { authenticatedAccount === linkedTarget }
        }

        // 2. Existing device inspects link code, rejects first (no access), approves second, replaces recovery code & previews/executes recovery
        val existing = FakeAccount(accountAddress = "alice@coffee.com")
        var savedBackupName: String? = null
        var transitioned: AccountTransitionResult? = null
        runComposeUiTest {
            setContent {
                SocialAppTheme(useCustomFont = false) {
                    androidx.compose.foundation.layout.Column(Modifier.size(460.dp, 820.dp)) {
                        net.nosial.socialapp.ui.RecoveryAndMoveSettings(
                            account = existing,
                            directory = session.directoryPath(),
                            onAccountTransitioned = { transitioned = it },
                            onPickFile = { _, _ -> PickedFile("alice.sbkey", "key-bytes".encodeToByteArray()) },
                            onSaveFile = { name, _ -> savedBackupName = name; "/tmp/$name" },
                            onToast = {},
                        )
                    }
                }
            }
            onNodeWithTag("recovery_move_toggle").performClick()
            waitForIdle()

            // Inspect & Reject link code -> cancelled, NOT approved
            onNodeWithText("Link a new device").performClick()
            onNodeWithTag("approve_link_code_field").performTextInput("sblink:coffee.com:test-mailbox")
            onNodeWithText("Inspect code").performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("1234-5678-9012").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Reject").performClick()
            waitUntil(timeoutMillis = 5_000) { existing.cancelledLinkCodes == listOf("sblink:coffee.com:test-mailbox") }
            assertTrue(existing.approvedLinkCodes.isEmpty())

            // Inspect & Approve with identity key
            onNodeWithText("Link a new device").performClick()
            onNodeWithTag("approve_link_code_field").performTextInput("sblink:coffee.com:test-mailbox")
            onNodeWithText("Inspect code").performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Choose .sbkey identity file").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Choose .sbkey identity file").performClick()
            onNodeWithText("Approve device").performClick()
            waitUntil(timeoutMillis = 5_000) { existing.approvedLinkCodes == listOf("sblink:coffee.com:test-mailbox") }

            // Preview recovery -> run same-server recovery -> mandatory backup save before Continue
            onNodeWithText("Recover account").performClick()
            onNodeWithTag("recovery_preview_code_field").performTextInput("OLD CODE")
            onNodeWithText("Preview recovery").performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Recovery preview (no changes made yet)").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Choose existing .sbkey").performScrollTo().performClick()
            onNodeWithText("Recover here").performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Save your new identity key").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Continue").assertIsNotEnabled()
            onNodeWithText("Save alice@coffee.com-recovered.sbkey").performClick()
            waitUntil(timeoutMillis = 5_000) { savedBackupName == "alice@coffee.com-recovered.sbkey" }
            onNodeWithText("Continue").assertIsEnabled().performClick()
            waitUntil(timeoutMillis = 5_000) { transitioned != null }
            assertEquals(1, existing.recoveredSameServerCalls)
        }
    }

    @Test
    fun linkLookupRequiresAnExplicitAction() = runComposeUiTest {
        var lookups = 0
        val account = object : SocialAccount by FakeAccount() {
            override suspend fun resolveSocialLink(text: String): String {
                lookups++
                return "Verified $text"
            }
        }
        setContent {
            SocialAppTheme(useCustomFont = false) {
                net.nosial.socialapp.ui.ProfileSettings(account) {}
            }
        }
        onNodeWithText("Look up a Socialbox link").performClick()
        onNodeWithText("Socialbox link").performTextInput("someone@coffee.com")
        waitForIdle()
        assertEquals(0, lookups)
        onNodeWithText("Look up").performClick()
        onNodeWithText("Verified someone@coffee.com").assertIsDisplayed()
        assertEquals(1, lookups)
    }

    @Test
    fun resumeFromDriveUsesExistingEntryAndReleasesStagedSource() = withSession { session ->
        val file = FileItem("partial", "coffee.com", "report.pdf", 100L, "application/pdf", false, false)
        val fake = FakeAccount().apply { driveFiles += file }
        val source = java.io.File(PlatformEnv.tempTransferFile("upload-", ".bin"))
        var request: List<String>? = null
        val account = object : SocialAccount by fake {
            override suspend fun resumeFileUpload(host: String, id: String, path: String, transferId: String): FileItem {
                request = listOf(host, id, path)
                return file
            }
        }
        runComposeUiTest {
            setContent {
                SocialAppTheme(useCustomFont = false) {
                    net.nosial.socialapp.ui.FilesDrivePane(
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
            override suspend fun uploadFilePath(
                path: String, name: String, contentType: String, folderId: String, transferId: String,
            ): FileItem = error("Upload failed")

            override suspend fun downloadFileToPath(host: String, id: String, targetPath: String, transferId: String) {
                java.io.File(targetPath).writeText("downloaded")
            }
        }
        val upload = java.io.File(PlatformEnv.tempTransferFile("upload-", ".bin"))
        var savedPath: String? = null
        runComposeUiTest {
            setContent {
                SocialAppTheme(useCustomFont = false) {
                    net.nosial.socialapp.ui.FilesDrivePane(
                        account, session.directoryPath(), null, {},
                        onPickFilePath = {
                            net.nosial.socialapp.platform.PickedFilePath("report.pdf", upload.path, 100L, true)
                        },
                        onSaveFileFromPath = { _, path -> savedPath = path; null },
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
                    net.nosial.socialapp.ui.FilesDrivePane(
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
        val fake = object : SocialAccount by FakeAccount() {
            override suspend fun letterDrafts() = savedDrafts.toList()
            override suspend fun saveLetter(letter: net.nosial.socialapp.model.Letter): String {
                val id = letter.id.ifBlank { "draft-${savedDrafts.size + 1}" }
                savedDrafts.removeAll { it.id == id }
                savedDrafts += letter.copy(id = id)
                return id
            }
            override suspend fun deleteLetter(id: String) {
                savedDrafts.removeAll { it.id == id }
            }
            override suspend fun sendLetter(
                letter: net.nosial.socialapp.model.Letter,
                replyAllTo: String,
                forwardOf: String,
            ): List<net.nosial.socialapp.model.DeliveryOutcome> {
                sentCalls += letter
                return if (sentCalls.size == 1) {
                    listOf(
                        net.nosial.socialapp.model.DeliveryOutcome("alice@coffee.com", "Delivered", ""),
                        net.nosial.socialapp.model.DeliveryOutcome("missing@coffee.com", "Failed", "User not found"),
                    )
                } else {
                    listOf(
                        net.nosial.socialapp.model.DeliveryOutcome("missing@coffee.com", "Delivered", ""),
                    )
                }
            }
            override suspend fun mailFolders() = customFolders.toList()
            override suspend fun createMailFolder(name: String, parentId: String): net.nosial.socialapp.model.MailFolderItem {
                val item = net.nosial.socialapp.model.MailFolderItem("mf-${customFolders.size + 1}", name, parentId, false)
                customFolders += item
                return item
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
    fun contactsChangedKeyReviewAndDirectChat10kPagingUnreadAndForwardWork() = withSession { session ->
        var acceptedKeyChange = false
        var forwardedTo: String? = null
        val totalMsgs = 10_000
        val fake = object : SocialAccount by FakeAccount() {
            override suspend fun contacts() = listOf(
                ContactItem(address = "bob@coffee.com", displayName = "Bob", notes = "", trust = "Trusted", verified = true, blocked = false),
            )
            override suspend fun contactAccess(address: String) = net.nosial.socialapp.model.ContactAccess(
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
            override suspend fun acceptContactKeyChange(address: String) {
                acceptedKeyChange = true
            }
            override suspend fun refreshChats() = listOf(
                Conversation("direct-1", "bob@coffee.com", "Bob", false, "Open"),
                Conversation("direct-2", "carol@coffee.com", "Carol", false, "Open"),
            )
            override suspend fun listNotificationStacks() = listOf(
                NotificationStackItem("direct-1", "bob@coffee.com", "direct-1", false, 1, 1_798_500_000_000L, emptyList()),
            )
            override suspend fun directHistoryPage(id: String, beforeIndex: Long, limit: Int): net.nosial.socialapp.model.HistoryPage {
                val end = if (beforeIndex <= 0L) totalMsgs else beforeIndex.toInt()
                val start = (end - limit).coerceAtLeast(0)
                val slice = (start until end).map { i ->
                    ChatMessage(id = "m-$i", author = "bob@coffee.com", text = "Message #$i", time = 1_798_500_000_000L + i, mine = i % 2 == 0)
                }
                return net.nosial.socialapp.model.HistoryPage(slice, start.toLong())
            }
            override suspend fun forwardChatMessage(fromChat: String, messageId: String, toChat: String) {
                forwardedTo = "$fromChat:$messageId->$toChat"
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
    fun spaceRoleManagementDistinguishesOwnerModeratorAndOutsiderActions() = withSession { session ->
        var promotedPeer: String? = null
        var savedTopic: String? = null
        val ownerFake = object : SocialAccount by FakeAccount() {
            override suspend fun groupRoleInfo(address: String) = net.nosial.socialapp.model.SpaceRoleInfo(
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
                    net.nosial.socialapp.model.SpaceMemberItem("alice@coffee.com", "owner"),
                    net.nosial.socialapp.model.SpaceMemberItem("bob@coffee.com", "member"),
                ),
            )
            override suspend fun setGroupMemberRole(address: String, peer: String, role: String) {
                promotedPeer = "$peer:$role"
            }
            override suspend fun setGroupProperty(address: String, name: String, value: String) {
                if (name == "topic") savedTopic = value
            }
        }
        runComposeUiTest {
            setContent {
                SocialAppTheme(useCustomFont = false) {
                    net.nosial.socialapp.ui.SpaceManagementDialog(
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

    @Test
    fun voiceMessageNeedsConfirmationAndCanRetryWithoutRecordingAgain() = runComposeUiTest {
        var sent = 0
        var heard = false
        var dismissed = false
        val clip = byteArrayOf(1, 2, 3)
        setContent {
            SocialAppTheme(useCustomFont = false) {
                net.nosial.socialapp.ui.VoiceMessageDialog(
                    recipient = "Bob",
                    onDismiss = { dismissed = true },
                    onSend = {
                        assertContentEquals(clip, it)
                        if (++sent == 1) error("Network unavailable")
                    },
                    capture = { _, tick -> tick(2); clip },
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
        val fake = object : SocialAccount by FakeAccount() {
            override suspend fun p2pGetCall(spaceAddress: String, callId: String): net.nosial.socialapp.model.ActiveCallInfo {
                assertEquals("!team@coffee.com", spaceAddress)
                return net.nosial.socialapp.model.ActiveCallInfo("group", "ongoing", 1L, emptyList())
            }

            override suspend fun p2pJoinGroupCall(spaceAddress: String, callId: String, media: List<String>): String {
                events += "join $spaceAddress $callId"
                return callId
            }

            override suspend fun p2pSignalGroup(spaceAddress: String, callId: String, kind: String) {
                events += "$kind $spaceAddress $callId"
            }
        }
        setContent {
            SocialAppTheme(useCustomFont = false) {
                net.nosial.socialapp.ui.CallSignalingDialog(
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
    fun backupCallsBotManagementReportAndAdminDialogsWork() = withSession { session ->
        var exportedFull = false
        var rangCall = false
        var cancelledCall = false
        var savedBotCmd: String? = null
        var submittedReport: String? = null
        var confirmedAnnounce = false

        val fake = object : SocialAccount by FakeAccount() {
            override suspend fun listHistoryArchives() = listOf(
                net.nosial.socialapp.model.HistoryArchiveItem("inbox", "inbox.sba", 2048L, 1),
            )
            override suspend fun exportFullBackup(targetDir: String, password: String): net.nosial.socialapp.model.BackupManifestSummary {
                exportedFull = true
                return net.nosial.socialapp.model.BackupManifestSummary(targetDir, true, listOf("inbox.sba"), 4096L, "Includes local archives")
            }
            override suspend fun p2pIceServers() = listOf(
                net.nosial.socialapp.model.IceServerItem(listOf("stun:coffee.com:3478"), "", "", 0L),
            )
            override suspend fun p2pRing(chatId: String, media: List<String>): String {
                rangCall = true
                return "call-1234567890"
            }
            override suspend fun p2pSignalDirect(chatId: String, callId: String, kind: String, sdpOrCandidate: String) {
                if (kind == "cancel") cancelledCall = true
            }
            override suspend fun botDetail(address: String) = net.nosial.socialapp.model.BotDetail(
                address = address,
                created = 0L,
                enabledFeatures = listOf("inbox"),
                allowedFeatures = listOf("inbox", "direct_chats"),
                commands = listOf(net.nosial.socialapp.model.BotCommandItem("help", "Show help")),
                keyFingerprints = listOf("abcd1234"),
                rawKeys = listOf("rawkey1"),
            )
            override suspend fun botSetCommands(address: String, commands: List<net.nosial.socialapp.model.BotCommandItem>) {
                savedBotCmd = commands.lastOrNull()?.command
            }
            override suspend fun adminIsAvailable() = true
            override suspend fun adminListReports(page: Int) = listOf(
                net.nosial.socialapp.model.AdminReportRow("report:link:fixture", 1, listOf("spam")),
            )
            override suspend fun adminGetReportEntries(subject: String): List<net.nosial.socialapp.model.AdminReportDetailRow> {
                check(subject == "report:link:fixture")
                return listOf(net.nosial.socialapp.model.AdminReportDetailRow("user@coffee.com", "spam", "Repeated links"))
            }
            override suspend fun adminServerSummary() = net.nosial.socialapp.model.AdminServerSummary(
                domain = "coffee.com",
                version = "0.5.0",
                started = 0L,
                databaseLatencyMs = 4L,
                activeAccounts = 12L,
                capabilities = listOf("inbox", "direct_chats"),
                administrators = listOf("keeper@coffee.com"),
            )
            override suspend fun adminAnnounce(title: String, text: String): Boolean {
                confirmedAnnounce = title == "Maintenance" && text == "Soon"
                return true
            }
        }
        val fakeBackend = object : SocialBackend by FakeBackend() {
            override fun inspectKeyFile(bytes: ByteArray, password: String) = net.nosial.socialapp.model.KeyFileInspection(
                kind = "bot",
                address = "helperbot@coffee.com",
                locked = false,
                isSession = false,
                fingerprint = "feedface12345678",
            )
        }

        runComposeUiTest {
            // 1. M11 Backup dialog + external .sbkey inspection
            setContent {
                SocialAppTheme(useCustomFont = false) {
                    net.nosial.socialapp.ui.BackupAndArchivesDialog(
                        account = fake,
                        backend = fakeBackend,
                        onDismiss = {},
                        onToast = {},
                        onSaveBackup = { account, pass ->
                            assertEquals("passphrase-test", pass)
                            account.exportFullBackup("test", pass)
                        },
                    )
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("inbox").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Export full backup").performClick()
            onNodeWithText("Save backup").assertIsNotEnabled()
            onNodeWithText("Backup passphrase").performTextInput("passphrase-test")
            onNodeWithText("Backup passphrase").assertMasked(15)
            onNodeWithText("Save backup").assertIsNotEnabled()
            onNodeWithText("Confirm passphrase").performTextInput("passphrase-test")
            onNodeWithText("Confirm passphrase").assertMasked(15)
            onNodeWithText("Save backup").performClick()
            waitUntil(timeoutMillis = 5_000) { exportedFull }
            onNodeWithText("Backup inventory").performScrollTo().assertIsDisplayed()
        }

        runComposeUiTest {
            // 2. M11 External .sbkey file handler
            setContent {
                SocialAppTheme(useCustomFont = false) {
                    net.nosial.socialapp.ui.ExternalFileHost(
                        pending = PendingExternalFile("helper.sbkey", byteArrayOf(1, 2, 3)),
                        account = null,
                        backend = fakeBackend,
                        onDone = {},
                        onToast = {},
                    )
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Identity: helperbot@coffee.com").fetchSemanticsNodes().isNotEmpty()
            }
        }

        runComposeUiTest {
            // 3. M12 Call signaling dialog + explicit media capability notice
            setContent {
                SocialAppTheme(useCustomFont = false) {
                    net.nosial.socialapp.ui.CallSignalingDialog(
                        account = fake,
                        chat = Conversation("chat-1", "bob@coffee.com", "Bob", false, "Open"),
                        onDismiss = {},
                        onToast = {},
                    )
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("ICE servers discovered: 1").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Ring").performClick()
            waitUntil(timeoutMillis = 5_000) { rangCall }
            onNodeWithText("Cancel / Hang up").performClick()
            waitUntil(timeoutMillis = 5_000) { cancelledCall }
        }

        runComposeUiTest {
            // 4. M13 Bot management dialog
            setContent {
                SocialAppTheme(useCustomFont = false) {
                    net.nosial.socialapp.ui.BotManagementDialog(
                        account = fake,
                        botAddress = "helperbot@coffee.com",
                        onSaveFile = { _, _ -> "/tmp/key.sbkey" },
                        onDismiss = {},
                        onToast = {},
                    )
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("/help").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Command").performTextInput("ping")
            onNodeWithText("Add command").performClick()
            waitUntil(timeoutMillis = 5_000) { savedBotCmd == "ping" }
        }

        runComposeUiTest {
            // 5. M14 Report abuse dialog shows destination + evidence before sending
            setContent {
                SocialAppTheme(useCustomFont = false) {
                    net.nosial.socialapp.ui.ReportAbuseDialog(
                        targetLabel = "spammer@teapot.com",
                        destinationServer = "coffee.com",
                        evidenceSummary = "Selected chat message",
                        onDismiss = {},
                        onSubmit = { reason, note -> submittedReport = "$reason:$note" },
                        onToast = {},
                    )
                }
            }
            onNodeWithText("Destination server: coffee.com").assertIsDisplayed()
            onNodeWithText("Evidence sent: Selected chat message").assertIsDisplayed()
            onNodeWithText("Submit report").performClick()
            waitUntil(timeoutMillis = 5_000) { submittedReport == "spam:" }
        }

        runComposeUiTest {
            // 6. M14 Admin console requires confirmation before destructive/broadcast actions
            setContent {
                SocialAppTheme(useCustomFont = false) {
                    net.nosial.socialapp.ui.AdminConsolePane(
                        account = fake,
                        onBack = null,
                        onToast = {},
                    )
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("coffee.com").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Title").performScrollTo().performTextInput("Maintenance")
            onNodeWithText("Message").performScrollTo().performTextInput("Soon")
            onNodeWithText("Send announcement").performScrollTo().performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Confirm administrative action").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Confirm").performClick()
            waitUntil(timeoutMillis = 5_000) { confirmedAnnounce }
            onNodeWithText("Reports").performScrollTo().performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Review reports").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Review reports").performScrollTo().performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Repeated links").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("user@coffee.com").assertExists()
            onNodeWithText("Done").performClick()
        }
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
        val hidden = net.nosial.socialapp.ui.buildInlineMarkupString(
            nodes = listOf(spoiler),
            primary = androidx.compose.ui.graphics.Color(0xFFE93D82),
            revealSpoilers = false,
            onLinkClick = {},
        )
        val hiddenColor = androidx.compose.ui.graphics.Color(0xFF3A3A3A)
        assertTrue(hidden.spanStyles.all { it.item.color == hiddenColor })
        assertTrue(hidden.getLinkAnnotations(0, hidden.length).isEmpty())

        val revealed = net.nosial.socialapp.ui.buildInlineMarkupString(
            nodes = listOf(spoiler),
            primary = androidx.compose.ui.graphics.Color(0xFFE93D82),
            revealSpoilers = true,
            onLinkClick = {},
        )
        assertTrue(revealed.spanStyles.any { it.item.color == androidx.compose.ui.graphics.Color(0xFFFF7B7B) })
        assertEquals(1, revealed.getLinkAnnotations(0, revealed.length).size)
        assertEquals("0 B", net.nosial.socialapp.ui.formatBytes(-42L))
    }

    @Test
    fun notificationTapDoesNotBypassLockOnKeychainAccount() {
        val root = Files.createTempDirectory("socialapp-lock-route-").toFile()
        try {
            val store = AccountStore(root.path) { FakeKeychain() }
            val slot = store.registerAccount("alice@coffee.com")
            val sess = store.sessionFor(slot.slotId)
            val key = sess.newKey()!!
            sess.save("sealed".encodeToByteArray(), key, inKeychain = true)
            assertFalse(sess.needsPassphrase())

            val state = AppState(store = store, initialAccount = null).apply {
                activeSlotId = null
                preferredSlotId = slot.slotId
                lockedSlotId = slot.slotId
                openSaved = false
            }
            state.routeFromNotification(
                NotificationTapTarget(accountSlotId = slot.slotId, tab = 0, chatId = "c-1"),
            )
            assertFalse(state.openSaved, "Notification tap must not auto-unlock a locked account")
        } finally {
            root.deleteRecursively()
        }
    }
}
