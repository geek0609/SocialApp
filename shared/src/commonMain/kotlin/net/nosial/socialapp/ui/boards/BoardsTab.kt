package net.nosial.socialapp.ui.boards

import net.nosial.socialapp.ui.admin.ReportAbuseDialog
import net.nosial.socialapp.ui.common.Avatar
import net.nosial.socialapp.ui.common.ComposerField
import net.nosial.socialapp.ui.common.CreateSpaceOptionsDialog
import net.nosial.socialapp.ui.common.EmptyView
import net.nosial.socialapp.ui.common.MarkupView
import net.nosial.socialapp.ui.common.ResizableSplitPane
import net.nosial.socialapp.ui.common.SearchPill
import net.nosial.socialapp.ui.common.SectionTabRow
import net.nosial.socialapp.ui.common.SendButton
import net.nosial.socialapp.ui.common.SpaceManagementDialog
import net.nosial.socialapp.ui.common.TextPromptDialog
import net.nosial.socialapp.ui.common.attempt
import net.nosial.socialapp.ui.common.saveFile
import net.nosial.socialapp.ui.common.startLine

import androidx.compose.material3.ButtonDefaults
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Article
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.ModeComment
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import net.nosial.socialapp.model.BoardPost
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.model.SpaceSummary
import net.nosial.socialapp.platform.PlatformBackHandler
import net.nosial.socialapp.platform.PlatformEnv
import net.nosial.socialapp.theme.SocialColors

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BoardsTab(
    account: SocialAccount,
    wide: Boolean,
    accountAvatar: (@Composable () -> Unit)?,
    onToast: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    var search by remember { mutableStateOf("") }
    var domainSearch by remember { mutableStateOf("") }
    var commentInput by remember { mutableStateOf("") }

    var feed by remember { mutableStateOf("Timeline") }
    var sort by remember { mutableStateOf("Hot") }
    var followed by remember { mutableStateOf<List<SpaceSummary>>(emptyList()) }
    var directoryPage by remember { mutableStateOf(0L) }
    var directoryQuery by remember { mutableStateOf("" to "") }
    var directoryRequest by remember { mutableIntStateOf(0) }
    var hasMoreBoards by remember { mutableStateOf(false) }
    var postsPage by remember { mutableStateOf(0L) }
    var hasMorePosts by remember { mutableStateOf(false) }
    var discovered by remember { mutableStateOf<List<SpaceSummary>>(emptyList()) }
    var timeline by remember { mutableStateOf<List<BoardPost>>(emptyList()) }

    var activeBoard by remember { mutableStateOf<SpaceSummary?>(null) }
    var boardPosts by remember { mutableStateOf<List<BoardPost>>(emptyList()) }

    var activePost by remember { mutableStateOf<BoardPost?>(null) }
    var comments by remember { mutableStateOf<List<BoardPost>>(emptyList()) }
    var collapsed by remember { mutableStateOf<Set<String>>(emptySet()) }
    var replyingComment by remember { mutableStateOf<BoardPost?>(null) }

    var loading by remember { mutableStateOf(false) }
    // Each open post or board gets a new number, so a late answer for an earlier one is dropped
    var boardRequest by remember { mutableIntStateOf(0) }
    var postRequest by remember { mutableIntStateOf(0) }
    var loadingBoard by remember { mutableStateOf(false) }
    var loadingComments by remember { mutableStateOf(false) }
    var timelineError by remember { mutableStateOf<String?>(null) }
    var boardError by remember { mutableStateOf<String?>(null) }
    var commentsError by remember { mutableStateOf<String?>(null) }
    var sendingComment by remember { mutableStateOf(false) }

    var showBoardsSheet by remember { mutableStateOf(false) }
    var showCreateBoard by remember { mutableStateOf(false) }
    var manageBoardAddress by remember { mutableStateOf<String?>(null) }
    var editingPost by remember { mutableStateOf<BoardPost?>(null) }
    var reportPostTarget by remember { mutableStateOf<BoardPost?>(null) }
    var newPostTarget by remember { mutableStateOf<SpaceSummary?>(null) }
    var showNewPostDialog by remember { mutableStateOf(false) }
    var exportPost by remember { mutableStateOf<BoardPost?>(null) }

    PlatformBackHandler(enabled = !wide && (activePost != null || activeBoard != null)) {
        if (activePost != null) {
            activePost = null
        } else {
            activeBoard = null
        }
    }

    fun loadTimeline() {
        scope.launch {
            loading = true
            timelineError = null
            attempt {
                val subs = account.boards.list()
                val items = account.boards.timeline(50)
                subs to items
            }.onSuccess { (subs, items) ->
                followed = subs
                timeline = items
                loading = false
            }.onFailure { e ->
                timelineError = e.message?.takeIf { it.isNotBlank() } ?: "Could not load timeline."
                loading = false
            }
        }
    }

    fun updatePostEverywhere(updated: BoardPost) {
        timeline = timeline.map { if (it.id == updated.id && it.board == updated.board) updated else it }
        boardPosts = boardPosts.map { if (it.id == updated.id && it.board == updated.board) updated else it }
        comments = comments.map { if (it.id == updated.id && it.board == updated.board) updated else it }
        if (activePost?.id == updated.id && activePost?.board == updated.board) activePost = updated
    }

    fun searchDirectory(next: Boolean = false) {
        val request = ++directoryRequest
        val criteria = if (next) directoryQuery else domainSearch.trim() to search.trim()
        val page = if (next) directoryPage + 1 else 1L
        loading = true
        scope.launch {
            val result = attempt { account.boards.directory(criteria.first, criteria.second, page) }
            if (request != directoryRequest) return@launch
            loading = false
            result.onSuccess { rows ->
                val old = if (next) discovered else emptyList()
                discovered = (old + rows).distinctBy { it.address }
                directoryPage = page
                directoryQuery = criteria
                hasMoreBoards = discovered.size > old.size
            }.onFailure { onToast("Could not load board directory.") }
        }
    }

    fun openBoard(board: SpaceSummary, targetSort: String = sort, next: Boolean = false) {
        val page = if (next) postsPage + 1 else 1L
        if (activeBoard?.address != board.address) boardPosts = emptyList()
        activeBoard = board
        activePost = null
        boardError = null
        loadingBoard = true
        val request = ++boardRequest
        scope.launch {
            val result = attempt { account.boards.posts(board.address, targetSort, page) }
            if (request != boardRequest) return@launch
            loadingBoard = false
            result
                .onSuccess { rows ->
                    val old = if (next) boardPosts else emptyList()
                    boardPosts = (old + rows).distinctBy { it.id }
                    postsPage = page
                    hasMorePosts = boardPosts.size > old.size
                }
                .onFailure { e ->
                    if (next) onToast("Could not load more posts.")
                    else boardError = e.message ?: "The server did not answer."
                }
        }
    }

    fun openPost(post: BoardPost) {
        if (activePost?.id != post.id) {
            comments = emptyList()
            commentInput = ""
            replyingComment = null
            collapsed = emptySet()
        }
        activePost = post
        commentsError = null
        loadingComments = true
        val request = ++postRequest
        scope.launch {
            val result = attempt { account.boards.comments(post.board, post.id) }
            if (request != postRequest) return@launch
            loadingComments = false
            result
                .onSuccess { comments = it }
                .onFailure { e -> commentsError = e.message ?: "The server did not answer." }
        }
    }

    fun toggleFollow(board: SpaceSummary) {
        val isFollowing = followed.any { it.address == board.address }
        scope.launch {
            runCatching { account.boards.follow(board.address, !isFollowing) }
                .onSuccess {
                    loadTimeline()
                    onToast(if (isFollowing) "Unfollowed ${board.title}" else "Following ${board.title}")
                }
                .onFailure { e -> onToast("Could not update board subscription: ${e.message}") }
        }
    }

    fun vote(item: BoardPost, value: Int) {
        scope.launch {
            runCatching { account.boards.vote(item.board, item.id, value) }
                .onSuccess { updated ->
                    timeline = timeline.map { if (it.id == updated.id) updated else it }
                    boardPosts = boardPosts.map { if (it.id == updated.id) updated else it }
                    comments = comments.map { if (it.id == updated.id) updated else it }
                    if (activePost?.id == updated.id) activePost = updated
                }
                .onFailure { e -> onToast("Vote failed: ${e.message}") }
        }
    }

    fun submitComment() {
        val post = activePost ?: return
        val text = commentInput.trim()
        if (text.isEmpty() || sendingComment) return
        val parent = replyingComment?.id ?: post.id
        sendingComment = true
        scope.launch {
            attempt { account.boards.writePost(post.board, parent, "", text) }
                .onSuccess {
                    if (activePost?.id == post.id) {
                        commentInput = ""
                        replyingComment = null
                        openPost(post)
                    }
                }
                .onFailure { e -> onToast("Comment failed: ${e.message}") }
            sendingComment = false
        }
    }

    LaunchedEffect(account) {
        loadTimeline()
    }

    val feedPane: @Composable () -> Unit = {
        val q = search.trim().lowercase()
        val posts = remember(timeline, q) {
            timeline.filter { p ->
                q.isEmpty() ||
                    p.title.lowercase().contains(q) ||
                    p.text.lowercase().contains(q) ||
                    p.board.lowercase().contains(q)
            }
        }
        val showFeedFab = !(wide && activeBoard != null && activePost == null)

        Scaffold(
            containerColor = SocialColors.SurfaceBg,
            floatingActionButton = {
                if (showFeedFab) {
                    ExtendedFloatingActionButton(
                        onClick = {
                            val defaultTarget = activeBoard ?: followed.firstOrNull()
                            if (defaultTarget == null) {
                                onToast("Follow or create a board first.")
                            } else {
                                newPostTarget = defaultTarget
                                showNewPostDialog = true
                            }
                        },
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
                    value = search,
                    onValueChange = { search = it },
                    hint = "Search boards and posts",
                    leading = {
                        IconButton(onClick = { showBoardsSheet = true }) {
                            Icon(Icons.Outlined.Menu, contentDescription = "Your boards", tint = SocialColors.TextMuted)
                        }
                    },
                    trailing = accountAvatar,
                )
                SectionTabRow(
                    tabs = listOf("Timeline", "Discover"),
                    selected = feed,
                    onSelect = { tab ->
                        feed = tab
                        if (tab == "Discover") searchDirectory() else loadTimeline()
                    },
                )
                if (loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())

                if (feed == "Discover") {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = domainSearch,
                            onValueChange = { domainSearch = it },
                            placeholder = { Text("Server domain (empty = yours)", maxLines = 1) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        Button(onClick = { searchDirectory() }) { Text("Search") }
                    }
                    if (discovered.isEmpty()) {
                        EmptyView(
                            icon = Icons.Outlined.GridView,
                            title = "No boards found",
                            action = {
                                OutlinedButton(onClick = { showCreateBoard = true }) {
                                    Text("Create board")
                                }
                            },
                        )
                    } else {
                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                            items(discovered, key = { it.address }) { b ->
                                val joined = followed.any { it.address == b.address }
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
                                            OutlinedButton(onClick = { toggleFollow(b) }) { Text("Joined") }
                                        } else {
                                            Button(onClick = { toggleFollow(b) }) { Text("Join") }
                                        }
                                    },
                                    modifier = Modifier.clickable { openBoard(b) },
                                )
                            }
                            if (hasMoreBoards) item {
                                TextButton(enabled = !loading, onClick = { searchDirectory(true) }) { Text("Load more boards") }
                            }
                        }
                    }
                } else {
                    if (timelineError != null) {
                        Surface(
                            color = SocialColors.Danger.copy(alpha = 0.12f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(timelineError!!, color = SocialColors.Danger, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                TextButton(onClick = { loadTimeline() }) { Text("Retry") }
                            }
                        }
                    }
                    if (posts.isEmpty()) {
                        EmptyView(
                            icon = Icons.Outlined.GridView,
                            title = if (timelineError != null) "Could not load timeline" else "No posts in your timeline",
                            subtitle = timelineError ?: "Follow boards in Discover or create one on your server.",
                            action = {
                                if (timelineError != null) {
                                    Button(onClick = { loadTimeline() }) { Text("Retry") }
                                } else {
                                    Button(
                                        onClick = {
                                            feed = "Discover"
                                            searchDirectory()
                                        },
                                    ) { Text("Discover boards") }
                                }
                            },
                        )
                    } else {
                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                            items(posts, key = { it.id }) { post ->
                                BoardPostCard(
                                    post = post,
                                    showBoard = true,
                                    onOpen = { openPost(post) },
                                    onVote = { v -> vote(post, v) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val detailPane: @Composable () -> Unit = {
        val post = activePost
        val board = activeBoard
        when {
            post != null -> {
                Scaffold(
                    containerColor = SocialColors.BarBg,
                    topBar = {
                        TopAppBar(
                            colors = TopAppBarDefaults.topAppBarColors(containerColor = SocialColors.BarBg),
                            navigationIcon = {
                                IconButton(onClick = { activePost = null }) {
                                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                                }
                            },
                            title = { Text(post.board, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            actions = {
                                IconButton(onClick = { exportPost = post }) {
                                    Icon(Icons.Outlined.Download, contentDescription = "Export .sbpost")
                                }
                            },
                        )
                    },
                ) { innerPadding ->
                    Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                        if (loadingComments) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth().background(SocialColors.SurfaceBg)) {
                            item("post_header") {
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
                                                    Text("Pinned", color = MaterialTheme.colorScheme.primary, fontSize = 11.5.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
                                                }
                                            }
                                            if (post.locked) {
                                                Surface(shape = RoundedCornerShape(8.dp), color = SocialColors.Danger.copy(alpha = 0.16f)) {
                                                    Text("Locked", color = SocialColors.Danger, fontSize = 11.5.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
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
                                            onLinkClick = { link ->
                                                clipboard.setText(AnnotatedString(link))
                                                onToast("Copied link: $link")
                                            },
                                            onButtonClick = { action ->
                                                scope.launch {
                                                    attempt { account.bots.pressButton(post.author, action, post.id, "", post.board) }
                                                        .onSuccess { onToast("Sent action: $action") }
                                                        .onFailure { onToast("Button failed: ${it.message}") }
                                                }
                                            },
                                        )
                                    }
                                    Spacer(Modifier.height(14.dp))
                                    FlowRow(
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        VotePill(score = post.score, onVote = { v -> vote(post, v) })
                                        TextButton(onClick = { editingPost = post }) { Text("Edit") }
                                        TextButton(onClick = {
                                            val nextPinned = !post.pinned
                                            scope.launch {
                                                attempt { account.spaces.moderateBoardItem(post.board, post.id, if (nextPinned) "pin" else "unpin") }
                                                    .onSuccess {
                                                        val updated = post.copy(pinned = nextPinned)
                                                        updatePostEverywhere(updated)
                                                        onToast(if (nextPinned) "Pinned" else "Unpinned")
                                                        openPost(updated)
                                                    }
                                                    .onFailure { onToast("Pin failed: ${it.message}") }
                                            }
                                        }) { Text(if (post.pinned) "Unpin" else "Pin") }
                                        TextButton(onClick = {
                                            val nextLocked = !post.locked
                                            scope.launch {
                                                attempt { account.spaces.moderateBoardItem(post.board, post.id, if (nextLocked) "lock" else "unlock") }
                                                    .onSuccess {
                                                        val updated = post.copy(locked = nextLocked)
                                                        updatePostEverywhere(updated)
                                                        if (nextLocked) replyingComment = null
                                                        onToast(if (nextLocked) "Locked" else "Unlocked")
                                                        openPost(updated)
                                                    }
                                                    .onFailure { onToast("Lock failed: ${it.message}") }
                                            }
                                        }) { Text(if (post.locked) "Unlock" else "Lock") }
                                        TextButton(onClick = {
                                            scope.launch {
                                                attempt { account.spaces.deleteBoardItem(post.board, post.id) }
                                                    .onSuccess {
                                                        onToast("Deleted post")
                                                        activePost = null
                                                        activeBoard?.let { openBoard(it) } ?: loadTimeline()
                                                    }
                                                    .onFailure { onToast("Delete failed: ${it.message}") }
                                            }
                                        }) { Text("Delete", color = SocialColors.Danger) }
                                        TextButton(onClick = { reportPostTarget = post }) {
                                            Text("Report", color = SocialColors.Danger)
                                        }
                                    }
                                }
                                HorizontalDivider(color = SocialColors.Divider)
                                Text(
                                    text = "Comments (${comments.size})",
                                    color = SocialColors.TextMuted,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                )
                            }
                            if (commentsError != null) {
                                item("comments_error") {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        Text("Could not load comments: $commentsError", color = SocialColors.TextMuted)
                                        Spacer(Modifier.height(8.dp))
                                        OutlinedButton(onClick = { openPost(post) }) { Text("Retry") }
                                    }
                                }
                            }
                            if (comments.isEmpty()) {
                                if (!loadingComments && commentsError == null) {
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
                                val visibleComments = buildList {
                                    var hiddenDepth: Int? = null
                                    for (c in comments) {
                                        if (hiddenDepth != null) {
                                            if (c.depth > hiddenDepth) continue
                                            hiddenDepth = null
                                        }
                                        add(c)
                                        if (c.id in collapsed) {
                                            hiddenDepth = c.depth
                                        }
                                    }
                                }
                                items(visibleComments, key = { it.id }) { c ->
                                    val isCollapsed = c.id in collapsed
                                    val indentDp = ((c.depth - 1).coerceIn(0, 5) * 16).dp
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 16.dp + indentDp, end = 16.dp, top = 8.dp, bottom = 8.dp)
                                            .then(if (indentDp > 0.dp) Modifier.startLine(SocialColors.ThreadGuideLine, 2.dp).padding(start = 12.dp) else Modifier),
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.fillMaxWidth().clickable {
                                                    collapsed = if (isCollapsed) collapsed - c.id else collapsed + c.id
                                                },
                                            ) {
                                                Avatar(c.author, size = 22.dp)
                                                Spacer(Modifier.width(6.dp))
                                                Text(c.author, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                                if (c.author == post.author) {
                                                    Spacer(Modifier.width(6.dp))
                                                    Text(
                                                        "OP",
                                                        fontSize = 11.5.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.primary,
                                                    )
                                                }
                                                Spacer(Modifier.width(6.dp))
                                                Text(PlatformEnv.formatTimestamp(c.time), color = SocialColors.TextMuted, fontSize = 12.sp)
                                                Spacer(Modifier.weight(1f))
                                                if (isCollapsed) {
                                                    Text("Collapsed", color = SocialColors.TextMuted, fontSize = 12.sp)
                                                }
                                            }
                                            if (!isCollapsed) {
                                                Spacer(Modifier.height(5.dp))
                                                MarkupView(
                                                    nodes = c.bodyNodes,
                                                    fallbackText = c.text,
                                                    fontSize = 14.5.sp,
                                                    onLinkClick = { link ->
                                                        clipboard.setText(AnnotatedString(link))
                                                        onToast("Copied link: $link")
                                                    },
                                                    onButtonClick = { action ->
                                                        scope.launch {
                                                            attempt { account.bots.pressButton(c.author, action, c.id, "", c.board) }
                                                                .onSuccess { onToast("Sent action: $action") }
                                                                .onFailure { onToast("Button failed: ${it.message}") }
                                                        }
                                                    },
                                                )
                                                Spacer(Modifier.height(6.dp))
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                ) {
                                                    VotePill(score = c.score, onVote = { v -> vote(c, v) })
                                                    if (!post.locked) {
                                                        TextButton(
                                                            onClick = { replyingComment = c },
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
                            }
                        }

                        if (!post.locked && replyingComment != null) {
                            Surface(color = SocialColors.BarBg, modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.AutoMirrored.Outlined.Reply, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Replying to ${replyingComment!!.author}", fontSize = 13.sp, modifier = Modifier.weight(1f))
                                    IconButton(onClick = { replyingComment = null }) {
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
                                        value = commentInput,
                                        onValueChange = { commentInput = it },
                                        hint = "Add a comment",
                                        modifier = Modifier.weight(1f),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    SendButton(
                                        enabled = commentInput.trim().isNotEmpty() && !sendingComment,
                                        description = "Send comment",
                                        onClick = { submitComment() },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            board != null -> {
                val joined = followed.any { it.address == board.address }
                Scaffold(
                    containerColor = SocialColors.SurfaceBg,
                    topBar = {
                        TopAppBar(
                            colors = TopAppBarDefaults.topAppBarColors(containerColor = SocialColors.BarBg),
                            navigationIcon = {
                                IconButton(onClick = { activeBoard = null }) {
                                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                                }
                            },
                            title = { Text(board.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            actions = {
                                TextButton(onClick = { manageBoardAddress = board.address }) { Text("Manage") }
                                Box(modifier = Modifier.padding(end = 8.dp)) {
                                    if (joined) {
                                        OutlinedButton(onClick = { toggleFollow(board) }) { Text("Joined") }
                                    } else {
                                        Button(onClick = { toggleFollow(board) }) { Text("Join") }
                                    }
                                }
                            },
                        )
                    },
                    floatingActionButton = {
                        ExtendedFloatingActionButton(
                            onClick = {
                                newPostTarget = board
                                showNewPostDialog = true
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
                                        selected = sort == s,
                                        onClick = {
                                            sort = s
                                            openBoard(board, s)
                                        },
                                        label = { Text(s) },
                                    )
                                }
                            }
                        }
                        if (loadingBoard) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        if (boardError != null) {
                            EmptyView(
                                icon = Icons.Outlined.Article,
                                title = "Could not load posts",
                                subtitle = boardError!!,
                                action = {
                                    OutlinedButton(onClick = { openBoard(board) }) { Text("Retry") }
                                },
                            )
                        } else if (boardPosts.isEmpty()) {
                            if (!loadingBoard) EmptyView(icon = Icons.Outlined.Article, title = "No posts yet")
                        } else {
                            LazyColumn(modifier = Modifier.fillMaxSize()) {
                                items(boardPosts, key = { it.id }) { p ->
                                    BoardPostCard(
                                        post = p,
                                        showBoard = false,
                                        onOpen = { openPost(p) },
                                        onVote = { v -> vote(p, v) },
                                    )
                                }
                                if (hasMorePosts) item {
                                    TextButton(enabled = !loadingBoard, onClick = { openBoard(board, next = true) }) {
                                        Text("Load more posts")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                EmptyView(
                    icon = Icons.Outlined.GridView,
                    title = "Select a board or post",
                    subtitle = "Browse Timeline or Discover to read discussions.",
                )
            }
        }
    }

    ResizableSplitPane(
        wide = wide,
        showDetail = activePost != null || activeBoard != null,
        master = feedPane,
        detail = detailPane,
    )

    if (showBoardsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showBoardsSheet = false },
            containerColor = SocialColors.CardBg,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 20.dp),
            ) {
                Text(
                    "Your boards",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                )
                for (b in followed) {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { Avatar(b.title, size = 32.dp) },
                        headlineContent = { Text(b.title) },
                        supportingContent = { Text(b.address, color = SocialColors.TextMuted) },
                        modifier = Modifier.clickable {
                            showBoardsSheet = false
                            openBoard(b)
                        },
                    )
                }
                HorizontalDivider(color = SocialColors.Divider)
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Icon(Icons.Outlined.Add, null) },
                    headlineContent = { Text("Create a board") },
                    modifier = Modifier.clickable {
                        showBoardsSheet = false
                        showCreateBoard = true
                    },
                )
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Icon(Icons.Outlined.Explore, null) },
                    headlineContent = { Text("Discover boards") },
                    modifier = Modifier.clickable {
                        showBoardsSheet = false
                        activeBoard = null
                        activePost = null
                        feed = "Discover"
                        searchDirectory()
                    },
                )
            }
        }
    }

    if (showCreateBoard) {
        CreateSpaceOptionsDialog(
            title = "Create board",
            handleLabel = "Board handle",
            handleHint = "cycling",
            nameHint = "Cycling",
            onDismiss = { showCreateBoard = false },
            onCreate = { domain, h, t, d, privateSpace ->
                showCreateBoard = false
                scope.launch {
                    runCatching {
                        val created = account.spaces.createBoardWithOptions(domain, h, t, d, privateSpace)
                        if (!privateSpace) account.boards.follow(created.address, true)
                        created
                    }.onSuccess { created ->
                        loadTimeline()
                        onToast("Created board ${created.title}")
                        openBoard(created)
                    }.onFailure { e -> onToast("Could not create board: ${e.message}") }
                }
            },
        )
    }

    manageBoardAddress?.let { addr ->
        SpaceManagementDialog(
            account = account,
            address = addr,
            isGroup = false,
            onDeleted = {
                activePost = null
                activeBoard = null
                loadTimeline()
            },
            onDismiss = { manageBoardAddress = null },
            onToast = onToast,
        )
    }

    editingPost?.let { target ->
        var editTitle by remember(target) { mutableStateOf(target.title) }
        var editBody by remember(target) { mutableStateOf(target.text) }
        AlertDialog(
            onDismissRequest = { editingPost = null },
            title = { Text("Edit post") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(editTitle, { editTitle = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(editBody, { editBody = it }, label = { Text("Body") }, minLines = 3, maxLines = 6, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = {
                    editingPost = null
                    scope.launch {
                        attempt { account.spaces.editBoardItem(target.board, target.id, editTitle, editBody) }
                            .onSuccess {
                                val updated = target.copy(
                                    title = editTitle,
                                    text = editBody,
                                    bodyNodes = emptyList(),
                                )
                                updatePostEverywhere(updated)
                                onToast("Post updated")
                                openPost(updated)
                            }
                            .onFailure { onToast("Edit failed: ${it.message}") }
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editingPost = null }) { Text("Cancel") } },
        )
    }

    if (showNewPostDialog && newPostTarget != null) {
        NewPostDialog(
            initialBoard = newPostTarget!!,
            boards = followed.ifEmpty { listOf(newPostTarget!!) },
            onDismiss = { showNewPostDialog = false },
            onSubmit = { chosen, title, body ->
                showNewPostDialog = false
                scope.launch {
                    runCatching { account.boards.writePost(chosen.address, "", title, body) }
                        .onSuccess {
                            onToast("Posted in ${chosen.title}")
                            if (activeBoard?.address == chosen.address) openBoard(chosen)
                            else loadTimeline()
                        }
                        .onFailure { e -> onToast("Could not publish post: ${e.message}") }
                }
            },
        )
    }

    reportPostTarget?.let { target ->
        ReportAbuseDialog(
            targetLabel = "Post by ${target.author} in ${target.board}",
            destinationServer = target.board.substringAfter('@', "home server"),
            evidenceSummary = target.title.ifBlank { target.text.take(100) },
            onDismiss = { reportPostTarget = null },
            onSubmit = { reason, note -> account.admin.reportBoardItem(target.board, target.id, reason, note) },
            onToast = onToast,
        )
    }

    exportPost?.let { post ->
        TextPromptDialog(
            title = "Export post",
            label = "Passphrase (optional)",
            confirmFieldLabel = "Confirm passphrase",
            obscure = true,
            confirmLabel = "Export",
            onDismiss = { exportPost = null },
            onConfirm = { pass ->
                exportPost = null
                scope.launch {
                    runCatching { account.boards.exportPost(post.board, post.id, pass) }
                        .onSuccess { bytes ->
                            val safe = post.title.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "post" }
                            val saved = saveFile("$safe.sbpost", bytes, onToast)
                            if (saved != null) onToast("Exported post to $saved")
                        }
                        .onFailure { e -> onToast("Export failed: ${e.message}") }
                }
            },
        )
    }
}

@Composable
private fun VotePill(score: Long, onVote: (Int) -> Unit) {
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
private fun BoardPostCard(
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

@Composable
private fun NewPostDialog(
    initialBoard: SpaceSummary,
    boards: List<SpaceSummary>,
    onDismiss: () -> Unit,
    onSubmit: (board: SpaceSummary, title: String, body: String) -> Unit,
) {
    var chosen by remember(initialBoard) { mutableStateOf(initialBoard) }
    var boardMenuOpen by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New post") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (boards.size > 1) {
                    Box {
                        OutlinedButton(onClick = { boardMenuOpen = true }, modifier = Modifier.fillMaxWidth()) {
                            Text("Board: ${chosen.title}")
                        }
                        DropdownMenu(expanded = boardMenuOpen, onDismissRequest = { boardMenuOpen = false }) {
                            for (b in boards) {
                                DropdownMenuItem(
                                    text = { Text(b.title) },
                                    onClick = {
                                        chosen = b
                                        boardMenuOpen = false
                                    },
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it },
                    label = { Text("Body (optional)") },
                    minLines = 4,
                    maxLines = 7,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                enabled = title.trim().isNotEmpty(),
                onClick = { onSubmit(chosen, title.trim(), body.trim()) },
            ) { Text("Post") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
