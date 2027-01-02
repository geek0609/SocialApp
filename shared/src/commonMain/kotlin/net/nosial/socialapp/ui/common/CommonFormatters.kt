package net.nosial.socialapp.ui.common

import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.CancellationException
import net.nosial.socialapp.platform.PickedFile
import net.nosial.socialapp.platform.PlatformEnv
import net.nosial.socialapp.theme.SocialColors
import kotlin.math.roundToInt

fun initialsOf(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return "?"
    val head = if ('@' in trimmed) trimmed.substringBefore('@') else trimmed
    val clean = head.trimStart('#', '!', '+')
    val parts = clean.split(Regex("[\\s._-]+")).filter { it.isNotEmpty() }
    if (parts.isEmpty()) return trimmed.take(1).uppercase()
    if (parts.size == 1) {
        val p = parts.first()
        return p.take(if (p.length >= 2) 2 else 1).uppercase()
    }
    return "${parts[0][0]}${parts[1][0]}".uppercase()
}

fun colorForKey(key: String): Color {
    val palette = SocialColors.AvatarPalette
    var hash = 0
    for (ch in key) {
        hash = (hash * 31 + ch.code) and 0x7FFFFFFF
    }
    return palette[hash % palette.size]
}

fun senderColor(author: String): Color {
    val palette = SocialColors.SenderNamePalette
    var hash = 0
    for (ch in author) {
        hash = (hash * 31 + ch.code) and 0x7FFFFFFF
    }
    return palette[hash % palette.size]
}

fun formatBytes(bytes: Long): String {
    val clamped = bytes.coerceAtLeast(0L)
    val b = clamped.toDouble()
    if (b < 1024.0) return "$clamped B"
    if (b < 1024.0 * 1024.0) return "${((b / 1024.0) * 10.0).roundToInt() / 10.0} KB"
    if (b < 1024.0 * 1024.0 * 1024.0) {
        return "${((b / (1024.0 * 1024.0)) * 100.0).roundToInt() / 100.0} MB"
    }
    return "${((b / (1024.0 * 1024.0 * 1024.0)) * 100.0).roundToInt() / 100.0} GB"
}

fun formatDuration(durationMs: Long): String {
    if (durationMs <= 0L) return ""
    val totalSecs = durationMs / 1000L
    val mins = totalSecs / 60L
    val secs = totalSecs % 60L
    return if (mins > 0) "$mins:${secs.toString().padStart(2, '0')}" else "0:${secs.toString().padStart(2, '0')}"
}

/** [runCatching] that lets cancellation through. */
internal inline fun <T> attempt(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Throwable) {
    Result.failure(e)
}

/** Asks for a file to open, reporting a failure through [onError]. */
internal suspend fun pickFile(title: String, onError: (String) -> Unit): PickedFile? =
    attempt { PlatformEnv.pickFile(title) }
        .onFailure { onError("Could not open the file: ${it.message ?: "unknown error"}") }
        .getOrNull()

/** Asks where to save [bytes], reporting a failure through [onError]. */
internal suspend fun saveFile(name: String, bytes: ByteArray, onError: (String) -> Unit): String? =
    attempt { PlatformEnv.saveFile(name, bytes) }
        .onFailure { onError("Could not save $name: ${it.message ?: "unknown error"}") }
        .getOrNull()
