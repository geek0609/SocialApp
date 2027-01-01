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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.model.SocialBackend
import net.nosial.socialapp.model.defaultBackend
import net.nosial.socialapp.platform.AccountPrefs
import net.nosial.socialapp.platform.AccountStore
import net.nosial.socialapp.platform.DeviceSession
import net.nosial.socialapp.platform.NotificationTapTarget
import net.nosial.socialapp.platform.PlatformEnv
import net.nosial.socialapp.platform.PlatformNotifications
import net.nosial.socialapp.theme.AppUiSettings
import net.nosial.socialapp.theme.SocialAppTheme
import net.nosial.socialapp.theme.SocialColors
import net.nosial.socialapp.ui.AccessScreen
import net.nosial.socialapp.ui.ExternalFileHost
import net.nosial.socialapp.ui.SocialShell

data class PendingExternalFile(
    val name: String,
    val bytes: ByteArray,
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

    var session by mutableStateOf(initialSession)
    var activeSlotId by mutableStateOf(initialSlotId)
    var preferredSlotId by mutableStateOf(initialSlotId)
    var startInSignIn by mutableStateOf(false)
    var account by mutableStateOf(initialAccount)
    var signOutWarning by mutableStateOf<String?>(null)
    var notice by mutableStateOf<String?>(null)
    var pendingRoute by mutableStateOf<NotificationTapTarget?>(null)
    var pendingExternalFile by mutableStateOf<PendingExternalFile?>(null)
    var resumeTick by mutableIntStateOf(0)

    fun openExternalFile(name: String, bytes: ByteArray) {
        pendingExternalFile = PendingExternalFile(name, bytes)
    }

    /** Whether to open the saved session right away; not after signing out or locking. */
    var openSaved by mutableStateOf(true)

    fun routeFromNotification(target: NotificationTapTarget) {
        pendingRoute = target
        val slot = target.accountSlotId
        if (slot.isNotBlank() && slot != activeSlotId && store != null) {
            val open = account
            val curSession = session
            if (open != null) {
                CoroutineScope(Dispatchers.Default).launch {
                    runCatching { curSession.syncIfRenewed(open) }
                    runCatching { open.disconnect() }
                }
            }
            store.setActiveSlot(slot)
            session = store.sessionFor(slot)
            activeSlotId = null
            preferredSlotId = slot
            startInSignIn = false
            openSaved = !session.needsPassphrase()
            account = null
        }
    }

    fun notifyResumed() {
        resumeTick++
    }

    /** Disconnects without ending the server session. */
    fun close() {
        val open = account ?: return
        account = null
        CoroutineScope(Dispatchers.Default).launch { runCatching { open.disconnect() } }
    }
}

@Composable
fun SocialAppRoot(
    backend: SocialBackend = remember { defaultBackend() },
    initialAccount: SocialAccount? = null,
    initialTab: Int = 0,
    uiSettings: AppUiSettings = remember { AppUiSettings() },
    useCustomFont: Boolean = true,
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
                    state.signOutWarning = null
                    state.notice = notice
                    state.startInSignIn = false
                    state.account = account
                },
                onSlotAuthenticated = { account, slotId, slotSession, notice ->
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
            key(state.activeSlotId ?: current) {
                LaunchedEffect(current, prefs.keepDriveCopies) {
                    val directory = state.session.directoryPath()
                    try {
                        withContext(Dispatchers.IO) {
                            if (prefs.keepDriveCopies) current.enableLocalKeeper("$directory/kept-files")
                            else current.disableLocalKeeper()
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
                                    runCatching { curSession.syncIfRenewed(open) }
                                    runCatching { open.disconnect() }
                                }
                            }
                            if (activeStore != null) {
                                activeStore.setActiveSlot(targetSlotId)
                                state.session = activeStore.sessionFor(targetSlotId)
                            }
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
                                    runCatching { curSession.syncIfRenewed(open) }
                                    runCatching { open.disconnect() }
                                }
                            }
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
                                    runCatching { curSession.syncIfRenewed(open) }
                                    runCatching { open.disconnect() }
                                }
                            }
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
                                        runCatching { open.setPushEndpoint(null) }
                                    }
                                    runCatching { open.disconnect() }
                                }
                            }
                            withContext(Dispatchers.Default) {
                                if (!slot.isNullOrBlank()) {
                                    runCatching { PlatformNotifications.unregisterPush(slot) }
                                    runCatching { PlatformNotifications.cancelAllForAccount(slot) }
                                }
                                if (activeStore != null && slot != null) {
                                    runCatching { activeStore.forgetAccount(slot, eraseLocalData = true) }
                                } else {
                                    runCatching { curSession.forget() }
                                    runCatching { curSession.deleteKey() }
                                }
                            }
                            val nextSlot = activeStore?.activeSlotId()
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
                        scope.launch {
                            if (activeStore != null && result.newAddress.isNotBlank()) {
                                val newSlot = withContext(Dispatchers.Default) {
                                    val registered = activeStore.registerAccount(result.newAddress)
                                    val newSess = activeStore.sessionFor(registered.slotId)
                                    runCatching { newSess.syncIfRenewed(result.account) }
                                    if (oldSlot != null && oldSlot != registered.slotId) {
                                        val oldPrefs = activeStore.prefsFor(oldSlot)
                                        activeStore.savePrefs(registered.slotId, oldPrefs)
                                        runCatching { activeStore.forgetAccount(oldSlot, eraseLocalData = false) }
                                    }
                                    registered
                                }
                                state.activeSlotId = newSlot.slotId
                                state.preferredSlotId = newSlot.slotId
                                state.session = activeStore.sessionFor(newSlot.slotId)
                            } else {
                                withContext(Dispatchers.Default) {
                                    runCatching { state.session.syncIfRenewed(result.account) }
                                }
                            }
                            state.notice = "Account active at ${result.newAddress}."
                            state.account = result.account
                        }
                    },
                    onSignedOut = { warning ->
                        val slot = state.activeSlotId
                        if (activeStore != null && slot != null) {
                            scope.launch(Dispatchers.Default) {
                                runCatching { activeStore.forgetAccount(slot, eraseLocalData = false) }
                            }
                        }
                        val nextSlot = activeStore?.activeSlotId()?.takeIf { it != slot }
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
