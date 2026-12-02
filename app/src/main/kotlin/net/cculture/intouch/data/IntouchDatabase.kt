package net.cculture.intouch.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import net.cculture.intouch.core.WireMessage

class IntouchDatabase(context: Context, private val vault: Vault) :
    SQLiteOpenHelper(context, NAME, null, VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE peers(
                id TEXT PRIMARY KEY NOT NULL,
                name TEXT NOT NULL,
                public_key TEXT NOT NULL,
                fingerprint TEXT NOT NULL,
                verified INTEGER NOT NULL DEFAULT 0,
                last_seen INTEGER NOT NULL DEFAULT 0,
                last_host TEXT,
                last_port INTEGER,
                last_ticket TEXT
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE messages(
                id TEXT PRIMARY KEY NOT NULL,
                peer_id TEXT NOT NULL,
                outgoing INTEGER NOT NULL,
                body TEXT NOT NULL,
                sent_at INTEGER NOT NULL,
                state TEXT NOT NULL,
                read INTEGER NOT NULL DEFAULT 1
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX idx_messages_peer ON messages(peer_id, sent_at)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Additive migrations only. Dropping user messages is never an acceptable
        // upgrade strategy, so each version appends a column and keeps the rest.
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE peers ADD COLUMN last_ticket TEXT")
        }
    }

    fun upsertPeer(peer: PeerRecord) {
        val values = ContentValues().apply {
            put("id", peer.id)
            put("name", vault.seal(peer.name))
            put("public_key", peer.publicKey)
            put("fingerprint", peer.fingerprint)
            put("verified", if (peer.verified) 1 else 0)
            put("last_seen", peer.lastSeen)
            if (peer.lastHost == null) putNull("last_host") else put("last_host", peer.lastHost)
            if (peer.lastPort == null) putNull("last_port") else put("last_port", peer.lastPort)
            if (peer.lastTicket == null) putNull("last_ticket") else put("last_ticket", peer.lastTicket)
        }
        writableDatabase.insertWithOnConflict("peers", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun touchPeer(peer: PeerRecord) {
        val values = ContentValues().apply {
            put("name", vault.seal(peer.name))
            put("last_seen", peer.lastSeen)
            put("verified", if (peer.verified) 1 else 0)
            if (peer.lastHost == null) putNull("last_host") else put("last_host", peer.lastHost)
            if (peer.lastPort == null) putNull("last_port") else put("last_port", peer.lastPort)
            if (peer.lastTicket == null) putNull("last_ticket") else put("last_ticket", peer.lastTicket)
        }
        writableDatabase.update("peers", values, "id = ?", arrayOf(peer.id))
    }

    fun peer(id: String): PeerRecord? {
        readableDatabase.query(
            "peers", null, "id = ?", arrayOf(id), null, null, null, "1",
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursor.toPeer() else null
        }
    }

    fun peers(): List<PeerRecord> {
        readableDatabase.query("peers", null, null, null, null, null, "last_seen DESC").use { cursor ->
            val result = ArrayList<PeerRecord>(cursor.count)
            while (cursor.moveToNext()) result.add(cursor.toPeer())
            return result
        }
    }

    fun messages(peerId: String): List<MessageRecord> {
        readableDatabase.query(
            "messages", null, "peer_id = ?", arrayOf(peerId), null, null, "sent_at ASC, id ASC",
        ).use { cursor ->
            val result = ArrayList<MessageRecord>(cursor.count)
            while (cursor.moveToNext()) result.add(cursor.toMessage())
            return result
        }
    }

    /**
     * Returns true when the message is new. Replayed frames are dropped here,
     * before the UI or the ack path ever sees them.
     */
    fun insertIncoming(peerId: String, message: WireMessage): Boolean {
        val values = ContentValues().apply {
            put("id", message.id)
            put("peer_id", peerId)
            put("outgoing", 0)
            put("body", vault.seal(message.text))
            put("sent_at", message.at)
            put("state", DeliveryState.DELIVERED.name)
            put("read", 0)
        }
        return writableDatabase.insertWithOnConflict(
            "messages", null, values, SQLiteDatabase.CONFLICT_IGNORE,
        ) != -1L
    }

    fun insertOutgoing(peerId: String, message: WireMessage): Boolean {
        val values = ContentValues().apply {
            put("id", message.id)
            put("peer_id", peerId)
            put("outgoing", 1)
            put("body", vault.seal(message.text))
            put("sent_at", message.at)
            put("state", DeliveryState.PENDING.name)
            put("read", 1)
        }
        return writableDatabase.insertWithOnConflict(
            "messages", null, values, SQLiteDatabase.CONFLICT_IGNORE,
        ) != -1L
    }

    fun markSent(messageId: String) {
        val values = ContentValues().apply { put("state", DeliveryState.SENT.name) }
        writableDatabase.update(
            "messages", values, "id = ? AND state = ?",
            arrayOf(messageId, DeliveryState.PENDING.name),
        )
    }

    fun markDelivered(messageId: String) {
        val values = ContentValues().apply { put("state", DeliveryState.DELIVERED.name) }
        writableDatabase.update(
            "messages", values, "id = ? AND outgoing = 1", arrayOf(messageId),
        )
    }

    fun markRead(peerId: String) {
        val values = ContentValues().apply { put("read", 1) }
        writableDatabase.update(
            "messages", values, "peer_id = ? AND outgoing = 0 AND read = 0", arrayOf(peerId),
        )
    }

    fun unreadCount(peerId: String): Int =
        readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM messages WHERE peer_id = ? AND outgoing = 0 AND read = 0",
            arrayOf(peerId),
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getInt(0) else 0 }

    fun pending(peerId: String): List<MessageRecord> {
        readableDatabase.query(
            "messages", null,
            "peer_id = ? AND outgoing = 1 AND state IN (?, ?)",
            arrayOf(peerId, DeliveryState.PENDING.name, DeliveryState.SENT.name),
            null, null, "sent_at ASC",
        ).use { cursor ->
            val result = ArrayList<MessageRecord>(cursor.count)
            while (cursor.moveToNext()) result.add(cursor.toMessage())
            return result
        }
    }

    fun chats(): List<ChatSummary> {
        val sql = """
            SELECT p.id, p.name, p.public_key, p.fingerprint, p.verified, p.last_seen,
                   p.last_host, p.last_port,
                   m.body AS last_body, m.sent_at AS last_at,
                   (SELECT COUNT(*) FROM messages x WHERE x.peer_id = p.id AND x.outgoing = 0 AND x.read = 0) AS unread,
                   (SELECT COUNT(*) FROM messages x WHERE x.peer_id = p.id AND x.outgoing = 1 AND x.state IN ('PENDING','SENT')) AS pending
            FROM peers p
            LEFT JOIN messages m ON m.id = (
                SELECT id FROM messages WHERE peer_id = p.id ORDER BY sent_at DESC, id DESC LIMIT 1
            )
            ORDER BY COALESCE(m.sent_at, p.last_seen) DESC
        """.trimIndent()
        readableDatabase.rawQuery(sql, null).use { cursor ->
            val result = ArrayList<ChatSummary>(cursor.count)
            while (cursor.moveToNext()) {
                val peer = cursor.toPeer()
                val lastBody = cursor.getColumnIndex("last_body").let { if (cursor.isNull(it)) null else vault.open(cursor.getString(it)) }
                val lastAt = cursor.getColumnIndex("last_at").let { if (cursor.isNull(it)) peer.lastSeen else cursor.getLong(it) }
                result.add(
                    ChatSummary(
                        peer = peer,
                        lastMessage = lastBody,
                        lastAt = lastAt,
                        unread = cursor.getInt(cursor.getColumnIndexOrThrow("unread")),
                        pending = cursor.getInt(cursor.getColumnIndexOrThrow("pending")),
                        online = false,
                    ),
                )
            }
            return result
        }
    }

    fun deletePeer(peerId: String) {
        writableDatabase.beginTransaction()
        try {
            writableDatabase.delete("messages", "peer_id = ?", arrayOf(peerId))
            writableDatabase.delete("peers", "id = ?", arrayOf(peerId))
            writableDatabase.setTransactionSuccessful()
        } finally {
            writableDatabase.endTransaction()
        }
    }

    fun clearAll() {
        writableDatabase.beginTransaction()
        try {
            writableDatabase.delete("messages", null, null)
            writableDatabase.delete("peers", null, null)
            writableDatabase.setTransactionSuccessful()
        } finally {
            writableDatabase.endTransaction()
        }
    }

    private fun android.database.Cursor.toPeer(): PeerRecord {
        val name = runCatching { vault.open(getString(getColumnIndexOrThrow("name"))) }
            .getOrDefault("Unnamed")
        return PeerRecord(
            id = getString(getColumnIndexOrThrow("id")),
            name = name,
            publicKey = getString(getColumnIndexOrThrow("public_key")),
            fingerprint = getString(getColumnIndexOrThrow("fingerprint")),
            verified = getInt(getColumnIndexOrThrow("verified")) == 1,
            lastSeen = getLong(getColumnIndexOrThrow("last_seen")),
            lastHost = getColumnIndex("last_host").let { if (isNull(it)) null else getString(it) },
            lastPort = getColumnIndex("last_port").let { if (isNull(it)) null else getInt(it) },
            lastTicket = getColumnIndex("last_ticket").let { if (isNull(it)) null else getString(it) },
        )
    }

    private fun android.database.Cursor.toMessage(): MessageRecord {
        val body = runCatching { vault.open(getString(getColumnIndexOrThrow("body"))) }
            .getOrDefault("[unreadable message]")
        val state = runCatching {
            DeliveryState.valueOf(getString(getColumnIndexOrThrow("state")))
        }.getOrDefault(DeliveryState.SENT)
        return MessageRecord(
            id = getString(getColumnIndexOrThrow("id")),
            peerId = getString(getColumnIndexOrThrow("peer_id")),
            outgoing = getInt(getColumnIndexOrThrow("outgoing")) == 1,
            text = body,
            at = getLong(getColumnIndexOrThrow("sent_at")),
            state = state,
            read = getInt(getColumnIndexOrThrow("read")) == 1,
        )
    }

    private companion object {
        const val NAME = "intouch.db"
        const val VERSION = 2
    }
}
