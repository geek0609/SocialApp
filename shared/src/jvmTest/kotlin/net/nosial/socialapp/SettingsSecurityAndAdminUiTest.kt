package net.nosial.socialapp

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import net.nosial.socialapp.model.AccountTransitionResult
import net.nosial.socialapp.model.AdminApi
import net.nosial.socialapp.model.AdminReportDetailRow
import net.nosial.socialapp.model.AdminReportRow
import net.nosial.socialapp.model.AdminServerSummary
import net.nosial.socialapp.model.AnswerQuestion
import net.nosial.socialapp.model.BackupApi
import net.nosial.socialapp.model.BackupManifestSummary
import net.nosial.socialapp.model.BotApi
import net.nosial.socialapp.model.BotCommandItem
import net.nosial.socialapp.model.BotDetail
import net.nosial.socialapp.model.CallApi
import net.nosial.socialapp.model.Conversation
import net.nosial.socialapp.model.HistoryArchiveItem
import net.nosial.socialapp.model.HostKeyChangeInfo
import net.nosial.socialapp.model.IceServerItem
import net.nosial.socialapp.model.KeyFileInspection
import net.nosial.socialapp.model.PendingLinkHandle
import net.nosial.socialapp.model.ProfileApi
import net.nosial.socialapp.model.QuestionKind
import net.nosial.socialapp.model.ServerProbeInfo
import net.nosial.socialapp.model.ServerQuestion
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.model.SocialBackend
import net.nosial.socialapp.platform.AccountPrefs
import net.nosial.socialapp.platform.DeviceSession
import net.nosial.socialapp.platform.PickedFile
import net.nosial.socialapp.theme.SocialAppTheme
import net.nosial.socialapp.ui.auth.AccessScreen
import net.nosial.socialapp.ui.more.MoreTab
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class SettingsSecurityAndAdminUiTest {
    @Test
    fun cancelDeviceRevocation() = runComposeUiTest {
        val account = FakeAccount()
        var width by mutableStateOf(380.dp)
        setContent {
            SocialAppTheme {
                Box(Modifier.size(width, 600.dp)) { net.nosial.socialapp.ui.settings.DeviceSettings(account) }
            }
        }
        onNodeWithText("Devices").performClick()
        onNodeWithText("This device").assertIsDisplayed()
        onAllNodesWithText("Revoke").assertCountEquals(1)
        onNodeWithText("Revoke").performClick()
        width = 900.dp
        waitForIdle()
        onNodeWithText("Revoke session").assertIsNotEnabled()
        onNodeWithText("Cancel").performClick()
        onNodeWithText("4444 5555 6666").assertIsDisplayed()
        assertEquals(0, account.revocations)
    }

    @Test
    fun deviceSettingsFailureRetryAndCompromisedRevocation() = runComposeUiTest {
        val account = FakeAccount().apply {
            failDevicesOnce = true
            failRevokeOnce = true
        }
        setContent {
            SocialAppTheme {
                Box(Modifier.size(400.dp, 700.dp)) {
                    net.nosial.socialapp.ui.settings.DeviceSettings(
                        account = account,
                        onPickFile = { _, _ -> PickedFile("identity.sbkey", byteArrayOf(1, 2, 3)) },
                    )
                }
            }
        }
        onNodeWithText("Devices").performClick()
        onNodeWithText("Unable to fetch devices").assertIsDisplayed()
        onNodeWithText("Retry").performClick()
        onNodeWithText("4444 5555 6666").assertIsDisplayed()
        onNodeWithText("Revoke").performClick()
        onNodeWithText("Choose .sbkey file").performClick()
        onNodeWithText("identity.sbkey").assertIsDisplayed()
        onNodeWithText("Revoke session").performClick()
        onNodeWithText("Check the account key file and its passphrase.").assertIsDisplayed()
        assertEquals(0, account.revocations)
        onNodeWithText("The other device was lost or compromised").performClick()
        onNodeWithText("Other devices will only trust signatures from this session that they already saved.").assertIsDisplayed()
        onNodeWithText("Revoke session").performClick()
        onNodeWithText("Session 4444 5555 6666 revoked.").assertIsDisplayed()
        onAllNodesWithText("Revoke").assertCountEquals(0)
        assertEquals(1, account.revocations)
        assertEquals(true, account.lastRevokedCompromised)
    }

    @Test
    fun createBotRequiresSavingKeyBeforeClosingDialog() = runComposeUiTest {
        val directory = Files.createTempDirectory("socialapp-bot").toFile()
        try {
            val expectedKey = "bot-key-bytes-123".encodeToByteArray()
            var savedName: String? = null
            var savedBytes: ByteArray? = null
            val account = FakeAccount(botKeyBytes = expectedKey)
            val session = DeviceSession(directory.path, FakeKeychain(available = false))

            setContent {
                SocialAppTheme(useCustomFont = false) {
                    Box(modifier = Modifier.size(900.dp, 700.dp)) {
                        MoreTab(
                            account = account,
                            session = session,
                            backend = FakeBackend(),
                            wide = true,
                            profile = account.profile.summary(),
                            onRefreshProfile = {},
                            onOpenAccountSheet = {},
                            onSignOut = {},
                            onToast = {},
                            onSaveFile = { name, bytes ->
                                savedName = name
                                savedBytes = bytes
                                "/tmp/$name"
                            },
                        )
                    }
                }
            }
            waitForIdle()
            onNodeWithText("Bots").performClick()
            waitForIdle()
            onNodeWithTag("new_bot_fab").performClick()
            waitForIdle()
            onNodeWithTag("bot_username_field").performTextInput("backup-bot")
            onNodeWithText("Key passphrase (optional)").performTextInput("aB3!")
            onNodeWithText("Key passphrase (optional)").assertMasked(4)
            onNodeWithText("Create").assertIsNotEnabled()
            onNodeWithText("Confirm passphrase").performTextInput("aB3!")
            onNodeWithText("Create").performClick()
            waitForIdle()

            // Save dialog appears and Done is disabled until key is saved
            onNodeWithText("Save bot key").assertIsDisplayed()
            onNodeWithText("backup-bot@nosial.net").assertIsDisplayed()
            onNodeWithTag("bot_key_done_button").assertIsNotEnabled()

            // Save .sbkey unlocks Done
            onNodeWithText("Save .sbkey").performClick()
            waitForIdle()
            assertEquals("backup-bot@nosial.net.sbkey", savedName)
            assertContentEquals(expectedKey, savedBytes)
            onNodeWithTag("bot_key_done_button").assertIsEnabled()

            onNodeWithTag("bot_key_done_button").performClick()
            waitForIdle()
            onAllNodesWithTag("bot_key_done_button").assertCountEquals(0)
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun botKeyDialogSurvivesResize() = withSession { session ->
        runComposeUiTest {
            var width by mutableStateOf(410.dp)
            showApp(session, tab = 4) { width }
            onNodeWithText("Bots").performClick()
            waitForIdle()
            onNodeWithTag("new_bot_fab").performClick()
            waitForIdle()
            onNodeWithTag("bot_username_field").performTextInput("backup-bot")
            onNodeWithText("Create").performClick()
            waitForIdle()
            for (next in listOf(900.dp, 410.dp)) {
                width = next
                waitForIdle()
                onNodeWithText("Save bot key").assertIsDisplayed()
            }
        }
    }

    @Test
    fun serverProbeOptionalChallengeAndSecuritySettingsWork() = withSession { session ->
        runComposeUiTest {
            var done = false
            val backend = FakeBackend(
                question = ServerQuestion(QuestionKind.ProfileField, optional = true, label = "Display name"),
                probeResult = ServerProbeInfo(
                    domain = "coffee.com",
                    protocol = "1.0",
                    hostTitle = "Coffee",
                    hostDescription = "",
                    transports = listOf("tcp", "http"),
                    capabilities = listOf("chats", "boards"),
                    registrationOpen = false,
                    registrationInvitation = true,
                    accountExists = false,
                    firstContact = true,
                ),
            )
            setContent {
                SocialAppTheme(useCustomFont = false) {
                    AccessScreen(
                        backend = backend,
                        session = session,
                        initialError = null,
                        onAuthenticated = { _, _ -> done = true },
                    )
                }
            }
            onNodeWithText("Create account").performClick()
            onNodeWithText("Address").performTextInput("newuser@coffee.com")
            onNodeWithText("Check server").performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Invitation code required").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Capabilities: chats, boards").assertIsDisplayed()
            waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Confirm passphrase").fetchSemanticsNodes().isNotEmpty() }
            onNodeWithText("Device passphrase (12+ characters)").performTextInput("correct-horse")
            onNodeWithText("Confirm passphrase").performTextInput("correct-horse")
            onNodeWithText("Continue").performScrollTo().performClick()
            waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Complete registration").fetchSemanticsNodes().isNotEmpty() }
            onNodeWithTag("recovery_saved").performScrollTo().performClick()
            onNodeWithText("Complete registration").performScrollTo().performClick()
            waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Skip").fetchSemanticsNodes().isNotEmpty() }
            onNodeWithText("Skip").performClick()
            waitUntil(timeoutMillis = 5_000) { done }
            assertEquals(listOf<String?>(null), backend.answers)
        }

        // Security, host key trust, OTP secret and connection preferences UI
        val account = FakeAccount().apply {
            pendingHostKeyChanges.add(HostKeyChangeInfo("coffee.com", 1, 2, false))
        }
        var latestPrefs by mutableStateOf(AccountPrefs())
        runComposeUiTest {
            setContent {
                SocialAppTheme(useCustomFont = false) {
                    androidx.compose.foundation.layout.Column(
                        Modifier.size(420.dp, 800.dp),
                    ) {
                        net.nosial.socialapp.ui.settings.AccountSecuritySettings(
                            account = account,
                            prefs = latestPrefs,
                            onPrefsChange = { latestPrefs = it },
                            onToast = {},
                        )
                    }
                }
            }
            onNodeWithText("Server & capabilities").performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Host key changed for coffee.com").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Accept updated keys").performClick()
            waitUntil(timeoutMillis = 5_000) { account.acceptedHostKeyDomain == "coffee.com" }
            onNodeWithText("Server & capabilities").performClick()

            onNodeWithText("Connection preferences").performClick()
            onNodeWithText("Proxy remote servers").performClick()
            assertEquals(true, account.lastProxyRemote)
            assertEquals(true, latestPrefs.proxyRemote)
            onNodeWithText("Connection preferences").performClick()

            onNodeWithText("Account security & lifecycle").performClick()
            onNodeWithText("Enable OTP").performClick()
            onNodeWithText("Enable").performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("JBSWY3DPEHPK3PXP").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Done").performClick()
            assertEquals(1, account.otpEnabledCount)
        }
    }

    @Test
    fun deviceLinkingSafetyCodeRejectionRecoveryPreviewAndMoveWork() = withSession { session ->
        val linkedTarget = FakeAccount(accountAddress = "linked@coffee.com")
        var cancelledHandle = false
        var pollReady = false
        val handle = object : PendingLinkHandle {
            override val code: String = "sblink:coffee.com:test-mailbox"
            override val safetyCode: String = "1234-5678-9012"
            override val createdAtMs: Long = System.currentTimeMillis()

            override suspend fun pollAndConnect(answer: AnswerQuestion): SocialAccount? =
                if (pollReady) linkedTarget else null

            override suspend fun cancel() {
                cancelledHandle = true
            }
        }
        val backend = FakeBackend().apply { fakeLinkHandle = handle }
        var authenticatedAccount: SocialAccount? = null

        // 1. New device generates link code + safety code, cancels once, then links on approval
        runComposeUiTest {
            setContent {
                SocialAppTheme(useCustomFont = false) {
                    AccessScreen(
                        backend = backend,
                        session = session,
                        initialError = null,
                        onAuthenticated = { acct, _ -> authenticatedAccount = acct },
                    )
                }
            }
            onNodeWithText("Link").performClick()
            onNodeWithTag("link_domain_field").performTextInput("coffee.com")
            onNodeWithText("Generate link code").performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("1234-5678-9012").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Cancel").performClick()
            waitUntil(timeoutMillis = 5_000) { cancelledHandle }

            pollReady = true
            onNodeWithText("Generate link code").performClick()
            waitUntil(timeoutMillis = 5_000) { authenticatedAccount === linkedTarget }
        }

        // 2. Existing device inspects link code, rejects first (no access), approves second, replaces recovery code & previews/executes recovery
        val existing = FakeAccount(accountAddress = "alice@coffee.com")
        var savedBackupName: String? = null
        var transitioned: AccountTransitionResult? = null
        runComposeUiTest {
            setContent {
                SocialAppTheme(useCustomFont = false) {
                    androidx.compose.foundation.layout.Column(Modifier.size(460.dp, 820.dp)) {
                        net.nosial.socialapp.ui.settings.RecoveryAndMoveSettings(
                            account = existing,
                            directory = session.directoryPath(),
                            onAccountTransitioned = { transitioned = it },
                            onPickFile = { _, _ -> PickedFile("alice.sbkey", "key-bytes".encodeToByteArray()) },
                            onSaveFile = { name, _ ->
                                savedBackupName = name
                                "/tmp/$name"
                            },
                            onToast = {},
                        )
                    }
                }
            }
            onNodeWithTag("recovery_move_toggle").performClick()
            waitForIdle()

            // Inspect & Reject link code -> cancelled, NOT approved
            onNodeWithText("Link a new device").performClick()
            onNodeWithTag("approve_link_code_field").performTextInput("sblink:coffee.com:test-mailbox")
            onNodeWithText("Inspect code").performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("1234-5678-9012").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Reject").performClick()
            waitUntil(timeoutMillis = 5_000) { existing.cancelledLinkCodes == listOf("sblink:coffee.com:test-mailbox") }
            assertTrue(existing.approvedLinkCodes.isEmpty())

            // Inspect & Approve with identity key
            onNodeWithText("Link a new device").performClick()
            onNodeWithTag("approve_link_code_field").performTextInput("sblink:coffee.com:test-mailbox")
            onNodeWithText("Inspect code").performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Choose .sbkey identity file").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Choose .sbkey identity file").performClick()
            onNodeWithText("Approve device").performClick()
            waitUntil(timeoutMillis = 5_000) { existing.approvedLinkCodes == listOf("sblink:coffee.com:test-mailbox") }

            // Preview recovery -> run same-server recovery -> mandatory backup save before Continue
            onNodeWithText("Recover account").performClick()
            onNodeWithTag("recovery_preview_code_field").performTextInput("OLD CODE")
            onNodeWithText("Preview recovery").performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Recovery preview (no changes made yet)").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Choose existing .sbkey").performScrollTo().performClick()
            onNodeWithText("Recover here").performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Save your new identity key").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Continue").assertIsNotEnabled()
            onNodeWithText("Save alice@coffee.com-recovered.sbkey").performClick()
            waitUntil(timeoutMillis = 5_000) { savedBackupName == "alice@coffee.com-recovered.sbkey" }
            onNodeWithText("Continue").assertIsEnabled().performClick()
            waitUntil(timeoutMillis = 5_000) { transitioned != null }
            assertEquals(1, existing.recoveredSameServerCalls)
        }
    }

    @Test
    fun linkLookupRequiresAnExplicitAction() = runComposeUiTest {
        var lookups = 0
        val base = FakeAccount()
        val account = object : SocialAccount by base {
            override val profile: ProfileApi = object : ProfileApi by base.profile {
                override suspend fun resolveSocialLink(text: String): String {
                    lookups++
                    return "Verified $text"
                }
            }
        }
        setContent {
            SocialAppTheme(useCustomFont = false) {
                net.nosial.socialapp.ui.settings.ProfileSettings(account) {}
            }
        }
        onNodeWithText("Look up a Socialbox link").performClick()
        onNodeWithText("Socialbox link").performTextInput("someone@coffee.com")
        waitForIdle()
        assertEquals(0, lookups)
        onNodeWithText("Look up").performClick()
        onNodeWithText("Verified someone@coffee.com").assertIsDisplayed()
        assertEquals(1, lookups)
    }

    @Test
    fun backupCallsBotManagementReportAndAdminDialogsWork() = withSession { session ->
        var exportedFull = false
        var rangCall = false
        var cancelledCall = false
        var savedBotCmd: String? = null
        var submittedReport: String? = null
        var confirmedAnnounce = false

        val base = FakeAccount()
        val fake = object : SocialAccount by base {
            override val backups: BackupApi = object : BackupApi by base.backups {
                override suspend fun listHistoryArchives() = listOf(
                    HistoryArchiveItem("inbox", "inbox.sba", 2048L, 1),
                )

                override suspend fun exportFullBackup(targetDir: String, password: String): BackupManifestSummary {
                    exportedFull = true
                    return BackupManifestSummary(targetDir, true, listOf("inbox.sba"), 4096L, "Includes local archives")
                }
            }
            override val calls: CallApi = object : CallApi by base.calls {
                override suspend fun iceServers() = listOf(
                    IceServerItem(listOf("stun:coffee.com:3478"), "", "", 0L),
                )

                override suspend fun ring(chatId: String, media: List<String>): String {
                    rangCall = true
                    return "call-1234567890"
                }

                override suspend fun signalDirect(chatId: String, callId: String, kind: String, sdpOrCandidate: String) {
                    if (kind == "cancel") cancelledCall = true
                }
            }
            override val bots: BotApi = object : BotApi by base.bots {
                override suspend fun detail(address: String) = BotDetail(
                    address = address,
                    created = 0L,
                    enabledFeatures = listOf("inbox"),
                    allowedFeatures = listOf("inbox", "direct_chats"),
                    commands = listOf(BotCommandItem("help", "Show help")),
                    keyFingerprints = listOf("abcd1234"),
                    rawKeys = listOf("rawkey1"),
                )

                override suspend fun setCommands(address: String, commands: List<BotCommandItem>) {
                    savedBotCmd = commands.lastOrNull()?.command
                }
            }
            override val admin: AdminApi = object : AdminApi by base.admin {
                override suspend fun isAvailable() = true

                override suspend fun listReports(page: Int) = listOf(
                    AdminReportRow("report:link:fixture", 1, listOf("spam")),
                )

                override suspend fun getReportEntries(subject: String): List<AdminReportDetailRow> {
                    check(subject == "report:link:fixture")
                    return listOf(AdminReportDetailRow("user@coffee.com", "spam", "Repeated links"))
                }

                override suspend fun serverSummary() = AdminServerSummary(
                    domain = "coffee.com",
                    version = "0.5.0",
                    started = 0L,
                    databaseLatencyMs = 4L,
                    activeAccounts = 12L,
                    capabilities = listOf("inbox", "direct_chats"),
                    administrators = listOf("keeper@coffee.com"),
                )

                override suspend fun announce(title: String, text: String): Boolean {
                    confirmedAnnounce = title == "Maintenance" && text == "Soon"
                    return true
                }
            }
        }
        val fakeBackend = object : SocialBackend by FakeBackend() {
            override fun inspectKeyFile(bytes: ByteArray, password: String) = net.nosial.socialapp.model.KeyFileInspection(
                kind = "bot",
                address = "helperbot@coffee.com",
                locked = false,
                isSession = false,
                fingerprint = "feedface12345678",
            )
        }

        runComposeUiTest {
            // 1. M11 Backup dialog + external .sbkey inspection
            setContent {
                SocialAppTheme(useCustomFont = false) {
                    net.nosial.socialapp.ui.settings.BackupAndArchivesDialog(
                        account = fake,
                        backend = fakeBackend,
                        onDismiss = {},
                        onToast = {},
                        onSaveBackup = { account, pass ->
                            assertEquals("passphrase-test", pass)
                            account.backups.exportFullBackup("test", pass)
                        },
                    )
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("inbox").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Export full backup").performClick()
            onNodeWithText("Save backup").assertIsNotEnabled()
            onNodeWithText("Backup passphrase").performTextInput("passphrase-test")
            onNodeWithText("Backup passphrase").assertMasked(15)
            onNodeWithText("Save backup").assertIsNotEnabled()
            onNodeWithText("Confirm passphrase").performTextInput("passphrase-test")
            onNodeWithText("Confirm passphrase").assertMasked(15)
            onNodeWithText("Save backup").performClick()
            waitUntil(timeoutMillis = 5_000) { exportedFull }
            onNodeWithText("Backup inventory").performScrollTo().assertIsDisplayed()
        }

        runComposeUiTest {
            // 2. M11 External .sbkey file handler
            setContent {
                SocialAppTheme(useCustomFont = false) {
                    net.nosial.socialapp.ui.settings.ExternalFileHost(
                        pending = PendingExternalFile("helper.sbkey", byteArrayOf(1, 2, 3)),
                        account = null,
                        backend = fakeBackend,
                        onDone = {},
                        onToast = {},
                    )
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Identity: helperbot@coffee.com").fetchSemanticsNodes().isNotEmpty()
            }
        }

        runComposeUiTest {
            // 2b. External .sbxa archive handler (passphrase -> inspect -> restore history)
            var mergedArchive = false
            var doneCalled = false
            val archiveBackend = object : SocialBackend by fakeBackend {
                override fun openBackupFile(
                    path: String,
                    stagingDir: String,
                    password: String,
                ): net.nosial.socialapp.model.CheckedBackup {
                    assertEquals("/tmp/desktop.sbxa", path)
                    assertEquals("archive-passphrase", password)
                    return object : net.nosial.socialapp.model.CheckedBackup {
                        override val address: String = "ashwin@nosial.net"

                        override fun sealedIdentity(): ByteArray = byteArrayOf(1, 2, 3)

                        override fun sessionBytes(): ByteArray = byteArrayOf(4, 5, 6)

                        override suspend fun mergeInto(account: SocialAccount, password: String): Long {
                            mergedArchive = true
                            return 12L
                        }

                        override fun close() = Unit
                    }
                }
            }
            setContent {
                SocialAppTheme(useCustomFont = false) {
                    net.nosial.socialapp.ui.settings.ExternalFileHost(
                        pending = PendingExternalFile("desktop.sbxa", ByteArray(0), "/tmp/desktop.sbxa"),
                        account = fake,
                        backend = archiveBackend,
                        onDone = { doneCalled = true },
                        onToast = {},
                    )
                }
            }
            onNodeWithText("Backup passphrase").performTextInput("archive-passphrase")
            onNodeWithText("Open").performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Account: ashwin@nosial.net").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Restore history").performClick()
            waitUntil(timeoutMillis = 5_000) { mergedArchive && doneCalled }
        }

        runComposeUiTest {
            // 3. M12 Call signaling dialog + explicit media capability notice
            setContent {
                SocialAppTheme(useCustomFont = false) {
                    net.nosial.socialapp.ui.chats.CallSignalingDialog(
                        account = fake,
                        chat = Conversation("chat-1", "bob@coffee.com", "Bob", false, "Open"),
                        onDismiss = {},
                        onToast = {},
                    )
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("ICE servers discovered: 1").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Ring").performClick()
            waitUntil(timeoutMillis = 5_000) { rangCall }
            onNodeWithText("Cancel / Hang up").performClick()
            waitUntil(timeoutMillis = 5_000) { cancelledCall }
        }

        runComposeUiTest {
            // 4. M13 Bot management dialog
            setContent {
                SocialAppTheme(useCustomFont = false) {
                    net.nosial.socialapp.ui.more.BotManagementDialog(
                        account = fake,
                        botAddress = "helperbot@coffee.com",
                        onSaveFile = { _, _ -> "/tmp/key.sbkey" },
                        onDismiss = {},
                        onToast = {},
                    )
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("/help").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Command").performTextInput("ping")
            onNodeWithText("Add command").performClick()
            waitUntil(timeoutMillis = 5_000) { savedBotCmd == "ping" }
        }

        runComposeUiTest {
            // 5. M14 Report abuse dialog shows destination + evidence before sending
            setContent {
                SocialAppTheme(useCustomFont = false) {
                    net.nosial.socialapp.ui.admin.ReportAbuseDialog(
                        targetLabel = "spammer@teapot.com",
                        destinationServer = "coffee.com",
                        evidenceSummary = "Selected chat message",
                        onDismiss = {},
                        onSubmit = { reason, note -> submittedReport = "$reason:$note" },
                        onToast = {},
                    )
                }
            }
            onNodeWithText("Destination server: coffee.com").assertIsDisplayed()
            onNodeWithText("Evidence sent: Selected chat message").assertIsDisplayed()
            onNodeWithText("Submit report").performClick()
            waitUntil(timeoutMillis = 5_000) { submittedReport == "spam:" }
        }

        runComposeUiTest {
            // 6. M14 Admin console requires confirmation before destructive/broadcast actions
            setContent {
                SocialAppTheme(useCustomFont = false) {
                    net.nosial.socialapp.ui.admin.AdminConsolePane(
                        account = fake,
                        onBack = null,
                        onToast = {},
                    )
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("coffee.com").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Title").performScrollTo().performTextInput("Maintenance")
            onNodeWithText("Message").performScrollTo().performTextInput("Soon")
            onNodeWithText("Send announcement").performScrollTo().performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Confirm administrative action").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Confirm").performClick()
            waitUntil(timeoutMillis = 5_000) { confirmedAnnounce }
            onNodeWithText("Reports").performScrollTo().performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Review reports").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Review reports").performScrollTo().performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Repeated links").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("user@coffee.com").assertExists()
            onNodeWithText("Done").performClick()
        }
    }
}
