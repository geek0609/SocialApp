package net.nosial.socialapp.ui.inbox

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.platform.PlatformBackHandler
import net.nosial.socialapp.theme.SocialColors
import net.nosial.socialapp.ui.common.ResizableSplitPane
import net.nosial.socialapp.ui.common.SearchPill
import net.nosial.socialapp.ui.common.SectionTabRow
import net.nosial.socialapp.ui.notifications.NotificationsPane

@Composable
fun InboxTab(
    account: SocialAccount,
    wide: Boolean,
    accountAvatar: (@Composable () -> Unit)?,
    pendingComposeTo: String?,
    onConsumedPendingCompose: () -> Unit,
    liveRevision: Int = 0,
    unreadNotifications: Int = 0,
    pendingNotificationId: String? = null,
    onConsumedPendingNotification: () -> Unit = {},
    onOpenChat: (String) -> Unit = {},
    onUnreadNotificationsChange: (Int) -> Unit = {},
    onToast: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()

    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    val state = remember(account) { InboxState(account, scope, onToast) }

    PlatformBackHandler(enabled = !wide && !state.showNotificationsMode && state.selectedDetail != null) {
        state.selectedDetail = null
    }

    LaunchedEffect(pendingNotificationId) {
        if (!pendingNotificationId.isNullOrBlank()) {
            state.showNotificationsMode = true
        }
    }

    LaunchedEffect(account, liveRevision) {
        state.refreshMetadata()
        state.loadMailbox()
    }

    LaunchedEffect(pendingComposeTo) {
        if (!pendingComposeTo.isNullOrBlank()) {
            val target = pendingComposeTo
            onConsumedPendingCompose()
            state.openNewCompose(target)
        }
    }

    if (state.showNotificationsMode) {
        val notificationsTabLabel = if (unreadNotifications > 0) "Notifications ($unreadNotifications)" else "Notifications"
        NotificationsPane(
            account = account,
            wide = wide,
            liveRevision = liveRevision,
            searchQuery = state.search,
            selectedNotificationId = pendingNotificationId,
            onConsumedNotificationId = onConsumedPendingNotification,
            onOpenChat = onOpenChat,
            onOpenLink = { link ->
                clipboard.setText(AnnotatedString(link))
                onToast("Copied link: $link")
            },
            onUnreadChanged = onUnreadNotificationsChange,
            onToast = onToast,
            headerExtra = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SearchPill(
                        value = state.search,
                        onValueChange = { state.search = it },
                        hint = "Search messages",
                        leading = {
                            IconButton(onClick = { state.showFolders = true }) {
                                Icon(Icons.Outlined.Menu, contentDescription = "Folders", tint = SocialColors.TextMuted)
                            }
                        },
                        trailing = accountAvatar,
                    )
                    SectionTabRow(
                        tabs = listOf("Mail", notificationsTabLabel),
                        selected = notificationsTabLabel,
                        onSelect = { sel ->
                            if (sel == "Mail") state.selectSection(sel)
                        },
                    )
                }
            },
        )
    } else {
        ResizableSplitPane(
            wide = wide,
            showDetail = state.selectedDetail != null,
            master = {
                MailListPane(
                    state = state,
                    accountAvatar = accountAvatar,
                    unreadNotifications = unreadNotifications,
                )
            },
            detail = {
                MailReaderPane(
                    state = state,
                    wide = wide,
                    onCopyLink = { link ->
                        clipboard.setText(AnnotatedString(link))
                        onToast("Copied link: $link")
                    },
                )
            },
        )
    }

    InboxDialogs(state = state, onToast = onToast)
}
