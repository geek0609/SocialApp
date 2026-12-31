package net.nosial.socialapp.platform

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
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
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object AndroidPlatformBridge {
    internal var appContext: Context? = null
    @Volatile
    private var runtimeInitialized = false
    private var openLauncher: ActivityResultLauncher<Array<String>>? = null
    private var saveLauncher: ActivityResultLauncher<String>? = null
    private var pendingOpen: CompletableDeferred<Uri?>? = null
    private var pendingSave: CompletableDeferred<Uri?>? = null

    @JvmStatic
    private external fun initAndroidRuntime(context: Context)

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

    actual suspend fun saveFile(suggestedName: String, bytes: ByteArray): String? {
        val ctx = AndroidPlatformBridge.appContext ?: return null
        val uri = AndroidPlatformBridge.createDocument(suggestedName) ?: return null
        return withContext(Dispatchers.IO) {
            ctx.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                ?: error("the location is not available")
            suggestedName
        }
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
