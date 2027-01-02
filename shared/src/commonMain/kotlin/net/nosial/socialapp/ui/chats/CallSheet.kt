package net.nosial.socialapp.ui.chats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import net.nosial.socialapp.model.ActiveCallInfo
import net.nosial.socialapp.model.Conversation
import net.nosial.socialapp.model.IceServerItem
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.theme.SocialColors
import net.nosial.socialapp.ui.common.attempt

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
    var busy by remember { mutableStateOf(true) }
    var status by remember { mutableStateOf("Checking availability…") }
    var error by remember { mutableStateOf<String?>(null) }

    val capabilityNote = remember(account) { account.calls.mediaCapability() }

    fun currentMedia(): List<String> = if (includeVideo) listOf("audio", "video") else listOf("audio")

    suspend fun endCall() {
        val cid = activeCallId ?: return
        if (chat.isGroup) {
            account.calls.signalGroup(chat.peer, cid, "leave")
        } else {
            account.calls.signalDirect(chat.id, cid, "cancel")
        }
        activeCallId = null
        status = "Ended"
        if (!chat.isGroup) {
            attempt { account.calls.recordCall(chat.id, cid, "cancelled", 0L, currentMedia()) }
                .onFailure { onToast("Call ended, but history could not be saved") }
        } else {
            groupCallInfo = null
            attempt { account.calls.getCall(chat.peer, "") }.onSuccess { groupCallInfo = it }
        }
    }

    fun finish(close: Boolean) {
        if (busy) return
        if (activeCallId == null) {
            if (close) onDismiss()
            return
        }
        busy = true
        error = null
        scope.launch {
            attempt { endCall() }
                .onSuccess { if (close) onDismiss() else onToast("Call ended") }
                .onFailure { error = it.message ?: "Could not end the call. Try again." }
            busy = false
        }
    }

    LaunchedEffect(account, chat.id) {
        try {
            attempt { account.calls.iceServers() }.onSuccess { iceServers = it }
            if (chat.isGroup) {
                attempt { account.calls.getCall(chat.peer, "") }
                    .onSuccess { groupCallInfo = it }
                    .onFailure { error = it.message }
            }
            status = if (groupCallInfo == null) "Ready" else "Call in progress"
            busy = false
            awaitCancellation()
        } finally {
            withContext(NonCancellable) {
                withTimeoutOrNull(5_000) { runCatching { endCall() } }
            }
        }
    }

    AlertDialog(
        onDismissRequest = { finish(close = true) },
        title = { Text(if (chat.isGroup) "Group call · ${chat.title}" else "Call · ${chat.title}") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                error?.let { Text(it, color = SocialColors.Danger, fontSize = 13.sp) }

                Card(colors = CardDefaults.cardColors(containerColor = SocialColors.CardBg)) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text("Status: $status", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text("ICE servers discovered: ${iceServers.size}", color = SocialColors.TextMuted, fontSize = 12.sp)
                        activeCallId?.let { Text("Call ID: ${it.take(12)}…", color = SocialColors.TextMuted, fontSize = 12.sp) }
                        groupCallInfo?.let { gc ->
                            Text("Participants (${gc.participants.size}): ${gc.participants.joinToString { it.address }}", fontSize = 12.sp)
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        enabled = !busy && activeCallId == null,
                        selected = !includeVideo,
                        onClick = { includeVideo = false },
                        label = { Text("Audio only") },
                    )
                    FilterChip(
                        enabled = !busy && activeCallId == null,
                        selected = includeVideo,
                        onClick = { includeVideo = true },
                        label = { Text("Audio + Video") },
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (activeCallId == null) {
                        Button(enabled = !busy, onClick = {
                            busy = true
                            error = null
                            scope.launch {
                                attempt {
                                    val media = currentMedia()
                                    if (chat.isGroup) {
                                        val current = account.calls.getCall(chat.peer, "")
                                        val cid = account.calls.joinGroupCall(chat.peer, current?.callId.orEmpty(), media)
                                        activeCallId = cid
                                        status = "Joined group call"
                                        groupCallInfo = account.calls.getCall(chat.peer, cid)
                                    } else {
                                        val cid = account.calls.ring(chat.id, media)
                                        activeCallId = cid
                                        status = "Ringing…"
                                    }
                                }.onFailure { error = it.message }
                                busy = false
                            }
                        }) {
                            Text(
                                if (!chat.isGroup) {
                                    "Ring"
                                } else if (groupCallInfo != null) {
                                    "Join call"
                                } else {
                                    "Start call"
                                },
                            )
                        }
                    } else {
                        OutlinedButton(enabled = !busy, onClick = { finish(close = false) }) {
                            Text(if (chat.isGroup) "Leave call" else "Cancel / Hang up", color = SocialColors.Danger)
                        }
                    }
                    if (chat.isGroup) {
                        OutlinedButton(enabled = !busy, onClick = {
                            busy = true
                            error = null
                            scope.launch {
                                attempt { account.calls.getCall(chat.peer, activeCallId.orEmpty()) }
                                    .onSuccess { groupCallInfo = it }
                                    .onFailure { error = it.message }
                                busy = false
                            }
                        }) { Text("Refresh") }
                    }
                }

                Text(capabilityNote, color = SocialColors.TextMuted, fontSize = 11.5.sp)
            }
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = { finish(close = true) }) {
                Text(if (activeCallId == null) "Close" else "End and close")
            }
        },
    )
}
