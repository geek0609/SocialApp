package net.nosial.socialapp.model

data class RegistrationResult(
    val key: ByteArray,
    val recovery: String,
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

data class ProfileValue(
    val field: String,
    val value: String,
    val visibility: String,
    val present: Boolean,
)

data class DeviceInfo(
    val fingerprint: String,
    val added: Long,
    val current: Boolean,
)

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

data class KeyFileInspection(
    val kind: String,
    val address: String,
    val locked: Boolean,
    val isSession: Boolean,
    val fingerprint: String,
)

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

interface PendingLinkHandle {
    val code: String
    val safetyCode: String
    val createdAtMs: Long

    suspend fun pollAndConnect(answer: AnswerQuestion = { null }): SocialAccount?

    suspend fun cancel()
}

interface ProfileApi {
    fun summary(): AccountProfile

    suspend fun values(): List<ProfileValue> = error("Profile unavailable")

    suspend fun saveValue(original: ProfileValue, value: String, audience: String): Unit =
        error("Profile unavailable")

    suspend fun deleteValue(name: String): Unit = error("Profile unavailable")

    suspend fun image(): ByteArray? = null

    suspend fun setImage(bytes: ByteArray?): Unit = error("Pictures unavailable")

    suspend fun setDiscoverable(discoverable: Boolean) {}

    suspend fun resolveSocialLink(text: String): String = error("Link lookup unavailable")
}

interface SecurityApi {
    suspend fun serverDetails(): ServerDetails = ServerDetails(
        domain = "",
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

    suspend fun devices(): List<DeviceInfo> = emptyList()

    suspend fun revokeDevice(fingerprint: String, key: ByteArray, password: String, compromised: Boolean) {}
}

interface RecoveryApi {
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

    suspend fun preview(code: String): RecoveryPreview = error("Recovery preview unavailable")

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
}

private object DefaultSecurityApi : SecurityApi

private object DefaultRecoveryApi : RecoveryApi

interface SocialAccount {
    val chats: ChatApi get() = DefaultChatApi
    val mail: MailApi get() = DefaultMailApi
    val boards: BoardApi get() = DefaultBoardApi
    val spaces: SpaceApi get() = DefaultSpaceApi
    val drive: DriveApi get() = DefaultDriveApi
    val contacts: ContactApi get() = DefaultContactApi
    val profile: ProfileApi
    val notifications: NotificationApi get() = DefaultNotificationApi
    val security: SecurityApi get() = DefaultSecurityApi
    val recovery: RecoveryApi get() = DefaultRecoveryApi
    val calls: CallApi get() = DefaultCallApi
    val bots: BotApi get() = DefaultBotApi
    val backups: BackupApi get() = DefaultBackupApi
    val admin: AdminApi get() = DefaultAdminApi

    fun saveSession(password: String): ByteArray

    fun sessionId(): String

    fun connectionGeneration(): Long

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

    suspend fun disconnect()

    suspend fun signOut()
}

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
