package net.cculture.intouch

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.cculture.intouch.core.Crypto
import net.cculture.intouch.core.DisplayName
import net.cculture.intouch.core.Envelope
import net.cculture.intouch.core.Handle
import net.cculture.intouch.core.Identity
import net.cculture.intouch.core.NameProtocol
import net.cculture.intouch.core.PairingInfo
import net.cculture.intouch.core.Passphrase
import net.cculture.intouch.core.Protocol
import net.cculture.intouch.core.PublicIdentity
import net.cculture.intouch.core.Recovery
import net.cculture.intouch.core.RecoveryKit
import net.cculture.intouch.core.SafetyNumber
import net.cculture.intouch.core.WireMessage
import net.cculture.intouch.data.ChatSummary
import net.cculture.intouch.data.DeliveryState
import net.cculture.intouch.data.DiscoveredPeer
import net.cculture.intouch.data.IdentityStore
import net.cculture.intouch.data.IntouchDatabase
import net.cculture.intouch.data.MessageRecord
import net.cculture.intouch.data.NameRegistry
import net.cculture.intouch.data.NetStatus
import net.cculture.intouch.data.PeerRecord
import net.cculture.intouch.data.SecurityStore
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
    data object Lock : Route
    data object Recovery : Route
    data object Backup : Route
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
    private val security = SecurityStore(context, vault)
    private val names = NameRegistry(context)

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
    var handleDraft by mutableStateOf("")
    var manualAddress by mutableStateOf("")
    var busy by mutableStateOf(false)

    /** True on a cold start with a lock configured, and after "Lock now". */
    var locked by mutableStateOf(false)
        private set
    var myHandle by mutableStateOf<String?>(null)
        private set

    /** A freshly created kit, shown once so the user can write it down. */
    var pendingKit by mutableStateOf<RecoveryKit?>(null)
        private set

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
        myHandle = security.handle()
        if (!identityStore.exists()) {
            route = Route.Onboarding
            return
        }
        // A lock gates the identity itself: no endpoint, no database reads and no
        // messages until the phrase is entered. It is not a second copy of the key.
        if (security.lockEnabled()) {
            locked = true
            route = Route.Lock
            return
        }
        val existing = identityStore.load()
        if (existing == null) {
            route = Route.Onboarding
        } else {
            adopt(existing)
        }
    }

    fun resume() {
        if (locked) return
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

    fun createIdentity(passphrase: String): Boolean {
        val name = nameDraft.ifBlank { "Unnamed" }
        if (!DisplayName.isValid(nameDraft.ifBlank { " " })) {
            notice = "Pick a name of 1–32 characters."
            return false
        }
        val handle = Handle.normalize(handleDraft)
        if (handle == null) {
            notice = "Handles are 3–24 lowercase letters, digits, dots or single dashes."
            return false
        }
        if (Handle.isReserved(handle)) {
            notice = "@$handle is kept for the service. Choose another."
            return false
        }
        if (!Passphrase.isAcceptable(passphrase)) {
            notice = "Use at least three words you can remember."
            return false
        }
        if (busy) return false
        busy = true
        notice = null
        scope.launch {
            val outcome = withContext(Dispatchers.Default) {
                runCatching {
                    val created = Identity.create(name)
                    identityStore.save(created)
                    security.setHandle(handle)
                    security.setLock(passphrase)
                    val secret = identityStore.irohSecret()
                    val claim = NameProtocol.create(created, handle, null, 0, System.currentTimeMillis())
                    val published = names.publish(claim)
                    val kit = Recovery.create(created, secret, handle, claim.claim.seq)
                    security.setRecoveryKit(kit)
                    Triple(created, kit, published)
                }
            }
            busy = false
            outcome.onSuccess { (created, kit, published) ->
                myHandle = handle
                pendingKit = kit
                adopt(created)
                openNetwork()
                InTouchService.start(context)
                route = Route.Backup
                notice = if (published) {
                    "@$handle is bound to this device's key."
                } else {
                    "Identity created, but the handle could not be written to the local log."
                }
            }.onFailure {
                notice = "Could not create the identity: ${it.message ?: "unknown error"}"
            }
        }
        return true
    }

    /**
     * Unlock after a cold start or "Lock now".
     *
     * This checks the local phrase, then loads the identity from the Keystore. The
     * phrase never becomes the identity key; it only decides who may open this app.
     */
    fun unlock(passphrase: String) {
        if (busy) return
        busy = true
        notice = null
        scope.launch {
            val ok = withContext(Dispatchers.Default) { security.unlock(passphrase) }
            if (!ok) {
                busy = false
                notice = "That phrase does not match this device."
                return@launch
            }
            val existing = withContext(Dispatchers.Default) { identityStore.load() }
            busy = false
            if (existing == null) {
                route = Route.Onboarding
                notice = "No identity was found on this device."
                return@launch
            }
            locked = false
            myHandle = security.handle()
            adopt(existing)
            openNetwork()
            InTouchService.start(context)
        }
    }

    /** Close the session and gate the app behind the local phrase again. */
    fun lock() {
        if (!security.lockEnabled()) {
            notice = "Set an unlock phrase first."
            return
        }
        pause()
        identity = null
        locked = true
        myTicket = null
        chats = emptyList()
        messages = emptyList()
        activePeer = null
        nearby = emptyList()
        online = emptySet()
        pendingKit = null
        backStack.clear()
        route = Route.Lock
        notice = null
    }

    fun changePassphrase(currentPhrase: String, newPhrase: String) {
        if (!Passphrase.isAcceptable(newPhrase)) {
            notice = "Use at least three words you can remember."
            return
        }
        if (busy) return
        busy = true
        scope.launch {
            val changed = withContext(Dispatchers.Default) {
                if (!security.unlock(currentPhrase)) {
                    false
                } else {
                    security.setLock(newPhrase)
                    true
                }
            }
            busy = false
            notice = if (changed) "Unlock phrase changed." else "That phrase does not match this device."
        }
    }

    /** Add a lock and a recovery kit to an identity created before v0.3. */
    fun enableSecurity(passphrase: String) {
        val current = identity ?: return
        if (!Passphrase.isAcceptable(passphrase)) {
            notice = "Use at least three words you can remember."
            return
        }
        if (busy) return
        busy = true
        scope.launch {
            val outcome = withContext(Dispatchers.Default) {
                runCatching {
                    security.setLock(passphrase)
                    val previous = security.recoveryKit()
                    val kit = Recovery.create(
                        identity = current,
                        irohSecret = identityStore.irohSecret(),
                        handle = myHandle,
                        seq = currentSeq(current),
                        phrase = previous?.phrase,
                    )
                    security.setRecoveryKit(kit)
                    kit
                }
            }
            busy = false
            outcome.onSuccess { kit ->
                pendingKit = kit
                route = Route.Backup
            }.onFailure {
                notice = "Could not enable the lock: ${it.message ?: "unknown error"}"
            }
        }
    }

    fun recoveryKit(): RecoveryKit? = security.recoveryKit()

    val lockConfigured: Boolean get() = security.lockEnabled()

    val hasRecovery: Boolean get() = security.hasRecovery()

    fun finishBackup() {
        pendingKit = null
        route = Route.Chats
        backStack.clear()
        refreshChats()
    }

    /**
     * Claim or change this device's handle.
     *
     * The claim is signed by the identity key and mined, then checked against the
     * local log. A changed handle revokes the old one with a higher sequence so no
     * stale copy can keep pointing at this key.
     */
    fun claimHandle(raw: String): Boolean {
        val current = identity ?: return false
        val handle = Handle.normalize(raw)
        if (handle == null) {
            notice = "Handles are 3–24 lowercase letters, digits, dots or single dashes."
            return false
        }
        if (Handle.isReserved(handle)) {
            notice = "@$handle is kept for the service. Choose another."
            return false
        }
        if (handle == myHandle) {
            notice = "@$handle is already yours."
            return true
        }
        val owner = Crypto.b64(current.publicBytes)
        if (names.status(handle, owner) == NameRegistry.Status.TAKEN) {
            notice = "@$handle is already bound to another key on this device."
            return false
        }
        if (busy) return false
        busy = true
        notice = null
        scope.launch {
            val outcome = withContext(Dispatchers.Default) {
                runCatching {
                    val now = System.currentTimeMillis()
                    val claim = NameProtocol.create(current, handle, null, names.nextSequence(owner), now)
                    if (!names.publish(claim)) error("@$handle could not be claimed.")
                    val previous = myHandle
                    if (previous != null && previous != handle) {
                        names.publish(
                            NameProtocol.create(
                                identity = current,
                                handle = previous,
                                node = null,
                                seq = names.nextSequence(owner),
                                now = now,
                                revoked = true,
                            ),
                        )
                    }
                    security.setHandle(handle)
                    val kit = Recovery.create(
                        identity = current,
                        irohSecret = identityStore.irohSecret(),
                        handle = handle,
                        seq = claim.claim.seq,
                        phrase = security.recoveryKit()?.phrase,
                    )
                    security.setRecoveryKit(kit)
                    Triple(handle, claim.claim.seq, kit)
                }
            }
            busy = false
            outcome.onSuccess { (claimed, _, kit) ->
                myHandle = claimed
                pendingKit = kit
                route = Route.Backup
                notice = "@$claimed is bound to this device's key."
            }.onFailure {
                notice = it.message ?: "Could not claim that handle."
            }
        }
        return true
    }

    /**
     * Restore an identity from a recovery kit and republish its handle under a
     * higher sequence, so the new device supersedes the old claim instead of
     * racing it.
     */
    fun restoreIdentity(code: String, newPassphrase: String): Boolean {
        val kit = RecoveryKit.parse(code)
        if (kit == null) {
            notice = "That is not a complete InTouch recovery code."
            return false
        }
        if (!Passphrase.isAcceptable(newPassphrase)) {
            notice = "Choose an unlock phrase of at least three words."
            return false
        }
        if (busy) return false
        busy = true
        notice = null
        if (identity != null) pause()
        scope.launch {
            val outcome = withContext(Dispatchers.Default) {
                runCatching {
                    val restored = Recovery.restore(kit) ?: error("That phrase does not open this kit.")
                    identityStore.save(restored.identity, restored.irohSecret)
                    security.setHandle(restored.handle)
                    security.setLock(newPassphrase)
                    db.clearAll()
                    names.clear()
                    val claim = restored.handle?.let {
                        NameProtocol.create(
                            identity = restored.identity,
                            handle = it,
                            node = null,
                            seq = restored.seq + 1,
                            now = System.currentTimeMillis(),
                        )
                    }
                    val published = claim != null && names.publish(claim)
                    val seq = claim?.claim?.seq ?: restored.seq
                    val refreshed = Recovery.create(
                        identity = restored.identity,
                        irohSecret = restored.irohSecret,
                        handle = restored.handle,
                        seq = seq,
                        phrase = kit.phrase,
                    )
                    security.setRecoveryKit(refreshed)
                    Triple(restored.identity, restored.handle, published)
                }
            }
            busy = false
            outcome.onSuccess { (restored, handle, published) ->
                locked = false
                myHandle = handle
                adopt(restored)
                openNetwork()
                InTouchService.start(context)
                notice = when {
                    handle == null -> "Identity restored. Choose a handle in Settings."
                    published -> "Identity restored and @$handle re-published."
                    else -> "Identity restored. The handle could not be re-published."
                }
            }.onFailure {
                notice = "Could not restore: ${it.message ?: "invalid kit"}"
                if (identity != null) {
                    locked = false
                    openNetwork()
                    InTouchService.start(context)
                }
            }
        }
        return true
    }

    private fun currentSeq(current: Identity): Long {
        val owner = Crypto.b64(current.publicBytes)
        val resolved = myHandle?.let { names.resolve(it) }?.takeIf { it.claim.owner == owner }
        if (resolved != null) return resolved.claim.seq
        return names.all().filter { it.claim.owner == owner }.maxOfOrNull { it.claim.seq } ?: 0L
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
        if (route is Route.Backup && pendingKit != null) {
            notice = "Write down the recovery kit before you continue."
            return true
        }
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
        security.clear()
        names.clear()
        identity = null
        locked = false
        myHandle = null
        pendingKit = null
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
