package org.socialbox.socialapp

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import org.socialbox.socialapp.model.SocialAccount
import org.socialbox.socialapp.model.SocialBackend
import org.socialbox.socialapp.model.defaultBackend
import org.socialbox.socialapp.theme.AppUiSettings
import org.socialbox.socialapp.theme.SocialAppTheme
import org.socialbox.socialapp.ui.AccessScreen
import org.socialbox.socialapp.ui.SocialShell

@Composable
fun SocialAppRoot(
    backend: SocialBackend = remember { defaultBackend() },
    initialAccount: SocialAccount? = null,
    initialTab: Int = 0,
    uiSettings: AppUiSettings = remember { AppUiSettings() },
    useCustomFont: Boolean = true,
) {
    var activeAccount by remember { mutableStateOf(initialAccount) }

    SocialAppTheme(settings = uiSettings, useCustomFont = useCustomFont) {
        val current = activeAccount
        if (current == null) {
            AccessScreen(
                backend = backend,
                checkSavedSession = true,
                onAuthenticated = { activeAccount = it },
            )
        } else {
            SocialShell(
                account = current,
                backend = backend,
                initialTab = initialTab,
                onSignedOut = { activeAccount = null },
            )
        }
    }
}
