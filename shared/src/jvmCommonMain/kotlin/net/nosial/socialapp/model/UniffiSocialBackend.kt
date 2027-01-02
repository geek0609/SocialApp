package net.nosial.socialapp.model

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.nosial.socialapp.platform.ignoreFailure
import uniffi.socialapp_core.Account
import uniffi.socialapp_core.PendingDeviceLink
import uniffi.socialapp_core.completeRegistration as coreCompleteRegistration
import uniffi.socialapp_core.inspectKeyFile as coreInspectKeyFile
import uniffi.socialapp_core.inspectPortableFile as coreInspectPortableFile
import uniffi.socialapp_core.openKeptHistory as coreOpenKeptHistory
import uniffi.socialapp_core.openOfflineSession as coreOpenOfflineSession
import uniffi.socialapp_core.peekIdentityAddress as corePeekIdentityAddress
import uniffi.socialapp_core.prepareRegistration as corePrepareRegistration
import uniffi.socialapp_core.probeHttps as coreProbeHttps
import uniffi.socialapp_core.probeServer as coreProbeServer
import uniffi.socialapp_core.resumeSession as coreResumeSession
import uniffi.socialapp_core.sealIdentity as coreSealIdentity
import uniffi.socialapp_core.signIn as coreSignIn
import uniffi.socialapp_core.startDeviceLink as coreStartDeviceLink

actual fun defaultBackend(): SocialBackend = UniffiSocialBackend

private class UniffiPendingLinkHandle(
    private val raw: PendingDeviceLink,
) : PendingLinkHandle {
    override val code: String = raw.code()
    override val safetyCode: String = raw.safetyCode()
    override val createdAtMs: Long = raw.createdAt()

    override suspend fun pollAndConnect(answer: AnswerQuestion): SocialAccount? = mapErrors {
        raw.pollAndConnect(answer.toCore())?.let { UniffiSocialAccount(it) }
    }

    override suspend fun cancel() {
        ignoreFailure { raw.cancel() }
    }
}

object UniffiSocialBackend : SocialBackend {
    override suspend fun probeServer(
        address: String,
        directory: String,
        dnsMocks: String,
        prefs: ConnectionPrefs,
    ): ServerProbeInfo = mapErrors {
        coreProbeServer(address, directory, dnsMocks, prefs.toCore()).toModel()
    }

    override suspend fun signIn(
        key: ByteArray,
        password: String,
        directory: String,
        dnsMocks: String,
        answer: AnswerQuestion,
        prefs: ConnectionPrefs,
    ): SocialAccount = mapErrors {
        UniffiSocialAccount(coreSignIn(key, password, directory, dnsMocks, prefs.toCore(), answer.toCore()))
    }

    override suspend fun prepareRegistration(
        address: String,
        directory: String,
        dnsMocks: String,
        prefs: ConnectionPrefs,
    ): RegistrationResult = mapErrors {
        val reg = corePrepareRegistration(address, directory, dnsMocks, prefs.toCore())
        RegistrationResult(key = reg.key, recovery = reg.recovery)
    }

    override suspend fun completeRegistration(
        key: ByteArray,
        recovery: String,
        directory: String,
        dnsMocks: String,
        answer: AnswerQuestion,
        prefs: ConnectionPrefs,
    ): SocialAccount = mapErrors {
        UniffiSocialAccount(
            coreCompleteRegistration(key, recovery, directory, dnsMocks, prefs.toCore(), answer.toCore()),
        )
    }

    override fun sealKey(key: ByteArray, password: String): ByteArray = mapErrors { coreSealIdentity(key, password) }

    override fun peekIdentityAddress(key: ByteArray, password: String): String =
        mapErrors { corePeekIdentityAddress(key, password) }

    override fun inspectKeyFile(bytes: ByteArray, password: String): KeyFileInspection = mapErrors {
        coreInspectKeyFile(bytes, password).let {
            KeyFileInspection(it.kind, it.address, it.locked, it.isSession, it.fingerprint)
        }
    }

    override fun openBackupFile(path: String, stagingDir: String, password: String): CheckedBackup = mapErrors {
        val backup = uniffi.socialapp_core.openBackupFile(path, stagingDir, password)
        object : CheckedBackup {
            override val address = backup.address()
            override val missingAttachments = backup.missingAttachments().toInt()

            override fun sealedIdentity() = mapErrors { backup.sealedIdentity() }

            override fun sessionBytes() = mapErrors { backup.sessionBytes() }

            override suspend fun mergeInto(account: SocialAccount, password: String): Long =
                withContext(Dispatchers.IO) {
                    require(account is UniffiSocialAccount)
                    mapErrors { backup.merge(account.raw, password).toLong() }
                }

            override fun close() = backup.close()
        }
    }

    override suspend fun resumeSession(
        bytes: ByteArray,
        password: String,
        directory: String,
        dnsMocks: String,
        prefs: ConnectionPrefs,
    ): SocialAccount = mapErrors {
        UniffiSocialAccount(coreResumeSession(bytes, password, directory, dnsMocks, prefs.toCore()))
    }

    override suspend fun openOfflineSession(
        bytes: ByteArray,
        password: String,
        directory: String,
        dnsMocks: String,
        prefs: ConnectionPrefs,
    ): SocialAccount = mapErrors {
        UniffiSocialAccount(coreOpenOfflineSession(bytes, password, directory, dnsMocks, prefs.toCore()))
    }

    override suspend fun openKeptHistory(
        key: ByteArray,
        password: String,
        directory: String,
        dnsMocks: String,
        prefs: ConnectionPrefs,
    ): SocialAccount = mapErrors {
        UniffiSocialAccount(coreOpenKeptHistory(key, password, directory, dnsMocks, prefs.toCore()))
    }

    override suspend fun startDeviceLink(
        domain: String,
        directory: String,
        dnsMocks: String,
        prefs: ConnectionPrefs,
    ): PendingLinkHandle = mapErrors {
        UniffiPendingLinkHandle(coreStartDeviceLink(domain, directory, dnsMocks, prefs.toCore()))
    }

    override suspend fun probeHttps(
        address: String,
        directory: String,
        dnsMocks: String,
    ): Boolean = mapErrors {
        coreProbeHttps(address, directory, dnsMocks)
    }

    override fun inspectPortableFile(bytes: ByteArray, password: String): PortablePreview = mapErrors {
        coreInspectPortableFile(bytes, password).toModel()
    }
}

internal class UniffiSocialAccount(val raw: Account) : SocialAccount {
    override val chats: ChatApi = UniffiChatApi(raw)
    override val mail: MailApi = UniffiMailApi(raw)
    override val boards: BoardApi = UniffiBoardApi(raw)
    override val spaces: SpaceApi = UniffiSpaceApi(raw)
    override val drive: DriveApi = UniffiDriveApi(raw)
    override val contacts: ContactApi = UniffiContactApi(raw)
    override val profile: ProfileApi = UniffiProfileApi(raw)
    override val notifications: NotificationApi = UniffiNotificationApi(raw)
    override val security: SecurityApi = UniffiSecurityApi(raw)
    override val recovery: RecoveryApi = UniffiRecoveryApi(raw)
    override val calls: CallApi = UniffiCallApi(raw)
    override val bots: BotApi = UniffiBotApi(raw)
    override val backups: BackupApi = UniffiBackupApi(raw)
    override val admin: AdminApi = UniffiAdminApi(raw)

    override fun saveSession(password: String): ByteArray = mapErrors { raw.saveSession(password) }

    override fun sessionId(): String = mapErrors { raw.sessionId() }

    override fun connectionGeneration(): Long = mapErrors { raw.connectionGeneration() }

    override suspend fun waitUpdates(afterSeq: Long, timeoutMs: Int): List<AccountDelta> = mapErrors {
        raw.waitUpdates(afterSeq.coerceAtLeast(0L).toULong(), timeoutMs.coerceIn(50, 30_000).toUInt())
            .map { it.toModel() }
    }

    override suspend fun syncStatus(): SyncStatus = mapErrors { raw.syncStatus().toModel() }

    override fun pendingOutbox(): List<OutboxItem> = mapErrors { raw.pendingOutbox().map { it.toModel() } }

    override suspend fun retryOutbox(): Int = mapErrors { raw.retryOutbox().toInt() }

    override suspend fun reconcileHistory(): Int = mapErrors { raw.reconcileHistory().toInt() }

    override suspend fun disconnect() = mapErrors { raw.disconnect() }

    override suspend fun signOut() = mapErrors { raw.signOut() }
}
