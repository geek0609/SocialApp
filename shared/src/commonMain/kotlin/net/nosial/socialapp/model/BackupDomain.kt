package net.nosial.socialapp.model

data class HistoryArchiveItem(
    val name: String,
    val fileName: String,
    val bytes: Long,
    val parts: Int,
)

interface CheckedBackup : AutoCloseable {
    val address: String

    val missingAttachments: Int
        get() = 0

    fun sealedIdentity(): ByteArray?

    fun sessionBytes(): ByteArray

    suspend fun mergeInto(account: SocialAccount, password: String): Long
}

data class BackupManifestSummary(
    val directory: String,
    val sessionExported: Boolean,
    val archives: List<String>,
    val totalBytes: Long,
    val note: String,
    val missingAttachments: Int = 0,
)

interface BackupApi {
    suspend fun verifyPortableFile(bytes: ByteArray, password: String): PortablePreview =
        error("Portable verification unavailable")

    suspend fun listHistoryArchives(): List<HistoryArchiveItem> = emptyList()

    suspend fun exportHistoryArchive(
        name: String,
        targetDir: String,
        password: String = "",
        replace: Boolean = true,
    ): String = error("History export unavailable")

    suspend fun importHistoryArchive(name: String, sourceDir: String, password: String = ""): Int =
        error("History import unavailable")

    suspend fun exportFullBackup(targetDir: String, password: String = ""): BackupManifestSummary =
        error("Account backup unavailable")

    suspend fun writeBackupFile(path: String, password: String): BackupManifestSummary =
        error("Account backup unavailable")

    suspend fun writeDesktopBackup(
        path: String,
        key: ByteArray,
        keyPassword: String,
        password: String,
    ): BackupManifestSummary = error("SocialDesktop export unavailable")

    suspend fun importMailFile(bytes: ByteArray, password: String = ""): PortablePreview =
        error("Mail import unavailable")
}

internal object DefaultBackupApi : BackupApi
