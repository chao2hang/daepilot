package io.github.daepilot.core.log

/**
 * Certificate failure behind a dead proxy switch, read from dae's log. The TCP
 * TLS probe cannot reach QUIC nodes, so the daemon's own error is the only
 * signal that separates "expired certificate" from "node unreachable".
 */
data class CertError(
    /** RFC3339 instant from "current time X is after Y"; null for self-signed. */
    val expiredAt: String?,
)

object CertErrors {
    private val expiryInstant =
        Regex("""is after (\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}(?:\.\d+)?Z)""")

    /** Only the live control-plane generation counts; the tail keeps retired ones. */
    fun detect(logTail: String): CertError? {
        val generation = logTail.substringAfterLast("Total startup time")
        val line = generation.lineSequence().lastOrNull { line ->
            line.contains("failed to verify certificate") ||
                line.contains("certificate signed by unknown authority") ||
                line.contains("x509:")
        } ?: return null
        return CertError(expiryInstant.find(line)?.groupValues?.get(1))
    }
}
