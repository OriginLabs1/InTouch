package net.cculture.intouch.net

import net.cculture.intouch.core.Frames
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.EOFException
import java.net.Socket
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * One byte pipe to a peer, whatever carried it: a TCP socket on the local network
 * or a QUIC stream over iroh. [PeerSession] only knows this interface, so the
 * handshake, envelopes and delivery rules are identical on both.
 */
interface PeerLink : Frames.Channel {
    /** Human-readable route, used in logs and diagnostics, never sent to the peer. */
    val label: String

    /** The peer's iroh ticket, when this link can be re-dialled later. */
    val ticket: String?

    /** True when this device opened the link. */
    val outbound: Boolean

    val remoteHost: String

    val remotePort: Int

    fun close()
}

/** v0.1 local-network transport. Kept while iroh rolls out. */
class SocketLink(private val socket: Socket, override val outbound: Boolean) : PeerLink {
    private val input = BufferedInputStream(socket.getInputStream())
    private val output = BufferedOutputStream(socket.getOutputStream())

    override val label: String = "tcp:${socket.inetAddress?.hostAddress}:${socket.port}"
    override val ticket: String? = null
    override val remoteHost: String = socket.inetAddress?.hostAddress.orEmpty()
    override val remotePort: Int = socket.port

    override suspend fun read(size: Int): ByteArray? = withContext(Dispatchers.IO) {
        if (size <= 0) return@withContext ByteArray(0)
        val buffer = ByteArray(size)
        val first = input.read()
        if (first == -1) return@withContext null
        buffer[0] = first.toByte()
        var read = 1
        while (read < size) {
            val count = input.read(buffer, read, size - read)
            if (count < 0) throw EOFException("truncated frame")
            read += count
        }
        buffer
    }

    override suspend fun write(bytes: ByteArray) = withContext(Dispatchers.IO) {
        output.write(bytes)
        output.flush()
    }

    override fun close() {
        runCatching { socket.close() }
    }
}
