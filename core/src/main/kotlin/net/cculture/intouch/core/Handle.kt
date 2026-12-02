package net.cculture.intouch.core

import java.util.Locale

/**
 * A globally-registerable handle, e.g. `sam`, `sam-01`, `ada.lovelace`.
 *
 * A handle is deliberately narrower than a display name: lowercase ASCII only,
 * 3–24 characters, no leading/trailing separator and no `--`. Those rules make
 * a handle cheap to type on a phone, unambiguous in a QR or invite link, and
 * impossible to confuse with a lookalike Unicode name. Display names stay free
 * text; the handle is the stable, verifiable identifier.
 */
object Handle {
    const val MIN_LENGTH = 3
    const val MAX_LENGTH = 24

    /**
     * Labels the project keeps out of circulation so nobody can impersonate the
     * service, its operators or a security role. This is a policy list, not a
     * cryptographic rule: name nodes enforce the same list when a claim arrives.
     */
    val RESERVED: Set<String> = setOf(
        "admin", "administrator", "root", "system", "support", "help", "security",
        "abuse", "postmaster", "hostmaster", "webmaster", "intouch", "originlabs",
        "sircollins", "official", "staff", "moderator", "mod", "noreply", "no-reply",
        "pair", "join", "download", "docs", "api", "www", "mail", "about", "terms",
        "privacy", "manifesto", "assurance", "null", "undefined", "anonymous",
    )

    /** Returns the canonical form, or null when the input is not a legal handle. */
    fun normalize(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.startsWith("@")) return normalize(trimmed.substring(1))
        val value = trimmed.lowercase(Locale.ROOT)
        if (value.length !in MIN_LENGTH..MAX_LENGTH) return null
        if (value.startsWith("-") || value.endsWith("-")) return null
        if (value.startsWith(".") || value.endsWith(".")) return null
        if (value.contains("--") || value.contains("..")) return null
        if (value.contains(".-") || value.contains("-.")) return null
        for (c in value) {
            val ok = c in 'a'..'z' || c in '0'..'9' || c == '-' || c == '.'
            if (!ok) return null
        }
        return value
    }

    fun isValid(raw: String): Boolean = normalize(raw) != null

    fun isReserved(raw: String): Boolean {
        val value = normalize(raw) ?: return true
        return RESERVED.contains(value)
    }

    /** `@name` for display. Kept separate so the canonical value never carries one. */
    fun display(raw: String): String {
        val value = normalize(raw) ?: raw.trim().lowercase(Locale.ROOT)
        return "@$value"
    }

    /** A short, stable tag derived from the owner key, used to disambiguate lookalikes. */
    fun tag(fingerprintHex: String): String = fingerprintHex.take(4).uppercase(Locale.ROOT)
}
