package net.cculture.intouch.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.GeneralSecurityException

class CryptoTest {
    @Test
    fun `HKDF matches RFC 5869 test vector 1`() {
        val ikm = ByteArray(22) { 0x0b }
        val salt = ByteArray(13) { it.toByte() }
        val info = ByteArray(10) { (0xf0 + it).toByte() }
        val expected = Crypto.unhex("3cb25f25faacd57a90434f64d0362f2a" +
            "2d2d0a90cf1a5a4c5db02d56ecc4c5bf" +
            "34007208d5b887185865")
        val okm = Crypto.hkdf(ikm, salt, info, 42)
        assertArrayEquals(expected, okm)
    }

    @Test
    fun `ECDH is symmetric and key pairs are P-256`() {
        val a = Crypto.generateKeyPair()
        val b = Crypto.generateKeyPair()
        val ab = Crypto.ecdh(a.private, b.public)
        val ba = Crypto.ecdh(b.private, a.public)
        assertArrayEquals(ab, ba)
        assertEquals(32, ab.size)
    }

    @Test
    fun `signatures verify and tampering is rejected`() {
        val identity = Identity.create("Ada")
        val data = "hello".toByteArray()
        val signature = identity.sign(data)
        assertTrue(Crypto.verify(identity.keyPair.public, data, signature))
        assertFalse(Crypto.verify(identity.keyPair.public, "hello!".toByteArray(), signature))
    }

    @Test
    fun `AES-GCM round trip and authentication`() {
        val key = Crypto.randomBytes(32)
        val nonce = Crypto.randomBytes(12)
        val aad = "context".toByteArray()
        val plaintext = "the quiet part".toByteArray()
        val sealed = Crypto.aesGcmSeal(key, nonce, aad, plaintext)
        assertArrayEquals(plaintext, Crypto.aesGcmOpen(key, nonce, aad, sealed))

        val tampered = sealed.copyOf().also { it[0] = (it[0].toInt() xor 1).toByte() }
        try {
            Crypto.aesGcmOpen(key, nonce, aad, tampered)
            throw AssertionError("tampered ciphertext was accepted")
        } catch (_: GeneralSecurityException) {
            // expected
        }
    }

    @Test
    fun `identity handles are stable and derived from the public key`() {
        val identity = Identity.create("Ada")
        assertEquals(64, identity.fingerprint.length)
        assertEquals(32, identity.id.length)
        assertEquals(identity.fingerprint.take(32), identity.id)
        val restored = Identity.restore(
            identity.keyPair.private.encoded,
            identity.keyPair.public.encoded,
            identity.name,
        )
        assertEquals(identity.fingerprint, restored.fingerprint)
        assertNotEquals(0, identity.publicBytes.size)
    }
}
