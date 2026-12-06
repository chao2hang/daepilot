package io.github.daepilot.core.config

import io.github.daepilot.core.model.DnsConfig
import io.github.daepilot.core.model.GroupPolicy
import io.github.daepilot.core.model.Node
import io.github.daepilot.core.model.NodeProtocol
import io.github.daepilot.core.model.OutboundGroup
import io.github.daepilot.core.model.RenderSpec
import io.github.daepilot.core.model.RoutingRule
import io.github.daepilot.core.model.RoutingTemplate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class DaeConfigRendererTest {
    private fun node(id: String, name: String, link: String) =
        Node(id = id, name = name, protocol = NodeProtocol.fromScheme(link), link = link)

    private val hk = node("n1", "香港 01", "vless://uuid@1.2.3.4:443?type=tcp#HK")
    private val jp = node("n2", "香港 01", "trojan://pw@example.com:443#JP")

    private fun render(spec: RenderSpec) = DaeConfigRenderer.render(spec)

    @Test
    fun rewritesNodeNamesAndKeepsTagsUnique() {
        val config = render(RenderSpec(nodes = listOf(hk, jp)))
        assertTrue(config.contains("node {\n  id_01: 'vless://uuid@1.2.3.4:443?type=tcp#id_01'\n"))
        assertTrue(config.contains("id_01_n2: 'trojan://pw@example.com:443#id_01_n2'"))
    }

    @Test
    fun perNodeSkipCertVerifyOnlyRelaxesThatNode() {
        val insecure = hk.copy(skipCertVerify = true)
        val config = render(RenderSpec(nodes = listOf(insecure, jp)))
        // The global switch must stay closed; only the marked node carries the
        // per-node override.
        assertTrue(config.contains("  allow_insecure: false\n"))
        assertTrue(
            config.contains(
                "id_01: 'vless://uuid@1.2.3.4:443?type=tcp&allowInsecure=1#id_01'",
            ),
        )
        assertTrue(
            config.contains("id_01_n2: 'trojan://pw@example.com:443#id_01_n2'"),
        )
    }

    @Test
    fun selectedNodeUsesFixedPolicyOnItsDisplayName() {
        val config = render(RenderSpec(nodes = listOf(hk, jp), selectedNodeId = "n1"))
        assertTrue(
            config.contains(
                """
                group {
                  proxy {
                    filter: name('id_01')
                    policy: fixed(0)
                  }
                }
                """.trimIndent(),
            ),
        )
        assertTrue(config.contains("fallback: proxy"))
    }

    @Test
    fun withoutSelectionProxyContainsAllNodes() {
        val config = render(RenderSpec(nodes = listOf(hk, jp)))
        assertTrue(
            config.contains(
                """
                group {
                  proxy {
                    policy: min_moving_avg
                  }
                }
                """.trimIndent(),
            ),
        )
    }

    @Test
    fun customGroupIsSanitizedAndUsesDisplayNames() {
        val group = OutboundGroup(
            id = "g2",
            name = "direct",
            policy = GroupPolicy.RANDOM,
            nodeIds = listOf("n2"),
        )
        val config = render(RenderSpec(nodes = listOf(hk, jp), groups = listOf(group)))
        assertTrue(
            config.contains(
                "  group_g2 {\n" +
                    "    filter: name('id_01_n2')\n" +
                    "    policy: random\n" +
                    "  }",
            ),
        )
    }

    @Test
    fun defaultGroupDrivesProxyAndKeepsItsOwnDefinition() {
        val group = OutboundGroup(
            id = "g1",
            name = "香港组",
            key = "hk",
            policy = GroupPolicy.MIN_MOVING_AVG,
            nodeIds = listOf("n1"),
        )
        val config = render(
            RenderSpec(
                nodes = listOf(hk, jp),
                groups = listOf(group),
                defaultGroupId = "g1",
            ),
        )
        assertTrue(
            config.contains(
                """
                group {
                  proxy {
                    filter: name('id_01')
                    policy: min_moving_avg
                  }
                  hk {
                    filter: name('id_01')
                    policy: min_moving_avg
                  }
                }
                """.trimIndent(),
            ),
        )
        assertTrue(config.contains("fallback: proxy"))
    }

    @Test
    fun ruleCanTargetGroupKey() {
        val group = OutboundGroup(id = "g1", name = "香港组", key = "hk", nodeIds = listOf("n1"))
        val config = render(
            RenderSpec(
                nodes = listOf(hk),
                groups = listOf(group),
                customRules = listOf(RoutingRule("r1", "domain(telegram.org)", "hk")),
            ),
        )
        assertTrue(config.contains("domain(telegram.org) -> hk"))
    }

    @Test
    fun legacyRuleTargetingDisplayNameResolvesToGroupKey() {
        val group = OutboundGroup(id = "g1", name = "香港组", key = "hk", nodeIds = listOf("n1"))
        val config = render(
            RenderSpec(
                nodes = listOf(hk),
                groups = listOf(group),
                customRules = listOf(RoutingRule("r1", "domain(a.com)", "香港组")),
            ),
        )
        assertTrue(config.contains("domain(a.com) -> hk"))
    }

    @Test
    fun emptyDefaultGroupFallsBackToAllNodes() {
        val group = OutboundGroup(id = "g1", name = "空组", key = "empty", nodeIds = emptyList())
        val config = render(
            RenderSpec(
                nodes = listOf(hk, jp),
                groups = listOf(group),
                defaultGroupId = "g1",
            ),
        )
        assertTrue(config.contains("  proxy {\n    policy: min_moving_avg\n  }"))
        assertFalse(config.contains("  empty {"))
    }

    @Test
    fun routingRulesAreValidatedAndUnknownOutboundsFallBackToDirect() {
        val rules = listOf(
            RoutingRule("r1", "domain(geosite:cn)", "proxy"),
            RoutingRule("r2", "dip(8.8.8.8)", "ghost"),
            RoutingRule("r3", "domain(a.com) -> block", "proxy"),
            RoutingRule("r4", "domain(b.com)\nblock {}", "proxy"),
        )
        val config = render(RenderSpec(nodes = listOf(hk), customRules = rules))
        assertTrue(config.contains("domain(geosite:cn) -> proxy"))
        assertTrue(config.contains("dip(8.8.8.8) -> direct"))
        assertFalse(config.contains("domain(a.com)"))
        assertFalse(config.contains("domain(b.com)"))
    }

    @Test
    fun nodeEndpointsAreBypassedBeforeRouting() {
        val v6 = node("n3", "v6", "vless://uuid@[2001:db8::1]:443#V6")
        val domain = node("n4", "plain", "trojan://pw@example.com#P")
        val config = render(RenderSpec(nodes = listOf(hk, v6, domain)))
        assertTrue(config.contains("dip(1.2.3.4) && dport(443) -> must_direct"))
        assertTrue(config.contains("dip(\"2001:db8::1\") && dport(443) -> must_direct"))
        assertTrue(config.contains("domain(example.com) -> must_direct"))
    }

    @Test
    fun bypassRulesAreDeduplicated() {
        val rules = DaeConfigRenderer.buildNodeBypassRules(listOf(hk, hk))
        assertEquals(listOf("dip(1.2.3.4) && dport(443)"), rules)
    }

    @Test
    fun ssrBypassRuleUsesTheRealServerNotTheBase64Payload() {
        val payload = "hk2.example.com:8388:auth_aes128_sha1:aes-256-cfnm:sup3rsecret:plain"
        val encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(payload.toByteArray())
        val rules = DaeConfigRenderer.buildNodeBypassRules(
            listOf(node("n3", "SSR", "ssr://$encoded#SSR")),
        )
        assertEquals(listOf("domain(hk2.example.com) && dport(8388)"), rules)
    }

    @Test
    fun udpCheckDnsCarriesPortsSoTheHealthCheckSurvivesParsing() {
        // Default blocks IPv6, so health checks stay IPv4-only (a v6 check can
        // never pass without a v6 route and only flaps node health).
        val config = render(RenderSpec(nodes = listOf(hk)))
        assertTrue(config.contains("udp_check_dns: '8.8.8.8:53'"))
        assertTrue(config.contains("tcp_check_url: 'http://cp.cloudflare.com,1.1.1.1'"))
        assertFalse(config.contains("2001:4860:4860::8888"))
        assertFalse(config.contains("2606:4700:4700::1111"))
    }

    @Test
    fun healthChecksKeepIpv6WhenIpv6IsAllowed() {
        val config = render(RenderSpec(nodes = listOf(hk), dns = DnsConfig(blockIpv6 = false)))
        assertTrue(config.contains("udp_check_dns: '8.8.8.8:53,[2001:4860:4860::8888]:53'"))
        assertTrue(config.contains("tcp_check_url: 'http://cp.cloudflare.com,1.1.1.1,2606:4700:4700::1111'"))
    }

    @Test
    fun bypassPackageListIsSanitized() {
        val config = render(
            RenderSpec(
                nodes = listOf(hk),
                bypassPackages = listOf(" com.example.app ", "bad name", "com.example.app"),
            ),
        )
        assertTrue(config.contains("pname(com.example.app) -> must_direct"))
        assertTrue(config.contains("dscp(0x2f) -> must_direct"))
        assertFalse(config.contains("bad name"))
    }

    @Test
    fun pnameRulesMatchTheKernelTaskNameNotThePackageName() {
        val config = render(
            RenderSpec(
                nodes = listOf(hk),
                bypassPackages = listOf("com.tencent.mm", "com.android.chrome"),
            ),
        )
        // Android names a task with the last 15 characters of its process name.
        assertTrue(config.contains("pname(netd, rkstack.process) -> must_direct"))
        assertFalse(config.contains("com.android.networkstack.process"))
        assertTrue(config.contains("pname(com.tencent.mm, .android.chrome) -> must_direct"))
    }

    @Test
    fun whitelistAndDirectTemplatesFallBackToDirect() {
        val whitelist = render(RenderSpec(nodes = listOf(hk), template = RoutingTemplate.WHITELIST))
        assertTrue(whitelist.contains("fallback: direct"))
        assertFalse(whitelist.contains("domain(geosite:cn) -> direct"))

        val direct = render(RenderSpec(nodes = listOf(hk), template = RoutingTemplate.DIRECT))
        assertTrue(direct.contains("fallback: direct"))
    }

    @Test
    fun bypassMainlandTemplateAddsCnRules() {
        val config = render(RenderSpec(nodes = listOf(hk), template = RoutingTemplate.BYPASS_MAINLAND))
        assertTrue(config.contains("domain(geosite:cn) -> direct"))
        assertTrue(config.contains("dip(geoip:cn) -> direct"))
    }

    @Test
    fun playDownloadHostsAreProxiedBeforeCnDirectRules() {
        val group = OutboundGroup(
            id = "g1",
            name = "proxy",
            key = "proxy",
            nodeIds = listOf(hk.id),
        )
        val config = render(
            RenderSpec(
                nodes = listOf(hk),
                groups = listOf(group),
                template = RoutingTemplate.BYPASS_MAINLAND,
            ),
        )
        val play = config.indexOf(
            "domain(suffix: play.googleapis.com, suffix: play-fe.googleapis.com, " +
                "suffix: android.clients.google.com, suffix: services.googleapis.cn, " +
                "suffix: gvt1-cn.com, suffix: gvt2-cn.com, suffix: gvt1.com, " +
                "suffix: gvt2.com, suffix: dl.google.com, " +
                "suffix: xn--ngstr-lra8j.com) -> proxy",
        )
        val cn = config.indexOf("domain(geosite:cn) -> direct")
        assertTrue(play in 0 until cn)
        assertFalse(config.contains("services.googleapis.cn, suffix: gvt1-cn.com, " +
            "suffix: gvt2-cn.com) -> direct"))
        assertTrue(DaeConfigValidator.quickCheckConfig(config).ok)
    }

    @Test
    fun playFrontendsResolveDomesticallyWithoutTheProxy() {
        val config = render(RenderSpec(nodes = listOf(hk)))
        val aaaa = config.indexOf(
            "qtype(AAAA) && qname(suffix: play.googleapis.com, " +
                "suffix: play-fe.googleapis.com, suffix: android.clients.google.com, " +
                "suffix: googleapis.cn, suffix: services.googleapis.cn, suffix: gvt1-cn.com, " +
                "suffix: gvt2-cn.com, suffix: gvt1.com, suffix: gvt2.com, " +
                "suffix: dl.google.com, suffix: xn--ngstr-lra8j.com) -> reject",
        )
        val downloadDns = config.indexOf(
            "qname(suffix: services.googleapis.cn, suffix: gvt1-cn.com, " +
                "suffix: gvt2-cn.com, suffix: gvt1.com, suffix: gvt2.com, " +
                "suffix: dl.google.com, suffix: xn--ngstr-lra8j.com) -> googledns",
        )
        val geosite = config.indexOf("qname(geosite:cn) -> alidns")
        val genericAaaa = config.indexOf("qtype(AAAA) && !qname(geosite:cn) -> reject")
        val rule = config.indexOf(
            "qname(suffix: play.googleapis.com, suffix: play-fe.googleapis.com, " +
                "suffix: android.clients.google.com, suffix: googleapis.cn) -> alidns",
        )
        val fallback = config.indexOf("fallback: googledns")
        assertTrue(aaaa in 0 until downloadDns)
        assertTrue(downloadDns in 0 until geosite)
        assertTrue(geosite in 0 until genericAaaa)
        assertTrue(genericAaaa in 0 until rule)
        assertTrue(rule in 0 until fallback)
        // Every download host resolves abroad: the domestic answer for
        // services.googleapis.cn is the GGC cache that stalls at zero bytes,
        // and the dashed CDN names otherwise SERVFAIL.
        val alidnsLine = config.lineSequence().first {
            it.contains("qname(suffix: play.googleapis.com") && it.contains("-> alidns")
        }
        assertFalse(alidnsLine.contains("services.googleapis.cn"))
        assertFalse(alidnsLine.contains("gvt1.com"))
        assertFalse(alidnsLine.contains("gvt2.com"))
        assertFalse(alidnsLine.contains("dl.google.com"))
        assertFalse(alidnsLine.contains("xn--ngstr-lra8j.com"))
    }

    @Test
    fun playCdnIpv6IsRejectedBeforeEveryOtherDnsRule() {
        val config = render(RenderSpec(nodes = listOf(hk, jp)))
        val playAaaa = config.indexOf(
            "qtype(AAAA) && qname(suffix: play.googleapis.com, " +
                "suffix: play-fe.googleapis.com, suffix: android.clients.google.com, " +
                "suffix: googleapis.cn, suffix: services.googleapis.cn, suffix: gvt1-cn.com, " +
                "suffix: gvt2-cn.com, suffix: gvt1.com, suffix: gvt2.com, " +
                "suffix: dl.google.com, suffix: xn--ngstr-lra8j.com) -> reject",
        )
        val geosite = config.indexOf("qname(geosite:cn) -> alidns")
        val nodeDns = config.indexOf("qname(suffix: example.com) -> alidns")
        assertTrue(playAaaa in 0 until geosite)
        assertTrue(playAaaa in 0 until nodeDns)
    }

    @Test
    fun healthCheckIntervalScalesWithNodeCount() {
        fun interval(nodes: List<Node>) = Regex("check_interval: (\\d+)s")
            .find(render(RenderSpec(nodes = nodes)))!!
            .groupValues[1]
            .toInt()
        assertEquals(30, interval(listOf(hk, jp)))
        assertEquals(60, interval(List(12) { node("n$it", "n$it", "vless://u@1.2.3.$it:443") }))
        assertEquals(90, interval(List(25) { node("m$it", "m$it", "vless://u@1.2.3.$it:443") }))
    }

    @Test
    fun nodeDomainsResolveThroughDomesticDnsWithoutTheTunnel() {
        val config = render(RenderSpec(nodes = listOf(hk, jp)))
        val nodeRule = config.indexOf("qname(suffix: example.com) -> alidns")
        val fallback = config.indexOf("fallback: googledns")
        assertTrue(nodeRule in 0 until fallback)
        assertFalse(config.contains("qname(suffix: 1.2.3.4)"))

        val ipOnly = render(RenderSpec(nodes = listOf(hk)))
        assertFalse(ipOnly.contains("suffix: 1.2.3.4"))
    }

    @Test
    fun dnsUsesRequestAndResponseSections() {
        val config = render(RenderSpec(nodes = listOf(hk)))
        assertTrue(
            config.contains(
                "    request {\n" +
                    "      qtype(AAAA) && qname(suffix: play.googleapis.com, " +
                    "suffix: play-fe.googleapis.com, suffix: android.clients.google.com, " +
                    "suffix: googleapis.cn, suffix: services.googleapis.cn, " +
                    "suffix: gvt1-cn.com, suffix: gvt2-cn.com, suffix: gvt1.com, " +
                    "suffix: gvt2.com, suffix: dl.google.com, " +
                    "suffix: xn--ngstr-lra8j.com) -> reject\n" +
                    "      qname(suffix: services.googleapis.cn, suffix: gvt1-cn.com, " +
                    "suffix: gvt2-cn.com, suffix: gvt1.com, suffix: gvt2.com, " +
                    "suffix: dl.google.com, suffix: xn--ngstr-lra8j.com) -> googledns\n" +
                    "      qname(geosite:cn) -> alidns\n" +
                    "      qtype(AAAA) && !qname(geosite:cn) -> reject\n" +
                    "      qname(suffix: play.googleapis.com, suffix: play-fe.googleapis.com, " +
                    "suffix: android.clients.google.com, suffix: googleapis.cn) -> alidns\n" +
                    "      fallback: googledns\n" +
                    "    }",
            ),
        )
        assertTrue(config.contains("alidns: 'https://223.5.5.5/dns-query'"))
        assertTrue(config.contains("googledns: 'https://1.1.1.1/dns-query'"))
        assertTrue(config.contains("    response {\n      upstream(googledns) -> accept\n"))
        assertTrue(config.contains("# daepilot:ipv6=block"))

        val noCn = render(RenderSpec(nodes = listOf(hk), dns = DnsConfig(useDomesticForCn = false)))
        assertFalse(noCn.contains("qname(geosite:cn) -> alidns"))
    }

    @Test
    fun ipv6CanBeAllowedExplicitly() {
        val config = render(RenderSpec(nodes = listOf(hk), dns = DnsConfig(blockIpv6 = false)))
        assertFalse(config.contains("qtype(AAAA)"))
        assertTrue(config.contains("# daepilot:ipv6=allow"))
        assertFalse(config.contains("ipversion(6) -> block"))
    }

    @Test
    fun bypassMainlandBlocksProxiedIpv6BeforeCustomAndPlayRules() {
        val custom = RoutingRule("r1", "domain(example.com)", "proxy")
        val config = render(
            RenderSpec(
                nodes = listOf(hk),
                template = RoutingTemplate.BYPASS_MAINLAND,
                customRules = listOf(custom),
            ),
        )
        val blockIndex = config.indexOf("ipversion(6) && !dip(geoip:cn) -> block")
        val customIndex = config.indexOf("domain(example.com) -> proxy")
        val playIndex = config.indexOf("domain(suffix: play.googleapis.com")
        val cnIndex = config.indexOf("dip(geoip:cn) -> direct")
        val fallbackIndex = config.indexOf("fallback: proxy")
        // Blocked before a leaked/cached AAAA can hit a proxy rule, but CN IPv6
        // still reaches its direct rule.
        assertTrue(blockIndex in 0 until customIndex)
        assertTrue(blockIndex in 0 until playIndex)
        assertTrue(blockIndex in 0 until cnIndex)
        assertTrue(playIndex in 0 until cnIndex)
        assertTrue(cnIndex in 0 until fallbackIndex)
        assertFalse(config.contains("  ipversion(6) -> block\n"))
        assertTrue(DaeConfigValidator.quickCheckConfig(config).ok)
    }

    @Test
    fun templatesWithoutCnDirectBlockAllIpv6BeforeCustomRules() {
        val custom = RoutingRule("r1", "domain(example.com)", "direct")
        val global = render(
            RenderSpec(
                nodes = listOf(hk),
                template = RoutingTemplate.GLOBAL,
                customRules = listOf(custom),
            ),
        )
        val blockIndex = global.indexOf("  ipversion(6) -> block\n")
        val customIndex = global.indexOf("domain(example.com) -> direct")
        assertTrue(blockIndex in 0 until customIndex)
        assertTrue(DaeConfigValidator.quickCheckConfig(global).ok)

        val whitelist = render(
            RenderSpec(
                nodes = listOf(hk),
                template = RoutingTemplate.WHITELIST,
                customRules = listOf(custom),
            ),
        )
        assertTrue(whitelist.contains("  ipversion(6) -> block\n"))
        assertTrue(DaeConfigValidator.quickCheckConfig(whitelist).ok)
    }

    @Test
    fun singleQuotesInLinksAreEscaped() {
        val tricky = node("n5", "q", "vless://uuid@example.com:443?type=ws&path=%2Fa'b#Q")
        val config = render(RenderSpec(nodes = listOf(tricky)))
        assertTrue(config.contains("path=%2Fa\\'b"))
    }

    @Test
    fun sanitizesIdentifiersToAscii() {
        assertEquals("id_01", DaeConfigRenderer.sanitizeIdentifier("香港 01"))
        assertEquals("A", DaeConfigRenderer.sanitizeIdentifier("节点 A"))
        assertEquals("", DaeConfigRenderer.sanitizeIdentifier("节点"))
        assertEquals("id_123", DaeConfigRenderer.sanitizeIdentifier("123"))
    }

    @Test
    fun renderedConfigPassesStructuralCheckAndSetsDaeSocketMark() {
        val config = render(RenderSpec(nodes = listOf(hk, jp), selectedNodeId = "n1"))
        assertTrue(DaeConfigValidator.quickCheckConfig(config).ok)
        assertTrue(config.contains("subscription {\n}"))
        assertTrue(config.contains("so_mark_from_dae: 0x100"))
    }

    @Test
    fun dialsByIpUnlessAnExplicitModeIsGiven() {
        assertTrue(render(RenderSpec(nodes = listOf(hk))).contains("  dial_mode: ip\n"))
        assertTrue(
            render(RenderSpec(nodes = listOf(hk), dialMode = "domain"))
                .contains("  dial_mode: domain\n"),
        )
        assertTrue(
            render(RenderSpec(nodes = listOf(hk), dialMode = "bogus"))
                .contains("  dial_mode: ip\n"),
        )
    }

    @Test
    fun lanInterfaceIsOnlyRenderedForTetherSharing() {
        assertFalse(render(RenderSpec(nodes = listOf(hk))).contains("lan_interface"))
        assertTrue(
            render(RenderSpec(nodes = listOf(hk), lanInterface = "auto"))
                .contains("  lan_interface: auto\n"),
        )
    }

    @Test
    fun emptyNodeListRendersWithoutGroups() {
        val config = render(RenderSpec(nodes = emptyList()))
        assertTrue(config.contains("node {\n}"))
        assertTrue(config.contains("group {\n}"))
        assertTrue(config.contains("fallback: direct"))
    }

    @Test
    fun rewritesHy2AliasToDaeScheme() {
        val hy2 = node("n3", "HY", "hy2://pw@example.com:8443?sni=example.com#HY")
        val config = render(RenderSpec(nodes = listOf(hy2)))
        assertTrue(config.contains("hysteria2://pw@example.com:8443?sni=example.com#HY"))
        assertFalse(config.contains("'hy2://"))
    }

    @Test
    fun privateCustomRulesAreHoistedAboveThePrivateCatchAll() {
        val rules = listOf(
            RoutingRule("r1", "dip(8.8.8.8)", "proxy"),
            RoutingRule("r2", "dip(10.91.3.0/24)", "proxy"),
            RoutingRule("r3", "dip(172.16.2.0/24) && dport(443)", "proxy"),
            RoutingRule("r4", "dip('192.168.1.5')", "block"),
        )
        val config = render(RenderSpec(nodes = listOf(hk), customRules = rules))
        val catchAll = config.indexOf("dip(geoip:private) -> direct")
        assertTrue(catchAll > 0)
        // Order inside the hoisted block follows the user's list order.
        assertTrue(config.indexOf("dip(10.91.3.0/24) -> proxy") < catchAll)
        assertTrue(config.indexOf("dip(172.16.2.0/24) && dport(443) -> proxy") < catchAll)
        assertTrue(config.indexOf("dip('192.168.1.5') -> block") < catchAll)
        // Public destinations keep their place below the catch-all.
        assertTrue(config.indexOf("dip(8.8.8.8) -> proxy") > catchAll)
    }

    @Test
    fun domainAndPublicRulesStayBelowThePrivateCatchAll() {
        val rules = listOf(
            RoutingRule("r1", "domain(suffix: intranet.corp)", "proxy"),
            RoutingRule("r2", "dip(geoip:cn)", "proxy"),
            RoutingRule("r3", "dip(1.0.0.0/8)", "proxy"),
            RoutingRule("r4", "dip(172.32.0.0/12)", "proxy"),
            RoutingRule("r5", "dip(192.169.0.0/16)", "proxy"),
            RoutingRule("r6", "dip(11.0.0.0/8)", "proxy"),
        )
        val config = render(RenderSpec(nodes = listOf(hk), customRules = rules))
        val catchAll = config.indexOf("dip(geoip:private) -> direct")
        assertTrue(config.indexOf("domain(suffix: intranet.corp) -> proxy") > catchAll)
        assertTrue(config.indexOf("dip(geoip:cn) -> proxy") > catchAll)
        // 1.0.0.0/8 is public; only 10/8 is private. The neighbours of the
        // private blocks must stay below the catch-all too.
        assertTrue(config.indexOf("dip(1.0.0.0/8) -> proxy") > catchAll)
        assertTrue(config.indexOf("dip(172.32.0.0/12) -> proxy") > catchAll)
        assertTrue(config.indexOf("dip(192.169.0.0/16) -> proxy") > catchAll)
        assertTrue(config.indexOf("dip(11.0.0.0/8) -> proxy") > catchAll)
    }

    @Test
    fun explicitPrivateGeoipRuleIsHoisted() {
        val config = render(
            RenderSpec(
                nodes = listOf(hk),
                customRules = listOf(RoutingRule("r1", "dip(geoip:private)", "proxy")),
            ),
        )
        assertTrue(
            config.indexOf("dip(geoip:private) -> proxy") <
                config.indexOf("dip(geoip:private) -> direct"),
        )
    }

    @Test
    fun hoistedCustomRulesStayBelowNodeAndProbeBypassRules() {
        val config = render(
            RenderSpec(
                nodes = listOf(hk),
                customRules = listOf(RoutingRule("r1", "dip(10.0.0.0/8)", "proxy")),
            ),
        )
        val hoisted = config.indexOf("dip(10.0.0.0/8) -> proxy")
        assertTrue(config.indexOf("dip(1.2.3.4) && dport(443) -> must_direct") < hoisted)
        assertTrue(config.indexOf("pname(netd") < hoisted)
        assertTrue(config.indexOf("dip(224.0.0.0/3") < hoisted)
        // The private catch-all still precedes the IPv6 block, so private IPv6
        // keeps going direct instead of being blocked.
        assertTrue(
            config.indexOf("dip(geoip:private) -> direct") <
                config.indexOf("ipversion(6) && !dip(geoip:cn) -> block"),
        )
    }
}
