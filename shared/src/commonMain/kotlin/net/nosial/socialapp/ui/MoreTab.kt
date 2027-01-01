package net.nosial.socialapp.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import net.nosial.socialapp.model.AccountProfile
import net.nosial.socialapp.model.AccountTransitionResult
import net.nosial.socialapp.model.BotSummary
import net.nosial.socialapp.model.CreatedBot
import net.nosial.socialapp.model.FileItem
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.model.SocialBackend
import net.nosial.socialapp.platform.AccountPrefs
import net.nosial.socialapp.platform.DeviceSession
import net.nosial.socialapp.platform.KeepResult
import net.nosial.socialapp.platform.MIN_PASSPHRASE
import net.nosial.socialapp.platform.PlatformBackHandler
import net.nosial.socialapp.platform.PlatformEnv
import net.nosial.socialapp.platform.TrafficLedger
import net.nosial.socialapp.platform.keep
import net.nosial.socialapp.theme.LocalAppUiSettings
import net.nosial.socialapp.theme.SocialColors

private enum class MoreSection { Files, Bots, Settings, Admin }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoreTab(
    account: SocialAccount,
    session: DeviceSession,
    backend: SocialBackend,
    wide: Boolean,
    profile: AccountProfile?,
    activeSlotId: String? = null,
    trafficLedger: TrafficLedger? = null,
    accountPrefs: AccountPrefs = AccountPrefs(),
    onPrefsChange: ((AccountPrefs) -> Unit)? = null,
    idleTimeoutMinutes: Int = 0,
    onIdleTimeoutChange: ((Int) -> Unit)? = null,
    onLock: (() -> Unit)? = null,
    onForgetDevice: (() -> Unit)? = null,
    onRefreshProfile: () -> Unit,
    onOpenAccountSheet: () -> Unit,
    onAccountTransitioned: ((AccountTransitionResult) -> Unit)? = null,
    onSignOut: () -> Unit,
    onToast: (String) -> Unit,
    onSaveFile: suspend (suggestedName: String, bytes: ByteArray) -> String? = PlatformEnv::saveFile,
) {
    val scope = rememberCoroutineScope()
    val accent = LocalAppUiSettings.current.accent

    var activeSection by remember { mutableStateOf<MoreSection?>(null) }
    var inspectBytes by remember { mutableStateOf<ByteArray?>(null) }
    var showBackupDialog by remember { mutableStateOf(false) }
    var showReportLinkDialog by remember { mutableStateOf(false) }
    var adminAvailable by remember(account) { mutableStateOf(false) }

    LaunchedEffect(account) {
        adminAvailable = runCatching { account.adminIsAvailable() }.getOrDefault(false)
    }

    PlatformBackHandler(enabled = !wide && activeSection != null) {
        activeSection = null
    }

    val selected = activeSection ?: if (wide) MoreSection.Settings else null
    val addr = profile?.address?.takeIf { it.isNotBlank() } ?: "Signed in"
    val dom = profile?.domain.orEmpty()

    fun openPortablePicker() {
        scope.launch {
            val picked = pickFile("Open Socialbox file (.sbmail, .sbchat, .sbpost)", onToast)
            if (picked != null) inspectBytes = picked.bytes
        }
    }

    val menuPane: @Composable () -> Unit = {
        Scaffold(
            containerColor = SocialColors.SurfaceBg,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = SocialColors.BarBg),
                    title = { Text("More") },
                )
            },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState()),
            ) {
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Avatar(addr, isSelf = true) },
                    headlineContent = { Text(addr, fontWeight = FontWeight.SemiBold) },
                    supportingContent = { Text(dom.ifBlank { "Connected" }, color = SocialColors.TextMuted) },
                    trailingContent = { Icon(Icons.Outlined.KeyboardArrowDown, null) },
                    modifier = Modifier.clickable(onClick = onOpenAccountSheet),
                )
                HorizontalDivider(color = SocialColors.Divider)

                @Composable
                fun menuRow(
                    section: MoreSection,
                    icon: ImageVector,
                    title: String,
                    subtitle: String,
                    onClick: () -> Unit,
                ) {
                    val isSelected = selected == section
                    ListItem(
                        colors = ListItemDefaults.colors(
                            containerColor = if (isSelected) lerp(SocialColors.SurfaceBg, accent, 0.2f) else Color.Transparent,
                        ),
                        leadingContent = { Icon(icon, null) },
                        headlineContent = { Text(title) },
                        supportingContent = { Text(subtitle, color = SocialColors.TextMuted) },
                        modifier = Modifier.clickable(onClick = onClick),
                    )
                }

                menuRow(
                    section = MoreSection.Files,
                    icon = Icons.Outlined.Folder,
                    title = "Files",
                    subtitle = "Upload, download and open Socialbox files",
                ) { activeSection = MoreSection.Files }

                menuRow(
                    section = MoreSection.Bots,
                    icon = Icons.Outlined.SmartToy,
                    title = "Bots",
                    subtitle = "Manage your account bots",
                ) { activeSection = MoreSection.Bots }

                menuRow(
                    section = MoreSection.Settings,
                    icon = Icons.Outlined.Settings,
                    title = "Settings & connection",
                    subtitle = "Data usage, session backup and account options",
                ) {
                    onRefreshProfile()
                    activeSection = MoreSection.Settings
                }

                if (adminAvailable) {
                    menuRow(
                        section = MoreSection.Admin,
                        icon = Icons.Outlined.AdminPanelSettings,
                        title = "Server administration",
                        subtitle = "Accounts, reports, blocks, spaces and audit log",
                    ) { activeSection = MoreSection.Admin }
                }

                HorizontalDivider(color = SocialColors.Divider)
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Icon(Icons.Outlined.Backup, null) },
                    headlineContent = { Text("History archives & backups") },
                    supportingContent = { Text("Export or import .sba archives and inspect .sbkey files", color = SocialColors.TextMuted) },
                    modifier = Modifier.clickable { showBackupDialog = true },
                )
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Icon(Icons.Outlined.Description, null) },
                    headlineContent = { Text("Open Socialbox file") },
                    supportingContent = { Text("Inspect and verify .sbmail, .sbchat or .sbpost", color = SocialColors.TextMuted) },
                    modifier = Modifier.clickable { openPortablePicker() },
                )
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Icon(Icons.Outlined.Flag, null) },
                    headlineContent = { Text("Report a link or server") },
                    supportingContent = { Text("Send abuse evidence to server administrators", color = SocialColors.TextMuted) },
                    modifier = Modifier.clickable { showReportLinkDialog = true },
                )
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Icon(Icons.Outlined.Logout, null, tint = SocialColors.Danger) },
                    headlineContent = { Text("Sign out", color = SocialColors.Danger) },
                    modifier = Modifier.clickable(onClick = onSignOut),
                )
            }
        }
    }

    val detailPane: @Composable (MoreSection) -> Unit = { section ->
        val onBack: (() -> Unit)? = if (wide) null else ({ activeSection = null })
        when (section) {
            MoreSection.Files -> FilesDrivePane(
                account = account,
                accountDirectory = session.directoryPath(),
                keepDriveCopies = accountPrefs.keepDriveCopies,
                onKeepDriveCopiesChange = { on -> onPrefsChange?.invoke(accountPrefs.copy(keepDriveCopies = on)) },
                onBack = onBack,
                onOpenPortable = ::openPortablePicker,
                onToast = onToast,
            )
            MoreSection.Bots -> BotsPane(
                account = account,
                onBack = onBack,
                onSaveFile = onSaveFile,
                onToast = onToast,
            )
            MoreSection.Settings -> SettingsPane(
                account = account,
                session = session,
                profile = profile,
                activeSlotId = activeSlotId,
                trafficLedger = trafficLedger,
                accountPrefs = accountPrefs,
                onPrefsChange = onPrefsChange,
                idleTimeoutMinutes = idleTimeoutMinutes,
                onIdleTimeoutChange = onIdleTimeoutChange,
                onLock = onLock,
                onForgetDevice = onForgetDevice,
                onRefreshProfile = onRefreshProfile,
                onAccountTransitioned = onAccountTransitioned,
                onSignOut = onSignOut,
                onBack = onBack,
                onSaveFile = onSaveFile,
                onToast = onToast,
            )
            MoreSection.Admin -> AdminConsolePane(
                account = account,
                onBack = onBack,
                onToast = onToast,
            )
        }
    }

    ResizableSplitPane(
        wide = wide,
        showDetail = selected != null,
        master = menuPane,
        detail = { detailPane(selected ?: MoreSection.Settings) },
    )

    if (showBackupDialog) {
        BackupAndArchivesDialog(
            account = account,
            backend = backend,
            onDismiss = { showBackupDialog = false },
            onToast = onToast,
        )
    }

    if (showReportLinkDialog) {
        var target by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showReportLinkDialog = false },
            title = { Text("Report link or server") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = target,
                        onValueChange = { target = it },
                        label = { Text("Socialbox link or server domain") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text("Reports go to ${dom.ifBlank { "your home server" }} administrators.", color = SocialColors.TextMuted, fontSize = 12.sp)
                }
            },
            confirmButton = {
                Button(enabled = target.trim().isNotEmpty(), onClick = {
                    val value = target.trim()
                    showReportLinkDialog = false
                    scope.launch {
                        attempt {
                            if (value.contains("://") || value.contains("@")) {
                                account.reportLink(value, "spam", "")
                            } else {
                                account.reportHost(value, "spam", "")
                            }
                        }.onSuccess { onToast("Report submitted") }
                            .onFailure { onToast("Report failed: ${it.message}") }
                    }
                }) { Text("Submit") }
            },
            dismissButton = { TextButton(onClick = { showReportLinkDialog = false }) { Text("Cancel") } },
        )
    }

    PortableFileInspectorHost(
        pendingBytes = inspectBytes,
        account = account,
        backend = backend,
        onDone = { inspectBytes = null },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilesPane(
    account: SocialAccount,
    onBack: (() -> Unit)?,
    onOpenPortable: () -> Unit,
    onToast: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var filter by remember { mutableStateOf("My files") }
    var items by remember { mutableStateOf<List<FileItem>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }

    fun loadFiles(targetFilter: String = filter) {
        scope.launch {
            loading = true
            runCatching { account.files(includeTrash = targetFilter == "Trash") }
                .onSuccess {
                    items = it
                    loading = false
                }
                .onFailure { loading = false }
        }
    }

    LaunchedEffect(account) { loadFiles() }

    val visible = remember(items, filter) {
        if (filter == "Starred") items.filter { it.starred } else items
    }

    Scaffold(
        containerColor = SocialColors.SurfaceBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = SocialColors.BarBg),
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
                title = { Text("Files") },
                actions = {
                    IconButton(onClick = onOpenPortable) {
                        Icon(Icons.Outlined.Description, contentDescription = "Open Socialbox file")
                    }
                    IconButton(onClick = { loadFiles() }) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Refresh")
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    scope.launch {
                        val picked = pickFile("Upload file", onToast) ?: return@launch
                        loading = true
                        runCatching { account.uploadFile(picked.name, picked.bytes) }
                            .onSuccess {
                                onToast("Uploaded ${picked.name}")
                                loadFiles()
                            }
                            .onFailure { e ->
                                loading = false
                                onToast("Upload failed: ${e.message}")
                            }
                    }
                },
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                icon = { Icon(Icons.Outlined.Upload, null) },
                text = { Text("Upload") },
            )
        },
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (f in listOf("My files", "Starred", "Trash")) {
                    FilterChip(
                        selected = filter == f,
                        onClick = {
                            filter = f
                            loadFiles(f)
                        },
                        label = { Text(f) },
                    )
                }
            }
            if (loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            if (visible.isEmpty()) {
                EmptyView(
                    icon = Icons.Outlined.FolderOpen,
                    title = "No files in $filter",
                    action = {
                        OutlinedButton(onClick = onOpenPortable) {
                            Icon(Icons.Outlined.Description, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Open Socialbox file")
                        }
                    },
                )
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(visible, key = { "${it.host}_${it.id}" }) { f ->
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            leadingContent = {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFF262626)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Outlined.InsertDriveFile, null)
                                }
                            },
                            headlineContent = { Text(f.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            supportingContent = { Text("${formatBytes(f.size)} · ${f.contentType}", color = SocialColors.TextMuted) },
                            trailingContent = {
                                Row {
                                    if (!f.trashed) {
                                        IconButton(
                                            onClick = {
                                                scope.launch {
                                                    runCatching { account.setFileStarred(f.host, f.id, !f.starred) }
                                                        .onSuccess { loadFiles() }
                                                        .onFailure { e -> onToast("Could not update star: ${e.message}") }
                                                }
                                            },
                                        ) {
                                            Icon(
                                                imageVector = if (f.starred) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                                contentDescription = if (f.starred) "Unstar" else "Star",
                                                tint = if (f.starred) MaterialTheme.colorScheme.primary else SocialColors.TextMuted,
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            scope.launch {
                                                runCatching { account.downloadFile(f.host, f.id) }
                                                    .onSuccess { bytes ->
                                                        val saved = saveFile(f.name, bytes, onToast)
                                                        if (saved != null) onToast("Saved ${f.name} to $saved")
                                                    }
                                                    .onFailure { e -> onToast("Download failed: ${e.message}") }
                                            }
                                        },
                                    ) {
                                        Icon(Icons.Outlined.Download, contentDescription = "Download")
                                    }
                                    IconButton(
                                        onClick = {
                                            scope.launch {
                                                runCatching { account.setFileTrashed(f.host, f.id, !f.trashed) }
                                                    .onSuccess {
                                                        loadFiles()
                                                        onToast(if (f.trashed) "Restored ${f.name}" else "Moved to Trash")
                                                    }
                                                    .onFailure { e -> onToast("Action failed: ${e.message}") }
                                            }
                                        },
                                    ) {
                                        Icon(
                                            imageVector = if (f.trashed) Icons.Outlined.RestoreFromTrash else Icons.Outlined.Delete,
                                            contentDescription = if (f.trashed) "Restore" else "Trash",
                                            tint = if (f.trashed) SocialColors.Verified else SocialColors.TextMuted,
                                        )
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BotsPane(
    account: SocialAccount,
    onBack: (() -> Unit)?,
    onSaveFile: suspend (suggestedName: String, bytes: ByteArray) -> String?,
    onToast: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var bots by remember { mutableStateOf<List<BotSummary>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var showCreate by remember { mutableStateOf(false) }
    var manageBotAddress by remember { mutableStateOf<String?>(null) }
    var createdBot by remember { mutableStateOf<CreatedBot?>(null) }
    var savedBotKeyPath by remember { mutableStateOf<String?>(null) }
    var saveBotKeyError by remember { mutableStateOf<String?>(null) }
    var savingBotKey by remember { mutableStateOf(false) }

    fun loadBots() {
        scope.launch {
            loading = true
            runCatching { account.bots() }
                .onSuccess {
                    bots = it
                    loading = false
                }
                .onFailure { loading = false }
        }
    }

    LaunchedEffect(account) { loadBots() }

    Scaffold(
        containerColor = SocialColors.SurfaceBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = SocialColors.BarBg),
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
                title = { Text("Bots") },
                actions = {
                    IconButton(onClick = { loadBots() }) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Refresh")
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showCreate = true },
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                icon = { Icon(Icons.Outlined.Add, null) },
                text = { Text("New bot") },
                modifier = Modifier.testTag("new_bot_fab"),
            )
        },
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            if (loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            if (bots.isEmpty()) {
                EmptyView(
                    icon = Icons.Outlined.SmartToy,
                    title = "No bots yet",
                    subtitle = "Create a bot on your Socialbox server.",
                )
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(bots, key = { it.address }) { b ->
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            leadingContent = { Avatar(b.address) },
                            headlineContent = { Text(b.address) },
                            supportingContent = {
                                Text(
                                    "${b.commands} commands · Created ${PlatformEnv.formatTimestamp(b.created)}",
                                    color = SocialColors.TextMuted,
                                )
                            },
                            trailingContent = {
                                IconButton(
                                    onClick = {
                                        scope.launch {
                                            runCatching { account.deleteBot(b.address) }
                                                .onSuccess {
                                                    onToast("Deleted ${b.address}")
                                                    loadBots()
                                                }
                                                .onFailure { e -> onToast("Delete failed: ${e.message}") }
                                        }
                                    },
                                ) {
                                    Icon(Icons.Outlined.Delete, contentDescription = "Delete bot", tint = SocialColors.Danger)
                                }
                            },
                            modifier = Modifier.clickable { manageBotAddress = b.address },
                        )
                    }
                }
            }
        }
    }

    manageBotAddress?.let { botAddr ->
        BotManagementDialog(
            account = account,
            botAddress = botAddr,
            onSaveFile = onSaveFile,
            onDismiss = {
                manageBotAddress = null
                loadBots()
            },
            onToast = onToast,
        )
    }

    if (showCreate) {
        var user by remember { mutableStateOf("") }
        var name by remember { mutableStateOf("") }
        val passphrase = remember { TextFieldState() }
        val confirmation = remember { TextFieldState() }
        var creating by remember { mutableStateOf(false) }
        var createError by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { if (!creating) showCreate = false },
            title = { Text("New bot") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = user,
                        enabled = !creating,
                        onValueChange = { user = it },
                        label = { Text("Bot username") },
                        placeholder = { Text("backup-bot") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("bot_username_field"),
                    )
                    OutlinedTextField(
                        value = name,
                        enabled = !creating,
                        onValueChange = { name = it },
                        label = { Text("Display name (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    NewPassphraseFields(
                        state = passphrase,
                        confirmation = confirmation,
                        label = "Key passphrase (optional)",
                        enabled = !creating,
                    )
                    if (createError != null) {
                        Text(createError!!, color = SocialColors.Danger, fontSize = 13.sp)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !creating && user.trim().isNotEmpty() && confirmation.matches(passphrase),
                    onClick = {
                        val u = user.trim()
                        val n = name.trim()
                        val p = passphrase.text.toString()
                        creating = true
                        createError = null
                        scope.launch {
                            runCatching { account.createBot(u, n, p) }
                                .onSuccess { created ->
                                    creating = false
                                    showCreate = false
                                    createdBot = created
                                    savedBotKeyPath = null
                                    saveBotKeyError = null
                                    loadBots()
                                }
                                .onFailure { e ->
                                    creating = false
                                    createError = e.message ?: "Could not create bot."
                                }
                        }
                    },
                ) {
                    if (creating) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(enabled = !creating, onClick = { showCreate = false }) { Text("Cancel") }
            },
        )
    }

    createdBot?.let { created ->
        val safeName = created.bot.address.replace(Regex("[^a-zA-Z0-9._@-]"), "_")
        AlertDialog(
            onDismissRequest = {},
            properties = DialogProperties(
                dismissOnBackPress = false,
                dismissOnClickOutside = false,
            ),
            title = { Text("Save bot key") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(created.bot.address, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Save this .sbkey file before closing. The bot key is only shown once and cannot be retrieved again.",
                        color = SocialColors.TextMuted,
                        fontSize = 13.sp,
                    )
                    if (savedBotKeyPath != null) {
                        Text(
                            "Saved to $savedBotKeyPath",
                            color = SocialColors.Verified,
                            fontSize = 13.sp,
                        )
                    }
                    if (saveBotKeyError != null) {
                        Text(
                            saveBotKeyError!!,
                            color = SocialColors.Danger,
                            fontSize = 13.sp,
                        )
                    }
                    OutlinedButton(
                        enabled = !savingBotKey,
                        onClick = {
                            scope.launch {
                                savingBotKey = true
                                saveBotKeyError = null
                                runCatching { onSaveFile("$safeName.sbkey", created.key) }
                                    .onSuccess { path ->
                                        savingBotKey = false
                                        if (path != null) {
                                            savedBotKeyPath = path
                                            onToast("Saved bot key to $path")
                                        }
                                    }
                                    .onFailure { e ->
                                        savingBotKey = false
                                        saveBotKeyError = e.message ?: "Could not save bot key. Choose another location."
                                    }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (savingBotKey) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                        } else {
                            Icon(Icons.Outlined.Download, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(if (savedBotKeyPath != null) "Save another copy" else "Save .sbkey")
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = savedBotKeyPath != null && !savingBotKey,
                    onClick = {
                        createdBot = null
                        savedBotKeyPath = null
                        saveBotKeyError = null
                    },
                    modifier = Modifier.testTag("bot_key_done_button"),
                ) {
                    Text("Done")
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun SettingsPane(
    account: SocialAccount,
    session: DeviceSession,
    profile: AccountProfile?,
    activeSlotId: String?,
    trafficLedger: TrafficLedger?,
    accountPrefs: AccountPrefs,
    onPrefsChange: ((AccountPrefs) -> Unit)?,
    idleTimeoutMinutes: Int,
    onIdleTimeoutChange: ((Int) -> Unit)?,
    onLock: (() -> Unit)?,
    onForgetDevice: (() -> Unit)?,
    onRefreshProfile: () -> Unit,
    onAccountTransitioned: ((AccountTransitionResult) -> Unit)?,
    onSignOut: () -> Unit,
    onBack: (() -> Unit)?,
    onSaveFile: suspend (suggestedName: String, bytes: ByteArray) -> String?,
    onToast: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var showSaveSessionPrompt by remember { mutableStateOf(false) }
    var confirmKeychain by remember { mutableStateOf(false) }
    var confirmForgetDevice by remember { mutableStateOf(false) }
    var trafficPeriod by remember { mutableStateOf("Session") }
    var saved by remember(session) { mutableStateOf(session.isOpen()) }
    var asksPassphrase by remember(session) { mutableStateOf(session.needsPassphrase()) }

    fun saveSession(passphrase: String = "", useKeychain: Boolean = true) {
        scope.launch {
            runCatching { session.keep(account, passphrase, useKeychain) }
                .onSuccess { kept ->
                    when (kept) {
                        KeepResult.Saved -> onToast("Session saved on this device.")
                        KeepResult.NeedsPassphrase ->
                            if (saved) onToast("This device has no system keychain.") else showSaveSessionPrompt = true
                        KeepResult.Changed -> onToast("The saved session changed meanwhile. Try again.")
                    }
                }
                .onFailure { e -> onToast("Could not save session: ${e.message}") }
            saved = session.isOpen()
            asksPassphrase = session.needsPassphrase()
        }
    }

    val totalSent = profile?.totalSent ?: 0L
    val totalRecv = profile?.totalReceived ?: 0L

    Scaffold(
        containerColor = SocialColors.SurfaceBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = SocialColors.BarBg),
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
                title = { Text("Settings & connection") },
                actions = {
                    IconButton(onClick = onRefreshProfile) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Refresh stats")
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = SocialColors.CardBg),
                modifier = Modifier.fillMaxWidth(),
            ) {
                val shownSent = when (trafficPeriod) {
                    "Today" -> trafficLedger?.todaySent ?: totalSent
                    "All time" -> trafficLedger?.allTimeSent ?: totalSent
                    else -> totalSent
                }
                val shownRecv = when (trafficPeriod) {
                    "Today" -> trafficLedger?.todayReceived ?: totalRecv
                    "All time" -> trafficLedger?.allTimeReceived ?: totalRecv
                    else -> totalRecv
                }
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Connection & data usage", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${profile?.address?.ifBlank { "Current account" } ?: "Current account"} · $trafficPeriod",
                        color = SocialColors.TextMuted,
                        fontSize = 13.sp,
                    )
                    if (trafficLedger != null) {
                        Spacer(Modifier.height(10.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (period in listOf("Session", "Today", "All time")) {
                                FilterChip(
                                    selected = trafficPeriod == period,
                                    onClick = { trafficPeriod = period },
                                    label = { Text(period) },
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        StatBox("Sent", formatBytes(shownSent), Icons.Outlined.ArrowUpward, Modifier.weight(1f))
                        StatBox("Received", formatBytes(shownRecv), Icons.Outlined.ArrowDownward, Modifier.weight(1f))
                    }
                    if (trafficPeriod == "All time" && trafficLedger != null && trafficLedger.byServer.isNotEmpty()) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 14.dp), color = SocialColors.Divider)
                        Text("All-time per-server breakdown", color = SocialColors.TextMuted, fontSize = 13.sp)
                        Spacer(Modifier.height(8.dp))
                        for ((domain, totals) in trafficLedger.byServer) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(domain, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Text("↑${formatBytes(totals.first)}  ↓${formatBytes(totals.second)}", color = SocialColors.TextMuted, fontSize = 13.sp)
                            }
                        }
                    } else if (profile != null && profile.parts.isNotEmpty()) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 14.dp), color = SocialColors.Divider)
                        Text("Per-server breakdown", color = SocialColors.TextMuted, fontSize = 13.sp)
                        Spacer(Modifier.height(8.dp))
                        for (part in profile.parts) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "${part.domain} (${part.transport})",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    "↑${formatBytes(part.sent)}  ↓${formatBytes(part.received)}",
                                    color = SocialColors.TextMuted,
                                    fontSize = 13.sp,
                                )
                            }
                        }
                    }
                }
            }

            ProfileSettings(account, onRefreshProfile)
            DeviceSettings(account)

            RecoveryAndMoveSettings(
                account = account,
                directory = session.directoryPath(),
                onAccountTransitioned = onAccountTransitioned,
                onSaveFile = onSaveFile,
                onToast = onToast,
            )

            NotificationSettingsCard(
                account = account,
                slotId = activeSlotId,
                prefs = accountPrefs,
                onPrefsChange = onPrefsChange,
                onToast = onToast,
            )

            AccountSecuritySettings(
                account = account,
                prefs = accountPrefs,
                onPrefsChange = onPrefsChange,
                onToast = onToast,
            )

            Card(
                colors = CardDefaults.cardColors(containerColor = SocialColors.CardBg),
                modifier = Modifier.fillMaxWidth(),
            ) {
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Icon(Icons.Outlined.Public, null) },
                    headlineContent = { Text("Make account discoverable") },
                    supportingContent = {
                        Text("Allow other users to find your address without a reach pass", color = SocialColors.TextMuted)
                    },
                    trailingContent = {
                        Row {
                            TextButton(
                                onClick = {
                                    scope.launch {
                                        runCatching { account.setDiscoverable(true) }
                                            .onSuccess { onToast("Account is now discoverable") }
                                            .onFailure { e -> onToast("Failed: ${e.message}") }
                                    }
                                },
                            ) { Text("On") }
                            TextButton(
                                onClick = {
                                    scope.launch {
                                        runCatching { account.setDiscoverable(false) }
                                            .onSuccess { onToast("Account is now hidden") }
                                            .onFailure { e -> onToast("Failed: ${e.message}") }
                                    }
                                },
                            ) { Text("Off") }
                        }
                    },
                )
                HorizontalDivider(color = SocialColors.Divider)
                if (saved) {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { Icon(Icons.Outlined.Lock, null) },
                        headlineContent = { Text("Ask for a passphrase when the app opens") },
                        supportingContent = {
                            Text(
                                if (asksPassphrase) "On" else "Off. Anyone using this device while it’s unlocked can open your account.",
                                color = SocialColors.TextMuted,
                            )
                        },
                        trailingContent = { Switch(checked = asksPassphrase, onCheckedChange = null) },
                        modifier = Modifier.toggleable(
                            value = asksPassphrase,
                            role = Role.Switch,
                            onValueChange = { ask -> if (ask) showSaveSessionPrompt = true else confirmKeychain = true },
                        ),
                    )
                } else {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { Icon(Icons.Outlined.Save, null) },
                        headlineContent = { Text("Save session on this device") },
                        supportingContent = {
                            Text(
                                "Open the app without choosing your .sbkey file again",
                                color = SocialColors.TextMuted,
                            )
                        },
                        modifier = Modifier.clickable { saveSession() },
                    )
                }
                if (onIdleTimeoutChange != null) {
                    HorizontalDivider(color = SocialColors.Divider)
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Text("Auto-lock after inactivity", fontWeight = FontWeight.Medium)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Locks this account without signing out on the server",
                            color = SocialColors.TextMuted,
                            fontSize = 13.sp,
                        )
                        Spacer(Modifier.height(8.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for ((label, mins) in listOf("Off" to 0, "5m" to 5, "15m" to 15, "30m" to 30, "60m" to 60)) {
                                FilterChip(
                                    selected = idleTimeoutMinutes == mins,
                                    onClick = { onIdleTimeoutChange(mins) },
                                    label = { Text(label) },
                                )
                            }
                        }
                    }
                }
                if (onLock != null) {
                    HorizontalDivider(color = SocialColors.Divider)
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { Icon(Icons.Outlined.Lock, null) },
                        headlineContent = { Text("Lock account") },
                        supportingContent = {
                            Text("Keep session active on server and require unlock", color = SocialColors.TextMuted)
                        },
                        modifier = Modifier.clickable(onClick = onLock),
                    )
                }
                HorizontalDivider(color = SocialColors.Divider)
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Icon(Icons.Outlined.DeleteSweep, null) },
                    headlineContent = { Text("Clear saved session") },
                    modifier = Modifier.clickable {
                        runCatching { session.forget() }
                            .onSuccess {
                                saved = false
                                onToast("Removed saved device session.")
                            }
                            .onFailure { onToast("Could not remove the saved session.") }
                    },
                )
                if (onForgetDevice != null) {
                    HorizontalDivider(color = SocialColors.Divider)
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { Icon(Icons.Outlined.DeleteSweep, null, tint = SocialColors.Danger) },
                        headlineContent = { Text("Forget this device", color = SocialColors.Danger) },
                        supportingContent = {
                            Text("Remove saved session, device key and local data for this account", color = SocialColors.TextMuted)
                        },
                        modifier = Modifier.clickable { confirmForgetDevice = true },
                    )
                }
                HorizontalDivider(color = SocialColors.Divider)
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Icon(Icons.Outlined.Logout, null, tint = SocialColors.Danger) },
                    headlineContent = { Text("Sign out", color = SocialColors.Danger) },
                    modifier = Modifier.clickable(onClick = onSignOut),
                )
            }
        }
    }

    if (showSaveSessionPrompt) {
        TextPromptDialog(
            title = "Save encrypted session",
            message = "The app asks for this passphrase each time it opens. It can’t be recovered; without it, sign in with your .sbkey file.",
            label = "Device passphrase ($MIN_PASSPHRASE+ characters)",
            confirmFieldLabel = "Confirm passphrase",
            minLength = MIN_PASSPHRASE,
            obscure = true,
            confirmLabel = "Save session",
            onDismiss = { showSaveSessionPrompt = false },
            onConfirm = { pass ->
                showSaveSessionPrompt = false
                saveSession(pass, useKeychain = false)
            },
        )
    }

    if (confirmKeychain) {
        AlertDialog(
            onDismissRequest = { confirmKeychain = false },
            title = { Text("Stop asking for a passphrase?") },
            text = {
                Text("The system keychain will keep the session’s key instead. Anyone using this device while it’s unlocked can open your account.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmKeychain = false
                        saveSession()
                    },
                ) { Text("Stop asking") }
            },
            dismissButton = { TextButton(onClick = { confirmKeychain = false }) { Text("Cancel") } },
        )
    }

    if (confirmForgetDevice && onForgetDevice != null) {
        AlertDialog(
            onDismissRequest = { confirmForgetDevice = false },
            title = { Text("Forget this device?") },
            text = {
                Text("This removes the saved session, device key and local data for this account on this device. Other saved accounts are kept.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmForgetDevice = false
                        onForgetDevice()
                    },
                ) { Text("Forget") }
            },
            dismissButton = { TextButton(onClick = { confirmForgetDevice = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun StatBox(
    label: String,
    value: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = SocialColors.BarBg,
        border = BorderStroke(1.dp, SocialColors.Divider),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Column {
                Text(label, color = SocialColors.TextMuted, fontSize = 12.sp)
                Text(value, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
