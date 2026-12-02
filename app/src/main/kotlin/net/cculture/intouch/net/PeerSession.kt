package net.cculture.intouch.net

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import net.cculture.intouch.core.Auth
import net.cculture.intouch.core.Crypto
import net.cculture.intouch.core.Envelope
import net.cculture.intouch.core.FrameType
import net.cculture.intouch.core.Frames
import net.cculture.intouch.core.Handshake
import net.cculture.intouch.core.HandshakeException
import net.cculture.intouch.core.Hello
import net.cculture.intouch.core.Identity
import net.cculture.intouch.core.Protocol
import net.cculture.intouch.core.PublicIdentity
import net.cculture.intouch.core.SessionKeys
import net.cculture.intouch.core.WireMessage
import java.util.concurrent.atomic.AtomicBoolean

/**
 * One live, end-to-end encrypted session. It performs the identity handshake,
 * then carries framed messages until the link closes. The transport underneath
 * may be a LAN socket or an iroh QUIC stream; nothing above this class changes.
 *
 * There is still no server-side queue: if the link is gone, the message waits on
 * the sender's device and is retried on the next connection. Offline delivery is
 * the v0.3 blind-replica work, not something this class pretends to do.
 */
class PeerSession(
    private val link: PeerLink,
    private val role: Role,
    private val identity: Identity,
    private val expected: PublicIdentity?,
    private val expectedVerified: Boolean,
    private val scope: CoroutineScope,
    private val callbacks: Callbacks,
) {
    enum class Role { INITIATOR, RESPONDER }

    interface Callbacks {
        fun onReady(session: PeerSession)
        fun onMessage(session: PeerSession, message: WireMessage)
        fun onDelivered(session: PeerSession, messageId: String)
        fun onTyping(session: PeerSession)
        fun onClosed(session: PeerSession)
        fun onError(session: PeerSession?, error: Throwable)
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val writeMutex = Mutex()
    private val closed = AtomicBoolean(false)
    private var keepAlive: Job? = null

    @Volatile
    var peer: PublicIdentity? = null
        private set

    @Volatile
    var verified: Boolean = false
        private set

    val remoteHost: String = link.remoteHost
    val remotePort: Int = link.remotePort

    /** The peer's iroh ticket when this link came from the global transport. */
    val ticket: String? get() = link.ticket

    /** True when this device dialled the peer. */
    val outbound: Boolean = role == Role.INITIATOR

    lateinit var keys: SessionKeys
        private set

    val peerId: String? get() = peer?.id
    val sessionId: String get() = if (::keys.isInitialized) keys.sessionId else ""
    val route: String get() = link.label

    suspend fun run() {
        try {
            withTimeout(Protocol.HANDSHAKE_TIMEOUT_MS.toLong()) { performHandshake() }
            callbacks.onReady(this@PeerSession)
            startKeepAlive()
            readLoop()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            if (!closed.get()) callbacks.onError(this@PeerSession, error)
        } finally {
            close()
            callbacks.onClosed(this@PeerSession)
        }
    }

    suspend fun sendMessage(message: WireMessage) {
        val payload = Envelope.seal(keys.send, keys.sessionId, message)
        write(FrameType.MESSAGE, payload)
    }

    fun close() {
        if (!closed.compareAndSet(false, true)) return
        keepAlive?.cancel()
        keepAlive = null
        runCatching { link.close() }
    }

    private suspend fun performHandshake() {
        val ephemeral = Crypto.generateKeyPair()
        val nonce = Crypto.randomBytes(32)
        val myHello = Handshake.createHello(identity, ephemeral.public, nonce)
        val myHelloBytes = json.encodeToString(Hello.serializer(), myHello).toByteArray(Charsets.UTF_8)

        if (role == Role.INITIATOR) {
            write(FrameType.HELLO, myHelloBytes)
            val remoteHello = readHello()
            val verifiedRemote = Handshake.verifyHello(remoteHello)
            val transcript = Handshake.transcript(myHello, remoteHello)
            write(
                FrameType.AUTH,
                json.encodeToString(Auth.serializer(), Handshake.createAuth(identity, transcript))
                    .toByteArray(Charsets.UTF_8),
            )
            val remoteAuth = readAuth()
            if (!Handshake.verifyAuth(verifiedRemote, transcript, remoteAuth)) {
                throw HandshakeException("peer authentication failed")
            }
            keys = Handshake.initiatorKeys(myHello, remoteHello, ephemeral.private, identity.keyPair.private)
            accept(verifiedRemote)
        } else {
            val remoteHello = readHello()
            val verifiedRemote = Handshake.verifyHello(remoteHello)
            val transcript = Handshake.transcript(remoteHello, myHello)
            write(FrameType.HELLO, myHelloBytes)
            write(
                FrameType.AUTH,
                json.encodeToString(Auth.serializer(), Handshake.createAuth(identity, transcript))
                    .toByteArray(Charsets.UTF_8),
            )
            val remoteAuth = readAuth()
            if (!Handshake.verifyAuth(verifiedRemote, transcript, remoteAuth)) {
                throw HandshakeException("peer authentication failed")
            }
            keys = Handshake.responderKeys(myHello, remoteHello, ephemeral.private, identity.keyPair.private)
            accept(verifiedRemote)
        }
    }

    private fun accept(remote: net.cculture.intouch.core.VerifiedHello) {
        val remoteIdentity = PublicIdentity.from(remote.hello.pk, remote.hello.name)
        if (expected != null) {
            if (remoteIdentity.id != expected.id || remoteIdentity.publicKey != expected.publicKey) {
                throw HandshakeException("the device answered with a different identity")
            }
        }
        if (remoteIdentity.id == identity.id) throw HandshakeException("cannot connect to this device")
        peer = remoteIdentity
        verified = expectedVerified
    }

    private suspend fun readLoop() {
        while (!closed.get()) {
            val frame = try {
                Frames.read(link) ?: break
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                break
            }
            when (frame.type) {
                FrameType.MESSAGE -> {
                    val remotePeer = peer ?: break
                    val message = try {
                        Envelope.open(keys.receive, keys.sessionId, frame.payload)
                    } catch (_: Exception) {
                        continue
                    }
                    callbacks.onMessage(this, message)
                    runCatching { write(FrameType.ACK, message.id.toByteArray(Charsets.UTF_8)) }
                    if (closed.get()) break
                    if (remotePeer.id.isEmpty()) break
                }

                FrameType.ACK -> {
                    val id = String(frame.payload, Charsets.UTF_8)
                    if (Envelope.isMessageId(id)) callbacks.onDelivered(this, id)
                }

                FrameType.PING -> runCatching { write(FrameType.PONG) }
                FrameType.PONG -> Unit
                FrameType.TYPING -> callbacks.onTyping(this)
                FrameType.BYE -> break
                else -> Unit
            }
        }
    }

    private suspend fun readHello(): Hello {
        val frame = Frames.read(link) ?: throw HandshakeException("connection closed during handshake")
        if (frame.type != FrameType.HELLO || frame.payload.size > 8192) {
            throw HandshakeException("unexpected handshake frame")
        }
        return runCatching {
            json.decodeFromString(Hello.serializer(), String(frame.payload, Charsets.UTF_8))
        }.getOrElse { throw HandshakeException("malformed handshake") }
    }

    private suspend fun readAuth(): Auth {
        val frame = Frames.read(link) ?: throw HandshakeException("connection closed during handshake")
        if (frame.type != FrameType.AUTH || frame.payload.size > 1024) {
            throw HandshakeException("unexpected authentication frame")
        }
        return runCatching {
            json.decodeFromString(Auth.serializer(), String(frame.payload, Charsets.UTF_8))
        }.getOrElse { throw HandshakeException("malformed authentication") }
    }

    private fun startKeepAlive() {
        keepAlive = scope.launch(Dispatchers.IO) {
            while (isActive && !closed.get()) {
                delay(Protocol.HEARTBEAT_MS)
                if (closed.get()) break
                try {
                    write(FrameType.PING)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    close()
                    break
                }
            }
        }
    }

    private suspend fun write(type: Int, payload: ByteArray = ByteArray(0)) {
        writeMutex.withLock {
            if (closed.get()) throw IllegalStateException("session closed")
            Frames.write(link, type, payload)
        }
    }
}
