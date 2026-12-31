package org.socialbox.socialapp.platform

import org.socialbox.socialapp.model.SocialAccount
import java.io.File
import java.io.FileOutputStream

actual class DeviceSession actual constructor(directory: String) {
    private val file = File(directory, "session.sbkey")
    private val lock = Any()
    private var active: ByteArray? = null
    private var activePassword: String? = null
    private var lastSessionId: String? = null
    private var lastGeneration: Long? = null

    actual fun exists(): Boolean = synchronized(lock) { file.isFile }

    actual fun read(): ByteArray = synchronized(lock) { file.readBytes() }

    actual fun markUnlocked(bytes: ByteArray, password: String?) {
        synchronized(lock) {
            active = bytes.copyOf()
            activePassword = password?.takeIf { it.isNotEmpty() }
            lastSessionId = null
            lastGeneration = null
        }
    }

    actual fun save(
        bytes: ByteArray,
        password: String?,
        sessionId: String?,
        generation: Long?,
    ) {
        synchronized(lock) {
            writeAtomically(bytes)
            active = bytes.copyOf()
            activePassword = password?.takeIf { it.isNotEmpty() }
            lastSessionId = sessionId?.takeIf { it.isNotBlank() }
            lastGeneration = generation
        }
    }

    actual fun syncIfRenewed(account: SocialAccount): Boolean {
        synchronized(lock) {
            val expected = active ?: return false
            val password = activePassword ?: return false
            if (!file.isFile || !file.readBytes().contentEquals(expected)) {
                // Another sign-in replaced or cleared the device file while this session was open.
                active = null
                activePassword = null
                lastSessionId = null
                lastGeneration = null
                return false
            }
            val currentId = account.sessionId()
            if (currentId.isBlank()) return false
            val currentGen = account.connectionGeneration()
            val renewed = lastSessionId == null ||
                currentId != lastSessionId ||
                (lastGeneration != null && currentGen != lastGeneration)
            if (!renewed) return false

            val fresh = account.saveSession(password)
            writeAtomically(fresh)
            active = fresh.copyOf()
            lastSessionId = currentId
            lastGeneration = currentGen
            return true
        }
    }

    actual fun forget() {
        synchronized(lock) {
            check(file.delete() || !file.exists()) { "Could not remove the saved session." }
            active = null
            activePassword = null
            lastSessionId = null
            lastGeneration = null
        }
    }

    actual fun forgetCurrent() {
        synchronized(lock) {
            val bytes = active
            active = null
            activePassword = null
            lastSessionId = null
            lastGeneration = null
            // A separate sign-in can replace the device file while this session is open.
            if (bytes != null && file.isFile && file.readBytes().contentEquals(bytes)) {
                check(file.delete() || !file.exists()) { "Could not remove the saved session." }
            }
        }
    }

    private fun writeAtomically(bytes: ByteArray) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, "${file.name}.tmp")
        FileOutputStream(tmp).use { out ->
            out.write(bytes)
            out.flush()
            try {
                out.fd.sync()
            } catch (_: Throwable) {
            }
        }
        if (!tmp.renameTo(file)) {
            file.writeBytes(bytes)
            tmp.delete()
        }
    }
}
