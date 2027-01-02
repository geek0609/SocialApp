package net.nosial.socialapp.ui.boards

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.platform.PlatformBackHandler
import net.nosial.socialapp.ui.common.ResizableSplitPane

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
    val state = remember(account) { BoardsState(account, scope, onToast) }

    PlatformBackHandler(enabled = !wide && (state.activePost != null || state.activeBoard != null)) {
        state.navigateBack()
    }

    LaunchedEffect(account) {
        state.loadTimeline()
    }

    ResizableSplitPane(
        wide = wide,
        showDetail = state.activePost != null || state.activeBoard != null,
        master = {
            BoardFeedPane(
                state = state,
                wide = wide,
                accountAvatar = accountAvatar,
            )
        },
        detail = {
            BoardDetailPane(
                state = state,
                onCopyLink = { link ->
                    clipboard.setText(AnnotatedString(link))
                    onToast("Copied link: $link")
                },
            )
        },
    )

    BoardDialogs(state = state, onToast = onToast)
}
