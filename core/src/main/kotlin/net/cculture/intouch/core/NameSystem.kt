package net.cculture.intouch.core

/**
 * A signed claim on a handle.
 *
 * The claim is the unit a naming log stores. It says "this P-256 key owns this
 * handle at this sequence number, until this time". [revoked] is how an owner
 * releases a name early. Nothing here is secret: a claim is public, verifiable
 * and safe to replicate.
 */
data class NameClaim(
    val handle: String,
    /** Base64 X.509 P-256 public key of the owner. */
    val owner: String,
    /** Optional iroh node id, a routing hint, never a security boundary. */
    val node: String?,
    /** Monotonic per owner. A higher sequence supersedes the owner's earlier claim. */
    val seq: Long,
    val issuedAt: Long,
    val expiresAt: Long,
    val revoked: Boolean = false,
)

/**
 * A mined, signed claim.
 *
 * Proof of work is not consensus. It is a cheap, verifiable cost that makes
 * mass squatting on a public log expensive. The order of claims is decided by
 * [NameRules], not by whoever publishes last.
 */
data class NameRecord(
    val claim: NameClaim,
    val nonce: Long,
    val powBits: Int,
    /** Base64 ECDSA-P256 signature over [NameProtocol.claimBytes]. */
    val signature: String,
)

/**
 * The rules every client can check without trusting a server.
 *
 * First write wins, as observed by the earliest *valid* claim for a handle.
 * A later claim by the same owner is a renewal or update. A later claim by a
 * different owner is only accepted once the previous lease has expired or the
 * owner has revoked it. Because all inputs are signed and the comparison is
 * deterministic, two honest clients seeing the same records reach the same
 * answer.
 */
object NameRules {

    /** Resolve a handle from a set of records. Deterministic and offline. */
    fun resolve(records: List<NameRecord>, handle: String, now: Long): NameRecord? {
        val canonical = Handle.normalize(handle) ?: return null
        val valid = records.filter {
            it.claim.handle == canonical && NameProtocol.verify(it, now)
        }
        if (valid.isEmpty()) return null

        val byOwner = valid.groupBy { it.claim.owner }
        // The owner's current state is their highest-sequence claim.
        val current = byOwner.mapValues { (_, rows) -> rows.maxByOrNull { it.claim.seq }!! }
        // First-write-wins orders owners by the first time they claimed the name.
        val firstSeen = byOwner.mapValues { (_, rows) -> rows.minOf { it.claim.issuedAt } }

        return current.values
            .filter { !it.claim.revoked && it.claim.expiresAt > now }
            .minWithOrNull(
                compareBy({ firstSeen[it.claim.owner] ?: Long.MAX_VALUE }, { it.claim.owner }),
            )
    }

    /**
     * Whether [candidate] may replace [current] in a local log.
     *
     * This is the write gate a name node applies before appending. It is
     * deliberately conservative: a different owner can only take a handle after
     * the previous lease has lapsed or been revoked.
     */
    fun canApply(current: NameRecord?, candidate: NameRecord, now: Long): Boolean {
        if (!NameProtocol.verify(candidate, now)) return false
        // A revocation is always meaningful, but only the owner can sign one and
        // verify() already checked that.
        if (current == null) return !candidate.claim.revoked && candidate.claim.expiresAt > now
        if (current.claim.owner == candidate.claim.owner) {
            return candidate.claim.seq > current.claim.seq &&
                candidate.claim.issuedAt >= current.claim.issuedAt
        }
        val released = current.claim.revoked || current.claim.expiresAt <= now
        return released && candidate.claim.issuedAt > current.claim.issuedAt
    }

    fun isExpired(record: NameRecord, now: Long): Boolean = record.claim.expiresAt <= now
}

/**
 * Wire format and verification for name records.
 *
 * The canonical bytes are length-prefixed so a field cannot be shifted across a
 * boundary. The PoW hash covers the signature and the nonce, which lets a client
 * mine without re-signing on every attempt.
 */
object NameProtocol {
    const val VERSION = 1
    const val MAX_LEASE_MS = 400L * 24 * 60 * 60 * 1000
    const val CLOCK_SKEW_MS = 10L * 60 * 1000
    const val MIN_POW_BITS = 8
    const val MAX_POW_BITS = 28
    const val MAX_NODE_LENGTH = 128
    const val DEFAULT_POW_BITS = 16

    private val CLAIM_DOMAIN = "intouch/name/claim/v$VERSION".toByteArray(Charsets.UTF_8)
    private val POW_DOMAIN = "intouch/name/pow/v$VERSION".toByteArray(Charsets.UTF_8)

    fun claimBytes(claim: NameClaim): ByteArray = Crypto.canonical(
        CLAIM_DOMAIN,
        claim.handle.toByteArray(Charsets.UTF_8),
        claim.owner.toByteArray(Charsets.UTF_8),
        (claim.node ?: "").toByteArray(Charsets.UTF_8),
        claim.seq.toString().toByteArray(Charsets.UTF_8),
        claim.issuedAt.toString().toByteArray(Charsets.UTF_8),
        claim.expiresAt.toString().toByteArray(Charsets.UTF_8),
        byteArrayOf(if (claim.revoked) 1 else 0),
    )

    private fun powBytes(claimBytes: ByteArray, signature: String, nonce: Long): ByteArray =
        Crypto.canonical(
            POW_DOMAIN,
            claimBytes,
            signature.toByteArray(Charsets.UTF_8),
            nonce.toString().toByteArray(Charsets.UTF_8),
        )

    /** Leading zero bits of a SHA-256 digest. */
    fun leadingZeroBits(digest: ByteArray): Int {
        var bits = 0
        for (byte in digest) {
            val value = byte.toInt() and 0xff
            if (value == 0) {
                bits += 8
                continue
            }
            bits += Integer.numberOfLeadingZeros(value) - 24
            break
        }
        return bits
    }

    /**
     * Sign a claim and mine a nonce. Blocking by design: callers move this to a
     * background dispatcher. [onProgress] reports the nonce so a UI can show work.
     */
    fun create(
        identity: Identity,
        handle: String,
        node: String?,
        seq: Long,
        now: Long,
        leaseMs: Long = MAX_LEASE_MS,
        revoked: Boolean = false,
        powBits: Int = DEFAULT_POW_BITS,
        onProgress: ((Long) -> Unit)? = null,
    ): NameRecord {
        val canonical = requireNotNull(Handle.normalize(handle)) { "invalid handle" }
        require(seq >= 0) { "sequence must be non-negative" }
        require(leaseMs in 1..MAX_LEASE_MS) { "lease out of range" }
        require(powBits in MIN_POW_BITS..MAX_POW_BITS) { "proof-of-work difficulty out of range" }
        val claim = NameClaim(
            handle = canonical,
            owner = Crypto.b64(identity.publicBytes),
            node = node?.take(MAX_NODE_LENGTH),
            seq = seq,
            issuedAt = now,
            expiresAt = now + leaseMs,
            revoked = revoked,
        )
        val bytes = claimBytes(claim)
        val signature = Crypto.b64(identity.sign(bytes))
        var nonce = 0L
        while (leadingZeroBits(Crypto.sha256(powBytes(bytes, signature, nonce))) < powBits) {
            nonce++
            if (nonce and 0x3ff == 0L) onProgress?.invoke(nonce)
        }
        return NameRecord(claim, nonce, powBits, signature)
    }

    fun verify(record: NameRecord, now: Long): Boolean {
        val claim = record.claim
        val canonical = Handle.normalize(claim.handle) ?: return false
        if (canonical != claim.handle) return false
        if (claim.seq < 0) return false
        if (claim.expiresAt <= claim.issuedAt) return false
        if (claim.expiresAt - claim.issuedAt > MAX_LEASE_MS) return false
        if (claim.issuedAt > now + CLOCK_SKEW_MS) return false
        if ((claim.node?.length ?: 0) > MAX_NODE_LENGTH) return false
        if (record.powBits !in MIN_POW_BITS..MAX_POW_BITS) return false
        if (record.nonce < 0) return false

        val ownerBytes = runCatching { Crypto.unb64(claim.owner) }.getOrNull() ?: return false
        val ownerKey = runCatching { Crypto.decodePublic(ownerBytes) }.getOrNull() ?: return false
        if (ownerKey.algorithm != "EC") return false

        val signature = runCatching { Crypto.unb64(record.signature) }.getOrNull() ?: return false
        val bytes = claimBytes(claim)
        if (!Crypto.verify(ownerKey, bytes, signature)) return false

        val pow = Crypto.sha256(powBytes(bytes, record.signature, record.nonce))
        return leadingZeroBits(pow) >= record.powBits
    }

    fun encode(record: NameRecord): String = listOf(
        "intouch-name-v$VERSION",
        record.claim.handle,
        record.claim.owner,
        record.claim.node ?: "",
        record.claim.seq.toString(),
        record.claim.issuedAt.toString(),
        record.claim.expiresAt.toString(),
        if (record.claim.revoked) "1" else "0",
        record.nonce.toString(),
        record.powBits.toString(),
        record.signature,
    ).joinToString("\n")

    fun decode(text: String): NameRecord? = runCatching {
        val lines = text.trim().split('\n')
        if (lines.size != 11 || lines[0] != "intouch-name-v$VERSION") return null
        val claim = NameClaim(
            handle = lines[1],
            owner = lines[2],
            node = lines[3].ifEmpty { null },
            seq = lines[4].toLong(),
            issuedAt = lines[5].toLong(),
            expiresAt = lines[6].toLong(),
            revoked = lines[7] == "1",
        )
        NameRecord(claim, lines[8].toLong(), lines[9].toInt(), lines[10])
    }.getOrNull()
}
