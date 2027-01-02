package net.nosial.socialapp.model

data class AdminServerSummary(
    val domain: String,
    val version: String,
    val started: Long,
    val databaseLatencyMs: Long,
    val activeAccounts: Long,
    val capabilities: List<String>,
    val administrators: List<String>,
)

data class AdminAccountRow(
    val address: String,
    val accountId: String,
    val status: String,
    val flags: List<String>,
)

data class AdminReportRow(
    val subject: String,
    val reporters: Long,
    val reasons: List<String>,
)

data class AdminReportDetailRow(
    val reporter: String,
    val reason: String,
    val note: String,
)

data class AdminLogRow(
    val actor: String,
    val method: String,
    val target: String,
    val detail: String,
)

data class AdminBlockRow(
    val subject: String,
    val note: String,
    val actor: String,
    val created: Long,
)

data class AdminRoleRow(
    val address: String,
    val permissions: List<String>,
    val configured: Boolean,
)

data class AdminSpaceRow(
    val address: String,
    val privateSpace: Boolean,
    val owner: String,
    val listed: Boolean,
)

data class AdminInvitationRow(
    val id: String,
    val code: String,
    val creator: String,
)

data class AdminHostKeysInfo(
    val domain: String,
    val known: List<String>,
    val published: List<String>,
)

interface AdminApi {
    suspend fun reportChatMessage(chatId: String, messageId: String, reason: String, note: String = ""): Unit =
        error("Reporting unavailable")

    suspend fun reportMailMessage(mailId: String, reason: String, note: String = ""): Unit =
        error("Reporting unavailable")

    suspend fun reportBoardItem(boardAddress: String, itemId: String, reason: String, note: String = ""): Unit =
        error("Reporting unavailable")

    suspend fun reportLink(link: String, reason: String, note: String = ""): Unit =
        error("Reporting unavailable")

    suspend fun reportHost(domain: String, reason: String, note: String = ""): Unit =
        error("Reporting unavailable")

    suspend fun isAvailable(): Boolean = false

    suspend fun serverSummary(): AdminServerSummary = error("Administration unavailable")

    suspend fun listAccounts(query: String = "", page: Int = 1): List<AdminAccountRow> = emptyList()

    suspend fun setAccountStatus(address: String, active: Boolean, reason: String = ""): Boolean =
        error("Administration unavailable")

    suspend fun setVerified(address: String, verified: Boolean, reason: String = ""): Boolean =
        error("Administration unavailable")

    suspend fun closeSessions(address: String, reason: String = ""): Boolean =
        error("Administration unavailable")

    suspend fun resetFactors(address: String, password: Boolean, otp: Boolean, reason: String = ""): Boolean =
        error("Administration unavailable")

    suspend fun deleteAccount(address: String, reason: String = ""): Boolean =
        error("Administration unavailable")

    suspend fun moderateProfile(
        address: String,
        field: String,
        deletePicture: Boolean = false,
        reason: String = "",
    ): Boolean = error("Administration unavailable")

    suspend fun transferBot(botAddress: String, newOwner: String, reason: String = ""): Boolean =
        error("Administration unavailable")

    suspend fun listSpaces(
        kind: String,
        privateSpaces: Boolean = false,
        query: String = "",
        page: Int = 1,
    ): List<AdminSpaceRow> = emptyList()

    suspend fun withholdSpace(space: String, reason: String = ""): Boolean =
        error("Administration unavailable")

    suspend fun listReports(page: Int = 1): List<AdminReportRow> = emptyList()

    suspend fun getReportEntries(subject: String): List<AdminReportDetailRow> = emptyList()

    suspend fun deleteReports(subject: String, reason: String = ""): Boolean =
        error("Administration unavailable")

    suspend fun listLog(page: Int = 1): List<AdminLogRow> = emptyList()

    suspend fun listBlocks(page: Int = 1): List<AdminBlockRow> = emptyList()

    suspend fun block(subject: String, note: String = "", reason: String = ""): Boolean =
        error("Administration unavailable")

    suspend fun unblock(subject: String, reason: String = ""): Boolean =
        error("Administration unavailable")

    suspend fun listAdministrators(): List<AdminRoleRow> = emptyList()

    suspend fun promote(address: String, permissions: List<String>, reason: String = ""): Boolean =
        error("Administration unavailable")

    suspend fun demote(address: String, reason: String = ""): Boolean =
        error("Administration unavailable")

    suspend fun setRegistration(open: Boolean?, invitations: String?): Boolean =
        error("Administration unavailable")

    suspend fun listInvitations(page: Int = 1): List<AdminInvitationRow> = emptyList()

    suspend fun deleteInvitation(id: String): Boolean = error("Administration unavailable")

    suspend fun hostKeys(domain: String): AdminHostKeysInfo = error("Administration unavailable")

    suspend fun acceptHostKeys(domain: String): Boolean = error("Administration unavailable")

    suspend fun announce(title: String, text: String): Boolean = error("Administration unavailable")
}

internal object DefaultAdminApi : AdminApi
