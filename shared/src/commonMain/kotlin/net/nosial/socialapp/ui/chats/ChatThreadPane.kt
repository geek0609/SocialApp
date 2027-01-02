package net.nosial.socialapp.ui.chats

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import net.nosial.socialapp.model.Conversation
import net.nosial.socialapp.theme.LocalAppUiSettings
import net.nosial.socialapp.theme.SocialColors
import net.nosial.socialapp.ui.common.Avatar
import net.nosial.socialapp.ui.common.ComposerField
import net.nosial.socialapp.ui.common.EmptyView
import net.nosial.socialapp.ui.common.SendButton

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChatThreadPane(
    state: ChatsState,
    wide: Boolean,
    liveRevision: Int,
    onCopyText: (String, String) -> Unit,
) {
    val chat = state.selected
    if (chat == null) {
        EmptyView(
            icon = Icons.Outlined.Forum,
            title = "Select a conversation",
            subtitle = "Choose a direct chat or group from the list.",
        )
        return
    }

    val scope = rememberCoroutineScope()
    val accent = LocalAppUiSettings.current.accent
    val byId = remember(state.messages) { state.messages.associateBy { it.id } }
    val bubbleMe = lerp(SocialColors.BubbleMeBase, accent, 0.38f)
    val listState = key(chat.id) { rememberLazyListState() }
    var searching by remember(chat.id) { mutableStateOf(false) }
    var query by remember(chat.id) { mutableStateOf("") }

    LaunchedEffect(chat.id, liveRevision) {
        state.refreshTypists(chat.id)
    }

    Scaffold(
        containerColor = SocialColors.BarBg,
        topBar = {
            ChatThreadTopBar(
                state = state,
                chat = chat,
                wide = wide,
                onStartSearch = { searching = true },
                onRefresh = { scope.launch { state.loadMessagesFor(chat, showLoading = true) } },
            )
        },
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            if (state.loadingMessages && state.messages.isNotEmpty()) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            if (state.messagesError != null && state.messages.isNotEmpty()) {
                Surface(
                    color = SocialColors.Danger.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = state.messagesError.orEmpty(),
                            color = SocialColors.Danger,
                            fontSize = 13.sp,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = { scope.launch { state.loadMessagesFor(chat, showLoading = true) } },
                        ) {
                            Text("Retry")
                        }
                    }
                }
            }
            if (searching) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    label = { Text("Search loaded messages") },
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = {
                        TextButton(onClick = {
                            searching = false
                            query = ""
                        }) { Text("Done") }
                    },
                )
            }
            Box(modifier = Modifier.weight(1f).fillMaxWidth().background(SocialColors.SurfaceBg)) {
                when {
                    state.loadingMessages && state.messages.isEmpty() -> {
                        Column(
                            modifier = Modifier.fillMaxSize().testTag("chat_messages_loading"),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            CircularProgressIndicator()
                            Spacer(Modifier.height(12.dp))
                            Text("Loading messages…", color = SocialColors.TextMuted, fontSize = 14.sp)
                        }
                    }
                    state.messagesError != null && state.messages.isEmpty() -> {
                        EmptyView(
                            icon = Icons.Outlined.ErrorOutline,
                            title = "Could not load messages",
                            subtitle = state.messagesError,
                            action = {
                                Button(onClick = { scope.launch { state.loadMessagesFor(chat, showLoading = true) } }) {
                                    Text("Retry")
                                }
                            },
                        )
                    }
                    state.messages.isEmpty() -> {
                        EmptyView(
                            icon = Icons.Outlined.ChatBubbleOutline,
                            title = "No messages yet",
                            subtitle = "Send the first message below.",
                        )
                    }
                    else -> {
                        val reversed = remember(state.messages, query) {
                            val all = state.messages.asReversed()
                            if (query.isBlank()) all else all.filter { it.text.contains(query, ignoreCase = true) }
                        }
                        LazyColumn(
                            state = listState,
                            reverseLayout = true,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier.fillMaxSize().testTag("chat_transcript_list"),
                        ) {
                            if (reversed.isEmpty()) item { Text("No matches in loaded messages") }
                            itemsIndexed(reversed, key = { _, m -> m.id }) { revIdx, msg ->
                                val prev = reversed.getOrNull(revIdx + 1)
                                val firstInGroup = prev == null || prev.author != msg.author
                                val quoted = msg.replyTo?.let { byId[it] }

                                MessageBubbleRow(
                                    chat = chat,
                                    msg = msg,
                                    firstInGroup = firstInGroup,
                                    quoted = quoted,
                                    bubbleMe = bubbleMe,
                                    accent = accent,
                                    imageCache = state.imageCache,
                                    loadChatImage = state::loadChatImage,
                                    onOpenSheet = { state.sheetMessage = msg },
                                    onJumpToReply = { targetId ->
                                        val targetIdx = reversed.indexOfFirst { it.id == targetId }
                                        if (targetIdx >= 0) {
                                            scope.launch { listState.animateScrollToItem(targetIdx) }
                                        }
                                    },
                                    onReact = { emoji -> state.react(chat, msg.id, emoji) },
                                    onOpenImage = { att -> state.viewerImage = chat to att },
                                    onPlayVideo = { att ->
                                        state.playingId = null
                                        state.video = att
                                    },
                                    playingId = state.playingId,
                                    onPlayAudio = { id -> state.playingId = if (id == state.playingId) null else id },
                                    onSaveAttachment = { att -> state.saveAttachment(chat, att) },
                                    onStartDirect = state::startDirectWith,
                                    onCopyLink = { link -> onCopyText(link, "Copied link: $link") },
                                    onPressButton = { action -> state.pressBotButton(chat, msg, action) },
                                )
                            }
                            val hasOlderHistory = state.historyBefore > if (chat.isGroup) 1L else 0L
                            if (hasOlderHistory) {
                                item {
                                    TextButton(
                                        enabled = !state.paging,
                                        onClick = { state.loadOlderMessages(chat) },
                                    ) { Text("Load older messages") }
                                }
                            }
                        }
                    }
                }
            }

            ChatComposerArea(state)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatThreadTopBar(
    state: ChatsState,
    chat: Conversation,
    wide: Boolean,
    onStartSearch: () -> Unit,
    onRefresh: () -> Unit,
) {
    var overflowOpen by remember { mutableStateOf(false) }

    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(containerColor = SocialColors.BarBg),
        navigationIcon = {
            if (!wide) {
                IconButton(onClick = { state.selectChat(null) }) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                }
            }
        },
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().clickable { state.openDetails(chat) },
            ) {
                Avatar(chat.title, size = 36.dp, isGroup = chat.isGroup)
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = chat.title,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (state.selectedChatMuted) {
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Outlined.NotificationsOff,
                                contentDescription = "Muted",
                                tint = SocialColors.TextMuted,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    Text(
                        text = if (chat.isGroup) chat.peer else chat.state,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Normal,
                        color = SocialColors.TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        actions = {
            IconButton(onClick = { state.callChat = chat }) {
                Icon(Icons.Outlined.Call, contentDescription = "Call")
            }
            Box {
                IconButton(onClick = { overflowOpen = true }) {
                    Icon(Icons.Outlined.MoreVert, contentDescription = "More")
                }
                DropdownMenu(
                    expanded = overflowOpen,
                    onDismissRequest = { overflowOpen = false },
                ) {
                    DropdownMenuItem(
                        text = { Text(if (chat.id in state.pins) "Unpin chat" else "Pin chat") },
                        onClick = {
                            overflowOpen = false
                            state.togglePin(chat)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Search messages") },
                        onClick = {
                            overflowOpen = false
                            onStartSearch()
                        },
                    )
                    if (state.editingMessage == null) {
                        DropdownMenuItem(
                            text = { Text("Sync draft") },
                            onClick = {
                                overflowOpen = false
                                state.syncDraft(chat)
                            },
                        )
                    }
                    if (!chat.isGroup) {
                        val lastReceived = state.messages.lastOrNull { !it.mine }
                        if (lastReceived != null) {
                            DropdownMenuItem(
                                text = { Text("Send read receipt") },
                                onClick = {
                                    overflowOpen = false
                                    state.sendReadReceipt(chat, lastReceived.id)
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Previous chats") },
                            onClick = {
                                overflowOpen = false
                                state.openPeerHistory(chat)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Close direct chat") },
                            onClick = {
                                overflowOpen = false
                                state.closing = chat
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Shared files & media") },
                        onClick = {
                            overflowOpen = false
                            state.openSharedFiles(chat)
                        },
                    )
                    if (chat.isGroup) {
                        DropdownMenuItem(
                            text = { Text("Manage group") },
                            onClick = {
                                overflowOpen = false
                                state.manageGroupAddress = chat.id
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Details") },
                        onClick = {
                            overflowOpen = false
                            state.openDetails(chat)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(if (state.selectedChatMuted) "Unmute notifications" else "Mute notifications") },
                        leadingIcon = {
                            Icon(
                                if (state.selectedChatMuted) Icons.Outlined.NotificationsActive else Icons.Outlined.NotificationsOff,
                                contentDescription = null,
                            )
                        },
                        onClick = {
                            overflowOpen = false
                            state.toggleMuteFor(chat)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Refresh") },
                        onClick = {
                            overflowOpen = false
                            onRefresh()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Export .sbchat") },
                        onClick = {
                            overflowOpen = false
                            state.exportTarget = chat
                        },
                    )
                }
            }
        },
    )
}

@Composable
private fun ChatComposerArea(state: ChatsState) {
    val accent = LocalAppUiSettings.current.accent

    if (state.typists.isNotEmpty()) {
        Text(
            text = "${state.typists.joinToString()} typing…",
            color = MaterialTheme.colorScheme.primary,
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
    }

    state.deliveryError?.let { errMsg ->
        Surface(
            color = SocialColors.Danger.copy(alpha = 0.14f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = errMsg,
                color = SocialColors.Danger,
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }

    if (state.replyingTo != null || state.editingMessage != null) {
        Surface(color = SocialColors.BarBg, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (state.editingMessage != null) Icons.Outlined.Edit else Icons.AutoMirrored.Outlined.Reply,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (state.editingMessage != null) {
                            "Edit message"
                        } else {
                            "Replying to ${state.replyingTo!!.author}"
                        },
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = (state.editingMessage ?: state.replyingTo)!!.previewSummary(),
                        color = SocialColors.TextMuted,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = {
                        if (state.editingMessage != null) state.composer = ""
                        state.replyingTo = null
                        state.editingMessage = null
                    },
                ) {
                    Icon(Icons.Outlined.Close, contentDescription = "Cancel", modifier = Modifier.size(18.dp))
                }
            }
        }
    }

    Surface(color = SocialColors.BarBg, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            if (state.editingMessage == null) {
                IconButton(
                    enabled = !state.busy,
                    onClick = { state.attachAndSendFile() },
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AttachFile,
                        contentDescription = "Attach file or image",
                        tint = SocialColors.TextMuted,
                    )
                }
            }
            ComposerField(
                value = state.composer,
                onValueChange = state::onComposerChanged,
                hint = "Message",
                readOnly = state.busy,
                modifier = Modifier
                    .weight(1f)
                    .testTag("chat_composer")
                    .onPreviewKeyEvent { event ->
                        val isEnter = event.key == Key.Enter || event.key == Key.NumPadEnter
                        if (event.type == KeyEventType.KeyDown && isEnter && !event.isShiftPressed) {
                            state.sendCurrentMessage()
                            true
                        } else {
                            false
                        }
                    },
            )
            Spacer(Modifier.width(4.dp))
            if (state.composer.isBlank() && state.editingMessage == null) {
                IconButton(
                    enabled = !state.busy,
                    onClick = {
                        state.playingId = null
                        state.voiceDialog = true
                    },
                ) {
                    Icon(Icons.Outlined.Mic, contentDescription = "Record voice message", tint = accent)
                }
            } else {
                SendButton(
                    enabled = !state.busy && state.composer.trim().isNotEmpty(),
                    description = "Send",
                    onClick = { state.sendCurrentMessage() },
                    modifier = Modifier.testTag("chat_send_button"),
                )
            }
        }
    }
}
