package net.nosial.socialapp.platform

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.PointerIcon
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

object AndroidPlatformBridge {
    internal var appContext: Context? = null
    @Volatile
    private var runtimeInitialized = false
    private var openLauncher: ActivityResultLauncher<Array<String>>? = null
    private var saveLauncher: ActivityResultLauncher<String>? = null
    private var permissionLauncher: ActivityResultLauncher<String>? = null
    private var pendingOpen: CompletableDeferred<Uri?>? = null
    private var pendingSave: CompletableDeferred<Uri?>? = null
    private var pendingPermission: CompletableDeferred<Boolean>? = null

    @Volatile
    var syncSchedulerHook: ((enabled: Boolean, hasPushDistributor: Boolean) -> Unit)? = null

    @Volatile
    var onUnifiedPushEndpoint: ((slotId: String, endpoint: String?) -> Unit)? = null

    @Volatile
    var onWakeSignal: ((slotId: String) -> Unit)? = null

    const val EXTRA_ACCOUNT_SLOT = "net.nosial.socialapp.extra.ACCOUNT_SLOT"
    const val EXTRA_TAB = "net.nosial.socialapp.extra.TAB"
    const val EXTRA_CHAT_ID = "net.nosial.socialapp.extra.CHAT_ID"
    const val EXTRA_NOTIFICATION_ID = "net.nosial.socialapp.extra.NOTIFICATION_ID"
    const val CHANNEL_MESSAGES = "socialapp_messages"
    const val CHANNEL_MAIL = "socialapp_mail"
    const val CHANNEL_ALERTS = "socialapp_alerts"
    const val ACTION_UP_REGISTER = "org.unifiedpush.android.distributor.REGISTER"
    const val ACTION_UP_UNREGISTER = "org.unifiedpush.android.distributor.UNREGISTER"

    @JvmStatic
    private external fun initAndroidRuntime(context: Context)

    fun bindApplicationContext(context: Context) {
        appContext = context.applicationContext
    }

    fun initRuntime(context: Context) {
        val app = context.applicationContext
        appContext = app
        if (runtimeInitialized) return
        synchronized(this) {
            if (runtimeInitialized) return
            System.loadLibrary("socialapp_core")
            initAndroidRuntime(app)
            runtimeInitialized = true
        }
    }

    fun bind(activity: ComponentActivity) {
        initRuntime(activity)
        openLauncher = activity.registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            pendingOpen?.complete(uri)
            pendingOpen = null
        }
        saveLauncher = activity.registerForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
            pendingSave?.complete(uri)
            pendingSave = null
        }
        permissionLauncher = activity.registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            pendingPermission?.complete(granted)
            pendingPermission = null
        }
    }

    internal suspend fun requestNotificationPermission(): Boolean {
        val launcher = permissionLauncher ?: return false
        val deferred = CompletableDeferred<Boolean>()
        pendingPermission?.complete(false)
        pendingPermission = deferred
        withContext(Dispatchers.Main) {
            launcher.launch("android.permission.POST_NOTIFICATIONS")
        }
        return deferred.await()
    }

    internal suspend fun openDocument(): Uri? {
        val launcher = openLauncher ?: return null
        val deferred = CompletableDeferred<Uri?>()
        pendingOpen?.complete(null)
        pendingOpen = deferred
        withContext(Dispatchers.Main) {
            launcher.launch(arrayOf("*/*"))
        }
        return deferred.await()
    }

    internal suspend fun createDocument(suggestedName: String): Uri? {
        val launcher = saveLauncher ?: return null
        val deferred = CompletableDeferred<Uri?>()
        pendingSave?.complete(null)
        pendingSave = deferred
        withContext(Dispatchers.Main) {
            launcher.launch(suggestedName)
        }
        return deferred.await()
    }
}

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    BackHandler(enabled = enabled, onBack = onBack)
}

actual object PlatformNotifications {
    private val activeByAccount = ConcurrentHashMap<String, MutableSet<Int>>()
    private val idMap = ConcurrentHashMap<String, Int>()
    private val distributorByAccount = ConcurrentHashMap<String, String>()

    private fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channels = listOf(
            NotificationChannel(
                AndroidPlatformBridge.CHANNEL_MESSAGES,
                "Messages",
                NotificationManager.IMPORTANCE_HIGH,
            ),
            NotificationChannel(
                AndroidPlatformBridge.CHANNEL_MAIL,
                "Mail",
                NotificationManager.IMPORTANCE_DEFAULT,
            ),
            NotificationChannel(
                AndroidPlatformBridge.CHANNEL_ALERTS,
                "Alerts & Notifications",
                NotificationManager.IMPORTANCE_HIGH,
            ),
        )
        nm.createNotificationChannels(channels)
    }

    actual fun permissionState(): NotificationPermissionState {
        if (Build.VERSION.SDK_INT < 33) return NotificationPermissionState.Granted
        val ctx = AndroidPlatformBridge.appContext ?: return NotificationPermissionState.Denied
        val granted = ctx.checkSelfPermission("android.permission.POST_NOTIFICATIONS") ==
            PackageManager.PERMISSION_GRANTED
        return if (granted) NotificationPermissionState.Granted else NotificationPermissionState.Denied
    }

    actual suspend fun requestPermission(): NotificationPermissionState {
        if (Build.VERSION.SDK_INT < 33) return NotificationPermissionState.Granted
        if (permissionState() == NotificationPermissionState.Granted) return NotificationPermissionState.Granted
        return if (AndroidPlatformBridge.requestNotificationPermission()) {
            NotificationPermissionState.Granted
        } else {
            NotificationPermissionState.Denied
        }
    }

    actual fun show(request: SystemNotificationRequest) {
        val ctx = AndroidPlatformBridge.appContext ?: return
        if (permissionState() == NotificationPermissionState.Denied) return
        ensureChannels(ctx)
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channelId = when (request.channel) {
            "messages" -> AndroidPlatformBridge.CHANNEL_MESSAGES
            "mail" -> AndroidPlatformBridge.CHANNEL_MAIL
            else -> AndroidPlatformBridge.CHANNEL_ALERTS
        }
        val notifIntId = idMap.computeIfAbsent("${request.accountSlotId}:${request.id}") {
            (it.hashCode() and 0x7FFFFFFF).coerceAtLeast(1)
        }
        activeByAccount.computeIfAbsent(request.accountSlotId) { ConcurrentHashMap.newKeySet() }.add(notifIntId)

        val launchIntent = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)?.apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(AndroidPlatformBridge.EXTRA_ACCOUNT_SLOT, request.accountSlotId)
            putExtra(AndroidPlatformBridge.EXTRA_TAB, request.targetTab)
            putExtra(AndroidPlatformBridge.EXTRA_CHAT_ID, request.targetChatId)
            putExtra(AndroidPlatformBridge.EXTRA_NOTIFICATION_ID, request.targetNotificationId)
        }
        val pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val pendingIntent = launchIntent?.let {
            PendingIntent.getActivity(ctx, notifIntId, it, pendingFlags)
        }

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(ctx, channelId)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(ctx)
        }
        builder
            .setSmallIcon(ctx.applicationInfo.icon)
            .setContentTitle(request.title)
            .setContentText(request.body)
            .setAutoCancel(true)
            .setVisibility(
                if (request.redacted) Notification.VISIBILITY_PRIVATE else Notification.VISIBILITY_PUBLIC,
            )
        if (pendingIntent != null) {
            builder.setContentIntent(pendingIntent)
        }
        runCatching { nm.notify(notifIntId, builder.build()) }
    }

    actual fun cancel(id: String) {
        val ctx = AndroidPlatformBridge.appContext ?: return
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val keys = idMap.keys.filter { it.endsWith(":$id") }
        for (key in keys) {
            val notifId = idMap.remove(key) ?: continue
            nm.cancel(notifId)
            activeByAccount.values.forEach { it.remove(notifId) }
        }
    }

    actual fun cancelAllForAccount(accountSlotId: String) {
        val ctx = AndroidPlatformBridge.appContext ?: return
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val ids = activeByAccount.remove(accountSlotId) ?: return
        for (notifId in ids) {
            nm.cancel(notifId)
        }
        idMap.keys.filter { it.startsWith("$accountSlotId:") }.forEach { idMap.remove(it) }
    }

    actual fun configureBackgroundSync(enabled: Boolean, hasPushDistributor: Boolean) {
        AndroidPlatformBridge.syncSchedulerHook?.invoke(enabled, hasPushDistributor)
    }

    actual fun availablePushDistributors(): List<String> {
        val ctx = AndroidPlatformBridge.appContext ?: return emptyList()
        val intent = Intent(AndroidPlatformBridge.ACTION_UP_REGISTER)
        val matches = runCatching {
            if (Build.VERSION.SDK_INT >= 33) {
                ctx.packageManager.queryBroadcastReceivers(
                    intent,
                    PackageManager.ResolveInfoFlags.of(0),
                )
            } else {
                @Suppress("DEPRECATION")
                ctx.packageManager.queryBroadcastReceivers(intent, 0)
            }
        }.getOrDefault(emptyList())
        return matches.mapNotNull { it.activityInfo?.packageName }.distinct().sorted()
    }

    actual fun registerPushDistributor(distributor: String, accountSlotId: String): Boolean {
        val ctx = AndroidPlatformBridge.appContext ?: return false
        if (distributor.isBlank() || accountSlotId.isBlank()) return false
        distributorByAccount[accountSlotId] = distributor
        val intent = Intent(AndroidPlatformBridge.ACTION_UP_REGISTER).apply {
            setPackage(distributor)
            putExtra("application", ctx.packageName)
            putExtra("token", accountSlotId)
            putExtra("message", "SocialApp wake notifications")
        }
        return runCatching {
            ctx.sendBroadcast(intent)
            true
        }.getOrDefault(false)
    }

    actual fun unregisterPush(accountSlotId: String) {
        val ctx = AndroidPlatformBridge.appContext ?: return
        val dist = distributorByAccount.remove(accountSlotId) ?: availablePushDistributors().firstOrNull() ?: return
        val intent = Intent(AndroidPlatformBridge.ACTION_UP_UNREGISTER).apply {
            setPackage(dist)
            putExtra("token", accountSlotId)
        }
        runCatching { ctx.sendBroadcast(intent) }
    }

    actual fun isTraySupported(): Boolean = false
}

actual object PlatformEnv {
    private fun dir(): File {
        val ctx = AndroidPlatformBridge.appContext
        val base = ctx?.filesDir ?: File(".")
        base.mkdirs()
        return base
    }

    actual fun appDataDir(): String = dir().absolutePath

    actual suspend fun pickFile(title: String): PickedFile? {
        val ctx = AndroidPlatformBridge.appContext ?: return null
        val uri = AndroidPlatformBridge.openDocument() ?: return null
        return withContext(Dispatchers.IO) {
            val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readPicked() }
                ?: error("the file is not available")
            var displayName = "file"
            ctx.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) {
                    cursor.getString(idx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                }
            }
            PickedFile(name = displayName, bytes = bytes)
        }
    }

    actual suspend fun pickFilePath(title: String): PickedFilePath? {
        val ctx = AndroidPlatformBridge.appContext ?: return null
        val uri = AndroidPlatformBridge.openDocument() ?: return null
        var pending: File? = null
        try {
            return withContext(Dispatchers.IO) {
                var displayName = "file"
                ctx.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0 && cursor.moveToFirst()) {
                        cursor.getString(idx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                    }
                }
                val stagingDir = File(ctx.cacheDir, "transfers").apply { mkdirs() }
                val staged = File.createTempFile("upload-", ".bin", stagingDir)
                pending = staged
                ctx.contentResolver.openInputStream(uri)?.use { input ->
                    staged.outputStream().use { output ->
                        val buf = ByteArray(64 * 1024)
                        var remaining = stagingDir.usableSpace - 4L * 1024 * 1024
                        while (true) {
                            coroutineContext.ensureActive()
                            val n = input.read(buf)
                            if (n < 0) break
                            remaining -= n
                            check(remaining >= 0) { "Not enough space to stage this upload." }
                            output.write(buf, 0, n)
                        }
                    }
                } ?: error("the file is not available")
                PickedFilePath(
                    name = displayName,
                    path = staged.absolutePath,
                    size = staged.length(),
                    temporary = true,
                )
            }
        } catch (e: Throwable) {
            pending?.delete()
            throw e
        }
    }

    actual suspend fun saveFile(suggestedName: String, bytes: ByteArray): String? {
        val ctx = AndroidPlatformBridge.appContext ?: return null
        val uri = AndroidPlatformBridge.createDocument(suggestedName) ?: return null
        return withContext(Dispatchers.IO) {
            ctx.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                ?: error("the location is not available")
            suggestedName
        }
    }

    actual suspend fun saveFileFromPath(suggestedName: String, sourcePath: String): String? {
        val ctx = AndroidPlatformBridge.appContext ?: return null
        val uri = AndroidPlatformBridge.createDocument(suggestedName) ?: return null
        return withContext(Dispatchers.IO) {
            val src = File(sourcePath)
            src.inputStream().use { input ->
                ctx.contentResolver.openOutputStream(uri)?.use { output ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                    }
                } ?: error("the location is not available")
            }
            suggestedName
        }
    }

    actual fun availableDiskBytes(path: String): Long {
        val f = File(path)
        val probe = if (f.exists()) f else (f.parentFile ?: dir())
        return runCatching { probe.usableSpace }.getOrDefault(Long.MAX_VALUE)
    }

    actual fun discardTransferFile(path: String) {
        val staged = File(path)
        if (staged.parentFile == File(AndroidPlatformBridge.appContext?.cacheDir ?: dir(), "transfers") && staged.isFile) staged.delete()
    }

    actual fun tempTransferFile(prefix: String, suffix: String): String {
        val base = AndroidPlatformBridge.appContext?.cacheDir ?: dir()
        val staging = File(base, "transfers").apply { mkdirs() }
        return File.createTempFile(prefix, suffix, staging).absolutePath
    }

    actual fun decodeImage(bytes: ByteArray, maxSide: Int): ImageBitmap? {
        if (bytes.isEmpty()) return null
        return runCatching {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            val width = options.outWidth
            val height = options.outHeight
            if (width <= 0 || height <= 0 || width.toLong() * height > MAX_IMAGE_PIXELS) return null
            var sample = 1
            while (maxOf(width, height) / sample > maxSide) sample *= 2
            options.inJustDecodeBounds = false
            options.inSampleSize = sample
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
        }.getOrNull()
    }

    actual fun formatTimestamp(millis: Long): String {
        if (millis <= 0L) return ""
        val target = Calendar.getInstance().apply { timeInMillis = millis }
        val now = Calendar.getInstance()
        val sameDay = target.get(Calendar.YEAR) == now.get(Calendar.YEAR) &&
            target.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR)
        val pattern = if (sameDay) "HH:mm" else "d MMM"
        return SimpleDateFormat(pattern, Locale.US).format(Date(millis))
    }

    actual fun formatMarkupTime(millis: Long, style: String?): String {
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

    actual fun horizontalResizePointer(): PointerIcon = PointerIcon.Default
}
