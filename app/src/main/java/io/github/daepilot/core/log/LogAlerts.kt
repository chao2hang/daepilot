package io.github.daepilot.core.log

/**
 * Aggregates the recurring runtime warnings dae emits into counts. dae exposes
 * no metrics API, so the log tail is the only source; counts cover the current
 * control plane generation inside the fetched window, not the daemon's lifetime.
 */
data class LogAlerts(
    val dnsUpstreamFailures: Int = 0,
    val udpQueueDrops: Int = 0,
    val datapathAnomalies: Int = 0,
    /**
     * Anomalies whose destination is IPv6. dae rejects AAAA answers, so apps
     * retry cached IPv6 addresses for a while and every SYN hits the same
     * datapath case. They are expected noise, not a datapath fault.
     */
    val ipv6Retries: Int = 0,
    /** DNS failures caused by an untrusted or expired node certificate. */
    val certificateFailures: Int = 0,
    /** Subset of [certificateFailures] whose certificate is outside its validity window. */
    val expiredCertificates: Int = 0,
    /** RFC3339 instant from "is after ..." when the chain expired. */
    val certificateExpiredAt: String? = null,
    val failingUpstreams: List<String> = emptyList(),
) {
    val total: Int get() = dnsUpstreamFailures + udpQueueDrops + datapathAnomalies
    /** Anything worth showing on the card, including informational rows. */
    val hasEntries: Boolean get() = total > 0 || ipv6Retries > 0 || certificateFailures > 0
}

object LogAlertParser {
    private val upstreamRegex = Regex("""upstream=(\S+)""")
    private val ipv4Destination = Regex("""\d{1,3}(?:\.\d{1,3}){3}:\d+""")
    // Same connection retransmits the SYN; the tuple stays identical, so the
    // flow key folds a hundred log lines into one alert.
    private val flowTuple = Regex("""(\S+:\d+) > (\S+:\d+)""")
    // dae's Go resolver reports the stale anchor as "current time X is after Y".
    private val expiryInstant = Regex("""is after (\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}(?:\.\d+)?Z)""")

    fun parse(lines: List<String>): LogAlerts {
        // The tail window usually spans several daemon restarts; warnings from
        // retired control planes would otherwise be reported as live alerts.
        val from = lines.indexOfLast { it.contains("Total startup time") } + 1
        var dns = 0
        var udp = 0
        var anomaly = 0
        var ipv6 = 0
        var certificates = 0
        var expired = 0
        var expiredAt: String? = null
        val foldedFlows = HashSet<String>()
        val upstreams = linkedSetOf<String>()
        for (line in lines.subList(from, lines.size)) {
            when {
                // The ingress fast path is the other half of the DNS surface: when
                // the DoH dial cannot even be established dae logs here instead of
                // "forward to upstream failed", so both must be counted.
                line.contains("DNS forward to upstream failed") ||
                    line.contains("DNS ingress fast path failed") -> {
                    dns++
                    if (line.contains("certificate signed by unknown authority") ||
                        line.contains("failed to verify certificate") ||
                        line.contains("x509:")
                    ) {
                        certificates++
                        if (line.contains("certificate has expired") ||
                            line.contains("is not yet valid") ||
                            line.contains("is after ")
                        ) {
                            expired++
                            expiryInstant.find(line)?.groupValues?.get(1)?.let { expiredAt = it }
                        }
                    }
                    upstreamRegex.find(line)?.groupValues?.get(1)?.let { upstreams.add(it) }
                }
                line.contains("dropping UDP task from saturated per-flow queue") -> udp++
                line.contains("datapath anomaly:") -> {
                    val destination = line.substringAfter(" > ", "").trimEnd(')', ']', ',', ';')
                    val isIpv6 = destination.contains(':') && !ipv4Destination.matches(destination)
                    if (line.contains("pure SYN refused")) {
                        val key = flowTuple.find(line)?.value ?: line
                        if (foldedFlows.add(key)) {
                            if (isIpv6) ipv6++ else anomaly++
                        }
                    } else {
                        if (isIpv6) ipv6++ else anomaly++
                    }
                }
            }
        }
        return LogAlerts(dns, udp, anomaly, ipv6, certificates, expired, expiredAt, upstreams.toList())
    }
}
