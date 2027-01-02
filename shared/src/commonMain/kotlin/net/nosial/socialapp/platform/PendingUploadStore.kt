package net.nosial.socialapp.platform

data class PendingUploadRecord(
    val host: String,
    val id: String,
    val name: String,
    val size: Long,
    val folderId: String,
    val sourcePath: String,
    val persistedCopy: Boolean = false,
    val createdAtMs: Long = 0L,
)

/** Persists interrupted Drive uploads per account so restarts can resume without manual reselection. */
expect object PendingUploadStore {
    fun list(accountDirectory: String): List<PendingUploadRecord>

    fun save(accountDirectory: String, record: PendingUploadRecord)

    fun remove(accountDirectory: String, host: String, id: String)

    fun clear(accountDirectory: String)

    fun prepareSource(accountDirectory: String, picked: PickedFilePath): Pair<String, Boolean>?

    fun isSourceValid(record: PendingUploadRecord): Boolean

    fun cleanupSource(accountDirectory: String, record: PendingUploadRecord)
}
