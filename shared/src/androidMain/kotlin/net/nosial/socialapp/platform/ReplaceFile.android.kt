package net.nosial.socialapp.platform

import android.system.Os
import java.io.File

internal actual fun replaceFile(from: File, to: File) = Os.rename(from.path, to.path)
