package net.nosial.socialapp.ui.inbox

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import net.nosial.socialapp.model.MailContactRuleItem
import net.nosial.socialapp.model.MailFolderItem
import net.nosial.socialapp.model.MailLabelItem
import net.nosial.socialapp.model.MailRouteItem
import net.nosial.socialapp.model.MailRuleItem
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.theme.SocialColors
import net.nosial.socialapp.ui.common.attempt

@Composable
fun MailOrganizeDialog(
    account: SocialAccount,
    onChanged: () -> Unit,
    onDismiss: () -> Unit,
    onToast: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var section by remember { mutableStateOf("Folders") }
    var folders by remember { mutableStateOf<List<MailFolderItem>>(emptyList()) }
    var labels by remember { mutableStateOf<List<MailLabelItem>>(emptyList()) }
    var rules by remember { mutableStateOf<List<MailRuleItem>>(emptyList()) }
    var contactRules by remember { mutableStateOf<List<MailContactRuleItem>>(emptyList()) }
    var routes by remember { mutableStateOf<List<MailRouteItem>>(emptyList()) }

    fun reload() {
        scope.launch {
            var firstError: Throwable? = null
            attempt { account.mail.folders() }.onSuccess { folders = it }.onFailure { firstError = firstError ?: it }
            attempt { account.mail.labels() }.onSuccess { labels = it }.onFailure { firstError = firstError ?: it }
            attempt { account.mail.rules() }.onSuccess { rules = it }.onFailure { firstError = firstError ?: it }
            attempt { account.mail.contactRules() }.onSuccess { contactRules = it }.onFailure { firstError = firstError ?: it }
            attempt { account.mail.routing() }.onSuccess { routes = it }.onFailure { firstError = firstError ?: it }
            firstError?.let { onToast("Could not load mail organization: ${it.message}") }
        }
    }

    LaunchedEffect(account) { reload() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Organize mail") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 500.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (tab in listOf("Folders", "Labels", "Rules", "Routing")) {
                        FilterChip(selected = section == tab, onClick = { section = tab }, label = { Text(tab) })
                    }
                }

                when (section) {
                    "Folders" -> OrganizeFoldersSection(account, scope, folders, ::reload, onChanged, onToast)
                    "Labels" -> OrganizeLabelsSection(account, scope, labels, ::reload, onChanged, onToast)
                    "Rules" -> OrganizeRulesSection(account, scope, folders, rules, ::reload, onToast)
                    "Routing" -> OrganizeRoutingSection(account, scope, folders, contactRules, routes, ::reload, onToast)
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Done") }
        },
    )
}

@Composable
private fun OrganizeFoldersSection(
    account: SocialAccount,
    scope: CoroutineScope,
    folders: List<MailFolderItem>,
    onReload: () -> Unit,
    onChanged: () -> Unit,
    onToast: (String) -> Unit,
) {
    var newFolderName by remember { mutableStateOf("") }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = newFolderName,
            onValueChange = { newFolderName = it },
            label = { Text("New folder") },
            singleLine = true,
            modifier = Modifier.weight(1f),
        )
        Button(
            enabled = newFolderName.trim().isNotEmpty(),
            onClick = {
                val name = newFolderName.trim()
                scope.launch {
                    runCatching { account.mail.createFolder(name) }
                        .onSuccess {
                            newFolderName = ""
                            onReload()
                            onChanged()
                            onToast("Created folder $name")
                        }
                        .onFailure { onToast("Failed: ${it.message}") }
                }
            },
        ) { Text("Add") }
    }
    for (f in folders.filter { !it.standard }) {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = SocialColors.CardBg),
            headlineContent = { Text(f.name) },
            trailingContent = {
                IconButton(onClick = {
                    scope.launch {
                        runCatching { account.mail.deleteFolder(f.id) }
                            .onSuccess {
                                onReload()
                                onChanged()
                                onToast("Deleted ${f.name}")
                            }
                            .onFailure { onToast("Delete failed: ${it.message}") }
                    }
                }) {
                    Icon(Icons.Outlined.Delete, "Delete folder")
                }
            },
        )
    }
}

@Composable
private fun OrganizeLabelsSection(
    account: SocialAccount,
    scope: CoroutineScope,
    labels: List<MailLabelItem>,
    onReload: () -> Unit,
    onChanged: () -> Unit,
    onToast: (String) -> Unit,
) {
    var newLabelName by remember { mutableStateOf("") }
    var newLabelColor by remember { mutableStateOf("blue") }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = newLabelName,
            onValueChange = { newLabelName = it },
            label = { Text("Label name") },
            singleLine = true,
            modifier = Modifier.weight(1f),
        )
        Button(
            enabled = newLabelName.trim().isNotEmpty(),
            onClick = {
                val name = newLabelName.trim()
                scope.launch {
                    runCatching { account.mail.saveLabel("", name, newLabelColor) }
                        .onSuccess {
                            newLabelName = ""
                            onReload()
                            onChanged()
                            onToast("Saved label $name")
                        }
                        .onFailure { onToast("Failed: ${it.message}") }
                }
            },
        ) { Text("Add") }
    }
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        for (c in listOf("blue", "green", "amber", "red", "purple", "teal")) {
            FilterChip(selected = newLabelColor == c, onClick = { newLabelColor = c }, label = { Text(c) })
        }
    }
    for (l in labels) {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = SocialColors.CardBg),
            headlineContent = { Text(l.name) },
            supportingContent = { if (l.color.isNotBlank()) Text(l.color, color = SocialColors.TextMuted, fontSize = 12.sp) },
            trailingContent = {
                IconButton(onClick = {
                    scope.launch {
                        runCatching { account.mail.deleteLabel(l.id) }
                            .onSuccess {
                                onReload()
                                onChanged()
                                onToast("Deleted label ${l.name}")
                            }
                            .onFailure { onToast("Delete failed: ${it.message}") }
                    }
                }) {
                    Icon(Icons.Outlined.Delete, "Delete label")
                }
            },
        )
    }
}

@Composable
private fun OrganizeRulesSection(
    account: SocialAccount,
    scope: CoroutineScope,
    folders: List<MailFolderItem>,
    rules: List<MailRuleItem>,
    onReload: () -> Unit,
    onToast: (String) -> Unit,
) {
    var newRuleName by remember { mutableStateOf("") }
    var newRuleField by remember { mutableStateOf("subject") }
    var newRuleValue by remember { mutableStateOf("") }
    var newRuleFolderId by remember { mutableStateOf("") }
    var newRulePosition by remember { mutableStateOf("0") }

    OutlinedTextField(
        value = newRuleName,
        onValueChange = { newRuleName = it },
        label = { Text("Rule name") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        for (f in listOf("subject", "sender", "domain", "category")) {
            FilterChip(selected = newRuleField == f, onClick = { newRuleField = f }, label = { Text(f) })
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(
            value = newRuleValue,
            onValueChange = { newRuleValue = it },
            label = { Text("Match value") },
            singleLine = true,
            modifier = Modifier.weight(1f),
        )
        OutlinedTextField(
            value = newRulePosition,
            onValueChange = { newRulePosition = it.filter { ch -> ch.isDigit() || ch == '-' } },
            label = { Text("Order") },
            singleLine = true,
            modifier = Modifier.width(80.dp),
        )
    }
    if (folders.isNotEmpty()) {
        Text("Target folder", fontSize = 12.sp, color = SocialColors.TextMuted)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FilterChip(
                selected = newRuleFolderId.isEmpty(),
                onClick = { newRuleFolderId = "" },
                label = { Text("None") },
            )
            for (f in folders) {
                FilterChip(
                    selected = newRuleFolderId == f.id,
                    onClick = { newRuleFolderId = f.id },
                    label = { Text(f.name) },
                )
            }
        }
    }
    Button(
        enabled = newRuleName.trim().isNotEmpty() && newRuleValue.trim().isNotEmpty(),
        onClick = {
            val rule = MailRuleItem(
                name = newRuleName.trim(),
                position = newRulePosition.toIntOrNull() ?: 0,
                enabled = true,
                matchAll = true,
                field = newRuleField,
                value = newRuleValue.trim(),
                folderId = newRuleFolderId,
            )
            scope.launch {
                runCatching { account.mail.saveRule(rule) }
                    .onSuccess {
                        newRuleName = ""
                        newRuleValue = ""
                        onReload()
                        onToast("Saved rule")
                    }
                    .onFailure { onToast("Save rule failed: ${it.message}") }
            }
        },
    ) { Text("Add rule") }

    HorizontalDivider(color = SocialColors.Divider)
    for (r in rules) {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = SocialColors.CardBg),
            headlineContent = { Text("#${r.position} ${r.name}") },
            supportingContent = { Text("${r.field} = ${r.value}", color = SocialColors.TextMuted, fontSize = 12.sp) },
            trailingContent = {
                IconButton(onClick = {
                    scope.launch {
                        runCatching { account.mail.deleteRule(r.id) }
                            .onSuccess {
                                onReload()
                                onToast("Deleted rule")
                            }
                            .onFailure { onToast("Delete failed: ${it.message}") }
                    }
                }) {
                    Icon(Icons.Outlined.Delete, "Delete rule")
                }
            },
        )
    }
}

@Composable
private fun OrganizeRoutingSection(
    account: SocialAccount,
    scope: CoroutineScope,
    folders: List<MailFolderItem>,
    contactRules: List<MailContactRuleItem>,
    routes: List<MailRouteItem>,
    onReload: () -> Unit,
    onToast: (String) -> Unit,
) {
    var newContactAddr by remember { mutableStateOf("") }
    var newContactFolderId by remember { mutableStateOf("") }
    var blockInvites by remember { mutableStateOf(false) }

    Text("Contact rules", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
    OutlinedTextField(
        value = newContactAddr,
        onValueChange = { newContactAddr = it },
        label = { Text("Sender address") },
        placeholder = { Text("sender@server") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = blockInvites, onCheckedChange = { blockInvites = it })
        Text("Block invitations from this sender", fontSize = 13.sp)
    }
    if (folders.isNotEmpty()) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FilterChip(
                selected = newContactFolderId.isEmpty(),
                onClick = { newContactFolderId = "" },
                label = { Text("Default") },
            )
            for (f in folders) {
                FilterChip(
                    selected = newContactFolderId == f.id,
                    onClick = { newContactFolderId = f.id },
                    label = { Text(f.name) },
                )
            }
        }
    }
    Button(
        enabled = newContactAddr.trim().isNotEmpty(),
        onClick = {
            val blocked = if (blockInvites) listOf("invitation") else emptyList()
            scope.launch {
                runCatching { account.mail.setContactRule(newContactAddr.trim(), blocked, newContactFolderId) }
                    .onSuccess {
                        newContactAddr = ""
                        blockInvites = false
                        onReload()
                        onToast("Saved contact rule")
                    }
                    .onFailure { onToast("Failed: ${it.message}") }
            }
        },
    ) { Text("Save contact rule") }
    for (cr in contactRules) {
        val folderName = folders.find { it.id == cr.folderId }?.name ?: "Default"
        ListItem(
            colors = ListItemDefaults.colors(containerColor = SocialColors.CardBg),
            headlineContent = { Text(cr.address) },
            supportingContent = {
                Text(
                    "Folder: $folderName" +
                        if (cr.blockedCategories.isNotEmpty()) " · Blocked: ${cr.blockedCategories.joinToString()}" else "",
                    color = SocialColors.TextMuted,
                    fontSize = 12.sp,
                )
            },
            trailingContent = {
                IconButton(onClick = {
                    scope.launch {
                        runCatching { account.mail.setContactRule(cr.address, emptyList(), "") }
                            .onSuccess {
                                onReload()
                                onToast("Removed contact rule")
                            }
                            .onFailure { onToast("Remove failed: ${it.message}") }
                    }
                }) {
                    Icon(Icons.Outlined.Delete, "Remove contact rule")
                }
            },
        )
    }

    HorizontalDivider(color = SocialColors.Divider)
    Text("Category routing", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
    for (rt in routes) {
        val currentName = folders.find { it.id == rt.folderId }?.name ?: rt.folderId.take(8)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("${rt.category} → $currentName", fontSize = 13.sp)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (f in folders) {
                    FilterChip(
                        selected = rt.folderId == f.id,
                        onClick = {
                            scope.launch {
                                runCatching { account.mail.setRoute(rt.category, f.id) }
                                    .onSuccess {
                                        onReload()
                                        onToast("Routed ${rt.category} to ${f.name}")
                                    }
                                    .onFailure { onToast("Routing failed: ${it.message}") }
                            }
                        },
                        label = { Text(f.name) },
                    )
                }
            }
        }
    }
}
