package com.tomdebres.hither.core

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocPointerTo
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.pointed
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.value
import platform.darwin.freeifaddrs
import platform.darwin.getifaddrs
import platform.darwin.ifaddrs
import platform.posix.AF_INET
import platform.posix.IFF_BROADCAST
import platform.posix.IFF_LOOPBACK
import platform.posix.IFF_POINTOPOINT
import platform.posix.IFF_UP
import platform.posix.sockaddr_in

/**
 * By what an interface can do, never by its name (Apple's TN3179: "don't hard code BSD interface names like en0"): one that
 * broadcasts is a wire's or Wi-Fi's, a VPN's is a link between two machines. tvOS asks nobody before an app searches the
 * home network, and wants nothing in Info.plist (the same note: local network privacy is not on tvOS; DECISIONS 417).
 */
@OptIn(ExperimentalForeignApi::class)
actual fun homeNetworks(): List<HomeNetwork> = memScoped {
    val head = allocPointerTo<ifaddrs>()
    if (getifaddrs(head.ptr) != 0) return emptyList()
    val found = mutableListOf<HomeNetwork>()
    var at = head.value
    while (at != null) {
        val entry = at.pointed
        val flags = entry.ifa_flags.toInt()
        val wanted = flags and IFF_UP != 0 && flags and IFF_BROADCAST != 0 && flags and (IFF_LOOPBACK or IFF_POINTOPOINT) == 0
        if (wanted && entry.ifa_addr?.pointed?.sa_family?.toInt() == AF_INET) {
            val own = entry.ifa_addr?.reinterpret<sockaddr_in>()?.pointed?.sin_addr?.s_addr
            val mask = entry.ifa_netmask?.reinterpret<sockaddr_in>()?.pointed?.sin_addr?.s_addr
            // Both in the network's byte order: the first part of the address is the lowest byte here.
            if (own != null && mask != null) {
                found += HomeNetwork(listOf(0, 8, 16, 24).joinToString(".") { (own shr it and 0xFFu).toString() }, mask.countOneBits())
            }
        }
        at = entry.ifa_next
    }
    freeifaddrs(head.value)
    found
}
