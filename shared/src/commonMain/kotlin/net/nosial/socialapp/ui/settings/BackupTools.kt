package net.nosial.socialapp.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.nosial.socialapp.PendingExternalFile
import net.nosial.socialapp.model.BackupManifestSummary
import net.nosial.socialapp.model.CheckedBackup
import net.nosial.socialapp.model.HistoryArchiveItem
import net.nosial.socialapp.model.KeyFileInspection
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.model.SocialBackend
import net.nosial.socialapp.platform.PlatformEnv
import net.nosial.socialapp.theme.SocialColors
import net.nosial.socialapp.ui.common.PassphraseField
import net.nosial.socialapp.ui.common.PortableFileInspectorHost
import net.nosial.socialapp.ui.common.TextPromptDialog
import net.nosial.socialapp.ui.common.attempt
import net.nosial.socialapp.ui.common.formatBytes
import net.nosial.socialapp.ui.common.pickFile

@Composable
fun ExternalFileHost(
    pending: PendingExternalFile?,
    account: SocialAccount?,
    backend: SocialBackend,
    onDone: () -> Unit,
    onToast: (String) -> Unit,
) {
    if (pending == null) return
    val lower = pending.name.lowercase()
    if (lower.endsWith(".sbkey")) {
        val scope = rememberCoroutineScope()
        var inspection by remember(pending) { mutableStateOf<KeyFileInspection?>(null) }
        var askPassphrase by remember(pending) { mutableStateOf(false) }
        var checking by remember(pending) { mutableStateOf(false) }
        var error by remember(pending) { mutableStateOf<String?>(null) }

        LaunchedEffect(pending) {
            attempt { withContext(Dispatchers.Default) { backend.inspectKeyFile(pending.bytes, "") } }
                .onSuccess {
                    if (it.locked) {
                        inspection = it
                        askPassphrase = true
                    } else {
                        inspection = it
                    }
                }
                .onFailure {
                    error = it.message ?: "Could not inspect key file."
                    askPassphrase = true
                }
        }

        if (askPassphrase) {
            TextPromptDialog(
                title = "Inspect ${pending.name}",
                message = "This key file is passphrase-protected. Enter its passphrase to inspect its identity, or cancel.",
                label = "Passphrase",
                obscure = true,
                confirmLabel = "Inspect",
                busy = checking,
                error = error,
                onDismiss = {
                    askPassphrase = false
                    if (inspection == null) onDone()
                },
                onConfirm = { pass ->
                    checking = true
                    error = null
                    scope.launch {
                        attempt { withContext(Dispatchers.Default) { backend.inspectKeyFile(pending.bytes, pass) } }
                            .onSuccess {
                                inspection = it
                                askPassphrase = false
                            }
                            .onFailure { error = it.message ?: "Wrong passphrase." }
                        checking = false
                    }
                },
            )
        } else {
            inspection?.let { info ->
                AlertDialog(
                    onDismissRequest = onDone,
                    title = { Text(pending.name) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Key type: ${info.kind}${if (info.locked) " (locked)" else ""}", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            if (info.address.isNotBlank()) Text("Identity: ${info.address}", fontSize = 13.sp)
                            if (info.fingerprint.isNotBlank()) Text("Fingerprint: ${info.fingerprint}", fontSize = 12.sp, color = SocialColors.TextMuted)
                            Text(
                                "To sign in with this key file, choose Sign in on the access screen and pick this .sbkey file.",
                                fontSize = 12.sp,
                                color = SocialColors.TextMuted,
                            )
                        }
                    },
                    confirmButton = { TextButton(onClick = onDone) { Text("Close") } },
                )
            }
        }
    } else if (lower.endsWith(".sbxa") || lower.endsWith(".sbbackup")) {
        BackupFileInspectorDialog(
            pending = pending,
            account = account,
            backend = backend,
            onDone = onDone,
            onToast = onToast,
        )
    } else {
        PortableFileInspectorHost(
            pendingBytes = pending.bytes,
            account = account,
            backend = backend,
            onDone = onDone,
        )
    }
}

private data class BackupInspectionInfo(
    val address: String,
    val hasIdentity: Boolean,
    val missingAttachments: Int,
    val password: String,
)

@Composable
private fun BackupFileInspectorDialog(
    pending: PendingExternalFile,
    account: SocialAccount?,
    backend: SocialBackend,
    onDone: () -> Unit,
    onToast: (String) -> Unit,
) {
    val filePath = pending.path
    if (filePath.isNullOrBlank()) {
        LaunchedEffect(pending) {
            onToast("Open ${pending.name} from Sign in → Restore backup or Backups → Restore history.")
            onDone()
        }
        return
    }
    val scope = rememberCoroutineScope()
    var info by remember(pending) { mutableStateOf<BackupInspectionInfo?>(null) }
    var currentAddress by remember(pending, account) { mutableStateOf<String?>(null) }
    var busy by remember(pending) { mutableStateOf(false) }
    var error by remember(pending) { mutableStateOf<String?>(null) }

    LaunchedEffect(account) {
        currentAddress = if (account != null) {
            withContext(Dispatchers.Default) {
                runCatching { account.profile.summary().address }.getOrNull()
            }
        } else {
            null
        }
    }

    val verified = info
    if (verified == null) {
        TextPromptDialog(
            title = "Open ${pending.name}",
            message = "Enter the backup passphrase to inspect this encrypted Socialbox archive.",
            label = "Backup passphrase",
            minLength = 1,
            obscure = true,
            confirmLabel = "Open",
            busy = busy,
            error = error,
            onDismiss = { if (!busy) onDone() },
            onConfirm = { pass ->
                busy = true
                error = null
                scope.launch {
                    attempt {
                        withContext(Dispatchers.Default) {
                            val checked = backend.openBackupFile(filePath, PlatformEnv.appDataDir(), pass)
                            try {
                                BackupInspectionInfo(
                                    address = checked.address,
                                    hasIdentity = checked.sealedIdentity() != null,
                                    missingAttachments = checked.missingAttachments,
                                    password = pass,
                                )
                            } finally {
                                checked.close()
                            }
                        }
                    }.onSuccess { inspected ->
                        info = inspected
                    }.onFailure { failure ->
                        error = failure.message ?: "Could not open backup."
                    }
                    busy = false
                }
            },
        )
        return
    }

    val targetAccount = account?.takeIf { currentAddress != null && currentAddress == verified.address }
    val archiveKind = if (verified.hasIdentity) {
        "SocialDesktop account archive (.sbxa)"
    } else {
        "SocialApp encrypted backup (.sbbackup)"
    }
    AlertDialog(
        onDismissRequest = { if (!busy) onDone() },
        title = { Text(pending.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text("Type: $archiveKind", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Text("Account: ${verified.address}", fontSize = 13.sp)
                if (verified.missingAttachments > 0) {
                    Text(
                        "${verified.missingAttachments} attachment(s) were unavailable locally and are not included in this archive.",
                        color = SocialColors.Danger,
                        fontSize = 12.sp,
                    )
                }
                error?.let { Text(it, color = SocialColors.Danger, fontSize = 12.sp) }
                Text(
                    when {
                        targetAccount != null ->
                            "Restore history merges records from this archive into your signed-in account and keeps existing records."
                        account == null ->
                            "To sign in and restore this archive, choose Sign in → Restore backup on the access screen."
                        else ->
                            "Switch to ${verified.address} to restore this archive’s history."
                    },
                    fontSize = 12.sp,
                    color = SocialColors.TextMuted,
                )
            }
        },
        confirmButton = {
            if (targetAccount != null) {
                Button(
                    enabled = !busy,
                    onClick = {
                        busy = true
                        error = null
                        scope.launch {
                            attempt {
                                withContext(Dispatchers.Default) {
                                    val checked = backend.openBackupFile(filePath, PlatformEnv.appDataDir(), verified.password)
                                    try {
                                        checked.mergeInto(targetAccount, verified.password)
                                    } finally {
                                        checked.close()
                                    }
                                }
                            }.onSuccess { restored ->
                                onToast("Restored $restored new records")
                                onDone()
                            }.onFailure { failure ->
                                error = failure.message ?: "Could not restore backup."
                            }
                            busy = false
                        }
                    },
                ) { Text("Restore history") }
            } else {
                TextButton(enabled = !busy, onClick = onDone) { Text("Close") }
            }
        },
        dismissButton = if (targetAccount != null) {
            { TextButton(enabled = !busy, onClick = onDone) { Text("Close") } }
        } else {
            null
        },
    )
}

internal suspend fun <T> withSelectedBackup(
    backend: SocialBackend,
    password: String,
    use: suspend (CheckedBackup) -> T,
): T? {
    val picked = PlatformEnv.pickFilePath("Choose a .sbbackup or .sbxa file") ?: return null
    var checked: CheckedBackup? = null
    try {
        val backup = withContext(Dispatchers.Default) {
            backend.openBackupFile(picked.path, PlatformEnv.appDataDir(), password).also { checked = it }
        }
        return use(backup)
    } finally {
        checked?.close()
        if (picked.temporary) PlatformEnv.discardTransferFile(picked.path)
    }
}

private suspend fun saveBackup(account: SocialAccount, password: String): BackupManifestSummary? {
    return saveArchive("sbbackup") { account.backups.writeBackupFile(it, password) }
}

private suspend fun saveArchive(
    extension: String,
    write: suspend (String) -> BackupManifestSummary,
): BackupManifestSummary? {
    val path = PlatformEnv.tempTransferFile("backup-", ".$extension")
    try {
        val summary = write(path)
        val saved = PlatformEnv.saveFileFromPath("SocialApp.$extension", path) ?: return null
        return summary.copy(directory = saved)
    } finally {
        PlatformEnv.discardTransferFile(path)
    }
}

@Composable
fun BackupAndArchivesDialog(
    account: SocialAccount,
    backend: SocialBackend,
    onDismiss: () -> Unit,
    onToast: (String) -> Unit,
    onSaveBackup: suspend (SocialAccount, String) -> BackupManifestSummary? = ::saveBackup,
) {
    val scope = rememberCoroutineScope()
    var exporting by remember { mutableStateOf(false) }
    var restoring by remember { mutableStateOf(false) }
    var desktopKey by remember(account) { mutableStateOf<ByteArray?>(null) }
    var keyPassword by remember(account) { mutableStateOf<String?>(null) }
    var archives by remember { mutableStateOf<List<HistoryArchiveItem>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var summary by remember { mutableStateOf<BackupManifestSummary?>(null) }
    var keyInfo by remember { mutableStateOf<KeyFileInspection?>(null) }

    var exportDir by remember { mutableStateOf("${PlatformEnv.appDataDir()}/backups") }
    var importArchiveName by remember { mutableStateOf("") }
    var importDir by remember { mutableStateOf("${PlatformEnv.appDataDir()}/backups") }
    val passphrase = remember { TextFieldState() }

    fun reload() {
        busy = true
        error = null
        scope.launch {
            attempt { account.backups.listHistoryArchives() }
                .onSuccess { archives = it }
                .onFailure { error = it.message ?: "Could not list archives." }
            busy = false
        }
    }

    LaunchedEffect(account) { reload() }

    fun clearExport() {
        desktopKey?.fill(0)
        desktopKey = null
        keyPassword = null
        exporting = false
        restoring = false
        error = null
    }

    val identity = desktopKey
    if (identity != null && keyPassword == null) {
        TextPromptDialog(
            title = "Unlock account key",
            message = "Enter the passphrase for your .sbkey file. The archive will have a separate passphrase.",
            label = "Key passphrase",
            obscure = true,
            busy = busy,
            minLength = 1,
            confirmLabel = "Continue",
            error = error,
            onDismiss = ::clearExport,
            onConfirm = { pass ->
                busy = true
                scope.launch {
                    attempt {
                        val info = withContext(Dispatchers.Default) { backend.inspectKeyFile(identity, pass) }
                        check(info.kind == "account" && info.address == account.profile.summary().address) {
                            "Choose this account’s .sbkey file."
                        }
                        error = null
                        keyPassword = pass
                    }.onFailure { error = it.message }
                    busy = false
                }
            },
        )
        return
    }

    if (exporting || restoring) {
        TextPromptDialog(
            title = if (exporting) "Protect backup" else "Restore history",
            label = "Backup passphrase",
            message = when {
                identity != null ->
                    "This SocialDesktop archive includes your private account key and history. Choose at least 12 characters. Maximum size 32 MB."
                exporting -> "Use at least 12 characters. Anyone with the backup and passphrase can use this session."
                else -> "Choose a .sbbackup or .sbxa file for this account. Existing records will be kept."
            },
            confirmFieldLabel = if (exporting) "Confirm passphrase" else null,
            minLength = if (exporting) 12 else 1,
            confirmLabel = if (exporting) "Save backup" else "Choose backup",
            obscure = true,
            busy = busy,
            error = error,
            onDismiss = ::clearExport,
            onConfirm = { pass ->
                busy = true
                error = null
                scope.launch {
                    attempt {
                        if (exporting) {
                            summary = null
                            val saved = if (identity == null) {
                                onSaveBackup(account, pass)
                            } else {
                                saveArchive("sbxa") { account.backups.writeDesktopBackup(it, identity, keyPassword.orEmpty(), pass) }
                            }
                            if (saved == null) return@attempt
                            summary = saved
                            onToast("Backup saved")
                            clearExport()
                        } else {
                            val count = withSelectedBackup(backend, pass) { it.mergeInto(account, pass) } ?: return@attempt
                            onToast("Restored $count new records")
                            restoring = false
                            archives = account.backups.listHistoryArchives()
                        }
                    }.onFailure { error = it.message ?: "Could not complete backup." }
                    busy = false
                }
            },
        )
        return
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("History archives & backups") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 500.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                error?.let { Text(it, color = SocialColors.Danger, fontSize = 13.sp) }

                Text("Save your session, local history and embedded files in an encrypted .sbbackup file.", fontSize = 13.sp)
                Button(enabled = !busy, onClick = {
                    error = null
                    exporting = true
                }) { Text("Export full backup") }
                OutlinedButton(enabled = !busy, onClick = {
                    busy = true
                    error = null
                    scope.launch {
                        attempt {
                            val key = PlatformEnv.pickFile("Choose your account .sbkey file") ?: return@attempt
                            val info = withContext(Dispatchers.Default) { backend.inspectKeyFile(key.bytes, "") }
                            check(info.locked || (info.kind == "account" && info.address == account.profile.summary().address)) {
                                "Choose this account’s .sbkey file."
                            }
                            keyPassword = if (info.locked) null else ""
                            desktopKey = key.bytes
                            exporting = true
                        }.onFailure { error = it.message }
                        busy = false
                    }
                }) { Text("Export for SocialDesktop") }
                OutlinedButton(enabled = !busy, onClick = {
                    error = null
                    restoring = true
                }) { Text("Restore history") }
                summary?.let { s ->
                    Card(colors = CardDefaults.cardColors(containerColor = SocialColors.CardBg)) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Backup inventory", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text("Saved as ${s.directory}", fontSize = 12.sp)
                            Text(if (s.sessionExported) "Session included" else "Account key included", fontSize = 12.sp)
                            Text("Archives (${s.archives.size}): ${s.archives.joinToString()}", fontSize = 12.sp)
                            Text("Size: ${formatBytes(s.totalBytes)}", fontSize = 12.sp)
                            if (s.missingAttachments > 0) {
                                Text(
                                    "Missing attachments: ${s.missingAttachments} (unavailable locally)",
                                    color = SocialColors.Danger,
                                    fontSize = 12.sp,
                                )
                            }
                            Text(s.note, color = SocialColors.TextMuted, fontSize = 11.sp)
                        }
                    }
                }
                HorizontalDivider(color = SocialColors.Divider)
                Text("Local .sba history archives (${archives.size})", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                for (a in archives) {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = SocialColors.CardBg),
                        content = { Text(a.name, fontSize = 13.sp) },
                        supportingContent = {
                            Text("${a.fileName} · ${formatBytes(a.bytes)} · ${a.parts} part(s)", color = SocialColors.TextMuted, fontSize = 12.sp)
                        },
                        trailingContent = {
                            TextButton(enabled = !busy && passphrase.text.length >= 12 && exportDir.isNotBlank(), onClick = {
                                scope.launch {
                                    busy = true
                                    error = null
                                    attempt {
                                        account.backups.exportHistoryArchive(a.name, exportDir.trim(), passphrase.text.toString(), false)
                                    }.onSuccess { fname ->
                                        onToast("Exported $fname to $exportDir")
                                    }.onFailure { error = it.message }
                                    busy = false
                                }
                            }) { Text("Export") }
                        },
                    )
                }

                HorizontalDivider(color = SocialColors.Divider)
                OutlinedTextField(
                    value = exportDir,
                    onValueChange = { exportDir = it },
                    label = { Text("Archive export directory") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                PassphraseField(passphrase, "Archive or file passphrase", enabled = !busy)
                Text("Archive exports require at least 12 characters and an unused destination.", fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(enabled = !busy, onClick = {
                        scope.launch {
                            val picked = pickFile("Inspect .sbkey file") { error = it } ?: return@launch
                            busy = true
                            val pass = passphrase.text.toString()
                            attempt { withContext(Dispatchers.Default) { backend.inspectKeyFile(picked.bytes, pass) } }
                                .onSuccess { keyInfo = it }
                                .onFailure { error = it.message }
                            busy = false
                        }
                    }) { Text("Inspect .sbkey") }
                    OutlinedButton(enabled = !busy, onClick = {
                        scope.launch {
                            val picked = pickFile("Import .sbmail file") { error = it } ?: return@launch
                            busy = true
                            error = null
                            attempt { account.backups.importMailFile(picked.bytes, passphrase.text.toString()) }
                                .onSuccess { onToast("Saved mail to local history") }
                                .onFailure { error = it.message }
                            busy = false
                        }
                    }) { Text("Import .sbmail") }
                }

                keyInfo?.let { k ->
                    Card(colors = CardDefaults.cardColors(containerColor = SocialColors.CardBg)) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Key file inspection", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text("Type: ${k.kind}${if (k.locked) " (passphrase-protected)" else ""}", fontSize = 12.sp)
                            if (k.address.isNotBlank()) Text("Identity: ${k.address}", fontSize = 12.sp)
                            if (k.fingerprint.isNotBlank()) Text("Fingerprint: ${k.fingerprint}", fontSize = 11.sp, color = SocialColors.TextMuted)
                        }
                    }
                }

                HorizontalDivider(color = SocialColors.Divider)
                Text("Import .sba history archive", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                OutlinedTextField(
                    value = importArchiveName,
                    onValueChange = { importArchiveName = it },
                    label = { Text("Archive name (e.g. inbox or direct)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = importDir,
                    onValueChange = { importDir = it },
                    label = { Text("Source directory") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedButton(
                    enabled = !busy && importArchiveName.trim().isNotEmpty() && importDir.trim().isNotEmpty(),
                    onClick = {
                        scope.launch {
                            busy = true
                            error = null
                            attempt {
                                account.backups.importHistoryArchive(importArchiveName.trim(), importDir.trim(), passphrase.text.toString())
                            }.onSuccess { count ->
                                onToast("Imported $count new record(s)")
                                reload()
                            }.onFailure { error = it.message }
                            busy = false
                        }
                    },
                ) { Text("Import archive") }
            }
        },
        confirmButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Close") } },
    )
}
