package org.socialbox.socialapp.platform

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.PointerIcon

data class PickedFile(
    val name: String,
    val bytes: ByteArray,
)

expect object PlatformEnv {
    fun appDataDir(): String
    fun hasSavedSession(): Boolean
    fun readSavedSession(): ByteArray?
    fun writeSavedSession(bytes: ByteArray)
    fun deleteSavedSession()
    suspend fun pickFile(title: String = "Open file"): PickedFile?
    suspend fun saveFile(suggestedName: String, bytes: ByteArray): String?
    fun decodeImage(bytes: ByteArray): ImageBitmap?
    fun formatTimestamp(millis: Long): String
    fun formatMarkupTime(millis: Long, style: String? = null): String
    fun horizontalResizePointer(): PointerIcon
}
