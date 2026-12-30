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

    @Test fun gstaticIsTheDefault() = assertEquals(TEST_URL_GSTATIC, Settings().testUrl)
}
