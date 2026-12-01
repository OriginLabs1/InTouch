package net.cculture.intouch.core

import java.security.KeyPair

/**
 * A person's long-lived identity on this device. The private key never leaves the
 * device; the public half is what a peer scans or verifies.
 */
class Identity(
    val keyPair: KeyPair,
    val name: String,
) {
    val publicBytes: ByteArray get() = keyPair.public.encoded
    val fingerprint: String get() = Crypto.hex(Crypto.sha256(publicBytes))
    val id: String get() = fingerprint.take(32)

    fun sign(data: ByteArray): ByteArray = Crypto.sign(keyPair.private, data)

    fun withName(newName: String): Identity = Identity(keyPair, DisplayName.normalize(newName))

    fun toPublic(): PublicIdentity = PublicIdentity(
        id = id,
        fingerprint = fingerprint,
        name = name,
        publicKey = Crypto.b64(publicBytes),
    )

    companion object {
        fun create(name: String): Identity = Identity(Crypto.generateKeyPair(), DisplayName.normalize(name))

        fun restore(privateBytes: ByteArray, publicBytes: ByteArray, name: String): Identity {
            val privateKey = Crypto.decodePrivate(privateBytes)
            val publicKey = Crypto.decodePublic(publicBytes)
            return Identity(KeyPair(publicKey, privateKey), DisplayName.normalize(name))
        }
    }
}

/**
 * The public, shareable half of an identity. [id] is a short handle; [fingerprint]
 * is the full SHA-256 of the public key; [publicKey] is X.509 DER in base64.
 */
data class PublicIdentity(
    val id: String,
    val fingerprint: String,
    val name: String,
    val publicKey: String,
) {
    fun key(): java.security.PublicKey = Crypto.decodePublic(Crypto.unb64(publicKey))

    companion object {
        fun from(publicKeyBase64: String, name: String): PublicIdentity {
            val bytes = Crypto.unb64(publicKeyBase64)
            val key = Crypto.decodePublic(bytes)
            require(key.algorithm == "EC") { "not an EC key" }
            val fingerprint = Crypto.hex(Crypto.sha256(bytes))
            return PublicIdentity(
                id = fingerprint.take(32),
                fingerprint = fingerprint,
                name = DisplayName.normalize(name),
                publicKey = publicKeyBase64,
            )
        }
    }
}

object DisplayName {
    const val MAX_LENGTH = 32

    fun normalize(raw: String): String {
        val trimmed = raw.trim().replace(Regex("\\s+"), " ")
        val cleaned = trimmed.filter { !it.isISOControl() }
        return if (cleaned.isEmpty()) "Unnamed" else cleaned.take(MAX_LENGTH)
    }

    fun isValid(raw: String): Boolean {
        val trimmed = raw.trim()
        return trimmed.isNotEmpty() && trimmed.length <= MAX_LENGTH && trimmed.none { it.isISOControl() }
    }
}
