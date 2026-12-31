package net.nosial.socialapp.platform

import java.io.ByteArrayOutputStream
import java.io.InputStream

/** Reads a picked file, stopping at [MAX_FILE_SIZE] instead of running out of memory. */
internal fun InputStream.readPicked(): ByteArray {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(64 * 1024)
    while (true) {
        val count = read(buffer)
        if (count < 0) return out.toByteArray()
        check(out.size() + count <= MAX_FILE_SIZE) { "Files over 64 MB are not supported yet." }
        out.write(buffer, 0, count)
    }
}
