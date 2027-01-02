package net.nosial.socialapp.model

import uniffi.socialapp_core.Account

internal class UniffiSecurityApi(private val raw: Account) : SecurityApi {
    override suspend fun serverDetails(): ServerDetails = mapErrors { raw.serverDetails().toModel() }

    override suspend fun serverDocument(kind: String): ServerDoc = mapErrors { raw.serverDocument(kind).toModel() }

    override suspend fun acceptServerDocument(kind: String): Boolean = mapErrors { raw.acceptServerDocument(kind) }

    override suspend fun setPassword(password: String): Boolean = mapErrors { raw.setPassword(password) }

    override suspend fun updatePassword(current: String, newPassword: String): Boolean = mapErrors {
        raw.updatePassword(current, newPassword)
    }

    override suspend fun deletePassword(current: String): Boolean = mapErrors { raw.deletePassword(current) }

    override suspend fun enableOtp(password: String): String = mapErrors { raw.enableOtp(password) }

    override suspend fun disableOtp(code: String, password: String): Boolean = mapErrors {
        raw.disableOtp(code, password)
    }

    override suspend fun sessionLifetime(): Long = mapErrors { raw.sessionLifetime() }

    override suspend fun setSessionLifetime(seconds: Long) = mapErrors { raw.setSessionLifetime(seconds) }

    override suspend fun eraseStatus(): Long? = mapErrors { raw.eraseStatus() }

    override suspend fun scheduleErase(password: String, code: String): Long = mapErrors {
        raw.scheduleErase(password, code)
    }

    override suspend fun cancelErase(): Boolean = mapErrors { raw.cancelErase() }

    override suspend fun storageUsage(): List<StorageUsage> = mapErrors {
        raw.storageUsage().map { it.toModel() }
    }

    override suspend fun acceptHostKeyChange(domain: String) = mapErrors { raw.acceptHostKeyChange(domain) }

    override fun setProxyRemote(enabled: Boolean) = mapErrors { raw.setProxyRemote(enabled) }

    override suspend fun devices(): List<DeviceInfo> = mapErrors {
        raw.devices().map { DeviceInfo(it.fingerprint, it.added, it.current) }
    }

    override suspend fun revokeDevice(
        fingerprint: String,
        key: ByteArray,
        password: String,
        compromised: Boolean,
    ) = mapErrors { raw.revokeDevice(fingerprint, key, password, compromised) }
}

internal class UniffiRecoveryApi(private val raw: Account) : RecoveryApi {
    override suspend fun inspectLinkCode(code: String): PendingLinkInspection = mapErrors {
        raw.inspectLinkCode(code).toModel()
    }

    override suspend fun approveLinkCode(code: String, key: ByteArray, password: String) = mapErrors {
        raw.approveLinkCode(code, key, password)
    }

    override fun cancelLinkInspection(code: String) {
        raw.cancelLinkInspection(code)
    }

    override suspend fun exportIdentityFile(key: ByteArray, password: String, exportPassword: String): ByteArray =
        mapErrors { raw.exportIdentityFile(key, password, exportPassword) }

    override suspend fun replaceRecoveryCodeWithKey(key: ByteArray, password: String): String =
        mapErrors { raw.replaceRecoveryCodeWithKey(key, password) }

    override suspend fun replaceRecoveryCodeWithOld(oldCode: String): String =
        mapErrors { raw.replaceRecoveryCodeWithOld(oldCode) }

    override suspend fun preview(code: String): RecoveryPreview = mapErrors {
        raw.previewRecovery(code).toModel()
    }

    override suspend fun recoverSameServer(
        code: String,
        key: ByteArray,
        password: String,
        sealPassword: String,
        overrideFrom: Long?,
        revokeFingerprints: List<String>,
        directory: String,
        answer: AnswerQuestion,
    ): AccountTransitionResult = mapErrors {
        raw.recoverSameServer(
            code,
            key,
            password,
            sealPassword,
            overrideFrom,
            revokeFingerprints,
            directory,
            answer.toCore(),
        ).toModel()
    }

    override suspend fun recoverToNewServer(
        code: String,
        key: ByteArray,
        password: String,
        sealPassword: String,
        newAddress: String,
        overrideFrom: Long?,
        revokeFingerprints: List<String>,
        directory: String,
        answer: AnswerQuestion,
    ): AccountTransitionResult = mapErrors {
        raw.recoverToNewServer(
            code,
            key,
            password,
            sealPassword,
            newAddress,
            overrideFrom,
            revokeFingerprints,
            directory,
            answer.toCore(),
        ).toModel()
    }

    override suspend fun moveAccount(
        key: ByteArray,
        password: String,
        sealPassword: String,
        newAddress: String,
        directory: String,
        answer: AnswerQuestion,
    ): AccountTransitionResult = mapErrors {
        raw.moveAccount(key, password, sealPassword, newAddress, directory, answer.toCore()).toModel()
    }

    override suspend fun rotateAccountKey(
        key: ByteArray,
        password: String,
        sealPassword: String,
        newAccountPassword: String,
    ): ByteArray = mapErrors {
        raw.rotateAccountKey(key, password, sealPassword, newAccountPassword)
    }

    override suspend fun rotateRootSecret(): Long = mapErrors {
        raw.rotateRootSecret()
    }
}
