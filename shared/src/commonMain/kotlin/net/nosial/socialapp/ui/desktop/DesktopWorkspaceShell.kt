package net.nosial.socialapp.ui.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.nosial.socialapp.model.AccountProfile
import net.nosial.socialapp.model.AccountTransitionResult
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.model.SocialBackend
import net.nosial.socialapp.model.SyncStatus
import net.nosial.socialapp.platform.AccountPrefs
import net.nosial.socialapp.platform.AccountStore
import net.nosial.socialapp.platform.DeviceSession
import net.nosial.socialapp.platform.PlatformEnv
import net.nosial.socialapp.platform.SavedAccountSlot
import net.nosial.socialapp.platform.TrafficLedger
import net.nosial.socialapp.theme.AppDensityMode
import net.nosial.socialapp.theme.AppThemeMode
import net.nosial.socialapp.theme.LocalAppUiSettings
import net.nosial.socialapp.theme.LocalSocialPalette
import net.nosial.socialapp.ui.admin.AdminConsolePane
import net.nosial.socialapp.ui.boards.BoardsTab
import net.nosial.socialapp.ui.chats.ChatsTab
import net.nosial.socialapp.ui.common.PortableFileInspectorHost
import net.nosial.socialapp.ui.common.pickFile
import net.nosial.socialapp.ui.more.BotsPane
import net.nosial.socialapp.ui.notifications.NotificationsPane

/** SocialDesktop-inspired workspace chrome for desktop windows, reusing all shared domain state holders. */
@Composable
internal fun DesktopWorkspaceShell(
    account: SocialAccount,
    backend: SocialBackend,
    initialTab: Int,
    session: DeviceSession,
    store: AccountStore?,
    activeSlotId: String?,
    profile: AccountProfile?,
    trafficLedger: TrafficLedger?,
    syncStatus: SyncStatus?,
    accountPrefs: AccountPrefs,
    chatRevision: Int,
    inboxRevision: Int,
    unreadNotifications: Int,
    pendingChatPeer: String?,
    onConsumedPendingChatPeer: () -> Unit,
    pendingChatId: String?,
    onConsumedPendingChatId: () -> Unit,
    pendingMailTo: String?,
    onConsumedPendingMailTo: () -> Unit,
    pendingNotificationId: String?,
    onConsumedPendingNotificationId: () -> Unit,
    onVisibleChatChange: (String?) -> Unit,
    onUnreadNotificationsChange: (Int) -> Unit,
    onRetryOutbox: () -> Unit,
    onReconcileHistory: () -> Unit,
    onPrefsChange: ((AccountPrefs) -> Unit)?,
    onAccentChange: ((String, Color) -> Unit)?,
    onSwitchAccount: ((String) -> Unit)?,
    onAddAccount: (() -> Unit)?,
    onLock: ((String?) -> Unit)?,
    onForgetDevice: (() -> Unit)?,
    onRefreshProfile: () -> Unit,
    onAccountTransitioned: ((AccountTransitionResult) -> Unit)?,
    onSignOut: () -> Unit,
    snackbar: SnackbarHostState,
    onToast: (String) -> Unit,
    onUserActivity: () -> Unit,
    onRequestChatPeer: (String) -> Unit,
    onRequestMailTo: (String) -> Unit,
    onRequestOpenChat: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val palette = LocalSocialPalette.current
    val uiSettings = LocalAppUiSettings.current

    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    var section by remember(initialTab) {
        mutableStateOf(
            when (initialTab) {
                0 -> DesktopSection.Chats
                1 -> DesktopSection.Inbox
                2 -> DesktopSection.Boards
                3 -> DesktopSection.Contacts
                else -> DesktopSection.Files
            },
        )
    }
    var previousSection by remember { mutableStateOf(DesktopSection.Inbox) }
    var settingsPage by remember { mutableStateOf<DesktopSettingsPage?>(null) }
    var showCommandPalette by remember { mutableStateOf(false) }
    var showNotificationsDialog by remember { mutableStateOf(false) }
    var showInfoPanel by remember { mutableStateOf(false) }
    var activeChatId by remember { mutableStateOf<String?>(null) }
    var adminAvailable by remember(account) { mutableStateOf(false) }
    var savedSlots by remember(store, activeSlotId) { mutableStateOf<List<SavedAccountSlot>>(emptyList()) }
    var portableBytes by remember { mutableStateOf<ByteArray?>(null) }

    LaunchedEffect(account) {
        adminAvailable = runCatching { account.admin.isAvailable() }.getOrDefault(false)
    }

    LaunchedEffect(store, activeSlotId) {
        savedSlots = if (store != null) {
            withContext(Dispatchers.Default) { runCatching { store.listAccounts() }.getOrDefault(emptyList()) }
        } else {
            emptyList()
        }
    }

    LaunchedEffect(pendingChatPeer, pendingChatId) {
        if (!pendingChatPeer.isNullOrBlank() || !pendingChatId.isNullOrBlank()) {
            settingsPage = null
            section = DesktopSection.Chats
        }
    }

    LaunchedEffect(pendingMailTo) {
        if (!pendingMailTo.isNullOrBlank()) {
            settingsPage = null
            section = DesktopSection.Inbox
        }
    }

    LaunchedEffect(pendingNotificationId) {
        if (!pendingNotificationId.isNullOrBlank()) {
            settingsPage = null
            section = DesktopSection.Inbox
        }
    }

    LaunchedEffect(section) {
        if (section != DesktopSection.Chats) {
            activeChatId = null
            onVisibleChatChange(null)
        }
    }

    fun navigateTo(target: DesktopSection) {
        settingsPage = null
        if (target != section) {
            previousSection = section
            section = target
        }
    }

    fun stepScale(delta: Int) {
        val next = uiSettings.stepUiScale(delta)
        onPrefsChange?.invoke(accountPrefs.copy(uiScalePercent = next))
        onToast("Interface scale: $next%")
    }

    fun resetScale() {
        val next = uiSettings.resetUiScale()
        onPrefsChange?.invoke(accountPrefs.copy(uiScalePercent = next))
        onToast("Interface scale reset to 100%")
    }

    val visibleSections = remember(adminAvailable) { DesktopSection.visibleFor(adminAvailable) }

    val commands = remember(visibleSections, uiSettings.themeMode, uiSettings.densityMode, onLock) {
        buildList {
            for (item in visibleSections) {
                add(
                    DesktopCommand(
                        id = "nav_${item.name}",
                        title = "Go to ${item.label}",
                        subtitle = "Switch workspace section",
                        shortcut = "Ctrl+${item.shortcutIndex}",
                        run = { navigateTo(item) },
                    ),
                )
            }
            add(
                DesktopCommand(
                    id = "settings_general",
                    title = "Open Settings",
                    subtitle = "Appearance, density, notifications, storage, diagnostics",
                    run = { settingsPage = DesktopSettingsPage.General },
                ),
            )
            add(
                DesktopCommand(
                    id = "settings_connection",
                    title = "Connection & data usage",
                    subtitle = "Transport, live bandwidth graph, and per-server usage",
                    run = { settingsPage = DesktopSettingsPage.Connection },
                ),
            )
            add(
                DesktopCommand(
                    id = "settings_diagnostics",
                    title = "Diagnostics & logs",
                    subtitle = "Export redacted client diagnostic bundle",
                    run = { settingsPage = DesktopSettingsPage.Diagnostics },
                ),
            )
            add(
                DesktopCommand(
                    id = "toggle_info",
                    title = "Toggle info panel",
                    subtitle = "Show or hide right-side conversation info column",
                    shortcut = "Ctrl+I",
                    run = { showInfoPanel = !showInfoPanel },
                ),
            )
            add(
                DesktopCommand(
                    id = "toggle_density",
                    title = "Switch density (${if (uiSettings.densityMode == AppDensityMode.Comfortable) "Compact" else "Comfortable"})",
                    subtitle = "Adjust spacing and row height",
                    run = {
                        val next = if (uiSettings.densityMode == AppDensityMode.Comfortable) {
                            AppDensityMode.Compact
                        } else {
                            AppDensityMode.Comfortable
                        }
                        uiSettings.densityMode = next
                        onPrefsChange?.invoke(accountPrefs.copy(densityMode = next.id))
                    },
                ),
            )
            for (mode in AppThemeMode.entries) {
                add(
                    DesktopCommand(
                        id = "theme_${mode.id}",
                        title = "Theme: ${mode.label}",
                        subtitle = "Switch desktop color theme",
                        run = {
                            uiSettings.themeMode = mode
                            onPrefsChange?.invoke(accountPrefs.copy(themeMode = mode.id))
                        },
                    ),
                )
            }
            add(
                DesktopCommand(
                    id = "zoom_in",
                    title = "Zoom in",
                    subtitle = "Increase interface scale",
                    shortcut = "Ctrl+=",
                    run = { stepScale(10) },
                ),
            )
            add(
                DesktopCommand(
                    id = "zoom_out",
                    title = "Zoom out",
                    subtitle = "Decrease interface scale",
                    shortcut = "Ctrl+-",
                    run = { stepScale(-10) },
                ),
            )
            if (onLock != null) {
                add(
                    DesktopCommand(
                        id = "lock_app",
                        title = "Lock SocialApp",
                        subtitle = "Keep session active on server and require unlock",
                        shortcut = "Ctrl+L",
                        run = { onLock(null) },
                    ),
                )
            }
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.surfaceBg)
            .testTag("desktop_workspace_shell")
            .onPreviewKeyEvent { event ->
                onUserActivity()
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val mod = event.isCtrlPressed || event.isMetaPressed
                when {
                    event.key == Key.Escape -> when {
                        showCommandPalette -> {
                            showCommandPalette = false
                            true
                        }
                        showNotificationsDialog -> {
                            showNotificationsDialog = false
                            true
                        }
                        settingsPage != null -> {
                            settingsPage = null
                            true
                        }
                        else -> false
                    }
                    mod && event.key == Key.K -> {
                        showCommandPalette = !showCommandPalette
                        true
                    }
                    mod && event.key == Key.F -> {
                        showCommandPalette = true
                        true
                    }
                    mod && event.key == Key.I -> {
                        showInfoPanel = !showInfoPanel
                        true
                    }
                    mod && event.key == Key.L && onLock != null -> {
                        onLock(null)
                        true
                    }
                    mod && event.key == Key.Tab -> {
                        navigateTo(previousSection)
                        true
                    }
                    mod && (event.key == Key.Equals || event.key == Key.Plus) -> {
                        stepScale(10)
                        true
                    }
                    mod && event.key == Key.Minus -> {
                        stepScale(-10)
                        true
                    }
                    mod && event.key == Key.Zero -> {
                        resetScale()
                        true
                    }
                    mod && event.key == Key.One -> {
                        navigateTo(DesktopSection.Inbox)
                        true
                    }
                    mod && event.key == Key.Two -> {
                        navigateTo(DesktopSection.Chats)
                        true
                    }
                    mod && event.key == Key.Three -> {
                        navigateTo(DesktopSection.Boards)
                        true
                    }
                    mod && event.key == Key.Four -> {
                        navigateTo(DesktopSection.Contacts)
                        true
                    }
                    mod && event.key == Key.Five -> {
                        navigateTo(DesktopSection.Files)
                        true
                    }
                    mod && event.key == Key.Six -> {
                        navigateTo(DesktopSection.Bots)
                        true
                    }
                    mod && event.key == Key.Seven && adminAvailable -> {
                        navigateTo(DesktopSection.Admin)
                        true
                    }
                    else -> false
                }
            },
    ) {
        val widthTier = DesktopWidthTier.of(maxWidth)

        Scaffold(
            containerColor = palette.surfaceBg,
            snackbarHost = { SnackbarHost(snackbar) },
        ) { innerPadding ->
            val activeSettings = settingsPage
            if (activeSettings != null) {
                Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                    DesktopSettingsOverlay(
                        initialPage = activeSettings,
                        account = account,
                        backend = backend,
                        session = session,
                        store = store,
                        profile = profile,
                        activeSlotId = activeSlotId,
                        trafficLedger = trafficLedger,
                        accountPrefs = accountPrefs,
                        onPrefsChange = onPrefsChange,
                        onAccentChange = onAccentChange,
                        onRefreshProfile = onRefreshProfile,
                        onAccountTransitioned = onAccountTransitioned,
                        onLock = onLock?.let { fn -> { fn(null) } },
                        onForgetDevice = onForgetDevice,
                        onSignOut = onSignOut,
                        onSaveFile = PlatformEnv::saveFile,
                        onBack = { settingsPage = null },
                        onToast = onToast,
                    )
                }
            } else {
                Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                    DesktopTopBar(
                        section = section,
                        sections = visibleSections,
                        unreadNotifications = unreadNotifications,
                        profile = profile,
                        savedSlots = savedSlots,
                        activeSlotId = activeSlotId,
                        widthTier = widthTier,
                        onSelectSection = ::navigateTo,
                        onOpenCommandPalette = { showCommandPalette = true },
                        onOpenSettings = { page -> settingsPage = page },
                        onSwitchAccount = onSwitchAccount,
                        onAddAccount = onAddAccount,
                        onLock = onLock?.let { fn -> { fn(null) } },
                        onSignOut = onSignOut,
                    )
                    HorizontalDivider(color = palette.divider)

                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        if (widthTier.showAccountRail) {
                            DesktopAccountRail(
                                profile = profile,
                                savedSlots = savedSlots,
                                activeSlotId = activeSlotId,
                                onSwitchAccount = onSwitchAccount,
                                onAddAccount = onAddAccount,
                                onOpenSettings = { settingsPage = DesktopSettingsPage.General },
                            )
                            VerticalDivider(color = palette.divider)
                        }

                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            when (section) {
                                DesktopSection.Inbox -> DesktopInboxPane(
                                    account = account,
                                    widthTier = widthTier,
                                    pendingComposeTo = pendingMailTo,
                                    onConsumedPendingCompose = onConsumedPendingMailTo,
                                    liveRevision = inboxRevision,
                                    unreadNotifications = unreadNotifications,
                                    pendingNotificationId = pendingNotificationId,
                                    onConsumedPendingNotification = onConsumedPendingNotificationId,
                                    onOpenChat = { chatId ->
                                        onRequestOpenChat(chatId)
                                        navigateTo(DesktopSection.Chats)
                                    },
                                    onUnreadNotificationsChange = onUnreadNotificationsChange,
                                    onToast = onToast,
                                )
                                DesktopSection.Chats -> Row(modifier = Modifier.fillMaxSize()) {
                                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                        ChatsTab(
                                            account = account,
                                            wide = widthTier.showSideBySideListAndDetail,
                                            accountAvatar = null,
                                            pendingPeer = pendingChatPeer,
                                            onConsumedPendingPeer = onConsumedPendingChatPeer,
                                            pendingChatId = pendingChatId,
                                            onConsumedPendingChatId = onConsumedPendingChatId,
                                            liveRevision = chatRevision,
                                            syncStatus = syncStatus,
                                            onVisibleChatChange = { id ->
                                                activeChatId = id
                                                onVisibleChatChange(id)
                                            },
                                            onRetryOutbox = onRetryOutbox,
                                            onReconcileHistory = onReconcileHistory,
                                            onToast = onToast,
                                        )
                                    }
                                    if (showInfoPanel && widthTier.showThirdInfoColumn) {
                                        VerticalDivider(color = palette.divider)
                                        DesktopChatInfoColumn(
                                            chatId = activeChatId,
                                            profile = profile,
                                            onClose = { showInfoPanel = false },
                                            onOpenFiles = { navigateTo(DesktopSection.Files) },
                                        )
                                    }
                                }
                                DesktopSection.Boards -> BoardsTab(
                                    account = account,
                                    wide = widthTier.showSideBySideListAndDetail,
                                    accountAvatar = null,
                                    onToast = onToast,
                                )
                                DesktopSection.Contacts -> DesktopContactsPane(
                                    account = account,
                                    widthTier = widthTier,
                                    onStartChat = { peer ->
                                        onRequestChatPeer(peer)
                                        navigateTo(DesktopSection.Chats)
                                    },
                                    onSendMail = { addr ->
                                        onRequestMailTo(addr)
                                        navigateTo(DesktopSection.Inbox)
                                    },
                                    onOpenBoards = { navigateTo(DesktopSection.Boards) },
                                    onOpenFiles = { navigateTo(DesktopSection.Files) },
                                    onToast = onToast,
                                )
                                DesktopSection.Files -> DesktopFilesPane(
                                    account = account,
                                    accountDirectory = session.directoryPath(),
                                    widthTier = widthTier,
                                    keepDriveCopies = accountPrefs.keepDriveCopies,
                                    onKeepDriveCopiesChange = { on -> onPrefsChange?.invoke(accountPrefs.copy(keepDriveCopies = on)) },
                                    cacheLimitMb = accountPrefs.cacheLimitMb,
                                    onCacheLimitMbChange = { mb -> onPrefsChange?.invoke(accountPrefs.copy(cacheLimitMb = mb)) },
                                    onOpenPortable = {
                                        scope.launch {
                                            val picked = pickFile("Open Socialbox file", onToast)
                                            if (picked != null) portableBytes = picked.bytes
                                        }
                                    },
                                    onToast = onToast,
                                )
                                DesktopSection.Bots -> BotsPane(
                                    account = account,
                                    onBack = null,
                                    onSaveFile = PlatformEnv::saveFile,
                                    onToast = onToast,
                                )
                                DesktopSection.Admin -> AdminConsolePane(
                                    account = account,
                                    onBack = null,
                                    onToast = onToast,
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = palette.divider)
                    DesktopStatusBar(
                        profile = profile,
                        syncStatus = syncStatus,
                        unreadNotifications = unreadNotifications,
                        uiScalePercent = uiSettings.uiScalePercent,
                        onOpenConnection = { settingsPage = DesktopSettingsPage.Connection },
                        onOpenNotifications = { showNotificationsDialog = true },
                    )
                }
            }
        }
    }

    if (showCommandPalette) {
        DesktopCommandPalette(commands = commands, onDismiss = { showCommandPalette = false })
    }

    if (showNotificationsDialog) {
        AlertDialog(
            onDismissRequest = { showNotificationsDialog = false },
            title = { Text("Notifications") },
            text = {
                Box(modifier = Modifier.fillMaxWidth().height(420.dp)) {
                    NotificationsPane(
                        account = account,
                        wide = false,
                        liveRevision = inboxRevision,
                        searchQuery = "",
                        selectedNotificationId = pendingNotificationId,
                        onConsumedNotificationId = onConsumedPendingNotificationId,
                        onOpenChat = { chatId ->
                            showNotificationsDialog = false
                            onRequestOpenChat(chatId)
                            navigateTo(DesktopSection.Chats)
                        },
                        onOpenLink = { link ->
                            clipboard.setText(AnnotatedString(link))
                            onToast("Copied link: $link")
                        },
                        onUnreadChanged = onUnreadNotificationsChange,
                        onToast = onToast,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showNotificationsDialog = false }) { Text("Close") }
            },
        )
    }

    PortableFileInspectorHost(
        pendingBytes = portableBytes,
        account = account,
        backend = backend,
        onDone = { portableBytes = null },
    )
}

@Composable
private fun DesktopChatInfoColumn(
    chatId: String?,
    profile: AccountProfile?,
    onClose: () -> Unit,
    onOpenFiles: () -> Unit,
) {
    val palette = LocalSocialPalette.current
    Column(
        modifier = Modifier
            .width(276.dp)
            .fillMaxHeight()
            .background(palette.barBg)
            .padding(14.dp)
            .testTag("desktop_chat_info_panel"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Text("Conversation info", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.weight(1f))
            TextButton(onClick = onClose) { Text("Hide") }
        }
        HorizontalDivider(color = palette.divider)
        if (chatId.isNullOrBlank()) {
            Text("Select a chat to inspect details, shared files, and conversation info.", color = palette.textMuted, fontSize = 12.5.sp)
        } else {
            Text(chatId, fontWeight = FontWeight.Medium, fontSize = 13.5.sp, color = palette.textPrimary)
            profile?.address?.takeIf { it.isNotBlank() }?.let { self ->
                Text("Signed in as $self", color = palette.textMuted, fontSize = 12.sp)
            }
            Spacer(Modifier.height(4.dp))
            TextButton(onClick = onOpenFiles) { Text("Open Drive files") }
        }
    }
}
