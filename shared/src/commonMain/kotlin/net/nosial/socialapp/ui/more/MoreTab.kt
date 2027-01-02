package net.nosial.socialapp.ui.more

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.launch
import net.nosial.socialapp.model.AccountProfile
import net.nosial.socialapp.model.AccountTransitionResult
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.model.SocialBackend
import net.nosial.socialapp.platform.AccountPrefs
import net.nosial.socialapp.platform.AccountStore
import net.nosial.socialapp.platform.DeviceSession
import net.nosial.socialapp.platform.PlatformBackHandler
import net.nosial.socialapp.platform.PlatformEnv
import net.nosial.socialapp.platform.TrafficLedger
import net.nosial.socialapp.theme.LocalAppUiSettings
import net.nosial.socialapp.theme.SocialColors
import net.nosial.socialapp.ui.admin.AdminConsolePane
import net.nosial.socialapp.ui.admin.ReportAbuseDialog
import net.nosial.socialapp.ui.common.Avatar
import net.nosial.socialapp.ui.common.PortableFileInspectorHost
import net.nosial.socialapp.ui.common.ResizableSplitPane
import net.nosial.socialapp.ui.common.TextPromptDialog
import net.nosial.socialapp.ui.common.pickFile
import net.nosial.socialapp.ui.files.FilesDrivePane
import net.nosial.socialapp.ui.settings.BackupAndArchivesDialog

private enum class MoreSection { Files, Bots, Settings, Admin }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoreTab(
    account: SocialAccount,
    session: DeviceSession,
    backend: SocialBackend,
    wide: Boolean,
    profile: AccountProfile?,
    store: AccountStore? = null,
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
    var showReportLinkPrompt by remember { mutableStateOf(false) }
    var reportLinkTarget by remember { mutableStateOf<String?>(null) }
    var adminAvailable by remember(account) { mutableStateOf(false) }

    LaunchedEffect(account) {
        adminAvailable = runCatching { account.admin.isAvailable() }.getOrDefault(false)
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

    ResizableSplitPane(
        wide = wide,
        showDetail = selected != null,
        master = {
            MoreMenuPane(
                addr = addr,
                dom = dom,
                accent = accent,
                selected = selected,
                adminAvailable = adminAvailable,
                onOpenAccountSheet = onOpenAccountSheet,
                onSelectSection = { section ->
                    if (section == MoreSection.Settings) onRefreshProfile()
                    activeSection = section
                },
                onOpenBackups = { showBackupDialog = true },
                onOpenPortable = ::openPortablePicker,
                onReportLink = { showReportLinkPrompt = true },
                onSignOut = onSignOut,
            )
        },
        detail = {
            val section = selected ?: MoreSection.Settings
            val onBack: (() -> Unit)? = if (wide) null else ({ activeSection = null })
            when (section) {
                MoreSection.Files -> FilesDrivePane(
                    account = account,
                    accountDirectory = session.directoryPath(),
                    keepDriveCopies = accountPrefs.keepDriveCopies,
                    onKeepDriveCopiesChange = { on -> onPrefsChange?.invoke(accountPrefs.copy(keepDriveCopies = on)) },
                    cacheLimitMb = accountPrefs.cacheLimitMb,
                    onCacheLimitMbChange = { mb -> onPrefsChange?.invoke(accountPrefs.copy(cacheLimitMb = mb)) },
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
                    store = store,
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
        },
    )

    if (showBackupDialog) {
        BackupAndArchivesDialog(
            account = account,
            backend = backend,
            onDismiss = { showBackupDialog = false },
            onToast = onToast,
        )
    }

    if (showReportLinkPrompt) {
        TextPromptDialog(
            title = "Report link or server",
            message = "Enter a Socialbox link, address, or server domain to report to ${dom.ifBlank { "your home server" }} administrators.",
            label = "Socialbox link or server domain",
            minLength = 1,
            confirmLabel = "Continue",
            onDismiss = { showReportLinkPrompt = false },
            onConfirm = { value ->
                showReportLinkPrompt = false
                reportLinkTarget = value.trim()
            },
        )
    }

    reportLinkTarget?.let { target ->
        val isLink = target.contains("://") || target.contains("@")
        ReportAbuseDialog(
            targetLabel = if (isLink) "Link: $target" else "Server: $target",
            destinationServer = dom.ifBlank { "your home server" },
            evidenceSummary = target,
            onDismiss = { reportLinkTarget = null },
            onSubmit = { reason, note ->
                if (isLink) {
                    account.admin.reportLink(target, reason, note)
                } else {
                    account.admin.reportHost(target, reason, note)
                }
            },
            onToast = onToast,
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
private fun MoreMenuPane(
    addr: String,
    dom: String,
    accent: Color,
    selected: MoreSection?,
    adminAvailable: Boolean,
    onOpenAccountSheet: () -> Unit,
    onSelectSection: (MoreSection) -> Unit,
    onOpenBackups: () -> Unit,
    onOpenPortable: () -> Unit,
    onReportLink: () -> Unit,
    onSignOut: () -> Unit,
) {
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
                content = { Text(addr, fontWeight = FontWeight.SemiBold) },
                supportingContent = { Text(dom.ifBlank { "Connected" }, color = SocialColors.TextMuted) },
                trailingContent = { Icon(Icons.Outlined.KeyboardArrowDown, null) },
                modifier = Modifier.clickable(onClick = onOpenAccountSheet),
            )
            HorizontalDivider(color = SocialColors.Divider)

            MoreMenuRow(
                selected = selected == MoreSection.Files,
                accent = accent,
                icon = Icons.Outlined.Folder,
                title = "Files",
                subtitle = "Upload, download and open Socialbox files",
                onClick = { onSelectSection(MoreSection.Files) },
            )
            MoreMenuRow(
                selected = selected == MoreSection.Bots,
                accent = accent,
                icon = Icons.Outlined.SmartToy,
                title = "Bots",
                subtitle = "Manage your account bots",
                onClick = { onSelectSection(MoreSection.Bots) },
            )
            MoreMenuRow(
                selected = selected == MoreSection.Settings,
                accent = accent,
                icon = Icons.Outlined.Settings,
                title = "Settings & connection",
                subtitle = "Data usage, session backup and account options",
                onClick = { onSelectSection(MoreSection.Settings) },
            )
            if (adminAvailable) {
                MoreMenuRow(
                    selected = selected == MoreSection.Admin,
                    accent = accent,
                    icon = Icons.Outlined.AdminPanelSettings,
                    title = "Server administration",
                    subtitle = "Accounts, reports, blocks, spaces and audit log",
                    onClick = { onSelectSection(MoreSection.Admin) },
                )
            }

            HorizontalDivider(color = SocialColors.Divider)
            ListItem(
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = { Icon(Icons.Outlined.Backup, null) },
                content = { Text("History archives & backups") },
                supportingContent = { Text("Export or import .sba archives and inspect .sbkey files", color = SocialColors.TextMuted) },
                modifier = Modifier.clickable(onClick = onOpenBackups),
            )
            ListItem(
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = { Icon(Icons.Outlined.Description, null) },
                content = { Text("Open Socialbox file") },
                supportingContent = { Text("Inspect and verify .sbmail, .sbchat or .sbpost", color = SocialColors.TextMuted) },
                modifier = Modifier.clickable(onClick = onOpenPortable),
            )
            ListItem(
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = { Icon(Icons.Outlined.Flag, null) },
                content = { Text("Report a link or server") },
                supportingContent = { Text("Send abuse evidence to server administrators", color = SocialColors.TextMuted) },
                modifier = Modifier.clickable(onClick = onReportLink),
            )
            ListItem(
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = { Icon(Icons.AutoMirrored.Outlined.Logout, null, tint = SocialColors.Danger) },
                content = { Text("Sign out", color = SocialColors.Danger) },
                modifier = Modifier.clickable(onClick = onSignOut),
            )
        }
    }
}

@Composable
private fun MoreMenuRow(
    selected: Boolean,
    accent: Color,
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    ListItem(
        colors = ListItemDefaults.colors(
            containerColor = if (selected) lerp(SocialColors.SurfaceBg, accent, 0.2f) else Color.Transparent,
        ),
        leadingContent = { Icon(icon, null) },
        content = { Text(title) },
        supportingContent = { Text(subtitle, color = SocialColors.TextMuted) },
        modifier = Modifier.clickable(onClick = onClick),
    )
}
