package net.nosial.socialapp.ui.common

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.model.SpaceRoleInfo
import net.nosial.socialapp.theme.SocialColors

@Composable
fun CreateSpaceOptionsDialog(
    title: String,
    handleLabel: String,
    handleHint: String,
    nameHint: String,
    onDismiss: () -> Unit,
    onCreate: (domain: String, slug: String, name: String, description: String, privateSpace: Boolean) -> Unit,
) {
    var domain by remember { mutableStateOf("") }
    var slug by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var privateSpace by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = privateSpace, onCheckedChange = { privateSpace = it })
                    Text("Private (encrypted, invite-only)", fontSize = 13.sp)
                }
                if (!privateSpace) {
                    OutlinedTextField(
                        value = slug,
                        onValueChange = { slug = it },
                        label = { Text(handleLabel) },
                        placeholder = { Text(handleHint) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Display name") },
                    placeholder = { Text(nameHint) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text("Description (optional)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = domain,
                    onValueChange = { domain = it },
                    label = { Text("Host server (optional)") },
                    placeholder = { Text("Leave blank for your home server") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                enabled = name.trim().isNotEmpty() && (privateSpace || slug.trim().isNotEmpty()),
                onClick = { onCreate(domain.trim(), slug.trim(), name.trim(), desc.trim(), privateSpace) },
            ) { Text("Create") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun SpaceManagementDialog(
    account: SocialAccount,
    address: String,
    isGroup: Boolean,
    onDeleted: () -> Unit,
    onDismiss: () -> Unit,
    onToast: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var info by remember { mutableStateOf<SpaceRoleInfo?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var section by remember { mutableStateOf("Members") }

    var inviteAddr by remember { mutableStateOf("") }
    var inviteRole by remember { mutableStateOf("member") }
    var topic by remember { mutableStateOf("") }
    var rules by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf(false) }

    fun reload() {
        busy = true
        error = null
        scope.launch {
            attempt {
                if (isGroup) account.spaces.groupRoleInfo(address) else account.spaces.boardRoleInfo(address)
            }.onSuccess { loaded ->
                info = loaded
                topic = loaded.topic
                rules = loaded.rules
            }.onFailure { e ->
                error = e.message ?: "Could not load space permissions."
            }
            busy = false
        }
    }

    LaunchedEffect(account, address) { reload() }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(if (isGroup) "Manage group" else "Manage board") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 500.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                error?.let {
                    Text(it, color = SocialColors.Danger, fontSize = 13.sp)
                    if (info == null) {
                        OutlinedButton(enabled = !busy, onClick = { reload() }) { Text("Retry") }
                    }
                }

                info?.let { roleInfo ->
                    Text(
                        "${roleInfo.address} · Role: ${roleInfo.myRole}" +
                            if (roleInfo.isPrivate) " · Private" else " · Public",
                        color = SocialColors.TextMuted,
                        fontSize = 12.sp,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        for (tab in listOf("Members", "Invites & Requests", "Settings")) {
                            FilterChip(selected = section == tab, onClick = { section = tab }, label = { Text(tab) })
                        }
                    }

                    when (section) {
                        "Members" -> {
                            for (m in roleInfo.members) {
                                ListItem(
                                    colors = ListItemDefaults.colors(containerColor = SocialColors.CardBg),
                                    headlineContent = { Text(m.address, fontSize = 13.sp) },
                                    supportingContent = {
                                        Text(
                                            buildString {
                                                append(m.role)
                                                if (m.banned) append(" · banned")
                                                if (m.muted) append(" · muted")
                                            },
                                            color = SocialColors.TextMuted,
                                            fontSize = 11.sp,
                                        )
                                    },
                                    trailingContent = {
                                        Row {
                                            if (roleInfo.canPromote && m.role != "owner") {
                                                val nextRole = if (m.role == "admin") "member" else "admin"
                                                TextButton(enabled = !busy, onClick = {
                                                    scope.launch {
                                                        busy = true
                                                        attempt {
                                                            if (isGroup) {
                                                                account.spaces.setGroupMemberRole(address, m.address, nextRole)
                                                            } else {
                                                                account.spaces.setBoardMemberRole(address, m.address, nextRole)
                                                            }
                                                        }.onSuccess {
                                                            onToast("Updated ${m.address} to $nextRole")
                                                            reload()
                                                        }.onFailure {
                                                            error = it.message
                                                            busy = false
                                                        }
                                                    }
                                                }) { Text(if (m.role == "admin") "Demote" else "Promote") }
                                            }
                                            if (roleInfo.canBan && m.role != "owner") {
                                                val banAct = if (m.banned) "unban" else "ban"
                                                TextButton(enabled = !busy, onClick = {
                                                    scope.launch {
                                                        busy = true
                                                        attempt {
                                                            if (isGroup) {
                                                                account.spaces.moderateGroupMember(address, m.address, banAct)
                                                            } else {
                                                                account.spaces.moderateBoardMember(address, m.address, banAct)
                                                            }
                                                        }.onSuccess {
                                                            onToast("${banAct.replaceFirstChar { it.uppercase() }}ned ${m.address}")
                                                            reload()
                                                        }.onFailure {
                                                            error = it.message
                                                            busy = false
                                                        }
                                                    }
                                                }) { Text(if (m.banned) "Unban" else "Ban", color = SocialColors.Danger) }
                                            }
                                        }
                                    },
                                )
                            }
                        }

                        "Invites & Requests" -> {
                            if (roleInfo.canMembers || roleInfo.canPromote) {
                                OutlinedTextField(
                                    value = inviteAddr,
                                    onValueChange = { inviteAddr = it },
                                    label = { Text("Invite address") },
                                    placeholder = { Text("user@server") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilterChip(selected = inviteRole == "member", onClick = { inviteRole = "member" }, label = { Text("Member") })
                                    FilterChip(selected = inviteRole == "admin", onClick = { inviteRole = "admin" }, label = { Text("Moderator") })
                                }
                                Button(
                                    enabled = !busy && inviteAddr.trim().isNotEmpty(),
                                    onClick = {
                                        val peer = inviteAddr.trim()
                                        scope.launch {
                                            busy = true
                                            attempt {
                                                if (isGroup) {
                                                    account.spaces.inviteToGroup(address, peer, inviteRole)
                                                } else {
                                                    account.spaces.inviteToBoard(address, peer, inviteRole)
                                                }
                                            }.onSuccess {
                                                inviteAddr = ""
                                                onToast("Invited $peer")
                                                reload()
                                            }.onFailure {
                                                error = it.message
                                                busy = false
                                            }
                                        }
                                    },
                                ) { Text("Send invitation") }
                            } else {
                                Text("You do not have permission to invite members.", color = SocialColors.TextMuted, fontSize = 13.sp)
                            }

                            if (isGroup && roleInfo.joinRequests.isNotEmpty()) {
                                HorizontalDivider(color = SocialColors.Divider)
                                Text("Pending join requests", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                for (jr in roleInfo.joinRequests) {
                                    ListItem(
                                        colors = ListItemDefaults.colors(containerColor = SocialColors.CardBg),
                                        headlineContent = { Text(jr.address) },
                                        supportingContent = { if (jr.note.isNotBlank()) Text(jr.note, fontSize = 12.sp) },
                                        trailingContent = {
                                            Row {
                                                TextButton(enabled = !busy, onClick = {
                                                    scope.launch {
                                                        busy = true
                                                        attempt { account.spaces.answerGroupJoinRequest(address, jr.address, true) }
                                                            .onSuccess {
                                                                onToast("Approved ${jr.address}")
                                                                reload()
                                                            }
                                                            .onFailure {
                                                                error = it.message
                                                                busy = false
                                                            }
                                                    }
                                                }) { Text("Approve") }
                                                TextButton(enabled = !busy, onClick = {
                                                    scope.launch {
                                                        busy = true
                                                        attempt { account.spaces.answerGroupJoinRequest(address, jr.address, false) }
                                                            .onSuccess {
                                                                onToast("Rejected ${jr.address}")
                                                                reload()
                                                            }
                                                            .onFailure {
                                                                error = it.message
                                                                busy = false
                                                            }
                                                    }
                                                }) { Text("Reject", color = SocialColors.Danger) }
                                            }
                                        },
                                    )
                                }
                            }
                        }

                        "Settings" -> {
                            if (roleInfo.canSettings) {
                                OutlinedTextField(
                                    value = topic,
                                    onValueChange = { topic = it },
                                    label = { Text("Topic") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                OutlinedTextField(
                                    value = rules,
                                    onValueChange = { rules = it },
                                    label = { Text("Rules") },
                                    minLines = 2,
                                    maxLines = 4,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(enabled = !busy, onClick = {
                                        scope.launch {
                                            busy = true
                                            attempt {
                                                if (isGroup) {
                                                    account.spaces.setGroupProperty(address, "topic", topic)
                                                    account.spaces.setGroupProperty(address, "rules", rules)
                                                } else {
                                                    account.spaces.setBoardProperty(address, "topic", topic)
                                                    account.spaces.setBoardProperty(address, "rules", rules)
                                                }
                                            }.onSuccess {
                                                onToast("Saved settings")
                                                reload()
                                            }.onFailure {
                                                error = it.message
                                                busy = false
                                            }
                                        }
                                    }) { Text("Save settings") }
                                    OutlinedButton(enabled = !busy, onClick = {
                                        scope.launch {
                                            val file = pickFile("Choose picture") { error = it } ?: return@launch
                                            busy = true
                                            attempt {
                                                if (isGroup) {
                                                    account.spaces.setGroupPicture(address, file.bytes)
                                                } else {
                                                    account.spaces.setBoardPicture(address, file.bytes)
                                                }
                                            }.onSuccess {
                                                onToast("Updated picture")
                                                reload()
                                            }.onFailure {
                                                error = it.message
                                                busy = false
                                            }
                                        }
                                    }) { Text("Set picture") }
                                }
                            } else {
                                if (roleInfo.topic.isNotBlank()) Text("Topic: ${roleInfo.topic}", fontSize = 13.sp)
                                if (roleInfo.rules.isNotBlank()) Text("Rules: ${roleInfo.rules}", fontSize = 13.sp)
                                Text("Only owners and authorized moderators can edit settings.", color = SocialColors.TextMuted, fontSize = 12.sp)
                            }

                            if (roleInfo.myRole == "owner") {
                                HorizontalDivider(color = SocialColors.Divider)
                                OutlinedButton(enabled = !busy, onClick = {
                                    if (!confirmDelete) {
                                        confirmDelete = true
                                    } else {
                                        scope.launch {
                                            busy = true
                                            attempt {
                                                if (isGroup) account.spaces.deleteGroup(address) else account.spaces.deleteBoard(address)
                                            }.onSuccess {
                                                onToast(if (isGroup) "Group deleted" else "Board deleted")
                                                onDeleted()
                                                onDismiss()
                                            }.onFailure {
                                                error = it.message
                                                busy = false
                                            }
                                        }
                                    }
                                }) {
                                    Text(
                                        if (confirmDelete) {
                                            "Confirm permanent deletion"
                                        } else if (isGroup) {
                                            "Delete group"
                                        } else {
                                            "Delete board"
                                        },
                                        color = SocialColors.Danger,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Close") } },
    )
}
