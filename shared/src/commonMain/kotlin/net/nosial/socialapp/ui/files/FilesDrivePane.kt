package net.nosial.socialapp.ui.files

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import kotlinx.coroutines.delay
import net.nosial.socialapp.model.FileItem
import net.nosial.socialapp.model.FolderItem
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.platform.PickedFilePath
import net.nosial.socialapp.platform.PlatformBackHandler
import net.nosial.socialapp.platform.PlatformEnv
import net.nosial.socialapp.theme.SocialColors
import net.nosial.socialapp.ui.common.EmptyView
import net.nosial.socialapp.ui.common.formatBytes

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FilesDrivePane(
    account: SocialAccount,
    accountDirectory: String,
    onBack: (() -> Unit)?,
    onOpenPortable: () -> Unit,
    keepDriveCopies: Boolean = false,
    onKeepDriveCopiesChange: ((Boolean) -> Unit)? = null,
    cacheLimitMb: Int = 256,
    onCacheLimitMbChange: ((Int) -> Unit)? = null,
    onPickFilePath: suspend (String) -> PickedFilePath? = PlatformEnv::pickFilePath,
    onSaveFileFromPath: suspend (String, String) -> String? = PlatformEnv::saveFileFromPath,
    onToast: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val state = remember(account, accountDirectory) {
        FilesDriveState(
            account = account,
            accountDirectory = accountDirectory,
            scope = scope,
            onPickFilePath = onPickFilePath,
            onSaveFileFromPath = onSaveFileFromPath,
            onToast = onToast,
            initialCacheLimitMb = cacheLimitMb,
        )
    }
    LaunchedEffect(cacheLimitMb) { state.cacheLimitMb = cacheLimitMb.coerceIn(32, 4096) }

    LaunchedEffect(account) { state.loadDrive() }

    LaunchedEffect(state.activeTransferId) {
        while (state.activeTransferId != null) {
            state.activeTransfers = runCatching { account.drive.activeTransfers() }.getOrDefault(emptyList())
            delay(250)
        }
        state.activeTransfers = emptyList()
    }

    DisposableEffect(account) {
        onDispose { state.dispose() }
    }

    val childFolders = state.childFolders
    val visibleFiles = state.visibleFiles
    val breadcrumbs = state.breadcrumbs

    PlatformBackHandler(enabled = state.filter == "My files" && state.currentFolderId.isNotBlank()) {
        state.navigateUp()
    }

    Scaffold(
        containerColor = SocialColors.SurfaceBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = SocialColors.BarBg),
                navigationIcon = {
                    if (state.currentFolderId.isNotBlank() && state.filter == "My files") {
                        IconButton(onClick = state::navigateUp) {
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
                        if (state.selectedIds.isNotEmpty()) {
                            "${state.selectedIds.size} selected"
                        } else {
                            breadcrumbs.lastOrNull()?.name ?: "Files"
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                actions = {
                    if (state.selectedIds.isNotEmpty()) {
                        IconButton(onClick = state::trashOrRestoreSelected) {
                            Icon(
                                if (state.filter == "Trash") Icons.Outlined.RestoreFromTrash else Icons.Outlined.Delete,
                                contentDescription = if (state.filter == "Trash") "Restore selected" else "Trash selected",
                            )
                        }
                        IconButton(onClick = { state.selectedIds = emptySet() }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Clear selection")
                        }
                    } else {
                        IconButton(onClick = { state.showCreateFolder = true }) {
                            Icon(Icons.Outlined.CreateNewFolder, contentDescription = "New folder")
                        }
                        IconButton(onClick = { state.showStorageDialog = true }) {
                            Icon(Icons.Outlined.Storage, contentDescription = "Storage & cache")
                        }
                        IconButton(onClick = onOpenPortable) {
                            Icon(Icons.Outlined.Description, contentDescription = "Open Socialbox file")
                        }
                        IconButton(onClick = { state.loadDrive() }) {
                            Icon(Icons.Outlined.Refresh, contentDescription = "Refresh")
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            if (state.filter != "Trash") {
                ExtendedFloatingActionButton(
                    modifier = Modifier.testTag("drive_upload"),
                    onClick = state::startStreamingUpload,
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
                        selected = state.filter == f,
                        onClick = { state.selectFilter(f) },
                        label = { Text(f) },
                    )
                }
                Spacer(Modifier.weight(1f))
                if (state.filter == "Trash" && visibleFiles.isNotEmpty()) {
                    TextButton(onClick = { state.confirmEmptyTrash = true }) {
                        Text("Empty trash", color = SocialColors.Danger)
                    }
                }
            }

            if (state.filter == "My files" && breadcrumbs.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    TextButton(onClick = { state.openFolder("") }) { Text("Root", fontSize = 12.sp) }
                    for (crumb in breadcrumbs) {
                        Text("/", color = SocialColors.TextMuted, modifier = Modifier.align(Alignment.CenterVertically))
                        TextButton(onClick = { state.openFolder(crumb.id) }) {
                            Text(crumb.name, fontSize = 12.sp)
                        }
                    }
                }
            }

            TransferStatusBanners(state)
            DriveQuotaBanner(state)

            if (state.loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())

            if (childFolders.isEmpty() && visibleFiles.isEmpty()) {
                EmptyView(
                    icon = Icons.Outlined.FolderOpen,
                    title = "No files in ${state.filter}",
                    action = {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (state.filter == "My files") {
                                OutlinedButton(onClick = { state.showCreateFolder = true }) {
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
                        DriveFolderRow(folder = folder, state = state)
                    }
                    items(visibleFiles, key = { "${it.host}_${it.id}" }) { file ->
                        DriveFileRow(file = file, state = state)
                    }
                }
            }
        }
    }

    FilesDriveDialogs(
        state = state,
        keepDriveCopies = keepDriveCopies,
        onKeepDriveCopiesChange = onKeepDriveCopiesChange,
        onCacheLimitMbChange = onCacheLimitMbChange,
        onToast = onToast,
    )
}

@Composable
private fun DriveQuotaBanner(state: FilesDriveState) {
    val quota = state.primaryFileQuota ?: return
    if (quota.bytesLimit <= 0L) return
    val ratio = (quota.bytes.toFloat() / quota.bytesLimit.toFloat()).coerceIn(0f, 1f)
    val tint = if (ratio >= 0.90f) SocialColors.Danger else MaterialTheme.colorScheme.primary
    Surface(
        color = SocialColors.CardBg,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
        shape = RoundedCornerShape(10.dp),
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Storage (${quota.scope}): ${formatBytes(quota.bytes)} / ${formatBytes(quota.bytesLimit)}",
                    fontSize = 12.sp,
                    color = if (ratio >= 0.90f) SocialColors.Danger else SocialColors.TextSecondary,
                    modifier = Modifier.weight(1f),
                )
                Text("${(ratio * 100).toInt()}%", fontSize = 11.5.sp, color = SocialColors.TextMuted)
            }
            LinearProgressIndicator(
                progress = { ratio },
                color = tint,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun TransferStatusBanners(state: FilesDriveState) {
    if (state.activeTransferId != null) {
        val live = state.activeTransfers.firstOrNull()
        Surface(
            color = SocialColors.CardBg,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
            shape = RoundedCornerShape(10.dp),
        ) {
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = live?.let {
                            "${if (it.upload) "Uploading" else "Downloading"} ${it.name} (${formatBytes(it.done)} / ${formatBytes(it.total)})"
                        } ?: state.activeTransferLabel.orEmpty(),
                        fontSize = 12.5.sp,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = state::cancelActiveTransfer) {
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

    state.failedUpload?.let { (_, picked) ->
        Surface(
            color = SocialColors.Danger.copy(alpha = 0.12f),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
            shape = RoundedCornerShape(10.dp),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Interrupted upload: ${picked.name}", color = SocialColors.Danger, fontSize = 12.5.sp, modifier = Modifier.weight(1f))
                TextButton(enabled = state.activeTransferId == null, onClick = state::discardFailedUpload) { Text("Discard") }
                TextButton(enabled = state.activeTransferId == null, onClick = state::resumeFailedUpload) { Text("Resume") }
            }
        }
    }

    val activeFailedKey = state.failedUpload?.first?.let { it.host to it.id }
    for (rec in state.pendingRestarts.filter { (it.host to it.id) != activeFailedKey }) {
        Surface(
            color = SocialColors.CardBg,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
            shape = RoundedCornerShape(10.dp),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Pending upload: ${rec.name}", color = SocialColors.TextPrimary, fontSize = 12.5.sp, modifier = Modifier.weight(1f))
                TextButton(enabled = state.activeTransferId == null, onClick = { state.discardPersistedUpload(rec) }) { Text("Discard") }
                TextButton(enabled = state.activeTransferId == null, onClick = { state.resumePersistedUpload(rec) }) { Text("Resume") }
            }
        }
    }
}

@Composable
private fun DriveFolderRow(folder: FolderItem, state: FilesDriveState) {
    var menuOpen by remember { mutableStateOf(false) }
    ListItem(
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { Icon(Icons.Outlined.Folder, null, tint = MaterialTheme.colorScheme.primary) },
        content = { Text(folder.name, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis) },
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
                            state.renameFolderTarget = folder
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Delete folder", color = SocialColors.Danger) },
                        leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = SocialColors.Danger) },
                        onClick = {
                            menuOpen = false
                            state.deleteFolder(folder)
                        },
                    )
                }
            }
        },
        modifier = Modifier.clickable { state.openFolder(folder.id) },
    )
}

@Composable
private fun DriveFileRow(file: FileItem, state: FilesDriveState) {
    val fileKey = file.host to file.id
    val isChecked = fileKey in state.selectedIds
    var menuOpen by remember { mutableStateOf(false) }
    ListItem(
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable { state.openPreview(file) },
        leadingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = isChecked,
                    onCheckedChange = { checked -> state.toggleSelection(fileKey, checked) },
                )
                Icon(Icons.AutoMirrored.Outlined.InsertDriveFile, null)
            }
        },
        content = { Text(file.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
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
                IconButton(onClick = { state.toggleStar(file) }) {
                    Icon(
                        if (file.starred) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        contentDescription = if (file.starred) "Unstar" else "Star",
                        tint = if (file.starred) MaterialTheme.colorScheme.primary else SocialColors.TextMuted,
                    )
                }
                IconButton(onClick = { state.startStreamingDownload(file) }) {
                    Icon(Icons.Outlined.Download, contentDescription = "Download")
                }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Outlined.MoreVert, contentDescription = "File options")
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Preview") },
                            leadingIcon = { Icon(Icons.Outlined.Visibility, null) },
                            onClick = {
                                menuOpen = false
                                state.openPreview(file)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Rename / Move") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Outlined.DriveFileMove, null) },
                            onClick = {
                                menuOpen = false
                                state.moveFileTarget = file
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Access grants") },
                            leadingIcon = { Icon(Icons.Outlined.Share, null) },
                            onClick = {
                                menuOpen = false
                                state.grantsFileTarget = file
                            },
                        )
                        if (!file.trashed) {
                            DropdownMenuItem(
                                text = { Text("Resume upload from original file") },
                                enabled = state.activeTransferId == null,
                                leadingIcon = { Icon(Icons.Outlined.Sync, null) },
                                onClick = {
                                    menuOpen = false
                                    state.resumeFromSource(file)
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Request copy") },
                            leadingIcon = { Icon(Icons.Outlined.Sync, null) },
                            onClick = {
                                menuOpen = false
                                state.requestCopy(file)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Rehost from local file") },
                            leadingIcon = { Icon(Icons.Outlined.Upload, null) },
                            onClick = {
                                menuOpen = false
                                state.rehostFile(file)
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
                                state.toggleTrash(file)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Remove / Delete permanently", color = SocialColors.Danger) },
                            leadingIcon = { Icon(Icons.Outlined.DeleteForever, null, tint = SocialColors.Danger) },
                            onClick = {
                                menuOpen = false
                                state.deleteFileTarget = file
                            },
                        )
                    }
                }
            }
        },
    )
}
