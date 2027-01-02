package net.nosial.socialapp.ui.common

import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.Desktop
import java.io.File
import java.nio.file.Files

/** Never use the sender's filename to select an OS handler. */
internal fun videoSuffix(bytes: ByteArray): String? {
    if (bytes.size < 12) return null

    fun prefix(offset: Int, value: String) = bytes.decodeToString(offset, offset + value.length) == value
    return when {
        prefix(4, "ftyp") && prefix(8, "qt  ") -> ".mov"
        prefix(4, "ftyp") -> ".mp4"
        prefix(0, "RIFF") && prefix(8, "AVI ") -> ".avi"
        bytes[0] == 0x1a.toByte() && bytes[1] == 0x45.toByte() &&
            bytes[2] == 0xdf.toByte() && bytes[3] == 0xa3.toByte() -> {
            val head = bytes.copyOfRange(0, minOf(bytes.size, 64)).decodeToString()
            if ("webm" in head.lowercase()) ".webm" else ".mkv"
        }
        else -> null
    }
}

@Composable
internal actual fun VideoPlayer(bytes: ByteArray, onError: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var opening by remember { mutableStateOf(false) }
    var temporary by remember(bytes) { mutableStateOf<File?>(null) }
    DisposableEffect(bytes) {
        onDispose {
            temporary?.delete()
            temporary = null
        }
    }

    Text("Open a temporary copy in your default video player. Close the player before closing this dialog.")
    Button(enabled = !opening, onClick = {
        opening = true
        scope.launch {
            attempt {
                val suffix = videoSuffix(bytes) ?: error("Unsupported video format.")
                check(Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN))
                val existing = temporary?.takeIf { it.isFile && it.length() == bytes.size.toLong() }
                val file = existing ?: Files.createTempFile("socialapp-video-", suffix).toFile().also {
                    temporary?.delete()
                    temporary = it
                    it.deleteOnExit()
                }
                try {
                    withContext(Dispatchers.IO) {
                        if (existing == null) {
                            file.writeBytes(bytes)
                        }
                        currentCoroutineContext().ensureActive()
                        Desktop.getDesktop().open(file)
                    }
                } finally {
                    if (!currentCoroutineContext().isActive) {
                        file.delete()
                        if (temporary === file) temporary = null
                    }
                }
            }.onFailure { onError("Could not open the video player. Save the file to play it manually.") }
            opening = false
        }
    }) { Text("Open in video player") }
}
