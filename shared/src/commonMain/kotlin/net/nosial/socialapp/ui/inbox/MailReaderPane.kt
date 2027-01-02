package net.nosial.socialapp.ui.inbox

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Forward
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.automirrored.outlined.ReplyAll
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.nosial.socialapp.model.MailDetail
import net.nosial.socialapp.platform.PlatformEnv
import net.nosial.socialapp.theme.LocalAppUiSettings
import net.nosial.socialapp.theme.SocialColors
import net.nosial.socialapp.ui.common.Avatar
import net.nosial.socialapp.ui.common.EmptyView
import net.nosial.socialapp.ui.common.MarkupView
import net.nosial.socialapp.ui.common.formatBytes

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MailReaderPane(
    state: InboxState,
    wide: Boolean,
    onCopyLink: (String) -> Unit,
) {
    if (state.loadingDetail) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }
    val detail = state.selectedDetail
    if (detail == null) {
        EmptyView(
            icon = Icons.Outlined.MarkEmailRead,
            title = "Select a message",
            subtitle = "Open mail, invitations or shared notifications from the list.",
        )
        return
    }

    val accent = LocalAppUiSettings.current.accent
    var overflowOpen by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = SocialColors.SurfaceBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = SocialColors.BarBg),
                navigationIcon = {
                    if (!wide) {
                        IconButton(onClick = { state.selectedDetail = null }) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
                title = {},
                actions = {
                    IconButton(onClick = { state.moveMails(listOf(detail.id), "Archive") }) {
                        Icon(Icons.Outlined.Archive, contentDescription = "Archive")
                    }
                    IconButton(onClick = { state.moveMails(listOf(detail.id), "Trash") }) {
                        Icon(Icons.Outlined.Delete, contentDescription = "Trash")
                    }
                    IconButton(onClick = { state.toggleThreadMuted(detail) }) {
                        Icon(
                            if (state.threadMuted) Icons.Outlined.NotificationsOff else Icons.Outlined.Notifications,
                            contentDescription = if (state.threadMuted) "Unmute thread" else "Mute thread",
                        )
                    }
                    Box {
                        IconButton(onClick = { overflowOpen = true }) {
                            Icon(Icons.Outlined.MoreVert, contentDescription = "More")
                        }
                        MailDetailOverflowMenu(
                            detail = detail,
                            state = state,
                            expanded = overflowOpen,
                            onDismiss = { overflowOpen = false },
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
            ) {
                MailReaderHeader(detail, state)
                HorizontalDivider(modifier = Modifier.padding(vertical = 14.dp), color = SocialColors.Divider)

                MarkupView(
                    nodes = detail.bodyNodes,
                    fallbackText = detail.body.ifBlank { "(No text content)" },
                    fontSize = 15.sp,
                    onLinkClick = onCopyLink,
                )

                MailReaderExtras(detail, state, accent)
            }

            MailReaderActionBar(detail, state)
        }
    }
}

@Composable
private fun MailDetailOverflowMenu(
    detail: MailDetail,
    state: InboxState,
    expanded: Boolean,
    onDismiss: () -> Unit,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuItem(
            text = { Text("Export .sbmail") },
            onClick = {
                onDismiss()
                state.exportDetail = detail
            },
        )
        DropdownMenuItem(
            text = { Text("Move to Inbox") },
            onClick = {
                onDismiss()
                state.moveMails(listOf(detail.id), "Inbox")
            },
        )
        for (cf in state.customFolders) {
            DropdownMenuItem(
                text = { Text("Move to ${cf.name}") },
                onClick = {
                    onDismiss()
                    state.moveMails(listOf(detail.id), cf.id)
                },
            )
        }
        DropdownMenuItem(
            text = { Text("Report spam") },
            onClick = {
                onDismiss()
                state.moveMails(listOf(detail.id), "Spam")
            },
        )
        DropdownMenuItem(
            text = { Text("Report abuse", color = SocialColors.Danger) },
            onClick = {
                onDismiss()
                state.reportMailDetail = detail
            },
        )
        DropdownMenuItem(
            text = { Text("Delete permanently", color = SocialColors.Danger) },
            leadingIcon = { Icon(Icons.Outlined.DeleteForever, null, tint = SocialColors.Danger) },
            onClick = {
                onDismiss()
                state.confirmPermanentDelete = listOf(detail.id)
            },
        )
    }
}

@Composable
private fun MailReaderHeader(detail: MailDetail, state: InboxState) {
    Text(detail.subject, fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(10.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Avatar(detail.from, size = 38.dp)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = detail.from,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (detail.verified) {
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Outlined.VerifiedUser,
                        contentDescription = "Verified",
                        tint = SocialColors.Verified,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            Text(
                text = PlatformEnv.formatTimestamp(detail.time),
                color = SocialColors.TextMuted,
                fontSize = 12.5.sp,
            )
        }
    }
    if (detail.to.isNotEmpty()) {
        Spacer(Modifier.height(6.dp))
        Text("To: ${detail.to.joinToString()}", color = SocialColors.TextMuted, fontSize = 12.sp)
    }
    if (detail.cc.isNotEmpty()) {
        Text("Cc: ${detail.cc.joinToString()}", color = SocialColors.TextMuted, fontSize = 12.sp)
    }
    if (detail.bcc.isNotEmpty()) {
        Text("Bcc: ${detail.bcc.joinToString()}", color = SocialColors.TextMuted, fontSize = 12.sp)
    }

    if (state.mailLabels.isNotEmpty()) {
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for (lbl in state.mailLabels) {
                FilterChip(
                    selected = lbl.id in detail.labels,
                    onClick = { state.toggleLabel(detail, lbl.id) },
                    label = { Text(lbl.name) },
                )
            }
        }
    }

    if (detail.readReceiptRequested) {
        Spacer(Modifier.height(10.dp))
        OutlinedButton(onClick = { state.sendReadReceipt(detail) }) {
            Text("Send read receipt")
        }
    }
}

@Composable
private fun MailReaderExtras(detail: MailDetail, state: InboxState, accent: Color) {
    if (detail.attachments.isNotEmpty()) {
        Spacer(Modifier.height(20.dp))
        Text(
            "Attachments",
            color = SocialColors.TextMuted,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(8.dp))
        for (att in detail.attachments) {
            Card(
                colors = CardDefaults.cardColors(containerColor = SocialColors.CardBg),
                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
            ) {
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Icon(Icons.Outlined.AttachFile, null) },
                    headlineContent = { Text(att.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = { Text("${formatBytes(att.size)} · ${att.contentType}", color = SocialColors.TextMuted) },
                    trailingContent = {
                        IconButton(onClick = { state.downloadAttachment(att) }) {
                            Icon(Icons.Outlined.Download, contentDescription = "Download")
                        }
                    },
                )
            }
        }
    }

    if (state.detailDeliveries.isNotEmpty() || state.detailReceipts.isNotEmpty()) {
        Spacer(Modifier.height(16.dp))
        Card(colors = CardDefaults.cardColors(containerColor = SocialColors.CardBg)) {
            Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Delivery & read status", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                for (d in state.detailDeliveries) {
                    Text(
                        "${d.recipient}: ${d.status}" + if (d.reason.isNotBlank()) " (${d.reason})" else "",
                        color = if (d.status == "Failed") SocialColors.Danger else SocialColors.TextMuted,
                        fontSize = 12.sp,
                    )
                }
                for (r in state.detailReceipts) {
                    val readText = if (r.readAt > 0L) "Read ${PlatformEnv.formatTimestamp(r.readAt)}" else "Unread"
                    Text("${r.recipient}: $readText", color = SocialColors.Verified, fontSize = 12.sp)
                }
            }
        }
    }

    if (state.threadEntries.size > 1) {
        Spacer(Modifier.height(16.dp))
        Text(
            "Thread (${state.threadEntries.size} messages)",
            color = SocialColors.TextMuted,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(6.dp))
        for (tm in state.threadEntries) {
            val active = tm.id == detail.id
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (active) lerp(SocialColors.CardBg, accent, 0.25f) else SocialColors.CardBg,
                ),
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp).clickable {
                    if (!active) state.openMailDetail(tm.id)
                },
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(tm.from, fontWeight = FontWeight.Medium, fontSize = 13.sp)
                    Text(
                        tm.snippet.ifBlank { tm.subject },
                        color = SocialColors.TextMuted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }

    if (detail.kind != "mail") {
        Spacer(Modifier.height(22.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { state.answerInvite(detail, accept = true) },
                modifier = Modifier.weight(1f),
            ) { Text("Accept") }
            OutlinedButton(
                onClick = { state.answerInvite(detail, accept = false) },
                modifier = Modifier.weight(1f),
            ) { Text("Decline") }
        }
    }
}

@Composable
private fun MailReaderActionBar(detail: MailDetail, state: InboxState) {
    Surface(color = SocialColors.BarBg, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(onClick = { state.openReply(detail) }) {
                Icon(Icons.AutoMirrored.Outlined.Reply, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Reply")
            }
            OutlinedButton(onClick = { state.openReplyAll(detail) }) {
                Icon(Icons.AutoMirrored.Outlined.ReplyAll, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Reply all")
            }
            OutlinedButton(onClick = { state.openForward(detail) }) {
                Icon(Icons.AutoMirrored.Outlined.Forward, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Forward")
            }
            OutlinedButton(onClick = { state.exportDetail = detail }) {
                Icon(Icons.Outlined.Download, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Export")
            }
        }
    }
}
