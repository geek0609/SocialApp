package net.nosial.socialapp

import net.nosial.socialapp.platform.ignoreFailure
import java.awt.Desktop
import java.io.File

internal const val MAX_PORTABLE_OPEN_BYTES = 16L * 1024L * 1024L
internal const val MAX_DESKTOP_ARCHIVE_BYTES = 32L * 1024L * 1024L
internal val PORTABLE_OPEN_EXTS = setOf("sbkey", "sbmail", "sbchat", "sbpost")
internal val ARCHIVE_OPEN_EXTS = setOf("sbxa", "sbbackup")
internal val SUPPORTED_OPEN_EXTS = PORTABLE_OPEN_EXTS + ARCHIVE_OPEN_EXTS

internal sealed interface OpenFileOutcome {
    data class Loaded(val file: PendingExternalFile) : OpenFileOutcome

    data class Notice(val message: String) : OpenFileOutcome
}

internal fun firstCliFileArg(args: Array<String>): File? =
    args.firstOrNull { it.isNotBlank() && !it.startsWith("-") }?.let(::File)

internal fun loadDesktopExternalFile(file: File): OpenFileOutcome {
    val ext = file.name.substringAfterLast('.', "").lowercase()
    return when {
        !file.isFile || !file.canRead() ->
            OpenFileOutcome.Notice("Could not open ${file.name}: file is not readable.")
        ext !in SUPPORTED_OPEN_EXTS ->
            OpenFileOutcome.Notice("Unsupported Socialbox file type: ${file.name}")
        ext in ARCHIVE_OPEN_EXTS -> {
            val size = file.length()
            when {
                size <= 0L -> OpenFileOutcome.Notice("Could not open ${file.name}: file is empty.")
                ext == "sbxa" && size > MAX_DESKTOP_ARCHIVE_BYTES ->
                    OpenFileOutcome.Notice("Could not open ${file.name}. SocialDesktop archives up to 32 MB are supported.")
                else -> OpenFileOutcome.Loaded(PendingExternalFile(file.name, ByteArray(0), file.absolutePath))
            }
        }
        file.length() !in 1L..MAX_PORTABLE_OPEN_BYTES ->
            OpenFileOutcome.Notice("Could not open ${file.name}. Choose a Socialbox file up to 16 MB.")
        else -> {
            val bytes = runCatching { file.readBytes() }.getOrNull()
            if (bytes != null) {
                OpenFileOutcome.Loaded(PendingExternalFile(file.name, bytes, file.absolutePath))
            } else {
                OpenFileOutcome.Notice("Could not read ${file.name}.")
            }
        }
    }
}

/** Buffers OS file-open events (such as macOS Finder launches) until the Compose window is attached. */
internal object DesktopOpenFileQueue {
    private val lock = Any()
    private val queued = ArrayDeque<File>()
    private var listener: ((File) -> Unit)? = null
    private var handlerInstalled = false

    fun installOsHandler() {
        synchronized(lock) {
            if (handlerInstalled) return
            handlerInstalled = true
        }
        ignoreFailure {
            if (Desktop.isDesktopSupported()) {
                val desktop = Desktop.getDesktop()
                if (desktop.isSupported(Desktop.Action.APP_OPEN_FILE)) {
                    desktop.setOpenFileHandler { event ->
                        event.files.orEmpty().firstOrNull()?.let(::enqueue)
                    }
                }
            }
        }
    }

    fun enqueue(file: File) {
        val target = synchronized(lock) {
            val active = listener
            if (active == null) {
                queued.addLast(file)
                null
            } else {
                active
            }
        }
        target?.invoke(file)
    }

    fun attach(onFile: (File) -> Unit) {
        val pending = synchronized(lock) {
            listener = onFile
            val copy = queued.toList()
            queued.clear()
            copy
        }
        for (file in pending) {
            onFile(file)
        }
    }

    fun detach() {
        synchronized(lock) {
            listener = null
        }
    }

    fun clearForTest() {
        synchronized(lock) {
            queued.clear()
            listener = null
        }
    }
}
