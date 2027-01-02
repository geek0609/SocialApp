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

fun main(args: Array<String>) {
    DesktopOpenFileQueue.installOsHandler()
    firstCliFileArg(args)?.let(DesktopOpenFileQueue::enqueue)

    application {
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

        fun openDesktopFile(file: File) {
            scope.launch {
                val outcome = withContext(Dispatchers.IO) { loadDesktopExternalFile(file) }
                when (outcome) {
                    is OpenFileOutcome.Loaded -> {
                        bringToFront()
                        appState.openExternalFile(outcome.file.name, outcome.file.bytes, outcome.file.path)
                    }
                    is OpenFileOutcome.Notice -> {
                        bringToFront()
                        appState.notice = outcome.message
                    }
                }
            }
        }

        fun quitApp() {
            if (quitting) return
            quitting = true
            DesktopOpenFileQueue.detach()
            DesktopTrayHost.uninstall()
            scope.launch {
                withTimeoutOrNull(3_000L) {
                    ignoreFailure { appState.closeAndWait() }
                }
                exitApplication()
            }
        }

        DisposableEffect(Unit) {
            DesktopOpenFileQueue.attach(::openDesktopFile)
            DesktopTrayHost.install(
                onOpen = { bringToFront() },
                onQuit = { quitApp() },
                onNotificationClick = { target ->
                    bringToFront()
                    appState.routeFromNotification(target)
                },
            )
            onDispose {
                DesktopOpenFileQueue.detach()
                DesktopTrayHost.uninstall()
            }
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
            DisposableEffect(window) {
                val dropTarget = installWindowFileDropTarget(window) { files ->
                    files.firstOrNull()?.let(DesktopOpenFileQueue::enqueue)
                }
                onDispose { uninstallWindowFileDropTarget(window, dropTarget) }
            }
            SocialAppRoot(
                desktopWorkspace = true,
                state = appState,
                onStayRunningInTrayChange = { stayRunningInTray = it },
            )
        }
    }
}
