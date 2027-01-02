package net.nosial.socialapp

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.platform.DeviceKeychain
import net.nosial.socialapp.platform.DeviceSession
import net.nosial.socialapp.platform.keep
import java.lang.reflect.Proxy
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DeviceSessionConcurrencyTest {
    private val entered = CountDownLatch(1)
    private val release = CountDownLatch(1)

    // Pause the export between reading the current session and writing its replacement.
    private val account = Proxy.newProxyInstance(
        SocialAccount::class.java.classLoader,
        arrayOf(SocialAccount::class.java),
    ) { _, method, _ ->
        when (method.name) {
            "saveSession" -> {
                entered.countDown()
                check(release.await(15, TimeUnit.SECONDS))
                byteArrayOf(2)
            }
            "sessionId" -> "renewed"
            "connectionGeneration" -> 2L
            else -> error(method.name)
        }
    } as SocialAccount
    private val fake = object : DeviceKeychain {
        override fun key(create: Boolean): String = "test-only-placeholder"
    }

    @Test
    fun delayedSaveCannotResurrectClearedSession() = runBlocking {
        val dir = Files.createTempDirectory("review-save").toFile()
        try {
            val a = DeviceSession(dir.path, fake)
            a.save(byteArrayOf(1), "test-only-placeholder", "first", 1L, true)
            val job = async(Dispatchers.Default) { a.keep(account) }
            assertTrue(entered.await(10, TimeUnit.SECONDS))
            a.forgetCurrent()
            assertFalse(a.exists())
            release.countDown()
            job.await()
            assertFalse(a.exists(), "Delayed save recreated session after forgetCurrent")
        } finally {
            release.countDown()
            dir.deleteRecursively()
        }
    }

    @Test
    fun renewalCannotClobberNewerAccount() = runBlocking {
        val dir = Files.createTempDirectory("review-renew").toFile()
        try {
            val a = DeviceSession(dir.path, fake)
            val b = DeviceSession(dir.path, fake)
            a.save(byteArrayOf(1), "test-only-placeholder", "first", 1L, true)
            val job = async(Dispatchers.Default) { a.syncIfRenewed(account) }
            assertTrue(entered.await(10, TimeUnit.SECONDS))
            b.save(byteArrayOf(3), "test-only-placeholder", "different", 1L, true)
            assertContentEquals(byteArrayOf(3), b.read())
            release.countDown()
            job.await()
            assertContentEquals(byteArrayOf(3), b.read(), "Another account's session was overwritten")
        } finally {
            release.countDown()
            dir.deleteRecursively()
        }
    }
}
