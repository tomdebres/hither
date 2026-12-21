package com.tomdebres.hither.core

import io.ktor.client.engine.darwin.DarwinHttpRequestException
import platform.Foundation.NSError
import platform.Foundation.NSURLErrorDomain
import kotlin.test.Test
import kotlin.test.assertEquals

/** URLSession's errors as Ktor's Darwin engine carries them, read for what they say about the address. */
class NetworkTroubleTest {
    private fun trouble(code: Long, domain: String? = NSURLErrorDomain) =
        networkTrouble(DarwinHttpRequestException(NSError.errorWithDomain(domain, code, null)))

    @Test
    fun certificatesAndHttpAreToldApart() {
        for (code in listOf(-1201L, -1202L, -1203L, -1204L)) assertEquals(NetworkTrouble.CERTIFICATE, trouble(code), "$code")
        assertEquals(NetworkTrouble.HTTP_BLOCKED, trouble(-1022L))
        // No server, no route, a timeout, and a handshake with something that speaks no TLS.
        for (code in listOf(-1001L, -1003L, -1004L, -1009L, -1200L)) assertEquals(NetworkTrouble.OTHER, trouble(code), "$code")
        assertEquals(NetworkTrouble.OTHER, trouble(-1202L, "another domain"))
        assertEquals(NetworkTrouble.CERTIFICATE, networkTrouble(Exception("wrapped", DarwinHttpRequestException(NSError.errorWithDomain(NSURLErrorDomain, -1202L, null)))))
    }
}
