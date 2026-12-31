package net.nosial.socialapp

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.nosial.socialapp.platform.AccountStore
import net.nosial.socialapp.platform.DesktopTrayHost
import net.nosial.socialapp.platform.PlatformEnv
import net.nosial.socialapp.platform.PlatformNotifications
import java.io.File

private const val MAX_OPEN_FILE_BYTES = 16L * 1024L * 1024L

fun main(args: Array<String>) = application {
    val store = remember { AccountStore(PlatformEnv.appDataDir()) }
    val appState = remember { AppState(store = store) }
    var windowVisible by remember { mutableStateOf(true) }
    var stayRunningInTray by remember {
        mutableStateOf(
            store.activeSlotId()?.let { store.prefsFor(it).stayRunningInTray } ?: false,
        )
    }

    LaunchedEffect(Unit) {
        val path = args.firstOrNull()?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        val file = File(path)
        if (file.isFile && file.canRead() && file.length() in 1L..MAX_OPEN_FILE_BYTES) {
            val bytes = withContext(Dispatchers.IO) { runCatching { file.readBytes() }.getOrNull() }
            if (bytes != null) {
                appState.openExternalFile(file.name, bytes)
            }
        }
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
