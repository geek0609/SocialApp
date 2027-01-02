package net.nosial.socialapp.model

import uniffi.socialapp_core.Account

internal class UniffiAdminApi(private val raw: Account) : AdminApi {
    override suspend fun reportChatMessage(chatId: String, messageId: String, reason: String, note: String) =
        mapErrors { raw.reportChatMessage(chatId, messageId, reason, note) }

    override suspend fun reportMailMessage(mailId: String, reason: String, note: String) = mapErrors {
        raw.reportMailMessage(mailId, reason, note)
    }

    override suspend fun reportBoardItem(boardAddress: String, itemId: String, reason: String, note: String) =
        mapErrors { raw.reportBoardItem(boardAddress, itemId, reason, note) }

    override suspend fun reportLink(link: String, reason: String, note: String) = mapErrors {
        raw.reportLink(link, reason, note)
    }

    override suspend fun reportHost(domain: String, reason: String, note: String) = mapErrors {
        raw.reportHost(domain, reason, note)
    }

    override suspend fun isAvailable(): Boolean = mapErrors { raw.adminIsAvailable() }

    override suspend fun serverSummary(): AdminServerSummary = mapErrors {
        raw.adminServerSummary().let {
            AdminServerSummary(
                it.domain,
                it.version,
                it.started,
                it.databaseLatencyMs,
                it.activeAccounts,
                it.capabilities,
                it.administrators,
            )
        }
    }

    override suspend fun listAccounts(query: String, page: Int): List<AdminAccountRow> = mapErrors {
        raw.adminListAccounts(query, page).map { AdminAccountRow(it.address, it.accountId, it.status, it.flags) }
    }

    override suspend fun setAccountStatus(address: String, active: Boolean, reason: String): Boolean = mapErrors {
        raw.adminSetAccountStatus(address, active, reason)
    }

    override suspend fun setVerified(address: String, verified: Boolean, reason: String): Boolean = mapErrors {
        raw.adminSetVerified(address, verified, reason)
    }

    override suspend fun closeSessions(address: String, reason: String): Boolean = mapErrors {
        raw.adminCloseSessions(address, reason)
    }

    override suspend fun resetFactors(address: String, password: Boolean, otp: Boolean, reason: String): Boolean =
        mapErrors { raw.adminResetFactors(address, password, otp, reason) }

    override suspend fun deleteAccount(address: String, reason: String): Boolean = mapErrors {
        raw.adminDeleteAccount(address, reason)
    }

    override suspend fun moderateProfile(
        address: String,
        field: String,
        deletePicture: Boolean,
        reason: String,
    ): Boolean = mapErrors { raw.adminModerateProfile(address, field, deletePicture, reason) }

    override suspend fun transferBot(botAddress: String, newOwner: String, reason: String): Boolean = mapErrors {
        raw.adminTransferBot(botAddress, newOwner, reason)
    }

    override suspend fun listSpaces(
        kind: String,
        privateSpaces: Boolean,
        query: String,
        page: Int,
    ): List<AdminSpaceRow> = mapErrors {
        raw.adminListSpaces(kind, privateSpaces, query, page).map {
            AdminSpaceRow(it.address, it.privateSpace, it.owner, it.listed)
        }
    }

    override suspend fun withholdSpace(space: String, reason: String): Boolean = mapErrors {
        raw.adminWithholdSpace(space, reason)
    }

    override suspend fun listReports(page: Int): List<AdminReportRow> = mapErrors {
        raw.adminListReports(page).map { AdminReportRow(it.subject, it.reporters, it.reasons) }
    }

    override suspend fun getReportEntries(subject: String): List<AdminReportDetailRow> = mapErrors {
        raw.adminGetReportEntries(subject).map { AdminReportDetailRow(it.reporter, it.reason, it.note) }
    }

    override suspend fun deleteReports(subject: String, reason: String): Boolean = mapErrors {
        raw.adminDeleteReports(subject, reason)
    }

    override suspend fun listLog(page: Int): List<AdminLogRow> = mapErrors {
        raw.adminListLog(page).map { AdminLogRow(it.actor, it.method, it.target, it.detail) }
    }

    override suspend fun listBlocks(page: Int): List<AdminBlockRow> = mapErrors {
        raw.adminListBlocks(page).map { AdminBlockRow(it.subject, it.note, it.actor, it.created) }
    }

    override suspend fun block(subject: String, note: String, reason: String): Boolean = mapErrors {
        raw.adminBlock(subject, note, reason)
    }

    override suspend fun unblock(subject: String, reason: String): Boolean = mapErrors {
        raw.adminUnblock(subject, reason)
    }

    override suspend fun listAdministrators(): List<AdminRoleRow> = mapErrors {
        raw.adminListAdministrators().map { AdminRoleRow(it.address, it.permissions, it.configured) }
    }

    override suspend fun promote(address: String, permissions: List<String>, reason: String): Boolean = mapErrors {
        raw.adminPromote(address, permissions, reason)
    }

    override suspend fun demote(address: String, reason: String): Boolean = mapErrors {
        raw.adminDemote(address, reason)
    }

    override suspend fun setRegistration(open: Boolean?, invitations: String?): Boolean = mapErrors {
        raw.adminSetRegistration(open, invitations)
    }

    override suspend fun listInvitations(page: Int): List<AdminInvitationRow> = mapErrors {
        raw.adminListInvitations(page).map { AdminInvitationRow(it.id, it.code, it.creator) }
    }

    override suspend fun deleteInvitation(id: String): Boolean = mapErrors { raw.adminDeleteInvitation(id) }

    override suspend fun hostKeys(domain: String): AdminHostKeysInfo = mapErrors {
        raw.adminHostKeys(domain).let { AdminHostKeysInfo(it.domain, it.known, it.published) }
    }

    override suspend fun acceptHostKeys(domain: String): Boolean = mapErrors { raw.adminAcceptHostKeys(domain) }

    override suspend fun announce(title: String, text: String): Boolean = mapErrors { raw.adminAnnounce(title, text) }
}
