package net.cculture.intouch.net

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import net.cculture.intouch.core.Envelope
import net.cculture.intouch.core.HandshakeException
import net.cculture.intouch.core.Identity
import net.cculture.intouch.core.Protocol
import net.cculture.intouch.core.PublicIdentity
import net.cculture.intouch.core.WireMessage
import java.net.ConnectException
import java.net.InetSocketAddress
import java.net.NoRouteToHostException
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

class SessionManager(
    private val scope: CoroutineScope,
    private val identityProvider: () -> Identity?,
    private val iroh: IrohTransport,
    private val listener: Listener,
) : PeerSession.Callbacks {

    interface Listener {
        fun onSessionReady(session: PeerSession)
        fun onSessionMessage(session: PeerSession, message: WireMessage)
        fun onSessionDelivered(session: PeerSession, messageId: String)
        fun onSessionClosed(session: PeerSession)
        fun onSessionError(message: String)
    }

    private val sessions = ConcurrentHashMap<String, PeerSession>()
    private val connecting: MutableSet<String> = Collections.newSetFromMap(ConcurrentHashMap())

    fun connect(host: String, port: Int, expected: PublicIdentity?, verified: Boolean) {
        val identity = identityProvider() ?: run {
            listener.onSessionError("Create your identity first.")
            return
        }
        if (port !in 1..65535) {
            listener.onSessionError("That address is not valid.")
            return
        }
        val key = expected?.id ?: "$host:$port"
        if (!connecting.add(key)) return
        scope.launch(Dispatchers.IO) {
            try {
                val socket = Socket()
                socket.connect(InetSocketAddress(host, port), Protocol.CONNECT_TIMEOUT_MS)
                val session = PeerSession(
                    link = SocketLink(socket, outbound = true),
                    role = PeerSession.Role.INITIATOR,
                    identity = identity,
                    expected = expected,
                    expectedVerified = verified,
                    scope = scope,
                    callbacks = this@SessionManager,
                )
                session.run()
            } catch (error: Exception) {
                listener.onSessionError(friendly(error))
            } finally {
                connecting.remove(key)
            }
        }
    }

    /** Dial a peer anywhere using the ticket from their pairing code. */
    fun connectToTicket(ticket: String, expected: PublicIdentity?, verified: Boolean) {
        val identity = identityProvider() ?: run {
            listener.onSessionError("Create your identity first.")
            return
        }
        val key = expected?.id ?: ticket
        if (!connecting.add(key)) return
        scope.launch(Dispatchers.IO) {
            try {
                val link = iroh.dial(ticket)
                PeerSession(
                    link = link,
                    role = PeerSession.Role.INITIATOR,
                    identity = identity,
                    expected = expected,
                    expectedVerified = verified,
                    scope = scope,
                    callbacks = this@SessionManager,
                ).run()
            } catch (error: Exception) {
                listener.onSessionError(friendly(error))
            } finally {
                connecting.remove(key)
            }
        }
    }

    fun accept(link: PeerLink) {
        val identity = identityProvider() ?: run {
            link.close()
            return
        }
        scope.launch(Dispatchers.IO) {
            PeerSession(
                link = link,
                role = PeerSession.Role.RESPONDER,
                identity = identity,
                expected = null,
                expectedVerified = false,
                scope = scope,
                callbacks = this@SessionManager,
            ).run()
        }
    }

    fun accept(socket: Socket) {
        accept(SocketLink(socket, outbound = false))
    }

    fun sessionFor(peerId: String): PeerSession? = sessions[peerId]

    fun onlinePeerIds(): Set<String> = sessions.keys.toSet()

    fun isOnline(peerId: String): Boolean = sessions.containsKey(peerId)

    suspend fun send(peerId: String, message: WireMessage): Boolean {
        val session = sessions[peerId] ?: return false
        return try {
            session.sendMessage(message)
            true
        } catch (_: Exception) {
            session.close()
            false
        }
    }

    fun close(peerId: String) {
        sessions[peerId]?.close()
    }

    fun closeAll() {
        sessions.values.forEach { it.close() }
        sessions.clear()
    }

    override fun onReady(session: PeerSession) {
        val peer = session.peer ?: return
        val previous = sessions.put(peer.id, session)
        if (previous != null && previous !== session) previous.close()
        listener.onSessionReady(session)
    }

    override fun onMessage(session: PeerSession, message: WireMessage) {
        listener.onSessionMessage(session, message)
    }

    override fun onDelivered(session: PeerSession, messageId: String) {
        listener.onSessionDelivered(session, messageId)
    }

    override fun onTyping(session: PeerSession) = Unit

    override fun onClosed(session: PeerSession) {
        val peerId = session.peerId
        if (peerId != null && sessions[peerId] === session) {
            sessions.remove(peerId)
            listener.onSessionClosed(session)
        }
    }

    override fun onError(session: PeerSession?, error: Throwable) {
        if (session == null || session.peer == null) {
            listener.onSessionError(friendly(error))
        }
    }

    private fun friendly(error: Throwable): String = when (error) {
        is HandshakeException -> "The other device could not be verified. Try a fresh code."
        is SocketTimeoutException -> "The connection timed out. Try again, or put both phones on the same Wi-Fi."
        is ConnectException, is NoRouteToHostException -> "No InTouch device answered at that address."
        is UnknownHostException -> "That address could not be found."
        else -> error.message?.takeIf { it.isNotBlank() }?.let { "Could not connect: $it" }
            ?: "The direct connection closed."
    }

    fun newMessage(text: String): WireMessage = WireMessage(
        id = Envelope.newId(),
        at = System.currentTimeMillis(),
        text = text,
    )
}
