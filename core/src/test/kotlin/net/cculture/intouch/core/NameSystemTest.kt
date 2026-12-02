package net.cculture.intouch.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NameSystemTest {

    private val now = 1_800_000_000_000L
    private val day = 24L * 60 * 60 * 1000

    private fun claim(
        identity: Identity,
        handle: String,
        seq: Long,
        issuedAt: Long,
        lease: Long = 30 * day,
        revoked: Boolean = false,
    ): NameRecord = NameProtocol.create(
        identity = identity,
        handle = handle,
        node = "node-${identity.id.take(8)}",
        seq = seq,
        now = issuedAt,
        leaseMs = lease,
        revoked = revoked,
        powBits = 8,
    )

    @Test
    fun `handles are canonical, bounded and free of lookalikes`() {
        assertEquals("sam", Handle.normalize("  @SAM  "))
        assertEquals("ada.lovelace", Handle.normalize("Ada.Lovelace"))
        assertEquals("a-b.c", Handle.normalize("a-b.c"))
        assertNull(Handle.normalize("ab"))
        assertNull(Handle.normalize("-sam"))
        assertNull(Handle.normalize("sam-"))
        assertNull(Handle.normalize("sam--x"))
        assertNull(Handle.normalize("sam..x"))
        assertNull(Handle.normalize("sam_x"))
        assertNull(Handle.normalize("sam x"))
        assertNull(Handle.normalize("s\u0430m")) // Cyrillic 'а'
        assertNull(Handle.normalize("a".repeat(Handle.MAX_LENGTH + 1)))
        assertTrue(Handle.isReserved("admin"))
        assertTrue(Handle.isReserved("@Intouch"))
        assertEquals("@sam", Handle.display("Sam"))
        assertEquals("A3F9", Handle.tag("a3f9c0de"))
    }

    @Test
    fun `a signed claim verifies and survives a round trip`() {
        val identity = Identity.create("Ada")
        val record = claim(identity, "ada", seq = 0, issuedAt = now)
        assertTrue(NameProtocol.verify(record, now))

        val decoded = requireNotNull(NameProtocol.decode(NameProtocol.encode(record)))
        assertEquals(record, decoded)
        assertTrue(NameProtocol.verify(decoded, now))
    }

    @Test
    fun `tampering with any signed field is rejected`() {
        val identity = Identity.create("Ada")
        val record = claim(identity, "ada", seq = 0, issuedAt = now)

        val swappedOwner = Identity.create("Mallory")
        val forged = record.copy(
            claim = record.claim.copy(owner = Crypto.b64(swappedOwner.publicBytes)),
        )
        assertFalse(NameProtocol.verify(forged, now))

        assertFalse(NameProtocol.verify(record.copy(claim = record.claim.copy(handle = "eve")), now))
        assertFalse(NameProtocol.verify(record.copy(claim = record.claim.copy(seq = 9)), now))
        assertFalse(NameProtocol.verify(record.copy(claim = record.claim.copy(revoked = true)), now))
        assertFalse(NameProtocol.verify(record.copy(claim = record.claim.copy(expiresAt = now + 999 * day)), now))
        assertFalse(NameProtocol.verify(record.copy(nonce = record.nonce + 1), now))
    }

    @Test
    fun `proof of work is actually required`() {
        val identity = Identity.create("Ada")
        val hard = NameProtocol.create(identity, "ada", null, 0, now, powBits = 12)
        assertTrue(NameProtocol.verify(hard, now))
        // Re-labelling the same record as harder than it is must fail.
        assertFalse(NameProtocol.verify(hard.copy(powBits = 20), now))
        // And the recorded difficulty must be sane.
        assertFalse(NameProtocol.verify(hard.copy(powBits = 1), now))
    }

    @Test
    fun `first write wins while the lease is alive`() {
        val first = Identity.create("First")
        val second = Identity.create("Second")
        val early = claim(first, "ada", seq = 0, issuedAt = now - 10 * day)
        val later = claim(second, "ada", seq = 0, issuedAt = now - 1 * day)

        val winner = NameRules.resolve(listOf(later, early), "ada", now)
        assertEquals(Crypto.b64(first.publicBytes), winner?.claim?.owner)
        assertFalse(NameRules.canApply(early, later, now))
    }

    @Test
    fun `an expired lease frees the handle`() {
        val first = Identity.create("First")
        val second = Identity.create("Second")
        val expired = claim(first, "ada", seq = 0, issuedAt = now - 40 * day, lease = 7 * day)
        val fresh = claim(second, "ada", seq = 0, issuedAt = now - 1 * day)

        assertTrue(NameRules.isExpired(expired, now))
        assertEquals(Crypto.b64(second.publicBytes), NameRules.resolve(listOf(expired, fresh), "ada", now)?.claim?.owner)
        assertTrue(NameRules.canApply(expired, fresh, now))
    }

    @Test
    fun `an owner can renew and rotate with a higher sequence`() {
        val identity = Identity.create("Ada")
        val first = claim(identity, "ada", seq = 0, issuedAt = now - 10 * day, lease = 5 * day)
        val renewal = claim(identity, "ada", seq = 1, issuedAt = now, lease = 30 * day)

        assertEquals(1L, NameRules.resolve(listOf(first, renewal), "ada", now)?.claim?.seq)
        assertTrue(NameRules.canApply(first, renewal, now))
        // A stale replay cannot roll the owner back.
        assertFalse(NameRules.canApply(renewal, first, now))
    }

    @Test
    fun `revocation releases the handle early`() {
        val owner = Identity.create("Ada")
        val challenger = Identity.create("Grace")
        val live = claim(owner, "ada", seq = 0, issuedAt = now - 2 * day, lease = 30 * day)
        val revoked = claim(owner, "ada", seq = 1, issuedAt = now - 1 * day, lease = 30 * day, revoked = true)
        val next = claim(challenger, "ada", seq = 0, issuedAt = now)

        assertTrue(NameProtocol.verify(revoked, now))
        assertEquals(Crypto.b64(challenger.publicBytes), NameRules.resolve(listOf(live, revoked, next), "ada", now)?.claim?.owner)
        assertTrue(NameRules.canApply(revoked, next, now))
    }

    @Test
    fun `records for another handle never resolve`() {
        val identity = Identity.create("Ada")
        val record = claim(identity, "ada", seq = 0, issuedAt = now)
        assertNull(NameRules.resolve(listOf(record), "grace", now))
    }
}
