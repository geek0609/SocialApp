package net.nosial.socialapp

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import net.nosial.socialapp.platform.systemKeychain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class AndroidKeychainTest {
    @Test
    fun keyIsKeptEncrypted() {
        val directory = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "keychain-test")
        try {
            assertNull(systemKeychain(directory.path).key(create = false))
            val key = systemKeychain(directory.path).key(create = true)!!
            assertEquals(64, key.length)
            assertEquals(key, systemKeychain(directory.path).key(create = false))
            assertFalse(File(directory, "device.key").readBytes().decodeToString().contains(key))
        } finally {
            directory.deleteRecursively()
        }
    }
}
