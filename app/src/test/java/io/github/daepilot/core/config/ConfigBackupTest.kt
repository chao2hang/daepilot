package io.github.daepilot.core.config

import io.github.daepilot.core.model.AppSettings
import io.github.daepilot.core.model.AppSnapshot
import io.github.daepilot.core.model.DnsConfig
import io.github.daepilot.core.model.Node
import io.github.daepilot.core.model.NodeProtocol
import io.github.daepilot.core.model.OutboundGroup
import io.github.daepilot.core.model.RoutingRule
import io.github.daepilot.core.model.RoutingTemplate
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ConfigBackupTest {
    @Test
    fun `round trips manual nodes, rules, groups and settings`() {
        val snapshot = AppSnapshot(
            nodes = listOf(
                Node(
                    id = "n1",
                    name = "JP-Manual",
                    protocol = NodeProtocol.HYSTERIA2,
                    link = "hysteria2://pass@example.com:443#JP-Manual",
                    subscriptionId = null,
                    favorite = true,
                    skipCertVerify = true,
                ),
            ),
            groups = listOf(
                OutboundGroup(
                    id = "g1",
                    name = "Streaming",
                    nodeIds = listOf("n1"),
                ),
            ),
            rules = listOf(
                RoutingRule(
                    id = "r1",
                    expression = "domain(suffix:example.com)",
                    outbound = "g1",
                    enabled = true,
                ),
            ),
            template = RoutingTemplate.BYPASS_MAINLAND,
            selectedNodeId = "n1",
            defaultGroupId = "g1",
            settings = AppSettings(
                accentColor = "obsidian",
                liquidBlur = false,
                tetherShare = true,
            ),
            dns = DnsConfig(blockIpv6 = true),
        )

        val encoded = ConfigBackup.encode(snapshot, exportedAt = 1_700_000_000_000L)
        val decoded = ConfigBackup.decode(encoded)

        assertEquals(snapshot, decoded)
    }

    @Test
    fun `decodes raw AppSnapshot json directly`() {
        val snapshot = AppSnapshot(
            nodes = listOf(
                Node(
                    id = "n2",
                    name = "HK",
                    protocol = NodeProtocol.VLESS,
                    link = "vless://uuid@hk.example.com:443#HK",
                ),
            ),
            selectedNodeId = "n2",
        )
        val raw = Json { encodeDefaults = true }.encodeToString(AppSnapshot.serializer(), snapshot)
        assertEquals(snapshot, ConfigBackup.decode(raw))
    }

    @Test
    fun `rejects empty or invalid backup`() {
        assertThrows(IllegalArgumentException::class.java) {
            ConfigBackup.decode("   ")
        }
        assertThrows(IllegalArgumentException::class.java) {
            ConfigBackup.decode("{not-json")
        }
    }
}
