package net.nosial.socialapp.ui.inbox

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AllInbox
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Drafts
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.MarkEmailUnread
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Report
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.nosial.socialapp.theme.LocalAppUiSettings
import net.nosial.socialapp.theme.SocialColors
import net.nosial.socialapp.ui.admin.ReportAbuseDialog
import net.nosial.socialapp.ui.common.TextPromptDialog

private val MailFolders: List<Pair<String, ImageVector>> = listOf(
    "Inbox" to Icons.Outlined.Inbox,
    "All" to Icons.Outlined.AllInbox,
    "Flagged" to Icons.Outlined.Flag,
    "Drafts" to Icons.Outlined.Drafts,
    "Invitations" to Icons.Outlined.MarkEmailUnread,
    "Notifications" to Icons.Outlined.Notifications,
    "Shared" to Icons.Outlined.People,
    "Sent" to Icons.AutoMirrored.Outlined.Send,
    "Archive" to Icons.Outlined.Archive,
    "Spam" to Icons.Outlined.Report,
    "Trash" to Icons.Outlined.Delete,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun InboxDialogs(
    state: InboxState,
    onToast: (String) -> Unit,
) {
    val accent = LocalAppUiSettings.current.accent

    if (state.showFolders) {
        FoldersSheet(state = state, accent = accent)
    }

    if (state.showOrganize) {
        MailOrganizeDialog(
            account = state.account,
            onChanged = state::refreshMetadata,
            onDismiss = { state.showOrganize = false },
            onToast = onToast,
        )
    }

    state.composeRequest?.let { req ->
        ComposeLetterDialog(
            account = state.account,
            request = req,
            sending = state.sending,
            error = state.sendError,
            deliveryOutcomes = state.deliveryOutcomes,
            onDismiss = state::dismissCompose,
            onSavedDraft = {
                onToast("Draft saved")
                if (state.folder == "Drafts") state.loadMailbox("Drafts")
            },
            onQueueSend = state::queueSend,
            onRetryFailed = { letter, failedRecipients ->
                state.retryFailed(letter, failedRecipients, req.forwardOfId)
            },
            onToast = onToast,
        )
    }

    state.confirmPermanentDelete?.let { ids ->
        AlertDialog(
            onDismissRequest = { state.confirmPermanentDelete = null },
            title = { Text("Delete permanently?") },
            text = { Text("Remove ${ids.size} message(s) permanently? This cannot be undone.") },
            confirmButton = {
                Button(onClick = { state.deletePermanently(ids) }) { Text("Delete forever") }
            },
            dismissButton = {
                TextButton(onClick = { state.confirmPermanentDelete = null }) { Text("Cancel") }
            },
        )
    }

    state.reportMailDetail?.let { detail ->
        ReportAbuseDialog(
            targetLabel = "Mail from ${detail.from}",
            destinationServer = detail.from.substringAfter('@', "home server"),
            evidenceSummary = detail.subject.ifBlank { detail.body.take(100) },
            onDismiss = { state.reportMailDetail = null },
            onSubmit = { reason, note -> state.account.admin.reportMailMessage(detail.id, reason, note) },
            onToast = onToast,
        )
    }

    state.exportDetail?.let { detail ->
        TextPromptDialog(
            title = "Export mail",
            label = "Passphrase (optional)",
            confirmFieldLabel = "Confirm passphrase",
            obscure = true,
            confirmLabel = "Export",
            onDismiss = { state.exportDetail = null },
            onConfirm = { pass -> state.exportMail(detail, pass) },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FoldersSheet(state: InboxState, accent: Color) {
    ModalBottomSheet(
        onDismissRequest = { state.showFolders = false },
        containerColor = SocialColors.CardBg,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 20.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Folders",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = {
                    state.showFolders = false
                    state.showOrganize = true
                }) { Text("Organize") }
            }
            for ((name, icon) in MailFolders) {
                val active = name == state.folder
                ListItem(
                    colors = ListItemDefaults.colors(
                        containerColor = if (active) lerp(SocialColors.CardBg, accent, 0.22f) else Color.Transparent,
                    ),
                    leadingContent = { Icon(icon, null) },
                    content = { Text(name) },
                    modifier = Modifier.clickable {
                        state.showFolders = false
                        if (name == "Notifications") {
                            state.switchFolder(name, name, notifications = true)
                        } else {
                            state.switchFolder(name, name, notifications = false)
                            state.loadMailbox(name)
                        }
                    },
                )
            }
            if (state.customFolders.isNotEmpty()) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = SocialColors.Divider)
                Text(
                    "Custom folders",
                    fontSize = 13.sp,
                    color = SocialColors.TextMuted,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
                )
                for (cf in state.customFolders) {
                    val active = cf.id == state.folder
                    ListItem(
                        colors = ListItemDefaults.colors(
                            containerColor = if (active) lerp(SocialColors.CardBg, accent, 0.22f) else Color.Transparent,
                        ),
                        leadingContent = { Icon(Icons.Outlined.Folder, null) },
                        content = { Text(cf.name) },
                        modifier = Modifier.clickable {
                            state.showFolders = false
                            state.switchFolder(cf.id, cf.name, notifications = false)
                            state.loadMailbox(cf.id)
                        },
                    )
                }
            }
            if (state.mailLabels.isNotEmpty()) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = SocialColors.Divider)
                Text(
                    "Labels",
                    fontSize = 13.sp,
                    color = SocialColors.TextMuted,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
                )
                for (lbl in state.mailLabels) {
                    val key = "label:${lbl.id}"
                    val active = key == state.folder
                    ListItem(
                        colors = ListItemDefaults.colors(
                            containerColor = if (active) lerp(SocialColors.CardBg, accent, 0.22f) else Color.Transparent,
                        ),
                        leadingContent = { Icon(Icons.AutoMirrored.Outlined.Label, null) },
                        content = { Text(lbl.name) },
                        modifier = Modifier.clickable {
                            state.showFolders = false
                            state.switchFolder(key, "Label: ${lbl.name}", notifications = false)
                            state.loadMailbox(key)
                        },
                    )
                }
            }
        }
    }
}
