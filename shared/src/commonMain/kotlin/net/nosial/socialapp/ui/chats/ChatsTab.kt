package net.nosial.socialapp.ui.chats

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.model.SyncStatus
import net.nosial.socialapp.platform.OnMediaBackground
import net.nosial.socialapp.platform.PlatformBackHandler
import net.nosial.socialapp.platform.playAudio
import net.nosial.socialapp.ui.common.ResizableSplitPane
import net.nosial.socialapp.ui.common.attempt

@Composable
fun ChatsTab(
    account: SocialAccount,
    wide: Boolean,
    accountAvatar: (@Composable () -> Unit)?,
    pendingPeer: String?,
    onConsumedPendingPeer: () -> Unit,
    pendingChatId: String? = null,
    onConsumedPendingChatId: () -> Unit = {},
    liveRevision: Int = 0,
    syncStatus: SyncStatus? = null,
    onVisibleChatChange: (String?) -> Unit = {},
    onRetryOutbox: (() -> Unit)? = null,
    onReconcileHistory: (() -> Unit)? = null,
    onToast: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()

    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    val state = remember(account) {
        ChatsState(
            account = account,
            scope = scope,
            onVisibleChatChange = onVisibleChatChange,
            onToast = onToast,
        )
    }

    PlatformBackHandler(enabled = !wide && state.selected != null) {
        state.selectChat(null)
    }

    OnMediaBackground { state.playingId = null }
    LaunchedEffect(account, state.selected?.id, state.playingId) {
        val chat = state.selected ?: return@LaunchedEffect
        val id = state.playingId ?: return@LaunchedEffect
        attempt {
            val data = state.loadChatFileBytes(chat.id, id) ?: error("Could not download audio.")
            playAudio(data)
        }.onFailure { onToast("Could not play this audio. Use Save audio to open it in another player.") }
        if (state.playingId == id) state.playingId = null
    }

    LaunchedEffect(account, liveRevision) {
        state.refreshAll()
    }

    LaunchedEffect(pendingPeer) {
        val peer = pendingPeer
        if (!peer.isNullOrBlank()) {
            onConsumedPendingPeer()
            state.startDirectWith(peer)
        }
    }

    LaunchedEffect(pendingChatId, state.conversations, state.chatsLoadedOnce) {
        val chatId = pendingChatId
        if (!chatId.isNullOrBlank()) {
            val match = state.conversations.firstOrNull { it.id == chatId || it.peer == chatId }
            if (match != null) {
                onConsumedPendingChatId()
                state.selectChat(match)
            } else if (state.chatsLoadedOnce) {
                onConsumedPendingChatId()
            }
        }
    }

    ResizableSplitPane(
        wide = wide,
        showDetail = state.selected != null,
        master = {
            ChatListPane(
                state = state,
                accountAvatar = accountAvatar,
                syncStatus = syncStatus,
                onRetryOutbox = onRetryOutbox,
                onReconcileHistory = onReconcileHistory,
            )
        },
        detail = {
            ChatThreadPane(
                state = state,
                wide = wide,
                liveRevision = liveRevision,
                onCopyText = { text, toast ->
                    clipboard.setText(AnnotatedString(text))
                    onToast(toast)
                },
            )
        },
    )

    ChatDialogsHost(
        state = state,
        onCopyText = { text, toast ->
            clipboard.setText(AnnotatedString(text))
            onToast(toast)
        },
        onToast = onToast,
    )
}
