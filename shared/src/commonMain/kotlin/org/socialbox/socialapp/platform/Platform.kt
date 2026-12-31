package org.socialbox.socialapp.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.PointerIcon
import org.socialbox.socialapp.model.SocialAccount

data class PickedFile(
    val name: String,
    val bytes: ByteArray,
)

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
    fun decodeImage(bytes: ByteArray): ImageBitmap?
    fun formatTimestamp(millis: Long): String
    fun formatMarkupTime(millis: Long, style: String? = null): String
    fun horizontalResizePointer(): PointerIcon
}
