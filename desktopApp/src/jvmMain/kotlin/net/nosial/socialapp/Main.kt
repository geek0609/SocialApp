package net.nosial.socialapp

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import net.nosial.socialapp.platform.AccountStore
import net.nosial.socialapp.platform.DesktopTrayHost
import net.nosial.socialapp.platform.PlatformEnv
import net.nosial.socialapp.platform.ignoreFailure
import java.io.File
import javax.swing.SwingUtilities
import java.awt.Window as AwtWindow

private const val MAX_OPEN_FILE_BYTES = 16L * 1024L * 1024L
private val SUPPORTED_OPEN_EXTS = setOf("sbkey", "sbmail", "sbchat", "sbpost")

fun main(args: Array<String>) = application {
    val scope = rememberCoroutineScope()
    val store = remember { AccountStore(PlatformEnv.appDataDir()) }
    val appState = remember { AppState(store = store) }
    val windowState = rememberWindowState(width = 1240.dp, height = 820.dp)
    var windowVisible by remember { mutableStateOf(true) }
    var activeWindow by remember { mutableStateOf<AwtWindow?>(null) }
    var quitting by remember { mutableStateOf(false) }
    var stayRunningInTray by remember {
        mutableStateOf(
            store.activeSlotId()?.let { store.prefsFor(it).stayRunningInTray } ?: false,
        )
    }

    LaunchedEffect(Unit) {
        val path = args.firstOrNull()?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        val file = File(path)
        val ext = file.name.substringAfterLast('.', "").lowercase()
        when {
            !file.isFile || !file.canRead() -> {
                appState.notice = "Could not open ${file.name}: file is not readable."
            }
            ext !in SUPPORTED_OPEN_EXTS -> {
                appState.notice = "Unsupported Socialbox file type: ${file.name}"
            }
            file.length() !in 1L..MAX_OPEN_FILE_BYTES -> {
                appState.notice = "Could not open ${file.name}. Choose a Socialbox file up to 16 MB."
            }
            else -> {
                val bytes = withContext(Dispatchers.IO) { runCatching { file.readBytes() }.getOrNull() }
                if (bytes != null) {
                    appState.openExternalFile(file.name, bytes)
                } else {
                    appState.notice = "Could not read ${file.name}."
                }
            }
        }
    }

    fun bringToFront() {
        windowState.isMinimized = false
        windowVisible = true
        activeWindow?.let { win ->
            SwingUtilities.invokeLater {
                ignoreFailure {
                    win.toFront()
                    win.requestFocus()
                }
            }
        }
    }

    fun quitApp() {
        if (quitting) return
        quitting = true
        DesktopTrayHost.uninstall()
        scope.launch {
            withTimeoutOrNull(3_000L) {
                ignoreFailure { appState.closeAndWait() }
            }
            exitApplication()
        }
    }

    DisposableEffect(Unit) {
        DesktopTrayHost.install(
            onOpen = { bringToFront() },
            onQuit = { quitApp() },
            onNotificationClick = { target ->
                bringToFront()
                appState.routeFromNotification(target)
            },
        )
        onDispose { DesktopTrayHost.uninstall() }
    }

    Window(
        visible = windowVisible,
        onCloseRequest = {
            if (stayRunningInTray && DesktopTrayHost.isInstalled()) {
                windowVisible = false
            } else {
                quitApp()
            }
        },
        title = "SocialApp",
        state = windowState,
    ) {
        LaunchedEffect(window) { activeWindow = window }
        SocialAppRoot(
            state = appState,
            onStayRunningInTrayChange = { stayRunningInTray = it },
        )
    }
}
