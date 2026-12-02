package net.cculture.intouch.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException

class EnvelopeTest {
    private val key = Crypto.randomBytes(32)
    private val session = Crypto.hex(Crypto.randomBytes(16))

    @Test
    fun `sealed messages round trip`() {
        val message = WireMessage(Envelope.newId(), System.currentTimeMillis(), "Meet me at the window.")
        val sealed = Envelope.seal(key, session, message)
        assertEquals(message, Envelope.open(key, session, sealed))
    }

    @Test
    fun `any byte change is rejected`() {
        val message = WireMessage(Envelope.newId(), System.currentTimeMillis(), "a private thing")
        val sealed = Envelope.seal(key, session, message)
        val tampered = sealed.copyOf().also { it[it.lastIndex] = (it[it.lastIndex].toInt() xor 1).toByte() }
        try {
            Envelope.open(key, session, tampered)
            throw AssertionError("tampered envelope was accepted")
        } catch (_: Exception) {
            // expected: authentication failure
        }
    }

    @Test
    fun `a different session cannot open the message`() {
        val message = WireMessage(Envelope.newId(), System.currentTimeMillis(), "hello")
        val sealed = Envelope.seal(key, session, message)
        try {
            Envelope.open(key, "another-session", sealed)
            throw AssertionError("wrong session was accepted")
        } catch (_: Exception) {
            // expected: AAD mismatch
        }
    }

    @Test
    fun `oversized and blank messages are refused`() {
        try {
            Envelope.validate(WireMessage(Envelope.newId(), 1, " "))
            throw AssertionError("blank message accepted")
        } catch (_: IllegalArgumentException) {
            // expected
        }
        val huge = "x".repeat(Protocol.MAX_MESSAGE_BYTES + 1)
        try {
            Envelope.validate(WireMessage(Envelope.newId(), 1, huge))
            throw AssertionError("oversized message accepted")
        } catch (_: IllegalArgumentException) {
            // expected
        }
    }
}

class FramesTest {
    @Test
    fun `frames survive a stream in order`() {
        val out = ByteArrayOutputStream()
        Frames.write(out, FrameType.HELLO, "one".toByteArray())
        Frames.write(out, FrameType.PING)
        Frames.write(out, FrameType.MESSAGE, ByteArray(50_000) { it.toByte() })
        val input = ByteArrayInputStream(out.toByteArray())
        assertEquals(FrameType.HELLO, Frames.read(input)!!.type)
        assertTrue(Frames.read(input)!!.payload.isEmpty())
        val big = Frames.read(input)!!
        assertEquals(ByteArray(50_000) { it.toByte() }.toList(), big.payload.toList())
        assertEquals(null, Frames.read(input))
    }

    @Test
    fun `truncated and oversized frames are refused`() {
        try {
            Frames.read(ByteArrayInputStream(byteArrayOf(0, 0, 0, 10, 1, 2)))
            throw AssertionError("truncated frame accepted")
        } catch (_: IOException) {
            // expected
        }
        try {
            Frames.read(ByteArrayInputStream(byteArrayOf(0x7f, 0, 0, 0, 1)))
            throw AssertionError("oversized frame accepted")
        } catch (_: IOException) {
            // expected
        }
    }
}

class PairingTest {
    @Test
    fun `pairing codes round trip special names`() {
        val identity = Identity.create("Ada Lovelace")
        val pairing = PairingInfo.from(identity.toPublic(), "192.168.1.42", 48211)
        val parsed = PairingInfo.parse(pairing.uri())!!
        assertEquals(pairing.id, parsed.id)
        assertEquals(pairing.name, parsed.name)
        assertEquals(pairing.publicKey, parsed.publicKey)
        assertEquals("192.168.1.42", parsed.host)
        assertEquals(48211, parsed.port)
        assertEquals(pairing.fingerprint, parsed.fingerprint)
    }

    @Test
    fun `a mismatched handle is rejected`() {
        val identity = Identity.create("Ada")
        val pairing = PairingInfo.from(identity.toPublic(), "10.0.0.2", 9000)
        val other = Identity.create("Grace")
        val tampered = pairing.uri().replace("id=${pairing.id}", "id=${other.id}")
        assertEquals(null, PairingInfo.parse(tampered))
    }

    @Test
    fun `garbage returns null instead of throwing`() {
        assertEquals(null, PairingInfo.parse("hello"))
        assertEquals(null, PairingInfo.parse("intouch://pair?v=1&id=zz"))
        assertEquals(null, PairingInfo.parse("intouch://pair?v=2&id=00"))
        assertEquals(null, PairingInfo.parse("https://example.com"))
    }

    @Test
    fun `a ticket-only code is enough to reach a peer`() {
        val identity = Identity.create("Ada")
        val ticket = "endpointa" + "a".repeat(44)
        val pairing = PairingInfo.from(identity.toPublic(), null, null, ticket)
        val parsed = PairingInfo.parse(pairing.uri())!!
        assertEquals(ticket, parsed.ticket)
        assertEquals(null, parsed.host)
        assertEquals(null, parsed.port)
        assert(parsed.hasGlobalRoute)
    }

    @Test
    fun `a passing ticket and a lan address can travel together`() {
        val identity = Identity.create("Ada")
        val ticket = "endpointa" + "b".repeat(44)
        val pairing = PairingInfo.from(identity.toPublic(), "10.0.0.7", 48211, ticket)
        val parsed = PairingInfo.parse(pairing.uri())!!
        assertEquals(ticket, parsed.ticket)
        assertEquals("10.0.0.7", parsed.host)
        assertEquals(48211, parsed.port)
        assert(parsed.hasLanRoute)
        assert(parsed.hasGlobalRoute)
    }

    @Test
    fun `version one codes still parse`() {
        val identity = Identity.create("Ada")
        val legacy = "intouch://pair?v=1&id=${identity.id}&name=Ada&pk=" +
            java.net.URLEncoder.encode(identity.toPublic().publicKey, "UTF-8") +
            "&h=192.168.0.9&p=48211"
        val parsed = PairingInfo.parse(legacy)!!
        assertEquals("192.168.0.9", parsed.host)
        assertEquals(48211, parsed.port)
        assertEquals(null, parsed.ticket)
    }

    @Test
    fun `a code with no route is rejected`() {
        val identity = Identity.create("Ada")
        assertThrows(IllegalArgumentException::class.java) {
            PairingInfo.from(identity.toPublic(), null, null, null)
        }
    }

    @Test
    fun `a share link round trips through the https fragment`() {
        val identity = Identity.create("Ada Lovelace")
        val ticket = "endpointa" + "c".repeat(44)
        val pairing = PairingInfo.from(identity.toPublic(), "10.0.0.7", 48211, ticket)
        val link = pairing.shareUri()
        assertTrue(link.startsWith("https://intouch.cculture.net/join#v=2&"))
        assertFalse(link.substringBefore('#').contains(pairing.publicKey))
        val parsed = PairingInfo.parse(link)!!
        assertEquals(pairing.id, parsed.id)
        assertEquals(pairing.name, parsed.name)
        assertEquals(pairing.publicKey, parsed.publicKey)
        assertEquals("10.0.0.7", parsed.host)
        assertEquals(48211, parsed.port)
        assertEquals(ticket, parsed.ticket)
    }

    @Test
    fun `the share link accepts a query payload but rejects other hosts and paths`() {
        val identity = Identity.create("Ada")
        val pairing = PairingInfo.from(identity.toPublic(), "10.0.0.7", 48211)
        val query = pairing.shareUri().substringAfter('#')
        assertNotNull(
            PairingInfo.parse("https://intouch.cculture.net/join?$query"),
        )
        assertEquals(null, PairingInfo.parse("https://evil.example/join#$query"))
        assertEquals(null, PairingInfo.parse("https://intouch.cculture.net/other#$query"))
        assertEquals(null, PairingInfo.parse("https://intouch.cculture.net.evil.example/join#$query"))
        assertEquals(null, PairingInfo.parse("https://user@intouch.cculture.net/join#$query"))
    }

    @Test
    fun `a global-only share link round trips`() {
        val identity = Identity.create("Grace")
        val ticket = "endpoint" + "d".repeat(45)
        val pairing = PairingInfo.from(identity.toPublic(), null, null, ticket)
        val parsed = PairingInfo.parse(pairing.shareUri())!!
        assertEquals(ticket, parsed.ticket)
        assertNull(parsed.host)
        assertNull(parsed.port)
    }

    @Test
    fun `a tampered share link is rejected`() {
        val identity = Identity.create("Ada")
        val pairing = PairingInfo.from(identity.toPublic(), "10.0.0.7", 48211)
        val other = Identity.create("Grace")
        val tampered = pairing.shareUri().replace("id=${pairing.id}", "id=${other.id}")
        assertEquals(null, PairingInfo.parse(tampered))
    }

    private fun assertThrows(type: Class<out Throwable>, block: () -> Unit) {
        try {
            block()
        } catch (error: Throwable) {
            if (type.isInstance(error)) return
            throw error
        }
        throw AssertionError("expected ${type.simpleName}")
    }

    @Test
    fun `safety numbers are symmetric and formatted`() {
        val a = Identity.create("Ada")
        val b = Identity.create("Grace")
        val ab = SafetyNumber.of(a.toPublic(), b.toPublic())
        val ba = SafetyNumber.of(b.toPublic(), a.toPublic())
        assertEquals(ab, ba)
        assertEquals(12, ab.split(" ").size)
        assertTrue(ab.split(" ").all { it.length == 5 && it.all(Char::isDigit) })
    }
}
