package org.socialbox.socialapp.platform

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.pointer.PointerIcon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image
import java.awt.Cursor
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import javax.swing.SwingUtilities
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

actual object PlatformEnv {
    private val dataRoot: File by lazy {
        val os = System.getProperty("os.name").lowercase(Locale.US)
        val base = when {
            os.contains("win") -> {
                val appData = System.getenv("APPDATA")
                if (!appData.isNullOrBlank()) File(appData, "SocialApp")
                else File(System.getProperty("user.home"), ".socialapp")
            }
            os.contains("mac") -> File(
                System.getProperty("user.home"),
                "Library/Application Support/org.socialbox.socialapp",
            )
            else -> {
                val xdg = System.getenv("XDG_DATA_HOME")
                if (!xdg.isNullOrBlank()) File(xdg, "org.socialbox.socialapp")
                else File(System.getProperty("user.home"), ".local/share/org.socialbox.socialapp")
            }
        }
        base.mkdirs()
        base
    }

    private fun sessionFile(): File = File(dataRoot, "session.sbkey")

    actual fun appDataDir(): String = dataRoot.absolutePath

    actual fun hasSavedSession(): Boolean = sessionFile().exists()

    actual fun readSavedSession(): ByteArray? {
        val f = sessionFile()
        return if (f.exists()) f.readBytes() else null
    }

    actual fun writeSavedSession(bytes: ByteArray) {
        dataRoot.mkdirs()
        sessionFile().writeBytes(bytes)
    }

    actual fun deleteSavedSession() {
        val f = sessionFile()
        if (f.exists()) f.delete()
    }

    actual suspend fun pickFile(title: String): PickedFile? {
        val file = showAwtFileDialog(title = title, mode = FileDialog.LOAD, defaultFile = null) ?: return null
        return withContext(Dispatchers.IO) {
            PickedFile(name = file.name, bytes = file.readBytes())
        }
    }

    actual suspend fun saveFile(suggestedName: String, bytes: ByteArray): String? {
        val file = showAwtFileDialog(title = "Save file", mode = FileDialog.SAVE, defaultFile = suggestedName)
            ?: return null
        return withContext(Dispatchers.IO) {
            file.writeBytes(bytes)
            file.absolutePath
        }
    }

    private suspend fun showAwtFileDialog(
        title: String,
        mode: Int,
        defaultFile: String?,
    ): File? = suspendCoroutine { cont ->
        SwingUtilities.invokeLater {
            try {
                val dialog = FileDialog(null as Frame?, title, mode)
                if (!defaultFile.isNullOrBlank()) {
                    dialog.file = defaultFile
                }
                dialog.isVisible = true
                val dir = dialog.directory
                val name = dialog.file
                dialog.dispose()
                if (dir != null && name != null) {
                    cont.resume(File(dir, name))
                } else {
                    cont.resume(null)
                }
            } catch (_: Throwable) {
                cont.resume(null)
            }
        }
    }

    actual fun decodeImage(bytes: ByteArray): ImageBitmap? {
        if (bytes.isEmpty()) return null
        return runCatching {
            Image.makeFromEncoded(bytes).toComposeImageBitmap()
        }.getOrNull()
    }

    actual fun formatTimestamp(millis: Long): String = formatLocalTimestamp(millis)

    actual fun formatMarkupTime(millis: Long, style: String?): String = formatLocalMarkupTime(millis, style)

    actual fun horizontalResizePointer(): PointerIcon =
        PointerIcon(Cursor(Cursor.E_RESIZE_CURSOR))
}

internal fun formatLocalTimestamp(millis: Long): String {
    if (millis <= 0L) return ""
    val target = Calendar.getInstance().apply { timeInMillis = millis }
    val now = Calendar.getInstance()
    val sameDay = target.get(Calendar.YEAR) == now.get(Calendar.YEAR) &&
        target.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR)
    val pattern = if (sameDay) "HH:mm" else "d MMM"
    return SimpleDateFormat(pattern, Locale.US).format(Date(millis))
}

internal fun formatLocalMarkupTime(millis: Long, style: String?): String {
    if (millis <= 0L) return ""
    val date = Date(millis)
    return when (style) {
        "date" -> SimpleDateFormat("d MMM yyyy", Locale.US).format(date)
        "time" -> SimpleDateFormat("HH:mm", Locale.US).format(date)
        "relative" -> {
            val diffSec = (System.currentTimeMillis() - millis) / 1000L
            val abs = kotlin.math.abs(diffSec)
            val future = diffSec < 0
            val label = when {
                abs < 60 -> "${abs}s"
                abs < 3600 -> "${abs / 60}m"
                abs < 86400 -> "${abs / 3600}h"
                else -> "${abs / 86400}d"
            }
            if (future) "in $label" else "$label ago"
        }
        else -> SimpleDateFormat("d MMM yyyy, HH:mm", Locale.US).format(date)
    }
}
