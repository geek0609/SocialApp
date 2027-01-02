package net.nosial.socialapp.ui.common

import android.media.MediaPlayer
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import net.nosial.socialapp.platform.MemoryMedia
import net.nosial.socialapp.platform.OnMediaBackground
import net.nosial.socialapp.platform.ignoreFailure

@Composable
internal actual fun VideoPlayer(bytes: ByteArray, onError: (String) -> Unit) {
    var player by remember(bytes) { mutableStateOf<MediaPlayer?>(null) }
    var ready by remember(bytes) { mutableStateOf(false) }
    var playing by remember(bytes) { mutableStateOf(false) }
    var ratio by remember(bytes) { mutableStateOf(16f / 9f) }
    val failed = "Could not play this video. Save it to try another player."

    fun release() {
        val active = player
        player = null
        ready = false
        playing = false
        active?.release()
    }

    val callback = remember(bytes) {
        object : SurfaceHolder.Callback {
            override fun surfaceCreated(holder: SurfaceHolder) {
                release()
                runCatching {
                    val active = MediaPlayer()
                    player = active
                    active.setDisplay(holder)
                    active.setDataSource(MemoryMedia(bytes))
                    active.setOnErrorListener { mp, _, _ ->
                        if (player === mp) onError(failed)
                        true
                    }
                    active.setOnVideoSizeChangedListener { mp, width, height ->
                        if (mp === player && width > 0 && height > 0) {
                            ratio = (width.toFloat() / height).coerceIn(0.4f, 2.5f)
                        }
                    }
                    active.setOnCompletionListener { if (it === player) playing = false }
                    active.setOnPreparedListener {
                        if (it === player) ready = true
                    }
                    active.prepareAsync()
                }.onFailure { onError(failed) }
            }

            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = Unit

            override fun surfaceDestroyed(holder: SurfaceHolder) = release()
        }
    }
    var holder by remember { mutableStateOf<SurfaceHolder?>(null) }
    DisposableEffect(callback) {
        onDispose {
            holder?.removeCallback(callback)
            release()
        }
    }
    OnMediaBackground {
        if (playing) ignoreFailure { player?.pause() }
        playing = false
    }
    key(bytes) {
        AndroidView(
            factory = { context ->
                SurfaceView(context).also {
                    holder = it.holder
                    it.holder.addCallback(callback)
                }
            },
            modifier = Modifier.fillMaxWidth().heightIn(max = 300.dp).aspectRatio(ratio),
        )
    }
    Button(
        enabled = ready,
        onClick = {
            runCatching {
                val active = checkNotNull(player)
                if (playing) active.pause() else active.start()
                playing = !playing
            }.onFailure { onError(failed) }
        },
    ) {
        Text(
            if (playing) {
                "Pause"
            } else if (ready) {
                "Play"
            } else {
                "Preparing video…"
            },
        )
    }
}
