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
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import net.nosial.socialapp.model.AdminApi
import net.nosial.socialapp.model.BackupManifestSummary
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.theme.AppDensityMode
import net.nosial.socialapp.theme.AppThemeMode
import net.nosial.socialapp.theme.AppUiSettings
import net.nosial.socialapp.theme.SocialAppTheme
import net.nosial.socialapp.ui.settings.BackupAndArchivesDialog
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class DesktopWorkspaceUiTest {
    @Test
    fun desktopShellRendersChromeMultiPaneViewsAndFoldsRailAtCompactWidth() = withSession { session ->
        val base = FakeAccount()
        val adminAccount = object : SocialAccount by base {
            override val admin: AdminApi = object : AdminApi by base.admin {
                override suspend fun isAvailable(): Boolean = true
            }
        }
        val uiSettings = AppUiSettings()
        var width by mutableStateOf(1280.dp)

        runComposeUiTest {
            setContent {
                Box(Modifier.size(width, 820.dp)) {
                    SocialAppRoot(
                        backend = FakeBackend(),
                        initialAccount = adminAccount,
                        initialTab = 1,
                        uiSettings = uiSettings,
                        useCustomFont = false,
                        desktopWorkspace = true,
                        session = session,
                    )
                }
            }

            waitUntil(timeoutMillis = 3_000) {
                onAllNodesWithTag("desktop_workspace_shell").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithTag("desktop_account_rail").assertIsDisplayed()
            onNodeWithTag("desktop_top_bar").assertIsDisplayed()
            onNodeWithTag("desktop_status_bar").assertIsDisplayed()
            onNodeWithTag("desktop_nav_inbox").assertIsDisplayed()
            onNodeWithTag("desktop_nav_chats").assertIsDisplayed()
            onNodeWithTag("desktop_nav_boards").assertIsDisplayed()
            onNodeWithTag("desktop_nav_contacts").assertIsDisplayed()
            onNodeWithTag("desktop_nav_files").assertIsDisplayed()
            onNodeWithTag("desktop_nav_bots").assertIsDisplayed()
            onNodeWithTag("desktop_nav_admin").assertIsDisplayed()

            // Inbox 3-column layout with folders sidebar & accent New message CTA.
            onNodeWithTag("desktop_inbox_three_pane").assertIsDisplayed()
            onNodeWithTag("desktop_inbox_folders_rail").assertIsDisplayed()
            onNodeWithTag("desktop_new_mail_button").assertIsDisplayed()

            // Files view with Upload sidebar.
            onNodeWithTag("desktop_nav_files").performClick()
            waitForIdle()
            onNodeWithTag("desktop_files_pane").assertIsDisplayed()
            onNodeWithTag("desktop_files_sidebar").assertIsDisplayed()
            onNodeWithTag("desktop_drive_upload").assertIsDisplayed()

            // Contacts view with list + 6-tile hero profile.
            onNodeWithTag("desktop_nav_contacts").performClick()
            waitForIdle()
            onNodeWithTag("desktop_contacts_list").assertIsDisplayed()
            waitUntil(timeoutMillis = 3_000) {
                onAllNodesWithTag("desktop_contact_hero").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Message").assertIsDisplayed()
            onNodeWithText("Mail").assertIsDisplayed()
            onNodeWithText("Timeline").assertIsDisplayed()

            // Folding rail below 760dp while preserving top & status bars.
            width = 680.dp
            waitForIdle()
            onAllNodesWithTag("desktop_account_rail").assertCountEquals(0)
            onNodeWithTag("desktop_top_bar").assertIsDisplayed()
            onNodeWithTag("desktop_status_bar").assertIsDisplayed()
        }
    }

    @Test
    fun commandPaletteSettingsOverlayThemeDensityScaleAndBandwidthGraphWork() = withSession { session ->
        val account = FakeAccount()
        val uiSettings = AppUiSettings()

        runComposeUiTest {
            setContent {
                Box(Modifier.size(1240.dp, 820.dp)) {
                    SocialAppRoot(
                        backend = FakeBackend(),
                        initialAccount = account,
                        initialTab = 0,
                        uiSettings = uiSettings,
                        useCustomFont = false,
                        desktopWorkspace = true,
                        session = session,
                    )
                }
            }

            waitUntil(timeoutMillis = 3_000) {
                onAllNodesWithTag("desktop_command_trigger").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithTag("desktop_command_trigger").performClick()
            waitForIdle()
            onNodeWithTag("desktop_command_palette").assertIsDisplayed()
            onNodeWithTag("desktop_command_input").performTextInput("Diagnostics")
            waitForIdle()
            onNodeWithText("Diagnostics & logs").performClick()
            waitForIdle()

            onNodeWithTag("desktop_settings_overlay").assertIsDisplayed()
            onNodeWithTag("diagnostics_card").assertIsDisplayed()

            // Switch to General page and test theme / density / scale controls.
            onNodeWithTag("settings_nav_general").performClick()
            waitForIdle()
            onNodeWithText("Slate").performClick()
            onNodeWithText("Compact").performClick()
            onNodeWithText("110%").performClick()
            waitForIdle()
            assertEquals(AppThemeMode.Slate, uiSettings.themeMode)
            assertEquals(AppDensityMode.Compact, uiSettings.densityMode)
            assertEquals(110, uiSettings.uiScalePercent)

            // Switch to Connection page and verify Canvas bandwidth chart renders.
            onNodeWithTag("settings_nav_connection").performClick()
            waitForIdle()
            onNodeWithTag("desktop_bandwidth_chart").assertIsDisplayed()

            // Back returns to workspace, and status bar notifications button opens notifications dialog.
            onNodeWithTag("desktop_settings_back").performClick()
            waitForIdle()
            onNodeWithTag("desktop_notifications_button").performClick()
            waitForIdle()
            onNodeWithText("Close").assertIsDisplayed()
            onNodeWithText("Close").performClick()
        }
    }

    @Test
    fun backupDialogSurfacesMissingAttachmentsWarningOnExport() {
        val account = FakeAccount()
        val toasts = mutableListOf<String>()

        runComposeUiTest {
            setContent {
                SocialAppTheme(useCustomFont = false) {
                    BackupAndArchivesDialog(
                        account = account,
                        backend = FakeBackend(),
                        onDismiss = {},
                        onToast = { toasts += it },
                        onSaveBackup = { _, _ ->
                            BackupManifestSummary(
                                directory = "/tmp/test.sbbackup",
                                sessionExported = true,
                                archives = listOf("mail"),
                                totalBytes = 2048L,
                                missingAttachments = 2,
                                note = "2 attachment(s) were unavailable locally and could not be embedded.",
                            )
                        },
                    )
                }
            }
            onNodeWithText("Export full backup").performClick()
            waitForIdle()
            onNodeWithText("Backup passphrase").performTextInput("correct-horse-battery")
            onNodeWithText("Confirm passphrase").performTextInput("correct-horse-battery")
            onNodeWithText("Save backup").performClick()
            waitUntil(timeoutMillis = 3_000) {
                onAllNodesWithText("2 attachment(s) were unavailable locally", substring = true)
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            onNodeWithText("2 attachment(s) were unavailable locally", substring = true).assertIsDisplayed()
        }
    }
}
