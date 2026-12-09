package dev.mnote.present.server

import java.net.Inet4Address
import java.net.NetworkInterface

fun interface LanAddressProvider {
    fun localIpv4Address(): String?
}

class SystemLanAddressProvider : LanAddressProvider {
    override fun localIpv4Address(): String? = runCatching {
        val interfaces = NetworkInterface.getNetworkInterfaces()
            ?.toList()
            .orEmpty()
            .filter { it.isUp && !it.isLoopback }

        val addresses = interfaces.mapNotNull { network ->
            network.inetAddresses
                .toList()
                .filterIsInstance<Inet4Address>()
                .firstOrNull { it.isSiteLocalAddress }
                ?.let { network.name to it.hostAddress }
        }

        val preferred = addresses.firstOrNull { (name, _) ->
            name.startsWith("wlan") || name.startsWith("wifi")
        }
        (preferred ?: addresses.firstOrNull())?.second
    }.getOrNull()
}
