package net.nosial.socialapp.model

import uniffi.socialapp_core.Account

internal class UniffiBoardApi(private val raw: Account) : BoardApi {
    override suspend fun list(): List<SpaceSummary> = mapErrors {
        raw.boards().map { it.toModel() }
    }

    override suspend fun directory(domain: String, query: String, page: Long): List<SpaceSummary> = mapErrors {
        raw.boardDirectory(domain, query, page).map { it.toModel() }
    }

    override suspend fun follow(address: String, subscribe: Boolean) = mapErrors {
        raw.followBoard(address, subscribe)
    }

    override suspend fun create(name: String, title: String, description: String): SpaceSummary = mapErrors {
        raw.createBoard(name, title, description).toModel()
    }

    override suspend fun timeline(limit: Int): List<BoardPost> = mapErrors {
        raw.boardTimeline(limit.toUInt()).map { it.toModel() }
    }

    override suspend fun posts(address: String, sort: String, page: Long): List<BoardPost> = mapErrors {
        raw.boardPosts(address, sort, page).map { it.toModel() }
    }

    override suspend fun comments(address: String, postId: String): List<BoardPost> = mapErrors {
        raw.postComments(address, postId).map { it.toModel() }
    }

    override suspend fun writePost(address: String, parentId: String, title: String, text: String) = mapErrors {
        raw.writePost(address, parentId, title, text)
    }

    override suspend fun vote(address: String, itemId: String, value: Int): BoardPost = mapErrors {
        raw.voteItem(address, itemId, value).toModel()
    }

    override suspend fun exportPost(address: String, postId: String, password: String): ByteArray = mapErrors {
        raw.exportPost(address, postId, password)
    }
}

internal class UniffiSpaceApi(private val raw: Account) : SpaceApi {
    override suspend fun createGroupWithOptions(
        domain: String,
        slug: String,
        title: String,
        description: String,
        privateSpace: Boolean,
    ): Conversation = mapErrors {
        raw.createGroupWithOptions(domain, slug, title, description, privateSpace).toModel()
    }

    override suspend fun deleteGroup(address: String) = mapErrors { raw.deleteGroup(address) }

    override suspend fun groupRoleInfo(address: String): SpaceRoleInfo = mapErrors {
        raw.groupRoleInfo(address).toModel()
    }

    override suspend fun inviteToGroup(address: String, peer: String, role: String) = mapErrors {
        raw.inviteToGroup(address, peer, role)
    }

    override suspend fun requestJoinGroup(address: String, note: String) = mapErrors {
        raw.requestJoinGroup(address, note)
    }

    override suspend fun answerGroupJoinRequest(address: String, peer: String, approve: Boolean) = mapErrors {
        raw.answerGroupJoinRequest(address, peer, approve)
    }

    override suspend fun setGroupMemberRole(address: String, peer: String, role: String) = mapErrors {
        raw.setGroupMemberRole(address, peer, role)
    }

    override suspend fun moderateGroupMember(address: String, peer: String, action: String) = mapErrors {
        raw.moderateGroupMember(address, peer, action)
    }

    override suspend fun moderateGroupMessage(address: String, messageId: String, action: String) = mapErrors {
        raw.moderateGroupMessage(address, messageId, action)
    }

    override suspend fun setGroupProperty(address: String, name: String, value: String) = mapErrors {
        raw.setGroupProperty(address, name, value)
    }

    override suspend fun setGroupPicture(address: String, bytes: ByteArray?) = mapErrors {
        raw.setGroupPicture(address, bytes)
    }

    override suspend fun createBoardWithOptions(
        domain: String,
        slug: String,
        title: String,
        description: String,
        privateSpace: Boolean,
    ): SpaceSummary = mapErrors {
        raw.createBoardWithOptions(domain, slug, title, description, privateSpace).toModel()
    }

    override suspend fun deleteBoard(address: String) = mapErrors { raw.deleteBoard(address) }

    override suspend fun boardRoleInfo(address: String): SpaceRoleInfo = mapErrors {
        raw.boardRoleInfo(address).toModel()
    }

    override suspend fun inviteToBoard(address: String, peer: String, role: String) = mapErrors {
        raw.inviteToBoard(address, peer, role)
    }

    override suspend fun requestJoinBoard(address: String, member: String, note: String) = mapErrors {
        raw.requestJoinBoard(address, member, note)
    }

    override suspend fun setBoardMemberRole(address: String, peer: String, role: String) = mapErrors {
        raw.setBoardMemberRole(address, peer, role)
    }

    override suspend fun moderateBoardMember(address: String, peer: String, action: String) = mapErrors {
        raw.moderateBoardMember(address, peer, action)
    }

    override suspend fun moderateBoardItem(address: String, itemId: String, action: String) = mapErrors {
        raw.moderateBoardItem(address, itemId, action)
    }

    override suspend fun editBoardItem(address: String, itemId: String, title: String, text: String) = mapErrors {
        raw.editBoardItem(address, itemId, title, text)
    }

    override suspend fun deleteBoardItem(address: String, itemId: String) = mapErrors {
        raw.deleteBoardItem(address, itemId)
    }

    override suspend fun setBoardProperty(address: String, name: String, value: String) = mapErrors {
        raw.setBoardProperty(address, name, value)
    }

    override suspend fun setBoardPicture(address: String, bytes: ByteArray?) = mapErrors {
        raw.setBoardPicture(address, bytes)
    }
}
