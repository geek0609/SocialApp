package net.nosial.socialapp

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import net.nosial.socialapp.platform.AccountStore
import net.nosial.socialapp.platform.DesktopTrayHost
import net.nosial.socialapp.platform.PlatformEnv
import net.nosial.socialapp.platform.PlatformNotifications

fun main() = application {
    val store = remember { AccountStore(PlatformEnv.appDataDir()) }
    val appState = remember { AppState(store = store) }
    var windowVisible by remember { mutableStateOf(true) }
    var stayRunningInTray by remember {
        mutableStateOf(
            store.activeSlotId()?.let { store.prefsFor(it).stayRunningInTray } ?: false,
        )
    }

    fun quitApp() {
        DesktopTrayHost.uninstall()
        appState.close()
        exitApplication()
    }

    DisposableEffect(Unit) {
        DesktopTrayHost.install(
            onOpen = { windowVisible = true },
            onQuit = { quitApp() },
            onNotificationClick = { target ->
                windowVisible = true
                appState.routeFromNotification(target)
            },
        )
        onDispose { DesktopTrayHost.uninstall() }
    }

    Window(
        visible = windowVisible,
        onCloseRequest = {
            if (stayRunningInTray && PlatformNotifications.isTraySupported()) {
                windowVisible = false
            } else {
                quitApp()
            }
        },
        title = "SocialApp",
        state = rememberWindowState(width = 1240.dp, height = 820.dp),
    ) {
        SocialAppRoot(
            state = appState,
            onStayRunningInTrayChange = { stayRunningInTray = it },
        )
    }
}
