package net.nosial.socialapp.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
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
import kotlinx.coroutines.launch
import net.nosial.socialapp.model.ActiveCallInfo
import net.nosial.socialapp.model.Conversation
import net.nosial.socialapp.model.IceServerItem
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.theme.SocialColors

@Composable
fun CallSignalingDialog(
    account: SocialAccount,
    chat: Conversation,
    onDismiss: () -> Unit,
    onToast: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var iceServers by remember { mutableStateOf<List<IceServerItem>>(emptyList()) }
    var activeCallId by remember { mutableStateOf<String?>(null) }
    var groupCallInfo by remember { mutableStateOf<ActiveCallInfo?>(null) }
    var includeVideo by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Ready") }
    var error by remember { mutableStateOf<String?>(null) }

    val capabilityNote = remember(account) { account.p2pMediaCapability() }

    LaunchedEffect(account, chat.id) {
        runCatching { account.p2pIceServers() }.onSuccess { iceServers = it }
        if (chat.isGroup) {
            runCatching { account.p2pGetCall(chat.id, "") }.onSuccess {
                groupCallInfo = it
                activeCallId = it?.callId
            }
        }
    }

    val mediaList = if (includeVideo) listOf("audio", "video") else listOf("audio")

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(if (chat.isGroup) "Group call · ${chat.title}" else "Call · ${chat.title}") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                error?.let { Text(it, color = SocialColors.Danger, fontSize = 13.sp) }

                Card(colors = CardDefaults.cardColors(containerColor = SocialColors.CardBg)) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Status: $status", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text("ICE servers discovered: ${iceServers.size}", color = SocialColors.TextMuted, fontSize = 12.sp)
                        activeCallId?.let { Text("Call ID: ${it.take(12)}…", color = SocialColors.TextMuted, fontSize = 12.sp) }
                        groupCallInfo?.let { gc ->
                            Text("Participants (${gc.participants.size}): ${gc.participants.joinToString { it.address }}", fontSize = 12.sp)
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !includeVideo, onClick = { includeVideo = false }, label = { Text("Audio only") })
                    FilterChip(selected = includeVideo, onClick = { includeVideo = true }, label = { Text("Audio + Video") })
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (activeCallId == null) {
                        Button(enabled = !busy, onClick = {
                            busy = true
                            error = null
                            scope.launch {
                                attempt {
                                    if (chat.isGroup) {
                                        val cid = account.p2pJoinGroupCall(chat.id, "", mediaList)
                                        activeCallId = cid
                                        groupCallInfo = account.p2pGetCall(chat.id, cid)
                                        status = "Joined group call"
                                    } else {
                                        val cid = account.p2pRing(chat.id, mediaList)
                                        activeCallId = cid
                                        status = "Ringing…"
                                    }
                                }.onFailure { error = it.message }
                                busy = false
                            }
                        }) { Text(if (chat.isGroup) "Start / Join call" else "Ring") }
                    } else {
                        OutlinedButton(enabled = !busy, onClick = {
                            val cid = activeCallId ?: return@OutlinedButton
                            busy = true
                            error = null
                            scope.launch {
                                attempt {
                                    if (chat.isGroup) {
                                        account.p2pSignalGroup(chat.id, cid, "leave")
                                    } else {
                                        account.p2pSignalDirect(chat.id, cid, "cancel")
                                        runCatching { account.p2pRecordCall(chat.id, cid, "cancelled", 0L, mediaList) }
                                    }
                                    activeCallId = null
                                    status = "Ended"
                                    onToast("Call ended")
                                }.onFailure { error = it.message }
                                busy = false
                            }
                        }) { Text(if (chat.isGroup) "Leave call" else "Cancel / Hang up", color = SocialColors.Danger) }
                    }
                }

                Text(capabilityNote, color = SocialColors.TextMuted, fontSize = 11.5.sp)
            }
        },
        confirmButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Close") } },
    )
}
