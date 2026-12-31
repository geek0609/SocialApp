package net.nosial.socialapp.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.PointerIcon
import net.nosial.socialapp.model.SocialAccount

data class PickedFile(
    val name: String,
    val bytes: ByteArray,
)

/** The largest file the core can transfer. */
const val MAX_FILE_SIZE = 64 * 1024 * 1024

/** Longest side of a decoded image; Android refuses to draw bitmaps over about 100 MB. */
const val MAX_IMAGE_SIDE = 3072

/** Images with more pixels than this are not decoded. */
internal const val MAX_IMAGE_PIXELS = 120_000_000L

expect class DeviceSession(directory: String) {
    fun exists(): Boolean
    fun read(): ByteArray
    fun markUnlocked(bytes: ByteArray, password: String? = null)
    fun save(
        bytes: ByteArray,
        password: String? = null,
        sessionId: String? = null,
        generation: Long? = null,
    )
    fun syncIfRenewed(account: SocialAccount): Boolean
    fun forget()
    fun forgetCurrent()
}

@Composable
expect fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit)

expect object PlatformEnv {
    fun appDataDir(): String
    suspend fun pickFile(title: String = "Open file"): PickedFile?
    suspend fun saveFile(suggestedName: String, bytes: ByteArray): String?
    /** Decodes an image, scaled down so that no side is longer than [maxSide]. */
    fun decodeImage(bytes: ByteArray, maxSide: Int = MAX_IMAGE_SIDE): ImageBitmap?
    fun formatTimestamp(millis: Long): String
    fun formatMarkupTime(millis: Long, style: String? = null): String
    fun horizontalResizePointer(): PointerIcon
}
