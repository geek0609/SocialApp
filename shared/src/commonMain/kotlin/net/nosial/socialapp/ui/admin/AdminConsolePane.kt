package net.nosial.socialapp.ui.admin

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import net.nosial.socialapp.model.AdminAccountRow
import net.nosial.socialapp.model.AdminBlockRow
import net.nosial.socialapp.model.AdminHostKeysInfo
import net.nosial.socialapp.model.AdminInvitationRow
import net.nosial.socialapp.model.AdminLogRow
import net.nosial.socialapp.model.AdminReportDetailRow
import net.nosial.socialapp.model.AdminReportRow
import net.nosial.socialapp.model.AdminRoleRow
import net.nosial.socialapp.model.AdminServerSummary
import net.nosial.socialapp.model.AdminSpaceRow
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.theme.SocialColors
import net.nosial.socialapp.ui.common.attempt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminConsolePane(
    account: SocialAccount,
    onBack: (() -> Unit)?,
    onToast: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var section by remember { mutableStateOf("Server") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    var summary by remember { mutableStateOf<AdminServerSummary?>(null) }
    var accounts by remember { mutableStateOf<List<AdminAccountRow>>(emptyList()) }
    var reports by remember { mutableStateOf<List<AdminReportRow>>(emptyList()) }
    var review by remember(account, section) { mutableStateOf<String?>(null) }
    var logs by remember { mutableStateOf<List<AdminLogRow>>(emptyList()) }
    var blocks by remember { mutableStateOf<List<AdminBlockRow>>(emptyList()) }
    var admins by remember { mutableStateOf<List<AdminRoleRow>>(emptyList()) }
    var spaces by remember { mutableStateOf<List<AdminSpaceRow>>(emptyList()) }
    var invitations by remember { mutableStateOf<List<AdminInvitationRow>>(emptyList()) }

    var searchQuery by remember { mutableStateOf("") }
    var spaceKind by remember { mutableStateOf("chats") }
    var spacePrivate by remember { mutableStateOf(false) }
    var sectionRequest by remember { mutableIntStateOf(0) }
    var reason by remember { mutableStateOf("") }
    var confirmAction by remember { mutableStateOf<Pair<String, suspend () -> Unit>?>(null) }

    fun loadSection(target: String = section) {
        val req = ++sectionRequest
        busy = true
        error = null
        scope.launch {
            attempt {
                when (target) {
                    "Server" -> {
                        val s = account.admin.serverSummary()
                        val inv = runCatching { account.admin.listInvitations(1) }.getOrDefault(emptyList())
                        if (req == sectionRequest) {
                            summary = s
                            invitations = inv
                        }
                    }
                    "Accounts" -> {
                        val list = account.admin.listAccounts(searchQuery.trim(), 1)
                        if (req == sectionRequest) accounts = list
                    }
                    "Reports" -> {
                        val list = account.admin.listReports(1)
                        if (req == sectionRequest) reports = list
                    }
                    "Spaces" -> {
                        val list = account.admin.listSpaces(spaceKind, spacePrivate, searchQuery.trim(), 1)
                        if (req == sectionRequest) spaces = list
                    }
                    "Blocks" -> {
                        val list = account.admin.listBlocks(1)
                        if (req == sectionRequest) blocks = list
                    }
                    "Admins" -> {
                        val list = account.admin.listAdministrators()
                        if (req == sectionRequest) admins = list
                    }
                    "Audit log" -> {
                        val list = account.admin.listLog(1)
                        if (req == sectionRequest) logs = list
                    }
                }
            }.onFailure { if (req == sectionRequest) error = it.message ?: "Admin action failed." }
            if (req == sectionRequest) busy = false
        }
    }

    LaunchedEffect(account, section) { loadSection(section) }

    review?.let { subject ->
        ReportDetailsDialog(account = account, subject = subject, onDismiss = { review = null })
    }

    Scaffold(
        containerColor = SocialColors.SurfaceBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = SocialColors.BarBg),
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") }
                    }
                },
                title = { Text("Server administration") },
                actions = {
                    IconButton(onClick = { loadSection() }) { Icon(Icons.Outlined.Refresh, "Refresh") }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(14.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (tab in listOf("Server", "Accounts", "Reports", "Spaces", "Blocks", "Admins", "Audit log")) {
                    FilterChip(selected = section == tab, onClick = { section = tab }, label = { Text(tab) })
                }
            }
            if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            error?.let { Text(it, color = SocialColors.Danger, fontSize = 13.sp) }

            OutlinedTextField(
                value = reason,
                onValueChange = { reason = it },
                label = { Text("Audit log reason (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            when (section) {
                "Server" -> AdminServerSection(
                    account = account,
                    busy = busy,
                    summary = summary,
                    invitations = invitations,
                    onReload = { loadSection("Server") },
                    onError = { error = it },
                    onConfirm = { msg, act -> confirmAction = msg to act },
                    onToast = onToast,
                )
                "Accounts" -> AdminAccountsSection(
                    account = account,
                    busy = busy,
                    reason = reason,
                    searchQuery = searchQuery,
                    onSearchQueryChange = { searchQuery = it },
                    accounts = accounts,
                    onReload = { loadSection("Accounts") },
                    onError = { error = it },
                    onConfirm = { msg, act -> confirmAction = msg to act },
                    onToast = onToast,
                )
                "Reports" -> AdminReportsSection(
                    reports = reports,
                    onReview = { review = it },
                    onClear = { subject ->
                        confirmAction = "Dismiss reports for $subject?" to {
                            check(account.admin.deleteReports(subject, reason)) { "The server did not clear these reports." }
                            loadSection("Reports")
                        }
                    },
                )
                "Spaces" -> AdminSpacesSection(
                    spaceKind = spaceKind,
                    spacePrivate = spacePrivate,
                    searchQuery = searchQuery,
                    spaces = spaces,
                    onSelectKind = {
                        spaceKind = it
                        loadSection("Spaces")
                    },
                    onTogglePrivate = {
                        spacePrivate = !spacePrivate
                        loadSection("Spaces")
                    },
                    onSearchQueryChange = { searchQuery = it },
                    onSearch = { loadSection("Spaces") },
                    onWithhold = { addr ->
                        confirmAction = "Withhold space $addr?" to {
                            account.admin.withholdSpace(addr, reason)
                            loadSection("Spaces")
                        }
                    },
                )
                "Blocks" -> AdminBlocksSection(
                    account = account,
                    busy = busy,
                    reason = reason,
                    blocks = blocks,
                    onReload = { loadSection("Blocks") },
                    onError = { error = it },
                    onConfirm = { msg, act -> confirmAction = msg to act },
                )
                "Admins" -> AdminRolesSection(
                    account = account,
                    busy = busy,
                    reason = reason,
                    admins = admins,
                    onReload = { loadSection("Admins") },
                    onConfirm = { msg, act -> confirmAction = msg to act },
                )
                "Audit log" -> {
                    for (l in logs) {
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = SocialColors.CardBg),
                            headlineContent = { Text("${l.method} · ${l.target}", fontSize = 13.sp) },
                            supportingContent = {
                                Text("By ${l.actor}" + if (l.detail.isNotBlank()) " — ${l.detail}" else "", fontSize = 12.sp)
                            },
                        )
                    }
                }
            }
        }
    }

    confirmAction?.let { (message, action) ->
        AlertDialog(
            onDismissRequest = { confirmAction = null },
            title = { Text("Confirm administrative action") },
            text = { Text(message) },
            confirmButton = {
                Button(onClick = {
                    confirmAction = null
                    scope.launch {
                        busy = true
                        attempt { action() }.onFailure { error = it.message }
                        busy = false
                    }
                }) { Text("Confirm") }
            },
            dismissButton = { TextButton(onClick = { confirmAction = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ReportDetailsDialog(
    account: SocialAccount,
    subject: String,
    onDismiss: () -> Unit,
) {
    var entries by remember(subject) { mutableStateOf<List<AdminReportDetailRow>?>(null) }
    var failure by remember(subject) { mutableStateOf<String?>(null) }
    LaunchedEffect(account, subject) {
        attempt { account.admin.getReportEntries(subject) }
            .onSuccess { entries = it }
            .onFailure { failure = it.message ?: "Could not load reports" }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Report details") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(subject, fontWeight = FontWeight.SemiBold)
                when {
                    failure != null -> Text(failure.orEmpty(), color = SocialColors.Danger)
                    entries == null -> LinearProgressIndicator()
                    entries.isNullOrEmpty() -> Text("No reports remain for this subject.")
                    else -> entries.orEmpty().forEach { entry ->
                        HorizontalDivider()
                        Text(entry.reporter, fontWeight = FontWeight.Medium)
                        Text(entry.reason)
                        if (entry.note.isNotBlank()) Text(entry.note, color = SocialColors.TextSecondary)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

@Composable
private fun AdminServerSection(
    account: SocialAccount,
    busy: Boolean,
    summary: AdminServerSummary?,
    invitations: List<AdminInvitationRow>,
    onReload: () -> Unit,
    onError: (String?) -> Unit,
    onConfirm: (String, suspend () -> Unit) -> Unit,
    onToast: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var announceTitle by remember { mutableStateOf("") }
    var announceBody by remember { mutableStateOf("") }
    var hostDomain by remember { mutableStateOf("") }
    var hostKeys by remember { mutableStateOf<AdminHostKeysInfo?>(null) }

    summary?.let { s ->
        Card(colors = CardDefaults.cardColors(containerColor = SocialColors.CardBg)) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(s.domain, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                Text("Version: ${s.version.ifBlank { "unknown" }} · DB latency: ${s.databaseLatencyMs} ms", fontSize = 12.sp)
                Text("Active accounts: ${s.activeAccounts} · Admins: ${s.administrators.size}", fontSize = 12.sp)
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(enabled = !busy, onClick = {
            scope.launch {
                attempt { account.admin.setRegistration(true, null) }
                    .onSuccess { onToast("Registration opened") }
                    .onFailure { onError(it.message) }
            }
        }) { Text("Open registration") }
        OutlinedButton(enabled = !busy, onClick = {
            scope.launch {
                attempt { account.admin.setRegistration(false, null) }
                    .onSuccess { onToast("Registration closed") }
                    .onFailure { onError(it.message) }
            }
        }) { Text("Close registration") }
    }
    HorizontalDivider(color = SocialColors.Divider)
    Text("Announcement", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
    OutlinedTextField(announceTitle, { announceTitle = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
    OutlinedTextField(announceBody, { announceBody = it }, label = { Text("Message") }, minLines = 2, modifier = Modifier.fillMaxWidth())
    Button(
        enabled = !busy && announceTitle.trim().isNotEmpty() && announceBody.trim().isNotEmpty(),
        onClick = {
            onConfirm("Send server announcement?") {
                account.admin.announce(announceTitle.trim(), announceBody.trim())
                announceTitle = ""
                announceBody = ""
                onToast("Announcement sent")
            }
        },
    ) { Text("Send announcement") }

    HorizontalDivider(color = SocialColors.Divider)
    Text("Host keys trust", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(hostDomain, { hostDomain = it }, label = { Text("Remote domain") }, singleLine = true, modifier = Modifier.weight(1f))
        OutlinedButton(enabled = !busy && hostDomain.trim().isNotEmpty(), onClick = {
            scope.launch {
                attempt { account.admin.hostKeys(hostDomain.trim()) }
                    .onSuccess { hostKeys = it }
                    .onFailure { onError(it.message) }
            }
        }) { Text("Check") }
    }
    hostKeys?.let { hk ->
        Text("${hk.domain}: known=${hk.known.size}, published=${hk.published.size}", fontSize = 12.sp)
        Button(enabled = !busy, onClick = {
            onConfirm("Accept published host keys for ${hk.domain}?") {
                account.admin.acceptHostKeys(hk.domain)
                onToast("Accepted host keys for ${hk.domain}")
            }
        }) { Text("Accept published keys") }
    }

    if (invitations.isNotEmpty()) {
        HorizontalDivider(color = SocialColors.Divider)
        Text("Invitations (${invitations.size})", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        for (inv in invitations) {
            ListItem(
                colors = ListItemDefaults.colors(containerColor = SocialColors.CardBg),
                headlineContent = { Text(inv.id.take(12)) },
                supportingContent = { Text("${inv.code} · by ${inv.creator}", fontSize = 12.sp) },
                trailingContent = {
                    TextButton(onClick = {
                        onConfirm("Delete invitation ${inv.id.take(8)}?") {
                            account.admin.deleteInvitation(inv.id)
                            onReload()
                        }
                    }) { Text("Delete", color = SocialColors.Danger) }
                },
            )
        }
    }
}

@Composable
private fun AdminAccountsSection(
    account: SocialAccount,
    busy: Boolean,
    reason: String,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    accounts: List<AdminAccountRow>,
    onReload: () -> Unit,
    onError: (String?) -> Unit,
    onConfirm: (String, suspend () -> Unit) -> Unit,
    onToast: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var transferBotAddr by remember { mutableStateOf("") }
    var transferOwnerAddr by remember { mutableStateOf("") }

    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(searchQuery, onSearchQueryChange, label = { Text("Filter accounts") }, singleLine = true, modifier = Modifier.weight(1f))
        Button(onClick = onReload) { Text("Search") }
    }
    for (acc in accounts) {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = SocialColors.CardBg),
            headlineContent = { Text(acc.address) },
            supportingContent = { Text("${acc.status} · ${acc.flags.joinToString()}", fontSize = 12.sp) },
            trailingContent = {
                Row {
                    val isVerified = acc.flags.any { it.equals("verified", ignoreCase = true) }
                    TextButton(onClick = {
                        scope.launch {
                            attempt { account.admin.setVerified(acc.address, !isVerified, reason) }
                                .onSuccess {
                                    onToast(if (!isVerified) "Verified ${acc.address}" else "Unverified ${acc.address}")
                                    onReload()
                                }
                                .onFailure { onError(it.message) }
                        }
                    }) { Text(if (isVerified) "Unverify" else "Verify") }
                    TextButton(onClick = {
                        onConfirm("Close all sessions for ${acc.address}?") {
                            account.admin.closeSessions(acc.address, reason)
                            onToast("Closed sessions for ${acc.address}")
                        }
                    }) { Text("Kick") }
                    TextButton(onClick = {
                        val nextActive = !acc.status.equals("Active", ignoreCase = true)
                        onConfirm("${if (nextActive) "Enable" else "Disable"} ${acc.address}?") {
                            account.admin.setAccountStatus(acc.address, nextActive, reason)
                            onReload()
                        }
                    }) { Text(if (acc.status.equals("Active", ignoreCase = true)) "Disable" else "Enable", color = SocialColors.Danger) }
                }
            },
        )
    }
    HorizontalDivider(color = SocialColors.Divider)
    Text("Transfer bot ownership", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(transferBotAddr, { transferBotAddr = it }, label = { Text("Bot address") }, singleLine = true, modifier = Modifier.weight(1f))
        OutlinedTextField(transferOwnerAddr, { transferOwnerAddr = it }, label = { Text("New owner") }, singleLine = true, modifier = Modifier.weight(1f))
    }
    OutlinedButton(
        enabled = !busy && transferBotAddr.trim().isNotEmpty() && transferOwnerAddr.trim().isNotEmpty(),
        onClick = {
            onConfirm("Transfer bot ${transferBotAddr.trim()} to ${transferOwnerAddr.trim()}?") {
                account.admin.transferBot(transferBotAddr.trim(), transferOwnerAddr.trim(), reason)
                onToast("Transferred bot")
            }
        },
    ) { Text("Transfer bot") }
}

@Composable
private fun AdminReportsSection(
    reports: List<AdminReportRow>,
    onReview: (String) -> Unit,
    onClear: (String) -> Unit,
) {
    if (reports.isEmpty()) Text("No pending reports.", color = SocialColors.TextMuted)
    for (r in reports) {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = SocialColors.CardBg),
            headlineContent = { Text(r.subject) },
            supportingContent = {
                Column {
                    Text("${r.reporters} reporter(s) · ${r.reasons.joinToString()}", fontSize = 12.sp)
                    TextButton(onClick = { onReview(r.subject) }) { Text("Review reports") }
                }
            },
            trailingContent = {
                TextButton(onClick = { onClear(r.subject) }) { Text("Clear", color = SocialColors.Danger) }
            },
        )
    }
}

@Composable
private fun AdminSpacesSection(
    spaceKind: String,
    spacePrivate: Boolean,
    searchQuery: String,
    spaces: List<AdminSpaceRow>,
    onSelectKind: (String) -> Unit,
    onTogglePrivate: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onWithhold: (String) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FilterChip(selected = spaceKind == "chats", onClick = { onSelectKind("chats") }, label = { Text("Groups") })
        FilterChip(selected = spaceKind == "boards", onClick = { onSelectKind("boards") }, label = { Text("Boards") })
        FilterChip(selected = spacePrivate, onClick = onTogglePrivate, label = { Text("Private") })
    }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(searchQuery, onSearchQueryChange, label = { Text("Filter spaces") }, singleLine = true, modifier = Modifier.weight(1f))
        Button(onClick = onSearch) { Text("Search") }
    }
    for (sp in spaces) {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = SocialColors.CardBg),
            headlineContent = { Text(sp.address) },
            supportingContent = { Text("Owner: ${sp.owner.ifBlank { "private" }} · listed=${sp.listed}", fontSize = 12.sp) },
            trailingContent = {
                TextButton(onClick = { onWithhold(sp.address) }) { Text("Withhold", color = SocialColors.Danger) }
            },
        )
    }
}

@Composable
private fun AdminBlocksSection(
    account: SocialAccount,
    busy: Boolean,
    reason: String,
    blocks: List<AdminBlockRow>,
    onReload: () -> Unit,
    onError: (String?) -> Unit,
    onConfirm: (String, suspend () -> Unit) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var blockSubject by remember { mutableStateOf("") }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(blockSubject, { blockSubject = it }, label = { Text("Account or host@domain") }, singleLine = true, modifier = Modifier.weight(1f))
        Button(enabled = !busy && blockSubject.trim().isNotEmpty(), onClick = {
            onConfirm("Block ${blockSubject.trim()}?") {
                account.admin.block(blockSubject.trim(), "", reason)
                blockSubject = ""
                onReload()
            }
        }) { Text("Block") }
    }
    for (b in blocks) {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = SocialColors.CardBg),
            headlineContent = { Text(b.subject) },
            supportingContent = { Text("By ${b.actor}", fontSize = 12.sp) },
            trailingContent = {
                TextButton(onClick = {
                    scope.launch {
                        attempt { account.admin.unblock(b.subject, reason) }
                            .onSuccess { onReload() }
                            .onFailure { onError(it.message) }
                    }
                }) { Text("Unblock") }
            },
        )
    }
}

@Composable
private fun AdminRolesSection(
    account: SocialAccount,
    busy: Boolean,
    reason: String,
    admins: List<AdminRoleRow>,
    onReload: () -> Unit,
    onConfirm: (String, suspend () -> Unit) -> Unit,
) {
    var promoteAddr by remember { mutableStateOf("") }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(promoteAddr, { promoteAddr = it }, label = { Text("Account to promote") }, singleLine = true, modifier = Modifier.weight(1f))
        Button(enabled = !busy && promoteAddr.trim().isNotEmpty(), onClick = {
            onConfirm("Promote ${promoteAddr.trim()} to administrator?") {
                account.admin.promote(promoteAddr.trim(), listOf("accounts", "reports", "content", "blocks"), reason)
                promoteAddr = ""
                onReload()
            }
        }) { Text("Promote") }
    }
    for (a in admins) {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = SocialColors.CardBg),
            headlineContent = { Text(a.address) },
            supportingContent = { Text("${a.permissions.joinToString()}${if (a.configured) " (configured)" else ""}", fontSize = 12.sp) },
            trailingContent = {
                if (!a.configured) {
                    TextButton(onClick = {
                        onConfirm("Demote administrator ${a.address}?") {
                            account.admin.demote(a.address, reason)
                            onReload()
                        }
                    }) { Text("Demote", color = SocialColors.Danger) }
                }
            },
        )
    }
}
