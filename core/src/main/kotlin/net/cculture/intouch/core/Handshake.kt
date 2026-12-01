package net.cculture.intouch.core

import kotlinx.serialization.Serializable
import java.security.PrivateKey
import java.security.PublicKey

@Serializable
data class Hello(
    val v: Int = Protocol.VERSION,
    val id: String,
    val name: String,
    val pk: String,
    val eph: String,
    val nonce: String,
    val sig: String,
)

@Serializable
data class Auth(
    val sig: String,
)

data class VerifiedHello(
    val hello: Hello,
    val publicKey: PublicKey,
    val ephemeralKey: PublicKey,
    val nonce: ByteArray,
)

class HandshakeException(message: String) : Exception(message)

/**
 * A small authenticated key exchange:
 *
 *   A -> B : Hello(a)                     signed with A's identity key
 *   B -> A : Hello(b) + Auth(b)            signed over the two-hello transcript
 *   A -> B : Auth(a)                       signed over the same transcript
 *
 * Both sides mix a fresh ephemeral ECDH secret with a static identity ECDH
 * secret, then derive one key per direction through HKDF-SHA256. A new ephemeral
 * key is generated for every session, so recorded sessions are not decryptable
 * from the long-term key alone. This is an alpha protocol, not a Double Ratchet:
 * there is no per-message ratchet yet. It is documented as such.
 */
object Handshake {
    private val HELLO_DOMAIN = "InTouch/hello/v1".toByteArray()
    private val TRANSCRIPT_DOMAIN = "InTouch/transcript/v1".toByteArray()
    private val AUTH_DOMAIN = "InTouch/auth/v1".toByteArray()
    private val SALT_DOMAIN = "InTouch/salt/v1".toByteArray()
    private val SESSION_INFO = "InTouch/session/v1".toByteArray()

    fun createHello(identity: Identity, ephemeralPublic: PublicKey, nonce: ByteArray): Hello {
        require(nonce.size in 16..64) { "nonce must be 16-64 bytes" }
        val publicKey = identity.publicBytes
        val ephemeral = ephemeralPublic.encoded
        val payload = helloPayload(identity.id, identity.name, publicKey, ephemeral, nonce)
        return Hello(
            v = Protocol.VERSION,
            id = identity.id,
            name = identity.name,
            pk = Crypto.b64(publicKey),
            eph = Crypto.b64(ephemeral),
            nonce = Crypto.b64(nonce),
            sig = Crypto.b64(identity.sign(payload)),
        )
    }

    fun verifyHello(hello: Hello): VerifiedHello {
        if (hello.v != Protocol.VERSION) throw HandshakeException("unsupported protocol version")
        if (hello.id.length != 32 || hello.id.any { Character.digit(it, 16) < 0 }) {
            throw HandshakeException("invalid identity handle")
        }
        if (!DisplayName.isValid(hello.name)) throw HandshakeException("invalid display name")

        val publicBytes = runCatching { Crypto.unb64(hello.pk) }
            .getOrElse { throw HandshakeException("invalid identity key encoding") }
        val publicKey = runCatching { Crypto.decodePublic(publicBytes) }
            .getOrElse { throw HandshakeException("invalid identity key") }
        val derivedFingerprint = Crypto.hex(Crypto.sha256(publicBytes))
        if (derivedFingerprint.take(32) != hello.id) throw HandshakeException("identity handle does not match key")

        val ephemeralBytes = runCatching { Crypto.unb64(hello.eph) }
            .getOrElse { throw HandshakeException("invalid ephemeral key encoding") }
        val ephemeralKey = runCatching { Crypto.decodePublic(ephemeralBytes) }
            .getOrElse { throw HandshakeException("invalid ephemeral key") }
        if (ephemeralKey.algorithm != "EC" || publicKey.algorithm != "EC") {
            throw HandshakeException("unsupported key type")
        }

        val nonce = runCatching { Crypto.unb64(hello.nonce) }
            .getOrElse { throw HandshakeException("invalid nonce encoding") }
        if (nonce.size !in 16..64) throw HandshakeException("invalid nonce")

        val signature = runCatching { Crypto.unb64(hello.sig) }
            .getOrElse { throw HandshakeException("invalid signature encoding") }
        val payload = helloPayload(hello.id, hello.name, publicBytes, ephemeralBytes, nonce)
        if (!Crypto.verify(publicKey, payload, signature)) {
            throw HandshakeException("hello signature rejected")
        }

        return VerifiedHello(hello, publicKey, ephemeralKey, nonce)
    }

    fun transcript(initiator: Hello, responder: Hello): ByteArray = Crypto.canonical(
        TRANSCRIPT_DOMAIN,
        initiator.id.toByteArray(Charsets.UTF_8),
        initiator.name.toByteArray(Charsets.UTF_8),
        initiator.pk.toByteArray(Charsets.UTF_8),
        initiator.eph.toByteArray(Charsets.UTF_8),
        initiator.nonce.toByteArray(Charsets.UTF_8),
        responder.id.toByteArray(Charsets.UTF_8),
        responder.name.toByteArray(Charsets.UTF_8),
        responder.pk.toByteArray(Charsets.UTF_8),
        responder.eph.toByteArray(Charsets.UTF_8),
        responder.nonce.toByteArray(Charsets.UTF_8),
    )

    fun authPayload(transcript: ByteArray): ByteArray =
        Crypto.canonical(AUTH_DOMAIN, transcript)

    fun createAuth(identity: Identity, transcript: ByteArray): Auth =
        Auth(Crypto.b64(identity.sign(authPayload(transcript))))

    fun verifyAuth(verifiedHello: VerifiedHello, transcript: ByteArray, auth: Auth): Boolean {
        val signature = runCatching { Crypto.unb64(auth.sig) }.getOrNull() ?: return false
        return Crypto.verify(verifiedHello.publicKey, authPayload(transcript), signature)
    }

    fun initiatorKeys(
        initiatorHello: Hello,
        responderHello: Hello,
        initiatorEphemeralPrivate: PrivateKey,
        initiatorIdentityPrivate: PrivateKey,
    ): SessionKeys {
        val responderPublic = Crypto.decodePublic(Crypto.unb64(responderHello.pk))
        val responderEphemeral = Crypto.decodePublic(Crypto.unb64(responderHello.eph))
        val transcript = transcript(initiatorHello, responderHello)
        val master = deriveMaster(
            ephemeralPrivate = initiatorEphemeralPrivate,
            ephemeralPublic = responderEphemeral,
            identityPrivate = initiatorIdentityPrivate,
            identityPublic = responderPublic,
            transcript = transcript,
        )
        return SessionKeys(
            send = master.copyOfRange(0, 32),
            receive = master.copyOfRange(32, 64),
            sessionId = sessionId(transcript),
        )
    }

    fun responderKeys(
        responderHello: Hello,
        initiatorHello: Hello,
        responderEphemeralPrivate: PrivateKey,
        responderIdentityPrivate: PrivateKey,
    ): SessionKeys {
        val initiatorPublic = Crypto.decodePublic(Crypto.unb64(initiatorHello.pk))
        val initiatorEphemeral = Crypto.decodePublic(Crypto.unb64(initiatorHello.eph))
        val transcript = transcript(initiatorHello, responderHello)
        val master = deriveMaster(
            ephemeralPrivate = responderEphemeralPrivate,
            ephemeralPublic = initiatorEphemeral,
            identityPrivate = responderIdentityPrivate,
            identityPublic = initiatorPublic,
            transcript = transcript,
        )
        return SessionKeys(
            send = master.copyOfRange(32, 64),
            receive = master.copyOfRange(0, 32),
            sessionId = sessionId(transcript),
        )
    }

    private fun deriveMaster(
        ephemeralPrivate: PrivateKey,
        ephemeralPublic: PublicKey,
        identityPrivate: PrivateKey,
        identityPublic: PublicKey,
        transcript: ByteArray,
    ): ByteArray {
        val ephemeralSecret = Crypto.ecdh(ephemeralPrivate, ephemeralPublic)
        val identitySecret = Crypto.ecdh(identityPrivate, identityPublic)
        val salt = Crypto.sha256(Crypto.canonical(SALT_DOMAIN, transcript))
        val material = ephemeralSecret + identitySecret
        return Crypto.hkdf(material, salt, SESSION_INFO, 64)
    }

    private fun sessionId(transcript: ByteArray): String =
        Crypto.hex(Crypto.sha256(transcript)).take(32)

    private fun helloPayload(
        id: String,
        name: String,
        publicKey: ByteArray,
        ephemeral: ByteArray,
        nonce: ByteArray,
    ): ByteArray = Crypto.canonical(
        HELLO_DOMAIN,
        id.toByteArray(Charsets.UTF_8),
        name.toByteArray(Charsets.UTF_8),
        publicKey,
        ephemeral,
        nonce,
    )
}

class SessionKeys(
    val send: ByteArray,
    val receive: ByteArray,
    val sessionId: String,
)
