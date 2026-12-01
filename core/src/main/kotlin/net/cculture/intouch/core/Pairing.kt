package net.cculture.intouch.core

import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale

/**
 * The code shown as a QR (or copied as text) to bring two devices together.
 *
 * It contains the public identity key, which makes the scan an out-of-band
 * authentication of that key, plus the current direct address of the listening
 * device. It never contains a private key.
 */
data class PairingInfo(
    val id: String,
    val name: String,
    val publicKey: String,
    val host: String,
    val port: Int,
) {
    val fingerprint: String get() = Crypto.hex(Crypto.sha256(Crypto.unb64(publicKey)))
    val identity: PublicIdentity get() = PublicIdentity.from(publicKey, name)

    fun uri(): String {
        val encodedName = encode(name)
        val encodedKey = encode(publicKey)
        val encodedHost = encode(host)
        return "intouch://pair?v=1&id=$id&name=$encodedName&pk=$encodedKey&h=$encodedHost&p=$port"
    }

    companion object {
        const val SCHEME = "intouch"
        const val HOST = "pair"
        const val MAX_URI_LENGTH = 4096

        fun from(identity: PublicIdentity, host: String, port: Int): PairingInfo {
            require(isValidHost(host)) { "invalid host" }
            require(port in 1..65535) { "invalid port" }
            return PairingInfo(
                id = identity.id,
                name = identity.name,
                publicKey = identity.publicKey,
                host = host,
                port = port,
            )
        }

        /**
         * Returns null rather than throwing: a QR from the wild is untrusted input.
         */
        fun parse(raw: String): PairingInfo? {
            if (raw.length > MAX_URI_LENGTH) return null
            return runCatching {
                val uri = java.net.URI(raw.trim())
                if (uri.scheme?.lowercase(Locale.ROOT) != SCHEME) return null
                if (uri.host?.lowercase(Locale.ROOT) != HOST) return null
                val parameters = parseQuery(uri.rawQuery ?: return null)
                if (parameters["v"] != "1") return null

                val id = parameters["id"] ?: return null
                val name = parameters["name"] ?: return null
                val publicKey = parameters["pk"] ?: return null
                val host = parameters["h"] ?: return null
                val port = parameters["p"]?.toIntOrNull() ?: return null

                if (id.length != 32 || id.any { Character.digit(it, 16) < 0 }) return null
                if (!DisplayName.isValid(name)) return null
                if (!isValidHost(host) || port !in 1..65535) return null

                val publicBytes = Crypto.unb64(publicKey)
                val decoded = Crypto.decodePublic(publicBytes)
                if (decoded.algorithm != "EC") return null
                val fingerprint = Crypto.hex(Crypto.sha256(publicBytes))
                if (fingerprint.take(32) != id) return null

                PairingInfo(id, DisplayName.normalize(name), publicKey, host, port)
            }.getOrNull()
        }

        private fun parseQuery(rawQuery: String): Map<String, String> {
            val result = LinkedHashMap<String, String>()
            for (part in rawQuery.split('&')) {
                if (part.isEmpty()) continue
                val separator = part.indexOf('=')
                if (separator <= 0) return emptyMap()
                val key = decode(part.substring(0, separator))
                val value = decode(part.substring(separator + 1))
                if (key.isEmpty() || result.containsKey(key)) return emptyMap()
                result[key] = value
            }
            return result
        }

        private fun isValidHost(host: String): Boolean =
            host.isNotEmpty() &&
                host.length <= 253 &&
                host.none { it.isWhitespace() || it == '/' || it == '\\' } &&
                host.all { it.isLetterOrDigit() || it == '.' || it == '-' || it == ':' || it == '[' || it == ']' }

        private fun encode(value: String): String =
            URLEncoder.encode(value, Charsets.UTF_8.name()).replace("+", "%20")

        private fun decode(value: String): String =
            URLDecoder.decode(value, Charsets.UTF_8.name())
    }
}
