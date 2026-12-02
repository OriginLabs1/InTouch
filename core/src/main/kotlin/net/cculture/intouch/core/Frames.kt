package net.cculture.intouch.core

import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/**
 * A frame is a 4-byte big-endian length, a 1-byte type and that many bytes of
 * payload (length includes the type byte). Framing is deliberately boring and
 * bounded: no frame may exceed [Protocol.MAX_FRAME_BYTES].
 */
object Frames {
    /**
     * A channel that already knows how to move bytes. The blocking [InputStream]
     * and [OutputStream] paths below are for plain sockets; [Channel] lets the same
     * framing ride on transports whose reads and writes suspend, such as QUIC.
     */
    interface Channel {
        /** Reads exactly [size] bytes, or returns null if the stream ended first. */
        suspend fun read(size: Int): ByteArray?

        suspend fun write(bytes: ByteArray)
    }

    fun encode(type: Int, payload: ByteArray = ByteArray(0)): ByteArray {
        require(type in 1..255) { "invalid frame type" }
        require(payload.size + 1 <= Protocol.MAX_FRAME_BYTES) { "frame too large" }
        val total = payload.size + 1
        val out = ByteArray(5 + payload.size)
        out[0] = (total ushr 24).toByte()
        out[1] = (total ushr 16).toByte()
        out[2] = (total ushr 8).toByte()
        out[3] = total.toByte()
        out[4] = type.toByte()
        payload.copyInto(out, 5)
        return out
    }

    suspend fun write(channel: Channel, type: Int, payload: ByteArray = ByteArray(0)) {
        channel.write(encode(type, payload))
    }

    suspend fun read(channel: Channel): Frame? {
        val header = channel.read(4) ?: return null
        val total = ((header[0].toInt() and 0xff) shl 24) or
            ((header[1].toInt() and 0xff) shl 16) or
            ((header[2].toInt() and 0xff) shl 8) or
            (header[3].toInt() and 0xff)
        if (total < 1 || total > Protocol.MAX_FRAME_BYTES) {
            throw IOException("invalid frame length: $total")
        }
        val type = channel.read(1) ?: throw EOFException("truncated frame")
        val payload = if (total > 1) {
            channel.read(total - 1) ?: throw EOFException("truncated frame")
        } else {
            ByteArray(0)
        }
        return Frame(type[0].toInt() and 0xff, payload)
    }

    fun write(output: OutputStream, type: Int, payload: ByteArray = ByteArray(0)) {
        output.write(encode(type, payload))
        output.flush()
    }

    fun read(input: InputStream): Frame? {
        val header = ByteArray(4)
        val first = input.read()
        if (first == -1) return null
        header[0] = first.toByte()
        readFully(input, header, 1, 3)
        val total = ((header[0].toInt() and 0xff) shl 24) or
            ((header[1].toInt() and 0xff) shl 16) or
            ((header[2].toInt() and 0xff) shl 8) or
            (header[3].toInt() and 0xff)
        if (total < 1 || total > Protocol.MAX_FRAME_BYTES) {
            throw IOException("invalid frame length: $total")
        }
        val type = input.read()
        if (type == -1) throw EOFException("truncated frame")
        val payload = ByteArray(total - 1)
        if (payload.isNotEmpty()) readFully(input, payload, 0, payload.size)
        return Frame(type, payload)
    }

    private fun readFully(input: InputStream, destination: ByteArray, offset: Int, length: Int) {
        var read = 0
        while (read < length) {
            val count = input.read(destination, offset + read, length - read)
            if (count < 0) throw EOFException("truncated frame")
            read += count
        }
    }
}
