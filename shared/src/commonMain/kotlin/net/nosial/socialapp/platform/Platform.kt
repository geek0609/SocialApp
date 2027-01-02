package net.nosial.socialapp.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.PointerIcon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.nosial.socialapp.model.SocialAccount

data class PickedFile(
    val name: String,
    val bytes: ByteArray,
)

data class PickedFilePath(
    val name: String,
    val path: String,
    val size: Long,
    val temporary: Boolean = false,
)

/** The largest file the core can transfer. */
const val MAX_FILE_SIZE = 64 * 1024 * 1024

/** Longest side of a decoded image; Android refuses to draw bitmaps over about 100 MB. */
const val MAX_IMAGE_SIDE = 3072

/** Images with more pixels than this are not decoded. */
internal const val MAX_IMAGE_PIXELS = 120_000_000L

/** Keeps the key that seals the saved session, so that the user has nothing to type. */
interface DeviceKeychain {
    /** The kept key; null when there is none and [create] is off. Fails when the keychain can't be used. */
    fun key(create: Boolean): String?

    /** Removes the kept key for this directory when forgetting an account on this device. */
    fun delete() {}
}

/** The system's keychain, with a key for the sessions in [directory]. */
expect fun systemKeychain(directory: String): DeviceKeychain

/** The shortest passphrase that may seal a session. */
const val MIN_PASSPHRASE = 12

/** The session saved on this device, sealed under the [DeviceKeychain]'s key or, where there is none, a passphrase. */
expect class DeviceSession(directory: String, keychain: DeviceKeychain = systemKeychain(directory)) {
    fun directoryPath(): String

    fun exists(): Boolean

    /** Whether the saved session opens with a passphrase instead of the keychain's key. */
    fun needsPassphrase(): Boolean

    /** The keychain's key for the saved session. */
    fun savedKey(): String

    /** The keychain's key for a session to save, or null when the keychain can't be used. */
    fun newKey(): String?

    fun read(): ByteArray

    fun markUnlocked(bytes: ByteArray, password: String? = null)

    fun save(
        bytes: ByteArray,
        password: String? = null,
        sessionId: String? = null,
        generation: Long? = null,
        inKeychain: Boolean = false,
    )

    /** Whether the saved session is the one that is open. */
    fun isOpen(): Boolean

    /** Exports and saves the session of [account], unless the saved session changes while it is exported. */
    fun saveOpen(account: SocialAccount, password: String, inKeychain: Boolean): Boolean

    /** Saves the open session again once it was renewed. */
    fun syncIfRenewed(account: SocialAccount): Boolean

    fun forget()

    fun forgetCurrent()

    fun deleteKey()
}

data class AccountPrefs(
    val accentName: String = "Magenta",
    val idleTimeoutMinutes: Int = 0,
    val transport: String = "auto",
    val timeoutSecs: Int = 30,
    val proxyRemote: Boolean = false,
    val dnsServer: String = "",
    val notificationsEnabled: Boolean = true,
    val redactPreviews: Boolean = true,
    val pushEndpoint: String = "",
    val stayRunningInTray: Boolean = false,
    val keepDriveCopies: Boolean = false,
    val cacheLimitMb: Int = 256,
    val themeMode: String = "obsidian",
    val densityMode: String = "comfortable",
    val uiScalePercent: Int = 100,
) {
    fun toConnectionPrefs() = net.nosial.socialapp.model.ConnectionPrefs(
        transport = transport,
        timeoutSecs = timeoutSecs,
        proxyRemote = proxyRemote,
        dnsServer = dnsServer,
    )
}

enum class NotificationPermissionState {
    Granted,
    Denied,
    NotApplicable,
}

data class SystemNotificationRequest(
    val id: String,
    val channel: String,
    val accountSlotId: String,
    val accountAddress: String,
    val title: String,
    val body: String,
    val redacted: Boolean,
    val targetTab: Int = 1,
    val targetChatId: String = "",
    val targetNotificationId: String = "",
)

data class NotificationTapTarget(
    val accountSlotId: String,
    val tab: Int,
    val chatId: String = "",
    val notificationId: String = "",
)

expect object PlatformNotifications {
    fun permissionState(): NotificationPermissionState

    suspend fun requestPermission(): NotificationPermissionState

    fun show(request: SystemNotificationRequest)

    fun cancel(id: String)

    fun cancelAllForAccount(accountSlotId: String)

    fun configureBackgroundSync(enabled: Boolean, hasPushDistributor: Boolean)

    fun availablePushDistributors(): List<String>

    fun registerPushDistributor(distributor: String, accountSlotId: String): Boolean

    fun unregisterPush(accountSlotId: String)

    fun isTraySupported(): Boolean
}

data class TrafficLedger(
    val todaySent: Long = 0L,
    val todayReceived: Long = 0L,
    val allTimeSent: Long = 0L,
    val allTimeReceived: Long = 0L,
    val byServer: Map<String, Pair<Long, Long>> = emptyMap(),
)

data class SavedAccountSlot(
    val slotId: String,
    val address: String,
    val directory: String,
    val needsPassphrase: Boolean,
    val legacy: Boolean = false,
)

/** Manages isolated per-account directories, preferences, saved sessions and one-time legacy migration. */
expect class AccountStore(
    rootDirectory: String,
    keychainFactory: (String) -> DeviceKeychain = ::systemKeychain,
) {
    fun rootPath(): String

    fun slotIdFor(address: String): String

    fun directoryFor(address: String): String

    fun sessionFor(slotId: String): DeviceSession

    fun sessionForAddress(address: String): DeviceSession

    fun listAccounts(): List<SavedAccountSlot>

    fun activeSlotId(): String?

    fun setActiveSlot(slotId: String?)

    fun registerAccount(address: String): SavedAccountSlot

    fun prefsFor(slotId: String): AccountPrefs

    fun savePrefs(slotId: String, prefs: AccountPrefs)

    fun recordTraffic(slotId: String, profile: net.nosial.socialapp.model.AccountProfile): TrafficLedger

    fun trafficLedger(slotId: String): TrafficLedger

    /**
     * Migrates a legacy root-level session once into its own account directory, copies local history/state,
     * and verifies it reopens before clearing the legacy trigger file. Leaves the original intact on failure.
     */
    suspend fun migrateLegacy(
        legacyAccount: SocialAccount,
        secret: String,
        inKeychain: Boolean,
        dnsMocks: String,
        backend: net.nosial.socialapp.model.SocialBackend,
        prefs: net.nosial.socialapp.model.ConnectionPrefs = net.nosial.socialapp.model.ConnectionPrefs(),
    ): Pair<SavedAccountSlot, SocialAccount>

    /** Removes an account's saved session, OS key and optionally its isolated local data directory. */
    fun forgetAccount(slotId: String, eraseLocalData: Boolean = false)
}

enum class KeepResult {
    Saved,

    /** There is no keychain, or it wasn't wanted, and the passphrase is shorter than [MIN_PASSPHRASE]. */
    NeedsPassphrase,

    /** The saved session was removed or replaced in the meantime, so nothing was written. */
    Changed,
}

/** Saves the open session under the keychain's key, or under [passphrase] without [useKeychain] or a keychain. */
suspend fun DeviceSession.keep(
    account: SocialAccount,
    passphrase: String = "",
    useKeychain: Boolean = true,
): KeepResult = withContext(Dispatchers.Default) {
    val key = if (useKeychain) newKey() else null
    when {
        key == null && passphrase.length < MIN_PASSPHRASE -> KeepResult.NeedsPassphrase
        saveOpen(account, key ?: passphrase, inKeychain = key != null) -> KeepResult.Saved
        else -> KeepResult.Changed
    }
}

@Composable
expect fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit)

expect object PlatformEnv {
    val isDesktop: Boolean

    fun appDataDir(): String

    fun writeCacheFile(path: String, bytes: ByteArray)

    suspend fun pickFile(title: String = "Open file"): PickedFile?

    suspend fun pickFilePath(title: String = "Open file"): PickedFilePath?

    suspend fun saveFile(suggestedName: String, bytes: ByteArray): String?

    suspend fun saveFileFromPath(suggestedName: String, sourcePath: String): String?

    fun availableDiskBytes(path: String): Long

    fun discardTransferFile(path: String)

    fun tempTransferFile(prefix: String, suffix: String = ".part"): String

    /** Decodes an image, scaled down so that no side is longer than [maxSide]. */
    fun decodeImage(bytes: ByteArray, maxSide: Int = MAX_IMAGE_SIDE): ImageBitmap?

    fun formatTimestamp(millis: Long): String

    fun formatMarkupTime(millis: Long, style: String? = null): String

    fun horizontalResizePointer(): PointerIcon
}
