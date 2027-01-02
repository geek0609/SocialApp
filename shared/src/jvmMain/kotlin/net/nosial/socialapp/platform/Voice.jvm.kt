package net.nosial.socialapp.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.awt.KeyboardFocusManager
import java.beans.PropertyChangeListener
import java.io.ByteArrayInputStream
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.SourceDataLine
import javax.sound.sampled.TargetDataLine
import javax.swing.SwingUtilities

@Composable
internal actual fun rememberMicrophoneRequest(onResult: (Boolean) -> Unit): () -> Unit = { onResult(true) }

@Composable
internal actual fun OnMediaBackground(onStop: () -> Unit) {
    val stop by rememberUpdatedState(onStop)
    DisposableEffect(Unit) {
        val manager = KeyboardFocusManager.getCurrentKeyboardFocusManager()
        val listener = PropertyChangeListener {
            SwingUtilities.invokeLater { if (manager.activeWindow == null) stop() }
        }
        manager.addPropertyChangeListener("activeWindow", listener)
        onDispose { manager.removePropertyChangeListener("activeWindow", listener) }
    }
}

internal actual suspend fun recordVoice(
    stopped: () -> Boolean,
    onSeconds: (Int) -> Unit,
): ByteArray = withContext(Dispatchers.IO) {
    val format = AudioFormat(VOICE_RATE.toFloat(), 16, 1, true, false)
    val info = DataLine.Info(TargetDataLine::class.java, format)
    check(AudioSystem.isLineSupported(info)) { "No compatible microphone was found." }
    (AudioSystem.getLine(info) as TargetDataLine).use { mic ->
        mic.open(format)
        mic.start()
        captureWave(stopped, onSeconds) { chunk ->
            var waits = 0
            while (mic.available() < chunk.size) {
                if (stopped()) return@captureWave 0
                check(mic.isOpen && waits++ < 300) { "Microphone input stopped." }
                delay(10)
            }
            mic.read(chunk, 0, chunk.size)
        }
    }
}

internal actual suspend fun playAudio(bytes: ByteArray) = withContext(Dispatchers.IO) {
    AudioSystem.getAudioInputStream(ByteArrayInputStream(bytes)).use { stream ->
        val info = DataLine.Info(SourceDataLine::class.java, stream.format)
        check(AudioSystem.isLineSupported(info)) { "This audio format is unavailable on this device." }
        (AudioSystem.getLine(info) as SourceDataLine).use { line ->
            line.open(stream.format)
            line.start()
            var finished = false
            try {
                val buffer = ByteArray(4096)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val count = stream.read(buffer)
                    if (count < 0) break
                    if (count > 0) line.write(buffer, 0, count)
                }
                finished = true
                line.drain()
            } finally {
                if (!finished) {
                    ignoreFailure { line.stop() }
                    ignoreFailure { line.flush() }
                }
            }
        }
    }
}
