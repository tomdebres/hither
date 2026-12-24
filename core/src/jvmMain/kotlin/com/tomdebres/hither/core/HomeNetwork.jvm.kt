package com.tomdebres.hither.core

import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.SocketException

/** A network with a broadcast address is a wire's or Wi-Fi's; a VPN's is a link between two machines and has none. */
actual fun homeNetworks(): List<HomeNetwork> = try {
    NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
        .filter { it.isUp && !it.isLoopback && !it.isPointToPoint }
        .flatMap { it.interfaceAddresses }
        .filter { it.address is Inet4Address && it.broadcast != null }
        .mapNotNull { own -> own.address.hostAddress?.let { HomeNetwork(it, own.networkPrefixLength.toInt()) } }
} catch (_: SocketException) {
    emptyList()
}
