package io.github.daepilot.core.log

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CertErrorsTest {
    private val expired =
        " WARN DNS ingress fast path failed; sending SERVFAIL response dst=10.0.0.1:53 " +
            "error=Get \"https://1.1.1.1:443/dns-query?dns=AAAB\": connect error: CRYPTO_ERROR 0x12a (local): " +
            "tls: failed to verify certificate: x509: certificate has expired or is not yet valid: " +
            "current time 2026-11-22T09:40:19+08:00 is after 2026-11-21T13:01:42Z " +
            "question=[{Name:www.google.com. Qtype:1 Qclass:1}]"
    private val selfSigned =
        " WARN DNS forward to upstream failed error=Get \"https://node.example/dns-query\": " +
            "tls: failed to verify certificate: x509: certificate signed by unknown authority"

    @Test
    fun extractsExpiryFromLiveGeneration() {
        val error = CertErrors.detect(" INFO Total startup time: 700ms\n$expired")
        assertEquals("2026-11-21T13:01:42Z", error?.expiredAt)
    }

    @Test
    fun selfSignedHasNoExpiryInstant() {
        val error = CertErrors.detect(" INFO Total startup time: 700ms\n$selfSigned")
        assertEquals(CertError(expiredAt = null), error)
    }

    @Test
    fun retiredControlPlaneErrorsAreIgnored() {
        val log = "$expired\n INFO Total startup time: 700ms\n INFO Bind to WAN: rmnet_data3"
        assertNull(CertErrors.detect(log))
    }

    @Test
    fun unrelatedLogHasNoCertificateError() {
        assertNull(CertErrors.detect(" INFO Total startup time: 700ms\n INFO Network online."))
    }
}
