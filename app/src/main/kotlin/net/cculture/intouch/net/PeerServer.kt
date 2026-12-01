package net.cculture.intouch.net

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import net.cculture.intouch.core.Protocol
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket

/**
 * A listening socket with no service behind it: it accepts direct connections
 * from another InTouch device and hands them to the session layer. Nothing is
 * proxied, stored or forwarded.
 *
 * The port is preferred rather than fixed: if 48211 is taken, the app falls back
 * to an ephemeral one and advertises it. Nothing depends on the number.
 */
class PeerServer(
    private val scope: CoroutineScope,
    private val onAccept: (Socket) -> Unit,
) {
    private var server: ServerSocket? = null
    private var acceptJob: Job? = null

    val port: Int get() = server?.localPort ?: 0

    fun start(preferredPort: Int = Protocol.DEFAULT_PORT): Int {
        stop()
        val socket = open(preferredPort)
        server = socket
        acceptJob = scope.launch(Dispatchers.IO) {
            while (isActive) {
                val client = try {
                    socket.accept()
                } catch (_: Exception) {
                    if (!isActive) break else continue
                }
                client.tcpNoDelay = true
                runCatching { onAccept(client) }
            }
        }
        return socket.localPort
    }

    private fun open(preferredPort: Int): ServerSocket {
        val preferred = ServerSocket()
        preferred.reuseAddress = true
        return try {
            preferred.bind(InetSocketAddress(preferredPort))
            preferred
        } catch (error: Exception) {
            runCatching { preferred.close() }
            if (preferredPort == 0) throw error
            val fallback = ServerSocket()
            fallback.reuseAddress = true
            fallback.bind(InetSocketAddress(0))
            fallback
        }
    }

    fun stop() {
        runCatching { server?.close() }
        server = null
        acceptJob?.cancel()
        acceptJob = null
    }
}
