package net.nosial.socialapp.ui.boards

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.nosial.socialapp.model.BoardPost
import net.nosial.socialapp.model.SpaceSummary
import net.nosial.socialapp.platform.PlatformEnv
import net.nosial.socialapp.theme.SocialColors
import net.nosial.socialapp.ui.common.Avatar
import net.nosial.socialapp.ui.common.ComposerField
import net.nosial.socialapp.ui.common.EmptyView
import net.nosial.socialapp.ui.common.MarkupView
import net.nosial.socialapp.ui.common.SendButton
import net.nosial.socialapp.ui.common.startLine

@Composable
internal fun BoardDetailPane(
    state: BoardsState,
    onCopyLink: (String) -> Unit,
) {
    val post = state.activePost
    val board = state.activeBoard
    when {
        post != null -> PostThreadView(post = post, state = state, onCopyLink = onCopyLink)
        board != null -> BoardPostsView(board = board, state = state)
        else -> EmptyView(
            icon = Icons.Outlined.GridView,
            title = "Select a board or post",
            subtitle = "Browse Timeline or Discover to read discussions.",
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun PostThreadView(
    post: BoardPost,
    state: BoardsState,
    onCopyLink: (String) -> Unit,
) {
    Scaffold(
        containerColor = SocialColors.BarBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = SocialColors.BarBg),
                navigationIcon = {
                    IconButton(onClick = { state.activePost = null }) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                title = { Text(post.board, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                actions = {
                    IconButton(onClick = { state.exportPost = post }) {
                        Icon(Icons.Outlined.Download, contentDescription = "Export .sbpost")
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            if (state.loadingComments) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth().background(SocialColors.SurfaceBg)) {
                item("post_header") {
                    PostHeaderCard(post = post, state = state, onCopyLink = onCopyLink)
                    HorizontalDivider(color = SocialColors.Divider)
                    Text(
                        text = "Comments (${state.comments.size})",
                        color = SocialColors.TextMuted,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                }
                state.commentsError?.let { err ->
                    item("comments_error") {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text("Could not load comments: $err", color = SocialColors.TextMuted)
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(onClick = { state.openPost(post) }) { Text("Retry") }
                        }
                    }
                }
                if (state.comments.isEmpty()) {
                    if (!state.loadingComments && state.commentsError == null) {
                        item("no_comments") {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(24.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("No comments yet", color = SocialColors.TextMuted)
                            }
                        }
                    }
                } else {
                    items(state.visibleComments, key = { it.id }) { comment ->
                        BoardCommentRow(
                            comment = comment,
                            post = post,
                            isCollapsed = comment.id in state.collapsed,
                            state = state,
                            onCopyLink = onCopyLink,
                        )
                    }
                }
            }

            if (!post.locked && state.replyingComment != null) {
                Surface(color = SocialColors.BarBg, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.Reply, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Replying to ${state.replyingComment!!.author}", fontSize = 13.sp, modifier = Modifier.weight(1f))
                        IconButton(onClick = { state.replyingComment = null }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Cancel", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            Surface(color = SocialColors.BarBg, modifier = Modifier.fillMaxWidth()) {
                if (post.locked) {
                    Text(
                        text = "This post is locked. New comments are disabled.",
                        color = SocialColors.TextMuted,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                } else {
                    Row(
                        modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        ComposerField(
                            value = state.commentInput,
                            onValueChange = { state.commentInput = it },
                            hint = "Add a comment",
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(4.dp))
                        SendButton(
                            enabled = state.commentInput.trim().isNotEmpty() && !state.sendingComment,
                            description = "Send comment",
                            onClick = state::submitComment,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PostHeaderCard(
    post: BoardPost,
    state: BoardsState,
    onCopyLink: (String) -> Unit,
) {
    Column(modifier = Modifier.padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(post.author, size = 28.dp)
            Spacer(Modifier.width(8.dp))
            Text(
                text = "${post.author} · ${PlatformEnv.formatTimestamp(post.time)}",
                color = SocialColors.TextMuted,
                fontSize = 13.sp,
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = post.title.ifBlank { "(Untitled)" },
            fontSize = 21.sp,
            fontWeight = FontWeight.SemiBold,
        )
        if (post.pinned || post.locked) {
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (post.pinned) {
                    Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)) {
                        Text(
                            "Pinned",
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 11.5.sp,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
                if (post.locked) {
                    Surface(shape = RoundedCornerShape(8.dp), color = SocialColors.Danger.copy(alpha = 0.16f)) {
                        Text(
                            "Locked",
                            color = SocialColors.Danger,
                            fontSize = 11.5.sp,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }
        if (post.bodyNodes.isNotEmpty() || post.text.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            MarkupView(
                nodes = post.bodyNodes,
                fallbackText = post.text,
                fontSize = 15.sp,
                onLinkClick = onCopyLink,
                onButtonClick = { action -> state.pressBotButton(post.author, action, post.id, post.board) },
            )
        }
        Spacer(Modifier.height(14.dp))
        FlowRow(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            VotePill(score = post.score, onVote = { v -> state.vote(post, v) })
            TextButton(onClick = { state.editingPost = post }) { Text("Edit") }
            TextButton(onClick = { state.togglePin(post) }) { Text(if (post.pinned) "Unpin" else "Pin") }
            TextButton(onClick = { state.toggleLock(post) }) { Text(if (post.locked) "Unlock" else "Lock") }
            TextButton(onClick = { state.deletePost(post) }) { Text("Delete", color = SocialColors.Danger) }
            TextButton(onClick = { state.reportPostTarget = post }) { Text("Report", color = SocialColors.Danger) }
        }
    }
}

@Composable
private fun BoardCommentRow(
    comment: BoardPost,
    post: BoardPost,
    isCollapsed: Boolean,
    state: BoardsState,
    onCopyLink: (String) -> Unit,
) {
    val indentDp = ((comment.depth - 1).coerceIn(0, 5) * 16).dp
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp + indentDp, end = 16.dp, top = 8.dp, bottom = 8.dp)
            .then(
                if (indentDp > 0.dp) {
                    Modifier.startLine(SocialColors.ThreadGuideLine, 2.dp).padding(start = 12.dp)
                } else {
                    Modifier
                },
            ),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().clickable { state.toggleCollapsed(comment.id) },
            ) {
                Avatar(comment.author, size = 22.dp)
                Spacer(Modifier.width(6.dp))
                Text(comment.author, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                if (comment.author == post.author) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "OP",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Spacer(Modifier.width(6.dp))
                Text(PlatformEnv.formatTimestamp(comment.time), color = SocialColors.TextMuted, fontSize = 12.sp)
                Spacer(Modifier.weight(1f))
                if (isCollapsed) {
                    Text("Collapsed", color = SocialColors.TextMuted, fontSize = 12.sp)
                }
            }
            if (!isCollapsed) {
                Spacer(Modifier.height(5.dp))
                MarkupView(
                    nodes = comment.bodyNodes,
                    fallbackText = comment.text,
                    fontSize = 14.5.sp,
                    onLinkClick = onCopyLink,
                    onButtonClick = { action -> state.pressBotButton(comment.author, action, comment.id, comment.board) },
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    VotePill(score = comment.score, onVote = { v -> state.vote(comment, v) })
                    if (!post.locked) {
                        TextButton(
                            onClick = { state.replyingComment = comment },
                            colors = ButtonDefaults.textButtonColors(contentColor = SocialColors.TextSecondary),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.Reply, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Reply")
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BoardPostsView(board: SpaceSummary, state: BoardsState) {
    val joined = state.followed.any { it.address == board.address }
    Scaffold(
        containerColor = SocialColors.SurfaceBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = SocialColors.BarBg),
                navigationIcon = {
                    IconButton(onClick = { state.activeBoard = null }) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                title = { Text(board.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                actions = {
                    TextButton(onClick = { state.manageBoardAddress = board.address }) { Text("Manage") }
                    Box(modifier = Modifier.padding(end = 8.dp)) {
                        if (joined) {
                            OutlinedButton(onClick = { state.toggleFollow(board) }) { Text("Joined") }
                        } else {
                            Button(onClick = { state.toggleFollow(board) }) { Text("Join") }
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    state.newPostTarget = board
                    state.showNewPostDialog = true
                },
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                text = { Text("Post") },
            )
        },
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                Text(board.address, color = SocialColors.TextMuted)
                if (board.description.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(board.description)
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (s in listOf("Hot", "New", "Top")) {
                        FilterChip(
                            selected = state.sort == s,
                            onClick = {
                                state.sort = s
                                state.openBoard(board, s)
                            },
                            label = { Text(s) },
                        )
                    }
                }
            }
            if (state.loadingBoard) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            val err = state.boardError
            if (err != null) {
                EmptyView(
                    icon = Icons.AutoMirrored.Outlined.Article,
                    title = "Could not load posts",
                    subtitle = err,
                    action = {
                        OutlinedButton(onClick = { state.openBoard(board) }) { Text("Retry") }
                    },
                )
            } else if (state.boardPosts.isEmpty()) {
                if (!state.loadingBoard) EmptyView(icon = Icons.AutoMirrored.Outlined.Article, title = "No posts yet")
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(state.boardPosts, key = { it.id }) { p ->
                        BoardPostCard(
                            post = p,
                            showBoard = false,
                            onOpen = { state.openPost(p) },
                            onVote = { v -> state.vote(p, v) },
                        )
                    }
                    if (state.hasMorePosts) {
                        item {
                            TextButton(enabled = !state.loadingBoard, onClick = { state.openBoard(board, next = true) }) {
                                Text("Load more posts")
                            }
                        }
                    }
                }
            }
        }
    }
}
