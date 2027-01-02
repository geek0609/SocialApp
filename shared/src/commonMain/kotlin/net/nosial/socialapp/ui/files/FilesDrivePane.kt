package net.nosial.socialapp.ui.files

import net.nosial.socialapp.ui.common.EmptyView
import net.nosial.socialapp.ui.common.TextPromptDialog
import net.nosial.socialapp.ui.common.attempt
import net.nosial.socialapp.ui.common.formatBytes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.nosial.socialapp.model.FileGrantItem
import net.nosial.socialapp.model.FileItem
import net.nosial.socialapp.model.FileReconciliationItem
import net.nosial.socialapp.model.FolderItem
import net.nosial.socialapp.model.LocalCacheInfo
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.model.StorageUsage
import net.nosial.socialapp.model.TransferProgressItem
import net.nosial.socialapp.platform.PickedFilePath
import net.nosial.socialapp.platform.PlatformBackHandler
import net.nosial.socialapp.platform.PlatformEnv
import net.nosial.socialapp.theme.SocialColors

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FilesDrivePane(
    account: SocialAccount,
    accountDirectory: String,
    onBack: (() -> Unit)?,
    onOpenPortable: () -> Unit,
    keepDriveCopies: Boolean = false,
    onKeepDriveCopiesChange: ((Boolean) -> Unit)? = null,
    onPickFilePath: suspend (String) -> PickedFilePath? = PlatformEnv::pickFilePath,
    onSaveFileFromPath: suspend (String, String) -> String? = PlatformEnv::saveFileFromPath,
    onToast: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val cacheDir = remember(accountDirectory) { "$accountDirectory/file-cache" }
    val keeperDir = remember(accountDirectory) { "$accountDirectory/kept-files" }

    var filter by remember { mutableStateOf("My files") }
    var currentFolderId by remember { mutableStateOf("") }
    var items by remember { mutableStateOf<List<FileItem>>(emptyList()) }
    var folders by remember { mutableStateOf<List<FolderItem>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var driveRequest by remember { mutableIntStateOf(0) }
    var selectedIds by remember { mutableStateOf<Set<Pair<String, String>>>(emptySet()) }
    var activeTransfers by remember { mutableStateOf<List<TransferProgressItem>>(emptyList()) }
    var activeTransferId by remember { mutableStateOf<String?>(null) }
    var activeTransferLabel by remember { mutableStateOf<String?>(null) }
    var failedUpload by remember { mutableStateOf<Pair<FileItem, PickedFilePath>?>(null) }

    // Dialog states
    var showCreateFolder by remember { mutableStateOf(false) }
    var confirmEmptyTrash by remember { mutableStateOf(false) }
    var renameFolderTarget by remember { mutableStateOf<FolderItem?>(null) }
    var moveFileTarget by remember { mutableStateOf<FileItem?>(null) }
    var deleteFileTarget by remember { mutableStateOf<FileItem?>(null) }
    var grantsFileTarget by remember { mutableStateOf<FileItem?>(null) }
    var showStorageDialog by remember { mutableStateOf(false) }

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

    LaunchedEffect(account) { loadDrive() }

    LaunchedEffect(activeTransferId) {
        while (activeTransferId != null) {
            activeTransfers = runCatching { account.drive.activeTransfers() }.getOrDefault(emptyList())
            delay(250)
        }
        activeTransfers = emptyList()
    }

    androidx.compose.runtime.DisposableEffect(account) {
        onDispose {
            activeTransferId?.let { account.drive.cancelTransfer(it) }
            failedUpload?.second?.let { if (it.temporary) PlatformEnv.discardTransferFile(it.path) }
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
                attempt { account.drive.downloadToPath(file.host, file.id, tempPath, tid) }
                    .onFailure { onToast("Download failed: ${it.message}") }
                    .getOrNull() ?: return@launch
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

    val childFolders = remember(folders, currentFolderId, filter) {
        if (filter == "My files") folders.filter { it.parentId == currentFolderId } else emptyList()
    }

    val visibleFiles = remember(items, filter, currentFolderId) {
        when (filter) {
            "Starred" -> items.filter { it.starred }
            "Trash" -> items
            else -> items.filter { it.folderId == currentFolderId }
        }
    }

    val breadcrumbs = remember(folders, currentFolderId) {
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
        chain
    }

    PlatformBackHandler(enabled = filter == "My files" && currentFolderId.isNotBlank()) {
        currentFolderId = breadcrumbs.dropLast(1).lastOrNull()?.id.orEmpty()
        selectedIds = emptySet()
    }

    Scaffold(
        containerColor = SocialColors.SurfaceBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = SocialColors.BarBg),
                navigationIcon = {
                    if (currentFolderId.isNotBlank() && filter == "My files") {
                        IconButton(onClick = {
                            currentFolderId = breadcrumbs.dropLast(1).lastOrNull()?.id.orEmpty()
                            selectedIds = emptySet()
                        }) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Up one folder")
                        }
                    } else if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
                title = {
                    Text(
                        if (selectedIds.isNotEmpty()) "${selectedIds.size} selected"
                        else breadcrumbs.lastOrNull()?.name ?: "Files",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                actions = {
                    if (selectedIds.isNotEmpty()) {
                        IconButton(onClick = {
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
                        }) {
                            Icon(
                                if (filter == "Trash") Icons.Outlined.RestoreFromTrash else Icons.Outlined.Delete,
                                contentDescription = if (filter == "Trash") "Restore selected" else "Trash selected",
                            )
                        }
                        IconButton(onClick = { selectedIds = emptySet() }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Clear selection")
                        }
                    } else {
                        IconButton(onClick = { showCreateFolder = true }) {
                            Icon(Icons.Outlined.CreateNewFolder, contentDescription = "New folder")
                        }
                        IconButton(onClick = { showStorageDialog = true }) {
                            Icon(Icons.Outlined.Storage, contentDescription = "Storage & cache")
                        }
                        IconButton(onClick = onOpenPortable) {
                            Icon(Icons.Outlined.Description, contentDescription = "Open Socialbox file")
                        }
                        IconButton(onClick = { loadDrive() }) {
                            Icon(Icons.Outlined.Refresh, contentDescription = "Refresh")
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            if (filter != "Trash") {
                ExtendedFloatingActionButton(
                    modifier = Modifier.testTag("drive_upload"),
                    onClick = ::startStreamingUpload,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    icon = { Icon(Icons.Outlined.Upload, null) },
                    text = { Text("Upload") },
                )
            }
        },
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                for (f in listOf("My files", "Starred", "Trash")) {
                    FilterChip(
                        selected = filter == f,
                        onClick = {
                            filter = f
                            selectedIds = emptySet()
                            if (f != "My files") currentFolderId = ""
                            loadDrive(f)
                        },
                        label = { Text(f) },
                    )
                }
                Spacer(Modifier.weight(1f))
                if (filter == "Trash" && visibleFiles.isNotEmpty()) {
                    TextButton(onClick = { confirmEmptyTrash = true }) {
                        Text("Empty trash", color = SocialColors.Danger)
                    }
                }
            }

            if (filter == "My files" && breadcrumbs.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    TextButton(onClick = { currentFolderId = ""; selectedIds = emptySet() }) { Text("Root", fontSize = 12.sp) }
                    for (crumb in breadcrumbs) {
                        Text("/", color = SocialColors.TextMuted, modifier = Modifier.align(Alignment.CenterVertically))
                        TextButton(onClick = { currentFolderId = crumb.id; selectedIds = emptySet() }) {
                            Text(crumb.name, fontSize = 12.sp)
                        }
                    }
                }
            }

            if (activeTransferId != null) {
                val live = activeTransfers.firstOrNull()
                Surface(
                    color = SocialColors.CardBg,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = live?.let { "${if (it.upload) "Uploading" else "Downloading"} ${it.name} (${formatBytes(it.done)} / ${formatBytes(it.total)})" }
                                    ?: activeTransferLabel.orEmpty(),
                                fontSize = 12.5.sp,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = {
                                activeTransferId?.let { account.drive.cancelTransfer(it) }
                            }) {
                                Text("Cancel", color = SocialColors.Danger)
                            }
                        }
                        if (live != null && live.total > 0L) {
                            LinearProgressIndicator(
                                progress = { (live.done.toFloat() / live.total.toFloat()).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }

            failedUpload?.let { (entry, picked) ->
                val name = picked.name
                Surface(
                    color = SocialColors.Danger.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Interrupted upload: $name", color = SocialColors.Danger, fontSize = 12.5.sp, modifier = Modifier.weight(1f))
                        TextButton(enabled = activeTransferId == null, onClick = {
                            if (picked.temporary) PlatformEnv.discardTransferFile(picked.path)
                            failedUpload = null
                        }) { Text("Discard") }
                        TextButton(enabled = activeTransferId == null, onClick = {
                            scope.launch {
                                val tid = "res-${System.currentTimeMillis()}"
                                activeTransferId = tid
                                activeTransferLabel = "Resuming $name…"
                                try {
                                    attempt { account.drive.resumeUpload(entry.host, entry.id, picked.path, tid) }
                                        .onSuccess {
                                            if (picked.temporary) PlatformEnv.discardTransferFile(picked.path)
                                            failedUpload = null
                                            onToast("Resumed upload of $name")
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
                        }) { Text("Resume") }
                    }
                }
            }

            if (loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())

            if (childFolders.isEmpty() && visibleFiles.isEmpty()) {
                EmptyView(
                    icon = Icons.Outlined.FolderOpen,
                    title = "No files in $filter",
                    action = {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (filter == "My files") {
                                OutlinedButton(onClick = { showCreateFolder = true }) {
                                    Icon(Icons.Outlined.CreateNewFolder, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("New folder")
                                }
                            }
                            OutlinedButton(onClick = onOpenPortable) {
                                Icon(Icons.Outlined.Description, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Open Socialbox file")
                            }
                        }
                    },
                )
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize().testTag("drive_file_list")) {
                    items(childFolders, key = { "folder_${it.id}" }) { folder ->
                        var menuOpen by remember { mutableStateOf(false) }
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            leadingContent = { Icon(Icons.Outlined.Folder, null, tint = MaterialTheme.colorScheme.primary) },
                            headlineContent = { Text(folder.name, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            supportingContent = { Text("Folder", color = SocialColors.TextMuted, fontSize = 12.sp) },
                            trailingContent = {
                                Box {
                                    IconButton(onClick = { menuOpen = true }) {
                                        Icon(Icons.Outlined.MoreVert, contentDescription = "Folder actions")
                                    }
                                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                        DropdownMenuItem(
                                            text = { Text("Rename folder") },
                                            leadingIcon = { Icon(Icons.Outlined.Edit, null) },
                                            onClick = {
                                                menuOpen = false
                                                renameFolderTarget = folder
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Delete folder", color = SocialColors.Danger) },
                                            leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = SocialColors.Danger) },
                                            onClick = {
                                                menuOpen = false
                                                scope.launch {
                                                    runCatching { account.drive.deleteFolder(folder.id) }
                                                        .onSuccess {
                                                            onToast("Deleted folder ${folder.name}")
                                                            loadDrive()
                                                        }
                                                        .onFailure { e -> onToast("Delete failed: ${e.message}") }
                                                }
                                            },
                                        )
                                    }
                                }
                            },
                            modifier = Modifier.clickable {
                                currentFolderId = folder.id
                                selectedIds = emptySet()
                            },
                        )
                    }

                    items(visibleFiles, key = { "${it.host}_${it.id}" }) { file ->
                        val fileKey = file.host to file.id
                        val isChecked = fileKey in selectedIds
                        var menuOpen by remember { mutableStateOf(false) }
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            leadingContent = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(
                                        checked = isChecked,
                                        onCheckedChange = { checked ->
                                            selectedIds = if (checked) selectedIds + fileKey else selectedIds - fileKey
                                        },
                                    )
                                    Icon(Icons.Outlined.InsertDriveFile, null)
                                }
                            },
                            headlineContent = { Text(file.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            supportingContent = {
                                Text(
                                    "${formatBytes(file.size)} · ${file.contentType.ifBlank { "file" }} · ${file.host}",
                                    color = SocialColors.TextMuted,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            trailingContent = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = {
                                        scope.launch {
                                            runCatching { account.drive.setStarred(file.host, file.id, !file.starred) }
                                                .onSuccess { loadDrive() }
                                                .onFailure { e -> onToast("Update failed: ${e.message}") }
                                        }
                                    }) {
                                        Icon(
                                            if (file.starred) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                            contentDescription = if (file.starred) "Unstar" else "Star",
                                            tint = if (file.starred) MaterialTheme.colorScheme.primary else SocialColors.TextMuted,
                                        )
                                    }
                                    IconButton(onClick = { startStreamingDownload(file) }) {
                                        Icon(Icons.Outlined.Download, contentDescription = "Download")
                                    }
                                    Box {
                                        IconButton(onClick = { menuOpen = true }) {
                                            Icon(Icons.Outlined.MoreVert, contentDescription = "File options")
                                        }
                                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                            DropdownMenuItem(
                                                text = { Text("Rename / Move") },
                                                leadingIcon = { Icon(Icons.Outlined.DriveFileMove, null) },
                                                onClick = {
                                                    menuOpen = false
                                                    moveFileTarget = file
                                                },
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Access grants") },
                                                leadingIcon = { Icon(Icons.Outlined.Share, null) },
                                                onClick = {
                                                    menuOpen = false
                                                    grantsFileTarget = file
                                                },
                                            )
                                            if (!file.trashed) {
                                                DropdownMenuItem(
                                                    text = { Text("Resume upload from original file") },
                                                    enabled = activeTransferId == null,
                                                    leadingIcon = { Icon(Icons.Outlined.Sync, null) },
                                                    onClick = {
                                                        menuOpen = false
                                                        resumeFromSource(file)
                                                    },
                                                )
                                            }
                                            DropdownMenuItem(
                                                text = { Text("Request copy") },
                                                leadingIcon = { Icon(Icons.Outlined.Sync, null) },
                                                onClick = {
                                                    menuOpen = false
                                                    scope.launch {
                                                        runCatching { account.drive.requestCopy(file.host, file.id) }
                                                            .onSuccess { onToast("Requested copy of ${file.name}") }
                                                            .onFailure { e -> onToast("Copy request failed: ${e.message}") }
                                                    }
                                                },
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Rehost from local file") },
                                                leadingIcon = { Icon(Icons.Outlined.Upload, null) },
                                                onClick = {
                                                    menuOpen = false
                                                    scope.launch {
                                                        val picked = onPickFilePath("Choose local copy to rehost") ?: return@launch
                                                        attempt {
                                                            try {
                                                                account.drive.rehost(file.host, file.id, picked.path)
                                                            } finally {
                                                                if (picked.temporary) PlatformEnv.discardTransferFile(picked.path)
                                                            }
                                                        }
                                                            .onSuccess { onToast("Rehosted ${file.name}"); loadDrive() }
                                                            .onFailure { e -> onToast("Rehost failed: ${e.message}") }
                                                    }
                                                },
                                            )
                                            DropdownMenuItem(
                                                text = { Text(if (file.trashed) "Restore from Trash" else "Move to Trash") },
                                                leadingIcon = {
                                                    Icon(
                                                        if (file.trashed) Icons.Outlined.RestoreFromTrash else Icons.Outlined.Delete,
                                                        null,
                                                    )
                                                },
                                                onClick = {
                                                    menuOpen = false
                                                    scope.launch {
                                                        runCatching { account.drive.setTrashed(file.host, file.id, !file.trashed) }
                                                            .onSuccess { loadDrive() }
                                                            .onFailure { e -> onToast("Update failed: ${e.message}") }
                                                    }
                                                },
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Remove / Delete permanently", color = SocialColors.Danger) },
                                                leadingIcon = { Icon(Icons.Outlined.DeleteForever, null, tint = SocialColors.Danger) },
                                                onClick = {
                                                    menuOpen = false
                                                    deleteFileTarget = file
                                                },
                                            )
                                        }
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    if (showCreateFolder) {
        TextPromptDialog(
            title = "New folder",
            label = "Folder name",
            hint = "Documents",
            minLength = 1,
            confirmLabel = "Create",
            onDismiss = { showCreateFolder = false },
            onConfirm = { name ->
                showCreateFolder = false
                scope.launch {
                    runCatching { account.drive.createFolder(name.trim(), currentFolderId) }
                        .onSuccess {
                            onToast("Created folder ${it.name}")
                            loadDrive()
                        }
                        .onFailure { e -> onToast("Could not create folder: ${e.message}") }
                }
            },
        )
    }

    renameFolderTarget?.let { folder ->
        TextPromptDialog(
            title = "Rename folder",
            label = "New name",
            hint = folder.name,
            minLength = 1,
            confirmLabel = "Rename",
            onDismiss = { renameFolderTarget = null },
            onConfirm = { name ->
                renameFolderTarget = null
                scope.launch {
                    runCatching { account.drive.updateFolder(folder.id, name.trim(), folder.parentId) }
                        .onSuccess {
                            onToast("Renamed to ${it.name}")
                            loadDrive()
                        }
                        .onFailure { e -> onToast("Rename failed: ${e.message}") }
                }
            },
        )
    }

    if (confirmEmptyTrash) {
        AlertDialog(
            onDismissRequest = { confirmEmptyTrash = false },
            title = { Text("Empty trash?") },
            text = { Text("Permanently remove all items in Trash? This cannot be undone.") },
            confirmButton = {
                Button(onClick = {
                    confirmEmptyTrash = false
                    scope.launch {
                        attempt { account.drive.emptyTrash() }
                            .onSuccess { n ->
                                onToast("Emptied $n item(s) from Trash")
                                loadDrive("Trash")
                            }
                            .onFailure { e -> onToast("Empty trash failed: ${e.message}") }
                    }
                }) { Text("Empty trash") }
            },
            dismissButton = { TextButton(onClick = { confirmEmptyTrash = false }) { Text("Cancel") } },
        )
    }

    moveFileTarget?.let { file ->
        var newName by remember(file) { mutableStateOf(file.name) }
        var destFolderId by remember(file) { mutableStateOf(file.folderId) }
        AlertDialog(
            onDismissRequest = { moveFileTarget = null },
            title = { Text("Rename or move file") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("File name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("move_file_name_field"),
                    )
                    Text("Destination folder:", color = SocialColors.TextMuted, fontSize = 12.5.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = destFolderId.isEmpty(),
                            onClick = { destFolderId = "" },
                            label = { Text("Root") },
                        )
                        for (f in folders) {
                            FilterChip(
                                selected = destFolderId == f.id,
                                onClick = { destFolderId = f.id },
                                label = { Text(f.name) },
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = newName.trim().isNotEmpty(),
                    onClick = {
                        moveFileTarget = null
                        scope.launch {
                            runCatching { account.drive.moveFile(file.host, file.id, newName.trim(), destFolderId) }
                                .onSuccess {
                                    onToast("Updated ${it.name}")
                                    loadDrive()
                                }
                                .onFailure { e -> onToast("Move failed: ${e.message}") }
                        }
                    },
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { moveFileTarget = null }) { Text("Cancel") } },
        )
    }

    // Distinguishes removing drive entry from deleting hosted server data!
    deleteFileTarget?.let { file ->
        AlertDialog(
            onDismissRequest = { deleteFileTarget = null },
            title = { Text("Remove ${file.name}?") },
            text = {
                Text(
                    "Choose whether to remove only this drive entry (keeping hosted data for shared references) or permanently delete the hosted file data from ${file.host}.",
                    color = SocialColors.TextMuted,
                    fontSize = 13.sp,
                )
            },
            confirmButton = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.End) {
                    Button(
                        onClick = {
                            deleteFileTarget = null
                            scope.launch {
                                runCatching { account.drive.removeEntry(file.host, file.id, deleteHostedData = true) }
                                    .onSuccess {
                                        onToast("Deleted hosted data for ${file.name}")
                                        loadDrive()
                                    }
                                    .onFailure { e -> onToast("Delete failed: ${e.message}") }
                            }
                        },
                    ) { Text("Delete hosted data") }
                    OutlinedButton(
                        onClick = {
                            deleteFileTarget = null
                            scope.launch {
                                runCatching { account.drive.removeEntry(file.host, file.id, deleteHostedData = false) }
                                    .onSuccess {
                                        onToast("Removed drive entry ${file.name}")
                                        loadDrive()
                                    }
                                    .onFailure { e -> onToast("Remove failed: ${e.message}") }
                            }
                        },
                    ) { Text("Remove entry only") }
                }
            },
            dismissButton = { TextButton(onClick = { deleteFileTarget = null }) { Text("Cancel") } },
        )
    }

    grantsFileTarget?.let { file ->
        var grants by remember(file) { mutableStateOf<List<FileGrantItem>>(emptyList()) }
        var peerInput by remember(file) { mutableStateOf("") }
        var grantsLoading by remember(file) { mutableStateOf(true) }

        var grantsError by remember(file) { mutableStateOf(false) }
        suspend fun refreshGrants() {
            grantsLoading = true
            grantsError = false
            attempt { account.drive.grants(file.id) }
                .onSuccess { grants = it }
                .onFailure { grantsError = true }
            grantsLoading = false
        }
        LaunchedEffect(file) { refreshGrants() }

        AlertDialog(
            onDismissRequest = { grantsFileTarget = null },
            title = { Text("Access grants · ${file.name}") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = peerInput,
                            onValueChange = { peerInput = it },
                            label = { Text("Peer address") },
                            placeholder = { Text("bob@server") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("grant_peer_field"),
                        )
                        Button(
                            enabled = !grantsLoading && peerInput.contains("@"),
                            onClick = {
                                val target = peerInput.trim()
                                scope.launch {
                                    attempt { check(account.drive.grantAccess(file.id, listOf(target))) { "Grant was not confirmed." } }
                                        .onSuccess {
                                            peerInput = ""
                                            refreshGrants()
                                            onToast("Granted access to $target")
                                        }
                                        .onFailure { e -> onToast("Grant failed: ${e.message}") }
                                }
                            },
                        ) { Text("Grant") }
                    }
                    if (grantsLoading) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    } else if (grantsError) {
                        Text("Could not verify who has access.", color = SocialColors.Danger)
                        TextButton(onClick = { scope.launch { refreshGrants() } }) { Text("Retry") }
                    } else if (grants.isEmpty()) {
                        Text("No peers have access grants.", color = SocialColors.TextMuted, fontSize = 13.sp)
                    } else {
                        for (g in grants) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Text(g.grantee, modifier = Modifier.weight(1f), fontSize = 13.sp)
                                TextButton(onClick = {
                                    scope.launch {
                                        attempt { check(account.drive.revokeAccess(file.id, listOf(g.grantee))) { "Revocation was not confirmed." } }
                                            .onSuccess {
                                                refreshGrants()
                                                onToast("Revoked ${g.grantee}")
                                            }
                                            .onFailure { e -> onToast("Revoke failed: ${e.message}") }
                                    }
                                }) { Text("Revoke", color = SocialColors.Danger) }
                            }
                        }
                    }
                }
            },
            confirmButton = { Button(onClick = { grantsFileTarget = null }) { Text("Done") } },
        )
    }

    if (showStorageDialog) {
        var usages by remember { mutableStateOf<List<StorageUsage>>(emptyList()) }
        var cacheInfo by remember { mutableStateOf<LocalCacheInfo?>(null) }
        var reconciliation by remember { mutableStateOf<FileReconciliationItem?>(null) }
        var copies by remember(account) { mutableStateOf<LocalCacheInfo?>(null) }
        var syncing by remember(account) { mutableStateOf(false) }

        suspend fun refreshCopies() {
            attempt { withContext(Dispatchers.IO) { account.drive.localCacheInfo(keeperDir, 0) } }
                .onSuccess { copies = it }
                .onFailure { onToast("Could not measure local copies. ${it.message}") }
        }

        LaunchedEffect(account, keepDriveCopies) {
            refreshCopies()
            if (!keepDriveCopies) return@LaunchedEffect
            // A missing remote file may leave the keeper incomplete indefinitely.
            repeat(15) {
                delay(2000)
                if (attempt { account.drive.isLocalKeeper() }.getOrNull() ?: return@LaunchedEffect) {
                    refreshCopies()
                    return@LaunchedEffect
                }
            }
            refreshCopies()
        }

        LaunchedEffect(Unit) {
            usages = runCatching { account.security.storageUsage() }.getOrDefault(emptyList())
            cacheInfo = withContext(Dispatchers.IO) {
                runCatching { account.drive.localCacheInfo(cacheDir) }.getOrNull()
            }
        }

        AlertDialog(
            onDismissRequest = { showStorageDialog = false },
            title = { Text("Storage, cache & reconciliation") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (usages.isNotEmpty()) {
                        Text("Server quotas", fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
                        for (u in usages) {
                            Text(
                                "${u.scope}: ${formatBytes(u.bytes)} / ${if (u.bytesLimit > 0) formatBytes(u.bytesLimit) else "unlimited"} (${u.items} items)",
                                fontSize = 12.5.sp,
                                color = SocialColors.TextSecondary,
                            )
                        }
                    }
                    cacheInfo?.takeIf { it.files > 0 }?.let { c ->
                        HorizontalDivider(color = SocialColors.Divider)
                        Text("Local cache", fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
                        Text("${formatBytes(c.bytes)} across ${c.files} file(s)", color = SocialColors.TextMuted, fontSize = 12.5.sp)
                        OutlinedButton(onClick = {
                            scope.launch {
                                attempt {
                                    withContext(Dispatchers.IO) {
                                        account.drive.clearLocalCache(cacheDir)
                                        account.drive.localCacheInfo(cacheDir)
                                    }
                                }.onSuccess {
                                    cacheInfo = it
                                    onToast("Cleared local file cache")
                                }.onFailure { onToast("Could not clear the file cache. ${it.message}") }
                            }
                        }) {
                            Icon(Icons.Outlined.CleaningServices, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Clear local cache")
                        }
                    }
                    HorizontalDivider(color = SocialColors.Divider)
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Keep local copies on this device", fontWeight = FontWeight.Medium, fontSize = 13.5.sp)
                            Text("Sync all Drive files and rehost them on request. Turning this off leaves existing copies on this device.", color = SocialColors.TextMuted, fontSize = 12.sp)
                        }
                        Switch(
                            checked = keepDriveCopies,
                            onCheckedChange = onKeepDriveCopiesChange,
                            enabled = !syncing && onKeepDriveCopiesChange != null,
                        )
                    }
                    copies?.let {
                        Text("${formatBytes(it.bytes)} in ${it.files} encrypted copies", color = SocialColors.TextMuted, fontSize = 12.5.sp)
                    }
                    if (keepDriveCopies) {
                        OutlinedButton(enabled = !syncing, onClick = {
                            scope.launch {
                                syncing = true
                                try {
                                    attempt { account.drive.updateLocalCopies() }
                                        .onSuccess { missing ->
                                            onToast(if (missing == 0) "Local copies are up to date" else "Could not copy $missing files")
                                        }
                                        .onFailure { e -> onToast("Copy update failed: ${e.message}") }
                                    refreshCopies()
                                } finally {
                                    syncing = false
                                }
                            }
                        }) { Text(if (syncing) "Syncing…" else "Sync local copies now") }
                    }
                    HorizontalDivider(color = SocialColors.Divider)
                    OutlinedButton(onClick = {
                        scope.launch {
                            runCatching { account.drive.reconcile() }
                                .onSuccess { rec -> reconciliation = rec }
                                .onFailure { e -> onToast("Reconciliation failed: ${e.message}") }
                        }
                    }) { Text("Reconcile server & drive") }
                    reconciliation?.let { rec ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = SocialColors.SurfaceBg,
                            border = BorderStroke(1.dp, SocialColors.Divider),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Missing on server: ${rec.missingCount}", fontSize = 12.5.sp)
                                Text("Orphaned unnamed files: ${rec.unnamedCount}", fontSize = 12.5.sp)
                                if (rec.unnamedIds.isNotEmpty()) {
                                    TextButton(onClick = {
                                        scope.launch {
                                            runCatching { account.drive.cleanupUnnamed(rec.unnamedIds) }
                                                .onSuccess { n ->
                                                    onToast("Cleaned up $n orphaned file(s)")
                                                    reconciliation = runCatching { account.drive.reconcile() }.getOrNull()
                                                }
                                                .onFailure { e -> onToast("Cleanup failed: ${e.message}") }
                                        }
                                    }) { Text("Clean up orphaned files", color = SocialColors.Danger) }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { Button(onClick = { showStorageDialog = false }) { Text("Close") } },
        )
    }
}
