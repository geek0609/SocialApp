package net.nosial.socialapp

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import net.nosial.socialapp.model.BackupApi
import net.nosial.socialapp.model.PortablePreview
import net.nosial.socialapp.model.QuestionKind
import net.nosial.socialapp.model.ServerQuestion
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.platform.AccountPrefs
import net.nosial.socialapp.platform.AccountStore
import net.nosial.socialapp.platform.DeviceSession
import net.nosial.socialapp.platform.NotificationTapTarget
import net.nosial.socialapp.platform.PickedFile
import net.nosial.socialapp.theme.SocialAppTheme
import net.nosial.socialapp.ui.auth.AccessScreen
import net.nosial.socialapp.ui.common.PortableFileInspectorHost
import net.nosial.socialapp.ui.common.TextPromptDialog
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class AuthAndSessionUiTest {
    @Test
    fun encryptedFilePromptMasksInputAndSubmitsExactValue() = runComposeUiTest {
        var submitted: String? = null
        setContent {
            SocialAppTheme(useCustomFont = false) {
                TextPromptDialog(
                    title = "Open file",
                    label = "File passphrase",
                    obscure = true,
                    onDismiss = {},
                    onConfirm = { submitted = it },
                )
            }
        }
        val input = " wOrD! "
        onNodeWithText("File passphrase").performTextInput(input)
        onNodeWithText("File passphrase").assertMasked(input.length)
        onNodeWithText("Save").performClick()
        assertEquals(input, submitted)
    }

    @Test
    fun desktopMasksSignInAndRegistrationImmediately() = runComposeUiTest {
        val directory = Files.createTempDirectory("socialapp-access").toFile()
        try {
            val session = DeviceSession(directory.path, FakeKeychain(available = false))
            setContent {
                Box(modifier = Modifier.size(1200.dp, 800.dp)) {
                    SocialAppRoot(backend = FakeBackend(), session = session, useCustomFont = false)
                }
            }
            onNodeWithText("File passphrase (if it has one)").performTextInput("a")
            onNodeWithText("File passphrase (if it has one)").assertMasked(1)
            onNodeWithText("Create account").performClick()
            waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Confirm passphrase").fetchSemanticsNodes().isNotEmpty() }
            for (label in listOf("Device passphrase (12+ characters)", "Confirm passphrase")) {
                onNodeWithText(label).performTextInput("aB3!")
                onNodeWithText(label).assertMasked(4)
            }
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun signOutRemovesUnlockedSessionEvenIfServerIsUnreachable() = runComposeUiTest {
        val directory = Files.createTempDirectory("socialapp-session").toFile()
        try {
            val session = DeviceSession(directory.path, FakeKeychain(available = false))
            session.save(byteArrayOf(1, 2, 3))
            setContent {
                Box(modifier = Modifier.size(410.dp, 800.dp)) {
                    SocialAppRoot(
                        backend = FakeBackend(),
                        initialAccount = FakeAccount(failSignOut = true),
                        initialTab = 4,
                        session = session,
                        useCustomFont = false,
                    )
                }
            }
            onNodeWithText("Sign out").performClick()
            waitForIdle()
            assertFalse(session.exists())
            onNodeWithText("Sign in with identity file").assertIsDisplayed()
            onNodeWithText("Server sign-out was not confirmed.").assertIsDisplayed()
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun signOutPreservesUnrelatedSavedSessions() {
        val directory = Files.createTempDirectory("socialapp-session").toFile()
        try {
            val first = DeviceSession(directory.path, FakeKeychain(available = false))
            val other = DeviceSession(directory.path, FakeKeychain(available = false))
            first.save(byteArrayOf(1))
            other.forgetCurrent()
            assertContentEquals(byteArrayOf(1), first.read())
            other.save(byteArrayOf(2))
            first.forgetCurrent()
            assertContentEquals(byteArrayOf(2), other.read())
            first.markUnlocked(first.read())
            first.forgetCurrent()
            assertFalse(other.exists())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun deviceSessionResavesAutomaticallyAfterRenewal() {
        val directory = Files.createTempDirectory("socialapp-renewal").toFile()
        try {
            val pass = "correct-horse-battery-staple"
            val account = FakeAccount(initialSessionId = "sess-1", initialGeneration = 1L)
            val session = DeviceSession(directory.path, FakeKeychain(available = false))
            val initialBytes = account.saveSession(pass)
            session.save(initialBytes, pass, account.sessionId(), account.connectionGeneration())

            // No-op when unchanged
            assertFalse(session.syncIfRenewed(account))
            assertEquals(1, account.saveSessionCalls)

            // Simulate background key renewal after ~1 day
            account.currentSessionId = "sess-2"
            account.currentGeneration = 2L
            assertTrue(session.syncIfRenewed(account))
            assertEquals(2, account.saveSessionCalls)
            assertTrue(session.read().decodeToString().contains("sess-2"))

            // Subsequent check with same renewed ID does not rewrite
            assertFalse(session.syncIfRenewed(account))

            // Sign-out still deletes the updated renewed file cleanly
            session.forgetCurrent()
            assertFalse(session.exists())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun unlockRewritesRenewedSessionFileImmediately() = runComposeUiTest {
        val directory = Files.createTempDirectory("socialapp-unlock").toFile()
        try {
            val pass = "correct-horse-battery-staple"
            val session = DeviceSession(directory.path, FakeKeychain(available = false))
            val staleBytes = "stale-session-sess-1".encodeToByteArray()
            session.save(staleBytes)

            val renewedAccount = FakeAccount(initialSessionId = "sess-renewed-2", initialGeneration = 2L)
            setContent {
                Box(modifier = Modifier.size(410.dp, 800.dp)) {
                    SocialAppRoot(
                        backend = FakeBackend(resumedAccount = renewedAccount),
                        session = session,
                        useCustomFont = false,
                    )
                }
            }
            waitForIdle()
            onNodeWithText("Device passphrase").performTextInput(pass)
            onNodeWithText("Device passphrase").assertMasked(pass.length)
            onNodeWithTag("unlock_submit_button").performClick()
            waitUntil(timeoutMillis = 5_000) {
                session.exists() && session.read().decodeToString().contains("sess-renewed-2")
            }
            assertTrue(session.read().decodeToString().contains("sess-renewed-2"))
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun encryptedFileOpensAfterAWrongPassphrase() = runComposeUiTest {
        val base = FakeAccount()
        val account = object : SocialAccount by base {
            override val backups: BackupApi = object : BackupApi by base.backups {
                override suspend fun verifyPortableFile(bytes: ByteArray, password: String): PortablePreview {
                    if (password.isEmpty()) error("password required")
                    delay(300)
                    if (password != "secret") error("wrong passphrase")
                    return PortablePreview("mail", true, "Confirmed", "Opened title", "From alice", "Body")
                }
            }
        }
        setContent {
            SocialAppTheme(useCustomFont = false) {
                PortableFileInspectorHost(
                    pendingBytes = remember { byteArrayOf(1) },
                    account = account,
                    backend = FakeBackend(),
                    onDone = {},
                )
            }
        }
        waitForIdle()
        onNodeWithText("Passphrase (if encrypted)").performTextInput("sec")
        onNodeWithText("Open").performClick()
        waitForIdle()
        onNodeWithText("Could not open this file: wrong passphrase").assertIsDisplayed()
        onNodeWithText("Passphrase (if encrypted)").performTextInput("ret")
        onNodeWithText("Open").performClick()
        waitForIdle()
        onNodeWithText("Opened title").assertIsDisplayed()
    }

    @Test
    fun signInReportsWhenTheSessionIsNotSaved() = withSession { session ->
        runComposeUiTest {
            var notice: String? = null
            session.save(byteArrayOf(1, 2, 3))
            setContent {
                SocialAppTheme(useCustomFont = false) {
                    AccessScreen(
                        backend = FakeBackend(),
                        session = session,
                        initialError = null,
                        onAuthenticated = { _, message -> notice = message },
                    )
                }
            }
            onNodeWithText("Create account").performClick()
            onNodeWithText("Address").performTextInput("new@nosial.net")
            waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("Continue") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithText("Continue").performClick()
            waitForIdle()
            onNodeWithTag("recovery_saved").performScrollTo().performClick()
            onNodeWithText("Complete registration").performScrollTo().performClick()
            waitForIdle()
            assertTrue(assertNotNull(notice).startsWith("Another saved session was kept"))
            assertContentEquals(byteArrayOf(1, 2, 3), session.read())
        }
    }

    @Test
    fun keychainNeedsNoPassphraseAndOpensTheSavedSession() {
        val directory = Files.createTempDirectory("socialapp-keychain").toFile()
        try {
            val keychain = FakeKeychain()
            val session = DeviceSession(directory.path, keychain)
            runComposeUiTest {
                var done = false
                register(session, FakeBackend(), onDone = {
                    assertEquals(null, it)
                    done = true
                })
                onNodeWithText("Device passphrase (12+ characters)").assertDoesNotExist()
                // The key file's passphrase may be left out, but has to be confirmed when there is one
                onNodeWithText("Save .sbkey").assertIsEnabled()
                onNodeWithText("Key file passphrase (optional)").performTextInput("secret")
                onNodeWithText("Save .sbkey").assertIsNotEnabled()
                onNodeWithText("Confirm passphrase").performTextInput("secreT")
                onNodeWithText("The two don’t match.").assertExists()
                onNodeWithText("Save .sbkey").assertIsNotEnabled()
                onNodeWithTag("recovery_saved").performScrollTo()
                waitForIdle()
                onNodeWithTag("recovery_saved").performClick()
                // Passphrases that differ would leave the key file unsaved without saying so
                onNodeWithText("Complete registration").assertIsNotEnabled()
                onNodeWithText("Confirm passphrase").performTextReplacement("secret")
                onNodeWithText("Complete registration").performScrollTo()
                waitForIdle()
                onNodeWithText("Complete registration").assertIsEnabled().performClick()
                waitUntil(timeoutMillis = 5_000) { done }
            }
            assertFalse(session.needsPassphrase())
            assertTrue(session.read().decodeToString().endsWith(keychain.key!!))
            runComposeUiTest {
                setContent { SocialAppRoot(FakeBackend(), session = session, useCustomFont = false) }
                waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Lounge Chat").fetchSemanticsNodes().isNotEmpty() }
            }
            // Without its key the session can't be opened, and nothing replaces it
            keychain.key = null
            runComposeUiTest {
                setContent { SocialAppRoot(FakeBackend(), session = session, useCustomFont = false) }
                val message = "The system keychain no longer holds the key of the saved session. Sign in with your .sbkey file."
                waitUntil(timeoutMillis = 5_000) { onAllNodesWithText(message).fetchSemanticsNodes().isNotEmpty() }
            }
            assertTrue(session.exists())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun registrationWithoutAKeychainConfirmsThePassphrase() = withSession { session ->
        runComposeUiTest {
            var done = false
            register(session, FakeBackend(), onDone = {
                assertEquals(null, it)
                done = true
            }) {
                waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Confirm passphrase").fetchSemanticsNodes().isNotEmpty() }
                onNodeWithText("Device passphrase (12+ characters)").performTextInput("correct-horse")
                onNodeWithText("Continue").assertIsNotEnabled()
                onNodeWithText("Confirm passphrase").performTextInput("correct-horse")
            }
            onNodeWithText("Complete registration").assertIsNotEnabled()
            onNodeWithTag("recovery_saved").performScrollTo().performClick()
            onNodeWithText("Complete registration").performScrollTo().performClick()
            waitUntil(timeoutMillis = 5_000) { done }
            assertTrue(session.needsPassphrase())
            assertTrue(session.read().decodeToString().endsWith("correct-horse"))
        }
    }

    @Test
    fun sessionMovesToTheKeychainOnlyWhenAsked() {
        val directory = Files.createTempDirectory("socialapp-move").toFile()
        try {
            DeviceSession(directory.path, FakeKeychain(available = false)).save(byteArrayOf(1))
            val keychain = FakeKeychain()
            val session = DeviceSession(directory.path, keychain)
            assertTrue(session.needsPassphrase())
            runComposeUiTest {
                setContent { SocialAppRoot(FakeBackend(), session = session, useCustomFont = false) }
                onNodeWithText("Device passphrase").performTextInput("correct-horse")
                onNodeWithTag("unlock_submit_button").performClick()
                waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Lounge Chat").fetchSemanticsNodes().isNotEmpty() }
            }
            assertTrue(session.needsPassphrase())
            runComposeUiTest {
                setContent {
                    SocialAppRoot(FakeBackend(), FakeAccount(), initialTab = 4, session = session, useCustomFont = false)
                }
                onNodeWithText("Ask for a passphrase when the app opens").performScrollTo().performClick()
                assertTrue(session.needsPassphrase())
                onNodeWithText("Stop asking").performClick()
                waitUntil(timeoutMillis = 5_000) { !session.needsPassphrase() }
            }
            assertFalse(java.io.File(directory, "session.sbkey").exists())
            session.forget()
            assertFalse(session.exists())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun serverPasswordIsAskedForAndConfirmed() = withSession { session ->
        runComposeUiTest {
            var done = false
            val backend = FakeBackend(question = ServerQuestion(QuestionKind.NewPassword))
            register(session, backend, onDone = { done = true }) {
                waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Confirm passphrase").fetchSemanticsNodes().isNotEmpty() }
                onNodeWithText("Device passphrase (12+ characters)").performTextInput("correct-horse")
                onNodeWithText("Confirm passphrase").performTextInput("correct-horse")
            }
            onNodeWithTag("recovery_saved").performScrollTo().performClick()
            onNodeWithText("Complete registration").performScrollTo().performClick()
            waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Confirm password").fetchSemanticsNodes().isNotEmpty() }
            onNodeWithText("Cancel").performClick()
            waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Registration was cancelled.").fetchSemanticsNodes().isNotEmpty() }
            onNodeWithText("Complete registration").performScrollTo().performClick()
            waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Confirm password").fetchSemanticsNodes().isNotEmpty() }
            onNodeWithText("Password").performTextInput("hunter2")
            onAllNodesWithText("Continue")[0].assertIsNotEnabled()
            onNodeWithText("Confirm password").performTextInput("hunter2")
            onAllNodesWithText("Continue")[0].performClick()
            waitUntil(timeoutMillis = 5_000) { done }
            assertEquals(listOf(null, "hunter2"), backend.answers)
        }
    }

    @Test
    fun multiAccountSwitchAndLockPreservesBothSessions() {
        val root = Files.createTempDirectory("socialapp-switch-").toFile()
        try {
            val keychains = mutableMapOf<String, FakeKeychain>()
            val store = AccountStore(root.path) { dir -> keychains.getOrPut(dir) { FakeKeychain() } }
            val aliceSlot = store.registerAccount("alice@coffee.com")
            val bobSlot = store.registerAccount("bob@teapot.com")
            store.setActiveSlot(aliceSlot.slotId)
            val aliceKey = store.sessionFor(aliceSlot.slotId).newKey()!!
            val bobKey = store.sessionFor(bobSlot.slotId).newKey()!!
            store.sessionFor(aliceSlot.slotId).save("alice".encodeToByteArray(), aliceKey, inKeychain = true)
            store.sessionFor(bobSlot.slotId).save("bob".encodeToByteArray(), bobKey, inKeychain = true)

            val aliceAccount = FakeAccount(accountAddress = "alice@coffee.com")
            val bobAccount = FakeAccount(accountAddress = "bob@teapot.com")
            var bobResumed = false
            val backend = FakeBackend(
                onResumeAccount = { dir ->
                    if (dir == bobSlot.directory) {
                        bobResumed = true
                        bobAccount
                    } else {
                        aliceAccount
                    }
                },
            )

            runComposeUiTest {
                setContent {
                    SocialAppRoot(
                        backend = backend,
                        store = store,
                        useCustomFont = false,
                    )
                }
                waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("profile_avatar_button").fetchSemanticsNodes().isNotEmpty() }
                onNodeWithTag("profile_avatar_button").performClick()
                onNodeWithText("alice@coffee.com").assertIsDisplayed()
                onNodeWithText("bob@teapot.com").performClick()
                waitUntil(timeoutMillis = 5_000) { aliceAccount.disconnectCalls >= 1 && bobResumed }
                waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("profile_avatar_button").fetchSemanticsNodes().isNotEmpty() }
                onNodeWithTag("profile_avatar_button").performClick()
                waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("bob@teapot.com").fetchSemanticsNodes().isNotEmpty() }
                onNodeWithText("bob@teapot.com").assertIsDisplayed()
                onNodeWithText("Lock account").performScrollTo().performClick()
                waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("unlock_submit_button").fetchSemanticsNodes().isNotEmpty() }
                assertEquals(0, aliceAccount.signOutCalls)
                assertEquals(0, bobAccount.signOutCalls)
                assertEquals(1, bobAccount.disconnectCalls)
                assertEquals(2, store.listAccounts().size)
            }
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun idleTimeoutAutoLocksAccountWithoutSigningOut() {
        val root = Files.createTempDirectory("socialapp-idle-").toFile()
        try {
            val store = AccountStore(root.path) { FakeKeychain() }
            val slot = store.registerAccount("alice@coffee.com")
            val key = store.sessionFor(slot.slotId).newKey()!!
            store.sessionFor(slot.slotId).save("alice".encodeToByteArray(), key, inKeychain = true)
            store.savePrefs(slot.slotId, AccountPrefs(idleTimeoutMinutes = 5))
            val account = FakeAccount(accountAddress = "alice@coffee.com")
            runComposeUiTest {
                setContent {
                    SocialAppRoot(
                        backend = FakeBackend(resumedAccount = account),
                        initialAccount = account,
                        store = store,
                        idleCheckIntervalMs = 20L,
                        idleTimeoutOverrideMs = 80L,
                        useCustomFont = false,
                    )
                }
                waitUntil(timeoutMillis = 5_000) {
                    onAllNodesWithText("Locked after 5 min of inactivity.").fetchSemanticsNodes().isNotEmpty()
                }
                assertEquals(0, account.signOutCalls)
                assertEquals(1, account.disconnectCalls)
            }
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun signInWithRememberUncheckedDoesNotSaveSession() {
        val root = Files.createTempDirectory("socialapp-noremember-").toFile()
        try {
            val store = AccountStore(root.path) { FakeKeychain() }
            val account = FakeAccount(accountAddress = "temp@coffee.com")
            var authenticated = false
            runComposeUiTest {
                setContent {
                    SocialAppTheme(useCustomFont = false) {
                        AccessScreen(
                            backend = FakeBackend(onSignInAccount = { account }),
                            session = DeviceSession(root.path, FakeKeychain()),
                            store = store,
                            initialError = null,
                            onPickFile = { _, _ -> PickedFile("temp.sbkey", byteArrayOf(1, 2, 3)) },
                            onAuthenticated = { _, _ -> authenticated = true },
                            onSlotAuthenticated = { _, _, _, _ -> authenticated = true },
                        )
                    }
                }
                onNodeWithText("Choose .sbkey file").performClick()
                onNodeWithText("Remember this account on this device").performClick()
                onAllNodesWithText("Sign in").onLast().performClick()
                waitUntil(timeoutMillis = 5_000) { authenticated }
                assertTrue(store.listAccounts().isEmpty())
            }
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun notificationTapDoesNotBypassLockOnKeychainAccount() {
        val root = Files.createTempDirectory("socialapp-lock-route-").toFile()
        try {
            val store = AccountStore(root.path) { FakeKeychain() }
            val slot = store.registerAccount("alice@coffee.com")
            val sess = store.sessionFor(slot.slotId)
            val key = sess.newKey()!!
            sess.save("sealed".encodeToByteArray(), key, inKeychain = true)
            assertFalse(sess.needsPassphrase())

            val state = AppState(store = store, initialAccount = null).apply {
                activeSlotId = null
                preferredSlotId = slot.slotId
                lockedSlotId = slot.slotId
                openSaved = false
            }
            state.routeFromNotification(
                NotificationTapTarget(accountSlotId = slot.slotId, tab = 0, chatId = "c-1"),
            )
            assertFalse(state.openSaved, "Notification tap must not auto-unlock a locked account")
        } finally {
            root.deleteRecursively()
        }
    }
}
