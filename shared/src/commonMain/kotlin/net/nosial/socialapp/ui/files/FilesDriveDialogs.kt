package net.nosial.socialapp.ui.files

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.nosial.socialapp.model.FileGrantItem
import net.nosial.socialapp.model.FileItem
import net.nosial.socialapp.model.FileReconciliationItem
import net.nosial.socialapp.model.LocalCacheInfo
import net.nosial.socialapp.model.StorageUsage
import net.nosial.socialapp.theme.SocialColors
import net.nosial.socialapp.ui.common.TextPromptDialog
import net.nosial.socialapp.ui.common.attempt
import net.nosial.socialapp.ui.common.formatBytes

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FilesDriveDialogs(
    state: FilesDriveState,
    keepDriveCopies: Boolean,
    onKeepDriveCopiesChange: ((Boolean) -> Unit)?,
    onCacheLimitMbChange: ((Int) -> Unit)? = null,
    onToast: (String) -> Unit,
) {
    if (state.showCreateFolder) {
        TextPromptDialog(
            title = "New folder",
            label = "Folder name",
            hint = "Documents",
            minLength = 1,
            confirmLabel = "Create",
            onDismiss = { state.showCreateFolder = false },
            onConfirm = state::createFolder,
        )
    }

    state.renameFolderTarget?.let { folder ->
        TextPromptDialog(
            title = "Rename folder",
            label = "New name",
            hint = folder.name,
            minLength = 1,
            confirmLabel = "Rename",
            onDismiss = { state.renameFolderTarget = null },
            onConfirm = { name -> state.renameFolder(folder, name) },
        )
    }

    if (state.confirmEmptyTrash) {
        AlertDialog(
            onDismissRequest = { state.confirmEmptyTrash = false },
            title = { Text("Empty trash?") },
            text = { Text("Permanently remove all items in Trash? This cannot be undone.") },
            confirmButton = {
                Button(onClick = state::emptyTrash) { Text("Empty trash") }
            },
            dismissButton = { TextButton(onClick = { state.confirmEmptyTrash = false }) { Text("Cancel") } },
        )
    }

    state.moveFileTarget?.let { file ->
        MoveDriveFileDialog(file = file, state = state)
    }

    state.deleteFileTarget?.let { file ->
        DeleteDriveFileDialog(file = file, state = state)
    }

    state.grantsFileTarget?.let { file ->
        FileGrantsDialog(file = file, state = state, onToast = onToast)
    }

    state.previewTarget?.let { file ->
        DrivePreviewDialog(
            file = file,
            content = state.previewContent,
            onDownload = { state.startStreamingDownload(file) },
            onDismiss = state::closePreview,
        )
    }

    if (state.showStorageDialog) {
        StorageAndCacheDialog(
            state = state,
            keepDriveCopies = keepDriveCopies,
            onKeepDriveCopiesChange = onKeepDriveCopiesChange,
            onCacheLimitMbChange = onCacheLimitMbChange,
            onToast = onToast,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MoveDriveFileDialog(file: FileItem, state: FilesDriveState) {
    var newName by remember(file) { mutableStateOf(file.name) }
    var destFolderId by remember(file) { mutableStateOf(file.folderId) }
    AlertDialog(
        onDismissRequest = { state.moveFileTarget = null },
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
                    for (f in state.folders) {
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
                onClick = { state.moveFile(file, newName, destFolderId) },
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = { state.moveFileTarget = null }) { Text("Cancel") } },
    )
}

@Composable
private fun DeleteDriveFileDialog(file: FileItem, state: FilesDriveState) {
    AlertDialog(
        onDismissRequest = { state.deleteFileTarget = null },
        title = { Text("Remove ${file.name}?") },
        text = {
            Text(
                "Choose whether to remove only this drive entry (keeping hosted data for shared references) or " +
                    "permanently delete the hosted file data from ${file.host}.",
                color = SocialColors.TextMuted,
                fontSize = 13.sp,
            )
        },
        confirmButton = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.End) {
                Button(onClick = { state.removeFileEntry(file, deleteHostedData = true) }) {
                    Text("Delete hosted data")
                }
                OutlinedButton(onClick = { state.removeFileEntry(file, deleteHostedData = false) }) {
                    Text("Remove entry only")
                }
            }
        },
        dismissButton = { TextButton(onClick = { state.deleteFileTarget = null }) { Text("Cancel") } },
    )
}

@Composable
private fun FileGrantsDialog(
    file: FileItem,
    state: FilesDriveState,
    onToast: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var grants by remember(file) { mutableStateOf<List<FileGrantItem>>(emptyList()) }
    var peerInput by remember(file) { mutableStateOf("") }
    var grantsLoading by remember(file) { mutableStateOf(true) }
    var grantsError by remember(file) { mutableStateOf(false) }

    suspend fun refreshGrants() {
        grantsLoading = true
        grantsError = false
        attempt { state.account.drive.grants(file.id) }
            .onSuccess { grants = it }
            .onFailure { grantsError = true }
        grantsLoading = false
    }

    LaunchedEffect(file) { refreshGrants() }

    AlertDialog(
        onDismissRequest = { state.grantsFileTarget = null },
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
                                attempt { check(state.account.drive.grantAccess(file.id, listOf(target))) { "Grant was not confirmed." } }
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
                                    attempt { check(state.account.drive.revokeAccess(file.id, listOf(g.grantee))) { "Revocation was not confirmed." } }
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
        confirmButton = { Button(onClick = { state.grantsFileTarget = null }) { Text("Done") } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StorageAndCacheDialog(
    state: FilesDriveState,
    keepDriveCopies: Boolean,
    onKeepDriveCopiesChange: ((Boolean) -> Unit)?,
    onCacheLimitMbChange: ((Int) -> Unit)?,
    onToast: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val account = state.account
    var usages by remember { mutableStateOf<List<StorageUsage>>(emptyList()) }
    var cacheInfo by remember { mutableStateOf<LocalCacheInfo?>(null) }
    var reconciliation by remember { mutableStateOf<FileReconciliationItem?>(null) }
    var copies by remember(account) { mutableStateOf<LocalCacheInfo?>(null) }
    var syncing by remember(account) { mutableStateOf(false) }

    suspend fun refreshCopies() {
        attempt { withContext(Dispatchers.IO) { account.drive.localCacheInfo(state.keeperDir, 0) } }
            .onSuccess { copies = it }
            .onFailure { onToast("Could not measure local copies. ${it.message}") }
    }

    LaunchedEffect(account, keepDriveCopies) {
        refreshCopies()
        if (!keepDriveCopies) return@LaunchedEffect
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
            runCatching { account.drive.localCacheInfo(state.cacheDir, state.cacheLimitBytes) }.getOrNull()
        }
    }

    AlertDialog(
        onDismissRequest = { state.showStorageDialog = false },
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
                HorizontalDivider(color = SocialColors.Divider)
                Text("Local cache budget", fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
                cacheInfo?.let { c ->
                    Text(
                        "${formatBytes(c.bytes)} / ${formatBytes(state.cacheLimitBytes)} across ${c.files} file(s)",
                        color = SocialColors.TextMuted,
                        fontSize = 12.5.sp,
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (mb in listOf(64, 128, 256, 512, 1024)) {
                        FilterChip(
                            selected = state.cacheLimitMb == mb,
                            onClick = {
                                state.updateCacheLimitMb(mb, onCacheLimitMbChange)
                                scope.launch {
                                    cacheInfo = withContext(Dispatchers.IO) {
                                        runCatching {
                                            account.drive.enforceLocalCacheBudget(state.cacheDir, mb.toLong() * 1024L * 1024L)
                                        }.getOrNull()
                                    }
                                    onToast("Cache limit set to ${if (mb >= 1024) "1 GB" else "$mb MB"}")
                                }
                            },
                            label = { Text(if (mb >= 1024) "1 GB" else "$mb MB") },
                        )
                    }
                }
                if ((cacheInfo?.files ?: 0) > 0) {
                    OutlinedButton(onClick = {
                        scope.launch {
                            attempt {
                                withContext(Dispatchers.IO) {
                                    account.drive.clearLocalCache(state.cacheDir)
                                    account.drive.localCacheInfo(state.cacheDir, state.cacheLimitBytes)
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
                        Text(
                            "Sync all Drive files and rehost them on request. Turning this off leaves existing copies on this device.",
                            color = SocialColors.TextMuted,
                            fontSize = 12.sp,
                        )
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
        confirmButton = { Button(onClick = { state.showStorageDialog = false }) { Text("Close") } },
    )
}
