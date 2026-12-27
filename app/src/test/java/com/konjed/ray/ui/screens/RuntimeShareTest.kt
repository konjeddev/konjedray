package com.konjed.ray.ui.screens

import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.konjed.ray.data.*
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class RuntimeShareTest {
    @Test fun scanBothStyles() {
        for (link in listOf("https://example.org/sub/test-123456789",
            "vless://user@example.com:443?path=" + "a1b2c3".repeat(60) + "#تهران")) {
            val image = ShareQr.render(link)
            val n = image.width
            val pixels = IntArray(n * n)
            image.getPixels(pixels, 0, n, 0, 0, n, n)
            val input = BinaryBitmap(HybridBinarizer(RGBLuminanceSource(n, n, pixels)))
            assertEquals(link, QRCodeReader().decode(input).text)
        }
    }

    @Test fun previewIncludesGlobalOverridesWithoutChangingServer() {
        val p = Profile(name = "test", protocol = "socks", address = "example.org",
            port = 1080, link = "", outbound = """{"protocol":"socks"}""")
        val settings = Settings(routingEnabled = true, shareLan = true,
            sniffing = Sniffing(enabled = false), routeRules = listOf(RouteRule(listOf("domain:example.org"))))
        val before = Repository.configText(p)
        val raw = Repository.runtimeConfig(p, settings, lan = settings.shareLan, preview = true)
        val json = Json.parseToJsonElement(raw).jsonObject
        val ins = json.getValue("inbounds").jsonArray
        assertEquals(2, ins.size)
        assertTrue(ins.all { it.jsonObject.getValue("sniffing").jsonObject["enabled"] == JsonPrimitive(false) })
        assertTrue(json.getValue("routing").toString().contains("domain:example.org"))
        assertEquals(before, Repository.configText(p))
    }
}
