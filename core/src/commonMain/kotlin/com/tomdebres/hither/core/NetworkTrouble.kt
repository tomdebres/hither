package com.tomdebres.hither.core

/** What a failed connection says about the address, where the platform's own error tells. */
enum class NetworkTrouble {
    /** The server's certificate: expired, for another name, or signed by nobody the device trusts. */
    CERTIFICATE,

    /** The platform would not open a plain http address at all (tvOS, for a public name: DECISIONS 167). */
    HTTP_BLOCKED,

    /** Anything else: nothing there, refused, no route, a timeout. */
    OTHER,
}

/** Reads the platform's own error ([error] as Ktor's engine threw it, or one it carries). */
internal expect fun networkTrouble(error: Throwable): NetworkTrouble

/**
 * [error], everything it was caused by and everything it was thrown over. OkHttp tries each address of a name and throws
 * the last one's error, so a certificate's fault on IPv4 hides behind "connection refused" on IPv6 (`CertificateTest`).
 */
internal fun causes(error: Throwable): List<Throwable> {
    val seen = mutableListOf<Throwable>()
    fun add(e: Throwable) {
        if (seen.any { it === e }) return
        seen += e
        e.cause?.let(::add)
        e.suppressedExceptions.forEach(::add)
    }
    add(error)
    return seen
}
