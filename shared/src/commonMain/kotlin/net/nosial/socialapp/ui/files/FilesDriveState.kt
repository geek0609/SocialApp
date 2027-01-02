package net.nosial.socialapp.ui.files

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import net.nosial.socialapp.model.FileItem
import net.nosial.socialapp.model.FolderItem
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.model.TransferProgressItem
import net.nosial.socialapp.platform.PickedFilePath
import net.nosial.socialapp.platform.PlatformEnv
import net.nosial.socialapp.ui.common.attempt

@Stable
internal class FilesDriveState(
    val account: SocialAccount,
    val accountDirectory: String,
    private val scope: CoroutineScope,
    private val onPickFilePath: suspend (String) -> PickedFilePath?,
    private val onSaveFileFromPath: suspend (String, String) -> String?,
    private val onToast: (String) -> Unit,
) {
    val cacheDir: String = "$accountDirectory/file-cache"
    val keeperDir: String = "$accountDirectory/kept-files"

    var filter by mutableStateOf("My files")
    var currentFolderId by mutableStateOf("")
    var items by mutableStateOf<List<FileItem>>(emptyList())
    var folders by mutableStateOf<List<FolderItem>>(emptyList())
    var loading by mutableStateOf(false)
    private var driveRequest = 0
    var selectedIds by mutableStateOf<Set<Pair<String, String>>>(emptySet())
    var activeTransfers by mutableStateOf<List<TransferProgressItem>>(emptyList())
    var activeTransferId by mutableStateOf<String?>(null)
    var activeTransferLabel by mutableStateOf<String?>(null)
    var failedUpload by mutableStateOf<Pair<FileItem, PickedFilePath>?>(null)

    var showCreateFolder by mutableStateOf(false)
    var confirmEmptyTrash by mutableStateOf(false)
    var renameFolderTarget by mutableStateOf<FolderItem?>(null)
    var moveFileTarget by mutableStateOf<FileItem?>(null)
    var deleteFileTarget by mutableStateOf<FileItem?>(null)
    var grantsFileTarget by mutableStateOf<FileItem?>(null)
    var showStorageDialog by mutableStateOf(false)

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
            attempt { account.drive.files(includeTrash = targetFilter == "Trash") }
                .onSuccess { if (req == driveRequest) items = it }
                .onFailure { e -> if (req == driveRequest) onToast("Could not load files: ${e.message}") }
            attempt { account.drive.folders() }
                .onSuccess { if (req == driveRequest) folders = it }
            if (req == driveRequest) loading = false
        }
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
                        onToast("Upload interrupted: ${e.message}")
                        if (before != null) {
                            val entry = attempt { account.drive.files(false) }.getOrNull()?.singleOrNull {
                                (it.host to it.id) !in before && it.name == picked.name &&
                                    it.folderId == folder && it.size == picked.size
                            }
                            if (entry != null) {
                                failedUpload?.second?.let { if (it.temporary) PlatformEnv.discardTransferFile(it.path) }
                                failedUpload = entry to picked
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
        val failed = failedUpload ?: return
        if (failed.second.temporary) PlatformEnv.discardTransferFile(failed.second.path)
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
                        failedUpload = null
                        onToast("Resumed upload of ${picked.name}")
                        loadDrive()
                    }
                    .onFailure { e -> onToast("Resume failed: ${e.message}") }
            } finally {
                if (activeTransferId == tid) {
                    activeTransferId = null
                    activeTransferLabel = null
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
