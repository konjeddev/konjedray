package com.konjed.ray.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TestUrlTest {
    @Test fun completesAndAcceptsWebAddresses() {
        assertEquals(TEST_URL_CLOUDFLARE, cleanTestUrl("  cp.cloudflare.com/generate_204 "))
        assertEquals("http://example.com:8080/a", cleanTestUrl("http://example.com:8080/a"))
    }

    @Test fun rejectsOtherText() {
        listOf("", "   ", "two words", "ftp://example.com", "https://", "https://example.com:99999").forEach { assertNull(it, cleanTestUrl(it)) }
    }

    @Test fun cloudflareIsTheDefault() = assertEquals(TEST_URL_CLOUDFLARE, Settings().testUrl)

    @Test fun oldDefaultMovesOnce() {
        assertEquals(TEST_URL_CLOUDFLARE, withNewTestUrl(Settings(testUrl = TEST_URL_GSTATIC)).testUrl)
        assertEquals("https://example.com/a", withNewTestUrl(Settings(testUrl = "https://example.com/a")).testUrl)
    }
}
