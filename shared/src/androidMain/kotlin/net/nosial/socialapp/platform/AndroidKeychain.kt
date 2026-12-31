package net.nosial.socialapp.platform

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

actual fun systemKeychain(directory: String): DeviceKeychain = AndroidKeychain(directory)

/** The device key in a file, encrypted with a key that never leaves the Android Keystore. */
private class AndroidKeychain(directory: String) : DeviceKeychain {
    private val file = File(directory, "device.key")
    private val alias = "device-key:${File(directory).absolutePath}"

    @Synchronized
    override fun key(create: Boolean): String? = read() ?: if (create) make() else null

    @Synchronized
    override fun delete() {
        runCatching {
            val ks = KeyStore.getInstance(STORE).apply { load(null) }
            if (ks.containsAlias(alias)) ks.deleteEntry(alias)
        }
        file.delete()
    }

    private fun read(): String? {
        if (!file.isFile) return null
        val wrapping = KeyStore.getInstance(STORE).apply { load(null) }.getKey(alias, null) as? SecretKey ?: return null
        val sealed = file.readBytes()
        if (sealed.size <= IV_SIZE) return null
        val cipher = Cipher.getInstance(CIPHER)
        return try {
            cipher.init(Cipher.DECRYPT_MODE, wrapping, GCMParameterSpec(TAG_BITS, sealed, 0, IV_SIZE))
            cipher.doFinal(sealed, IV_SIZE, sealed.size - IV_SIZE).decodeToString()
        } catch (_: AEADBadTagException) {
            null
        } catch (_: KeyPermanentlyInvalidatedException) {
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
        file.parentFile?.mkdirs()
        file.writeBytes(cipher.iv + cipher.doFinal(key.encodeToByteArray()))
        return key
    }

    private companion object {
        const val STORE = "AndroidKeyStore"
        const val CIPHER = "AES/GCM/NoPadding"
        const val IV_SIZE = 12
        const val TAG_BITS = 128
    }
}
