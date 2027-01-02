package net.nosial.socialapp.ui.notifications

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material.icons.outlined.MarkEmailUnread
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Refresh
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.nosial.socialapp.model.NotificationItem
import net.nosial.socialapp.model.NotificationStackItem
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.platform.NotificationPermissionState
import net.nosial.socialapp.platform.PlatformBackHandler
import net.nosial.socialapp.platform.PlatformEnv
import net.nosial.socialapp.platform.PlatformNotifications
import net.nosial.socialapp.theme.LocalAppUiSettings
import net.nosial.socialapp.theme.SocialColors
import net.nosial.socialapp.ui.common.Avatar
import net.nosial.socialapp.ui.common.EmptyView
import net.nosial.socialapp.ui.common.ResizableSplitPane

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
    val state = remember(account) {
        NotificationsState(
            account = account,
            scope = scope,
            onOpenChat = onOpenChat,
            onOpenLink = onOpenLink,
            onUnreadChanged = onUnreadChanged,
            onToast = onToast,
        )
    }

    PlatformBackHandler(enabled = !wide && state.selectedStack != null) {
        state.selectedStackKey = null
    }

    LaunchedEffect(account, liveRevision) {
        state.permissionState = PlatformNotifications.permissionState()
        state.refresh(syncRemote = true)
    }

    LaunchedEffect(selectedNotificationId, state.stacks, state.alerts, state.loadedOnce) {
        state.selectNotificationById(selectedNotificationId, onConsumedNotificationId)
    }

    ResizableSplitPane(
        wide = wide,
        showDetail = state.selectedStack != null,
        master = {
            NotificationListPane(
                state = state,
                searchQuery = searchQuery,
                headerExtra = headerExtra,
            )
        },
        detail = {
            NotificationDetailPane(state = state, wide = wide)
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NotificationListPane(
    state: NotificationsState,
    searchQuery: String,
    headerExtra: (@Composable () -> Unit)?,
) {
    val accent = LocalAppUiSettings.current.accent
    val visibleAlerts = state.filteredAlerts(searchQuery)
    val visibleStacks = state.filteredStacks(searchQuery)

    Column(modifier = Modifier.fillMaxSize().background(SocialColors.SurfaceBg)) {
        if (headerExtra != null) headerExtra()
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
            if (state.alerts.isNotEmpty()) {
                TextButton(onClick = state::dismissAllAlerts) {
                    Text("Dismiss alerts", fontSize = 12.sp)
                }
            }
            IconButton(onClick = { state.refresh(syncRemote = true) }, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Outlined.Refresh, contentDescription = "Refresh notifications", modifier = Modifier.size(18.dp))
            }
        }

        if (state.permissionState == NotificationPermissionState.Denied) {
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
                        Text("Your in-app notifications still update here.", color = SocialColors.TextMuted, fontSize = 12.sp)
                    }
                    TextButton(onClick = state::requestPermission) { Text("Allow") }
                }
            }
        }

        if (state.loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())

        state.error?.let { msg ->
            Surface(color = SocialColors.Danger.copy(alpha = 0.12f), modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(msg, color = SocialColors.Danger, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = { state.refresh(syncRemote = true) }) { Text("Retry") }
                }
            }
        }

        if (visibleAlerts.isEmpty() && visibleStacks.isEmpty() && !state.loading) {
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
                        NotificationAlertCard(alert = alert, state = state)
                    }
                    item(key = "alerts_divider") {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = SocialColors.Divider)
                    }
                }

                items(visibleStacks, key = { "stack_${it.key}" }) { stack ->
                    NotificationStackRow(stack = stack, state = state, accent = accent)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NotificationAlertCard(alert: NotificationItem, state: NotificationsState) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SocialColors.CardBg),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.NotificationsActive, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = alert.title.ifBlank { alert.targetChat.ifBlank { alert.sender } },
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(text = PlatformEnv.formatTimestamp(alert.time), color = SocialColors.TextMuted, fontSize = 11.5.sp)
            }
            if (alert.text.isNotBlank()) {
                Text(text = alert.text, color = SocialColors.TextSecondary, fontSize = 13.5.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (alert.targetChat.isNotBlank()) {
                    Button(onClick = { state.openAlertChat(alert) }) { Text("Open chat") }
                    OutlinedButton(onClick = { state.muteAlertChat(alert) }) { Text("Mute chat") }
                }
                TextButton(onClick = { state.dismissAlert(alert) }) { Text("Dismiss") }
            }
        }
    }
}

@Composable
private fun NotificationStackRow(
    stack: NotificationStackItem,
    state: NotificationsState,
    accent: Color,
) {
    val latest = stack.entries.firstOrNull()
    val isSelected = stack.key == state.selectedStack?.key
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
                    Icon(Icons.Outlined.NotificationsOff, contentDescription = "Muted", tint = SocialColors.TextMuted, modifier = Modifier.size(16.dp))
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
                    Text(text = latest.text, color = SocialColors.TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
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
        modifier = Modifier.clickable { state.selectedStackKey = stack.key },
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun NotificationDetailPane(state: NotificationsState, wide: Boolean) {
    val stack = state.selectedStack
    if (stack == null) {
        EmptyView(
            icon = Icons.Outlined.Notifications,
            title = "Select a notification",
            subtitle = "Inspect details, verify the sender and take actions.",
        )
        return
    }
    val latest = stack.entries.firstOrNull()
    val hasUnread = stack.unreadCount > 0
    Scaffold(
        containerColor = SocialColors.SurfaceBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = SocialColors.BarBg),
                navigationIcon = {
                    if (!wide) {
                        IconButton(onClick = { state.selectedStackKey = null }) {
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
                    IconButton(onClick = { state.toggleStackRead(stack) }) {
                        Icon(
                            imageVector = if (hasUnread) Icons.Outlined.MarkEmailRead else Icons.Outlined.MarkEmailUnread,
                            contentDescription = if (hasUnread) "Mark read" else "Mark unread",
                        )
                    }
                    if (latest != null && latest.unsubscribable) {
                        IconButton(onClick = { state.toggleStackMuted(stack) }) {
                            Icon(
                                imageVector = if (stack.muted) Icons.Outlined.NotificationsActive else Icons.Outlined.NotificationsOff,
                                contentDescription = if (stack.muted) "Unmute thread" else "Mute thread",
                            )
                        }
                    }
                    IconButton(onClick = { state.deleteStack(stack) }) {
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
                NotificationEntryCard(entry = entry, state = state)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NotificationEntryCard(entry: NotificationItem, state: NotificationsState) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SocialColors.CardBg),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = entry.title.ifBlank { entry.category.ifBlank { "Notification" } },
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                    modifier = Modifier.weight(1f),
                )
                Text(text = PlatformEnv.formatTimestamp(entry.time), color = SocialColors.TextMuted, fontSize = 12.sp)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
                val isBusy = state.busyId == entry.id
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (action in entry.actions) {
                        val enabled = !isBusy && (entry.verified || action.kind == "open")
                        when (action.style) {
                            "primary" -> Button(enabled = enabled, onClick = { state.runAction(entry, action) }) {
                                Text(action.label)
                            }
                            "danger" -> OutlinedButton(
                                enabled = enabled,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = SocialColors.Danger),
                                onClick = { state.runAction(entry, action) },
                            ) { Text(action.label) }
                            else -> OutlinedButton(enabled = enabled, onClick = { state.runAction(entry, action) }) {
                                Text(action.label)
                            }
                        }
                    }
                }
            }
        }
    }
}
