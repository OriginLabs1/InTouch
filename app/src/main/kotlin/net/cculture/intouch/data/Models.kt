package net.cculture.intouch.data

import net.cculture.intouch.core.PairingInfo

enum class DeliveryState { PENDING, SENT, DELIVERED }

data class PeerRecord(
    val id: String,
    val name: String,
    val publicKey: String,
    val fingerprint: String,
    val verified: Boolean,
    val lastSeen: Long,
    val lastHost: String?,
    val lastPort: Int?,
    /** iroh ticket for worldwide dialling; independent of the LAN address. */
    val lastTicket: String? = null,
)

data class MessageRecord(
    val id: String,
    val peerId: String,
    val outgoing: Boolean,
    val text: String,
    val at: Long,
    val state: DeliveryState,
    val read: Boolean,
)

data class ChatSummary(
    val peer: PeerRecord,
    val lastMessage: String?,
    val lastAt: Long,
    val unread: Int,
    val pending: Int,
    val online: Boolean,
)

data class DiscoveredPeer(
    val serviceName: String,
    val id: String,
    val name: String,
    val publicKey: String,
    val fingerprint: String,
    val host: String,
    val port: Int,
) {
    fun pairingInfo(): PairingInfo = PairingInfo(
        id = id,
        name = name,
        publicKey = publicKey,
        host = host,
        port = port,
    )
}

data class NetStatus(
    val listening: Boolean = false,
    val address: String? = null,
    val port: Int = 0,
    val discovering: Boolean = false,
    val verifying: Boolean = false,
    val note: String? = null,
)

data class SessionStatus(
    val peerId: String,
    val sessionId: String,
    val since: Long,
)
