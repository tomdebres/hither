package com.tomdebres.hither.core

/** One of the TV's own addresses on a network it is wired or joined to by Wi-Fi, and how many of its bits name that network. */
data class HomeNetwork(val address: String, val prefix: Int)

/** The networks the TV is on now, IPv4 only: never a VPN's, never the device's own loopback. Empty when there is none, or it cannot say. */
expect fun homeNetworks(): List<HomeNetwork>

/**
 * The addresses [ServerSearch] may ask on [networks] (DECISIONS 417): the TV's own subnet and nothing beyond it.
 *
 * - Only the ranges set aside for homes and offices (10/8, 172.16/12, 192.168/16): on any other, the neighbours are strangers.
 * - A subnet wider than /24 is asked only in the TV's own 256 addresses. A home's router hands out addresses close together, a
 *   /16 would be 65,534 calls, and an address can always be typed.
 * - Two networks at the most (a wire and Wi-Fi), so never more than 508 addresses.
 */
fun searchable(networks: List<HomeNetwork>): List<String> = networks.asSequence()
    .mapNotNull { network -> ipv4(network.address)?.takeIf(::isPrivate)?.let { it to network.prefix } }
    // /31 and /32 are links between two machines, not a home's network.
    .filter { (_, prefix) -> prefix in 1..30 }
    .map { (own, prefix) ->
        val size = 1L shl (32 - prefix.coerceAtLeast(WIDEST))
        val first = own / size * size
        (first + 1)..(first + size - 2)
    }
    .distinct().take(2)
    .flatMap { it.asSequence() }.distinct()
    .map { n -> listOf(24, 16, 8, 0).joinToString(".") { (n shr it and 0xFF).toString() } }
    .toList()

/** The widest subnet asked whole. */
private const val WIDEST = 24

private fun ipv4(address: String): Long? {
    val parts = address.split('.').map { it.toIntOrNull()?.takeIf { n -> n in 0..255 } ?: return null }
    return if (parts.size == 4) parts.fold(0L) { n, part -> n * 256 + part } else null
}

private fun isPrivate(address: Long): Boolean =
    address shr 24 == 10L || address shr 20 == (172L * 16 + 1) || address shr 16 == (192L * 256 + 168)
