package net.cculture.intouch.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecoveryTest {

    @Test
    fun `the word list is exactly 256 unique words`() {
        assertEquals(256, Recovery.WORDS.size)
        assertEquals(256, Recovery.WORDS.toSet().size)
        assertTrue(Recovery.WORDS.all { it.matches(Regex("[a-z]{2,5}")) })
    }

    @Test
    fun `a generated phrase is 12 known words and is stable through canonicalisation`() {
        repeat(50) {
            val phrase = Recovery.generatePhrase()
            val words = requireNotNull(Recovery.words(phrase))
            assertEquals(12, words.size)
            assertEquals(phrase, Recovery.canonicalPhrase("  ${phrase.replace(" ", "   ")}  "))
        }
        assertFalse(Recovery.isValidPhrase("ace ace ace"))
        assertFalse(Recovery.isValidPhrase("ace ".repeat(12) + "nope"))
    }

    @Test
    fun `an identity can be sealed into a kit and restored`() {
        val identity = Identity.create("Ada Lovelace")
        val iroh = Crypto.randomBytes(32)
        val kit = Recovery.create(identity, iroh, "ada")

        val restored = requireNotNull(Recovery.restore(kit))
        assertEquals(identity.fingerprint, restored.identity.fingerprint)
        assertEquals(identity.name, restored.identity.name)
        assertEquals("ada", restored.handle)
        assertArrayEquals(iroh, restored.irohSecret)
        assertEquals(identity.id, restored.identity.id)
    }

    @Test
    fun `a wrong phrase or a damaged blob cannot open a kit`() {
        val identity = Identity.create("Ada")
        val kit = Recovery.create(identity, Crypto.randomBytes(32), null)

        val otherPhrase = Recovery.generatePhrase()
        assertNull(Recovery.restore(RecoveryKit(otherPhrase, kit.blob)))

        val damaged = kit.blob.dropLast(8) + "AAAAAAAA"
        assertNull(Recovery.restore(RecoveryKit(kit.phrase, damaged)))
        assertNull(Recovery.restore(RecoveryKit(kit.phrase, "not-base64")))
    }

    @Test
    fun `the recovery code round trips through a single string`() {
        val identity = Identity.create("Ada")
        val kit = Recovery.create(identity, Crypto.randomBytes(32), "ada")
        val code = kit.code()
        assertTrue(code.startsWith("intouch-recover:1:"))

        val parsed = requireNotNull(RecoveryKit.parse(code))
        assertEquals(kit.phrase, parsed.phrase)
        assertEquals(kit.blob, parsed.blob)
        assertEquals(identity.fingerprint, Recovery.restore(parsed)?.identity?.fingerprint)

        assertNull(RecoveryKit.parse("intouch-recover:1:ace ace:blob"))
        assertNull(RecoveryKit.parse("nonsense"))
    }

    @Test
    fun `a local unlock passphrase gates the session but never changes the key`() {
        val salt = Crypto.randomBytes(16)
        val phrase = "amber  river   stone"
        val verifier = Passphrase.verifier(phrase, salt)

        assertTrue(Passphrase.matches("Amber River Stone", salt, verifier))
        assertTrue(Passphrase.matches("  amber river stone ", salt, verifier))
        assertFalse(Passphrase.matches("amber river", salt, verifier))
        assertFalse(Passphrase.matches("amber river stone!", salt, verifier))

        assertTrue(Passphrase.isAcceptable("amber river stone"))
        assertFalse(Passphrase.isAcceptable("two words"))
        assertFalse(Passphrase.isAcceptable("a b c"))
    }

    @Test
    fun `canonical encoding rejects trailing garbage`() {
        val parts = arrayOf("a".toByteArray(), "bc".toByteArray())
        val encoded = Crypto.canonical(*parts)
        val decoded = requireNotNull(Crypto.uncanonical(encoded))
        assertEquals(2, decoded.size)
        assertArrayEquals(parts[1], decoded[1])
        assertNull(Crypto.uncanonical(encoded + byteArrayOf(0, 0)))
    }
}
