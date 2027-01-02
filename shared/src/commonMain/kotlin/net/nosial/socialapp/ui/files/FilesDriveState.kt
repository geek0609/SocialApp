package net.nosial.socialapp.ui.files

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.nosial.socialapp.model.FileItem
import net.nosial.socialapp.model.FolderItem
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.model.StorageUsage
import net.nosial.socialapp.model.TransferProgressItem
import net.nosial.socialapp.platform.DiagCategory
import net.nosial.socialapp.platform.DiagLevel
import net.nosial.socialapp.platform.DiagnosticLog
import net.nosial.socialapp.platform.MAX_IMAGE_SIDE
import net.nosial.socialapp.platform.PendingUploadRecord
import net.nosial.socialapp.platform.PendingUploadStore
import net.nosial.socialapp.platform.PickedFilePath
import net.nosial.socialapp.platform.PlatformEnv
import net.nosial.socialapp.platform.ignoreFailure
import net.nosial.socialapp.ui.common.attempt
import net.nosial.socialapp.ui.common.formatBytes

private const val DEFAULT_CACHE_LIMIT_MB = 256
private const val BYTES_PER_MIB = 1024L * 1024L

internal fun formatQuotaError(rawMessage: String?): String {
    val msg = rawMessage.orEmpty()
    val lower = msg.lowercase()
    val storageLimit = "storage" in lower && "limit" in lower
    val isQuota = "quota" in lower || storageLimit || "insufficient" in lower
    return if (isQuota) {
        "Server storage quota exceeded ($msg). Delete unused files or empty Trash, then retry."
    } else {
        msg.ifBlank { "Transfer failed." }
    }
}

@Stable
internal class FilesDriveState(
    val account: SocialAccount,
    val accountDirectory: String,
    private val scope: CoroutineScope,
    private val onPickFilePath: suspend (String) -> PickedFilePath?,
    private val onSaveFileFromPath: suspend (String, String) -> String?,
    private val onToast: (String) -> Unit,
    initialCacheLimitMb: Int = DEFAULT_CACHE_LIMIT_MB,
    private val autoResumeEnabled: Boolean = true,
) {
    val cacheDir: String = "$accountDirectory/file-cache"
    val keeperDir: String = "$accountDirectory/kept-files"

    var cacheLimitMb by mutableStateOf(initialCacheLimitMb.coerceIn(32, 4096))
    val cacheLimitBytes: Long
        get() = cacheLimitMb.toLong() * BYTES_PER_MIB

    var filter by mutableStateOf("My files")
    var currentFolderId by mutableStateOf("")
    var items by mutableStateOf<List<FileItem>>(emptyList())
    var folders by mutableStateOf<List<FolderItem>>(emptyList())
    var storageUsages by mutableStateOf<List<StorageUsage>>(emptyList())
    var loading by mutableStateOf(false)
    private var driveRequest = 0
    var selectedIds by mutableStateOf<Set<Pair<String, String>>>(emptySet())
    var activeTransfers by mutableStateOf<List<TransferProgressItem>>(emptyList())
    var activeTransferId by mutableStateOf<String?>(null)
    var activeTransferLabel by mutableStateOf<String?>(null)
    var failedUpload by mutableStateOf<Pair<FileItem, PickedFilePath>?>(null)
    var pendingRestarts by mutableStateOf<List<PendingUploadRecord>>(emptyList())
    private val autoResumedKeys = mutableSetOf<Pair<String, String>>()

    var showCreateFolder by mutableStateOf(false)
    var confirmEmptyTrash by mutableStateOf(false)
    var renameFolderTarget by mutableStateOf<FolderItem?>(null)
    var moveFileTarget by mutableStateOf<FileItem?>(null)
    var deleteFileTarget by mutableStateOf<FileItem?>(null)
    var grantsFileTarget by mutableStateOf<FileItem?>(null)
    var showStorageDialog by mutableStateOf(false)
    var previewTarget by mutableStateOf<FileItem?>(null)
    var previewContent by mutableStateOf<DrivePreviewContent>(DrivePreviewContent.Loading)

    val primaryFileQuota: StorageUsage?
        get() = storageUsages.firstOrNull { u ->
            u.bytesLimit > 0L && (u.scope.contains("file", ignoreCase = true) || u.scope.contains("drive", ignoreCase = true))
        } ?: storageUsages.firstOrNull { it.bytesLimit > 0L }

    val childFolders: List<FolderItem>
        get() = if (filter == "My files") folders.filter { it.parentId == currentFolderId } else emptyList()

    val visibleFiles: List<FileItem>
        get() = when (filter) {
            "Starred" -> items.filter { it.starred }
            "Trash" -> items
            else -> items.filter { it.folderId == currentFolderId }
        }

    val breadcrumbs: List<FolderItem>
        get() {
            val byId = folders.associateBy { it.id }
            val chain = mutableListOf<FolderItem>()
            var cursor = currentFolderId
            var guard = 0
            while (cursor.isNotBlank() && guard < 16) {
                val folder = byId[cursor] ?: break
                chain.add(0, folder)
                cursor = folder.parentId
                guard++
            }
            return chain
        }

    fun selectFilter(nextFilter: String) {
        filter = nextFilter
        selectedIds = emptySet()
        if (nextFilter != "My files") currentFolderId = ""
        loadDrive(nextFilter)
    }

    fun navigateUp() {
        currentFolderId = breadcrumbs.dropLast(1).lastOrNull()?.id.orEmpty()
        selectedIds = emptySet()
    }

    fun openFolder(folderId: String) {
        currentFolderId = folderId
        selectedIds = emptySet()
    }

    fun toggleSelection(fileKey: Pair<String, String>, checked: Boolean) {
        selectedIds = if (checked) selectedIds + fileKey else selectedIds - fileKey
    }

    fun loadDrive(targetFilter: String = filter) {
        val req = ++driveRequest
        scope.launch {
            loading = true
            var loadedItems: List<FileItem>? = null
            attempt { account.drive.files(includeTrash = targetFilter == "Trash") }
                .onSuccess {
                    if (req == driveRequest) {
                        items = it
                        loadedItems = it
                    }
                }
                .onFailure { e ->
                    DiagnosticLog.recordFailure(DiagCategory.Transfer, "drive-list", e)
                    if (req == driveRequest) onToast("Could not load files: ${e.message}")
                }
            attempt { account.drive.folders() }
                .onSuccess { if (req == driveRequest) folders = it }
            attempt { account.security.storageUsage() }
                .onSuccess { if (req == driveRequest) storageUsages = it }
            if (req == driveRequest) {
                loading = false
                if (targetFilter != "Trash") {
                    reconcilePendingRestarts(loadedItems.orEmpty())
                }
            }
        }
    }

    private fun reconcilePendingRestarts(serverItems: List<FileItem>) {
        val byKey = serverItems.associateBy { it.host to it.id }
        val stored = PendingUploadStore.list(accountDirectory)
        val valid = mutableListOf<PendingUploadRecord>()
        for (rec in stored) {
            val matchingEntry = byKey[rec.host to rec.id]
            if (matchingEntry == null || !PendingUploadStore.isSourceValid(rec)) {
                PendingUploadStore.cleanupSource(accountDirectory, rec)
                PendingUploadStore.remove(accountDirectory, rec.host, rec.id)
            } else {
                valid += rec
            }
        }
        pendingRestarts = valid
        if (autoResumeEnabled && activeTransferId == null) {
            val next = valid.firstOrNull { (it.host to it.id) !in autoResumedKeys }
            if (next != null) {
                autoResumedKeys += next.host to next.id
                resumePersistedUpload(next, automatic = true)
            }
        }
    }

    fun resumePersistedUpload(record: PendingUploadRecord, automatic: Boolean = false) {
        if (activeTransferId != null) return
        scope.launch {
            if (!PendingUploadStore.isSourceValid(record)) {
                PendingUploadStore.cleanupSource(accountDirectory, record)
                PendingUploadStore.remove(accountDirectory, record.host, record.id)
                pendingRestarts = pendingRestarts.filterNot { it.host == record.host && it.id == record.id }
                onToast("Original file for ${record.name} is no longer available. Use Resume upload from original file.")
                return@launch
            }
            val tid = "auto-res-${record.id}"
            activeTransferId = tid
            activeTransferLabel = if (automatic) "Resuming ${record.name}…" else "Retrying ${record.name}…"
            DiagnosticLog.record(DiagCategory.Transfer, DiagLevel.Info, "upload-resume", "Resuming persisted upload (auto=$automatic)")
            try {
                attempt { account.drive.resumeUpload(record.host, record.id, record.sourcePath, tid) }
                    .onSuccess {
                        PendingUploadStore.cleanupSource(accountDirectory, record)
                        PendingUploadStore.remove(accountDirectory, record.host, record.id)
                        pendingRestarts = pendingRestarts.filterNot { it.host == record.host && it.id == record.id }
                        failedUpload?.takeIf { it.first.host == record.host && it.first.id == record.id }?.let {
                            if (it.second.temporary) PlatformEnv.discardTransferFile(it.second.path)
                            failedUpload = null
                        }
                        onToast("Resumed upload of ${record.name}")
                        loadDrive()
                    }
                    .onFailure { e ->
                        DiagnosticLog.recordFailure(DiagCategory.Transfer, "upload-resume", e)
                        onToast("Resume interrupted: ${formatQuotaError(e.message)}")
                    }
            } finally {
                if (activeTransferId == tid) {
                    activeTransferId = null
                    activeTransferLabel = null
                }
            }
        }
    }

    fun discardPersistedUpload(record: PendingUploadRecord) {
        PendingUploadStore.cleanupSource(accountDirectory, record)
        PendingUploadStore.remove(accountDirectory, record.host, record.id)
        pendingRestarts = pendingRestarts.filterNot { it.host == record.host && it.id == record.id }
    }

    fun dispose() {
        activeTransferId?.let { account.drive.cancelTransfer(it) }
        failedUpload?.second?.let { if (it.temporary) PlatformEnv.discardTransferFile(it.path) }
    }

    fun cancelActiveTransfer() {
        activeTransferId?.let { account.drive.cancelTransfer(it) }
    }

    fun trashOrRestoreSelected() {
        val chosen = items.filter { (it.host to it.id) in selectedIds }
        val targetTrash = filter != "Trash"
        scope.launch {
            var failed = 0
            for (f in chosen) {
                attempt { account.drive.setTrashed(f.host, f.id, targetTrash) }
                    .onFailure { failed++ }
            }
            selectedIds = emptySet()
            loadDrive()
            val verb = if (targetTrash) "Moved selected files to Trash" else "Restored selected files"
            onToast(if (failed == 0) verb else "$verb ($failed failed)")
        }
    }

    fun startStreamingUpload() {
        if (activeTransferId != null) return
        scope.launch {
            val picked = attempt { onPickFilePath("Upload file") }
                .onFailure { onToast("Could not open file: ${it.message}") }
                .getOrNull() ?: return@launch
            val quota = primaryFileQuota
            if (quota != null && quota.bytesLimit > 0L && quota.bytes + picked.size > quota.bytesLimit) {
                val remaining = (quota.bytesLimit - quota.bytes).coerceAtLeast(0L)
                if (picked.temporary) PlatformEnv.discardTransferFile(picked.path)
                onToast(
                    "Storage quota exceeded: ${picked.name} (${formatBytes(picked.size)}) exceeds " +
                        "${formatBytes(remaining)} remaining. Delete files or empty Trash first.",
                )
                return@launch
            }
            val tid = "up-${System.currentTimeMillis()}"
            val folder = currentFolderId
            try {
                if (activeTransferId != null) return@launch
                activeTransferId = tid
                activeTransferLabel = "Uploading ${picked.name}…"
                val before = attempt { account.drive.files(false).map { it.host to it.id }.toSet() }.getOrNull()
                attempt { account.drive.uploadPath(picked.path, picked.name, "", folder, tid) }
                    .onSuccess {
                        onToast("Uploaded ${picked.name}")
                        loadDrive()
                    }.onFailure { e ->
                        DiagnosticLog.recordFailure(DiagCategory.Transfer, "upload", e)
                        onToast("Upload interrupted: ${formatQuotaError(e.message)}")
                        if (before != null) {
                            val entry = attempt { account.drive.files(false) }.getOrNull()?.singleOrNull {
                                (it.host to it.id) !in before && it.name == picked.name &&
                                    it.folderId == folder && it.size == picked.size
                            }
                            if (entry != null) {
                                failedUpload?.second?.let { if (it.temporary) PlatformEnv.discardTransferFile(it.path) }
                                failedUpload = entry to picked
                                val prepared = withContext(Dispatchers.IO) {
                                    PendingUploadStore.prepareSource(accountDirectory, picked)
                                }
                                if (prepared != null) {
                                    val rec = PendingUploadRecord(
                                        host = entry.host,
                                        id = entry.id,
                                        name = picked.name,
                                        size = picked.size,
                                        folderId = folder,
                                        sourcePath = prepared.first,
                                        persistedCopy = prepared.second,
                                    )
                                    PendingUploadStore.save(accountDirectory, rec)
                                    pendingRestarts = (pendingRestarts.filterNot { it.host == rec.host && it.id == rec.id }) + rec
                                }
                            }
                        }
                    }
            } finally {
                if (picked.temporary && failedUpload?.second != picked) PlatformEnv.discardTransferFile(picked.path)
                if (activeTransferId == tid) activeTransferId = null
            }
        }
    }

    fun discardFailedUpload() {
        val (entry, picked) = failedUpload ?: return
        if (picked.temporary) PlatformEnv.discardTransferFile(picked.path)
        pendingRestarts.firstOrNull { it.host == entry.host && it.id == entry.id }?.let(::discardPersistedUpload)
        failedUpload = null
    }

    fun resumeFailedUpload() {
        val (entry, picked) = failedUpload ?: return
        if (activeTransferId != null) return
        scope.launch {
            val tid = "res-${System.currentTimeMillis()}"
            activeTransferId = tid
            activeTransferLabel = "Resuming ${picked.name}…"
            try {
                attempt { account.drive.resumeUpload(entry.host, entry.id, picked.path, tid) }
                    .onSuccess {
                        if (picked.temporary) PlatformEnv.discardTransferFile(picked.path)
                        pendingRestarts.firstOrNull { it.host == entry.host && it.id == entry.id }?.let(::discardPersistedUpload)
                        failedUpload = null
                        onToast("Resumed upload of ${picked.name}")
                        loadDrive()
                    }
                    .onFailure { e ->
                        DiagnosticLog.recordFailure(DiagCategory.Transfer, "upload-resume", e)
                        onToast("Resume failed: ${formatQuotaError(e.message)}")
                    }
            } finally {
                if (activeTransferId == tid) {
                    activeTransferId = null
                    activeTransferLabel = null
                }
            }
        }
    }

    fun openPreview(file: FileItem) {
        previewTarget = file
        val kind = classifyDrivePreview(file)
        if (kind == DrivePreviewKind.Unsupported) {
            previewContent = DrivePreviewContent.Unavailable(
                "Inline preview supports images up to ${formatBytes(MAX_IMAGE_PREVIEW_BYTES)} " +
                    "and text/code files up to ${formatBytes(MAX_TEXT_PREVIEW_BYTES)}. Download this file to open it externally.",
            )
            return
        }
        previewContent = DrivePreviewContent.Loading
        scope.launch {
            val result = attempt {
                val bytes = account.drive.download(file.host, file.id)
                withContext(Dispatchers.IO) {
                    ignoreFailure(tag = "preview-cache-write", category = DiagCategory.Transfer) {
                        val safeId = file.id.replace(Regex("""[^A-Za-z0-9._-]"""), "_")
                        val cacheTarget = "$cacheDir/preview-$safeId"
                        PlatformEnv.writeCacheFile(cacheTarget, bytes)
                        account.drive.enforceLocalCacheBudget(cacheDir, cacheLimitBytes)
                    }
                }
                when (kind) {
                    DrivePreviewKind.Image -> {
                        val bitmap = withContext(Dispatchers.Default) { PlatformEnv.decodeImage(bytes, MAX_IMAGE_SIDE) }
                        if (bitmap != null) {
                            DrivePreviewContent.ImageReady(bitmap)
                        } else {
                            DrivePreviewContent.Unavailable("Could not decode image preview.")
                        }
                    }
                    DrivePreviewKind.Text -> {
                        val limit = MAX_TEXT_PREVIEW_BYTES.toInt()
                        val truncated = bytes.size > limit
                        val slice = if (truncated) bytes.copyOf(limit) else bytes
                        DrivePreviewContent.TextReady(slice.decodeToString(), truncated)
                    }
                    DrivePreviewKind.Unsupported -> DrivePreviewContent.Unavailable("Preview unavailable.")
                }
            }
            if (previewTarget?.id == file.id && previewTarget?.host == file.host) {
                previewContent = result.getOrElse { e ->
                    DiagnosticLog.recordFailure(DiagCategory.Transfer, "drive-preview", e)
                    DrivePreviewContent.Unavailable(e.message ?: "Could not load file preview.")
                }
            }
        }
    }

    fun closePreview() {
        previewTarget = null
        previewContent = DrivePreviewContent.Loading
    }

    fun updateCacheLimitMb(newLimitMb: Int, onSaved: ((Int) -> Unit)? = null) {
        val clamped = newLimitMb.coerceIn(32, 4096)
        cacheLimitMb = clamped
        onSaved?.invoke(clamped)
        scope.launch {
            withContext(Dispatchers.IO) {
                ignoreFailure(tag = "cache-budget-enforce", category = DiagCategory.Transfer) {
                    account.drive.enforceLocalCacheBudget(cacheDir, clamped.toLong() * BYTES_PER_MIB)
                }
            }
        }
    }

    fun resumeFromSource(entry: FileItem) {
        if (activeTransferId != null) return
        scope.launch {
            val picked = attempt { onPickFilePath("Choose the original file for ${entry.name}") }
                .onFailure { onToast("Could not open file: ${it.message}") }
                .getOrNull() ?: return@launch
            val tid = "resume-${entry.id}"
            try {
                if (activeTransferId != null) return@launch
                if (picked.size != entry.size) {
                    onToast("Choose the original file. The selected file has a different size.")
                    return@launch
                }
                activeTransferId = tid
                activeTransferLabel = "Resuming ${entry.name}…"
                attempt { account.drive.resumeUpload(entry.host, entry.id, picked.path, tid) }
                    .onSuccess {
                        failedUpload?.takeIf { it.first.host == entry.host && it.first.id == entry.id }?.let {
                            if (it.second.temporary) PlatformEnv.discardTransferFile(it.second.path)
                            failedUpload = null
                        }
                        onToast("Uploaded ${entry.name}")
                        loadDrive()
                    }
                    .onFailure { onToast("Could not resume upload: ${it.message}") }
            } finally {
                if (picked.temporary) PlatformEnv.discardTransferFile(picked.path)
                if (activeTransferId == tid) {
                    activeTransferId = null
                    activeTransferLabel = null
                }
            }
        }
    }

    fun startStreamingDownload(file: FileItem) {
        if (activeTransferId != null) return
        scope.launch {
            val tempPath = attempt { PlatformEnv.tempTransferFile("socialapp-dl-", ".bin") }
                .onFailure { onToast("Cannot create download file: ${it.message}") }
                .getOrNull() ?: return@launch
            val tid = "dl-${System.currentTimeMillis()}"
            try {
                if (file.size < 0 || PlatformEnv.availableDiskBytes(tempPath) - 4L * 1024 * 1024 < file.size) {
                    onToast("Not enough free disk space to download ${file.name}.")
                    return@launch
                }
                activeTransferId = tid
                activeTransferLabel = "Downloading ${file.name}…"
                val downloaded = attempt { account.drive.downloadToPath(file.host, file.id, tempPath, tid) }
                    .onFailure { onToast("Download failed: ${it.message}") }
                if (downloaded.isFailure) return@launch
                activeTransferId = null
                val saved = attempt { onSaveFileFromPath(file.name, tempPath) }
                    .onFailure { onToast("Save failed: ${it.message}") }
                    .getOrNull()
                if (saved != null) onToast("Saved ${file.name} to $saved")
            } finally {
                if (activeTransferId == tid) activeTransferId = null
                PlatformEnv.discardTransferFile(tempPath)
            }
        }
    }

    fun toggleStar(file: FileItem) {
        scope.launch {
            runCatching { account.drive.setStarred(file.host, file.id, !file.starred) }
                .onSuccess { loadDrive() }
                .onFailure { e -> onToast("Update failed: ${e.message}") }
        }
    }

    fun toggleTrash(file: FileItem) {
        scope.launch {
            runCatching { account.drive.setTrashed(file.host, file.id, !file.trashed) }
                .onSuccess { loadDrive() }
                .onFailure { e -> onToast("Update failed: ${e.message}") }
        }
    }

    fun requestCopy(file: FileItem) {
        scope.launch {
            runCatching { account.drive.requestCopy(file.host, file.id) }
                .onSuccess { onToast("Requested copy of ${file.name}") }
                .onFailure { e -> onToast("Copy request failed: ${e.message}") }
        }
    }

    fun rehostFile(file: FileItem) {
        scope.launch {
            val picked = onPickFilePath("Choose local copy to rehost") ?: return@launch
            attempt {
                try {
                    account.drive.rehost(file.host, file.id, picked.path)
                } finally {
                    if (picked.temporary) PlatformEnv.discardTransferFile(picked.path)
                }
            }
                .onSuccess {
                    onToast("Rehosted ${file.name}")
                    loadDrive()
                }
                .onFailure { e -> onToast("Rehost failed: ${e.message}") }
        }
    }

    fun deleteFolder(folder: FolderItem) {
        scope.launch {
            runCatching { account.drive.deleteFolder(folder.id) }
                .onSuccess {
                    onToast("Deleted folder ${folder.name}")
                    loadDrive()
                }
                .onFailure { e -> onToast("Delete failed: ${e.message}") }
        }
    }

    fun createFolder(name: String) {
        showCreateFolder = false
        scope.launch {
            runCatching { account.drive.createFolder(name.trim(), currentFolderId) }
                .onSuccess {
                    onToast("Created folder ${it.name}")
                    loadDrive()
                }
                .onFailure { e -> onToast("Could not create folder: ${e.message}") }
        }
    }

    fun renameFolder(folder: FolderItem, name: String) {
        renameFolderTarget = null
        scope.launch {
            runCatching { account.drive.updateFolder(folder.id, name.trim(), folder.parentId) }
                .onSuccess {
                    onToast("Renamed to ${it.name}")
                    loadDrive()
                }
                .onFailure { e -> onToast("Rename failed: ${e.message}") }
        }
    }

    fun emptyTrash() {
        confirmEmptyTrash = false
        scope.launch {
            attempt { account.drive.emptyTrash() }
                .onSuccess { n ->
                    onToast("Emptied $n item(s) from Trash")
                    loadDrive("Trash")
                }
                .onFailure { e -> onToast("Empty trash failed: ${e.message}") }
        }
    }

    fun moveFile(file: FileItem, newName: String, destFolderId: String) {
        moveFileTarget = null
        scope.launch {
            runCatching { account.drive.moveFile(file.host, file.id, newName.trim(), destFolderId) }
                .onSuccess {
                    onToast("Updated ${it.name}")
                    loadDrive()
                }
                .onFailure { e -> onToast("Move failed: ${e.message}") }
        }
    }

    fun removeFileEntry(file: FileItem, deleteHostedData: Boolean) {
        deleteFileTarget = null
        scope.launch {
            runCatching { account.drive.removeEntry(file.host, file.id, deleteHostedData = deleteHostedData) }
                .onSuccess {
                    onToast(
                        if (deleteHostedData) {
                            "Deleted hosted data for ${file.name}"
                        } else {
                            "Removed drive entry ${file.name}"
                        },
                    )
                    loadDrive()
                }
                .onFailure { e ->
                    onToast("${if (deleteHostedData) "Delete" else "Remove"} failed: ${e.message}")
                }
        }
    }
}
