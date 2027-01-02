package net.nosial.socialapp.model

import uniffi.socialapp_core.Account

internal class UniffiContactApi(private val raw: Account) : ContactApi {
    override suspend fun list(): List<ContactItem> = mapErrors {
        raw.contacts().map { it.toModel() }
    }

    override suspend fun request(address: String) = mapErrors { raw.requestContact(address) }

    override suspend fun update(address: String, displayName: String, notes: String) = mapErrors {
        raw.updateContact(address, displayName, notes)
    }

    override suspend fun setTrust(address: String, trusted: Boolean) = mapErrors {
        raw.setContactTrust(address, trusted)
    }

    override suspend fun setBlocked(address: String, blocked: Boolean) = mapErrors {
        raw.setContactBlocked(address, blocked)
    }

    override suspend fun delete(address: String) = mapErrors { raw.deleteContact(address) }

    override suspend fun requests(): List<ContactRequestItem> = mapErrors {
        raw.contactRequests().map { ContactRequestItem(it.id, it.from, it.note, it.time) }
    }

    override suspend fun answerRequest(id: String, accept: Boolean) = mapErrors {
        raw.answerContactRequest(id, accept)
    }

    override suspend fun acceptKeyChange(address: String) = mapErrors {
        raw.acceptContactKeyChange(address)
    }

    override suspend fun relationshipsProblem(): String = mapErrors { raw.relationshipsProblem() }

    override suspend fun lists(): List<ContactList> = mapErrors {
        raw.contactLists().map { ContactList(it.id, it.name, it.members) }
    }

    override suspend fun saveList(list: ContactList) = mapErrors {
        raw.saveContactList(uniffi.socialapp_core.ContactList(list.id, list.name, list.members))
    }

    override suspend fun deleteList(id: String) = mapErrors { raw.deleteContactList(id) }

    override suspend fun invites(): List<ContactInvite> = mapErrors {
        raw.contactInvites().map { ContactInvite(it.id, it.link) }
    }

    override suspend fun createInvite(): String = mapErrors { raw.createContactInvite() }

    override suspend fun revokeInvite(id: String) = mapErrors { raw.revokeContactInvite(id) }

    override fun inviteAddress(link: String): String = mapErrors { raw.contactInviteAddress(link) }

    override suspend fun openInvite(link: String) = mapErrors { raw.openContactInvite(link) }

    override suspend fun exportCard(address: String, password: String): ByteArray = mapErrors {
        raw.exportContactCard(address, password)
    }

    override suspend fun importCard(bytes: ByteArray, password: String): String = mapErrors {
        raw.importContactCard(bytes, password)
    }

    override suspend fun access(address: String): ContactAccess = mapErrors {
        raw.contactAccess(address).let {
            ContactAccess(
                fingerprint = it.fingerprint,
                previousAddresses = it.previousAddresses,
                issued = it.issued,
                received = it.received,
                gone = it.gone,
                newFingerprint = it.newFingerprint,
                currentAddress = it.currentAddress,
                keyChanged = it.keyChanged,
                replaced = it.replaced,
                deleted = it.deleted,
                compromisedSessions = it.compromisedSessions.toInt(),
                conflict = it.conflict,
            )
        }
    }

    override suspend fun revokeGrant(address: String) = mapErrors { raw.revokeContactGrant(address) }
}

internal class UniffiProfileApi(private val raw: Account) : ProfileApi {
    override fun summary(): AccountProfile = mapErrors { raw.profile().toModel() }

    override suspend fun values(): List<ProfileValue> = mapErrors {
        raw.profileValues().map { ProfileValue(it.field, it.value, it.visibility, it.present) }
    }

    override suspend fun saveValue(original: ProfileValue, value: String, audience: String) = mapErrors {
        val field = with(original) {
            uniffi.socialapp_core.ProfileValue(this.field, this.value, visibility, present)
        }
        raw.saveProfileValue(field, value, audience)
    }

    override suspend fun deleteValue(name: String) = mapErrors { raw.deleteProfileValue(name) }

    override suspend fun image(): ByteArray? = mapErrors { raw.profileImage() }

    override suspend fun setImage(bytes: ByteArray?) = mapErrors { raw.setProfileImage(bytes) }

    override suspend fun setDiscoverable(discoverable: Boolean) = mapErrors {
        raw.setDiscoverable(discoverable)
    }

    override suspend fun resolveSocialLink(text: String): String = mapErrors { raw.resolveSocialLink(text) }
}
