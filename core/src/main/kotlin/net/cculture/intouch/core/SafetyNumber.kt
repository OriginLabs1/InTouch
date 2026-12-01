package net.cculture.intouch.core

import java.util.Locale

/**
 * A human-verifiable comparison of two identities. Both people see the same
 * twelve groups of five digits, derived from both public keys in sorted order.
 * It is a convenience over comparing full fingerprints; it does not replace
 * checking the actual key material if someone is targeting you specifically.
 */
object SafetyNumber {
    private val DOMAIN = "InTouch/safety/v1".toByteArray()

    fun of(publicKeyA: ByteArray, publicKeyB: ByteArray): String {
        val ordered = if (compareUnsigned(publicKeyA, publicKeyB) <= 0) {
            publicKeyA + publicKeyB
        } else {
            publicKeyB + publicKeyA
        }
        val blocks = (0 until 3).map { index ->
            Crypto.sha256(Crypto.canonical(DOMAIN, ordered, byteArrayOf(index.toByte())))
        }
        val material = blocks.fold(ByteArray(0)) { acc, block -> acc + block }.copyOf(48)
        return (0 until 12).joinToString(" ") { group ->
            val offset = group * 4
            val value = ((material[offset].toInt() and 0xff) shl 24) or
                ((material[offset + 1].toInt() and 0xff) shl 16) or
                ((material[offset + 2].toInt() and 0xff) shl 8) or
                (material[offset + 3].toInt() and 0xff)
            String.format(Locale.ROOT, "%05d", (value.toLong() and 0xFFFF_FFFFL) % 100_000L)
        }
    }

    fun of(a: PublicIdentity, b: PublicIdentity): String =
        of(Crypto.unb64(a.publicKey), Crypto.unb64(b.publicKey))

    fun fingerprintGroups(fingerprint: String): String =
        fingerprint.chunked(4).joinToString(" ")

    fun idGroups(id: String): String = id.chunked(4).joinToString(" ")

    private fun compareUnsigned(a: ByteArray, b: ByteArray): Int {
        val length = minOf(a.size, b.size)
        for (i in 0 until length) {
            val comparison = (a[i].toInt() and 0xff).compareTo(b[i].toInt() and 0xff)
            if (comparison != 0) return comparison
        }
        return a.size.compareTo(b.size)
    }
}
