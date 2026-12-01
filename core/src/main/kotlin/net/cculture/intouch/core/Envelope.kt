package net.cculture.intouch.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class WireMessage(
    val id: String,
    val at: Long,
    val text: String,
    val kind: String = "text",
)

/**
 * Per-message AES-256-GCM sealing. The frame carries the message id and nonce in
 * the clear so both become authenticated associated data; the message itself is
 * inside the ciphertext. A random 96-bit nonce is used with a fresh per-session
 * key, and the protocol caps messages well below the safe GCM volume.
 */
object Envelope {
    private const val ID_BYTES = 32
    private val AAD_DOMAIN = "InTouch/msg/v1".toByteArray()
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun newId(): String = Crypto.hex(Crypto.randomBytes(16))

    fun seal(key: ByteArray, sessionId: String, message: WireMessage): ByteArray {
        validate(message)
        val idBytes = message.id.toByteArray(Charsets.UTF_8)
        require(idBytes.size == ID_BYTES) { "message id must be 32 hex characters" }
        val nonce = Crypto.randomBytes(Crypto.NONCE_BYTES)
        val aad = aad(sessionId, idBytes)
        val plaintext = json.encodeToString(WireMessage.serializer(), message).toByteArray(Charsets.UTF_8)
        require(plaintext.size <= Protocol.MAX_MESSAGE_BYTES + 512) { "message too large" }
        val ciphertext = Crypto.aesGcmSeal(key, nonce, aad, plaintext)
        return idBytes + nonce + ciphertext
    }

    fun open(key: ByteArray, sessionId: String, payload: ByteArray): WireMessage {
        require(payload.size > ID_BYTES + Crypto.NONCE_BYTES) { "truncated envelope" }
        val idBytes = payload.copyOfRange(0, ID_BYTES)
        val id = String(idBytes, Charsets.UTF_8)
        if (!isMessageId(id)) throw IllegalArgumentException("invalid message id")
        val nonce = payload.copyOfRange(ID_BYTES, ID_BYTES + Crypto.NONCE_BYTES)
        val ciphertext = payload.copyOfRange(ID_BYTES + Crypto.NONCE_BYTES, payload.size)
        val aad = aad(sessionId, idBytes)
        val plaintext = Crypto.aesGcmOpen(key, nonce, aad, ciphertext)
        val message = json.decodeFromString(WireMessage.serializer(), String(plaintext, Charsets.UTF_8))
        if (message.id != id) throw IllegalArgumentException("message id mismatch")
        validate(message)
        return message
    }

    fun isMessageId(id: String): Boolean =
        id.length == ID_BYTES && id.all { Character.digit(it, 16) >= 0 }

    fun validate(message: WireMessage) {
        require(isMessageId(message.id)) { "invalid message id" }
        require(message.at > 0) { "invalid timestamp" }
        require(message.kind == "text") { "unsupported message kind" }
        require(message.text.isNotBlank()) { "empty message" }
        require(message.text.toByteArray(Charsets.UTF_8).size <= Protocol.MAX_MESSAGE_BYTES) { "message too large" }
    }

    private fun aad(sessionId: String, idBytes: ByteArray): ByteArray = Crypto.canonical(
        AAD_DOMAIN,
        sessionId.toByteArray(Charsets.UTF_8),
        idBytes,
    )
}
