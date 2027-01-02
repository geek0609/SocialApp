package net.nosial.socialapp.ui.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Drafts
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Report
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.theme.LocalAppUiSettings
import net.nosial.socialapp.theme.LocalSocialPalette
import net.nosial.socialapp.ui.common.ResizableSplitPane
import net.nosial.socialapp.ui.inbox.InboxDialogs
import net.nosial.socialapp.ui.inbox.InboxState
import net.nosial.socialapp.ui.inbox.MailListPane
import net.nosial.socialapp.ui.inbox.MailReaderPane
import net.nosial.socialapp.ui.notifications.NotificationsPane

private data class DesktopMailFolder(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val isNotifications: Boolean = false,
)

private val SYSTEM_MAIL_FOLDERS = listOf(
    DesktopMailFolder("Inbox", "Inbox", Icons.Outlined.Inbox),
    DesktopMailFolder("Notifications", "Notifications", Icons.Outlined.Notifications, isNotifications = true),
    DesktopMailFolder("Invitations", "Invitations", Icons.Outlined.MailOutline),
    DesktopMailFolder("Drafts", "Drafts", Icons.Outlined.Drafts),
    DesktopMailFolder("Sent", "Sent", Icons.AutoMirrored.Outlined.Send),
    DesktopMailFolder("Archive", "Archive", Icons.Outlined.Archive),
    DesktopMailFolder("Spam", "Spam", Icons.Outlined.Report),
    DesktopMailFolder("Trash", "Trash", Icons.Outlined.Delete),
)

/** Three-column SocialDesktop-style desktop Inbox: folder/label rail | message list | reading pane. */
@Composable
internal fun DesktopInboxPane(
    account: SocialAccount,
    widthTier: DesktopWidthTier,
    pendingComposeTo: String?,
    onConsumedPendingCompose: () -> Unit,
    liveRevision: Int,
    unreadNotifications: Int,
    pendingNotificationId: String?,
    onConsumedPendingNotification: () -> Unit,
    onOpenChat: (String) -> Unit,
    onUnreadNotificationsChange: (Int) -> Unit,
    onToast: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val palette = LocalSocialPalette.current
    val accent = LocalAppUiSettings.current.accent

    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    val state = remember(account) { InboxState(account, scope, onToast) }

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

    Row(modifier = Modifier.fillMaxSize().testTag("desktop_inbox_three_pane")) {
        if (widthTier >= DesktopWidthTier.Medium) {
            DesktopMailFolderSidebar(
                state = state,
                unreadNotifications = unreadNotifications,
                accent = accent,
            )
            VerticalDivider(color = palette.divider)
        }

        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
            if (state.showNotificationsMode) {
                NotificationsPane(
                    account = account,
                    wide = widthTier.showSideBySideListAndDetail,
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
                )
            } else {
                ResizableSplitPane(
                    wide = widthTier.showSideBySideListAndDetail,
                    showDetail = state.selectedDetail != null,
                    master = {
                        MailListPane(
                            state = state,
                            accountAvatar = null,
                            unreadNotifications = unreadNotifications,
                        )
                    },
                    detail = {
                        MailReaderPane(
                            state = state,
                            wide = widthTier.showSideBySideListAndDetail,
                            onCopyLink = { link ->
                                clipboard.setText(AnnotatedString(link))
                                onToast("Copied link: $link")
                            },
                        )
                    },
                )
            }
        }
    }

    InboxDialogs(state = state, onToast = onToast)
}

@Composable
private fun DesktopMailFolderSidebar(
    state: InboxState,
    unreadNotifications: Int,
    accent: Color,
) {
    val palette = LocalSocialPalette.current
    Column(
        modifier = Modifier
            .width(214.dp)
            .fillMaxHeight()
            .background(palette.barBg)
            .padding(10.dp)
            .testTag("desktop_inbox_folders_rail"),
    ) {
        Button(
            onClick = { state.openNewCompose() },
            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth().height(38.dp).testTag("desktop_new_mail_button"),
        ) {
            Icon(Icons.Outlined.Edit, null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text("New message", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        }
        Spacer(Modifier.height(10.dp))

        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            for (folder in SYSTEM_MAIL_FOLDERS) {
                val active = if (folder.isNotifications) {
                    state.showNotificationsMode
                } else {
                    !state.showNotificationsMode && state.folder == folder.id
                }
                val badge = if (folder.isNotifications && unreadNotifications > 0) unreadNotifications else 0
                FolderSidebarRow(
                    icon = folder.icon,
                    label = folder.label,
                    active = active,
                    badge = badge,
                    accent = accent,
                    onClick = { state.switchFolder(folder.id, folder.label, notifications = folder.isNotifications) },
                )
            }

            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = palette.divider)
            Spacer(Modifier.height(6.dp))

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Labels", color = palette.textMuted, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                IconButton(onClick = { state.showOrganize = true }, modifier = Modifier.size(24.dp)) {
                    Icon(Icons.Outlined.Add, contentDescription = "Manage labels", tint = palette.textMuted, modifier = Modifier.size(15.dp))
                }
            }
            if (state.mailLabels.isEmpty()) {
                Text(
                    "Labels mark messages without moving them.",
                    color = palette.textMuted,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            } else {
                for (label in state.mailLabels) {
                    val key = "label:${label.id}"
                    FolderSidebarRow(
                        icon = Icons.AutoMirrored.Outlined.Label,
                        label = label.name,
                        active = !state.showNotificationsMode && state.folder == key,
                        badge = 0,
                        accent = accent,
                        onClick = { state.switchFolder(key, label.name) },
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Folders", color = palette.textMuted, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                IconButton(onClick = { state.showOrganize = true }, modifier = Modifier.size(24.dp)) {
                    Icon(Icons.Outlined.Add, contentDescription = "Manage folders", tint = palette.textMuted, modifier = Modifier.size(15.dp))
                }
            }
            for (custom in state.customFolders) {
                val key = "folder:${custom.id}"
                FolderSidebarRow(
                    icon = Icons.Outlined.Folder,
                    label = custom.name,
                    active = !state.showNotificationsMode && state.folder == key,
                    badge = 0,
                    accent = accent,
                    onClick = { state.switchFolder(key, custom.name) },
                )
            }
        }
    }
}

@Composable
private fun FolderSidebarRow(
    icon: ImageVector,
    label: String,
    active: Boolean,
    badge: Int,
    accent: Color,
    onClick: () -> Unit,
) {
    val palette = LocalSocialPalette.current
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (active) accent.copy(alpha = 0.22f) else Color.Transparent,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(icon, null, tint = if (active) accent else palette.textSecondary, modifier = Modifier.size(17.dp))
            Text(
                label,
                color = if (active) palette.textPrimary else palette.textSecondary,
                fontSize = 13.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                modifier = Modifier.weight(1f),
            )
            if (badge > 0) {
                Text("$badge", color = accent, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
