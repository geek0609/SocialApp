package net.nosial.socialapp.platform

import net.nosial.socialapp.model.SocialAccount
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** Moves [from] over [to] in one step, or fails and leaves [to] as it was. */
internal expect fun replaceFile(from: File, to: File)

actual class DeviceSession actual constructor(directory: String, private val keychain: DeviceKeychain) {
    private val directory = File(directory)
    private val passphraseFile = File(directory, "session.sbkey")
    private val keychainFile = File(directory, "session.device.sbkey")
    private val file: File get() = if (keychainFile.isFile) keychainFile else passphraseFile

    /** Held while an account is exported and written, so that a renewal and a save don't discard each other. */
    private val exporting = Any()
    private val lock = Any()
    private var active: ByteArray? = null
    private var activePassword: String? = null
    private var lastSessionId: String? = null
    private var lastGeneration: Long? = null

    /** Counts the changes to this session, so that an export that began before one is not written after it. */
    private var changes = 0L

    actual fun directoryPath(): String = directory.absolutePath

    actual fun exists(): Boolean = file.isFile

    actual fun needsPassphrase(): Boolean = !keychainFile.isFile

    actual fun isOpen(): Boolean = synchronized(lock) { active?.let(::holds) == true }

    actual fun savedKey(): String = keychain.key(create = false)
        ?: error("The system keychain no longer holds the key of the saved session. Sign in with your .sbkey file.")

    actual fun newKey(): String? = runCatching { keychain.key(create = true) }.getOrNull()

    actual fun read(): ByteArray = exclusively { file.readBytes() }

    actual fun markUnlocked(bytes: ByteArray, password: String?) {
        synchronized(lock) {
            opened(bytes, password, null, null)
        }
    }

    actual fun save(
        bytes: ByteArray,
        password: String?,
        sessionId: String?,
        generation: Long?,
        inKeychain: Boolean,
    ) {
        exclusively { write(bytes, password, sessionId, generation, inKeychain) }
    }

    actual fun saveOpen(account: SocialAccount, password: String, inKeychain: Boolean): Boolean =
        synchronized(exporting) {
            val (before, seen) = exclusively { changes to current() }
            val sessionId = account.sessionId()
            val generation = account.connectionGeneration()
            val bytes = account.saveSession(password)
            exclusively {
                val unchanged = changes == before && current().contentEquals(seen)
                if (unchanged) write(bytes, password, sessionId, generation, inKeychain)
                unchanged
            }
        }

    actual fun syncIfRenewed(account: SocialAccount): Boolean = synchronized(exporting) {
        val open = exclusively {
            val bytes = active
            // Another sign-in may have replaced or cleared the device file while this session was open.
            if (bytes != null && !holds(bytes)) close()
            active?.let { Open(it, activePassword, lastSessionId, lastGeneration, changes) }
        }
        val password = open?.password ?: return false
        val sessionId = account.sessionId()
        if (sessionId.isBlank()) return false
        val generation = account.connectionGeneration()
        val renewed = open.sessionId == null ||
            sessionId != open.sessionId ||
            (open.generation != null && generation != open.generation)
        if (!renewed) return false

        val fresh = account.saveSession(password)
        exclusively {
            val unchanged = changes == open.change && holds(open.bytes)
            if (unchanged) write(fresh, password, sessionId, generation, keychainFile.isFile)
            unchanged
        }
    }

    actual fun forget() {
        exclusively {
            close()
            delete(keychainFile)
            delete(passphraseFile)
        }
    }

    actual fun forgetCurrent() {
        exclusively {
            val bytes = active
            close()
            // A separate sign-in can replace the device file while this session is open.
            if (bytes != null && holds(bytes)) delete(file)
        }
    }

    actual fun deleteKey() {
        exclusively {
            keychain.delete()
        }
    }

    private class Open(
        val bytes: ByteArray,
        val password: String?,
        val sessionId: String?,
        val generation: Long?,
        val change: Long,
    )

    private fun current(): ByteArray? = file.takeIf { it.isFile }?.readBytes()

    private fun holds(bytes: ByteArray): Boolean = current().contentEquals(bytes)

    private fun opened(bytes: ByteArray, password: String?, sessionId: String?, generation: Long?) {
        changes++
        active = bytes.copyOf()
        activePassword = password?.takeIf { it.isNotEmpty() }
        lastSessionId = sessionId?.takeIf { it.isNotBlank() }
        lastGeneration = generation
    }

    private fun close() {
        changes++
        active = null
        activePassword = null
        lastSessionId = null
        lastGeneration = null
    }

    private fun write(
        bytes: ByteArray,
        password: String?,
        sessionId: String?,
        generation: Long?,
        inKeychain: Boolean,
    ) {
        writeAtomically(if (inKeychain) keychainFile else passphraseFile, bytes)
        delete(if (inKeychain) passphraseFile else keychainFile)
        opened(bytes, password, sessionId, generation)
    }

    /** Runs [block] while no other instance or process changes the files. */
    private fun <T> exclusively(block: () -> T): T {
        val key = directory.absoluteFile.normalize().path.let {
            if (File.separatorChar == '\\') it.lowercase(Locale.ROOT) else it
        }
        return synchronized(monitors.getOrPut(key) { Any() }) {
            directory.mkdirs()
            RandomAccessFile(File(directory, "session.lock"), "rw").use { held ->
                held.channel.lock().use { synchronized(lock) { block() } }
            }
        }
    }

    private fun delete(old: File) {
        check(old.delete() || !old.exists()) { "Could not remove the saved session." }
    }

    private fun writeAtomically(target: File, bytes: ByteArray) {
        // What a write that was cut short left behind
        directory.listFiles { f -> f.name.startsWith(PART) }?.forEach { it.delete() }
        val part = File.createTempFile(PART, null, directory)
        try {
            FileOutputStream(part).use { out ->
                out.write(bytes)
                out.fd.sync()
            }
            replaceFile(part, target)
        } finally {
            part.delete()
        }
    }

    private companion object {
        const val PART = "session-part"
        val monitors = ConcurrentHashMap<String, Any>()
    }
}
