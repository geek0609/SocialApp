package net.nosial.socialapp.model

data class BotSummary(
    val address: String,
    val created: Long,
    val commands: Int,
)

data class CreatedBot(
    val bot: BotSummary,
    val key: ByteArray,
)

data class BotCommandItem(
    val command: String,
    val description: String = "",
)

data class BotDetail(
    val address: String,
    val created: Long,
    val enabledFeatures: List<String>,
    val allowedFeatures: List<String>,
    val commands: List<BotCommandItem>,
    val keyFingerprints: List<String>,
    val rawKeys: List<String>,
)

data class IceServerItem(
    val urls: List<String>,
    val username: String,
    val credential: String,
    val expires: Long,
)

data class CallParticipantItem(
    val address: String,
    val muted: Boolean,
)

data class ActiveCallInfo(
    val scope: String,
    val callId: String,
    val started: Long,
    val participants: List<CallParticipantItem>,
)

interface BotApi {
    suspend fun list(): List<BotSummary> = emptyList()

    suspend fun create(username: String, displayName: String, password: String = ""): CreatedBot =
        error("Bots unavailable")

    suspend fun delete(address: String) {}

    suspend fun detail(address: String): BotDetail = error("Bot details unavailable")

    suspend fun setCommands(address: String, commands: List<BotCommandItem>): Unit =
        error("Bot commands unavailable")

    suspend fun setFeatures(address: String, features: List<String>): BotDetail =
        error("Bot features unavailable")

    suspend fun setRequirements(address: String, permissions: List<String>, scopes: List<String>): Unit =
        error("Bot requirements unavailable")

    suspend fun issueKey(address: String, password: String = ""): ByteArray =
        error("Bot key issuance unavailable")

    suspend fun revokeKey(address: String, rawKey: String): Boolean =
        error("Bot key revocation unavailable")

    suspend fun putPicture(bytes: ByteArray): Unit = error("Bot picture unavailable")

    suspend fun pressButton(
        botAddress: String,
        action: String,
        messageId: String,
        chatId: String = "",
        space: String = "",
    ): Unit = error("Bot interaction unavailable")
}

interface CallApi {
    suspend fun iceServers(): List<IceServerItem> = emptyList()

    suspend fun ring(chatId: String, media: List<String> = listOf("audio")): String =
        error("Calls unavailable")

    suspend fun accept(chatId: String, callId: String, media: List<String> = listOf("audio")): Unit =
        error("Calls unavailable")

    suspend fun signalDirect(chatId: String, callId: String, kind: String, sdpOrCandidate: String = ""): Unit =
        error("Calls unavailable")

    suspend fun joinGroupCall(spaceAddress: String, callId: String = "", media: List<String> = listOf("audio")): String =
        error("Group calls unavailable")

    suspend fun signalGroup(spaceAddress: String, callId: String, kind: String): Unit =
        error("Group calls unavailable")

    suspend fun getCall(spaceAddress: String, callId: String): ActiveCallInfo? = null

    suspend fun recordCall(
        chatId: String,
        callId: String,
        outcome: String,
        durationSecs: Long = 0L,
        media: List<String> = listOf("audio"),
    ): Unit = error("Call history unavailable")

    fun mediaCapability(): String = "This build cannot send or receive audio or video."
}

internal object DefaultBotApi : BotApi

internal object DefaultCallApi : CallApi
