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
import java.awt.GraphicsEnvironment
import java.awt.MenuItem
import java.awt.PopupMenu
import java.awt.SystemTray
import java.awt.TrayIcon
import java.awt.Window
import java.awt.image.BufferedImage
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.swing.SwingUtilities
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine
import java.awt.Color as AwtColor

actual fun systemKeychain(directory: String): DeviceKeychain = object : DeviceKeychain {
    override fun key(create: Boolean): String? = deviceKey(directory, create)

    override fun delete() {
        ignoreFailure { deleteDeviceKey(directory) }
    }
}

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) = Unit

object DesktopTrayHost {
    @Volatile
    private var trayIcon: TrayIcon? = null

    @Volatile
    private var lastTapTarget: NotificationTapTarget? = null

    @Volatile
    private var onTapTarget: ((NotificationTapTarget) -> Unit)? = null

    fun install(
        onOpen: () -> Unit,
        onQuit: () -> Unit,
        onNotificationClick: (NotificationTapTarget) -> Unit,
    ): Boolean {
        if (GraphicsEnvironment.isHeadless() || !SystemTray.isSupported()) return false
        onTapTarget = onNotificationClick
        if (trayIcon != null) return true
        return runCatching {
            val iconImage = BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB).apply {
                val g = createGraphics()
                g.color = AwtColor(0xE9, 0x3D, 0x82)
                g.fillOval(1, 1, 14, 14)
                g.color = AwtColor.WHITE
                g.fillOval(5, 5, 6, 6)
                g.dispose()
            }
            val menu = PopupMenu().apply {
                add(MenuItem("Open SocialApp").apply { addActionListener { onOpen() } })
                addSeparator()
                add(MenuItem("Quit").apply { addActionListener { onQuit() } })
            }
            val icon = TrayIcon(iconImage, "SocialApp", menu).apply {
                isImageAutoSize = true
                addActionListener {
                    val target = lastTapTarget
                    onOpen()
                    if (target != null) {
                        lastTapTarget = null
                        onTapTarget?.invoke(target)
                    }
                }
            }
            SystemTray.getSystemTray().add(icon)
            trayIcon = icon
            true
        }.getOrDefault(false)
    }

    fun isInstalled(): Boolean = trayIcon != null

    fun uninstall() {
        val icon = trayIcon ?: return
        trayIcon = null
        onTapTarget = null
        ignoreFailure { SystemTray.getSystemTray().remove(icon) }
    }

    internal fun showNotification(request: SystemNotificationRequest) {
        if (GraphicsEnvironment.isHeadless()) return
        lastTapTarget = NotificationTapTarget(
            accountSlotId = request.accountSlotId,
            tab = request.targetTab,
            chatId = request.targetChatId,
            notificationId = request.targetNotificationId,
        )
        val icon = trayIcon
        if (icon != null) {
            SwingUtilities.invokeLater {
                ignoreFailure { icon.displayMessage(request.title, request.body, TrayIcon.MessageType.INFO) }
            }
            return
        }
        val os = System.getProperty("os.name").orEmpty().lowercase(Locale.US)
        if (os.contains("linux")) {
            ignoreFailure {
                ProcessBuilder("notify-send", "-a", "SocialApp", "--", request.title, request.body)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start()
            }
        }
    }
}

actual object PlatformNotifications {
    private val shownByAccount = ConcurrentHashMap<String, MutableSet<String>>()

    actual fun permissionState(): NotificationPermissionState = NotificationPermissionState.NotApplicable

    actual suspend fun requestPermission(): NotificationPermissionState = NotificationPermissionState.NotApplicable

    actual fun show(request: SystemNotificationRequest) {
        shownByAccount.computeIfAbsent(request.accountSlotId) { ConcurrentHashMap.newKeySet() }.add(request.id)
        DesktopTrayHost.showNotification(request)
    }

    actual fun cancel(id: String) {
        shownByAccount.values.forEach { it.remove(id) }
    }

    actual fun cancelAllForAccount(accountSlotId: String) {
        shownByAccount.remove(accountSlotId)
    }

    actual fun configureBackgroundSync(enabled: Boolean, hasPushDistributor: Boolean) = Unit

    actual fun availablePushDistributors(): List<String> = emptyList()

    actual fun registerPushDistributor(distributor: String, accountSlotId: String): Boolean = false

    actual fun unregisterPush(accountSlotId: String) = Unit

    actual fun isTraySupported(): Boolean = !GraphicsEnvironment.isHeadless() && SystemTray.isSupported()
}

actual object PlatformEnv {
    private val dataRoot: File by lazy {
        val os = System.getProperty("os.name").lowercase(Locale.US)
        val base = when {
            os.contains("win") -> {
                val appData = System.getenv("APPDATA")
                if (!appData.isNullOrBlank()) {
                    File(appData, "SocialApp")
                } else {
                    File(System.getProperty("user.home"), ".socialapp")
                }
            }
            os.contains("mac") -> File(
                System.getProperty("user.home"),
                "Library/Application Support/net.nosial.socialapp",
            )
            else -> {
                val xdg = System.getenv("XDG_DATA_HOME")
                if (!xdg.isNullOrBlank()) {
                    File(xdg, "net.nosial.socialapp")
                } else {
                    File(System.getProperty("user.home"), ".local/share/net.nosial.socialapp")
                }
            }
        }
        base.mkdirs()
        base
    }

    actual val isDesktop: Boolean = true

    actual fun appDataDir(): String = dataRoot.absolutePath

    actual fun writeCacheFile(path: String, bytes: ByteArray) {
        val target = File(path).absoluteFile
        val parent = target.parentFile ?: return
        parent.mkdirs()
        val tmp = File.createTempFile("cache-", ".part", parent)
        try {
            FileOutputStream(tmp).use { out ->
                out.write(bytes)
                out.fd.sync()
            }
            replaceFile(tmp, target)
        } finally {
            tmp.delete()
        }
    }

    actual suspend fun pickFile(title: String): PickedFile? {
        val file = chooseFile(title = title, saveAs = null) ?: return null
        return withContext(Dispatchers.IO) {
            PickedFile(name = file.name, bytes = file.inputStream().use { it.readPicked() })
        }
    }

    actual suspend fun pickFilePath(title: String): PickedFilePath? {
        val file = chooseFile(title = title, saveAs = null) ?: return null
        return withContext(Dispatchers.IO) {
            PickedFilePath(
                name = file.name,
                path = file.absolutePath,
                size = file.length(),
                temporary = false,
            )
        }
    }

    actual suspend fun saveFile(suggestedName: String, bytes: ByteArray): String? {
        val dest = chooseFile(title = "Save file", saveAs = suggestedName)
            ?: return null
        return withContext(Dispatchers.IO) {
            val parent = dest.absoluteFile.parentFile
            parent?.mkdirs()
            val pending = File.createTempFile(".socialapp-", ".part", parent)
            try {
                FileOutputStream(pending).use { out ->
                    out.write(bytes)
                    out.fd.sync()
                }
                replaceFile(pending, dest)
                dest.absolutePath
            } finally {
                pending.delete()
            }
        }
    }

    actual suspend fun saveFileFromPath(suggestedName: String, sourcePath: String): String? {
        val dest = chooseFile(title = "Save file", saveAs = suggestedName) ?: return null
        return withContext(Dispatchers.IO) {
            val parent = dest.absoluteFile.parentFile
            parent?.mkdirs()
            val pending = File.createTempFile(".socialapp-", ".part", parent)
            try {
                File(sourcePath).inputStream().use { input ->
                    FileOutputStream(pending).use { output ->
                        input.copyTo(output, 64 * 1024)
                        output.fd.sync()
                    }
                }
                replaceFile(pending, dest)
                dest.absolutePath
            } finally {
                pending.delete()
            }
        }
    }

    actual fun availableDiskBytes(path: String): Long {
        var probe: File? = File(path).absoluteFile
        while (probe != null && !probe.exists()) {
            probe = probe.parentFile
        }
        val target = probe ?: dataRoot
        return runCatching { target.usableSpace }.getOrDefault(Long.MAX_VALUE)
    }

    actual fun discardTransferFile(path: String) {
        val staged = File(path)
        if (staged.parentFile == File(dataRoot, "transfers") && staged.isFile) staged.delete()
    }

    actual fun tempTransferFile(prefix: String, suffix: String): String {
        val staging = File(dataRoot, "transfers").apply { mkdirs() }
        return File.createTempFile(prefix, suffix, staging).absolutePath
    }

    private suspend fun chooseFile(title: String, saveAs: String?): File? {
        if (!System.getProperty("os.name").startsWith("Windows")) {
            return showAwtFileDialog(title, if (saveAs == null) FileDialog.LOAD else FileDialog.SAVE, saveAs)
        }
        val handle = suspendCoroutine<Long> { cont ->
            SwingUtilities.invokeLater {
                val id = runCatching {
                    val window = Window.getWindows().firstOrNull { it.isActive }
                        ?: Window.getWindows().firstOrNull { it.isShowing }
                    window?.let { Native.getWindowID(it) } ?: 0L
                }.getOrDefault(0L)
                cont.resume(id)
            }
        }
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
        if (bytes.isEmpty() || maxSide <= 0) return null
        return runCatching {
            Image.makeFromEncoded(bytes).use { image ->
                if (image.width <= 0 || image.height <= 0 || image.width.toLong() * image.height > MAX_IMAGE_PIXELS) {
                    return null
                }
                val longest = maxOf(image.width, image.height)
                if (longest <= maxSide) return image.toComposeImageBitmap()
                val scale = maxSide.toFloat() / longest
                Surface.makeRasterN32Premul(
                    (image.width * scale).toInt().coerceAtLeast(1),
                    (image.height * scale).toInt().coerceAtLeast(1),
                ).use { surface ->
                    surface.canvas.drawImageRect(
                        image,
                        Rect.makeWH(image.width.toFloat(), image.height.toFloat()),
                        Rect.makeWH(surface.width.toFloat(), surface.height.toFloat()),
                        FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR),
                        null,
                        true,
                    )
                    surface.makeImageSnapshot().use { snapshot ->
                        snapshot.toComposeImageBitmap()
                    }
                }
            }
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
