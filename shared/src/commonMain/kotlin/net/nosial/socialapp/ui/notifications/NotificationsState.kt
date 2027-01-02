package net.nosial.socialapp.ui.notifications

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import net.nosial.socialapp.model.NotificationActionItem
import net.nosial.socialapp.model.NotificationItem
import net.nosial.socialapp.model.NotificationStackItem
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.platform.NotificationPermissionState
import net.nosial.socialapp.platform.PlatformNotifications

@Stable
internal class NotificationsState(
    val account: SocialAccount,
    private val scope: CoroutineScope,
    private val onOpenChat: (String) -> Unit,
    private val onOpenLink: (String) -> Unit,
    private val onUnreadChanged: (Int) -> Unit,
    private val onToast: (String) -> Unit,
) {
    var stacks by mutableStateOf<List<NotificationStackItem>>(emptyList())
    var alerts by mutableStateOf<List<NotificationItem>>(emptyList())
    var selectedStackKey by mutableStateOf<String?>(null)
    var loading by mutableStateOf(false)
    var loadedOnce by mutableStateOf(false)
    var busyId by mutableStateOf<String?>(null)
    var error by mutableStateOf<String?>(null)
    var permissionState by mutableStateOf(PlatformNotifications.permissionState())

    val selectedStack: NotificationStackItem?
        get() = stacks.firstOrNull { it.key == selectedStackKey }

    fun filteredAlerts(searchQuery: String): List<NotificationItem> {
        val q = searchQuery.trim().lowercase()
        return if (q.isEmpty()) {
            alerts
        } else {
            alerts.filter { a ->
                a.title.lowercase().contains(q) ||
                    a.text.lowercase().contains(q) ||
                    a.sender.lowercase().contains(q) ||
                    a.targetChat.lowercase().contains(q)
            }
        }
    }

    fun filteredStacks(searchQuery: String): List<NotificationStackItem> {
        val q = searchQuery.trim().lowercase()
        return if (q.isEmpty()) {
            stacks
        } else {
            stacks.filter { st ->
                st.sender.lowercase().contains(q) ||
                    st.entries.any { e ->
                        e.title.lowercase().contains(q) || e.text.lowercase().contains(q)
                    }
            }
        }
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

    fun selectNotificationById(targetId: String?, onConsumed: () -> Unit) {
        if (targetId.isNullOrBlank()) return
        val match = stacks.firstOrNull { st -> st.entries.any { it.id == targetId || it.messageId == targetId } }
        if (match != null) {
            selectedStackKey = match.key
            onConsumed()
        } else if (loadedOnce) {
            onConsumed()
        }
    }

    fun requestPermission() {
        scope.launch {
            permissionState = PlatformNotifications.requestPermission()
        }
    }

    fun dismissAllAlerts() {
        scope.launch {
            runCatching { account.notifications.dismissAlerts(emptyList()) }
                .onSuccess {
                    onToast("Dismissed all alerts")
                    refresh(syncRemote = false)
                }
                .onFailure { e -> onToast("Could not dismiss alerts: ${e.message}") }
        }
    }

    fun openAlertChat(alert: NotificationItem) {
        scope.launch {
            runCatching { account.notifications.dismissAlerts(listOf(alert.id)) }
            refresh(syncRemote = false)
        }
        onOpenChat(alert.targetChat)
    }

    fun muteAlertChat(alert: NotificationItem) {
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
    }

    fun dismissAlert(alert: NotificationItem) {
        scope.launch {
            runCatching { account.notifications.dismissAlerts(listOf(alert.id)) }
                .onSuccess { refresh(syncRemote = false) }
                .onFailure { e -> onToast("Dismiss failed: ${e.message}") }
        }
    }

    fun toggleStackRead(stack: NotificationStackItem) {
        val allIds = stack.entries.map { it.id }
        val markRead = stack.unreadCount > 0
        scope.launch {
            runCatching { account.notifications.setRead(allIds, markRead) }
                .onSuccess {
                    onToast(if (markRead) "Marked read" else "Marked unread")
                    refresh(syncRemote = false)
                }
                .onFailure { e -> onToast("Update failed: ${e.message}") }
        }
    }

    fun toggleStackMuted(stack: NotificationStackItem) {
        val latest = stack.entries.firstOrNull() ?: return
        scope.launch {
            runCatching { account.notifications.setMuted(latest.id, !stack.muted) }
                .onSuccess {
                    onToast(if (!stack.muted) "Muted thread" else "Unmuted thread")
                    refresh(syncRemote = false)
                }
                .onFailure { e -> onToast("Could not update mute: ${e.message}") }
        }
    }

    fun deleteStack(stack: NotificationStackItem) {
        val allIds = stack.entries.map { it.id }
        scope.launch {
            runCatching { account.notifications.delete(allIds) }
                .onSuccess {
                    selectedStackKey = null
                    onToast("Deleted notification stack")
                    refresh(syncRemote = false)
                }
                .onFailure { e -> onToast("Delete failed: ${e.message}") }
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
}
