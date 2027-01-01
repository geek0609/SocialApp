package net.nosial.socialapp.platform

import androidx.compose.runtime.Composable

internal const val VOICE_RATE = 16_000
internal const val VOICE_BYTES_PER_SECOND = VOICE_RATE * 2
internal const val VOICE_MAX_SECONDS = 120

@Composable
internal expect fun rememberMicrophoneRequest(onResult: (Boolean) -> Unit): () -> Unit

@Composable
internal expect fun OnMediaBackground(onStop: () -> Unit)

internal expect suspend fun recordVoice(
    stopped: () -> Boolean,
    onSeconds: (Int) -> Unit,
): ByteArray

internal expect suspend fun playAudio(bytes: ByteArray)
