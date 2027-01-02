package net.nosial.socialapp.ui.admin

import net.nosial.socialapp.ui.common.attempt

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import net.nosial.socialapp.model.AdminReportRow
import net.nosial.socialapp.model.AdminReportDetailRow
import net.nosial.socialapp.model.AdminRoleRow
import net.nosial.socialapp.model.AdminServerSummary
import net.nosial.socialapp.model.AdminSpaceRow
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.theme.SocialColors

@Composable
fun ReportAbuseDialog(
    targetLabel: String,
    destinationServer: String,
    evidenceSummary: String,
    onDismiss: () -> Unit,
    onSubmit: suspend (reason: String, note: String) -> Unit,
    onToast: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var reason by remember { mutableStateOf("spam") }
    var note by remember { mutableStateOf("") }
    var submitting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!submitting) onDismiss() },
        title = { Text("Report abuse") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Target: $targetLabel", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Text("Destination server: $destinationServer", color = SocialColors.TextMuted, fontSize = 12.sp)
                Text("Evidence sent: $evidenceSummary", color = SocialColors.TextMuted, fontSize = 12.sp)
                Text("Reporting sends evidence to server administrators. Blocking a contact is separate and stays private.", color = SocialColors.TextMuted, fontSize = 11.5.sp)

                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (r in listOf("spam", "harassment", "illegal", "impersonation", "other")) {
                        FilterChip(selected = reason == r, onClick = { reason = r }, label = { Text(r) })
                    }
                }
                OutlinedTextField(
                    value = note,
                    enabled = !submitting,
                    onValueChange = { note = it },
                    label = { Text("Additional details (optional)") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
                error?.let { Text(it, color = SocialColors.Danger, fontSize = 13.sp) }
            }
        },
        confirmButton = {
            Button(enabled = !submitting, onClick = {
                submitting = true
                error = null
                scope.launch {
                    attempt { onSubmit(reason, note.trim()) }
                        .onSuccess {
                            onToast("Report submitted to $destinationServer")
                            onDismiss()
                        }
                        .onFailure {
                            error = it.message ?: "Could not submit report."
                            submitting = false
                        }
                }
            }) { Text("Submit report") }
        },
        dismissButton = { TextButton(enabled = !submitting, onClick = onDismiss) { Text("Cancel") } },
    )
}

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
    var hostKeys by remember { mutableStateOf<AdminHostKeysInfo?>(null) }

    var searchQuery by remember { mutableStateOf("") }
    var spaceKind by remember { mutableStateOf("chats") }
    var spacePrivate by remember { mutableStateOf(false) }
    var sectionRequest by remember { mutableIntStateOf(0) }
    var reason by remember { mutableStateOf("") }
    var announceTitle by remember { mutableStateOf("") }
    var announceBody by remember { mutableStateOf("") }
    var blockSubject by remember { mutableStateOf("") }
    var promoteAddr by remember { mutableStateOf("") }
    var hostDomain by remember { mutableStateOf("") }
    var transferBotAddr by remember { mutableStateOf("") }
    var transferOwnerAddr by remember { mutableStateOf("") }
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
        var entries by remember(subject) { mutableStateOf<List<AdminReportDetailRow>?>(null) }
        var failure by remember(subject) { mutableStateOf<String?>(null) }
        LaunchedEffect(account, subject) {
            attempt { account.admin.getReportEntries(subject) }
                .onSuccess { entries = it }
                .onFailure { failure = it.message ?: "Could not load reports" }
        }
        AlertDialog(
            onDismissRequest = { review = null },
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
            confirmButton = { TextButton(onClick = { review = null }) { Text("Done") } },
        )
    }

    Scaffold(
        containerColor = SocialColors.SurfaceBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = SocialColors.BarBg),
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back")
                        }
                    }
                },
                title = { Text("Server administration") },
                actions = {
                    IconButton(onClick = { loadSection() }) {
                        Icon(Icons.Outlined.Refresh, "Refresh")
                    }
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
                "Server" -> {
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
                                    .onFailure { error = it.message }
                            }
                        }) { Text("Open registration") }
                        OutlinedButton(enabled = !busy, onClick = {
                            scope.launch {
                                attempt { account.admin.setRegistration(false, null) }
                                    .onSuccess { onToast("Registration closed") }
                                    .onFailure { error = it.message }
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
                            confirmAction = "Send server announcement?" to {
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
                                    .onFailure { error = it.message }
                            }
                        }) { Text("Check") }
                    }
                    hostKeys?.let { hk ->
                        Text("${hk.domain}: known=${hk.known.size}, published=${hk.published.size}", fontSize = 12.sp)
                        Button(enabled = !busy, onClick = {
                            confirmAction = "Accept published host keys for ${hk.domain}?" to {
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
                                        confirmAction = "Delete invitation ${inv.id.take(8)}?" to {
                                            account.admin.deleteInvitation(inv.id)
                                            loadSection("Server")
                                        }
                                    }) { Text("Delete", color = SocialColors.Danger) }
                                },
                            )
                        }
                    }
                }

                "Accounts" -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(searchQuery, { searchQuery = it }, label = { Text("Filter accounts") }, singleLine = true, modifier = Modifier.weight(1f))
                        Button(onClick = { loadSection("Accounts") }) { Text("Search") }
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
                                                    loadSection("Accounts")
                                                }
                                                .onFailure { error = it.message }
                                        }
                                    }) { Text(if (isVerified) "Unverify" else "Verify") }
                                    TextButton(onClick = {
                                        confirmAction = "Close all sessions for ${acc.address}?" to {
                                            account.admin.closeSessions(acc.address, reason)
                                            onToast("Closed sessions for ${acc.address}")
                                        }
                                    }) { Text("Kick") }
                                    TextButton(onClick = {
                                        val nextActive = !acc.status.equals("Active", ignoreCase = true)
                                        confirmAction = "${if (nextActive) "Enable" else "Disable"} ${acc.address}?" to {
                                            account.admin.setAccountStatus(acc.address, nextActive, reason)
                                            loadSection("Accounts")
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
                            confirmAction = "Transfer bot ${transferBotAddr.trim()} to ${transferOwnerAddr.trim()}?" to {
                                account.admin.transferBot(transferBotAddr.trim(), transferOwnerAddr.trim(), reason)
                                onToast("Transferred bot")
                            }
                        },
                    ) { Text("Transfer bot") }
                }

                "Reports" -> {
                    if (reports.isEmpty()) Text("No pending reports.", color = SocialColors.TextMuted)
                    for (r in reports) {
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = SocialColors.CardBg),
                            headlineContent = { Text(r.subject) },
                            supportingContent = {
                                Column {
                                    Text("${r.reporters} reporter(s) · ${r.reasons.joinToString()}", fontSize = 12.sp)
                                    TextButton(onClick = { review = r.subject }) { Text("Review reports") }
                                }
                            },
                            trailingContent = {
                                TextButton(onClick = {
                                    confirmAction = "Dismiss reports for ${r.subject}?" to {
                                        check(account.admin.deleteReports(r.subject, reason)) { "The server did not clear these reports." }
                                        loadSection("Reports")
                                    }
                                }) { Text("Clear", color = SocialColors.Danger) }
                            },
                        )
                    }
                }

                "Spaces" -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = spaceKind == "chats",
                            onClick = { spaceKind = "chats"; loadSection("Spaces") },
                            label = { Text("Groups") },
                        )
                        FilterChip(
                            selected = spaceKind == "boards",
                            onClick = { spaceKind = "boards"; loadSection("Spaces") },
                            label = { Text("Boards") },
                        )
                        FilterChip(
                            selected = spacePrivate,
                            onClick = { spacePrivate = !spacePrivate; loadSection("Spaces") },
                            label = { Text("Private") },
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(searchQuery, { searchQuery = it }, label = { Text("Filter spaces") }, singleLine = true, modifier = Modifier.weight(1f))
                        Button(onClick = { loadSection("Spaces") }) { Text("Search") }
                    }
                    for (sp in spaces) {
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = SocialColors.CardBg),
                            headlineContent = { Text(sp.address) },
                            supportingContent = { Text("Owner: ${sp.owner.ifBlank { "private" }} · listed=${sp.listed}", fontSize = 12.sp) },
                            trailingContent = {
                                TextButton(onClick = {
                                    confirmAction = "Withhold space ${sp.address}?" to {
                                        account.admin.withholdSpace(sp.address, reason)
                                        loadSection("Spaces")
                                    }
                                }) { Text("Withhold", color = SocialColors.Danger) }
                            },
                        )
                    }
                }

                "Blocks" -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(blockSubject, { blockSubject = it }, label = { Text("Account or host@domain") }, singleLine = true, modifier = Modifier.weight(1f))
                        Button(enabled = !busy && blockSubject.trim().isNotEmpty(), onClick = {
                            confirmAction = "Block ${blockSubject.trim()}?" to {
                                account.admin.block(blockSubject.trim(), "", reason)
                                blockSubject = ""
                                loadSection("Blocks")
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
                                            .onSuccess { loadSection("Blocks") }
                                            .onFailure { error = it.message }
                                    }
                                }) { Text("Unblock") }
                            },
                        )
                    }
                }

                "Admins" -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(promoteAddr, { promoteAddr = it }, label = { Text("Account to promote") }, singleLine = true, modifier = Modifier.weight(1f))
                        Button(enabled = !busy && promoteAddr.trim().isNotEmpty(), onClick = {
                            confirmAction = "Promote ${promoteAddr.trim()} to administrator?" to {
                                account.admin.promote(promoteAddr.trim(), listOf("accounts", "reports", "content", "blocks"), reason)
                                promoteAddr = ""
                                loadSection("Admins")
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
                                        confirmAction = "Demote administrator ${a.address}?" to {
                                            account.admin.demote(a.address, reason)
                                            loadSection("Admins")
                                        }
                                    }) { Text("Demote", color = SocialColors.Danger) }
                                }
                            },
                        )
                    }
                }

                "Audit log" -> {
                    for (l in logs) {
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = SocialColors.CardBg),
                            headlineContent = { Text("${l.method} · ${l.target}", fontSize = 13.sp) },
                            supportingContent = { Text("By ${l.actor}" + if (l.detail.isNotBlank()) " — ${l.detail}" else "", fontSize = 12.sp) },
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
