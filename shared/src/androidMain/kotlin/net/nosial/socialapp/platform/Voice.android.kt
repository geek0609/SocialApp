package net.nosial.socialapp.platform

import android.Manifest
import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaDataSource
import android.media.MediaPlayer
import android.media.MediaRecorder
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

@Composable
internal actual fun rememberMicrophoneRequest(onResult: (Boolean) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission(), onResult)
    return { launcher.launch(Manifest.permission.RECORD_AUDIO) }
}

@Composable
internal actual fun OnMediaBackground(onStop: () -> Unit) {
    val activity = LocalActivity.current as? ComponentActivity ?: return
    val stop by rememberUpdatedState(onStop)
    DisposableEffect(activity) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) stop()
        }
        activity.lifecycle.addObserver(observer)
        onDispose { activity.lifecycle.removeObserver(observer) }
    }
}

@SuppressLint("MissingPermission")
internal actual suspend fun recordVoice(
    stopped: () -> Boolean,
    onSeconds: (Int) -> Unit,
): ByteArray = withContext(Dispatchers.IO) {
    val mono = AudioFormat.CHANNEL_IN_MONO
    val pcm = AudioFormat.ENCODING_PCM_16BIT
    val minSize = AudioRecord.getMinBufferSize(VOICE_RATE, mono, pcm)
    check(minSize > 0) { "This microphone cannot record at 16 kHz." }
    val mic = AudioRecord(MediaRecorder.AudioSource.MIC, VOICE_RATE, mono, pcm, maxOf(minSize, 8192))
    try {
        check(mic.state == AudioRecord.STATE_INITIALIZED) { "Could not open the microphone." }
        mic.startRecording()
        check(mic.recordingState == AudioRecord.RECORDSTATE_RECORDING) { "Microphone is busy." }
        captureWave(stopped, onSeconds) { buffer -> mic.read(buffer, 0, buffer.size) }
    } finally {
        if (mic.recordingState == AudioRecord.RECORDSTATE_RECORDING) ignoreFailure { mic.stop() }
        mic.release()
    }
}

internal class MemoryMedia(private val bytes: ByteArray) : MediaDataSource() {
    override fun getSize() = bytes.size.toLong()

    override fun close() = Unit

    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (size == 0) return 0
        if (position < 0 || position >= bytes.size) return -1
        val start = position.toInt()
        val n = minOf(size, bytes.size - start)
        bytes.copyInto(buffer, offset, start, start + n)
        return n
    }
}

internal actual suspend fun playAudio(bytes: ByteArray) = withContext(Dispatchers.IO) {
    val player = MediaPlayer()
    try {
        player.setDataSource(MemoryMedia(bytes))
        player.prepare()
        player.start()
        while (player.isPlaying) {
            currentCoroutineContext().ensureActive()
            delay(100)
        }
    } finally {
        ignoreFailure { if (player.isPlaying) player.stop() }
        player.release()
    }
}
