package net.nosial.socialapp.ui.desktop

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.nosial.socialapp.model.AccountProfile
import net.nosial.socialapp.model.AccountTransitionResult
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.model.SocialBackend
import net.nosial.socialapp.platform.AccountPrefs
import net.nosial.socialapp.platform.AccountStore
import net.nosial.socialapp.platform.DeviceSession
import net.nosial.socialapp.platform.TrafficLedger
import net.nosial.socialapp.theme.AppDensityMode
import net.nosial.socialapp.theme.AppThemeMode
import net.nosial.socialapp.theme.LocalAppUiSettings
import net.nosial.socialapp.theme.LocalSocialPalette
import net.nosial.socialapp.theme.SocialColors
import net.nosial.socialapp.ui.common.formatBytes
import net.nosial.socialapp.ui.notifications.NotificationSettingsCard
import net.nosial.socialapp.ui.settings.AccountSecuritySettings
import net.nosial.socialapp.ui.settings.BackupAndArchivesDialog
import net.nosial.socialapp.ui.settings.DeviceSettings
import net.nosial.socialapp.ui.settings.DiagnosticsCard
import net.nosial.socialapp.ui.settings.ProfileSettings
import net.nosial.socialapp.ui.settings.RecoveryAndMoveSettings

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DesktopSettingsOverlay(
    initialPage: DesktopSettingsPage,
    account: SocialAccount,
    backend: SocialBackend,
    session: DeviceSession,
    store: AccountStore?,
    profile: AccountProfile?,
    activeSlotId: String?,
    trafficLedger: TrafficLedger?,
    accountPrefs: AccountPrefs,
    onPrefsChange: ((AccountPrefs) -> Unit)?,
    onAccentChange: ((String, Color) -> Unit)?,
    onRefreshProfile: () -> Unit,
    onAccountTransitioned: ((AccountTransitionResult) -> Unit)?,
    onLock: (() -> Unit)?,
    onForgetDevice: (() -> Unit)?,
    onSignOut: () -> Unit,
    onSaveFile: suspend (suggestedName: String, bytes: ByteArray) -> String?,
    onBack: () -> Unit,
    onToast: (String) -> Unit,
) {
    val palette = LocalSocialPalette.current
    val uiSettings = LocalAppUiSettings.current
    var selectedPage by remember(initialPage) { mutableStateOf(initialPage) }
    var search by remember { mutableStateOf("") }
    var showBackupDialog by remember { mutableStateOf(false) }

    val visiblePages = remember(search) {
        val q = search.trim().lowercase()
        if (q.isEmpty()) DesktopSettingsPage.entries else DesktopSettingsPage.entries.filter { it.label.lowercase().contains(q) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.surfaceBg)
            .testTag("desktop_settings_overlay"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
                .background(palette.barBg)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TextButton(onClick = onBack, modifier = Modifier.testTag("desktop_settings_back")) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Back")
            }
            Text("Settings", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onRefreshProfile) {
                Icon(Icons.Outlined.Refresh, contentDescription = "Refresh settings", tint = palette.textMuted)
            }
        }
        HorizontalDivider(color = palette.divider)

        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .width(232.dp)
                    .fillMaxHeight()
                    .background(palette.barBg)
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search settings", fontSize = 12.5.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                for (group in listOf("Account", "This device")) {
                    val items = visiblePages.filter { it.group == group }
                    if (items.isEmpty()) continue
                    Spacer(Modifier.height(6.dp))
                    Text(group, color = palette.textMuted, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                    for (page in items) {
                        val active = page == selectedPage
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (active) uiSettings.accent.copy(alpha = 0.22f) else Color.Transparent,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { selectedPage = page }
                                .testTag("settings_nav_${page.name.lowercase()}"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    page.icon,
                                    null,
                                    tint = if (active) uiSettings.accent else palette.textSecondary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    page.label,
                                    color = if (active) palette.textPrimary else palette.textSecondary,
                                    fontSize = 13.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                )
                            }
                        }
                    }
                }
            }
            VerticalDivider(color = palette.divider)

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                when (selectedPage) {
                    DesktopSettingsPage.Profile -> ProfileSettings(account, onRefreshProfile)
                    DesktopSettingsPage.Security -> AccountSecuritySettings(account, accountPrefs, onPrefsChange, onToast)
                    DesktopSettingsPage.Devices -> DeviceSettings(account)
                    DesktopSettingsPage.Recovery -> RecoveryAndMoveSettings(
                        account = account,
                        directory = session.directoryPath(),
                        resolveDirectory = { addr -> store?.directoryFor(addr) ?: session.directoryPath() },
                        onAccountTransitioned = onAccountTransitioned,
                        onSaveFile = onSaveFile,
                        onToast = onToast,
                    )
                    DesktopSettingsPage.Backups -> {
                        Card(colors = CardDefaults.cardColors(containerColor = palette.cardBg)) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Backups & archives", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                Text(
                                    "Export encrypted .sbbackup or SocialDesktop .sbxa archives, inspect .sbkey files, or restore local history.",
                                    color = palette.textMuted,
                                    fontSize = 13.sp,
                                )
                                Button(onClick = { showBackupDialog = true }) { Text("Open backups & archives") }
                            }
                        }
                    }
                    DesktopSettingsPage.General -> DesktopGeneralSettingsPage(
                        accountPrefs = accountPrefs,
                        onPrefsChange = onPrefsChange,
                        onAccentChange = onAccentChange,
                        onLock = onLock,
                        onForgetDevice = onForgetDevice,
                        onSignOut = onSignOut,
                    )
                    DesktopSettingsPage.Notifications -> NotificationSettingsCard(
                        account = account,
                        slotId = activeSlotId,
                        prefs = accountPrefs,
                        onPrefsChange = onPrefsChange,
                        onToast = onToast,
                    )
                    DesktopSettingsPage.Storage -> DesktopStorageSettingsPage(
                        account = account,
                        cacheDir = "${session.directoryPath()}/file-cache",
                        accountPrefs = accountPrefs,
                        onPrefsChange = onPrefsChange,
                        onToast = onToast,
                    )
                    DesktopSettingsPage.Connection -> DesktopConnectionAndBandwidthPage(
                        profile = profile,
                        trafficLedger = trafficLedger,
                        accountPrefs = accountPrefs,
                        onPrefsChange = onPrefsChange,
                    )
                    DesktopSettingsPage.Diagnostics -> DiagnosticsCard(onSaveFile = onSaveFile, onToast = onToast)
                }
            }
        }
    }

    if (showBackupDialog) {
        BackupAndArchivesDialog(
            account = account,
            backend = backend,
            onDismiss = { showBackupDialog = false },
            onToast = onToast,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DesktopGeneralSettingsPage(
    accountPrefs: AccountPrefs,
    onPrefsChange: ((AccountPrefs) -> Unit)?,
    onAccentChange: ((String, Color) -> Unit)?,
    onLock: (() -> Unit)?,
    onForgetDevice: (() -> Unit)?,
    onSignOut: () -> Unit,
) {
    val palette = LocalSocialPalette.current
    val uiSettings = LocalAppUiSettings.current

    Text("Appearance & density", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
    Card(colors = CardDefaults.cardColors(containerColor = palette.cardBg), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Theme", fontWeight = FontWeight.Medium, fontSize = 13.5.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (mode in AppThemeMode.entries) {
                    FilterChip(
                        selected = uiSettings.themeMode == mode,
                        onClick = {
                            uiSettings.themeMode = mode
                            onPrefsChange?.invoke(accountPrefs.copy(themeMode = mode.id))
                        },
                        label = { Text(mode.label) },
                    )
                }
            }
            HorizontalDivider(color = palette.divider)
            Text("Density", fontWeight = FontWeight.Medium, fontSize = 13.5.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (mode in AppDensityMode.entries) {
                    FilterChip(
                        selected = uiSettings.densityMode == mode,
                        onClick = {
                            uiSettings.densityMode = mode
                            onPrefsChange?.invoke(accountPrefs.copy(densityMode = mode.id))
                        },
                        label = { Text(mode.label) },
                    )
                }
            }
            HorizontalDivider(color = palette.divider)
            Text("Interface scale (${uiSettings.uiScalePercent}% · Ctrl+= / Ctrl+- / Ctrl+0)", fontWeight = FontWeight.Medium, fontSize = 13.5.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (pct in listOf(85, 90, 100, 110, 125, 140)) {
                    FilterChip(
                        selected = uiSettings.uiScalePercent == pct,
                        onClick = {
                            uiSettings.uiScalePercent = pct
                            onPrefsChange?.invoke(accountPrefs.copy(uiScalePercent = pct))
                        },
                        label = { Text("$pct%") },
                    )
                }
            }
            HorizontalDivider(color = palette.divider)
            Text("Account accent", fontWeight = FontWeight.Medium, fontSize = 13.5.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((name, color) in SocialColors.AccentPalette) {
                    val active = uiSettings.accent == color
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (active) color.copy(alpha = 0.25f) else palette.pillBg,
                        border = BorderStroke(1.dp, if (active) color else palette.divider),
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                uiSettings.accent = color
                                onAccentChange?.invoke(name, color)
                            },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(Modifier.size(12.dp).clip(CircleShape).background(color))
                            Text(name, fontSize = 12.5.sp)
                        }
                    }
                }
            }
            if (onPrefsChange != null) {
                HorizontalDivider(color = palette.divider)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Stay running in system tray", fontWeight = FontWeight.Medium, fontSize = 13.5.sp)
                        Text("Closing the window keeps SocialApp running in the tray.", color = palette.textMuted, fontSize = 12.sp)
                    }
                    Switch(
                        checked = accountPrefs.stayRunningInTray,
                        onCheckedChange = { checked -> onPrefsChange(accountPrefs.copy(stayRunningInTray = checked)) },
                    )
                }
            }
        }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (onLock != null) {
            OutlinedButton(onClick = onLock) { Text("Lock app (Ctrl+L)") }
        }
        if (onForgetDevice != null) {
            OutlinedButton(onClick = onForgetDevice) { Text("Forget this device", color = palette.danger) }
        }
        OutlinedButton(onClick = onSignOut) { Text("Sign out", color = palette.danger) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DesktopStorageSettingsPage(
    account: SocialAccount,
    cacheDir: String,
    accountPrefs: AccountPrefs,
    onPrefsChange: ((AccountPrefs) -> Unit)?,
    onToast: (String) -> Unit,
) {
    val palette = LocalSocialPalette.current
    var cacheInfo by remember { mutableStateOf(account.drive.localCacheInfo(cacheDir, accountPrefs.cacheLimitMb * 1024L * 1024L)) }

    Text("Local storage & cache budget", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
    Card(colors = CardDefaults.cardColors(containerColor = palette.cardBg), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "Used: ${formatBytes(cacheInfo.bytes)} / ${formatBytes(accountPrefs.cacheLimitMb * 1024L * 1024L)} (${cacheInfo.files} files)",
                color = palette.textSecondary,
                fontSize = 13.sp,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (mb in listOf(64, 128, 256, 512, 1024)) {
                    FilterChip(
                        selected = accountPrefs.cacheLimitMb == mb,
                        onClick = {
                            onPrefsChange?.invoke(accountPrefs.copy(cacheLimitMb = mb))
                            cacheInfo = account.drive.enforceLocalCacheBudget(cacheDir, mb * 1024L * 1024L)
                            onToast("Cache limit updated to ${if (mb >= 1024) "1 GB" else "$mb MB"}")
                        },
                        label = { Text(if (mb >= 1024) "1 GB" else "$mb MB") },
                    )
                }
            }
            OutlinedButton(onClick = {
                account.drive.clearLocalCache(cacheDir)
                cacheInfo = account.drive.localCacheInfo(cacheDir, accountPrefs.cacheLimitMb * 1024L * 1024L)
                onToast("Cleared local file cache")
            }) { Text("Clear local cache") }
        }
    }
}

@Composable
private fun DesktopConnectionAndBandwidthPage(
    profile: AccountProfile?,
    trafficLedger: TrafficLedger?,
    accountPrefs: AccountPrefs,
    onPrefsChange: ((AccountPrefs) -> Unit)?,
) {
    val palette = LocalSocialPalette.current
    var sentSamples by remember { mutableStateOf(listOf(0L)) }
    var recvSamples by remember { mutableStateOf(listOf(0L)) }
    var lastSent by remember { mutableStateOf(profile?.totalSent ?: 0L) }
    var lastRecv by remember { mutableStateOf(profile?.totalReceived ?: 0L) }

    LaunchedEffect(profile?.totalSent, profile?.totalReceived) {
        val s = profile?.totalSent ?: 0L
        val r = profile?.totalReceived ?: 0L
        sentSamples = (sentSamples + (s - lastSent).coerceAtLeast(0L)).takeLast(24)
        recvSamples = (recvSamples + (r - lastRecv).coerceAtLeast(0L)).takeLast(24)
        lastSent = s
        lastRecv = r
    }

    Text("Connection & data usage", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
    Card(colors = CardDefaults.cardColors(containerColor = palette.cardBg), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Transport:", fontWeight = FontWeight.Medium, fontSize = 13.sp)
                for (t in listOf("auto", "tcp", "http")) {
                    FilterChip(
                        selected = accountPrefs.transport == t,
                        onClick = { onPrefsChange?.invoke(accountPrefs.copy(transport = t)) },
                        label = { Text(t.uppercase()) },
                    )
                }
            }
            HorizontalDivider(color = palette.divider)
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(palette.verified))
                    Text("Sending ${formatBytes(profile?.totalSent ?: 0L)}", fontSize = 12.5.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(SocialColors.BlueAccent))
                    Text("Receiving ${formatBytes(profile?.totalReceived ?: 0L)}", fontSize = 12.5.sp)
                }
            }
            BandwidthChart(
                sent = sentSamples.toList(),
                recv = recvSamples.toList(),
                sentColor = palette.verified,
                recvColor = SocialColors.BlueAccent,
                gridColor = palette.divider,
            )
            HorizontalDivider(color = palette.divider)
            TrafficRow("Since SocialApp started", profile?.totalSent ?: 0L, profile?.totalReceived ?: 0L)
            trafficLedger?.let { ledger ->
                TrafficRow("Today", ledger.todaySent, ledger.todayReceived)
                TrafficRow("All time", ledger.allTimeSent, ledger.allTimeReceived)
                for ((domain, pair) in ledger.byServer) {
                    TrafficRow(domain, pair.first, pair.second)
                }
            }
        }
    }
}

@Composable
private fun BandwidthChart(
    sent: List<Long>,
    recv: List<Long>,
    sentColor: Color,
    recvColor: Color,
    gridColor: Color,
) {
    Canvas(modifier = Modifier.fillMaxWidth().height(96.dp).testTag("desktop_bandwidth_chart")) {
        val w = size.width
        val h = size.height
        for (row in 0..3) {
            val y = h * (row / 3f)
            drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1f)
        }
        val peak = maxOf(sent.maxOrNull() ?: 1L, recv.maxOrNull() ?: 1L, 1L).toFloat()

        fun drawSeries(values: List<Long>, color: Color) {
            if (values.size < 2) return
            val path = Path()
            val stepX = w / (values.size - 1).coerceAtLeast(1)
            values.forEachIndexed { i, v ->
                val x = i * stepX
                val y = h - (v.toFloat() / peak) * (h * 0.88f) - 2f
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, color = color, style = Stroke(width = 2.5f))
        }
        drawSeries(recv, recvColor)
        drawSeries(sent, sentColor)
    }
}

@Composable
private fun TrafficRow(label: String, sent: Long, received: Long) {
    val palette = LocalSocialPalette.current
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f), fontSize = 12.5.sp, color = palette.textSecondary)
        Text(formatBytes(sent), fontSize = 12.5.sp, modifier = Modifier.width(86.dp))
        Text(formatBytes(received), fontSize = 12.5.sp, modifier = Modifier.width(86.dp))
    }
}
