package net.cculture.intouch.net

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import net.cculture.intouch.core.Crypto
import net.cculture.intouch.core.DisplayName
import net.cculture.intouch.core.Protocol
import net.cculture.intouch.core.PublicIdentity
import net.cculture.intouch.data.DiscoveredPeer
import java.util.ArrayDeque

/**
 * Discovery for the "same Wi-Fi" case. This is a convenience, not a trust
 * boundary: the handshake and the safety number are what authenticate a peer.
 * The address code can always be used when multicast discovery is blocked.
 */
@Suppress("DEPRECATION")
class LanDiscovery(
    private val context: Context,
    private val identity: PublicIdentity,
    private val port: Int,
    private val listener: Listener,
) {
    interface Listener {
        fun onPeer(peer: DiscoveredPeer)
        fun onPeerLost(serviceName: String)
        fun onStatus(note: String?)
    }

    private val nsd = context.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val handler = Handler(Looper.getMainLooper())
    private val resolveQueue = ArrayDeque<NsdServiceInfo>()
    private val found = mutableMapOf<String, DiscoveredPeer>()
    private var registration: NsdManager.RegistrationListener? = null
    private var discovery: NsdManager.DiscoveryListener? = null
    private var resolving = false
    private var started = false
    private var multicastLock: WifiManager.MulticastLock? = null

    fun start() {
        handler.post { startOnMain() }
    }

    fun stop() {
        handler.post { stopOnMain() }
    }

    private fun startOnMain() {
        if (started) return
        started = true
        acquireMulticast()

        val serviceInfo = NsdServiceInfo().apply {
            serviceName = "InTouch ${identity.id.take(6)}"
            serviceType = Protocol.SERVICE_TYPE
            this.port = port
            setAttribute("v", Protocol.VERSION.toString())
            setAttribute("id", identity.id)
            setAttribute("name", identity.name.take(63))
            setAttribute("pk", identity.publicKey)
            setAttribute("fp", identity.fingerprint)
        }

        val registrationListener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) = Unit
            override fun onRegistrationFailed(info: NsdServiceInfo, errorCode: Int) {
                listener.onStatus("Nearby discovery could not start. Use a code instead.")
            }

            override fun onServiceUnregistered(info: NsdServiceInfo) = Unit
            override fun onUnregistrationFailed(info: NsdServiceInfo, errorCode: Int) = Unit
        }
        registration = registrationListener
        runCatching {
            nsd.registerService(serviceInfo, NsdManager.PROTOCOL_DNS_SD, registrationListener)
        }.onFailure {
            listener.onStatus("Nearby discovery is unavailable. Use a code instead.")
        }

        val discoveryListener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) {
                listener.onStatus(null)
            }

            override fun onServiceFound(info: NsdServiceInfo) {
                if (info.serviceType != Protocol.SERVICE_TYPE) return
                resolveQueue.addLast(info)
                resolveNext()
            }

            override fun onServiceLost(info: NsdServiceInfo) {
                found.remove(info.serviceName)
                listener.onPeerLost(info.serviceName)
            }

            override fun onDiscoveryStopped(serviceType: String) = Unit

            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                listener.onStatus("Nearby discovery is unavailable. Use a code instead.")
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
        }
        discovery = discoveryListener
        runCatching {
            nsd.discoverServices(Protocol.SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, discoveryListener)
        }.onFailure {
            listener.onStatus("Nearby discovery is unavailable. Use a code instead.")
        }
    }

    private fun stopOnMain() {
        if (!started) return
        started = false
        runCatching { discovery?.let(nsd::stopServiceDiscovery) }
        runCatching { registration?.let(nsd::unregisterService) }
        discovery = null
        registration = null
        resolveQueue.clear()
        resolving = false
        found.clear()
        releaseMulticast()
    }

    private fun resolveNext() {
        if (resolving || !started) return
        val info = resolveQueue.pollFirst() ?: return
        resolving = true
        val resolver = object : NsdManager.ResolveListener {
            override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                resolving = false
                handler.post { resolveNext() }
            }

            override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                resolving = false
                handleResolved(serviceInfo)
                handler.post { resolveNext() }
            }
        }
        runCatching { nsd.resolveService(info, resolver) }.onFailure {
            resolving = false
            handler.post { resolveNext() }
        }
    }

    private fun handleResolved(info: NsdServiceInfo) {
        val id = info.attribute("id") ?: return
        val publicKey = info.attribute("pk") ?: return
        val displayName = info.attribute("name") ?: "InTouch"
        val host = info.host?.hostAddress ?: return
        if (info.port !in 1..65535) return
        if (id == identity.id) return

        val fingerprint = runCatching {
            val bytes = Crypto.unb64(publicKey)
            Crypto.decodePublic(bytes)
            Crypto.hex(Crypto.sha256(bytes))
        }.getOrNull() ?: return
        if (fingerprint.take(32) != id) return

        val peer = DiscoveredPeer(
            serviceName = info.serviceName,
            id = id,
            name = DisplayName.normalize(displayName),
            publicKey = publicKey,
            fingerprint = fingerprint,
            host = host,
            port = info.port,
        )
        found[info.serviceName] = peer
        listener.onPeer(peer)
    }

    private fun NsdServiceInfo.attribute(key: String): String? =
        attributes[key]?.toString(Charsets.UTF_8)?.takeIf { it.isNotBlank() }

    private fun acquireMulticast() {
        runCatching {
            val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            multicastLock = wifi.createMulticastLock("intouch-discovery").apply {
                setReferenceCounted(false)
                acquire()
            }
        }
    }

    private fun releaseMulticast() {
        runCatching { multicastLock?.release() }
        multicastLock = null
    }
}
