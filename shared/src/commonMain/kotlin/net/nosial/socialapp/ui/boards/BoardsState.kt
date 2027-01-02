package net.nosial.socialapp.ui.boards

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import net.nosial.socialapp.model.BoardPost
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.model.SpaceSummary
import net.nosial.socialapp.ui.common.attempt
import net.nosial.socialapp.ui.common.saveFile

@Stable
internal class BoardsState(
    val account: SocialAccount,
    private val scope: CoroutineScope,
    private val onToast: (String) -> Unit,
) {
    var search by mutableStateOf("")
    var domainSearch by mutableStateOf("")
    var commentInput by mutableStateOf("")

    var feed by mutableStateOf("Timeline")
    var sort by mutableStateOf("Hot")
    var followed by mutableStateOf<List<SpaceSummary>>(emptyList())
    private var directoryPage by mutableLongStateOf(0L)
    private var directoryQuery: Pair<String, String> = "" to ""
    private var directoryRequest = 0
    var hasMoreBoards by mutableStateOf(false)
    private var postsPage by mutableLongStateOf(0L)
    var hasMorePosts by mutableStateOf(false)
    var discovered by mutableStateOf<List<SpaceSummary>>(emptyList())
    var timeline by mutableStateOf<List<BoardPost>>(emptyList())

    var activeBoard by mutableStateOf<SpaceSummary?>(null)
    var boardPosts by mutableStateOf<List<BoardPost>>(emptyList())

    var activePost by mutableStateOf<BoardPost?>(null)
    var comments by mutableStateOf<List<BoardPost>>(emptyList())
    var collapsed by mutableStateOf<Set<String>>(emptySet())
    var replyingComment by mutableStateOf<BoardPost?>(null)

    var loading by mutableStateOf(false)
    private var boardRequest = 0
    private var postRequest = 0
    var loadingBoard by mutableStateOf(false)
    var loadingComments by mutableStateOf(false)
    var timelineError by mutableStateOf<String?>(null)
    var boardError by mutableStateOf<String?>(null)
    var commentsError by mutableStateOf<String?>(null)
    var sendingComment by mutableStateOf(false)

    var showBoardsSheet by mutableStateOf(false)
    var showCreateBoard by mutableStateOf(false)
    var manageBoardAddress by mutableStateOf<String?>(null)
    var editingPost by mutableStateOf<BoardPost?>(null)
    var reportPostTarget by mutableStateOf<BoardPost?>(null)
    var newPostTarget by mutableStateOf<SpaceSummary?>(null)
    var showNewPostDialog by mutableStateOf(false)
    var exportPost by mutableStateOf<BoardPost?>(null)

    val filteredTimeline: List<BoardPost>
        get() {
            val q = search.trim().lowercase()
            return if (q.isEmpty()) {
                timeline
            } else {
                timeline.filter { p ->
                    p.title.lowercase().contains(q) ||
                        p.text.lowercase().contains(q) ||
                        p.board.lowercase().contains(q)
                }
            }
        }

    val visibleComments: List<BoardPost>
        get() = buildList {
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

    fun navigateBack() {
        if (activePost != null) {
            activePost = null
        } else {
            activeBoard = null
        }
    }

    fun selectFeedTab(tab: String) {
        feed = tab
        if (tab == "Discover") searchDirectory() else loadTimeline()
    }

    fun openNewPostPicker(preferredBoard: SpaceSummary? = activeBoard) {
        val defaultTarget = preferredBoard ?: followed.firstOrNull()
        if (defaultTarget == null) {
            onToast("Follow or create a board first.")
        } else {
            newPostTarget = defaultTarget
            showNewPostDialog = true
        }
    }

    fun toggleCollapsed(commentId: String) {
        collapsed = if (commentId in collapsed) collapsed - commentId else collapsed + commentId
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
                    if (next) {
                        onToast("Could not load more posts.")
                    } else {
                        boardError = e.message ?: "The server did not answer."
                    }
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

    fun pressBotButton(author: String, action: String, itemId: String, board: String) {
        scope.launch {
            attempt { account.bots.pressButton(author, action, itemId, "", board) }
                .onSuccess { onToast("Sent action: $action") }
                .onFailure { onToast("Button failed: ${it.message}") }
        }
    }

    fun togglePin(post: BoardPost) {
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
    }

    fun toggleLock(post: BoardPost) {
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
    }

    fun deletePost(post: BoardPost) {
        scope.launch {
            attempt { account.spaces.deleteBoardItem(post.board, post.id) }
                .onSuccess {
                    onToast("Deleted post")
                    activePost = null
                    activeBoard?.let { openBoard(it) } ?: loadTimeline()
                }
                .onFailure { onToast("Delete failed: ${it.message}") }
        }
    }

    fun createBoard(domain: String, handle: String, title: String, description: String, privateSpace: Boolean) {
        showCreateBoard = false
        scope.launch {
            runCatching {
                val created = account.spaces.createBoardWithOptions(domain, handle, title, description, privateSpace)
                if (!privateSpace) account.boards.follow(created.address, true)
                created
            }.onSuccess { created ->
                loadTimeline()
                onToast("Created board ${created.title}")
                openBoard(created)
            }.onFailure { e -> onToast("Could not create board: ${e.message}") }
        }
    }

    fun editPost(target: BoardPost, title: String, body: String) {
        editingPost = null
        scope.launch {
            attempt { account.spaces.editBoardItem(target.board, target.id, title, body) }
                .onSuccess {
                    val updated = target.copy(
                        title = title,
                        text = body,
                        bodyNodes = emptyList(),
                    )
                    updatePostEverywhere(updated)
                    onToast("Post updated")
                    openPost(updated)
                }
                .onFailure { onToast("Edit failed: ${it.message}") }
        }
    }

    fun publishPost(chosen: SpaceSummary, title: String, body: String) {
        showNewPostDialog = false
        scope.launch {
            runCatching { account.boards.writePost(chosen.address, "", title, body) }
                .onSuccess {
                    onToast("Posted in ${chosen.title}")
                    if (activeBoard?.address == chosen.address) openBoard(chosen) else loadTimeline()
                }
                .onFailure { e -> onToast("Could not publish post: ${e.message}") }
        }
    }

    fun exportPost(post: BoardPost, passphrase: String) {
        exportPost = null
        scope.launch {
            runCatching { account.boards.exportPost(post.board, post.id, passphrase) }
                .onSuccess { bytes ->
                    val safe = post.title.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "post" }
                    val saved = saveFile("$safe.sbpost", bytes, onToast)
                    if (saved != null) onToast("Exported post to $saved")
                }
                .onFailure { e -> onToast("Export failed: ${e.message}") }
        }
    }
}
