package net.cculture.intouch.net

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import net.cculture.intouch.core.Crypto
import net.cculture.intouch.core.Frame
import net.cculture.intouch.core.FrameType
import net.cculture.intouch.core.Frames
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Runs the real iroh core (the same Rust library the APK ships) on the host JVM:
 * two endpoints, a ticket, a QUIC connection and an InTouch frame. This is the
 * closest thing to a device test until an emulator is available.
 */
class IrohTransportTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val transports = mutableListOf<IrohTransport>()

    @After
    fun tearDown() {
        runBlocking {
            transports.forEach { it.stopAndWait() }
        }
        transports.clear()
        scope.cancel()
    }

    @Test
    fun twoEndpointsExchangeAFrameOverATicket() = runBlocking {
        val received = CompletableDeferred<Frame>()
        val server = IrohTransport(scope) { link ->
            scope.launch(Dispatchers.IO) {
                val frame = Frames.read(link)
                if (frame != null) received.complete(frame)
                link.close()
            }
        }
        val client = IrohTransport(scope) { }
        transports += server
        transports += client

        val ticket = server.start(Crypto.randomBytes(32), relays = false, discovery = false)
        client.start(Crypto.randomBytes(32), relays = false, discovery = false)

        val link = withTimeout(20_000) { client.dial(ticket) }
        assertEquals("iroh link should carry the ticket for later dialling", ticket, link.ticket)
        Frames.write(link, FrameType.MESSAGE, "hello over quic".toByteArray())

        val frame = withTimeout(20_000) { received.await() }
        assertEquals(FrameType.MESSAGE, frame.type)
        assertArrayEquals("hello over quic".toByteArray(), frame.payload)
        link.close()
    }

    @Test
    fun ticketSurvivesAPairingCode() = runBlocking {
        val server = IrohTransport(scope) { }
        transports += server
        val ticket = server.start(Crypto.randomBytes(32), relays = false, discovery = false)
        val identity = net.cculture.intouch.core.Identity.create("Ada")
        val pairing = net.cculture.intouch.core.PairingInfo.from(
            identity.toPublic(),
            null,
            null,
            ticket,
        )
        val parsed = net.cculture.intouch.core.PairingInfo.parse(pairing.uri())
        assertEquals(
            "an endpoint ticket must pass the pairing-code parser unchanged",
            ticket,
            parsed?.ticket,
        )
    }
}
