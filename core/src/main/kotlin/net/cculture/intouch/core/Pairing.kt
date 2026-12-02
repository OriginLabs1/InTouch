package net.cculture.intouch.core

import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale

/**
 * The code shown as a QR (or copied as text) to bring two devices together.
 *
 * It contains the public identity key, which makes the scan an out-of-band
 * authentication of that key. It can carry two kinds of route:
 *
 *  - [ticket]: an opaque iroh endpoint ticket. The peer is reachable worldwide,
 *    directly or through an encrypted relay, and can be re-dialled later.
 *  - [host] and [port]: the v0.1 direct-TCP address on the same local network.
 *
 * Version 2 codes carry a ticket and may omit the LAN address. Version 1 codes
 * are still accepted so a phone on the old build can be paired with a new one.
 * A code never contains a private key.
 */
data class PairingInfo(
    val id: String,
    val name: String,
    val publicKey: String,
    val host: String? = null,
    val port: Int? = null,
    val ticket: String? = null,
) {
    val fingerprint: String get() = Crypto.hex(Crypto.sha256(Crypto.unb64(publicKey)))
    val identity: PublicIdentity get() = PublicIdentity.from(publicKey, name)
    val hasLanRoute: Boolean get() = host != null && port != null
    val hasGlobalRoute: Boolean get() = ticket != null

    /** The scheme link InTouch itself registers. Compact and unambiguous. */
    fun uri(): String = "$SCHEME://$HOST?${query()}"

    /**
     * A normal https link that any chat app will make tappable. The payload lives
     * in the fragment, so a browser never sends the key or ticket to the site.
     * The join page turns it back into an `intouch://` link.
     */
    fun shareUri(): String = "$WEB_ORIGIN$WEB_PATH#${query()}"

    private fun query(): String {
        val encodedName = encode(name)
        val encodedKey = encode(publicKey)
        return buildString {
            append("v=2&id=").append(id)
            append("&name=").append(encodedName)
            append("&pk=").append(encodedKey)
            if (host != null && port != null) {
                append("&h=").append(encode(host)).append("&p=").append(port)
            }
            if (ticket != null) append("&t=").append(encode(ticket))
        }
    }

    companion object {
        const val SCHEME = "intouch"
        const val HOST = "pair"
        const val WEB_ORIGIN = "https://intouch.cculture.net"
        const val WEB_HOST = "intouch.cculture.net"
        const val WEB_PATH = "/join"
        const val MAX_URI_LENGTH = 4096
        const val MAX_TICKET_LENGTH = 512

        fun from(identity: PublicIdentity, host: String?, port: Int?, ticket: String?) = PairingInfo(
            id = identity.id,
            name = identity.name,
            publicKey = identity.publicKey,
            host = host,
            port = port,
            ticket = ticket,
        ).also {
            require(host == null || isValidHost(host)) { "invalid host" }
            require(port == null || port in 1..65535) { "invalid port" }
            require(host != null == (port != null)) { "host and port must travel together" }
            require(ticket == null || isValidTicket(ticket)) { "invalid ticket" }
            require(it.hasLanRoute || it.hasGlobalRoute) { "a pairing code needs a route" }
        }

        fun from(identity: PublicIdentity, host: String, port: Int): PairingInfo =
            from(identity, host, port, null)

        /**
         * Returns null rather than throwing: a QR or link from the wild is untrusted input.
         *
         * Accepts the registered `intouch://pair` scheme and the shareable
         * `https://intouch.cculture.net/join#…` form. The https payload may be in the
         * fragment (preferred, never sent to a server) or the query.
         */
        fun parse(raw: String): PairingInfo? {
            if (raw.length > MAX_URI_LENGTH) return null
            return runCatching {
                val uri = java.net.URI(raw.trim())
                if (uri.userInfo != null) return null
                val rawQuery = when (uri.scheme?.lowercase(Locale.ROOT)) {
                    SCHEME -> {
                        if (uri.host?.lowercase(Locale.ROOT) != HOST) return null
                        if (!uri.path.isNullOrEmpty() && uri.path != "/") return null
                        uri.rawQuery
                    }
                    "https" -> {
                        if (uri.host?.lowercase(Locale.ROOT) != WEB_HOST) return null
                        if (uri.port != -1 && uri.port != 443) return null
                        if (uri.path?.trimEnd('/') != WEB_PATH) return null
                        uri.rawFragment?.takeIf { it.isNotEmpty() } ?: uri.rawQuery
                    }
                    else -> return null
                } ?: return null
                val parameters = parseQuery(rawQuery)
                val version = parameters["v"] ?: return null
                if (version != "1" && version != "2") return null

                val id = parameters["id"] ?: return null
                val name = parameters["name"] ?: return null
                val publicKey = parameters["pk"] ?: return null
                val host = parameters["h"]
                val port = parameters["p"]?.toIntOrNull()
                val ticket = parameters["t"]

                if (id.length != 32 || id.any { Character.digit(it, 16) < 0 }) return null
                if (!DisplayName.isValid(name)) return null
                if (host != null && (!isValidHost(host) || port == null || port !in 1..65535)) return null
                if (host == null && port != null) return null
                if (ticket != null && !isValidTicket(ticket)) return null
                if (host == null && ticket == null) return null

                val publicBytes = Crypto.unb64(publicKey)
                val decoded = Crypto.decodePublic(publicBytes)
                if (decoded.algorithm != "EC") return null
                val fingerprint = Crypto.hex(Crypto.sha256(publicBytes))
                if (fingerprint.take(32) != id) return null

                PairingInfo(id, DisplayName.normalize(name), publicKey, host, port, ticket)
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

        private fun isValidTicket(ticket: String): Boolean =
            ticket.length in 32..MAX_TICKET_LENGTH &&
                ticket.all { it.isLetterOrDigit() || it == '-' || it == '_' }

        private fun encode(value: String): String =
            URLEncoder.encode(value, Charsets.UTF_8.name()).replace("+", "%20")

        private fun decode(value: String): String =
            URLDecoder.decode(value, Charsets.UTF_8.name())
    }
}
