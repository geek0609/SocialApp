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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Drafts
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.nosial.socialapp.model.MailSummary
import net.nosial.socialapp.platform.PlatformEnv
import net.nosial.socialapp.theme.LocalAppUiSettings
import net.nosial.socialapp.theme.SocialColors
import net.nosial.socialapp.ui.common.Avatar
import net.nosial.socialapp.ui.common.EmptyView
import net.nosial.socialapp.ui.common.SearchPill
import net.nosial.socialapp.ui.common.SectionTabRow

@Composable
internal fun MailListPane(
    state: InboxState,
    accountAvatar: (@Composable () -> Unit)?,
    unreadNotifications: Int,
) {
    val accent = LocalAppUiSettings.current.accent
    val filtered = state.filteredEntries
    val notificationsTabLabel = if (unreadNotifications > 0) "Notifications ($unreadNotifications)" else "Notifications"

    Scaffold(
        containerColor = SocialColors.SurfaceBg,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { state.openNewCompose() },
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                icon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                text = { Text("New message") },
            )
        },
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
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
                selected = if (state.showNotificationsMode) notificationsTabLabel else "Mail",
                onSelect = state::selectSection,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (label in listOf("All", "Unread", "Flagged", "Attachments")) {
                    FilterChip(
                        selected = state.chip == label,
                        onClick = { state.chip = label },
                        label = { Text(label) },
                    )
                }
                FilterChip(
                    selected = state.undoSendEnabled,
                    onClick = { state.undoSendEnabled = !state.undoSendEnabled },
                    label = { Text(if (state.undoSendEnabled) "Undo send: 5s" else "Undo send") },
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = state.folderLabel,
                    color = SocialColors.TextMuted,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.weight(1f))
                if (state.folder != "Drafts") {
                    IconButton(
                        onClick = state::toggleSelectionMode,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            if (state.selectionMode) Icons.Outlined.Close else Icons.Outlined.CheckBox,
                            contentDescription = if (state.selectionMode) "Cancel select" else "Select messages",
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                IconButton(onClick = { state.showOrganize = true }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Outlined.Tune, contentDescription = "Organize mail", modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = { state.loadMailbox() }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Outlined.Refresh, contentDescription = "Refresh", modifier = Modifier.size(18.dp))
                }
            }

            MailListBanners(state)

            if (state.loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            state.error?.let { msg ->
                Text(
                    text = msg,
                    color = SocialColors.Danger,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }

            if (state.folder == "Drafts") {
                DraftsList(state)
            } else if (filtered.isEmpty()) {
                EmptyView(
                    icon = Icons.Outlined.Inbox,
                    title = "Nothing in ${state.folderLabel}",
                )
            } else {
                val pageItems = filtered.take(state.visibleLimit)
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(pageItems, key = { "${state.folder}_${it.id}" }) { item ->
                        MailSummaryRow(
                            item = item,
                            state = state,
                            accent = accent,
                        )
                    }
                    if (filtered.size > state.visibleLimit) {
                        item {
                            Box(modifier = Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                                OutlinedButton(onClick = { state.visibleLimit += 40 }) {
                                    Text("Load more (${filtered.size - state.visibleLimit} left)")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MailListBanners(state: InboxState) {
    if (state.selectionMode && state.selectedIds.isNotEmpty()) {
        Surface(color = SocialColors.CardBg, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("${state.selectedIds.size} selected", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { state.moveMails(state.selectedIds.toList(), "Archive") }) { Text("Archive") }
                TextButton(onClick = { state.moveMails(state.selectedIds.toList(), "Trash") }) { Text("Trash") }
                if (state.folder == "Trash") {
                    TextButton(onClick = { state.confirmPermanentDelete = state.selectedIds.toList() }) {
                        Text("Delete forever", color = SocialColors.Danger)
                    }
                }
            }
        }
    }

    if (state.pendingSend != null) {
        Surface(color = SocialColors.CardBg, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Sending message…", fontSize = 13.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = state::cancelPendingSend) { Text("Undo") }
                TextButton(onClick = state::sendPendingNow) { Text("Send now") }
            }
        }
    }

    state.undoMove?.let { um ->
        Surface(color = SocialColors.CardBg, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val destName = state.customFolders.find { it.id == um.toFolder }?.name ?: um.toFolder
                Text("Moved ${um.ids.size} to $destName", fontSize = 13.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = state::undoLastMove) { Text("Undo") }
                IconButton(onClick = { state.undoMove = null }, modifier = Modifier.size(24.dp)) {
                    Icon(Icons.Outlined.Close, "Dismiss", modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun DraftsList(state: InboxState) {
    if (state.drafts.isEmpty()) {
        EmptyView(icon = Icons.Outlined.Drafts, title = "No saved drafts")
    } else {
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(state.drafts, key = { it.id }) { draft ->
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Icon(Icons.Outlined.Drafts, null) },
                    headlineContent = {
                        Text(
                            draft.subject.ifBlank { "(No subject)" },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    supportingContent = {
                        Text(
                            listOf(draft.to, draft.cc, draft.bcc).filter { it.isNotBlank() }.joinToString(" · ")
                                .ifBlank { draft.body.take(60) },
                            color = SocialColors.TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    trailingContent = {
                        IconButton(onClick = { state.deleteDraft(draft) }) {
                            Icon(Icons.Outlined.Delete, "Delete draft", modifier = Modifier.size(18.dp))
                        }
                    },
                    modifier = Modifier.clickable { state.openDraft(draft) },
                )
            }
        }
    }
}

@Composable
private fun MailSummaryRow(
    item: MailSummary,
    state: InboxState,
    accent: Color,
) {
    val isSelected = state.selectedDetail?.id == item.id
    val isChecked = item.id in state.selectedIds
    val bg = when {
        isChecked || isSelected -> lerp(SocialColors.SurfaceBg, accent, 0.2f)
        else -> Color.Transparent
    }
    ListItem(
        colors = ListItemDefaults.colors(containerColor = bg),
        leadingContent = {
            if (state.selectionMode) {
                Checkbox(
                    checked = isChecked,
                    onCheckedChange = { state.toggleSelectedId(item.id) },
                )
            } else {
                Avatar(item.from)
            }
        },
        headlineContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = item.from,
                    fontWeight = if (item.unread) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = PlatformEnv.formatTimestamp(item.time),
                    fontSize = 12.sp,
                    color = if (item.unread) MaterialTheme.colorScheme.primary else SocialColors.TextMuted,
                )
            }
        },
        supportingContent = {
            Column {
                Text(
                    text = item.subject,
                    color = SocialColors.TextPrimary,
                    fontWeight = if (item.unread) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (item.snippet.isNotBlank()) {
                    Text(
                        text = item.snippet,
                        color = SocialColors.TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (item.labels.isNotEmpty()) {
                    val names = item.labels.mapNotNull { id -> state.mailLabels.find { it.id == id }?.name }
                    if (names.isNotEmpty()) {
                        Text(
                            text = names.joinToString(" · "),
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        },
        trailingContent = {
            IconButton(onClick = { state.toggleFlag(item) }) {
                Icon(
                    imageVector = if (item.flagged) Icons.Filled.Flag else Icons.Outlined.Flag,
                    contentDescription = if (item.flagged) "Unflag" else "Flag",
                    tint = if (item.flagged) MaterialTheme.colorScheme.primary else SocialColors.TextMuted,
                    modifier = Modifier.size(20.dp),
                )
            }
        },
        modifier = Modifier.clickable {
            if (state.selectionMode) {
                state.toggleSelectedId(item.id)
            } else {
                state.openMailDetail(item.id)
            }
        },
    )
}
