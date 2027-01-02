package net.nosial.socialapp

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import net.nosial.socialapp.model.DriveApi
import net.nosial.socialapp.model.FileItem
import net.nosial.socialapp.model.LocalCacheInfo
import net.nosial.socialapp.model.SecurityApi
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.model.StorageUsage
import net.nosial.socialapp.platform.PendingUploadRecord
import net.nosial.socialapp.platform.PendingUploadStore
import net.nosial.socialapp.platform.PickedFilePath
import net.nosial.socialapp.theme.SocialAppTheme
import net.nosial.socialapp.ui.files.FilesDrivePane
import net.nosial.socialapp.ui.files.FilesDriveState
import net.nosial.socialapp.ui.files.formatQuotaError
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class DriveFeaturesTest {
    @Test
    fun pendingUploadStorePersistsAcrossRestartsAndAutoResumesOnMount() {
        val dir = Files.createTempDirectory("socialapp-drive-resume").toFile()
        try {
            val source = File(dir, "video.mp4").apply { writeBytes(ByteArray(4096) { it.toByte() }) }
            val record = PendingUploadRecord(
                host = "coffee.com",
                id = "file-resume-1",
                name = "video.mp4",
                size = source.length(),
                folderId = "",
                sourcePath = source.absolutePath,
                persistedCopy = false,
            )
            PendingUploadStore.save(dir.absolutePath, record)
            val listed = PendingUploadStore.list(dir.absolutePath)
            assertEquals(1, listed.size)
            assertTrue(PendingUploadStore.isSourceValid(listed.first()))

            var resumedArgs: Triple<String, String, String>? = null
            val base = FakeAccount()
            val serverEntry = FileItem(
                id = "file-resume-1",
                host = "coffee.com",
                name = "video.mp4",
                size = source.length(),
                contentType = "video/mp4",
                starred = false,
                trashed = false,
            )
            val fake = object : SocialAccount by base {
                override val drive: DriveApi = object : DriveApi by base.drive {
                    override suspend fun files(includeTrash: Boolean) = listOf(serverEntry)

                    override suspend fun resumeUpload(host: String, id: String, path: String, transferId: String): FileItem {
                        resumedArgs = Triple(host, id, path)
                        return serverEntry
                    }
                }
            }

            runBlocking {
                val toasts = mutableListOf<String>()
                val state = FilesDriveState(
                    account = fake,
                    accountDirectory = dir.absolutePath,
                    scope = this,
                    onPickFilePath = { null },
                    onSaveFileFromPath = { _, _ -> null },
                    onToast = { toasts += it },
                )
                state.loadDrive()
                var tries = 0
                while (resumedArgs == null && tries < 50) {
                    delay(20)
                    tries++
                }
                assertEquals(Triple("coffee.com", "file-resume-1", source.absolutePath), resumedArgs)
                assertTrue(PendingUploadStore.list(dir.absolutePath).isEmpty())
                assertTrue(toasts.any { it.contains("Resumed upload of video.mp4") })
            }
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun storageQuotaBannerPreChecksUploadAndFormatsServerQuotaErrors() = withSession { session ->
        var uploadAttempted = false
        val toasts = mutableListOf<String>()
        val base = FakeAccount()
        val fake = object : SocialAccount by base {
            override val security: SecurityApi = object : SecurityApi by base.security {
                override suspend fun storageUsage() = listOf(
                    StorageUsage(
                        scope = "files",
                        bytes = 9_500_000L,
                        bytesLimit = 10_000_000L,
                        items = 12L,
                        itemsLimit = 100L,
                    ),
                )
            }
            override val drive: DriveApi = object : DriveApi by base.drive {
                override suspend fun uploadPath(
                    path: String,
                    name: String,
                    contentType: String,
                    folderId: String,
                    transferId: String,
                ): FileItem {
                    uploadAttempted = true
                    error("Quota exceeded")
                }
            }
        }

        runComposeUiTest {
            setContent {
                SocialAppTheme(useCustomFont = false) {
                    FilesDrivePane(
                        account = fake,
                        accountDirectory = session.directoryPath(),
                        onBack = null,
                        onOpenPortable = {},
                        onPickFilePath = { PickedFilePath("big.bin", "/tmp/big.bin", 2_000_000L) },
                        onToast = { toasts += it },
                    )
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Storage (files):", substring = true).fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithTag("drive_upload").performClick()
            waitUntil(timeoutMillis = 5_000) { toasts.any { it.contains("Storage quota exceeded") } }
            assertFalse(uploadAttempted, "Upload exceeding known quota must fail before sending bytes")
        }

        assertTrue(formatQuotaError("storage quota exceeded").contains("Delete unused files"))
    }

    @Test
    fun inlineDrivePreviewsRenderTextAndImagesAndEnforceCacheBudget() = withSession { session ->
        val pngBytes = ByteArrayOutputStream().also { out ->
            ImageIO.write(BufferedImage(64, 64, BufferedImage.TYPE_INT_RGB), "png", out)
        }.toByteArray()
        val textFile = FileItem("txt-1", "coffee.com", "notes.md", 24L, "text/markdown", false, false)
        val imgFile = FileItem("img-1", "coffee.com", "photo.png", pngBytes.size.toLong(), "image/png", false, false)
        var budgetEnforcedCount = 0
        val base = FakeAccount()
        val fake = object : SocialAccount by base {
            override val drive: DriveApi = object : DriveApi by base.drive {
                override suspend fun files(includeTrash: Boolean) = listOf(textFile, imgFile)

                override suspend fun download(host: String, id: String): ByteArray = when (id) {
                    "txt-1" -> "# Hello Drive Preview\nOK".encodeToByteArray()
                    "img-1" -> pngBytes
                    else -> ByteArray(0)
                }

                override fun enforceLocalCacheBudget(cacheDir: String, limitBytes: Long): LocalCacheInfo {
                    budgetEnforcedCount++
                    return LocalCacheInfo(bytes = 128L, limitBytes = limitBytes, files = 1)
                }
            }
        }

        runComposeUiTest {
            setContent {
                SocialAppTheme(useCustomFont = false) {
                    FilesDrivePane(
                        account = fake,
                        accountDirectory = session.directoryPath(),
                        onBack = null,
                        onOpenPortable = {},
                        onToast = {},
                    )
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("notes.md").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("notes.md").performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("# Hello Drive Preview", substring = true).fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Close").performClick()
            waitForIdle()

            onNodeWithText("photo.png").performClick()
            waitUntil(timeoutMillis = 5_000) { budgetEnforcedCount >= 2 }
            onNodeWithText("Download").assertIsDisplayed()
            onNodeWithText("Close").performClick()
        }
    }
}
