package net.nosial.socialapp.ui.contacts

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import net.nosial.socialapp.model.ContactAccess
import net.nosial.socialapp.model.ContactInvite
import net.nosial.socialapp.model.ContactItem
import net.nosial.socialapp.model.ContactList
import net.nosial.socialapp.model.ContactRequestItem
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.ui.common.PassphraseField
import net.nosial.socialapp.ui.common.attempt
import net.nosial.socialapp.ui.common.pickFile
import net.nosial.socialapp.ui.common.saveFile

private enum class Panel(val title: String) {
    Groups("Contact groups"),
    Links("Invitation links"),
    Requests("Contact requests"),
    Import("Import card"),
    Export("Export card"),
    Access("Identity and access"),
}

@Composable
internal fun ContactTools(
    account: SocialAccount,
    contacts: List<ContactItem>,
    selected: ContactList?,
    select: (ContactList?) -> Unit,
    reload: () -> Unit,
) {
    var panel by remember(account) { mutableStateOf<Panel?>(null) }
    var problem by remember(account) { mutableStateOf("") }
    LaunchedEffect(account) {
        problem = runCatching { account.contacts.relationshipsProblem() }.getOrDefault("")
    }
    Column {
        if (problem.isNotBlank()) {
            Text(
                "Identity / relationship warning: $problem",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
            )
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp)) {
            if (selected != null) TextButton(onClick = { select(null) }) { Text("${selected.name} ×") }
            TextButton(onClick = { panel = Panel.Requests }) { Text("Requests") }
            TextButton(onClick = { panel = Panel.Groups }) { Text("Groups") }
            TextButton(onClick = { panel = Panel.Links }) { Text("Invite links") }
            TextButton(onClick = { panel = Panel.Import }) { Text("Import card") }
        }
    }
    panel?.let {
        ContactDialog(account, it, contacts, null, select, reload) { panel = null }
    }
}

@Composable
internal fun ContactActions(account: SocialAccount, contact: ContactItem, reload: () -> Unit) {
    var panel by remember(account, contact.address) { mutableStateOf<Panel?>(null) }
    TextButton(onClick = { panel = Panel.Access }) { Text("Review") }
    panel?.let {
        ContactDialog(account, it, emptyList(), contact, {}, reload, { panel = Panel.Export }) { panel = null }
    }
}

@Composable
private fun ContactDialog(
    account: SocialAccount,
    panel: Panel,
    contacts: List<ContactItem>,
    contact: ContactItem?,
    select: (ContactList?) -> Unit,
    reload: () -> Unit,
    export: () -> Unit = {},
    close: () -> Unit,
) = key(account, panel, contact?.address) {
    val scope = rememberCoroutineScope()
    val password = remember { TextFieldState() }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var lists by remember { mutableStateOf(emptyList<ContactList>()) }
    var editing by remember { mutableStateOf<ContactList?>(null) }
    var links by remember { mutableStateOf(emptyList<ContactInvite>()) }
    var requests by remember { mutableStateOf(emptyList<ContactRequestItem>()) }
    var link by remember { mutableStateOf("") }
    var peer by remember { mutableStateOf<String?>(null) }
    var access by remember { mutableStateOf<ContactAccess?>(null) }
    var confirm by remember { mutableStateOf<String?>(null) }

    fun runAction(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        notice = null
        scope.launch {
            try {
                attempt { action() }.onFailure { error = it.message ?: "Operation failed." }
            } finally {
                busy = false
            }
        }
    }

    suspend fun refresh() {
        when (panel) {
            Panel.Groups -> lists = account.contacts.lists().sortedBy { it.name.lowercase() }
            Panel.Links -> links = account.contacts.invites()
            Panel.Requests -> requests = account.contacts.requests()
            Panel.Access -> {
                access = null
                access = account.contacts.access(requireNotNull(contact).address)
            }
            else -> Unit
        }
    }
    LaunchedEffect(Unit) { runAction { refresh() } }
    AlertDialog(
        onDismissRequest = { if (!busy) close() },
        title = { Text(panel.title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error)
                    if (panel != Panel.Import && panel != Panel.Export) {
                        TextButton(enabled = !busy, onClick = { runAction { refresh() } }) { Text("Refresh") }
                    }
                }
                notice?.let { Text(it) }
                when (panel) {
                    Panel.Groups -> {
                        val draft = editing
                        if (draft == null) {
                            for (list in lists) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    TextButton(modifier = Modifier.weight(1f), onClick = {
                                        select(list)
                                        close()
                                    }) {
                                        Text("${list.name} (${list.members.size})")
                                    }
                                    TextButton(onClick = { editing = list }) { Text("Edit") }
                                }
                            }
                            OutlinedButton(enabled = !busy, onClick = { editing = ContactList("", "", emptyList()) }) {
                                Text("New group")
                            }
                        } else {
                            OutlinedTextField(
                                draft.name, { editing = draft.copy(name = it) },
                                label = { Text("Group name") }, singleLine = true, enabled = !busy,
                            )
                            for (person in contacts) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(person.address in draft.members, enabled = !busy, onCheckedChange = {
                                        editing = draft.copy(members = if (it) draft.members + person.address else draft.members - person.address)
                                    })
                                    Text(person.address)
                                }
                            }
                            Button(enabled = !busy && draft.name.isNotBlank(), onClick = {
                                runAction {
                                    account.contacts.saveList(draft)
                                    editing = null
                                    select(null)
                                    refresh()
                                }
                            }) { Text("Save group") }
                            if (draft.id.isNotEmpty()) {
                                TextButton(enabled = !busy, onClick = {
                                    if (confirm != draft.id) {
                                        confirm = draft.id
                                    } else {
                                        runAction {
                                            account.contacts.deleteList(draft.id)
                                            select(null)
                                            editing = null
                                            refresh()
                                        }
                                    }
                                }) { Text(if (confirm == draft.id) "Confirm group deletion" else "Delete group") }
                            }
                        }
                    }
                    Panel.Links -> {
                        Text("Anyone with a link can reach you. Select a link to copy it.")
                        for (invite in links) {
                            SelectionContainer { Text(invite.link, style = MaterialTheme.typography.bodySmall) }
                            TextButton(enabled = !busy, onClick = {
                                runAction {
                                    account.contacts.revokeInvite(invite.id)
                                    refresh()
                                }
                            }) { Text("Revoke link") }
                        }
                        OutlinedButton(enabled = !busy, onClick = {
                            runAction {
                                account.contacts.createInvite()
                                refresh()
                            }
                        }) { Text("Create link") }
                        HorizontalDivider()
                        OutlinedTextField(link, {
                            link = it
                            peer = null
                        }, enabled = !busy, label = { Text("Paste invitation") })
                        val address = peer
                        if (address != null) Text("Save this invitation and look up $address?")
                        Button(enabled = !busy && link.isNotBlank(), onClick = {
                            runAction {
                                if (address == null) {
                                    peer = account.contacts.inviteAddress(link)
                                } else {
                                    account.contacts.openInvite(link)
                                    reload()
                                    link = ""
                                    peer = null
                                    notice = "Opened invitation from $address"
                                }
                            }
                        }) { Text(if (address == null) "Review link" else "Accept invitation") }
                    }
                    Panel.Requests -> {
                        if (requests.isEmpty()) {
                            Text("No pending contact requests.")
                        } else {
                            for (req in requests) {
                                HorizontalDivider()
                                Text(req.from, style = MaterialTheme.typography.titleSmall)
                                if (req.note.isNotBlank()) Text(req.note, style = MaterialTheme.typography.bodySmall)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(enabled = !busy, onClick = {
                                        runAction {
                                            account.contacts.answerRequest(req.id, true)
                                            reload()
                                            refresh()
                                            notice = "Accepted ${req.from}"
                                        }
                                    }) { Text("Accept") }
                                    OutlinedButton(enabled = !busy, onClick = {
                                        runAction {
                                            account.contacts.answerRequest(req.id, false)
                                            refresh()
                                            notice = "Declined ${req.from}"
                                        }
                                    }) { Text("Decline") }
                                }
                            }
                        }
                    }
                    Panel.Access -> {
                        val person = requireNotNull(contact)
                        Text(person.address)
                        access?.let { info ->
                            if (info.conflict.isNotBlank()) {
                                Text("Verification warning: ${info.conflict}", color = MaterialTheme.colorScheme.error)
                            }
                            if (info.compromisedSessions > 0) {
                                Text(
                                    "${info.compromisedSessions} compromised session(s) recorded on this account.",
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                            if (info.deleted) {
                                Text("This account was deleted.", color = MaterialTheme.colorScheme.error)
                            } else if (info.replaced) {
                                Text("A different account now holds this address. Review before accepting.", color = MaterialTheme.colorScheme.error)
                            } else if (info.keyChanged) {
                                Text("Account key changed! Verify out-of-band before trusting.", color = MaterialTheme.colorScheme.error)
                                if (info.newFingerprint.isNotBlank()) {
                                    Text("New fingerprint:")
                                    SelectionContainer { Text(info.newFingerprint.chunked(8).joinToString(" ")) }
                                }
                            }
                            if (info.keyChanged || info.replaced) {
                                Button(enabled = !busy, onClick = {
                                    runAction {
                                        account.contacts.acceptKeyChange(person.address)
                                        reload()
                                        refresh()
                                        notice = "Accepted updated identity"
                                    }
                                }) { Text("Accept new identity") }
                            }
                            if (info.gone) {
                                Text("This identity was replaced or deleted.")
                            } else {
                                Text("Compare this account fingerprint with your contact before trusting them.")
                                SelectionContainer { Text(info.fingerprint.chunked(8).joinToString(" ")) }
                                if (info.currentAddress.isNotBlank() && info.currentAddress != person.address) {
                                    Text("Moved to: ${info.currentAddress}")
                                }
                                if (info.previousAddresses.isNotEmpty()) Text("Former addresses: ${info.previousAddresses.joinToString()}")
                                Text("Grant from contact: ${info.received}")
                                if (!person.blocked && !info.keyChanged && !info.replaced) {
                                    Text(
                                        if (person.verified) {
                                            "Marking as known keeps basic reach access."
                                        } else {
                                            "Trust grants this person contact and reach access."
                                        },
                                    )
                                    Button(enabled = !busy, onClick = {
                                        runAction {
                                            account.contacts.setTrust(person.address, !person.verified)
                                            reload()
                                            refresh()
                                        }
                                    }) { Text(if (person.verified) "Mark as known" else "Trust contact") }
                                }
                                TextButton(enabled = !busy, onClick = export) { Text("Export card") }
                            }
                            Text("Access you granted: ${info.issued.joinToString().ifEmpty { "None" }}")
                            if (info.issued.isNotEmpty()) {
                                TextButton(enabled = !busy, onClick = {
                                    runAction {
                                        account.contacts.revokeGrant(person.address)
                                        refresh()
                                    }
                                }) { Text("Revoke access") }
                            }
                        }
                    }
                    Panel.Import, Panel.Export -> {
                        val importing = panel == Panel.Import
                        Text(
                            if (importing) {
                                "The card will be checked against the account history before saving."
                            } else {
                                "Share the account key and address for ${contact?.address}. Leave the passphrase empty for an unlocked card."
                            },
                        )
                        PassphraseField(password, "Card passphrase (optional)", enabled = !busy)
                        Button(enabled = !busy, onClick = {
                            runAction {
                                if (importing) {
                                    val file = pickFile("Choose contact card") { error = it }
                                    if (file != null) {
                                        val address = account.contacts.importCard(file.bytes, password.text.toString())
                                        notice = "Imported $address"
                                        reload()
                                    }
                                } else {
                                    val bytes = account.contacts.exportCard(requireNotNull(contact).address, password.text.toString())
                                    if (saveFile("contact.sbox", bytes) { error = it } != null) notice = "Card saved"
                                }
                            }
                        }) { Text(if (importing) "Choose card" else "Save card") }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = close) { Text("Close") } },
    )
}
