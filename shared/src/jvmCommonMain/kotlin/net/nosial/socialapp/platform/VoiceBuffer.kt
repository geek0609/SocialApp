package net.nosial.socialapp.platform

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Both recorders supply little-endian 16-bit mono PCM. Keep one bounded recording in memory. */
internal suspend fun captureWave(
    stopped: () -> Boolean,
    onSeconds: (Int) -> Unit,
    read: suspend (ByteArray) -> Int,
): ByteArray {
    val data = ByteArrayOutputStream()
    val chunk = ByteArray(VOICE_BYTES_PER_SECOND / 20)
    val limit = VOICE_MAX_SECONDS * VOICE_BYTES_PER_SECOND
    var seconds = 0
    var emptyReads = 0
    while (!stopped() && data.size() < limit) {
        currentCoroutineContext().ensureActive()
        val n = read(chunk)
        if (n == 0) {
            if (stopped()) break
            check(++emptyReads <= 50) { "Microphone input stopped." }
            delay(10)
            continue
        }
        emptyReads = 0
        check(n in 1..chunk.size && n % 2 == 0) { "Microphone input stopped." }
        data.write(chunk, 0, minOf(n, limit - data.size()))
        val elapsed = data.size() / VOICE_BYTES_PER_SECOND
        if (seconds != elapsed) {
            seconds = elapsed
            onSeconds(seconds)
        }
    }
    check(data.size() >= VOICE_BYTES_PER_SECOND / 4) { "Record for at least a quarter second." }
    return ByteBuffer.allocate(44 + data.size()).order(ByteOrder.LITTLE_ENDIAN).apply {
        put("RIFF".toByteArray())
        putInt(36 + data.size())
        put("WAVEfmt ".toByteArray())
        putInt(16)
        putShort(1)
        putShort(1)
        putInt(VOICE_RATE)
        putInt(VOICE_BYTES_PER_SECOND)
        putShort(2)
        putShort(16)
        put("data".toByteArray())
        putInt(data.size())
        put(data.toByteArray())
    }.array()
}
