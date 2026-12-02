package net.cculture.intouch.net

import computer.iroh.BiStream
import computer.iroh.Connection
import computer.iroh.Endpoint
import computer.iroh.EndpointAddr
import computer.iroh.EndpointBuilder
import computer.iroh.EndpointTicket
import computer.iroh.IrohException
import computer.iroh.RecvStream
import computer.iroh.RelayMode
import computer.iroh.SendStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Worldwide transport, modelled on the way Keet connects peers.
 *
 * A QUIC endpoint (iroh) keeps a stable public key, publishes its current
 * addresses, punches through NAT where it can and falls back to an encrypted
 * relay when it cannot. The relay forwards opaque QUIC packets: it can see that
 * two node IDs are talking and how much, never the message contents, which are
 * sealed twice — once by QUIC and again by the InTouch envelope.
 *
 * That is the deliberate trade: a relay is a server, but it is not a party that
 * can read, forge or silently reorder messages. v0.1's LAN code claimed zero
 * infrastructure; this class is why the docs no longer say that.
 */
class IrohTransport(
    private val scope: CoroutineScope,
    private val onIncoming: (PeerLink) -> Unit,
) {
    private val running = AtomicBoolean(false)
    private var endpoint: Endpoint? = null
    private var acceptJob: Job? = null
    private var shutdownJob: Job? = null

    @Volatile
    var lastError: String? = null
        private set

    val isRunning: Boolean get() = running.get() && endpoint != null

    /** Starts listening and returns the ticket this device can share. */
    suspend fun start(
        secretKey: ByteArray,
        relays: Boolean = true,
        discovery: Boolean = true,
    ): String {
        stopAndWait()
        val built = EndpointBuilder().apply {
            alpns(listOf(ALPN))
            secretKey(secretKey)
            when {
                !discovery -> applyMinimal()
                relays -> applyN0()
                else -> applyN0DisableRelay()
            }
            bindAddr("0.0.0.0:0")
        }.bind()
        endpoint = built
        running.set(true)
        lastError = null

        val ticket = EndpointTicket.fromAddr(built.addr()).toString()
        acceptJob = scope.launch(Dispatchers.IO) { acceptLoop(built) }
        return ticket
    }

    /** Dial a ticket. Throws [IrohException] when the peer cannot be reached. */
    suspend fun dial(ticket: String): PeerLink {
        val active = endpoint ?: throw IllegalStateException("The global listener is not running.")
        val destination = EndpointTicket.fromString(ticket).endpointAddr()
        val connection = withTimeout(CONNECT_TIMEOUT_MS) {
            active.connect(destination, ALPN)
        }
        val stream = try {
            withTimeout(STREAM_TIMEOUT_MS) { connection.openBi() }
        } catch (error: Exception) {
            runCatching { connection.close() }
            throw error
        }
        val remote = connection.remoteId().fmtShort()
        return IrohLink(
            stream = stream,
            connection = connection,
            remote = remote,
            ticket = ticket,
            outbound = true,
        )
    }

    fun stop() {
        running.set(false)
        val job = acceptJob
        acceptJob = null
        job?.cancel()
        val current = endpoint
        endpoint = null
        if (current != null) {
            runCatching { current.close() }
            // callers cannot suspend here; the ordered path is stopAndWait()
            shutdownJob = scope.launch(Dispatchers.IO) { runCatching { current.shutdown() } }
        }
    }

    /**
     * Fully releases the QUIC sockets. iroh binds a fixed local-discovery socket,
     * so a replacement endpoint cannot bind until the previous one has shut down.
     */
    suspend fun stopAndWait() {
        running.set(false)
        val job = acceptJob
        acceptJob = null
        job?.cancelAndJoin()
        shutdownJob?.join()
        shutdownJob = null
        val current = endpoint ?: return
        endpoint = null
        runCatching { withContext(Dispatchers.IO) { current.shutdown() } }
        runCatching { current.close() }
    }

    private suspend fun acceptLoop(active: Endpoint) {
        while (running.get() && scope.isActive) {
            val incoming = try {
                active.acceptNext()
            } catch (error: Exception) {
                if (!running.get()) return
                lastError = error.message ?: error::class.simpleName
                null
            } ?: continue

            scope.launch(Dispatchers.IO) {
                try {
                    val accepting = incoming.accept()
                    val connection = accepting.connect()
                    val remote = connection.remoteId()
                    val stream = withTimeout(STREAM_TIMEOUT_MS) { connection.acceptBi() }
                    val ticket = runCatching {
                        EndpointTicket.fromAddr(
                            EndpointAddr(remote, null, emptyList()),
                        ).toString()
                    }.getOrNull()
                    onIncoming(
                        IrohLink(
                            stream = stream,
                            connection = connection,
                            remote = remote.fmtShort(),
                            ticket = ticket,
                            outbound = false,
                        ),
                    )
                } catch (error: Exception) {
                    lastError = error.message ?: error::class.simpleName
                }
            }
        }
    }

    companion object {
        /** One protocol name for all InTouch traffic on this transport. */
        val ALPN: ByteArray = "intouch/1".toByteArray()
        const val CONNECT_TIMEOUT_MS = 30_000L
        const val STREAM_TIMEOUT_MS = 15_000L

        /** A relay preset that forwards ciphertext only; no message ever lands on disk. */
        fun relayModeFor(relays: Boolean): RelayMode =
            if (relays) RelayMode.defaultMode() else RelayMode.disabled()
    }
}

/** A bidirectional QUIC stream presented as a [PeerLink]. */
class IrohLink(
    private val stream: BiStream,
    private val connection: Connection,
    remote: String,
    override val ticket: String?,
    override val outbound: Boolean,
) : PeerLink {
    private val recv: RecvStream = stream.recv()
    private val send: SendStream = stream.send()
    private val closed = AtomicBoolean(false)

    override val label: String = "iroh:$remote"
    override val remoteHost: String = ""
    override val remotePort: Int = 0

    override suspend fun read(size: Int): ByteArray? {
        if (size <= 0) return ByteArray(0)
        val first = recv.read(1u)
        if (first.isEmpty()) return null
        if (size == 1) return first
        val rest = recv.readExact((size - 1).toUInt())
        return first + rest
    }

    override suspend fun write(bytes: ByteArray) {
        send.writeAll(bytes)
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        runCatching { stream.close() }
        runCatching { connection.close() }
    }
}
