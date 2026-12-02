package net.cculture.intouch.data

import android.content.Context
import net.cculture.intouch.core.Crypto
import net.cculture.intouch.core.Identity

class IdentityStore(context: Context, private val vault: Vault) {
    private val prefs = context.getSharedPreferences("intouch.identity", Context.MODE_PRIVATE)

    fun load(): Identity? = runCatching {
        val sealedPrivate = prefs.getString(KEY_PRIVATE, null) ?: return null
        val sealedPublic = prefs.getString(KEY_PUBLIC, null) ?: return null
        val sealedName = prefs.getString(KEY_NAME, null) ?: return null
        Identity.restore(
            privateBytes = Crypto.unb64(vault.open(sealedPrivate)),
            publicBytes = Crypto.unb64(vault.open(sealedPublic)),
            name = vault.open(sealedName),
        )
    }.getOrNull()

    /** Whether an identity exists, without decrypting it (used while locked). */
    fun exists(): Boolean = prefs.contains(KEY_PRIVATE) && prefs.contains(KEY_PUBLIC)

    fun save(identity: Identity) {
        prefs.edit()
            .putString(KEY_PRIVATE, vault.seal(Crypto.b64(identity.keyPair.private.encoded)))
            .putString(KEY_PUBLIC, vault.seal(Crypto.b64(identity.publicBytes)))
            .putString(KEY_NAME, vault.seal(identity.name))
            .apply()
    }

    /** Persist an identity together with a recovered iroh transport seed. */
    fun save(identity: Identity, irohSecret: ByteArray) {
        prefs.edit()
            .putString(KEY_PRIVATE, vault.seal(Crypto.b64(identity.keyPair.private.encoded)))
            .putString(KEY_PUBLIC, vault.seal(Crypto.b64(identity.publicBytes)))
            .putString(KEY_NAME, vault.seal(identity.name))
            .putString(KEY_IROH, vault.seal(Crypto.b64(irohSecret)))
            .apply()
    }

    fun updateName(identity: Identity, name: String): Identity {
        val updated = identity.withName(name)
        save(updated)
        return updated
    }

    fun clear() {
        prefs.edit().clear().apply()
        vault.deleteKey()
    }

    /**
     * The 32-byte seed behind this device's iroh node key. It is generated once and
     * kept beside the identity so the ticket in a shared code stays valid across
     * restarts; it is a transport key, not the messaging identity.
     */
    fun irohSecret(): ByteArray {
        prefs.getString(KEY_IROH, null)?.let { sealed ->
            runCatching { return Crypto.unb64(vault.open(sealed)) }
        }
        val seed = Crypto.randomBytes(32)
        prefs.edit().putString(KEY_IROH, vault.seal(Crypto.b64(seed))).apply()
        return seed
    }

    private companion object {
        const val KEY_PRIVATE = "private"
        const val KEY_PUBLIC = "public"
        const val KEY_NAME = "name"
        const val KEY_IROH = "iroh"
    }
}
