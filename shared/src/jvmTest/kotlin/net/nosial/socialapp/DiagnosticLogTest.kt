package net.nosial.socialapp

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import kotlinx.coroutines.CancellationException
import net.nosial.socialapp.platform.DiagCategory
import net.nosial.socialapp.platform.DiagLevel
import net.nosial.socialapp.platform.DiagnosticLog
import net.nosial.socialapp.platform.DiagnosticRedactor
import net.nosial.socialapp.platform.ignoreFailure
import net.nosial.socialapp.theme.SocialAppTheme
import net.nosial.socialapp.ui.settings.DiagnosticsCard
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class DiagnosticLogTest {
    private val tempDirs = mutableListOf<File>()

    private fun isolatedLogDir(): File = Files.createTempDirectory("socialapp-diag-test").toFile().also {
        tempDirs += it
        DiagnosticLog.setDirectoryForTest(it.absolutePath)
    }

    @AfterTest
    fun tearDown() {
        DiagnosticLog.setDirectoryForTest(null)
        for (dir in tempDirs) dir.deleteRecursively()
        tempDirs.clear()
    }

    @Test
    fun redactorStripsSecretsTokensAddressesPathsAndKeys() {
        val raw = "passphrase=super-secret-pass token: abc123def456 Bearer eyJhbGciOiJIUzI1NiJ9.payload.sig " +
            "user alice@coffee.com path C:\\Users\\ashwin\\session.sbkey /home/ashwin/secret.sbkey " +
            "push https://ntfy.example.org/topic-secret-999 " +
            "blob 0123456789abcdef0123456789abcdef0123456789abcdef"
        val redacted = DiagnosticRedactor.redact(raw)

        assertFalse(redacted.contains("super-secret-pass"), redacted)
        assertFalse(redacted.contains("abc123def456"), redacted)
        assertFalse(redacted.contains("eyJhbGciOiJIUzI1NiJ9"), redacted)
        assertFalse(redacted.contains("alice@coffee.com"), redacted)
        assertFalse(redacted.contains("ashwin"), redacted)
        assertFalse(redacted.contains("ntfy.example.org"), redacted)
        assertFalse(redacted.contains("0123456789abcdef0123456789abcdef"), redacted)
        assertTrue(redacted.contains("[REDACTED]"), redacted)
        assertTrue(redacted.contains("[REDACTED_ADDR]"), redacted)
        assertTrue(redacted.contains("[REDACTED_URL]"), redacted)
        assertTrue(redacted.contains("[HOME]"), redacted)
    }

    @Test
    fun ringBufferAndRotatingDiskFileStayBounded() {
        val dir = isolatedLogDir()
        repeat(1_600) { i ->
            DiagnosticLog.record(
                DiagCategory.Sync,
                DiagLevel.Info,
                "sync-loop",
                "Event #$i synced for bob@teapot.com with padding " + "x".repeat(80),
            )
        }
        assertEquals(DiagnosticLog.MAX_MEMORY_EVENTS, DiagnosticLog.count())
        val recent = DiagnosticLog.recent(5)
        assertEquals(5, recent.size)
        assertTrue(recent.last().message.contains("Event #1599"))
        assertFalse(recent.last().message.contains("bob@teapot.com"))

        val activeLog = File(dir, "diagnostics.log")
        val rotatedLog = File(dir, "diagnostics.log.1")
        assertTrue(activeLog.isFile)
        assertTrue(rotatedLog.isFile, "Expected rotation after >128 KiB of logs")
        assertTrue(activeLog.length() + rotatedLog.length() <= 300L * 1024L)
    }

    @Test
    fun ignoreFailureRecordsRedactedErrorAndRethrowsCancellation() {
        isolatedLogDir()
        ignoreFailure(tag = "push-register", category = DiagCategory.Notification) {
            error("Failed for alice@coffee.com token=secret-999")
        }
        val events = DiagnosticLog.recent(5)
        assertEquals(1, events.size)
        assertEquals(DiagCategory.Notification, events.first().category)
        assertEquals("push-register", events.first().tag)
        assertFalse(events.first().message.contains("alice@coffee.com"))
        assertFalse(events.first().message.contains("secret-999"))

        assertFailsWith<CancellationException> {
            ignoreFailure { throw CancellationException("cancelled") }
        }
    }

    @Test
    fun diagnosticsCardExportsRedactedBundleAndClears() = runComposeUiTest {
        isolatedLogDir()
        DiagnosticLog.record(DiagCategory.Auth, DiagLevel.Warn, "unlock", "Failed unlock for alice@coffee.com")
        var savedName: String? = null
        var savedText: String? = null
        setContent {
            SocialAppTheme(useCustomFont = false) {
                DiagnosticsCard(
                    onSaveFile = { name, bytes ->
                        savedName = name
                        savedText = bytes.decodeToString()
                        "/tmp/$name"
                    },
                    onToast = {},
                )
            }
        }
        onNodeWithText("Save diagnostic log").performClick()
        waitUntil(timeoutMillis = 5_000) { savedName != null }
        assertEquals("socialapp-diagnostics.log", savedName)
        val bundle = requireNotNull(savedText)
        assertTrue(bundle.contains("# SocialApp Diagnostic Log (redacted)"))
        assertTrue(bundle.contains("[REDACTED_ADDR]"))
        assertFalse(bundle.contains("alice@coffee.com"))

        onNodeWithText("Clear").performClick()
        waitUntil(timeoutMillis = 5_000) { DiagnosticLog.count() == 0 }
    }
}
