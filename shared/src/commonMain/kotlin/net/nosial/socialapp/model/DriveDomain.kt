package net.nosial.socialapp.model

data class FileItem(
    val id: String,
    val host: String,
    val name: String,
    val size: Long,
    val contentType: String,
    val starred: Boolean,
    val trashed: Boolean,
    val folderId: String = "",
)

data class FolderItem(
    val id: String,
    val name: String,
    val parentId: String = "",
    val created: Long = 0L,
    val modified: Long = 0L,
)

data class TransferProgressItem(
    val id: String,
    val name: String,
    val upload: Boolean,
    val done: Long,
    val total: Long,
)

data class FileGrantItem(
    val grantee: String,
    val created: Long,
    val expires: Long,
)

data class FileReconciliationItem(
    val missingCount: Int,
    val unnamedCount: Int,
    val missingIds: List<String>,
    val unnamedIds: List<String>,
)

data class LocalCacheInfo(
    val bytes: Long,
    val limitBytes: Long,
    val files: Int,
)

interface DriveApi {
    suspend fun files(includeTrash: Boolean): List<FileItem> = emptyList()

    suspend fun upload(name: String, data: ByteArray) {}

    suspend fun download(host: String, id: String): ByteArray = ByteArray(0)

    suspend fun setStarred(host: String, id: String, starred: Boolean) {}

    suspend fun setTrashed(host: String, id: String, trashed: Boolean) {}

    suspend fun uploadPath(
        path: String,
        name: String,
        contentType: String = "",
        folderId: String = "",
        transferId: String = "",
    ): FileItem = error("Streaming upload unavailable")

    suspend fun resumeUpload(
        host: String,
        id: String,
        path: String,
        transferId: String = "",
    ): FileItem = error("Upload resume unavailable")

    suspend fun downloadToPath(
        host: String,
        id: String,
        targetPath: String,
        transferId: String = "",
    ) {
        error("Streaming download unavailable")
    }

    fun activeTransfers(): List<TransferProgressItem> = emptyList()

    fun cancelTransfer(transferId: String = ""): Boolean = false

    suspend fun folders(): List<FolderItem> = emptyList()

    suspend fun createFolder(name: String, parentId: String = ""): FolderItem = error("Folders unavailable")

    suspend fun updateFolder(id: String, name: String, parentId: String = ""): FolderItem =
        error("Folders unavailable")

    suspend fun deleteFolder(id: String) {}

    suspend fun moveFile(host: String, id: String, newName: String, folderId: String): FileItem =
        error("Move unavailable")

    suspend fun removeEntry(host: String, id: String, deleteHostedData: Boolean) {}

    suspend fun emptyTrash(): Int = 0

    suspend fun grants(id: String): List<FileGrantItem> = emptyList()

    suspend fun grantAccess(id: String, grantees: List<String>): Boolean = true

    suspend fun revokeAccess(id: String, grantees: List<String>): Boolean = true

    suspend fun requestCopy(host: String, id: String) {}

    suspend fun rehost(host: String, id: String, sourcePath: String) {}

    fun enableLocalKeeper(directory: String) {}

    fun disableLocalKeeper() {}

    fun isLocalKeeper(): Boolean = false

    suspend fun updateLocalCopies(): Int = 0

    suspend fun reconcile(): FileReconciliationItem = FileReconciliationItem(0, 0, emptyList(), emptyList())

    suspend fun cleanupUnnamed(ids: List<String>): Int = 0

    fun localCacheInfo(cacheDir: String, limitBytes: Long = 256L * 1024 * 1024): LocalCacheInfo =
        LocalCacheInfo(0L, limitBytes, 0)

    fun enforceLocalCacheBudget(cacheDir: String, limitBytes: Long = 256L * 1024 * 1024): LocalCacheInfo =
        localCacheInfo(cacheDir, limitBytes)

    fun clearLocalCache(cacheDir: String) {}
}

internal object DefaultDriveApi : DriveApi
