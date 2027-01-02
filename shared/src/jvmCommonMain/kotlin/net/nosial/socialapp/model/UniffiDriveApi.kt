package net.nosial.socialapp.model

import uniffi.socialapp_core.Account

internal class UniffiDriveApi(private val raw: Account) : DriveApi {
    override suspend fun files(includeTrash: Boolean): List<FileItem> = mapErrors {
        raw.files(includeTrash).map { it.toModel() }
    }

    override suspend fun upload(name: String, data: ByteArray) = mapErrors {
        raw.uploadFile(name, data)
    }

    override suspend fun download(host: String, id: String): ByteArray = mapErrors {
        raw.downloadFile(host, id)
    }

    override suspend fun setStarred(host: String, id: String, starred: Boolean) = mapErrors {
        raw.setFileStarred(host, id, starred)
    }

    override suspend fun setTrashed(host: String, id: String, trashed: Boolean) = mapErrors {
        raw.setFileTrashed(host, id, trashed)
    }

    override suspend fun uploadPath(
        path: String,
        name: String,
        contentType: String,
        folderId: String,
        transferId: String,
    ): FileItem = mapErrors {
        raw.uploadFilePath(path, name, contentType, folderId, transferId).toModel()
    }

    override suspend fun resumeUpload(
        host: String,
        id: String,
        path: String,
        transferId: String,
    ): FileItem = mapErrors {
        raw.resumeFileUpload(host, id, path, transferId).toModel()
    }

    override suspend fun downloadToPath(
        host: String,
        id: String,
        targetPath: String,
        transferId: String,
    ) = mapErrors {
        raw.downloadFileToPath(host, id, targetPath, transferId)
    }

    override fun activeTransfers(): List<TransferProgressItem> = mapErrors {
        raw.activeTransfers().map { it.toModel() }
    }

    override fun cancelTransfer(transferId: String): Boolean = mapErrors {
        raw.cancelTransfer(transferId)
    }

    override suspend fun folders(): List<FolderItem> = mapErrors {
        raw.listFolders().map { it.toModel() }
    }

    override suspend fun createFolder(name: String, parentId: String): FolderItem = mapErrors {
        raw.createFolder(name, parentId).toModel()
    }

    override suspend fun updateFolder(id: String, name: String, parentId: String): FolderItem = mapErrors {
        raw.updateFolder(id, name, parentId).toModel()
    }

    override suspend fun deleteFolder(id: String) = mapErrors {
        raw.deleteFolder(id)
    }

    override suspend fun moveFile(host: String, id: String, newName: String, folderId: String): FileItem = mapErrors {
        raw.moveFile(host, id, newName, folderId).toModel()
    }

    override suspend fun removeEntry(host: String, id: String, deleteHostedData: Boolean) = mapErrors {
        raw.removeFileEntry(host, id, deleteHostedData)
    }

    override suspend fun emptyTrash(): Int = mapErrors {
        raw.emptyTrash().toInt()
    }

    override suspend fun grants(id: String): List<FileGrantItem> = mapErrors {
        raw.listFileGrants(id).map { it.toModel() }
    }

    override suspend fun grantAccess(id: String, grantees: List<String>): Boolean = mapErrors {
        raw.grantFileAccess(id, grantees)
    }

    override suspend fun revokeAccess(id: String, grantees: List<String>): Boolean = mapErrors {
        raw.revokeFileAccess(id, grantees)
    }

    override suspend fun requestCopy(host: String, id: String) = mapErrors {
        raw.requestFileCopy(host, id)
    }

    override suspend fun rehost(host: String, id: String, sourcePath: String) = mapErrors {
        raw.rehostFile(host, id, sourcePath)
    }

    override fun enableLocalKeeper(directory: String) = mapErrors {
        raw.enableLocalKeeper(directory)
    }

    override fun disableLocalKeeper() = mapErrors {
        raw.disableLocalKeeper()
    }

    override fun isLocalKeeper(): Boolean = mapErrors {
        raw.isLocalKeeper()
    }

    override suspend fun updateLocalCopies(): Int = mapErrors {
        raw.updateLocalCopies().toInt()
    }

    override suspend fun reconcile(): FileReconciliationItem = mapErrors {
        raw.reconcileFiles().toModel()
    }

    override suspend fun cleanupUnnamed(ids: List<String>): Int = mapErrors {
        raw.cleanupUnnamedFiles(ids).toInt()
    }

    override fun localCacheInfo(cacheDir: String, limitBytes: Long): LocalCacheInfo = mapErrors {
        raw.localCacheInfo(cacheDir, limitBytes.coerceAtLeast(0L).toULong()).toModel()
    }

    override fun enforceLocalCacheBudget(cacheDir: String, limitBytes: Long): LocalCacheInfo = mapErrors {
        raw.enforceLocalCacheBudget(cacheDir, limitBytes.coerceAtLeast(0L).toULong()).toModel()
    }

    override fun clearLocalCache(cacheDir: String) = mapErrors {
        raw.clearLocalCache(cacheDir)
    }
}
