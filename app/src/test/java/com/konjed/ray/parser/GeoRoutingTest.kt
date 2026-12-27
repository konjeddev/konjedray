package com.konjed.ray.parser

import com.konjed.ray.data.GeoFile
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files

class GeoRoutingTest {
    private val base = ConfigBuilder.fullText(buildJsonObject { put("protocol", "blackhole") })

    @Test fun noSelectionKeepsOriginal() {
        assertEquals(base, ConfigBuilder.withDirectRoutes(base, emptyList()))
    }

    @Test fun separateRulesAfterDnsBeforeProxy() {
        val text = ConfigBuilder.withDirectRoutes(ConfigBuilder.withLan(base), listOf("geosite:google", "geoip:ir"))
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
        val text = ConfigBuilder.withDirectRoutes("""{"outbounds":[{"protocol":"blackhole","tag":"direct"}]}""", listOf("geosite:google"))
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
            assertEquals(listOf("geoip:ir"), GeoFile.IP.read(dir).groups)
            file.writeBytes(file.readBytes().dropLast(1).toByteArray())
            assertThrows(IllegalArgumentException::class.java) { GeoFile.IP.read(dir) }
        } finally {
            dir.deleteRecursively()
        }
    }
}
