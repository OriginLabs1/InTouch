package net.cculture.intouch.core

import java.util.Locale

/**
 * A portable, memorable recovery kit.
 *
 * The phrase is 12 words drawn uniformly from a 256-word list: 96 bits of
 * entropy, enough that guessing is not a realistic attack and short enough to
 * write on paper. The phrase derives an AES-256-GCM key that seals the identity
 * bundle (private key, public key, display name, iroh transport secret and
 * handle). The sealed blob is safe to store or print beside the phrase; on its
 * own it reveals nothing.
 *
 * This is the only way to move an identity to a new phone. There is no server
 * that can reset it, because there is no server holding it.
 */
data class RecoveryKit(
    val phrase: String,
    val blob: String,
) {
    /** One copyable string: `intouch-recover:1:<words>:<blob>`. */
    fun code(): String = "$SCHEME:$VERSION:${phrase.replace(' ', '-')}:$blob"

    companion object {
        const val SCHEME = "intouch-recover"
        const val VERSION = "1"

        fun parse(code: String): RecoveryKit? {
            val trimmed = code.trim()
            if (trimmed.length > 4096) return null
            val parts = trimmed.split(':', limit = 4)
            if (parts.size != 4 || parts[0] != SCHEME || parts[1] != VERSION) return null
            val phrase = parts[2].replace('-', ' ').lowercase(Locale.ROOT)
            if (!isValidPhrase(phrase)) return null
            if (parts[3].isEmpty()) return null
            return RecoveryKit(phrase.trim(), parts[3])
        }

        private fun isValidPhrase(phrase: String): Boolean = Recovery.isValidPhrase(phrase)
    }
}

/** The identity recovered from a kit. */
class RestoredIdentity(
    val identity: Identity,
    val irohSecret: ByteArray,
    val handle: String?,
    /** The last sequence number this owner used for [handle], so a restore can supersede it. */
    val seq: Long,
)

object Recovery {
    const val ITERATIONS = 210_000
    const val SALT_BYTES = 16
    const val WORD_COUNT = 12
    private val AAD = "intouch/recovery/v1".toByteArray(Charsets.UTF_8)

    /**
     * 256 short, unambiguous words. Index equals byte value, so every phrase is
     * exactly 12 bytes of entropy and every byte maps back to one word.
     */
    val WORDS: List<String> = listOf(
        "ace", "act", "age", "aid", "aim", "air", "all", "amp", "ant", "arc", "arm", "art", "ash", "ate", "axe", "bad",
        "bag", "bar", "bat", "bay", "bee", "beg", "bet", "bid", "bin", "bit", "box", "bud", "bug", "bun", "bus", "cab",
        "cap", "car", "cat", "cog", "cop", "cot", "cry", "cub", "cup", "cut", "dam", "day", "den", "did", "dig", "dim",
        "dip", "dot", "dry", "dub", "due", "ear", "eat", "eel", "elf", "elk", "elm", "end", "eve", "eye", "fan", "fat",
        "fed", "fee", "few", "fin", "fir", "fit", "fix", "fog", "fox", "fry", "fur", "gap", "gas", "gem", "gig", "gin",
        "got", "gun", "gut", "had", "ham", "hay", "hem", "hen", "hid", "hill", "him", "hip", "hit", "hog", "hop", "hot",
        "hue", "hug", "hum", "ice", "ink", "inn", "ion", "jam", "jar", "jaw", "job", "jog", "joy", "jug", "keg", "key",
        "kid", "kin", "lab", "lad", "lag", "law", "lay", "led", "leg", "lid", "lip", "lit", "lot", "low", "lug", "mad",
        "map", "mat", "may", "men", "mid", "mix", "mob", "mud", "mug", "nab", "nag", "net", "new", "nib", "nod", "nor",
        "not", "now", "oak", "oar", "odd", "off", "old", "one", "opt", "ore", "our", "out", "owl", "pad", "pal", "pan",
        "pat", "paw", "pay", "pea", "pen", "pet", "pew", "pie", "pin", "pit", "ply", "pop", "pot", "pro", "pub", "put",
        "rag", "ram", "rat", "raw", "ray", "red", "rid", "rig", "rim", "rob", "rod", "rot", "row", "rug", "run", "rut",
        "sad", "sap", "saw", "say", "see", "set", "sew", "she", "sin", "sip", "sir", "six", "ski", "sky", "sly", "sod",
        "son", "sow", "soy", "spy", "sub", "sum", "tab", "tag", "tan", "tap", "tax", "tea", "ten", "tie", "tin", "tip",
        "toe", "top", "toy", "try", "tub", "urn", "use", "van", "vet", "vie", "vow", "wag", "was", "wax", "way", "wed",
        "wet", "who", "why", "win", "wit", "woe", "wok", "wow", "yak", "yam", "yes", "yet", "yew", "you", "zip", "zoo",
    )

    private val index: Map<String, Int> = WORDS.withIndex().associate { it.value to it.index }

    fun generatePhrase(): String = generatePhrase(Crypto.randomBytes(WORD_COUNT))

    fun generatePhrase(entropy: ByteArray): String {
        require(entropy.size >= WORD_COUNT) { "need ${WORD_COUNT} bytes of entropy" }
        return entropy.take(WORD_COUNT).joinToString(" ") { WORDS[it.toInt() and 0xff] }
    }

    /** Canonical words, or null when the phrase is incomplete or has unknown words. */
    fun words(phrase: String): List<String>? {
        val tokens = phrase.trim().lowercase(Locale.ROOT).split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.size != WORD_COUNT) return null
        if (tokens.any { !index.containsKey(it) }) return null
        return tokens
    }

    fun isValidPhrase(phrase: String): Boolean = words(phrase) != null

    fun canonicalPhrase(phrase: String): String =
        words(phrase)?.joinToString(" ") ?: phrase.trim().lowercase(Locale.ROOT)

    fun deriveKey(phrase: String, salt: ByteArray): ByteArray =
        Crypto.pbkdf2(canonicalPhrase(phrase), salt, ITERATIONS, 32)

    /** Seal this identity into a kit the user can write down and carry. */
    fun create(
        identity: Identity,
        irohSecret: ByteArray,
        handle: String?,
        seq: Long = 0L,
        phrase: String? = null,
    ): RecoveryKit {
        require(irohSecret.size == 32) { "iroh secret must be 32 bytes" }
        require(seq >= 0) { "sequence must be non-negative" }
        val chosen = phrase?.let { canonicalPhrase(it) } ?: generatePhrase()
        require(isValidPhrase(chosen)) { "invalid recovery phrase" }
        val salt = Crypto.randomBytes(SALT_BYTES)
        val nonce = Crypto.randomBytes(Crypto.NONCE_BYTES)
        val key = deriveKey(chosen, salt)
        val plaintext = Crypto.canonical(
            identity.keyPair.private.encoded,
            identity.publicBytes,
            identity.name.toByteArray(Charsets.UTF_8),
            irohSecret,
            (handle ?: "").toByteArray(Charsets.UTF_8),
            seq.toString().toByteArray(Charsets.UTF_8),
        )
        val ciphertext = Crypto.aesGcmSeal(key, nonce, AAD, plaintext)
        val blob = Crypto.b64(salt + nonce + ciphertext)
        return RecoveryKit(chosen, blob)
    }

    /** Open a kit. Returns null on a wrong phrase, a damaged blob or a bad shape. */
    fun restore(kit: RecoveryKit): RestoredIdentity? = runCatching {
        val canonical = words(kit.phrase)?.joinToString(" ") ?: return null
        val bytes = Crypto.unb64(kit.blob)
        if (bytes.size <= SALT_BYTES + Crypto.NONCE_BYTES) return null
        val salt = bytes.copyOfRange(0, SALT_BYTES)
        val nonce = bytes.copyOfRange(SALT_BYTES, SALT_BYTES + Crypto.NONCE_BYTES)
        val ciphertext = bytes.copyOfRange(SALT_BYTES + Crypto.NONCE_BYTES, bytes.size)
        val key = deriveKey(canonical, salt)
        val plaintext = Crypto.aesGcmOpen(key, nonce, AAD, ciphertext)
        val parts = Crypto.uncanonical(plaintext) ?: return null
        if (parts.size != 6) return null
        val irohSecret = parts[3]
        if (irohSecret.size != 32) return null
        val name = String(parts[2], Charsets.UTF_8)
        if (name.isBlank()) return null
        val identity = Identity.restore(parts[0], parts[1], name)
        val handle = String(parts[4], Charsets.UTF_8).takeIf { it.isNotBlank() }
        val seq = String(parts[5], Charsets.UTF_8).toLongOrNull() ?: return null
        if (seq < 0) return null
        RestoredIdentity(identity, irohSecret, handle, seq)
    }.getOrNull()
}

/**
 * A local unlock phrase. This is not the identity: losing or changing it never
 * changes the key a peer pinned. It only gates access to the Keystore-sealed
 * identity already on this phone.
 */
object Passphrase {
    const val MIN_WORDS = 3
    const val MAX_WORDS = 12
    const val ITERATIONS = 210_000

    fun normalize(raw: String): String =
        raw.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")

    /** A passphrase is a few memorable words, not a password with symbol rules. */
    fun isAcceptable(raw: String): Boolean {
        val value = normalize(raw)
        val words = value.split(' ').filter { it.isNotEmpty() }
        if (words.size !in MIN_WORDS..MAX_WORDS) return false
        return value.length in 8..120
    }

    fun verifier(raw: String, salt: ByteArray): String = Crypto.b64(
        Crypto.pbkdf2(normalize(raw), salt, ITERATIONS, 32),
    )

    fun matches(raw: String, salt: ByteArray, verifier: String): Boolean {
        val expected = runCatching { Crypto.unb64(verifier) }.getOrNull() ?: return false
        val actual = runCatching { Crypto.unb64(verifier(raw, salt)) }.getOrNull() ?: return false
        return Crypto.constantTimeEquals(expected, actual)
    }
}
