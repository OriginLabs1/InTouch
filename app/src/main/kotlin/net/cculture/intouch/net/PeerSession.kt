package net.cculture.intouch.net

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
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
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.concurrent.atomic.AtomicBoolean

/**
 * One live, direct, end-to-end encrypted session. It performs the handshake,
 * then carries framed messages until the socket closes. There is no queue,
 * relay or mailbox: if the socket is gone, the message waits on the sender's
 * device and is retried on the next direct connection.
 */
class PeerSession(
    private val socket: Socket,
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
    private lateinit var input: InputStream
    private lateinit var output: OutputStream

    @Volatile
    var peer: PublicIdentity? = null
        private set

    @Volatile
    var verified: Boolean = false
        private set

    @Volatile
    var remoteHost: String = ""
        private set

    @Volatile
    var remotePort: Int = 0
        private set

    /** True when this device dialled the peer, so [remotePort] is their listening port. */
    val outbound: Boolean = role == Role.INITIATOR

    lateinit var keys: SessionKeys
        private set

    val peerId: String? get() = peer?.id
    val sessionId: String get() = if (::keys.isInitialized) keys.sessionId else ""

    suspend fun run() {
        try {
            withContext(Dispatchers.IO) {
                socket.tcpNoDelay = true
                socket.soTimeout = Protocol.HANDSHAKE_TIMEOUT_MS
                remoteHost = socket.inetAddress?.hostAddress.orEmpty()
                remotePort = socket.port
                input = BufferedInputStream(socket.getInputStream())
                output = BufferedOutputStream(socket.getOutputStream())

                performHandshake()
                socket.soTimeout = 90_000
                callbacks.onReady(this@PeerSession)
                startKeepAlive()
                readLoop()
            }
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
        runCatching { socket.close() }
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
                Frames.read(input) ?: break
            } catch (_: SocketTimeoutException) {
                break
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
        val frame = Frames.read(input) ?: throw HandshakeException("connection closed during handshake")
        if (frame.type != FrameType.HELLO || frame.payload.size > 8192) {
            throw HandshakeException("unexpected handshake frame")
        }
        return runCatching {
            json.decodeFromString(Hello.serializer(), String(frame.payload, Charsets.UTF_8))
        }.getOrElse { throw HandshakeException("malformed handshake") }
    }

    private suspend fun readAuth(): Auth {
        val frame = Frames.read(input) ?: throw HandshakeException("connection closed during handshake")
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
            Frames.write(output, type, payload)
        }
    }
}
