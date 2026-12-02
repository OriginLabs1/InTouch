package net.cculture.intouch

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import net.cculture.intouch.core.DisplayName
import net.cculture.intouch.core.Envelope
import net.cculture.intouch.core.Identity
import net.cculture.intouch.core.PairingInfo
import net.cculture.intouch.core.Protocol
import net.cculture.intouch.core.PublicIdentity
import net.cculture.intouch.core.SafetyNumber
import net.cculture.intouch.core.WireMessage
import net.cculture.intouch.data.ChatSummary
import net.cculture.intouch.data.DeliveryState
import net.cculture.intouch.data.DiscoveredPeer
import net.cculture.intouch.data.IdentityStore
import net.cculture.intouch.data.IntouchDatabase
import net.cculture.intouch.data.MessageRecord
import net.cculture.intouch.data.NetStatus
import net.cculture.intouch.data.PeerRecord
import net.cculture.intouch.data.Vault
import net.cculture.intouch.net.IrohTransport
import net.cculture.intouch.net.LanDiscovery
import net.cculture.intouch.net.LocalAddress
import net.cculture.intouch.net.PeerLink
import net.cculture.intouch.net.PeerServer
import net.cculture.intouch.net.PeerSession
import net.cculture.intouch.net.SessionManager

sealed interface Route {
    data object Loading : Route
    data object Onboarding : Route
    data object Chats : Route
    data class Chat(val peerId: String) : Route
    data object Nearby : Route
    data object MyCode : Route
    data object Settings : Route
    data class Verify(val peerId: String) : Route
    data object About : Route
}

/**
 * The whole app is this object: an identity, a local database, one local socket,
 * one worldwide iroh endpoint and the UI state. There is no backend to talk to.
 *
 * The controller lives in [InTouchApp] for the life of the process so a foreground
 * service can keep the endpoint open while the screen is off. When the process is
 * gone, nothing listens; a sender's message waits on their device and is retried
 * on the next connection. There is no server-side mailbox in this release.
 */
class InTouchController(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val vault = Vault()
    private val db = IntouchDatabase(context, vault)
    private val identityStore = IdentityStore(context, vault)

    private val iroh: IrohTransport = IrohTransport(scope) { link: PeerLink -> sessions.accept(link) }

    private val sessions: SessionManager = SessionManager(
        scope = scope,
        identityProvider = { identity },
        iroh = iroh,
        listener = object : SessionManager.Listener {
            override fun onSessionReady(session: PeerSession) = onReady(session)
            override fun onSessionMessage(session: PeerSession, message: WireMessage) =
                onIncoming(session, message)
            override fun onSessionDelivered(session: PeerSession, messageId: String) =
                onDelivered(session, messageId)
            override fun onSessionClosed(session: PeerSession) = onClosed(session)
            override fun onSessionError(message: String) {
                scope.launch { show(message) }
            }
        },
    )

    private val server = PeerServer(scope) { socket -> sessions.accept(socket) }
    private var discovery: LanDiscovery? = null
    var identity by mutableStateOf<Identity?>(null)
        private set
    var route by mutableStateOf<Route>(Route.Loading)
        private set
    var chats by mutableStateOf<List<ChatSummary>>(emptyList())
        private set
    var nearby by mutableStateOf<List<DiscoveredPeer>>(emptyList())
        private set
    var status by mutableStateOf(NetStatus())
        private set
    var myTicket by mutableStateOf<String?>(null)
        private set
    var messages by mutableStateOf<List<MessageRecord>>(emptyList())
        private set
    var activePeer by mutableStateOf<PeerRecord?>(null)
        private set
    var online by mutableStateOf<Set<String>>(emptySet())
        private set
    var notice by mutableStateOf<String?>(null)
    var nameDraft by mutableStateOf("")
    var manualAddress by mutableStateOf("")
    var busy by mutableStateOf(false)

    private val backStack = ArrayDeque<Route>()
    private var started = false

    /** True while an activity is on screen; used to decide whether to notify. */
    @Volatile
    var uiVisible: Boolean = false
        private set

    fun setUiVisible(visible: Boolean) {
        uiVisible = visible
    }

    fun start() {
        if (started) return
        started = true
        val existing = identityStore.load()
        if (existing == null) {
            route = Route.Onboarding
        } else {
            adopt(existing)
        }
    }

    fun resume() {
        if (identity == null) return
        if (status.listening) return
        openNetwork()
    }

    fun pause() {
        discovery?.stop()
        discovery = null
        sessions.closeAll()
        iroh.stop()
        myTicket = null
        server.stop()
        online = emptySet()
        status = status.copy(listening = false, discovering = false)
        InTouchService.stop(context)
    }

    // ---------------------------------------------------------------- identity

    fun createIdentity(): Boolean {
        val name = nameDraft.ifBlank { "Unnamed" }
        if (!DisplayName.isValid(nameDraft.ifBlank { " " })) {
            notice = "Pick a name of 1–32 characters."
            return false
        }
        busy = true
        val created = Identity.create(name)
        identityStore.save(created)
        busy = false
        adopt(created)
        openNetwork()
        notice = "Your identity lives on this device only."
        return true
    }

    fun rename(newName: String): Boolean {
        val current = identity ?: return false
        if (!DisplayName.isValid(newName)) {
            notice = "Names are 1–32 characters."
            return false
        }
        val updated = identityStore.updateName(current, newName)
        identity = updated
        notice = "Name updated."
        return true
    }

    private fun adopt(created: Identity) {
        identity = created
        nameDraft = created.name
        refreshChats()
        route = Route.Chats
    }

    private fun openNetwork() {
        val current = identity ?: return
        if (status.listening) return
        val port = server.start(Protocol.DEFAULT_PORT)
        status = status.copy(
            listening = true,
            address = LocalAddress.ipv4(),
            port = port,
            discovering = true,
        )
        scope.launch {
            runCatching { iroh.start(identityStore.irohSecret()) }
                .onSuccess { ticket ->
                    myTicket = ticket
                    show("Reachable worldwide.")
                }
                .onFailure { error ->
                    show("Global transport unavailable: ${error.message ?: "unknown error"}")
                }
        }
        val listener = object : LanDiscovery.Listener {
            override fun onPeer(peer: DiscoveredPeer) {
                scope.launch {
                    nearby = (nearby.filterNot { it.id == peer.id } + peer)
                        .sortedBy { it.name.lowercase() }
                    // Keep a stored contact's address fresh so "try again" reaches the new port.
                    db.peer(peer.id)?.let { existing ->
                        if (existing.lastHost != peer.host || existing.lastPort != peer.port) {
                            db.upsertPeer(
                                existing.copy(
                                    name = peer.name,
                                    lastHost = peer.host,
                                    lastPort = peer.port,
                                    lastSeen = System.currentTimeMillis(),
                                ),
                            )
                            refreshChats()
                        }
                    }
                }
            }

            override fun onPeerLost(serviceName: String) {
                scope.launch { nearby = nearby.filterNot { it.serviceName == serviceName } }
            }

            override fun onStatus(note: String?) {
                scope.launch { status = status.copy(note = note) }
            }
        }
        discovery = LanDiscovery(context, current.toPublic(), port, listener).also { it.start() }
    }

    // --------------------------------------------------------------- navigation

    fun go(target: Route) {
        if (route == target) return
        backStack.addLast(route)
        route = target
        if (target is Route.Chat) openChat(target.peerId)
    }

    fun back(): Boolean {
        val previous = backStack.removeLastOrNull() ?: return false
        route = previous
        if (previous is Route.Chat) openChat(previous.peerId) else {
            activePeer = null
            messages = emptyList()
        }
        return true
    }

    fun goRoot() {
        backStack.clear()
        activePeer = null
        messages = emptyList()
        route = Route.Chats
        refreshChats()
    }

    /**
     * Bottom-tab navigation. The tabs are roots, not a stack of their own: switching
     * to Invite or Settings leaves Chats underneath so Back still has one sensible step.
     */
    fun openRootTab(target: Route) {
        when (target) {
            Route.Chats -> goRoot()
            Route.MyCode, Route.Settings -> {
                goRoot()
                go(target)
            }
            else -> go(target)
        }
    }

    // -------------------------------------------------------------------- chats

    fun refreshChats() {
        val onlineIds = online
        chats = db.chats().map { it.copy(online = onlineIds.contains(it.peer.id)) }
    }

    fun openChat(peerId: String) {
        val peer = db.peer(peerId) ?: return
        activePeer = peer
        messages = db.messages(peerId)
        db.markRead(peerId)
        val current = route
        if (current is Route.Chat && current.peerId == peerId) route = current
        if (!sessions.isOnline(peerId)) {
            val ticket = peer.lastTicket
            if (ticket != null) {
                sessions.connectToTicket(ticket, peer.toPublic(), peer.verified)
            } else if (peer.lastHost != null && peer.lastPort != null) {
                sessions.connect(peer.lastHost, peer.lastPort, peer.toPublic(), peer.verified)
            }
        }
        refreshChats()
    }

    fun send(text: String) {
        val peer = activePeer ?: return
        val body = text.trim()
        if (body.isEmpty()) return
        if (body.toByteArray(Charsets.UTF_8).size > 32 * 1024) {
            notice = "That message is too long. Keep it under 32 KB."
            return
        }
        val message = WireMessage(Envelope.newId(), System.currentTimeMillis(), body)
        if (!db.insertOutgoing(peer.id, message)) return
        messages = db.messages(peer.id)
        scope.launch {
            if (sessions.send(peer.id, message)) {
                db.markSent(message.id)
                messages = db.messages(peer.id)
            } else {
                notice = "Saved on this device. It will go out when ${peer.name} is reachable."
            }
        }
    }

    private fun onReady(session: PeerSession) {
        val remote = session.peer ?: return
        scope.launch {
            val seen = System.currentTimeMillis()
            val existing = db.peer(remote.id)
            db.upsertPeer(
                PeerRecord(
                    id = remote.id,
                    name = remote.name,
                    publicKey = remote.publicKey,
                    fingerprint = remote.fingerprint,
                    verified = existing?.verified ?: session.verified,
                    lastSeen = seen,
                    lastHost = session.remoteHost.ifBlank { existing?.lastHost },
                    // An inbound socket's remote port is the peer's ephemeral source port,
                    // not their listening port. Only trust it when we dialled them.
                    lastPort = if (session.outbound) {
                        session.remotePort.takeIf { it > 0 } ?: existing?.lastPort
                    } else {
                        existing?.lastPort
                    },
                    lastTicket = session.ticket ?: existing?.lastTicket,
                ),
            )
            online = online + remote.id
            refreshChats()
            if (activePeer?.id == remote.id) {
                activePeer = db.peer(remote.id)
                messages = db.messages(remote.id)
                db.markRead(remote.id)
            }
            flush(remote.id)
        }
    }

    private fun flush(peerId: String) {
        scope.launch {
            val queued = db.pending(peerId)
            for (record in queued) {
                val sent = sessions.send(
                    peerId,
                    WireMessage(record.id, record.at, record.text),
                )
                if (!sent) break
                db.markSent(record.id)
            }
            if (activePeer?.id == peerId) messages = db.messages(peerId)
            refreshChats()
        }
    }

    private fun onIncoming(session: PeerSession, message: WireMessage) {
        val remote = session.peer ?: return
        scope.launch {
            val fresh = db.insertIncoming(remote.id, message)
            if (!fresh) return@launch
            val viewing = (route as? Route.Chat)?.peerId == remote.id
            if (viewing) {
                db.markRead(remote.id)
                messages = db.messages(remote.id)
            }
            refreshChats()
            if (!viewing) notice = "New message from ${remote.name}."
            if (!uiVisible) {
                Notifications.message(context, remote.name, message.text, remote.id)
            }
        }
    }

    private fun onDelivered(session: PeerSession, messageId: String) {
        val remote = session.peer ?: return
        scope.launch {
            db.markDelivered(messageId)
            if (activePeer?.id == remote.id) messages = db.messages(remote.id)
            refreshChats()
        }
    }

    private fun onClosed(session: PeerSession) {
        val peerId = session.peerId ?: return
        scope.launch {
            online = online - peerId
            refreshChats()
        }
    }

    // ------------------------------------------------------------------ pairing

    fun myPairing(): PairingInfo? {
        val current = identity ?: return null
        val host = status.address?.takeIf { status.port != 0 }
        val port = status.port.takeIf { it != 0 }
        if (host == null && myTicket == null) return null
        return PairingInfo.from(current.toPublic(), host, port, myTicket)
    }

    fun handleCode(raw: String): Boolean {
        val info = PairingInfo.parse(raw.trim())
        if (info == null) {
            notice = "That is not a valid InTouch code."
            return false
        }
        if (info.id == identity?.id) {
            notice = "That code belongs to this device."
            return false
        }
        val peer = db.peer(info.id)
        val stored = if (peer == null) {
            PeerRecord(
                id = info.id,
                name = info.name,
                publicKey = info.publicKey,
                fingerprint = info.fingerprint,
                // Scanning their code in person is an out-of-band check of this key.
                verified = true,
                lastSeen = System.currentTimeMillis(),
                lastHost = info.host,
                lastPort = info.port,
                lastTicket = info.ticket,
            )
        } else {
            peer.copy(
                name = info.name,
                publicKey = info.publicKey,
                fingerprint = info.fingerprint,
                verified = true,
                lastHost = info.host ?: peer.lastHost,
                lastPort = info.port ?: peer.lastPort,
                lastTicket = info.ticket ?: peer.lastTicket,
            )
        }
        db.upsertPeer(stored)
        val reachable = info.ticket
        val lanHost = info.host
        val lanPort = info.port
        if (reachable != null) {
            sessions.connectToTicket(reachable, info.identity, true)
        } else if (lanHost != null && lanPort != null) {
            sessions.connect(lanHost, lanPort, info.identity, true)
        }
        go(Route.Chat(info.id))
        notice = "Code scanned. That key is now pinned to ${info.name}."
        return true
    }

    fun connectManual(): Boolean {
        val text = manualAddress.trim()
        val separator = text.lastIndexOf(':')
        if (separator <= 0) {
            notice = "Use the form 192.168.1.20:48211."
            return false
        }
        val host = text.substring(0, separator).trim()
        val port = text.substring(separator + 1).trim().toIntOrNull()
        if (host.isEmpty() || port == null || port !in 1..65535 || ' ' in host) {
            notice = "Use the form 192.168.1.20:48211."
            return false
        }
        sessions.connect(host, port, null, false)
        notice = "Trying $host:$port directly."
        return true
    }

    fun connectTo(peer: DiscoveredPeer) {
        val existing = db.peer(peer.id)
        db.upsertPeer(
            PeerRecord(
                id = peer.id,
                name = peer.name,
                publicKey = peer.publicKey,
                fingerprint = peer.fingerprint,
                verified = existing?.verified ?: false,
                lastSeen = System.currentTimeMillis(),
                lastHost = peer.host,
                lastPort = peer.port,
            ),
        )
        sessions.connect(peer.host, peer.port, PublicIdentity.from(peer.publicKey, peer.name), existing?.verified ?: false)
        go(Route.Chat(peer.id))
    }

    fun connectTo(peer: PeerRecord) {
        val ticket = peer.lastTicket
        if (ticket != null) {
            sessions.connectToTicket(ticket, peer.toPublic(), peer.verified)
            notice = "Trying ${peer.name}."
            return
        }
        val host = peer.lastHost ?: return
        val port = peer.lastPort ?: return
        sessions.connect(host, port, peer.toPublic(), peer.verified)
        notice = "Trying ${peer.name} again."
    }

    // ------------------------------------------------------------ verification

    fun safetyNumber(peerId: String): String? {
        val me = identity ?: return null
        val peer = db.peer(peerId) ?: return null
        return runCatching {
            SafetyNumber.of(me.toPublic(), PublicIdentity.from(peer.publicKey, peer.name))
        }.getOrNull()
    }

    fun markVerified(peerId: String) {
        val peer = db.peer(peerId) ?: return
        db.upsertPeer(peer.copy(verified = true))
        if (activePeer?.id == peerId) activePeer = db.peer(peerId)
        refreshChats()
        notice = "Marked as verified on this device."
    }

    fun forgetPeer(peerId: String) {
        sessions.close(peerId)
        db.deletePeer(peerId)
        online = online - peerId
        backStack.clear()
        activePeer = null
        messages = emptyList()
        route = Route.Chats
        refreshChats()
        notice = "Contact and messages removed from this device."
    }

    fun clearEverything() {
        sessions.closeAll()
        iroh.stop()
        myTicket = null
        discovery?.stop()
        discovery = null
        server.stop()
        InTouchService.stop(context)
        Notifications.clearMessages(context)
        db.clearAll()
        identityStore.clear()
        identity = null
        status = NetStatus()
        online = emptySet()
        nearby = emptyList()
        chats = emptyList()
        messages = emptyList()
        activePeer = null
        backStack.clear()
        route = Route.Onboarding
        notice = "Everything stored by InTouch is gone."
    }

    fun dismissNotice() {
        notice = null
    }

    private fun show(message: String) {
        notice = message
    }

    private fun PeerRecord.toPublic(): PublicIdentity = PublicIdentity.from(publicKey, name)

    fun unreadTotal(): Int = chats.sumOf { it.unread }

    fun pendingTotal(): Int = chats.sumOf { it.pending }

    fun deliveryLabel(state: DeliveryState): String = when (state) {
        DeliveryState.PENDING -> "waiting to connect"
        DeliveryState.SENT -> "sent"
        DeliveryState.DELIVERED -> "delivered"
    }

    fun shorten(value: String, head: Int = 10): String =
        if (value.length <= head * 2) value else value.take(head) + "…" + value.takeLast(6)
}
