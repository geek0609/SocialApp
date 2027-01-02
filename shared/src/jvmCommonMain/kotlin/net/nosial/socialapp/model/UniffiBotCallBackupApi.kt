package net.nosial.socialapp.model

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uniffi.socialapp_core.Account

internal class UniffiBotApi(private val raw: Account) : BotApi {
    override suspend fun list(): List<BotSummary> = mapErrors {
        raw.bots().map { it.toModel() }
    }

    override suspend fun create(username: String, displayName: String, password: String): CreatedBot = mapErrors {
        val created = raw.createBot(username, displayName, password)
        CreatedBot(bot = created.bot.toModel(), key = created.key)
    }

    override suspend fun delete(address: String) = mapErrors { raw.deleteBot(address) }

    override suspend fun detail(address: String): BotDetail = mapErrors { raw.botDetail(address).toModel() }

    override suspend fun setCommands(address: String, commands: List<BotCommandItem>) = mapErrors {
        raw.botSetCommands(address, commands.map { uniffi.socialapp_core.BotCommandItem(it.command, it.description) })
    }

    override suspend fun setFeatures(address: String, features: List<String>): BotDetail = mapErrors {
        raw.botSetFeatures(address, features).toModel()
    }

    override suspend fun setRequirements(address: String, permissions: List<String>, scopes: List<String>) =
        mapErrors { raw.botSetRequirements(address, permissions, scopes) }

    override suspend fun issueKey(address: String, password: String): ByteArray = mapErrors {
        raw.botIssueKey(address, password)
    }

    override suspend fun revokeKey(address: String, rawKey: String): Boolean = mapErrors {
        raw.botRevokeKey(address, rawKey)
    }

    override suspend fun putPicture(bytes: ByteArray) = mapErrors { raw.botPutPicture(bytes) }

    override suspend fun pressButton(
        botAddress: String,
        action: String,
        messageId: String,
        chatId: String,
        space: String,
    ) = mapErrors { raw.botPressButton(botAddress, action, messageId, chatId, space) }
}

internal class UniffiCallApi(private val raw: Account) : CallApi {
    override suspend fun iceServers(): List<IceServerItem> = mapErrors {
        raw.p2pIceServers().map { IceServerItem(it.urls, it.username, it.credential, it.expires) }
    }

    override suspend fun ring(chatId: String, media: List<String>): String = mapErrors {
        raw.p2pRing(chatId, media)
    }

    override suspend fun accept(chatId: String, callId: String, media: List<String>) = mapErrors {
        raw.p2pAccept(chatId, callId, media)
    }

    override suspend fun signalDirect(chatId: String, callId: String, kind: String, sdpOrCandidate: String) =
        mapErrors { raw.p2pSignalDirect(chatId, callId, kind, sdpOrCandidate) }

    override suspend fun joinGroupCall(spaceAddress: String, callId: String, media: List<String>): String =
        mapErrors { raw.p2pJoinGroupCall(spaceAddress, callId, media) }

    override suspend fun signalGroup(spaceAddress: String, callId: String, kind: String) = mapErrors {
        raw.p2pSignalGroup(spaceAddress, callId, kind)
    }

    override suspend fun getCall(spaceAddress: String, callId: String): ActiveCallInfo? = mapErrors {
        raw.p2pGetCall(spaceAddress, callId)?.let { c ->
            ActiveCallInfo(
                c.scope,
                c.callId,
                c.started,
                c.participants.map { CallParticipantItem(it.address, it.muted) },
            )
        }
    }

    override suspend fun recordCall(
        chatId: String,
        callId: String,
        outcome: String,
        durationSecs: Long,
        media: List<String>,
    ) = mapErrors { raw.p2pRecordCall(chatId, callId, outcome, durationSecs, media) }

    override fun mediaCapability(): String = raw.p2pMediaCapability()
}

internal class UniffiBackupApi(private val raw: Account) : BackupApi {
    override suspend fun verifyPortableFile(bytes: ByteArray, password: String): PortablePreview = mapErrors {
        raw.verifyPortableFile(bytes, password).toModel()
    }

    override suspend fun listHistoryArchives(): List<HistoryArchiveItem> = mapErrors {
        raw.listHistoryArchives().map {
            HistoryArchiveItem(it.name, it.fileName, it.bytes.toLong(), it.parts.toInt())
        }
    }

    override suspend fun exportHistoryArchive(
        name: String,
        targetDir: String,
        password: String,
        replace: Boolean,
    ): String = mapErrors { raw.exportHistoryArchive(name, targetDir, password, replace) }

    override suspend fun importHistoryArchive(name: String, sourceDir: String, password: String): Int = mapErrors {
        raw.importHistoryArchive(name, sourceDir, password).toInt()
    }

    override suspend fun exportFullBackup(targetDir: String, password: String): BackupManifestSummary = mapErrors {
        raw.exportFullBackup(targetDir, password).let {
            BackupManifestSummary(
                directory = it.directory,
                sessionExported = it.sessionExported,
                archives = it.archives,
                totalBytes = it.totalBytes.toLong(),
                note = it.note,
                missingAttachments = it.missingAttachments.toInt(),
            )
        }
    }

    override suspend fun writeBackupFile(path: String, password: String): BackupManifestSummary =
        withContext(Dispatchers.IO) {
            mapErrors {
                raw.writeBackupFile(path, password).let {
                    BackupManifestSummary(
                        directory = it.directory,
                        sessionExported = it.sessionExported,
                        archives = it.archives,
                        totalBytes = it.totalBytes.toLong(),
                        note = it.note,
                        missingAttachments = it.missingAttachments.toInt(),
                    )
                }
            }
        }

    override suspend fun writeDesktopBackup(
        path: String,
        key: ByteArray,
        keyPassword: String,
        password: String,
    ): BackupManifestSummary = mapErrors {
        raw.writeDesktopBackup(path, key, keyPassword, password).let {
            BackupManifestSummary(
                directory = it.directory,
                sessionExported = it.sessionExported,
                archives = it.archives,
                totalBytes = it.totalBytes.toLong(),
                note = it.note,
                missingAttachments = it.missingAttachments.toInt(),
            )
        }
    }

    override suspend fun importMailFile(bytes: ByteArray, password: String): PortablePreview = mapErrors {
        raw.importMailFile(bytes, password).toModel()
    }
}
