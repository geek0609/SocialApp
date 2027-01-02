package net.nosial.socialapp.platform

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.io.FileOutputStream
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.ProviderException
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

actual fun systemKeychain(directory: String): DeviceKeychain = AndroidKeychain(directory)

/** The device key in a file, encrypted with a key that never leaves the Android Keystore. */
private class AndroidKeychain(directory: String) : DeviceKeychain {
    private val dir = File(directory).absoluteFile.normalize()
    private val file = File(dir, "device.key")
    private val alias = "device-key:${dir.path}"
    private val monitor = monitors.getOrPut(dir.path) { Any() }

    override fun key(create: Boolean): String? = synchronized(monitor) {
        read() ?: if (create) make() else null
    }

    override fun delete() {
        synchronized(monitor) {
            ignoreFailure {
                val ks = KeyStore.getInstance(STORE).apply { load(null) }
                if (ks.containsAlias(alias)) ks.deleteEntry(alias)
            }
            file.delete()
        }
    }

    private fun read(): String? {
        if (!file.isFile) return null
        return try {
            val wrapping = KeyStore.getInstance(STORE).apply { load(null) }.getKey(alias, null) as? SecretKey ?: return null
            val sealed = file.readBytes()
            if (sealed.size <= IV_SIZE) return null
            val cipher = Cipher.getInstance(CIPHER)
            cipher.init(Cipher.DECRYPT_MODE, wrapping, GCMParameterSpec(TAG_BITS, sealed, 0, IV_SIZE))
            cipher.doFinal(sealed, IV_SIZE, sealed.size - IV_SIZE).decodeToString()
        } catch (_: GeneralSecurityException) {
            null
        } catch (_: ProviderException) {
            null
        }
    }

    private fun make(): String {
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE)
        generator.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        val cipher = Cipher.getInstance(CIPHER)
        cipher.init(Cipher.ENCRYPT_MODE, generator.generateKey())
        val key = ByteArray(32).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
        check(cipher.iv.size == IV_SIZE)
        val sealed = cipher.iv + cipher.doFinal(key.encodeToByteArray())
        dir.mkdirs()
        val part = File.createTempFile("device-key-", ".part", dir)
        try {
            FileOutputStream(part).use { out ->
                out.write(sealed)
                out.fd.sync()
            }
            replaceFile(part, file)
        } finally {
            part.delete()
        }
        return key
    }

    private companion object {
        const val STORE = "AndroidKeyStore"
        const val CIPHER = "AES/GCM/NoPadding"
        const val IV_SIZE = 12
        const val TAG_BITS = 128
        val monitors = ConcurrentHashMap<String, Any>()
    }
}
