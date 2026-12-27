package com.konjed.ray.parser

import com.konjed.ray.data.*
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files

class GeoRoutingTest {
    private val base = ConfigBuilder.fullText(buildJsonObject { put("protocol", "blackhole") })

    @Test fun noSelectionKeepsOriginal() {
        assertEquals(base, ConfigBuilder.withRoutes(base, emptyList()))
    }

    @Test fun separateRulesAfterDnsBeforeProxy() {
        val text = ConfigBuilder.withRoutes(ConfigBuilder.withLan(base), listOf(RouteRule(listOf("geosite:google"), listOf("geoip:ir"))))
        val routing = Json.parseToJsonElement(text).jsonObject.getValue("routing").jsonObject
        val rules = routing.getValue("rules").jsonArray.map { it.jsonObject }
        assertEquals("IPOnDemand", routing.getValue("domainStrategy").jsonPrimitive.content)
        assertEquals(listOf("dns-out", "proxy", "direct", "direct", "proxy", "proxy"),
            rules.map { it.getValue("outboundTag").jsonPrimitive.content })
        assertEquals("""["geosite:google"]""", rules[2]["domain"].toString())
        assertEquals("""["geoip:ir"]""", rules[3]["ip"].toString())
        assertEquals("""["socks","lan-http"]""", rules[3]["inboundTag"].toString())
    }

    @Test fun customConfigKeepsExistingTag() {
        val text = ConfigBuilder.withRoutes("""{"outbounds":[{"protocol":"blackhole","tag":"direct"}]}""", listOf(RouteRule(listOf("geosite:google"))))
        val root = Json.parseToJsonElement(text).jsonObject
        assertEquals("freedom", root.getValue("outbounds").jsonArray.last().jsonObject.getValue("protocol").jsonPrimitive.content)
        assertTrue("direct-kr" in text)
        assertFalse("IPOnDemand" in text)
    }

    @Test fun indexesCodesAndRejectsTruncation() {
        val dir = Files.createTempDirectory("geo").toFile()
        try {
            val file = dir.resolve("geoip.dat")
            file.writeBytes(byteArrayOf(10, 6, 10, 2, 73, 82, 18, 0))
            assertEquals(listOf("geoip:ir"), GeoFile.IP.groups(dir))
            file.writeBytes(file.readBytes().dropLast(1).toByteArray())
            assertThrows(IllegalArgumentException::class.java) { GeoFile.IP.groups(dir) }
        } finally {
            dir.deleteRecursively()
        }
    }
    @Test fun csvAndValidation() {
        val groups = setOf("geosite:google", "geoip:ir")
        assertEquals(listOf("a.com", "b.net"), RouteRule.split(" a.com, b.net، a.com, "))
        assertEquals("domain:example.org", RouteRule.site("Example.org", groups))
        assertEquals("geoip:ir", RouteRule.ip("geoip:IR", groups))
        assertEquals("2001:db8::/32", RouteRule.ip("2001:db8::/32", groups))
        for (bad in listOf("300.0.0.1", "10.1.1.1/33", "geoip:missing", ":::/64")) {
            assertTrue(runCatching { RouteRule.ip(bad, groups) }.isFailure)
        }
        assertTrue(runCatching { RouteRule.site("https://a.org/", groups) }.isFailure)
    }

    @Test fun migrateOnce() {
        val fresh = Settings()
        assertFalse(fresh.routingEnabled)
        val old = fresh.copy(directRoutes = listOf("geosite:google", "geoip:ir")).migrateRoutes()
        assertTrue(old.routingEnabled)
        assertEquals("direct", old.routeRules.single().outbound)
        assertEquals(old, old.migrateRoutes())
    }

    @Test fun serverChainAndMissingTarget() {
        val hop = buildJsonObject { put("protocol", "socks") }
        val servers = ConfigBuilder.chain(listOf(hop, hop))
        val routes = listOf("server:a", "block", "server:a", "proxy", "server:gone").mapIndexed { i, tag ->
            RouteRule(listOf("domain:site$i.test"), outbound = tag)
        }
        val text = ConfigBuilder.withRoutes(base, routes) { if (it == "a") servers else null }
        val config = Json.parseToJsonElement(text).jsonObject
        val tags = config.getValue("routing").jsonObject.getValue("rules").jsonArray.drop(2)
            .map { it.jsonObject.getValue("outboundTag").jsonPrimitive.content }
        assertEquals(listOf(tags[0], "block", tags[0], "proxy", "block", "proxy"), tags)
        val imported = config.getValue("outbounds").jsonArray.filter { it.jsonObject.getValue("tag").jsonPrimitive.content.startsWith("kr-server-") }
        assertEquals(2, imported.size)
        assertEquals(imported[0].jsonObject["tag"], imported[1].jsonObject.getValue("streamSettings")
            .jsonObject.getValue("sockopt").jsonObject["dialerProxy"])
        assertEquals(tags[0], imported.last().jsonObject.getValue("tag").jsonPrimitive.content)
    }

    @Test fun regexPreservesCaseAndEmbeddedCommas() {
        val pattern = """regexp:^Foo[0-9]{1,3}[a,b]\.test$"""
        val mixed = RouteRule.split("example.org, $pattern, geosite:google")
        assertEquals(listOf("example.org", pattern, "geosite:google"), mixed)
        assertEquals(pattern, RouteRule.site(pattern, emptySet()) { it == pattern.removePrefix("regexp:") })
        assertTrue(runCatching { RouteRule.site("regexp:[", emptySet()) { false } }.isFailure)
        assertTrue(runCatching { RouteRule.site("regexp:", emptySet()) { true } }.isFailure)
    }

    @Test fun sniffingOnBothListeners() {
        val config = Sniffing(protocols = listOf("tls"), routeOnly = true, domains = listOf("example.org"), ips = listOf("10.0.0.0/8"))
        val shared = ConfigBuilder.withLan(base)
        fun options(s: Sniffing, legacy: Boolean) = Json.parseToJsonElement(ConfigBuilder.withSniffing(shared, s, legacy))
            .jsonObject.getValue("inbounds").jsonArray.map { it.jsonObject.getValue("sniffing").jsonObject }
        val both = options(config, false)
        assertEquals(2, both.size)
        assertEquals(both.first(), both.last())
        assertEquals("""["tls"]""", both.first()["destOverride"].toString())
        assertEquals(JsonPrimitive(true), both.first()["routeOnly"])
        assertTrue(both.first().containsKey("ipsExcluded"))
        assertTrue(options(config, true).none { it.containsKey("ipsExcluded") })
        assertTrue(options(config.copy(enabled = false), false).all { it["enabled"] == JsonPrimitive(false) })
    }
}
