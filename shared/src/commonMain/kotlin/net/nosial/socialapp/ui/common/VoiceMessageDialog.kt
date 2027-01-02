package net.nosial.socialapp.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import net.nosial.socialapp.platform.OnMediaBackground
import net.nosial.socialapp.platform.VOICE_MAX_SECONDS
import net.nosial.socialapp.platform.playAudio
import net.nosial.socialapp.platform.recordVoice
import net.nosial.socialapp.platform.rememberMicrophoneRequest
import net.nosial.socialapp.theme.SocialColors

@Composable
internal fun VoiceMessageDialog(
    recipient: String,
    onDismiss: () -> Unit,
    onSend: suspend (ByteArray) -> Unit,
    capture: suspend (() -> Boolean, (Int) -> Unit) -> ByteArray = ::recordVoice,
    play: suspend (ByteArray) -> Unit = ::playAudio,
) {
    val scope = rememberCoroutineScope()
    var recording by remember { mutableStateOf(false) }
    var stopping by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    var elapsed by remember { mutableStateOf(0) }
    var wave by remember { mutableStateOf<ByteArray?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val request = rememberMicrophoneRequest { granted ->
        if (granted) {
            error = null
            elapsed = 0
            stopping = false
            recording = true
        } else {
            error = "Allow microphone access to record a voice message."
        }
    }

    OnMediaBackground {
        if (recording) stopping = true
        playing = false
    }

    LaunchedEffect(recording) {
        if (recording) {
            attempt { capture({ stopping }) { elapsed = it } }
                .onSuccess { wave = it }
                .onFailure { error = it.message ?: "Could not record audio." }
            recording = false
        }
    }

    LaunchedEffect(playing) {
        if (playing) {
            wave?.let { attempt { play(it) }.onFailure { error = "Could not play this recording." } }
            playing = false
        }
    }

    AlertDialog(
        onDismissRequest = { if (!sending) onDismiss() },
        title = { Text("Voice message") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("To $recipient")
                if (sending) LinearProgressIndicator()
                if (recording || wave != null) {
                    Text(if (recording) "Recording · $elapsed s" else "Recorded · ${elapsed.coerceAtLeast(1)} s")
                    LinearProgressIndicator(progress = { elapsed.toFloat() / VOICE_MAX_SECONDS })
                } else {
                    Text("Record up to two minutes. Listen before sending or discard the recording.")
                }
                if (wave != null && !sending) {
                    TextButton(onClick = {
                        error = null
                        playing = !playing
                    }) {
                        Text(if (playing) "Stop playback" else "Listen")
                    }
                }
                error?.let { Text(it, color = SocialColors.Danger) }
            }
        },
        confirmButton = {
            val ready = wave
            when {
                recording -> Button(enabled = !stopping, onClick = { stopping = true }) { Text("Stop recording") }
                ready == null -> Button(onClick = request) { Text("Start recording") }
                else -> Button(enabled = !sending, onClick = {
                    playing = false
                    sending = true
                    error = null
                    scope.launch {
                        attempt { onSend(ready) }
                            .onSuccess { onDismiss() }
                            .onFailure { error = it.message ?: "Could not send this recording." }
                        sending = false
                    }
                }) { Text("Send voice message") }
            }
        },
        dismissButton = {
            TextButton(enabled = !sending, onClick = onDismiss) {
                Text(if (wave != null || recording) "Discard" else "Cancel")
            }
        },
    )
}
