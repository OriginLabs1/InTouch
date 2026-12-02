package net.cculture.intouch.data

import android.content.Context
import net.cculture.intouch.core.Crypto
import net.cculture.intouch.core.Handle
import net.cculture.intouch.core.NameRecord
import net.cculture.intouch.core.NameRules
import net.cculture.intouch.core.NameProtocol

/**
 * The on-device copy of the naming log.
 *
 * This is the reference implementation of the rules, not the global authority.
 * It enforces first-write-wins, leases and revocations locally, and it can
 * import verified records a peer shares. A public name-node network is specified
 * in docs/NAME-SYSTEM.md but is not operated yet, so v0.3 is honest about what
 * it can guarantee: a handle is cryptographically bound to one key and unique
 * among the records this device has seen.
 */
class NameRegistry(context: Context) {
    private val prefs = context.getSharedPreferences("intouch.names", Context.MODE_PRIVATE)

    fun all(): List<NameRecord> =
        prefs.getStringSet(KEY_RECORDS, emptySet()).orEmpty().mapNotNull(NameProtocol::decode)

    fun records(handle: String): List<NameRecord> {
        val canonical = Handle.normalize(handle) ?: return emptyList()
        return all().filter { it.claim.handle == canonical }
    }

    fun resolve(handle: String): NameRecord? =
        NameRules.resolve(all(), handle, System.currentTimeMillis())

    /**
     * Append a record if it wins under the rules. Returns false for a stale claim,
     * an invalid signature, an expired lease or a reserved handle.
     */
    fun publish(record: NameRecord): Boolean {
        val handle = record.claim.handle
        if (!Handle.isValid(handle) || Handle.isReserved(handle)) return false
        val now = System.currentTimeMillis()
        if (!NameProtocol.verify(record, now)) return false
        if (!NameRules.canApply(resolve(handle), record, now)) return false

        val set = prefs.getStringSet(KEY_RECORDS, emptySet()).orEmpty().toMutableSet()
        set.removeAll { stored ->
            val parsed = NameProtocol.decode(stored)
            parsed != null && parsed.claim.handle == handle && parsed.claim.owner == record.claim.owner
        }
        set.add(NameProtocol.encode(record))
        prefs.edit().putStringSet(KEY_RECORDS, set).apply()
        return true
    }

    /** Import records a peer shared; each one is re-verified, never trusted. */
    fun import(records: List<NameRecord>): Int =
        records.count { publish(it) }

    fun status(handle: String, ownerKey: String?): Status {
        val canonical = Handle.normalize(handle) ?: return Status.INVALID
        if (Handle.isReserved(canonical)) return Status.RESERVED
        val current = resolve(canonical) ?: return Status.FREE
        val mine = ownerKey != null && current.claim.owner == ownerKey
        return if (mine) Status.MINE else Status.TAKEN
    }

    fun nextSequence(ownerKey: String): Long {
        val mine = all().filter { it.claim.owner == ownerKey }
        return (mine.maxOfOrNull { it.claim.seq } ?: -1L) + 1L
    }

    fun clear() {
        prefs.edit().clear().apply()
    }

    enum class Status { FREE, MINE, TAKEN, RESERVED, INVALID }

    private companion object {
        const val KEY_RECORDS = "records"
    }
}
