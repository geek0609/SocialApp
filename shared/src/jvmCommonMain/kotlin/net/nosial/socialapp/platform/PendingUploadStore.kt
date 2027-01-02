package net.nosial.socialapp.platform

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Properties

actual object PendingUploadStore {
    private const val STORE_FILE = "pending-uploads.properties"
    private const val COPIES_DIR = "pending-uploads"
    private val lock = Any()

    private fun storeFile(accountDirectory: String): File = File(accountDirectory, STORE_FILE)

    private fun copiesDir(accountDirectory: String): File = File(accountDirectory, COPIES_DIR)

    private fun entryKey(host: String, id: String): String =
        "${host.trim().lowercase().replace('|', '_')}|${id.trim()}"

    private fun readProps(file: File): Properties {
        val props = Properties()
        if (file.isFile) {
            ignoreFailure(tag = "pending-uploads-read", category = DiagCategory.Transfer) {
                FileInputStream(file).use(props::load)
            }
        }
        return props
    }

    private fun writeProps(accountDirectory: String, props: Properties) {
        val dir = File(accountDirectory).apply { mkdirs() }
        val target = storeFile(accountDirectory)
        val tmp = File.createTempFile("pending-uploads-", ".tmp", dir)
        try {
            FileOutputStream(tmp).use { out ->
                props.store(out, "SocialApp pending Drive uploads")
                out.fd.sync()
            }
            try {
                Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            } catch (_: Throwable) {
                Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            tmp.delete()
        }
    }

    actual fun list(accountDirectory: String): List<PendingUploadRecord> = synchronized(lock) {
        val props = readProps(storeFile(accountDirectory))
        val keys = props.stringPropertyNames()
            .filter { it.startsWith("up.") && it.endsWith(".name") }
            .map { it.removePrefix("up.").removeSuffix(".name") }
            .sorted()
        keys.mapNotNull { k ->
            val parts = k.split('|', limit = 2)
            if (parts.size != 2) return@mapNotNull null
            val name = props.getProperty("up.$k.name").orEmpty()
            val path = props.getProperty("up.$k.path").orEmpty()
            val size = props.getProperty("up.$k.size")?.toLongOrNull() ?: return@mapNotNull null
            if (name.isBlank() || path.isBlank() || size <= 0L) return@mapNotNull null
            PendingUploadRecord(
                host = parts[0],
                id = parts[1],
                name = name,
                size = size,
                folderId = props.getProperty("up.$k.folder").orEmpty(),
                sourcePath = path,
                persistedCopy = props.getProperty("up.$k.copy") == "true",
                createdAtMs = props.getProperty("up.$k.created")?.toLongOrNull() ?: 0L,
            )
        }
    }

    actual fun save(accountDirectory: String, record: PendingUploadRecord) {
        synchronized(lock) {
            val props = readProps(storeFile(accountDirectory))
            val k = entryKey(record.host, record.id)
            props.setProperty("up.$k.name", record.name)
            props.setProperty("up.$k.size", record.size.toString())
            props.setProperty("up.$k.folder", record.folderId)
            props.setProperty("up.$k.path", record.sourcePath)
            props.setProperty("up.$k.copy", record.persistedCopy.toString())
            val created = if (record.createdAtMs > 0L) record.createdAtMs else System.currentTimeMillis()
            props.setProperty("up.$k.created", created.toString())
            writeProps(accountDirectory, props)
        }
    }

    actual fun remove(accountDirectory: String, host: String, id: String) {
        synchronized(lock) {
            val file = storeFile(accountDirectory)
            if (!file.isFile) return
            val props = readProps(file)
            val k = entryKey(host, id)
            for (suffix in listOf("name", "size", "folder", "path", "copy", "created")) {
                props.remove("up.$k.$suffix")
            }
            if (props.isEmpty) {
                file.delete()
            } else {
                writeProps(accountDirectory, props)
            }
        }
    }

    actual fun clear(accountDirectory: String) {
        synchronized(lock) {
            for (rec in list(accountDirectory)) {
                cleanupSource(accountDirectory, rec)
            }
            storeFile(accountDirectory).delete()
        }
    }

    actual fun prepareSource(accountDirectory: String, picked: PickedFilePath): Pair<String, Boolean>? {
        val src = File(picked.path)
        if (!src.isFile || !src.canRead()) return null
        if (!picked.temporary) {
            return src.absolutePath to false
        }
        val dir = copiesDir(accountDirectory).apply { mkdirs() }
        val avail = PlatformEnv.availableDiskBytes(dir.absolutePath)
        if (avail - 4L * 1024L * 1024L < picked.size) return null
        val dest = File.createTempFile("resume-", ".bin", dir)
        return try {
            Files.copy(src.toPath(), dest.toPath(), StandardCopyOption.REPLACE_EXISTING)
            dest.absolutePath to true
        } catch (e: Throwable) {
            dest.delete()
            DiagnosticLog.recordFailure(DiagCategory.Transfer, "persist-upload-copy", e)
            null
        }
    }

    actual fun isSourceValid(record: PendingUploadRecord): Boolean {
        val file = File(record.sourcePath)
        return file.isFile && file.canRead() && file.length() == record.size
    }

    actual fun cleanupSource(accountDirectory: String, record: PendingUploadRecord) {
        if (!record.persistedCopy) return
        val file = File(record.sourcePath)
        if (file.parentFile == copiesDir(accountDirectory) && file.isFile) {
            ignoreFailure(tag = "cleanup-pending-upload", category = DiagCategory.Transfer) { file.delete() }
        }
    }
}
