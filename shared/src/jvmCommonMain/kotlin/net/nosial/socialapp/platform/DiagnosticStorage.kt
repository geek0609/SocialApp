package net.nosial.socialapp.platform

import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

internal actual object DiagnosticStorage {
    private const val LOG_FILE = "diagnostics.log"
    private const val ROTATED_FILE = "diagnostics.log.1"
    private const val MAX_FILE_BYTES = 128L * 1024L

    private val lock = Any()
    private val fileLock = Any()

    actual fun currentTimeMs(): Long = System.currentTimeMillis()

    actual fun formatUtc(timestampMs: Long): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date(timestampMs))
    }

    actual fun <T> withLock(block: () -> T): T = synchronized(lock, block)

    private fun logDir(directoryOverride: String?): File? {
        val path = directoryOverride ?: runCatching { PlatformEnv.appDataDir() }.getOrNull()
        if (path.isNullOrBlank()) return null
        return File(path).apply { mkdirs() }
    }

    actual fun appendLine(line: String, directoryOverride: String?) {
        synchronized(fileLock) {
            try {
                val dir = logDir(directoryOverride) ?: return
                val current = File(dir, LOG_FILE)
                if (current.isFile && current.length() >= MAX_FILE_BYTES) {
                    val rotated = File(dir, ROTATED_FILE)
                    if (rotated.exists()) rotated.delete()
                    if (!current.renameTo(rotated)) {
                        current.delete()
                    }
                }
                FileOutputStream(current, true).use { out ->
                    out.write((line + "\n").encodeToByteArray())
                }
            } catch (_: Throwable) {
                // Diagnostic persistence is best-effort and must never recurse or throw.
            }
        }
    }

    actual fun readPersisted(maxBytes: Int, directoryOverride: String?): String = synchronized(fileLock) {
        runCatching {
            val dir = logDir(directoryOverride) ?: return ""
            val rotated = File(dir, ROTATED_FILE)
            val current = File(dir, LOG_FILE)
            val combined = buildString {
                if (rotated.isFile) append(rotated.readText(Charsets.UTF_8))
                if (current.isFile) append(current.readText(Charsets.UTF_8))
            }
            if (combined.length <= maxBytes) combined else combined.takeLast(maxBytes)
        }.getOrDefault("")
    }

    actual fun clearPersisted(directoryOverride: String?) {
        synchronized(fileLock) {
            try {
                val dir = logDir(directoryOverride) ?: return
                File(dir, LOG_FILE).delete()
                File(dir, ROTATED_FILE).delete()
            } catch (_: Throwable) {
                // Best-effort log cleanup.
            }
        }
    }

    actual fun platformSummary(): String {
        val os = System.getProperty("os.name").orEmpty().ifBlank { "unknown" }
        val arch = System.getProperty("os.arch").orEmpty().ifBlank { "unknown" }
        val vm = System.getProperty("java.version").orEmpty().ifBlank { "unknown" }
        return "$os ($arch) · runtime $vm"
    }
}
