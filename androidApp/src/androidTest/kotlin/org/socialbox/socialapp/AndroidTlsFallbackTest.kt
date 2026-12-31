package org.socialbox.socialapp

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.socialbox.socialapp.model.UniffiSocialBackend
import org.socialbox.socialapp.platform.AndroidPlatformBridge
import java.io.File

@RunWith(AndroidJUnit4::class)
class AndroidTlsFallbackTest {
    @Test
    fun rustlsPlatformVerifierHandlesHttpsFallbackOnAndroid() {
        runBlocking {
            val instrumentation = InstrumentationRegistry.getInstrumentation()
            val context = instrumentation.targetContext
            val args = InstrumentationRegistry.getArguments()

            // 1. Verify Android verifier component is packaged in the APK
            val verifierClass = Class.forName("org.rustls.platformverifier.CertificateVerifier")
            assertNotNull(verifierClass)

            // 2. Initialize Android runtime (ndk-context DNS + rustls-platform-verifier TLS) before networking
            AndroidPlatformBridge.initRuntime(context)

            // 3. Exercise rSocialbox's TransportType::Http (reqwest + rustls-platform-verifier) over HTTPS
            val address = args.getString("https_probe_address") ?: "probe@nosial.net"
            val dnsMocks = args.getString("dns_mocks") ?: ""
            val probeDir = File(context.cacheDir, "https-probe-test").apply { mkdirs() }
            try {
                UniffiSocialBackend.probeHttps(
                    address = address,
                    directory = probeDir.absolutePath,
                    dnsMocks = dnsMocks,
                )
            } finally {
                probeDir.deleteRecursively()
            }
        }
    }
}
