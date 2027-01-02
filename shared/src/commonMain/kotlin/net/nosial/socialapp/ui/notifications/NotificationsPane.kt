package net.nosial.socialapp.ui.notifications

import net.nosial.socialapp.ui.common.Avatar
import net.nosial.socialapp.ui.common.EmptyView
import net.nosial.socialapp.ui.common.ResizableSplitPane

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material.icons.outlined.MarkEmailUnread
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import net.nosial.socialapp.model.NotificationActionItem
import net.nosial.socialapp.model.NotificationItem
import net.nosial.socialapp.model.NotificationStackItem
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.platform.AccountPrefs
import net.nosial.socialapp.platform.NotificationPermissionState
import net.nosial.socialapp.platform.PlatformBackHandler
import net.nosial.socialapp.platform.PlatformEnv
import net.nosial.socialapp.platform.PlatformNotifications
import net.nosial.socialapp.theme.LocalAppUiSettings
import net.nosial.socialapp.theme.SocialColors

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NotificationsPane(
    account: SocialAccount,
    wide: Boolean,
    liveRevision: Int = 0,
    searchQuery: String = "",
    selectedNotificationId: String? = null,
    onConsumedNotificationId: () -> Unit = {},
    onOpenChat: (String) -> Unit = {},
    onOpenLink: (String) -> Unit = {},
    onUnreadChanged: (Int) -> Unit = {},
    onToast: (String) -> Unit,
    headerExtra: (@Composable () -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val accent = LocalAppUiSettings.current.accent

    var stacks by remember { mutableStateOf<List<NotificationStackItem>>(emptyList()) }
    var alerts by remember { mutableStateOf<List<NotificationItem>>(emptyList()) }
    var selectedStackKey by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var loadedOnce by remember { mutableStateOf(false) }
    var busyId by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var permissionState by remember { mutableStateOf(PlatformNotifications.permissionState()) }

    val visibleAlerts = remember(alerts, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) alerts
        else alerts.filter { a ->
            a.title.lowercase().contains(q) ||
                a.text.lowercase().contains(q) ||
                a.sender.lowercase().contains(q) ||
                a.targetChat.lowercase().contains(q)
        }
    }
    val visibleStacks = remember(stacks, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) stacks
        else stacks.filter { st ->
            st.sender.lowercase().contains(q) ||
                st.entries.any { e ->
                    e.title.lowercase().contains(q) || e.text.lowercase().contains(q)
                }
        }
    }

    val selectedStack = remember(stacks, selectedStackKey) {
        stacks.firstOrNull { it.key == selectedStackKey }
    }

    PlatformBackHandler(enabled = !wide && selectedStack != null) {
        selectedStackKey = null
    }

    fun refresh(syncRemote: Boolean = true) {
        scope.launch {
            loading = true
            error = null
            val stackRes = runCatching {
                if (syncRemote) account.notifications.sync() else account.notifications.stacks()
            }
            val alertRes = runCatching { account.notifications.alerts(sync = syncRemote) }
            stackRes.onSuccess { list ->
                stacks = list
                if (selectedStackKey != null && list.none { it.key == selectedStackKey }) {
                    selectedStackKey = null
                }
            }.onFailure { e ->
                error = e.message?.takeIf { it.isNotBlank() } ?: "Could not load notifications."
            }
            alertRes.onSuccess { list ->
                alerts = list
            }
            val unread = stacks.sumOf { it.unreadCount } + alerts.size
            onUnreadChanged(unread)
            loadedOnce = true
            loading = false
        }
    }

    LaunchedEffect(account, liveRevision) {
        permissionState = PlatformNotifications.permissionState()
        refresh(syncRemote = true)
    }

    LaunchedEffect(selectedNotificationId, stacks, alerts, loadedOnce) {
        val targetId = selectedNotificationId
        if (!targetId.isNullOrBlank()) {
            val match = stacks.firstOrNull { st -> st.entries.any { it.id == targetId || it.messageId == targetId } }
            if (match != null) {
                selectedStackKey = match.key
                onConsumedNotificationId()
            } else if (loadedOnce) {
                onConsumedNotificationId()
            }
        }
    }

    fun runAction(item: NotificationItem, action: NotificationActionItem) {
        if (action.kind == "open") {
            scope.launch {
                runCatching { account.notifications.setRead(listOf(item.id), true) }
                refresh(syncRemote = false)
            }
            when {
                item.targetChat.isNotBlank() -> onOpenChat(item.targetChat)
                item.link.isNotBlank() -> onOpenLink(item.link)
                else -> onToast("Nothing linked to open.")
            }
            return
        }
        if (!item.verified) {
            onToast("Unverified notifications cannot run actions.")
            return
        }
        scope.launch {
            busyId = item.id
            runCatching { account.notifications.act(item.id, action.id) }
                .onSuccess {
                    onToast("${action.label} completed")
                    refresh(syncRemote = false)
                }
                .onFailure { e ->
                    onToast(e.message?.takeIf { it.isNotBlank() } ?: "Action failed.")
                }
            busyId = null
        }
    }

    val listPane: @Composable () -> Unit = {
        Column(modifier = Modifier.fillMaxSize().background(SocialColors.SurfaceBg)) {
            if (headerExtra != null) {
                headerExtra()
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Notifications",
                    color = SocialColors.TextMuted,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                )
                if (alerts.isNotEmpty()) {
                    TextButton(
                        onClick = {
                            scope.launch {
                                runCatching { account.notifications.dismissAlerts(emptyList()) }
                                    .onSuccess {
                                        onToast("Dismissed all alerts")
                                        refresh(syncRemote = false)
                                    }
                                    .onFailure { e -> onToast("Could not dismiss alerts: ${e.message}") }
                            }
                        },
                    ) {
                        Text("Dismiss alerts", fontSize = 12.sp)
                    }
                }
                IconButton(onClick = { refresh(syncRemote = true) }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Outlined.Refresh, contentDescription = "Refresh notifications", modifier = Modifier.size(18.dp))
                }
            }

            if (permissionState == NotificationPermissionState.Denied) {
                Surface(
                    color = SocialColors.CardBg,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, SocialColors.Divider),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Outlined.NotificationsOff, null, tint = SocialColors.TextMuted)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("System notifications are off", fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                            Text(
                                "Your in-app notifications still update here.",
                                color = SocialColors.TextMuted,
                                fontSize = 12.sp,
                            )
                        }
                        TextButton(
                            onClick = {
                                scope.launch {
                                    permissionState = PlatformNotifications.requestPermission()
                                }
                            },
                        ) {
                            Text("Allow")
                        }
                    }
                }
            }

            if (loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())

            if (error != null) {
                Surface(
                    color = SocialColors.Danger.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(error!!, color = SocialColors.Danger, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        TextButton(onClick = { refresh(syncRemote = true) }) { Text("Retry") }
                    }
                }
            }

            if (visibleAlerts.isEmpty() && visibleStacks.isEmpty() && !loading) {
                EmptyView(
                    icon = Icons.Outlined.Notifications,
                    title = if (searchQuery.isBlank()) "No notifications" else "No matching notifications",
                    subtitle = if (searchQuery.isBlank()) "Mentions, replies, invitations and server notices appear here." else null,
                )
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize().testTag("notifications_list")) {
                    if (visibleAlerts.isNotEmpty()) {
                        item(key = "alerts_header") {
                            Text(
                                text = "Active alerts (${visibleAlerts.size})",
                                color = MaterialTheme.colorScheme.primary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                            )
                        }
                        items(visibleAlerts, key = { "alert_${it.id}" }) { alert ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = SocialColors.CardBg),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 4.dp),
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Outlined.NotificationsActive,
                                            null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = alert.title.ifBlank { alert.targetChat.ifBlank { alert.sender } },
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text(
                                            text = PlatformEnv.formatTimestamp(alert.time),
                                            color = SocialColors.TextMuted,
                                            fontSize = 11.5.sp,
                                        )
                                    }
                                    if (alert.text.isNotBlank()) {
                                        Text(
                                            text = alert.text,
                                            color = SocialColors.TextSecondary,
                                            fontSize = 13.5.sp,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (alert.targetChat.isNotBlank()) {
                                            Button(
                                                onClick = {
                                                    scope.launch {
                                                        runCatching { account.notifications.dismissAlerts(listOf(alert.id)) }
                                                        refresh(syncRemote = false)
                                                    }
                                                    onOpenChat(alert.targetChat)
                                                },
                                            ) {
                                                Text("Open chat")
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    scope.launch {
                                                        runCatching {
                                                            account.notifications.setChatMuted(alert.targetChat, true)
                                                            account.notifications.dismissAlerts(listOf(alert.id))
                                                        }.onSuccess {
                                                            onToast("Muted chat alerts")
                                                            refresh(syncRemote = false)
                                                        }.onFailure { e ->
                                                            onToast("Could not mute chat: ${e.message}")
                                                        }
                                                    }
                                                },
                                            ) {
                                                Text("Mute chat")
                                            }
                                        }
                                        TextButton(
                                            onClick = {
                                                scope.launch {
                                                    runCatching { account.notifications.dismissAlerts(listOf(alert.id)) }
                                                        .onSuccess { refresh(syncRemote = false) }
                                                        .onFailure { e -> onToast("Dismiss failed: ${e.message}") }
                                                }
                                            },
                                        ) {
                                            Text("Dismiss")
                                        }
                                    }
                                }
                            }
                        }
                        item(key = "alerts_divider") {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = SocialColors.Divider)
                        }
                    }

                    items(visibleStacks, key = { "stack_${it.key}" }) { stack ->
                        val latest = stack.entries.firstOrNull()
                        val isSelected = stack.key == selectedStack?.key
                        val bg = if (isSelected) lerp(SocialColors.SurfaceBg, accent, 0.2f) else Color.Transparent
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = bg),
                            leadingContent = {
                                Box {
                                    Avatar(stack.sender)
                                    if (stack.unreadCount > 0) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.primary)
                                                .align(Alignment.TopEnd),
                                        )
                                    }
                                }
                            },
                            headlineContent = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = latest?.title?.ifBlank { stack.sender } ?: stack.sender,
                                        fontWeight = if (stack.unreadCount > 0) FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (stack.muted) {
                                        Spacer(Modifier.width(4.dp))
                                        Icon(
                                            Icons.Outlined.NotificationsOff,
                                            contentDescription = "Muted",
                                            tint = SocialColors.TextMuted,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = PlatformEnv.formatTimestamp(stack.latestTime),
                                        fontSize = 12.sp,
                                        color = if (stack.unreadCount > 0) MaterialTheme.colorScheme.primary else SocialColors.TextMuted,
                                    )
                                }
                            },
                            supportingContent = {
                                Column {
                                    if (latest != null && latest.text.isNotBlank()) {
                                        Text(
                                            text = latest.text,
                                            color = SocialColors.TextSecondary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Text(
                                        text = buildString {
                                            append(stack.sender)
                                            if (stack.entries.size > 1) append(" · ${stack.entries.size} items")
                                            if (stack.unreadCount > 0) append(" · ${stack.unreadCount} unread")
                                            if (stack.muted) append(" · Muted")
                                        },
                                        color = SocialColors.TextMuted,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            },
                            modifier = Modifier.clickable {
                                selectedStackKey = stack.key
                            },
                        )
                    }
                }
            }
        }
    }

    val detailPane: @Composable () -> Unit = {
        val stack = selectedStack
        if (stack == null) {
            EmptyView(
                icon = Icons.Outlined.Notifications,
                title = "Select a notification",
                subtitle = "Inspect details, verify the sender and take actions.",
            )
        } else {
            val latest = stack.entries.firstOrNull()
            val allIds = stack.entries.map { it.id }
            val hasUnread = stack.unreadCount > 0
            Scaffold(
                containerColor = SocialColors.SurfaceBg,
                topBar = {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = SocialColors.BarBg),
                        navigationIcon = {
                            if (!wide) {
                                IconButton(onClick = { selectedStackKey = null }) {
                                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                                }
                            }
                        },
                        title = {
                            Column {
                                Text(
                                    text = latest?.title?.ifBlank { stack.sender } ?: stack.sender,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontSize = 16.sp,
                                )
                                Text(
                                    text = stack.sender,
                                    color = SocialColors.TextMuted,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        },
                        actions = {
                            IconButton(
                                onClick = {
                                    scope.launch {
                                        runCatching { account.notifications.setRead(allIds, hasUnread) }
                                            .onSuccess {
                                                onToast(if (hasUnread) "Marked read" else "Marked unread")
                                                refresh(syncRemote = false)
                                            }
                                            .onFailure { e -> onToast("Update failed: ${e.message}") }
                                    }
                                },
                            ) {
                                Icon(
                                    imageVector = if (hasUnread) Icons.Outlined.MarkEmailRead else Icons.Outlined.MarkEmailUnread,
                                    contentDescription = if (hasUnread) "Mark read" else "Mark unread",
                                )
                            }
                            if (latest != null && latest.unsubscribable) {
                                IconButton(
                                    onClick = {
                                        scope.launch {
                                            runCatching { account.notifications.setMuted(latest.id, !stack.muted) }
                                                .onSuccess {
                                                    onToast(if (!stack.muted) "Muted thread" else "Unmuted thread")
                                                    refresh(syncRemote = false)
                                                }
                                                .onFailure { e -> onToast("Could not update mute: ${e.message}") }
                                        }
                                    },
                                ) {
                                    Icon(
                                        imageVector = if (stack.muted) Icons.Outlined.NotificationsActive else Icons.Outlined.NotificationsOff,
                                        contentDescription = if (stack.muted) "Unmute thread" else "Mute thread",
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    scope.launch {
                                        runCatching { account.notifications.delete(allIds) }
                                            .onSuccess {
                                                selectedStackKey = null
                                                onToast("Deleted notification stack")
                                                refresh(syncRemote = false)
                                            }
                                            .onFailure { e -> onToast("Delete failed: ${e.message}") }
                                    }
                                },
                            ) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Delete", tint = SocialColors.Danger)
                            }
                        },
                    )
                },
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (stack.muted) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = SocialColors.CardBg,
                            border = BorderStroke(1.dp, SocialColors.Divider),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Outlined.NotificationsOff, null, tint = SocialColors.TextMuted, modifier = Modifier.size(18.dp))
                                Text("This notification thread is muted.", color = SocialColors.TextMuted, fontSize = 13.sp)
                            }
                        }
                    }

                    for (entry in stack.entries) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = SocialColors.CardBg),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = entry.title.ifBlank { entry.category.ifBlank { "Notification" } },
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 15.sp,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = PlatformEnv.formatTimestamp(entry.time),
                                        color = SocialColors.TextMuted,
                                        fontSize = 12.sp,
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    if (entry.verified) {
                                        Icon(Icons.Outlined.VerifiedUser, null, tint = SocialColors.Verified, modifier = Modifier.size(15.dp))
                                        Text("Verified sender", color = SocialColors.Verified, fontSize = 12.sp)
                                    } else {
                                        Icon(Icons.Outlined.WarningAmber, null, tint = SocialColors.Danger, modifier = Modifier.size(15.dp))
                                        Text("Unverified — actions disabled", color = SocialColors.Danger, fontSize = 12.sp)
                                    }
                                    if (entry.read) {
                                        Text("· Read", color = SocialColors.TextMuted, fontSize = 12.sp)
                                    } else {
                                        Text("· Unread", color = MaterialTheme.colorScheme.primary, fontSize = 12.sp)
                                    }
                                }
                                if (entry.text.isNotBlank()) {
                                    Text(entry.text, fontSize = 14.sp, lineHeight = 20.sp)
                                }
                                if (entry.participants.isNotEmpty()) {
                                    Text(
                                        text = "People: ${entry.participants.joinToString(", ")}",
                                        color = SocialColors.TextMuted,
                                        fontSize = 12.5.sp,
                                    )
                                }
                                if (entry.answeredAction.isNotBlank()) {
                                    AssistChip(
                                        onClick = {},
                                        leadingIcon = { Icon(Icons.Outlined.CheckCircle, null, modifier = Modifier.size(16.dp)) },
                                        label = { Text("Answered: ${entry.answeredAction}") },
                                    )
                                } else if (entry.actions.isNotEmpty()) {
                                    val isBusy = busyId == entry.id
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        for (action in entry.actions) {
                                            val enabled = !isBusy && (entry.verified || action.kind == "open")
                                            when (action.style) {
                                                "primary" -> Button(
                                                    enabled = enabled,
                                                    onClick = { runAction(entry, action) },
                                                ) { Text(action.label) }
                                                "danger" -> OutlinedButton(
                                                    enabled = enabled,
                                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = SocialColors.Danger),
                                                    onClick = { runAction(entry, action) },
                                                ) { Text(action.label) }
                                                else -> OutlinedButton(
                                                    enabled = enabled,
                                                    onClick = { runAction(entry, action) },
                                                ) { Text(action.label) }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    ResizableSplitPane(
        wide = wide,
        showDetail = selectedStack != null,
        master = listPane,
        detail = detailPane,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NotificationSettingsCard(
    account: SocialAccount,
    slotId: String?,
    prefs: AccountPrefs,
    onPrefsChange: ((AccountPrefs) -> Unit)?,
    onToast: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var permissionState by remember { mutableStateOf(PlatformNotifications.permissionState()) }
    var distributors by remember { mutableStateOf(PlatformNotifications.availablePushDistributors()) }
    var endpointDraft by remember(prefs.pushEndpoint) { mutableStateOf(prefs.pushEndpoint) }
    var busy by remember { mutableStateOf(false) }
    val traySupported = remember { PlatformNotifications.isTraySupported() }

    Card(
        colors = CardDefaults.cardColors(containerColor = SocialColors.CardBg),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Notifications & background delivery",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = {
                        permissionState = PlatformNotifications.permissionState()
                        distributors = PlatformNotifications.availablePushDistributors()
                    },
                ) {
                    Icon(Icons.Outlined.Refresh, contentDescription = "Refresh notification status")
                }
            }

            if (permissionState == NotificationPermissionState.Denied) {
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Icon(Icons.Outlined.ErrorOutline, null, tint = SocialColors.Danger) },
                    headlineContent = { Text("System notification permission denied") },
                    supportingContent = {
                        Text("In-app inbox and notifications still work. Grant permission for OS alerts.", color = SocialColors.TextMuted)
                    },
                    trailingContent = {
                        Button(
                            onClick = {
                                scope.launch {
                                    permissionState = PlatformNotifications.requestPermission()
                                    if (permissionState == NotificationPermissionState.Granted) {
                                        onToast("Notification permission granted")
                                    }
                                }
                            },
                        ) { Text("Allow") }
                    },
                )
                HorizontalDivider(color = SocialColors.Divider)
            }

            ListItem(
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = { Icon(Icons.Outlined.Notifications, null) },
                headlineContent = { Text("Show system notifications") },
                supportingContent = {
                    Text("Raise OS banners for unmuted alerts and notifications", color = SocialColors.TextMuted)
                },
                trailingContent = { Switch(checked = prefs.notificationsEnabled, onCheckedChange = null) },
                modifier = Modifier.toggleable(
                    value = prefs.notificationsEnabled,
                    role = Role.Switch,
                    onValueChange = { enabled ->
                        val updated = prefs.copy(notificationsEnabled = enabled)
                        onPrefsChange?.invoke(updated)
                        PlatformNotifications.configureBackgroundSync(
                            enabled = enabled,
                            hasPushDistributor = updated.pushEndpoint.isNotBlank(),
                        )
                    },
                ),
            )

            HorizontalDivider(color = SocialColors.Divider)

            ListItem(
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = { Icon(Icons.Outlined.Security, null) },
                headlineContent = { Text("Redact notification previews") },
                supportingContent = {
                    Text("Hide message text on OS banners; locked accounts are always redacted", color = SocialColors.TextMuted)
                },
                trailingContent = { Switch(checked = prefs.redactPreviews, onCheckedChange = null) },
                modifier = Modifier.toggleable(
                    value = prefs.redactPreviews,
                    role = Role.Switch,
                    onValueChange = { redact ->
                        onPrefsChange?.invoke(prefs.copy(redactPreviews = redact))
                    },
                ),
            )

            if (traySupported) {
                HorizontalDivider(color = SocialColors.Divider)
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Icon(Icons.Outlined.Sync, null) },
                    headlineContent = { Text("Stay running in system tray on close") },
                    supportingContent = {
                        Text(
                            if (prefs.stayRunningInTray) {
                                "Closing the window keeps SocialApp in the tray; use Quit in the tray menu to exit"
                            } else {
                                "Closing the window disconnects and quits immediately"
                            },
                            color = SocialColors.TextMuted,
                        )
                    },
                    trailingContent = { Switch(checked = prefs.stayRunningInTray, onCheckedChange = null) },
                    modifier = Modifier.toggleable(
                        value = prefs.stayRunningInTray,
                        role = Role.Switch,
                        onValueChange = { stay ->
                            onPrefsChange?.invoke(prefs.copy(stayRunningInTray = stay))
                        },
                    ),
                )
            }

            HorizontalDivider(color = SocialColors.Divider)
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("UnifiedPush wake endpoint", fontWeight = FontWeight.Medium)
                Text(
                    if (prefs.pushEndpoint.isNotBlank()) {
                        "Active endpoint wakes this session for stream catch-up."
                    } else if (distributors.isNotEmpty()) {
                        "Distributor available (${distributors.joinToString(", ")}). Register or paste an endpoint below."
                    } else {
                        "No UnifiedPush distributor detected. Delayed scheduled catch-up and refresh on resume are active."
                    },
                    color = SocialColors.TextMuted,
                    fontSize = 12.5.sp,
                )
                if (distributors.isNotEmpty() && !slotId.isNullOrBlank()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (dist in distributors) {
                            OutlinedButton(
                                enabled = !busy,
                                onClick = {
                                    val started = PlatformNotifications.registerPushDistributor(dist, slotId)
                                    onToast(
                                        if (started) "Requested push endpoint from $dist"
                                        else "Could not contact distributor $dist",
                                    )
                                },
                            ) {
                                Text("Use $dist")
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = endpointDraft,
                    onValueChange = { endpointDraft = it },
                    label = { Text("Push endpoint URL") },
                    placeholder = { Text("https://push.example/UP?token=...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("push_endpoint_field"),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        enabled = !busy && endpointDraft.trim().isNotEmpty(),
                        onClick = {
                            val url = endpointDraft.trim()
                            scope.launch {
                                busy = true
                                runCatching { account.notifications.setPushEndpoint(url) }
                                    .onSuccess {
                                        onPrefsChange?.invoke(prefs.copy(pushEndpoint = url))
                                        PlatformNotifications.configureBackgroundSync(
                                            enabled = prefs.notificationsEnabled,
                                            hasPushDistributor = true,
                                        )
                                        onToast("Registered push endpoint")
                                    }
                                    .onFailure { e -> onToast("Push registration failed: ${e.message}") }
                                busy = false
                            }
                        },
                    ) {
                        Text(if (prefs.pushEndpoint.isBlank()) "Register endpoint" else "Update / rotate")
                    }
                    if (prefs.pushEndpoint.isNotBlank()) {
                        OutlinedButton(
                            enabled = !busy,
                            onClick = {
                                scope.launch {
                                    busy = true
                                    runCatching { account.notifications.setPushEndpoint(null) }
                                        .onSuccess {
                                            if (!slotId.isNullOrBlank()) {
                                                PlatformNotifications.unregisterPush(slotId)
                                            }
                                            endpointDraft = ""
                                            onPrefsChange?.invoke(prefs.copy(pushEndpoint = ""))
                                            PlatformNotifications.configureBackgroundSync(
                                                enabled = prefs.notificationsEnabled,
                                                hasPushDistributor = false,
                                            )
                                            onToast("Unregistered push endpoint")
                                        }
                                        .onFailure { e -> onToast("Could not unregister push: ${e.message}") }
                                    busy = false
                                }
                            },
                        ) {
                            Text("Unregister")
                        }
                    }
                }
            }
        }
    }
}
