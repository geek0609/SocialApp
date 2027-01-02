package net.nosial.socialapp.ui.boards

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.ModeComment
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.nosial.socialapp.model.BoardPost
import net.nosial.socialapp.platform.PlatformEnv
import net.nosial.socialapp.theme.SocialColors
import net.nosial.socialapp.ui.common.Avatar
import net.nosial.socialapp.ui.common.EmptyView
import net.nosial.socialapp.ui.common.SearchPill
import net.nosial.socialapp.ui.common.SectionTabRow

@Composable
internal fun BoardFeedPane(
    state: BoardsState,
    wide: Boolean,
    accountAvatar: (@Composable () -> Unit)?,
) {
    val posts = state.filteredTimeline
    val showFeedFab = !(wide && state.activeBoard != null && state.activePost == null)

    Scaffold(
        containerColor = SocialColors.SurfaceBg,
        floatingActionButton = {
            if (showFeedFab) {
                ExtendedFloatingActionButton(
                    onClick = { state.openNewPostPicker() },
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                    text = { Text("Post") },
                )
            }
        },
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            SearchPill(
                value = state.search,
                onValueChange = { state.search = it },
                hint = "Search boards and posts",
                leading = {
                    IconButton(onClick = { state.showBoardsSheet = true }) {
                        Icon(Icons.Outlined.Menu, contentDescription = "Your boards", tint = SocialColors.TextMuted)
                    }
                },
                trailing = accountAvatar,
            )
            SectionTabRow(
                tabs = listOf("Timeline", "Discover"),
                selected = state.feed,
                onSelect = state::selectFeedTab,
            )
            if (state.loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())

            if (state.feed == "Discover") {
                DiscoverBoardsList(state)
            } else {
                TimelinePostsList(state, posts)
            }
        }
    }
}

@Composable
private fun DiscoverBoardsList(state: BoardsState) {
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
        Button(onClick = { state.searchDirectory() }) { Text("Search") }
    }
    if (state.discovered.isEmpty()) {
        EmptyView(
            icon = Icons.Outlined.GridView,
            title = "No boards found",
            action = {
                OutlinedButton(onClick = { state.showCreateBoard = true }) {
                    Text("Create board")
                }
            },
        )
    } else {
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(state.discovered, key = { it.address }) { b ->
                val joined = state.followed.any { it.address == b.address }
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Avatar(b.title) },
                    headlineContent = { Text(b.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = {
                        Text(
                            text = buildString {
                                append("${b.address} · ${b.count} posts")
                                if (b.description.isNotBlank()) append("\n${b.description}")
                            },
                            color = SocialColors.TextMuted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    trailingContent = {
                        if (joined) {
                            OutlinedButton(onClick = { state.toggleFollow(b) }) { Text("Joined") }
                        } else {
                            Button(onClick = { state.toggleFollow(b) }) { Text("Join") }
                        }
                    },
                    modifier = Modifier.clickable { state.openBoard(b) },
                )
            }
            if (state.hasMoreBoards) {
                item {
                    TextButton(enabled = !state.loading, onClick = { state.searchDirectory(true) }) {
                        Text("Load more boards")
                    }
                }
            }
        }
    }
}

@Composable
private fun TimelinePostsList(state: BoardsState, posts: List<BoardPost>) {
    state.timelineError?.let { err ->
        Surface(
            color = SocialColors.Danger.copy(alpha = 0.12f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(err, color = SocialColors.Danger, fontSize = 13.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = state::loadTimeline) { Text("Retry") }
            }
        }
    }
    if (posts.isEmpty()) {
        val err = state.timelineError
        EmptyView(
            icon = Icons.Outlined.GridView,
            title = if (err != null) "Could not load timeline" else "No posts in your timeline",
            subtitle = err ?: "Follow boards in Discover or create one on your server.",
            action = {
                if (err != null) {
                    Button(onClick = state::loadTimeline) { Text("Retry") }
                } else {
                    Button(onClick = { state.selectFeedTab("Discover") }) { Text("Discover boards") }
                }
            },
        )
    } else {
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(posts, key = { it.id }) { post ->
                BoardPostCard(
                    post = post,
                    showBoard = true,
                    onOpen = { state.openPost(post) },
                    onVote = { v -> state.vote(post, v) },
                )
            }
        }
    }
}

@Composable
internal fun VotePill(score: Long, onVote: (Int) -> Unit) {
    Surface(
        shape = RoundedCornerShape(17.dp),
        color = SocialColors.VotePillBg,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(34.dp)) {
            IconButton(onClick = { onVote(1) }, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Outlined.ArrowUpward, contentDescription = "Upvote", modifier = Modifier.size(18.dp))
            }
            Text("$score", fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
            IconButton(onClick = { onVote(-1) }, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Outlined.ArrowDownward, contentDescription = "Downvote", modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
internal fun BoardPostCard(
    post: BoardPost,
    showBoard: Boolean,
    onOpen: () -> Unit,
    onVote: (Int) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(if (showBoard) post.board else post.author, size = 26.dp)
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (showBoard) "${post.board} · ${post.author}" else post.author,
                color = SocialColors.TextMuted,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(PlatformEnv.formatTimestamp(post.time), color = SocialColors.TextMuted, fontSize = 12.sp)
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = post.title.ifBlank { "(Untitled)" },
                fontSize = 16.5.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (post.pinned) {
                Text("Pinned", color = MaterialTheme.colorScheme.primary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            }
            if (post.locked) {
                Text("Locked", color = SocialColors.Danger, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            }
        }
        if (post.text.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = post.text,
                color = SocialColors.TextSecondary,
                fontSize = 14.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VotePill(score = post.score, onVote = onVote)
            Surface(shape = RoundedCornerShape(17.dp), color = SocialColors.VotePillBg) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.height(34.dp).padding(horizontal = 12.dp),
                ) {
                    Icon(Icons.Outlined.ModeComment, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("${post.comments}", fontSize = 13.sp)
                }
            }
        }
    }
    HorizontalDivider(color = SocialColors.Divider)
}
