package net.nosial.socialapp

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.model.SocialBackend
import net.nosial.socialapp.model.defaultBackend
import net.nosial.socialapp.platform.DeviceSession
import net.nosial.socialapp.platform.PlatformEnv
import net.nosial.socialapp.theme.AppUiSettings
import net.nosial.socialapp.theme.SocialAppTheme
import net.nosial.socialapp.ui.AccessScreen
import net.nosial.socialapp.ui.SocialShell

/** The signed-in account and its device session, kept outside the UI so Android can recreate its activity. */
@Stable
class AppState(
    val session: DeviceSession,
    initialAccount: SocialAccount? = null,
) {
    var account by mutableStateOf(initialAccount)
    var signOutWarning by mutableStateOf<String?>(null)
    var notice by mutableStateOf<String?>(null)

    /** Whether to open the saved session right away; not after signing out, when it is another account's. */
    var openSaved by mutableStateOf(true)

    /** Disconnects without ending the server session. */
    fun close() {
        val open = account ?: return
        account = null
        CoroutineScope(Dispatchers.Default).launch { runCatching { open.disconnect() } }
    }
}

@Composable
fun SocialAppRoot(
    backend: SocialBackend = remember { defaultBackend() },
    initialAccount: SocialAccount? = null,
    initialTab: Int = 0,
    uiSettings: AppUiSettings = remember { AppUiSettings() },
    useCustomFont: Boolean = true,
    session: DeviceSession = remember { DeviceSession(PlatformEnv.appDataDir()) },
    state: AppState = remember { AppState(session, initialAccount) },
) {
    SocialAppTheme(settings = uiSettings, useCustomFont = useCustomFont) {
        val current = state.account
        if (current == null) {
            AccessScreen(
                backend = backend,
                session = state.session,
                initialError = state.signOutWarning,
                openSaved = state.openSaved,
                onAuthenticated = { account, notice ->
                    state.signOutWarning = null
                    state.notice = notice
                    state.account = account
                },
            )
        } else {
            SocialShell(
                account = current,
                backend = backend,
                initialTab = initialTab,
                session = state.session,
                notice = state.notice,
                onNoticeShown = { state.notice = null },
                onSignedOut = { warning ->
                    state.signOutWarning = warning
                    state.notice = null
                    state.openSaved = false
                    state.account = null
                },
            )
        }
    }
}
