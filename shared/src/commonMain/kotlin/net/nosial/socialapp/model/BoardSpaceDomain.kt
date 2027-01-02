package net.nosial.socialapp.model

data class SpaceSummary(
    val address: String,
    val title: String,
    val description: String,
    val count: Long,
    val isGroup: Boolean,
)

data class SpaceDetails(
    val address: String,
    val title: String,
    val description: String,
    val owner: String,
    val membersCount: Long,
    val members: List<String>,
)

data class BoardPost(
    val id: String,
    val board: String,
    val author: String,
    val title: String,
    val text: String,
    val bodyNodes: List<MarkupNode> = emptyList(),
    val attachments: List<ChatAttachment> = emptyList(),
    val score: Long,
    val comments: Long,
    val depth: Int,
    val parentId: String? = null,
    val time: Long,
    val pinned: Boolean = false,
    val locked: Boolean = false,
)

data class SpaceMemberItem(
    val address: String,
    val role: String,
    val banned: Boolean = false,
    val muted: Boolean = false,
)

data class SpaceJoinRequestItem(
    val address: String,
    val note: String = "",
    val created: Long = 0L,
)

data class SpaceRoleInfo(
    val address: String,
    val isGroup: Boolean,
    val isPrivate: Boolean,
    val myRole: String,
    val canPost: Boolean,
    val canModerate: Boolean,
    val canBan: Boolean,
    val canPin: Boolean,
    val canSettings: Boolean,
    val canMembers: Boolean,
    val canPromote: Boolean,
    val joinMode: String = "open",
    val postingMode: String = "members",
    val topic: String = "",
    val rules: String = "",
    val cleanupMs: Long = 0L,
    val members: List<SpaceMemberItem> = emptyList(),
    val joinRequests: List<SpaceJoinRequestItem> = emptyList(),
)

interface BoardApi {
    suspend fun list(): List<SpaceSummary> = emptyList()

    suspend fun directory(domain: String, query: String, page: Long): List<SpaceSummary> = emptyList()

    suspend fun follow(address: String, subscribe: Boolean) {}

    suspend fun create(name: String, title: String, description: String): SpaceSummary =
        error("Boards unavailable")

    suspend fun timeline(limit: Int): List<BoardPost> = emptyList()

    suspend fun posts(address: String, sort: String, page: Long): List<BoardPost> = emptyList()

    suspend fun comments(address: String, postId: String): List<BoardPost> = emptyList()

    suspend fun writePost(address: String, parentId: String, title: String, text: String) {}

    suspend fun vote(address: String, itemId: String, value: Int): BoardPost = error("Voting unavailable")

    suspend fun exportPost(address: String, postId: String, password: String): ByteArray = ByteArray(0)
}

interface SpaceApi {
    suspend fun createGroupWithOptions(
        domain: String,
        slug: String,
        title: String,
        description: String,
        privateSpace: Boolean,
    ): Conversation = error("Private/cross-server group creation unavailable")

    suspend fun deleteGroup(address: String): Unit = error("Group deletion unavailable")

    suspend fun groupRoleInfo(address: String): SpaceRoleInfo = error("Group roles unavailable")

    suspend fun inviteToGroup(address: String, peer: String, role: String = "member"): Unit =
        error("Invitations unavailable")

    suspend fun requestJoinGroup(address: String, note: String = ""): Unit = error("Join requests unavailable")

    suspend fun answerGroupJoinRequest(address: String, peer: String, approve: Boolean): Unit =
        error("Join requests unavailable")

    suspend fun setGroupMemberRole(address: String, peer: String, role: String): Unit =
        error("Role management unavailable")

    suspend fun moderateGroupMember(address: String, peer: String, action: String): Unit =
        error("Moderation unavailable")

    suspend fun moderateGroupMessage(address: String, messageId: String, action: String): Unit =
        error("Moderation unavailable")

    suspend fun setGroupProperty(address: String, name: String, value: String): Unit =
        error("Group settings unavailable")

    suspend fun setGroupPicture(address: String, bytes: ByteArray?): Unit = error("Group picture unavailable")

    suspend fun createBoardWithOptions(
        domain: String,
        slug: String,
        title: String,
        description: String,
        privateSpace: Boolean,
    ): SpaceSummary = error("Private/cross-server board creation unavailable")

    suspend fun deleteBoard(address: String): Unit = error("Board deletion unavailable")

    suspend fun boardRoleInfo(address: String): SpaceRoleInfo = error("Board roles unavailable")

    suspend fun inviteToBoard(address: String, peer: String, role: String = "member"): Unit =
        error("Board invitations unavailable")

    suspend fun requestJoinBoard(address: String, member: String, note: String = ""): Unit =
        error("Board join requests unavailable")

    suspend fun setBoardMemberRole(address: String, peer: String, role: String): Unit =
        error("Board roles unavailable")

    suspend fun moderateBoardMember(address: String, peer: String, action: String): Unit =
        error("Board moderation unavailable")

    suspend fun moderateBoardItem(address: String, itemId: String, action: String): Unit =
        error("Board moderation unavailable")

    suspend fun editBoardItem(address: String, itemId: String, title: String, text: String): Unit =
        error("Board editing unavailable")

    suspend fun deleteBoardItem(address: String, itemId: String): Unit = error("Board deletion unavailable")

    suspend fun setBoardProperty(address: String, name: String, value: String): Unit =
        error("Board settings unavailable")

    suspend fun setBoardPicture(address: String, bytes: ByteArray?): Unit = error("Board picture unavailable")
}

internal object DefaultBoardApi : BoardApi

internal object DefaultSpaceApi : SpaceApi
