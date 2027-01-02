package net.nosial.socialapp.model

data class ContactItem(
    val address: String,
    val displayName: String,
    val notes: String,
    val trust: String,
    val verified: Boolean,
    val blocked: Boolean,
)

data class ContactList(
    val id: String,
    val name: String,
    val members: List<String>,
)

data class ContactInvite(
    val id: String,
    val link: String,
)

data class ContactRequestItem(
    val id: String,
    val from: String,
    val note: String,
    val time: Long,
)

data class ContactAccess(
    val fingerprint: String,
    val previousAddresses: List<String>,
    val issued: List<String>,
    val received: String,
    val gone: Boolean,
    val newFingerprint: String = "",
    val currentAddress: String = "",
    val keyChanged: Boolean = false,
    val replaced: Boolean = false,
    val deleted: Boolean = false,
    val compromisedSessions: Int = 0,
    val conflict: String = "",
)

interface ContactApi {
    suspend fun list(): List<ContactItem> = emptyList()

    suspend fun request(address: String) {}

    suspend fun update(address: String, displayName: String, notes: String) {}

    suspend fun setTrust(address: String, trusted: Boolean) {}

    suspend fun setBlocked(address: String, blocked: Boolean) {}

    suspend fun delete(address: String) {}

    suspend fun requests(): List<ContactRequestItem> = emptyList()

    suspend fun answerRequest(id: String, accept: Boolean): Unit = error("Requests unavailable")

    suspend fun acceptKeyChange(address: String): Unit = error("Key review unavailable")

    suspend fun relationshipsProblem(): String = ""

    suspend fun lists(): List<ContactList> = error("Contact lists unavailable")

    suspend fun saveList(list: ContactList): Unit = error("Contact lists unavailable")

    suspend fun deleteList(id: String): Unit = error("Contact lists unavailable")

    suspend fun invites(): List<ContactInvite> = error("Contact links unavailable")

    suspend fun createInvite(): String = error("Contact links unavailable")

    suspend fun revokeInvite(id: String): Unit = error("Contact links unavailable")

    fun inviteAddress(link: String): String = error("Contact links unavailable")

    suspend fun openInvite(link: String): Unit = error("Contact links unavailable")

    suspend fun exportCard(address: String, password: String): ByteArray =
        error("Contact cards unavailable")

    suspend fun importCard(bytes: ByteArray, password: String): String =
        error("Contact cards unavailable")

    suspend fun access(address: String): ContactAccess = error("Contact verification unavailable")

    suspend fun revokeGrant(address: String): Unit = error("Contact grants unavailable")
}

internal object DefaultContactApi : ContactApi
