package com.tomdebres.hither.core

import java.security.cert.CertPathValidatorException
import java.security.cert.CertificateException
import javax.net.ssl.SSLPeerUnverifiedException

/**
 * A certificate's fault is a [CertificateException] or [CertPathValidatorException] under the handshake's own, or a name
 * the certificate does not carry. Another handshake failure (http on an https port) says nothing about a certificate.
 */
internal actual fun networkTrouble(error: Throwable): NetworkTrouble =
    if (causes(error).any { it is CertificateException || it is CertPathValidatorException || it is SSLPeerUnverifiedException }) {
        NetworkTrouble.CERTIFICATE
    } else {
        NetworkTrouble.OTHER
    }
