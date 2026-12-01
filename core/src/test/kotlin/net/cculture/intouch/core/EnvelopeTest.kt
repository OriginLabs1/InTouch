package net.cculture.intouch.core

import org.junit.Assert.assertEquals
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
