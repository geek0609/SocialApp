package net.nosial.socialapp.platform

enum class DiagCategory(val code: String) {
    Auth("AUTH"),
    Sync("SYNC"),
    Transfer("XFER"),
    Notification("NOTIF"),
    Backup("BACKUP"),
    Platform("PLAT"),
}

enum class DiagLevel(val code: String) {
    Info("INFO"),
    Warn("WARN"),
    Error("ERROR"),
}

data class DiagnosticEvent(
    val timestampMs: Long,
    val level: DiagLevel,
    val category: DiagCategory,
    val tag: String,
    val message: String,
)

/**
 * Redacts credentials, tokens, key material, URLs, private addresses, and local user paths
 * before any diagnostic event enters memory or disk.
 */
object DiagnosticRedactor {
    private const val MAX_MESSAGE_LENGTH = 240

    private val pemBlock = Regex("""-----BEGIN [A-Z0-9 ]+-----[\s\S]*?-----END [A-Z0-9 ]+-----""")
    private val secretAssignment = Regex(
        """(?i)\b(passphrase|password|passwd|secret|token|apikey|api_key|""" +
            """auth|authorization|cookie|session_key|private_key|recovery(?:_code)?)\s*([=:]\s*)(bearer\s+)?\S+""",
    )
    private val bearerToken = Regex("""(?i)\bbearer\s+[A-Za-z0-9._~+/=-]{8,}""")
    private val urlPattern = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)
    private val addressPattern = Regex("""[#!~]?[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}""")
    private val longBlobPattern = Regex("""\b[A-Za-z0-9+/_=-]{40,}\b""")
    private val windowsHomePattern = Regex("""(?i)[A-Z]:\\Users\\[^\\\s]+""")
    private val unixHomePattern = Regex("""/(?:home|Users)/[^/\s]+""")
    private val androidDataPattern = Regex("""/data/(?:user/\d+|data)/[^/\s]+""")
    private val whitespacePattern = Regex("""\s+""")

    fun redact(raw: String): String {
        if (raw.isBlank()) return ""
        var cleaned = raw
            .replace(pemBlock, "[REDACTED_KEY]")
            .replace(secretAssignment) { m -> "${m.groupValues[1]}${m.groupValues[2]}[REDACTED]" }
            .replace(bearerToken, "Bearer [REDACTED]")
            .replace(urlPattern, "[REDACTED_URL]")
            .replace(addressPattern, "[REDACTED_ADDR]")
            .replace(windowsHomePattern, "[HOME]")
            .replace(unixHomePattern, "[HOME]")
            .replace(androidDataPattern, "[APP_DATA]")
            .replace(longBlobPattern, "[REDACTED_BLOB]")
            .replace(whitespacePattern, " ")
            .trim()
        if (cleaned.length > MAX_MESSAGE_LENGTH) {
            cleaned = cleaned.take(MAX_MESSAGE_LENGTH - 1) + "…"
        }
        return cleaned
    }
}

internal expect object DiagnosticStorage {
    fun currentTimeMs(): Long

    fun formatUtc(timestampMs: Long): String

    fun <T> withLock(block: () -> T): T

    fun appendLine(line: String, directoryOverride: String? = null)

    fun readPersisted(maxBytes: Int = 256 * 1024, directoryOverride: String? = null): String

    fun clearPersisted(directoryOverride: String? = null)

    fun platformSummary(): String
}

/** Bounded, secret-redacted client diagnostic ring buffer with rotating disk persistence. */
object DiagnosticLog {
    internal const val MAX_MEMORY_EVENTS = 500
    private val ring = ArrayDeque<DiagnosticEvent>(MAX_MEMORY_EVENTS)
    private var persistenceDirOverride: String? = null

    fun setDirectoryForTest(directory: String?) {
        DiagnosticStorage.withLock {
            persistenceDirOverride = directory
            ring.clear()
        }
    }

    fun record(
        category: DiagCategory,
        level: DiagLevel,
        tag: String,
        message: String,
    ) {
        val cleanTag = DiagnosticRedactor.redact(tag).ifBlank { "app" }.take(40)
        val cleanMsg = DiagnosticRedactor.redact(message).ifBlank { "(no detail)" }
        val event = DiagnosticEvent(
            timestampMs = DiagnosticStorage.currentTimeMs(),
            level = level,
            category = category,
            tag = cleanTag,
            message = cleanMsg,
        )
        val formatted = formatEvent(event)
        val dir = DiagnosticStorage.withLock {
            if (ring.size >= MAX_MEMORY_EVENTS) {
                ring.removeFirst()
            }
            ring.addLast(event)
            persistenceDirOverride
        }
        DiagnosticStorage.appendLine(formatted, dir)
    }

    fun recordFailure(
        category: DiagCategory,
        tag: String,
        error: Throwable,
    ) {
        val type = error::class.simpleName ?: "Throwable"
        val detail = error.message?.takeIf { it.isNotBlank() }?.let { ": $it" }.orEmpty()
        record(category, DiagLevel.Warn, tag, "$type$detail")
    }

    fun recent(limit: Int = 100): List<DiagnosticEvent> = DiagnosticStorage.withLock {
        val capped = limit.coerceIn(0, MAX_MEMORY_EVENTS)
        if (capped == 0) emptyList() else ring.takeLast(capped)
    }

    fun count(): Int = DiagnosticStorage.withLock { ring.size }

    fun clear() {
        val dir = DiagnosticStorage.withLock {
            ring.clear()
            persistenceDirOverride
        }
        DiagnosticStorage.clearPersisted(dir)
    }

    fun exportBundle(): String {
        val (snapshot, dir) = DiagnosticStorage.withLock {
            ring.toList() to persistenceDirOverride
        }
        val persisted = DiagnosticStorage.readPersisted(directoryOverride = dir).trim()
        val now = DiagnosticStorage.formatUtc(DiagnosticStorage.currentTimeMs())
        val sb = StringBuilder()
        sb.appendLine("# SocialApp Diagnostic Log (redacted)")
        sb.appendLine("Generated: $now")
        sb.appendLine("Platform: ${DiagnosticStorage.platformSummary()}")
        sb.appendLine("Buffered events: ${snapshot.size}")
        sb.appendLine()
        if (persisted.isNotEmpty()) {
            sb.appendLine("## Persisted ring buffer")
            sb.appendLine(persisted)
        } else if (snapshot.isNotEmpty()) {
            sb.appendLine("## Session ring buffer")
            for (event in snapshot) {
                sb.appendLine(formatEvent(event))
            }
        } else {
            sb.appendLine("(no diagnostic events recorded)")
        }
        return sb.toString()
    }

    internal fun formatEvent(event: DiagnosticEvent): String =
        "${DiagnosticStorage.formatUtc(event.timestampMs)} [${event.level.code}/${event.category.code}] ${event.tag}: ${event.message}"
}
