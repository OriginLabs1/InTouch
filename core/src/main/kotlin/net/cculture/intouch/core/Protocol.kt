package net.cculture.intouch.core

object Protocol {
    const val VERSION = 1
    const val SERVICE_TYPE = "_intouch._tcp."
    const val MAX_FRAME_BYTES = 1_048_576
    const val MAX_MESSAGE_BYTES = 32 * 1024
    const val HEARTBEAT_MS = 20_000L
    const val HANDSHAKE_TIMEOUT_MS = 15_000
    const val CONNECT_TIMEOUT_MS = 10_000
    const val DEFAULT_PORT = 48211
    const val APP_ID = "net.cculture.intouch"
}

object FrameType {
    const val HELLO = 1
    const val AUTH = 2
    const val MESSAGE = 3
    const val ACK = 4
    const val PING = 5
    const val PONG = 6
    const val BYE = 7
    const val TYPING = 8
}

data class Frame(val type: Int, val payload: ByteArray)
