package net.cculture.intouch.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HandshakeTest {
    private data class Party(
        val identity: Identity,
        val ephemeral: java.security.KeyPair,
        val nonce: ByteArray,
    )

    private fun party(name: String): Party =
        Party(Identity.create(name), Crypto.generateKeyPair(), Crypto.randomBytes(32))

    @Test
    fun `both sides derive the same directional keys`() {
        val a = party("Ada")
        val b = party("Grace")

        val helloA = Handshake.createHello(a.identity, a.ephemeral.public, a.nonce)
        val helloB = Handshake.createHello(b.identity, b.ephemeral.public, b.nonce)
        val verifiedA = Handshake.verifyHello(helloA)
        val verifiedB = Handshake.verifyHello(helloB)

        val transcript = Handshake.transcript(helloA, helloB)
        val authA = Handshake.createAuth(a.identity, transcript)
        val authB = Handshake.createAuth(b.identity, transcript)
        assertTrue(Handshake.verifyAuth(verifiedA, transcript, authA))
        assertTrue(Handshake.verifyAuth(verifiedB, transcript, authB))

        val keysA = Handshake.initiatorKeys(helloA, helloB, a.ephemeral.private, a.identity.keyPair.private)
        val keysB = Handshake.responderKeys(helloB, helloA, b.ephemeral.private, b.identity.keyPair.private)

        assertArrayEquals(keysA.send, keysB.receive)
        assertArrayEquals(keysA.receive, keysB.send)
        assertEquals(keysA.sessionId, keysB.sessionId)
        assertFalse(keysA.send.contentEquals(keysA.receive))
    }

    @Test
    fun `a modified hello is rejected`() {
        val a = party("Ada")
        val hello = Handshake.createHello(a.identity, a.ephemeral.public, a.nonce)
        val tampered = hello.copy(name = "Mallory")
        try {
            Handshake.verifyHello(tampered)
            throw AssertionError("tampered hello was accepted")
        } catch (_: HandshakeException) {
            // expected
        }
    }

    @Test
    fun `an identity handle cannot be swapped`() {
        val a = party("Ada")
        val b = party("Grace")
        val hello = Handshake.createHello(a.identity, a.ephemeral.public, a.nonce)
        try {
            Handshake.verifyHello(hello.copy(id = b.identity.id))
            throw AssertionError("mismatched handle was accepted")
        } catch (_: HandshakeException) {
            // expected
        }
    }

    @Test
    fun `a third party cannot authenticate as a participant`() {
        val a = party("Ada")
        val b = party("Grace")
        val mallory = party("Mallory")

        val helloA = Handshake.createHello(a.identity, a.ephemeral.public, a.nonce)
        val helloB = Handshake.createHello(b.identity, b.ephemeral.public, b.nonce)
        val transcript = Handshake.transcript(helloA, helloB)

        val forged = Handshake.createAuth(mallory.identity, transcript)
        assertFalse(Handshake.verifyAuth(Handshake.verifyHello(helloA), transcript, forged))
    }
}
