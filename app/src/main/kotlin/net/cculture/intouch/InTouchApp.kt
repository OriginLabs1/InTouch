package net.cculture.intouch

import android.app.Application
import computer.iroh.IrohAndroid

/**
 * Owns one controller for the whole process, so the activity and the foreground
 * service share a single iroh endpoint. Two endpoints with the same node key in
 * one process would fight over the QUIC state and break the ticket.
 *
 * iroh's Android bindings need the application context before the first endpoint
 * is built, so their DNS resolver can talk to Android's LinkProperties. Installing
 * it here means the transport works no matter which component starts the process.
 */
class InTouchApp : Application() {

    lateinit var controller: InTouchController
        private set

    override fun onCreate() {
        super.onCreate()
        IrohAndroid.installAndroidContext(this)
        controller = InTouchController(this)
        controller.start()
    }
}
