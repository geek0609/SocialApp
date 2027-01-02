package net.nosial.socialapp

import kotlinx.coroutines.runBlocking
import net.nosial.socialapp.platform.VOICE_MAX_SECONDS
import net.nosial.socialapp.platform.VOICE_RATE
import net.nosial.socialapp.platform.captureWave
import net.nosial.socialapp.ui.common.videoSuffix
import java.io.ByteArrayInputStream
import javax.sound.sampled.AudioSystem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails

class VoiceBufferTest {
    @Test
    fun externalPlaybackUsesRecognizedContainersOnly() {
        assertEquals(null, videoSuffix(byteArrayOf()))
        assertEquals(null, videoSuffix("not a video file".encodeToByteArray()))
        assertEquals(".mp4", videoSuffix("0000ftypisom".encodeToByteArray()))
        assertEquals(".mov", videoSuffix("0000ftypqt  ".encodeToByteArray()))
        assertEquals(".avi", videoSuffix("RIFF0000AVI ".encodeToByteArray()))
        assertEquals(
            ".webm",
            videoSuffix(byteArrayOf(0x1a, 0x45, 0xdf.toByte(), 0xa3.toByte()) + "00000000webm".encodeToByteArray()),
        )
        assertEquals(
            ".mkv",
            videoSuffix(byteArrayOf(0x1a, 0x45, 0xdf.toByte(), 0xa3.toByte()) + "00000000matr".encodeToByteArray()),
        )
    }

    @Test
    fun toleratesTransientZeroByteReads() = runBlocking {
        var calls = 0
        val wave = captureWave({ calls >= 10 }, {}) { buf ->
            calls++
            if (calls <= 2) 0 else buf.size
        }
        assertEquals(true, wave.size > 44)
    }

    @Test
    fun limitsAndEncodesPcm() = runBlocking {
        var time = 0
        val wave = captureWave({ false }, { time = it }) { it.size }
        assertEquals(VOICE_MAX_SECONDS, time)
        AudioSystem.getAudioInputStream(ByteArrayInputStream(wave)).use {
            assertEquals(1, it.format.channels)
            assertEquals(VOICE_RATE.toFloat(), it.format.sampleRate)
            assertEquals(16, it.format.sampleSizeInBits)
            assertEquals(VOICE_RATE.toLong() * VOICE_MAX_SECONDS, it.frameLength)
        }
    }

    @Test
    fun rejectsShortOrFailedCapture() = runBlocking {
        assertFails { captureWave({ true }, {}) { it.size } }
        assertFails { captureWave({ false }, {}) { -1 } }
        Unit
    }
}
