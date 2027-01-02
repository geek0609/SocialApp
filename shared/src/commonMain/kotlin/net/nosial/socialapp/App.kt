package net.nosial.socialapp

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.model.SocialBackend
import net.nosial.socialapp.model.defaultBackend
import net.nosial.socialapp.platform.AccountPrefs
import net.nosial.socialapp.platform.AccountStore
import net.nosial.socialapp.platform.DeviceSession
import net.nosial.socialapp.platform.KeepResult
import net.nosial.socialapp.platform.NotificationTapTarget
import net.nosial.socialapp.platform.PlatformEnv
import net.nosial.socialapp.platform.PlatformNotifications
import net.nosial.socialapp.platform.ignoreFailure
import net.nosial.socialapp.platform.keep
import net.nosial.socialapp.theme.AppDensityMode
import net.nosial.socialapp.theme.AppThemeMode
import net.nosial.socialapp.theme.AppUiSettings
import net.nosial.socialapp.theme.SocialAppTheme
import net.nosial.socialapp.theme.SocialColors
import net.nosial.socialapp.ui.auth.AccessScreen
import net.nosial.socialapp.ui.settings.ExternalFileHost
import net.nosial.socialapp.ui.shell.SocialShell

data class PendingExternalFile(
    val name: String,
    val bytes: ByteArray,
    val path: String? = null,
)

/** The signed-in account and its device session, kept outside the UI so Android can recreate its activity. */
@Stable
class AppState(
    initialSession: DeviceSession,
    initialAccount: SocialAccount? = null,
    val store: AccountStore? = null,
    initialSlotId: String? = null,
) {
    constructor(
        store: AccountStore,
        initialAccount: SocialAccount? = null,
    ) : this(
        initialSession = store.activeSlotId()?.let(store::sessionFor) ?: DeviceSession(store.rootPath()),
        initialAccount = initialAccount,
        store = store,
        initialSlotId = store.activeSlotId(),
    )

    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    var session by mutableStateOf(initialSession)
    var activeSlotId by mutableStateOf(initialSlotId)
    var preferredSlotId by mutableStateOf(initialSlotId)
    var lockedSlotId by mutableStateOf<String?>(null)
    var startInSignIn by mutableStateOf(false)
    var account by mutableStateOf(initialAccount)
    var signOutWarning by mutableStateOf<String?>(null)
    var notice by mutableStateOf<String?>(null)
    var pendingRoute by mutableStateOf<NotificationTapTarget?>(null)
    var pendingExternalFile by mutableStateOf<PendingExternalFile?>(null)
    var resumeTick by mutableIntStateOf(0)

    fun openExternalFile(name: String, bytes: ByteArray, path: String? = null) {
        pendingExternalFile = PendingExternalFile(name, bytes, path)
    }

    /** Whether to open the saved session right away; not after signing out or locking. */
    var openSaved by mutableStateOf(true)

    fun routeFromNotification(target: NotificationTapTarget) {
        pendingRoute = target
        val slot = target.accountSlotId
        if (slot.isNotBlank() && slot != activeSlotId && store != null) {
            val wasLocked = account == null && lockedSlotId != null
            val open = account
            val curSession = session
            if (open != null) {
                backgroundScope.launch {
                    ignoreFailure { curSession.syncIfRenewed(open) }
                    ignoreFailure { open.disconnect() }
                }
            }
            store.setActiveSlot(slot)
            session = store.sessionFor(slot)
            activeSlotId = null
            preferredSlotId = slot
            startInSignIn = false
            openSaved = !wasLocked && slot != lockedSlotId && !session.needsPassphrase()
            account = null
        }
    }

    fun notifyResumed() {
        resumeTick++
    }

    /** Disconnects without ending the server session. */
    fun close() {
        val open = account ?: return
        val curSession = session
        account = null
        backgroundScope.launch {
            ignoreFailure { curSession.syncIfRenewed(open) }
            ignoreFailure { open.disconnect() }
        }
    }

    /** Syncs any renewed session and disconnects before process shutdown. */
    suspend fun closeAndWait() {
        val open = account ?: return
        val curSession = session
        account = null
        withContext(Dispatchers.Default) {
            ignoreFailure { curSession.syncIfRenewed(open) }
            ignoreFailure { open.disconnect() }
        }
    }
}

@Composable
fun SocialAppRoot(
    backend: SocialBackend = remember { defaultBackend() },
    initialAccount: SocialAccount? = null,
    initialTab: Int = 0,
    uiSettings: AppUiSettings = remember { AppUiSettings() },
    useCustomFont: Boolean = true,
    desktopWorkspace: Boolean = false,
    session: DeviceSession? = null,
    store: AccountStore? = null,
    idleCheckIntervalMs: Long = 15_000L,
    idleTimeoutOverrideMs: Long? = null,
    onStayRunningInTrayChange: ((Boolean) -> Unit)? = null,
    state: AppState = remember {
        when {
            store != null -> AppState(store = store, initialAccount = initialAccount)
            session != null -> AppState(initialSession = session, initialAccount = initialAccount)
            else -> AppState(store = AccountStore(PlatformEnv.appDataDir()), initialAccount = initialAccount)
        }
    },
) {
    val scope = rememberCoroutineScope()
    val activeStore = state.store
    var prefs by remember(state.activeSlotId, activeStore) {
        mutableStateOf(
            if (activeStore != null && state.activeSlotId != null) {
                activeStore.prefsFor(state.activeSlotId!!)
            } else {
                AccountPrefs()
            },
        )
    }

    LaunchedEffect(state.activeSlotId, activeStore) {
        if (activeStore != null && state.activeSlotId != null) {
            val loaded = withContext(Dispatchers.Default) { activeStore.prefsFor(state.activeSlotId!!) }
            prefs = loaded
            onStayRunningInTrayChange?.invoke(loaded.stayRunningInTray)
            val color = SocialColors.AccentPalette.firstOrNull { it.first == loaded.accentName }?.second
                ?: SocialColors.PinkAccent
            uiSettings.accent = color
            uiSettings.themeMode = AppThemeMode.fromId(loaded.themeMode)
            uiSettings.densityMode = AppDensityMode.fromId(loaded.densityMode)
            uiSettings.uiScalePercent = loaded.uiScalePercent.coerceIn(80, 150)
        } else {
            onStayRunningInTrayChange?.invoke(false)
        }
    }

    SocialAppTheme(settings = uiSettings, useCustomFont = useCustomFont) {
        val current = state.account
        if (current == null) {
            AccessScreen(
                backend = backend,
                session = state.session,
                store = activeStore,
                preferredSlotId = state.preferredSlotId,
                startInSignIn = state.startInSignIn,
                initialError = state.signOutWarning,
                openSaved = state.openSaved,
                onAuthenticated = { account, notice ->
                    state.lockedSlotId = null
                    state.signOutWarning = null
                    state.notice = notice
                    state.startInSignIn = false
                    state.account = account
                },
                onSlotAuthenticated = { account, slotId, slotSession, notice ->
                    state.lockedSlotId = null
                    state.signOutWarning = null
                    state.notice = notice
                    state.startInSignIn = false
                    state.activeSlotId = slotId
                    state.preferredSlotId = slotId
                    state.session = slotSession
                    state.account = account
                },
            )
        } else {
            key(state.activeSlotId, current) {
                LaunchedEffect(current, prefs.keepDriveCopies) {
                    val directory = state.session.directoryPath()
                    try {
                        withContext(Dispatchers.IO) {
                            if (prefs.keepDriveCopies) {
                                current.drive.enableLocalKeeper("$directory/kept-files")
                            } else {
                                current.drive.disableLocalKeeper()
                            }
                        }
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        state.notice = "Could not change local Drive copies. ${e.message.orEmpty()}"
                    }
                }
                SocialShell(
                    account = current,
                    backend = backend,
                    initialTab = initialTab,
                    desktopWorkspace = desktopWorkspace,
                    session = state.session,
                    store = activeStore,
                    activeSlotId = state.activeSlotId,
                    accountPrefs = prefs,
                    idleTimeoutMinutes = prefs.idleTimeoutMinutes,
                    idleCheckIntervalMs = idleCheckIntervalMs,
                    idleTimeoutOverrideMs = idleTimeoutOverrideMs,
                    notice = state.notice,
                    onNoticeShown = { state.notice = null },
                    pendingRoute = state.pendingRoute,
                    onConsumedRoute = { state.pendingRoute = null },
                    resumeTick = state.resumeTick,
                    onPrefsChange = { updated ->
                        prefs = updated
                        uiSettings.themeMode = AppThemeMode.fromId(updated.themeMode)
                        uiSettings.densityMode = AppDensityMode.fromId(updated.densityMode)
                        uiSettings.uiScalePercent = updated.uiScalePercent.coerceIn(80, 150)
                        onStayRunningInTrayChange?.invoke(updated.stayRunningInTray)
                        val slot = state.activeSlotId
                        if (activeStore != null && slot != null) {
                            scope.launch(Dispatchers.Default) { activeStore.savePrefs(slot, updated) }
                        }
                    },
                    onAccentChange = { name, color ->
                        uiSettings.accent = color
                        val slot = state.activeSlotId
                        if (activeStore != null && slot != null) {
                            val updated = prefs.copy(accentName = name)
                            prefs = updated
                            scope.launch(Dispatchers.Default) { activeStore.savePrefs(slot, updated) }
                        }
                    },
                    onIdleTimeoutChange = { minutes ->
                        val updated = prefs.copy(idleTimeoutMinutes = minutes)
                        prefs = updated
                        val slot = state.activeSlotId
                        if (activeStore != null && slot != null) {
                            scope.launch(Dispatchers.Default) { activeStore.savePrefs(slot, updated) }
                        }
                    },
                    onSwitchAccount = { targetSlotId ->
                        val open = state.account
                        val curSession = state.session
                        scope.launch {
                            if (open != null) {
                                withContext(Dispatchers.Default) {
                                    ignoreFailure { curSession.syncIfRenewed(open) }
                                    ignoreFailure { open.disconnect() }
                                }
                            }
                            if (activeStore != null) {
                                activeStore.setActiveSlot(targetSlotId)
                                state.session = activeStore.sessionFor(targetSlotId)
                            }
                            state.lockedSlotId = null
                            state.activeSlotId = null
                            state.preferredSlotId = targetSlotId
                            state.startInSignIn = false
                            state.signOutWarning = null
                            state.notice = null
                            state.openSaved = true
                            state.account = null
                        }
                    },
                    onAddAccount = {
                        val open = state.account
                        val curSession = state.session
                        scope.launch {
                            if (open != null) {
                                withContext(Dispatchers.Default) {
                                    ignoreFailure { curSession.syncIfRenewed(open) }
                                    ignoreFailure { open.disconnect() }
                                }
                            }
                            state.lockedSlotId = null
                            state.activeSlotId = null
                            state.startInSignIn = true
                            state.signOutWarning = null
                            state.notice = null
                            state.openSaved = false
                            state.account = null
                        }
                    },
                    onLock = { message ->
                        val open = state.account
                        val curSession = state.session
                        val lockedSlot = state.activeSlotId
                        scope.launch {
                            if (open != null) {
                                withContext(Dispatchers.Default) {
                                    ignoreFailure { curSession.syncIfRenewed(open) }
                                    ignoreFailure { open.disconnect() }
                                }
                            }
                            state.lockedSlotId = lockedSlot ?: ""
                            state.preferredSlotId = lockedSlot
                            state.activeSlotId = null
                            state.startInSignIn = false
                            state.signOutWarning = message
                            state.notice = null
                            state.openSaved = false
                            state.account = null
                        }
                    },
                    onForgetDevice = {
                        val open = state.account
                        val curSession = state.session
                        val slot = state.activeSlotId
                        scope.launch {
                            if (open != null) {
                                withContext(Dispatchers.Default) {
                                    if (prefs.pushEndpoint.isNotBlank()) {
                                        ignoreFailure { open.notifications.setPushEndpoint(null) }
                                    }
                                    ignoreFailure { open.disconnect() }
                                }
                            }
                            withContext(Dispatchers.Default) {
                                if (!slot.isNullOrBlank()) {
                                    ignoreFailure { PlatformNotifications.unregisterPush(slot) }
                                    ignoreFailure { PlatformNotifications.cancelAllForAccount(slot) }
                                }
                                if (activeStore != null && slot != null) {
                                    ignoreFailure { activeStore.forgetAccount(slot, eraseLocalData = true) }
                                } else {
                                    ignoreFailure { curSession.forget() }
                                    ignoreFailure { curSession.deleteKey() }
                                }
                            }
                            val nextSlot = activeStore?.activeSlotId()
                            state.lockedSlotId = null
                            state.activeSlotId = null
                            state.preferredSlotId = nextSlot
                            if (activeStore != null && nextSlot != null) {
                                state.session = activeStore.sessionFor(nextSlot)
                            }
                            state.startInSignIn = nextSlot == null
                            state.signOutWarning = "Removed this account’s saved session and local data from this device."
                            state.notice = null
                            state.openSaved = false
                            state.account = null
                        }
                    },
                    onAccountTransitioned = { result ->
                        val oldSlot = state.activeSlotId
                        val oldSession = state.session
                        scope.launch {
                            val saveHint = if (activeStore != null && result.newAddress.isNotBlank()) {
                                val targetId = activeStore.slotIdFor(result.newAddress)
                                val sameSlot = oldSlot != null && oldSlot == targetId
                                val (newSlot, persisted) = withContext(Dispatchers.Default) {
                                    val registered = activeStore.registerAccount(result.newAddress)
                                    val newSess = activeStore.sessionFor(registered.slotId)
                                    val saved = if (sameSlot && newSess.isOpen()) {
                                        runCatching { newSess.syncIfRenewed(result.account) }.getOrDefault(false)
                                    } else if (!oldSession.needsPassphrase()) {
                                        runCatching {
                                            newSess.keep(result.account, "", useKeychain = true) == KeepResult.Saved
                                        }.getOrDefault(false)
                                    } else {
                                        false
                                    }
                                    if (oldSlot != null && oldSlot != registered.slotId) {
                                        val oldPrefs = activeStore.prefsFor(oldSlot)
                                        activeStore.savePrefs(registered.slotId, oldPrefs)
                                        ignoreFailure { activeStore.forgetAccount(oldSlot, eraseLocalData = false) }
                                    }
                                    registered to saved
                                }
                                state.activeSlotId = newSlot.slotId
                                state.preferredSlotId = newSlot.slotId
                                state.session = activeStore.sessionFor(newSlot.slotId)
                                if (persisted) null else "Save this session in More › Settings."
                            } else {
                                val persisted = withContext(Dispatchers.Default) {
                                    if (oldSession.isOpen()) {
                                        runCatching { oldSession.syncIfRenewed(result.account) }.getOrDefault(false)
                                    } else if (!oldSession.needsPassphrase()) {
                                        runCatching {
                                            oldSession.keep(result.account, "", useKeychain = true) == KeepResult.Saved
                                        }.getOrDefault(false)
                                    } else {
                                        false
                                    }
                                }
                                if (persisted) null else "Save this session in More › Settings."
                            }
                            state.lockedSlotId = null
                            state.notice = listOfNotNull(
                                "Account active at ${result.newAddress}.",
                                saveHint,
                            ).joinToString(" ")
                            state.account = result.account
                        }
                    },
                    onSignedOut = { warning ->
                        val slot = state.activeSlotId
                        scope.launch {
                            if (activeStore != null && slot != null) {
                                withContext(Dispatchers.Default) {
                                    ignoreFailure { activeStore.forgetAccount(slot, eraseLocalData = false) }
                                }
                            }
                            val nextSlot = activeStore?.activeSlotId()?.takeIf { it != slot }
                            state.lockedSlotId = null
                            state.activeSlotId = null
                            state.preferredSlotId = nextSlot
                            if (activeStore != null && nextSlot != null) {
                                state.session = activeStore.sessionFor(nextSlot)
                            }
                            state.startInSignIn = false
                            state.signOutWarning = warning
                            state.notice = null
                            state.openSaved = false
                            state.account = null
                        }
                    },
                )
            }
        }
        ExternalFileHost(
            pending = state.pendingExternalFile,
            account = state.account,
            backend = backend,
            onDone = { state.pendingExternalFile = null },
            onToast = { state.notice = it },
        )
    }
}
