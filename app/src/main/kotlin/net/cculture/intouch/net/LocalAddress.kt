package net.cculture.intouch.net

import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.Collections

object LocalAddress {
    /**
     * Best-effort IPv4 address of this device on the current network. InTouch only
     * uses it to print/share a reachable address; it does not geolocate or store it.
     */
    fun ipv4(): String? {
        val candidates = runCatching {
            Collections.list(NetworkInterface.getNetworkInterfaces())
                .filter { it.isUp && !it.isLoopback }
                .flatMap { network ->
                    Collections.list(network.inetAddresses).mapNotNull { address ->
                        val v4 = address as? Inet4Address ?: return@mapNotNull null
                        if (v4.isLoopbackAddress || !v4.isSiteLocalAddress) return@mapNotNull null
                        network.name to v4
                    }
                }
        }.getOrDefault(emptyList())

        val preferred = candidates.firstOrNull { (name, _) ->
            name.startsWith("wlan") || name.startsWith("wifi") || name.startsWith("eth")
        } ?: candidates.firstOrNull()
        return preferred?.second?.hostAddress
    }

    fun isPrivate(host: String): Boolean {
        val parts = host.split('.')
        if (parts.size != 4) return false
        val first = parts[0].toIntOrNull() ?: return false
        val second = parts[1].toIntOrNull() ?: return false
        return first == 10 ||
            (first == 192 && second == 168) ||
            (first == 172 && second in 16..31)
    }
}
