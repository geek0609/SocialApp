package net.nosial.socialapp.platform

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

internal actual fun replaceFile(from: File, to: File) {
    Files.move(from.toPath(), to.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
}
