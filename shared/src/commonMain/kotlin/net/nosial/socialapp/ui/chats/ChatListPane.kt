package net.nosial.socialapp.ui.chats

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import net.nosial.socialapp.model.SyncStatus
import net.nosial.socialapp.platform.PlatformEnv
import net.nosial.socialapp.theme.LocalAppUiSettings
import net.nosial.socialapp.theme.SocialColors
import net.nosial.socialapp.ui.common.Avatar
import net.nosial.socialapp.ui.common.EmptyView
import net.nosial.socialapp.ui.common.SearchPill
import net.nosial.socialapp.ui.common.SectionTabRow

@Composable
internal fun ChatListPane(
    state: ChatsState,
    accountAvatar: (@Composable () -> Unit)?,
    syncStatus: SyncStatus?,
    onRetryOutbox: (() -> Unit)?,
    onReconcileHistory: (() -> Unit)?,
) {
    val accent = LocalAppUiSettings.current.accent

    Scaffold(
        containerColor = SocialColors.SurfaceBg,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { if (!state.busy) state.showNewChatSheet = true },
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ) {
                Icon(Icons.Outlined.Edit, contentDescription = "New chat")
            }
        },
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            SearchPill(
                value = state.search,
                onValueChange = { state.search = it },
                hint = if (state.filter == "Discover") "Filter groups" else "Search chats",
                trailing = accountAvatar,
            )
            SectionTabRow(
                tabs = listOf("All", "Unread", "Direct", "Groups", "Discover"),
                selected = state.filter,
                onSelect = { tab ->
                    state.filter = tab
                    if (tab == "Discover") state.searchGroups()
                },
            )
            if (syncStatus != null) {
                val needsAttention = !syncStatus.connected || syncStatus.pendingOutbox > 0 || syncStatus.directGapDays > 0
                if (needsAttention) {
                    SyncStatusBanner(
                        syncStatus = syncStatus,
                        onRetryOutbox = onRetryOutbox,
                        onReconcileHistory = onReconcileHistory,
                    )
                }
            }
            state.error?.let { errMsg ->
                Surface(
                    color = SocialColors.Danger.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = errMsg,
                        color = SocialColors.Danger,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
            }
            if (state.busy || state.loadingDirectory) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            if (state.filter == "Discover") {
                DiscoverGroupsList(state)
            } else {
                val rows = state.filteredConversations
                if (rows.isEmpty()) {
                    EmptyView(
                        icon = Icons.Outlined.Forum,
                        title = "No chats yet",
                        subtitle = "Start a direct chat or browse groups on your server.",
                        action = {
                            Button(onClick = { state.showNewChatSheet = true }) {
                                Text("New chat")
                            }
                        },
                    )
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        itemsIndexed(rows, key = { _, c -> c.id }) { _, row ->
                            val isSelected = row.id == state.selected?.id
                            val bg = if (isSelected) lerp(SocialColors.SurfaceBg, accent, 0.2f) else Color.Transparent
                            ListItem(
                                colors = ListItemDefaults.colors(containerColor = bg),
                                leadingContent = { Avatar(row.title, isGroup = row.isGroup) },
                                headlineContent = {
                                    Text(
                                        text = row.title,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                supportingContent = {
                                    Text(
                                        text = (if (row.id in state.pins) "Pinned · " else "") +
                                            if (row.isGroup) row.peer else row.state,
                                        color = SocialColors.TextMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                modifier = Modifier.clickable { state.selectChat(row) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SyncStatusBanner(
    syncStatus: SyncStatus,
    onRetryOutbox: (() -> Unit)?,
    onReconcileHistory: (() -> Unit)?,
) {
    Surface(
        color = SocialColors.CardBg,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = buildString {
                        if (!syncStatus.connected) append("Offline — showing local history")
                        if (syncStatus.pendingOutbox > 0) {
                            if (isNotEmpty()) append(" · ")
                            append("${syncStatus.pendingOutbox} queued send(s)")
                        }
                        if (syncStatus.directGapDays > 0) {
                            if (isNotEmpty()) append(" · ")
                            append("History gaps detected")
                        }
                    },
                    color = SocialColors.TextSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f),
                )
                if (syncStatus.pendingOutbox > 0 && onRetryOutbox != null) {
                    TextButton(onClick = onRetryOutbox, contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Text("Retry", fontSize = 12.sp)
                    }
                }
                if (syncStatus.directGapDays > 0 && onReconcileHistory != null) {
                    TextButton(onClick = onReconcileHistory, contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Text("Sync devices", fontSize = 12.sp)
                    }
                }
            }
            if (syncStatus.lastSyncedMs > 0L) {
                Text(
                    "Last synced ${PlatformEnv.formatTimestamp(syncStatus.lastSyncedMs)}",
                    color = SocialColors.TextMuted,
                    fontSize = 11.sp,
                )
            }
        }
    }
    HorizontalDivider(color = SocialColors.Divider)
}

@Composable
private fun DiscoverGroupsList(state: ChatsState) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(
            value = state.domainSearch,
            onValueChange = { state.domainSearch = it },
            placeholder = { Text("Server domain (empty = yours)", maxLines = 1) },
            singleLine = true,
            modifier = Modifier.weight(1f),
        )
        Button(enabled = !state.loadingDirectory, onClick = { state.searchGroups() }) {
            Text("Search")
        }
    }
    if (state.discoveredGroups.isEmpty()) {
        EmptyView(
            icon = Icons.Outlined.Groups,
            title = "No public groups found",
            subtitle = "Search another server domain or create a group.",
            action = {
                OutlinedButton(onClick = { state.showCreateGroupDialog = true }) {
                    Text("Create group")
                }
            },
        )
    } else {
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            itemsIndexed(state.discoveredGroups, key = { _, g -> g.address }) { _, g ->
                val already = state.conversations.any { it.id == g.address }
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Avatar(g.address, isGroup = true) },
                    headlineContent = { Text(g.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = {
                        Text(
                            text = buildString {
                                append("${g.address} · ${g.count} members")
                                if (g.description.isNotBlank()) append("\n${g.description}")
                            },
                            color = SocialColors.TextMuted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    trailingContent = {
                        if (already) {
                            AssistChip(onClick = {}, label = { Text("Joined") })
                        } else {
                            Button(
                                enabled = !state.busy,
                                onClick = { state.joinDiscoveredGroup(g.address) },
                            ) {
                                Text("Join")
                            }
                        }
                    },
                )
            }
            if (state.moreGroups) {
                item {
                    TextButton(enabled = !state.loadingDirectory, onClick = { state.searchGroups(true) }) {
                        Text("Load more groups")
                    }
                }
            }
        }
    }
}
