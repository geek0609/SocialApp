package net.nosial.socialapp.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.pointer.PointerIcon
import com.sun.jna.Native
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import uniffi.socialapp_core.chooseFile
import uniffi.socialapp_core.deleteDeviceKey
import uniffi.socialapp_core.deviceKey
import java.awt.Cursor
import java.awt.FileDialog
import java.awt.Frame
import java.awt.Window
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import javax.swing.SwingUtilities
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine

actual fun systemKeychain(directory: String): DeviceKeychain = object : DeviceKeychain {
    override fun key(create: Boolean): String? = deviceKey(directory, create)
    override fun delete() {
        runCatching { deleteDeviceKey(directory) }
    }
}

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) = Unit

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
                "Library/Application Support/net.nosial.socialapp",
            )
            else -> {
                val xdg = System.getenv("XDG_DATA_HOME")
                if (!xdg.isNullOrBlank()) File(xdg, "net.nosial.socialapp")
                else File(System.getProperty("user.home"), ".local/share/net.nosial.socialapp")
            }
        }
        base.mkdirs()
        base
    }

    actual fun appDataDir(): String = dataRoot.absolutePath

    actual suspend fun pickFile(title: String): PickedFile? {
        val file = chooseFile(title = title, saveAs = null) ?: return null
        return withContext(Dispatchers.IO) {
            PickedFile(name = file.name, bytes = file.inputStream().use { it.readPicked() })
        }
    }

    actual suspend fun saveFile(suggestedName: String, bytes: ByteArray): String? {
        val file = chooseFile(title = "Save file", saveAs = suggestedName)
            ?: return null
        return withContext(Dispatchers.IO) {
            file.writeBytes(bytes)
            file.absolutePath
        }
    }

    private suspend fun chooseFile(title: String, saveAs: String?): File? {
        if (!System.getProperty("os.name").startsWith("Windows")) {
            return showAwtFileDialog(title, if (saveAs == null) FileDialog.LOAD else FileDialog.SAVE, saveAs)
        }
        val window = Window.getWindows().firstOrNull { it.isActive } ?: Window.getWindows().firstOrNull { it.isShowing }
        val handle = window?.let { Native.getWindowID(it) } ?: 0L
        return withContext(Dispatchers.IO) { chooseFile(title, saveAs, handle)?.let(::File) }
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
            } catch (e: Throwable) {
                cont.resumeWithException(e)
            }
        }
    }

    actual fun decodeImage(bytes: ByteArray, maxSide: Int): ImageBitmap? {
        if (bytes.isEmpty()) return null
        return runCatching {
            val image = Image.makeFromEncoded(bytes)
            if (image.width.toLong() * image.height > MAX_IMAGE_PIXELS) return null
            val longest = maxOf(image.width, image.height)
            if (longest <= maxSide) return image.toComposeImageBitmap()
            val scale = maxSide.toFloat() / longest
            val surface = Surface.makeRasterN32Premul(
                (image.width * scale).toInt().coerceAtLeast(1),
                (image.height * scale).toInt().coerceAtLeast(1),
            )
            surface.canvas.drawImageRect(
                image,
                Rect.makeWH(image.width.toFloat(), image.height.toFloat()),
                Rect.makeWH(surface.width.toFloat(), surface.height.toFloat()),
                FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR),
                null,
                true,
            )
            surface.makeImageSnapshot().toComposeImageBitmap()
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
