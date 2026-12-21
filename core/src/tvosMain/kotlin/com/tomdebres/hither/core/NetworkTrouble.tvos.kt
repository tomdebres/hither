package com.tomdebres.hither.core

import io.ktor.client.engine.darwin.DarwinHttpRequestException
import platform.Foundation.NSURLErrorAppTransportSecurityRequiresSecureConnection
import platform.Foundation.NSURLErrorDomain
import platform.Foundation.NSURLErrorServerCertificateHasBadDate
import platform.Foundation.NSURLErrorServerCertificateHasUnknownRoot
import platform.Foundation.NSURLErrorServerCertificateNotYetValid
import platform.Foundation.NSURLErrorServerCertificateUntrusted

/** URLSession's own codes, off the `NSError` Ktor's Darwin engine carries. */
internal actual fun networkTrouble(error: Throwable): NetworkTrouble {
    val origin = causes(error).firstNotNullOfOrNull { (it as? DarwinHttpRequestException)?.origin } ?: return NetworkTrouble.OTHER
    if (origin.domain != NSURLErrorDomain) return NetworkTrouble.OTHER
    return when (origin.code) {
        NSURLErrorServerCertificateHasBadDate, NSURLErrorServerCertificateUntrusted,
        NSURLErrorServerCertificateHasUnknownRoot, NSURLErrorServerCertificateNotYetValid -> NetworkTrouble.CERTIFICATE
        NSURLErrorAppTransportSecurityRequiresSecureConnection -> NetworkTrouble.HTTP_BLOCKED
        else -> NetworkTrouble.OTHER
    }
}
