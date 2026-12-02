package net.cculture.intouch.data

import android.content.Context
import net.cculture.intouch.core.Crypto
import net.cculture.intouch.core.Handle
import net.cculture.intouch.core.Passphrase
import net.cculture.intouch.core.RecoveryKit

/**
 * Everything that is about *who you are on this phone*, kept apart from the
 * identity key itself.
 *
 * - The handle is public and lives in the clear so the app can show it without
 *   unlocking.
 * - The recovery phrase is sealed by the Keystore vault; the recovery blob is
 *   already encrypted under the phrase, so it is safe to keep beside it.
 * - The unlock phrase is stored as a salted PBKDF2 verifier. It gates the app,
 *   it does not re-encrypt the identity key. Losing it is recoverable with the
 *   recovery kit; losing both is not recoverable by anyone, by design.
 */
class SecurityStore(context: Context, private val vault: Vault) {
    private val prefs = context.getSharedPreferences("intouch.security", Context.MODE_PRIVATE)

    fun handle(): String? = prefs.getString(KEY_HANDLE, null)?.let(Handle::normalize)

    fun setHandle(value: String?) {
        val normalized = value?.let(Handle::normalize)
        prefs.edit().apply {
            if (normalized == null) remove(KEY_HANDLE) else putString(KEY_HANDLE, normalized)
        }.apply()
    }

    fun recoveryKit(): RecoveryKit? {
        val phrase = prefs.getString(KEY_PHRASE, null) ?: return null
        val blob = prefs.getString(KEY_BLOB, null) ?: return null
        val opened = runCatching { vault.open(phrase) }.getOrNull() ?: return null
        return RecoveryKit(opened, blob)
    }

    fun setRecoveryKit(kit: RecoveryKit?) {
        prefs.edit().apply {
            if (kit == null) {
                remove(KEY_PHRASE)
                remove(KEY_BLOB)
            } else {
                putString(KEY_PHRASE, vault.seal(kit.phrase))
                putString(KEY_BLOB, kit.blob)
            }
        }.apply()
    }

    fun hasRecovery(): Boolean = prefs.contains(KEY_PHRASE) && prefs.contains(KEY_BLOB)

    // ------------------------------------------------------------------- lock

    fun lockEnabled(): Boolean = prefs.contains(KEY_LOCK_VERIFIER) && prefs.contains(KEY_LOCK_SALT)

    fun setLock(passphrase: String) {
        val salt = Crypto.randomBytes(SALT_BYTES)
        prefs.edit()
            .putString(KEY_LOCK_SALT, Crypto.b64(salt))
            .putString(KEY_LOCK_VERIFIER, Passphrase.verifier(passphrase, salt))
            .apply()
    }

    fun clearLock() {
        prefs.edit()
            .remove(KEY_LOCK_SALT)
            .remove(KEY_LOCK_VERIFIER)
            .apply()
    }

    /** Check a phrase against the stored verifier. The caller owns the lock state. */
    fun unlock(passphrase: String): Boolean {
        val saltText = prefs.getString(KEY_LOCK_SALT, null) ?: return false
        val verifier = prefs.getString(KEY_LOCK_VERIFIER, null) ?: return false
        val salt = runCatching { Crypto.unb64(saltText) }.getOrNull() ?: return false
        return Passphrase.matches(passphrase, salt, verifier)
    }

    fun clear() {
        prefs.edit().clear().apply()
    }

    private companion object {
        const val KEY_HANDLE = "handle"
        const val KEY_PHRASE = "recovery.phrase"
        const val KEY_BLOB = "recovery.blob"
        const val KEY_LOCK_SALT = "lock.salt"
        const val KEY_LOCK_VERIFIER = "lock.verifier"
        const val SALT_BYTES = 16
    }
}
