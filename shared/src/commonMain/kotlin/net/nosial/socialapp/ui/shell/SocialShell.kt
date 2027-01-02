package net.nosial.socialapp.ui.shell

import net.nosial.socialapp.ui.boards.BoardsTab
import net.nosial.socialapp.ui.chats.ChatsTab
import net.nosial.socialapp.ui.common.Avatar
import net.nosial.socialapp.ui.contacts.ContactsTab
import net.nosial.socialapp.ui.inbox.InboxTab
import net.nosial.socialapp.ui.more.MoreTab

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.time.TimeSource
import net.nosial.socialapp.platform.AccountPrefs
import net.nosial.socialapp.platform.AccountStore
import net.nosial.socialapp.platform.TrafficLedger
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.nosial.socialapp.model.AccountProfile
import net.nosial.socialapp.model.AccountTransitionResult
import net.nosial.socialapp.model.NotificationDeduplicator
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.model.SocialBackend
import net.nosial.socialapp.model.SyncStatus
import net.nosial.socialapp.platform.DeviceSession
import net.nosial.socialapp.platform.NotificationTapTarget
import net.nosial.socialapp.platform.PlatformNotifications
import net.nosial.socialapp.theme.LocalAppUiSettings
import net.nosial.socialapp.theme.SocialColors

private data class NavDest(
    val icon: ImageVector,
    val selectedIcon: ImageVector,
    val label: String,
)

private val Destinations = listOf(
    NavDest(Icons.Outlined.Forum, Icons.Filled.Forum, "Chats"),
    NavDest(Icons.Outlined.Inbox, Icons.Filled.Inbox, "Inbox"),
    NavDest(Icons.Outlined.GridView, Icons.Filled.GridView, "Boards"),
    NavDest(Icons.Outlined.Contacts, Icons.Filled.Contacts, "Contacts"),
    NavDest(Icons.Outlined.Menu, Icons.Filled.Menu, "More"),
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SocialShell(
    account: SocialAccount,
    backend: SocialBackend,
    initialTab: Int = 0,
    session: DeviceSession,
    store: AccountStore? = null,
    activeSlotId: String? = null,
    accountPrefs: AccountPrefs = AccountPrefs(),
    idleTimeoutMinutes: Int = 0,
    idleCheckIntervalMs: Long = 15_000L,
    idleTimeoutOverrideMs: Long? = null,
    notice: String? = null,
    onNoticeShown: () -> Unit = {},
    pendingRoute: NotificationTapTarget? = null,
    onConsumedRoute: () -> Unit = {},
    resumeTick: Int = 0,
    onPrefsChange: ((AccountPrefs) -> Unit)? = null,
    onAccentChange: ((String, Color) -> Unit)? = null,
    onIdleTimeoutChange: ((Int) -> Unit)? = null,
    onSwitchAccount: ((String) -> Unit)? = null,
    onAddAccount: (() -> Unit)? = null,
    onLock: ((String?) -> Unit)? = null,
    onForgetDevice: (() -> Unit)? = null,
    onAccountTransitioned: ((AccountTransitionResult) -> Unit)? = null,
    onSignedOut: (String?) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val uiSettings = LocalAppUiSettings.current

    var tab by remember { mutableIntStateOf(initialTab) }
    var profile by remember { mutableStateOf<AccountProfile?>(null) }
    var trafficLedger by remember { mutableStateOf<TrafficLedger?>(null) }
    var syncStatus by remember { mutableStateOf<SyncStatus?>(null) }
    var chatRevision by remember { mutableIntStateOf(0) }
    var inboxRevision by remember { mutableIntStateOf(0) }
    var unreadNotifications by remember { mutableIntStateOf(0) }
    var visibleChatId by remember { mutableStateOf<String?>(null) }
    var signingOut by remember { mutableStateOf(false) }
    var showAccountSheet by remember { mutableStateOf(false) }
    var lastActivity by remember { mutableStateOf(TimeSource.Monotonic.markNow()) }
    val deduplicator = remember(account) { NotificationDeduplicator() }

    var pendingChatPeer by remember { mutableStateOf<String?>(null) }
    var pendingChatId by remember { mutableStateOf<String?>(null) }
    var pendingMailTo by remember { mutableStateOf<String?>(null) }
    var pendingNotificationId by remember { mutableStateOf<String?>(null) }
    val latestAccountPrefs by rememberUpdatedState(accountPrefs)
    val latestActiveSlotId by rememberUpdatedState(activeSlotId)

    suspend fun refreshNotificationsAndDeliver(syncRemote: Boolean) {
        val stacks = runCatching {
            if (syncRemote) account.notifications.sync() else account.notifications.stacks()
        }.getOrDefault(emptyList())
        val alerts = runCatching { account.notifications.alerts(sync = syncRemote) }.getOrDefault(emptyList())
        val fallbackUnread = stacks.sumOf { it.unreadCount } + alerts.size
        unreadNotifications = runCatching { account.notifications.unreadCount() }.getOrDefault(fallbackUnread)

        val mutedKeys = stacks.filter { it.muted }.map { it.key }.toSet()
        val combined = buildList {
            addAll(alerts)
            for (st in stacks) {
                if (!st.muted) addAll(st.entries)
            }
        }
        val currentPrefs = latestAccountPrefs
        val (toShow, toDismiss) = deduplicator.planDeliveries(
            items = combined,
            mutedKeys = mutedKeys,
            visibleChatId = if (tab == 0) visibleChatId else null,
            accountSlotId = latestActiveSlotId.orEmpty(),
            accountAddress = profile?.address.orEmpty(),
            notificationsEnabled = currentPrefs.notificationsEnabled,
            redactPreviews = currentPrefs.redactPreviews,
            accountLocked = false,
        )
        if (toDismiss.isNotEmpty()) {
            runCatching { account.notifications.dismissAlerts(toDismiss) }
        }
        for (req in toShow) {
            PlatformNotifications.show(req)
        }
    }

    fun refreshProfile() {
        runCatching { account.profile.summary() }.onSuccess { p ->
            profile = p
            val slot = latestActiveSlotId
            if (store != null && slot != null) {
                scope.launch(Dispatchers.Default) {
                    runCatching { store.recordTraffic(slot, p) }.onSuccess { trafficLedger = it }
                }
            }
        }
    }

    LaunchedEffect(account) {
        refreshProfile()
        runCatching { account.syncStatus() }.onSuccess { syncStatus = it }
        refreshNotificationsAndDeliver(syncRemote = true)
        val currentPrefs = latestAccountPrefs
        PlatformNotifications.configureBackgroundSync(
            enabled = currentPrefs.notificationsEnabled,
            hasPushDistributor = currentPrefs.pushEndpoint.isNotBlank(),
        )
    }

    LaunchedEffect(resumeTick) {
        if (resumeTick > 0) {
            chatRevision++
            inboxRevision++
            refreshNotificationsAndDeliver(syncRemote = true)
        }
    }

    LaunchedEffect(pendingRoute, activeSlotId) {
        val route = pendingRoute ?: return@LaunchedEffect
        if (route.accountSlotId.isNotBlank() && activeSlotId != null && route.accountSlotId != activeSlotId) {
            return@LaunchedEffect
        }
        tab = route.tab.coerceIn(0, Destinations.lastIndex)
        if (route.chatId.isNotBlank()) {
            pendingChatId = route.chatId
        }
        if (route.notificationId.isNotBlank()) {
            pendingNotificationId = route.notificationId
        }
        onConsumedRoute()
    }

    // Account-scoped live update follower backed by Keeper's durable delta hub (replaces 8s polling).
    LaunchedEffect(account) {
        var seq = 0L
        while (true) {
            val deltas = runCatching { account.waitUpdates(seq, 20_000) }.getOrNull()
            if (deltas == null) {
                delay(2_000)
                continue
            }
            if (deltas.isNotEmpty()) {
                seq = maxOf(seq, deltas.maxOf { it.seq })
                var touchChats = false
                var touchInbox = false
                var touchAlerts = false
                var touchProfile = false
                for (delta in deltas) {
                    when (delta.kind) {
                        "direct", "space", "outbox" -> touchChats = true
                        "alerts" -> {
                            touchAlerts = true
                            touchInbox = true
                        }
                        "inbox" -> touchInbox = true
                        "account" -> touchProfile = true
                        "reset", "resync" -> {
                            touchChats = true
                            touchInbox = true
                            touchAlerts = true
                            touchProfile = true
                        }
                    }
                }
                if (touchChats) chatRevision++
                if (touchInbox) inboxRevision++
                if (touchAlerts || touchInbox) refreshNotificationsAndDeliver(syncRemote = false)
                if (touchProfile) refreshProfile()
            } else {
                // Keep empty-returning fakes from tight-looping while still responsive to real streams.
                delay(1_000)
            }
            runCatching { account.syncStatus() }.onSuccess { syncStatus = it }
        }
    }

    LaunchedEffect(notice) {
        if (notice != null) {
            snackbar.showSnackbar(notice, withDismissAction = true, duration = SnackbarDuration.Long)
            onNoticeShown()
        }
    }

    LaunchedEffect(account, session) {
        var failed = false
        while (true) {
            withContext(Dispatchers.Default) { runCatching { session.syncIfRenewed(account) } }
                .onSuccess { failed = false }
                .onFailure {
                    if (!failed) {
                        scope.launch { snackbar.showSnackbar("Could not update the saved session. You may have to sign in again next time.") }
                    }
                    failed = true
                }
            delay(30_000)
        }
    }

    LaunchedEffect(idleTimeoutMinutes, idleTimeoutOverrideMs, idleCheckIntervalMs) {
        val timeoutMs = idleTimeoutOverrideMs
            ?: if (idleTimeoutMinutes > 0) idleTimeoutMinutes * 60_000L else null
        if (timeoutMs != null && onLock != null) {
            lastActivity = TimeSource.Monotonic.markNow()
            while (true) {
                delay(idleCheckIntervalMs.coerceAtLeast(20L))
                if (lastActivity.elapsedNow().inWholeMilliseconds >= timeoutMs) {
                    val label = if (idleTimeoutMinutes > 0) {
                        "Locked after $idleTimeoutMinutes min of inactivity."
                    } else {
                        "Account locked due to inactivity."
                    }
                    onLock(label)
                    break
                }
            }
        }
    }

    fun showToast(msg: String) {
        scope.launch { snackbar.showSnackbar(msg) }
    }

    fun doSignOut() {
        if (signingOut) return
        signingOut = true
        scope.launch {
            val currentPrefs = latestAccountPrefs
            if (currentPrefs.pushEndpoint.isNotBlank()) {
                runCatching { account.notifications.setPushEndpoint(null) }
                onPrefsChange?.invoke(currentPrefs.copy(pushEndpoint = ""))
            }
            val slot = latestActiveSlotId
            val removed = withContext(Dispatchers.Default) {
                if (!slot.isNullOrBlank()) {
                    runCatching { PlatformNotifications.unregisterPush(slot) }
                    runCatching { PlatformNotifications.cancelAllForAccount(slot) }
                }
                runCatching { session.forgetCurrent() }.isSuccess
            }
            val revoked = runCatching { account.signOut() }.isSuccess
            val warning = buildList {
                if (!removed) add("Could not remove the saved session from this device.")
                if (!revoked) add("Server sign-out was not confirmed.")
            }
            onSignedOut(warning.joinToString(" ").ifEmpty { null })
        }
    }

    val accountAvatarButton: @Composable () -> Unit = {
        val addr = profile?.address?.takeIf { it.isNotBlank() } ?: "ME"
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .clickable { showAccountSheet = true }
                .padding(4.dp)
                .testTag("profile_avatar_button"),
        ) {
            Avatar(name = addr, size = 34.dp, isSelf = true)
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .onPreviewKeyEvent {
                lastActivity = TimeSource.Monotonic.markNow()
                false
            }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial)
                        lastActivity = TimeSource.Monotonic.markNow()
                    }
                }
            },
    ) {
        val wide = maxWidth >= 840.dp
        val mobileAvatarSlot: (@Composable () -> Unit)? = if (wide) null else accountAvatarButton

        val content: @Composable () -> Unit = {
            when (tab) {
                0 -> ChatsTab(
                    account = account,
                    wide = wide,
                    accountAvatar = mobileAvatarSlot,
                    pendingPeer = pendingChatPeer,
                    onConsumedPendingPeer = { pendingChatPeer = null },
                    pendingChatId = pendingChatId,
                    onConsumedPendingChatId = { pendingChatId = null },
                    liveRevision = chatRevision,
                    syncStatus = syncStatus,
                    onVisibleChatChange = { chatId ->
                        visibleChatId = chatId
                    },
                    onRetryOutbox = {
                        scope.launch {
                            runCatching { account.retryOutbox() }
                                .onSuccess { sent ->
                                    showToast(if (sent > 0) "Sent $sent queued item(s)." else "No queued sends ready yet.")
                                    chatRevision++
                                    runCatching { account.syncStatus() }.onSuccess { syncStatus = it }
                                }
                                .onFailure { e -> showToast(e.message ?: "Retry failed.") }
                        }
                    },
                    onReconcileHistory = {
                        scope.launch {
                            runCatching { account.reconcileHistory() }
                                .onSuccess { count ->
                                    showToast(if (count > 0) "Recovered $count missed message(s)." else "Checked devices for missed messages.")
                                    if (count > 0) chatRevision++
                                    runCatching { account.syncStatus() }.onSuccess { syncStatus = it }
                                }
                                .onFailure { e -> showToast(e.message ?: "Sync check failed.") }
                        }
                    },
                    onToast = ::showToast,
                )
                1 -> InboxTab(
                    account = account,
                    wide = wide,
                    accountAvatar = mobileAvatarSlot,
                    pendingComposeTo = pendingMailTo,
                    onConsumedPendingCompose = { pendingMailTo = null },
                    liveRevision = inboxRevision,
                    unreadNotifications = unreadNotifications,
                    pendingNotificationId = pendingNotificationId,
                    onConsumedPendingNotification = { pendingNotificationId = null },
                    onOpenChat = { chatId ->
                        pendingChatId = chatId
                        tab = 0
                    },
                    onUnreadNotificationsChange = { unreadNotifications = it },
                    onToast = ::showToast,
                )
                2 -> BoardsTab(
                    account = account,
                    wide = wide,
                    accountAvatar = mobileAvatarSlot,
                    onToast = ::showToast,
                )
                3 -> ContactsTab(
                    account = account,
                    wide = wide,
                    accountAvatar = mobileAvatarSlot,
                    onStartChat = { peer ->
                        pendingChatPeer = peer
                        tab = 0
                    },
                    onSendMail = { addr ->
                        pendingMailTo = addr
                        tab = 1
                    },
                    onToast = ::showToast,
                )
                else -> MoreTab(
                    account = account,
                    session = session,
                    backend = backend,
                    store = store,
                    wide = wide,
                    profile = profile,
                    activeSlotId = activeSlotId,
                    trafficLedger = trafficLedger,
                    accountPrefs = accountPrefs,
                    onPrefsChange = onPrefsChange,
                    idleTimeoutMinutes = idleTimeoutMinutes,
                    onIdleTimeoutChange = onIdleTimeoutChange,
                    onLock = onLock?.let { lockFn -> { lockFn(null) } },
                    onForgetDevice = onForgetDevice,
                    onRefreshProfile = ::refreshProfile,
                    onOpenAccountSheet = { showAccountSheet = true },
                    onAccountTransitioned = onAccountTransitioned,
                    onSignOut = ::doSignOut,
                    onToast = ::showToast,
                )
            }
        }

        val showBar = !wide && !uiSettings.detailOpen
        // One tree for both widths, so a rotation or resize keeps the open tab's state.
        Scaffold(
            containerColor = SocialColors.SurfaceBg,
            // The tabs' own bars reach behind the system bars
            contentWindowInsets = WindowInsets(0),
            snackbarHost = { SnackbarHost(snackbar, if (showBar) Modifier else Modifier.navigationBarsPadding()) },
            bottomBar = {
                if (showBar) {
                    NavigationBar(containerColor = SocialColors.BarBg) {
                        Destinations.forEachIndexed { idx, dest ->
                            NavigationBarItem(
                                selected = tab == idx,
                                onClick = { tab = idx },
                                icon = {
                                    if (idx == 1 && unreadNotifications > 0) {
                                        BadgedBox(
                                            badge = {
                                                Badge(modifier = Modifier.testTag("inbox_unread_badge")) {
                                                    Text(if (unreadNotifications > 99) "99+" else "$unreadNotifications")
                                                }
                                            },
                                        ) {
                                            Icon(
                                                imageVector = if (tab == idx) dest.selectedIcon else dest.icon,
                                                contentDescription = dest.label,
                                            )
                                        }
                                    } else {
                                        Icon(
                                            imageVector = if (tab == idx) dest.selectedIcon else dest.icon,
                                            contentDescription = dest.label,
                                        )
                                    }
                                },
                                label = { Text(dest.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                ),
                            )
                        }
                    }
                }
            },
        ) { padding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .consumeWindowInsets(padding)
                    .imePadding(),
            ) {
                if (wide) {
                    NavigationRail(
                        containerColor = SocialColors.BarBg,
                        header = {
                            Box(modifier = Modifier.padding(vertical = 8.dp)) {
                                accountAvatarButton()
                            }
                        },
                    ) {
                        Destinations.forEachIndexed { idx, dest ->
                            NavigationRailItem(
                                selected = tab == idx,
                                onClick = { tab = idx },
                                icon = {
                                    if (idx == 1 && unreadNotifications > 0) {
                                        BadgedBox(
                                            badge = {
                                                Badge(modifier = Modifier.testTag("inbox_unread_badge")) {
                                                    Text(if (unreadNotifications > 99) "99+" else "$unreadNotifications")
                                                }
                                            },
                                        ) {
                                            Icon(
                                                imageVector = if (tab == idx) dest.selectedIcon else dest.icon,
                                                contentDescription = dest.label,
                                            )
                                        }
                                    } else {
                                        Icon(
                                            imageVector = if (tab == idx) dest.selectedIcon else dest.icon,
                                            contentDescription = dest.label,
                                        )
                                    }
                                },
                                label = { Text(dest.label) },
                            )
                        }
                    }
                    VerticalDivider(color = SocialColors.Divider)
                }
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    content()
                }
            }
        }
    }

    if (showAccountSheet) {
        val addr = profile?.address?.takeIf { it.isNotBlank() } ?: "Signed in"
        val dom = profile?.domain.orEmpty()
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showAccountSheet = false },
            sheetState = sheetState,
            containerColor = SocialColors.CardBg,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 24.dp),
            ) {
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Avatar(addr, isSelf = true) },
                    headlineContent = { Text(addr, fontWeight = FontWeight.SemiBold) },
                    supportingContent = { Text(dom.ifBlank { "Connected" }, color = SocialColors.TextMuted) },
                    trailingContent = { Icon(Icons.Outlined.Check, null, tint = SocialColors.Verified) },
                )
                HorizontalDivider(color = SocialColors.Divider)
                Text(
                    text = "Account accent",
                    color = SocialColors.TextMuted,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 16.dp),
                ) {
                    for ((label, color) in SocialColors.AccentPalette) {
                        FilterChip(
                            selected = uiSettings.accent == color,
                            onClick = {
                                if (onAccentChange != null) onAccentChange(label, color) else uiSettings.accent = color
                                showAccountSheet = false
                            },
                            label = { Text(label) },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(color),
                                )
                            },
                        )
                    }
                }
                if (store != null && onSwitchAccount != null) {
                    val others = store.listAccounts().filter { it.slotId != activeSlotId }
                    if (others.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        HorizontalDivider(color = SocialColors.Divider)
                        Text(
                            text = "Switch account",
                            color = SocialColors.TextMuted,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                        for (other in others) {
                            ListItem(
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                leadingContent = { Avatar(other.address, size = 32.dp) },
                                headlineContent = { Text(other.address) },
                                supportingContent = {
                                    Text(
                                        if (other.needsPassphrase) "Passphrase required" else "Ready to switch",
                                        color = SocialColors.TextMuted,
                                        fontSize = 12.sp,
                                    )
                                },
                                modifier = Modifier.clickable {
                                    showAccountSheet = false
                                    onSwitchAccount(other.slotId)
                                },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = SocialColors.Divider)
                if (onAddAccount != null) {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { Icon(Icons.Outlined.PersonAdd, null) },
                        headlineContent = { Text("Add account") },
                        modifier = Modifier.clickable {
                            showAccountSheet = false
                            onAddAccount()
                        },
                    )
                }
                if (onLock != null) {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { Icon(Icons.Outlined.Lock, null) },
                        headlineContent = { Text("Lock account") },
                        modifier = Modifier.clickable {
                            showAccountSheet = false
                            onLock(null)
                        },
                    )
                }
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Icon(Icons.Outlined.Settings, null) },
                    headlineContent = { Text("Settings & data usage") },
                    modifier = Modifier.clickable {
                        showAccountSheet = false
                        refreshProfile()
                        tab = 4
                    },
                )
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Icon(Icons.Outlined.Logout, null, tint = SocialColors.Danger) },
                    headlineContent = { Text("Sign out", color = SocialColors.Danger) },
                    modifier = Modifier.clickable {
                        showAccountSheet = false
                        doSignOut()
                    },
                )
            }
        }
    }
}
