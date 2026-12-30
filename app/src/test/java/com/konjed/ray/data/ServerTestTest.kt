package com.konjed.ray.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ServerTestTest {
    @Test fun averagesAndJitterSkipFailures() {
        val l = Latency(listOf(100L, 110L, null, 90L))
        assertEquals(100L, l.average)
        assertEquals(15L, l.jitter)
        assertEquals(1, l.failed)
    }

    @Test fun nothingToAverage() {
        assertNull(Latency(listOf(null)).average)
        assertNull(Latency(listOf(50L)).jitter)
    }

    @Test fun fastestAndSlowest() {
        val l = Latency(listOf(100L, null, 90L, 140L))
        assertEquals(90L, l.fastest)
        assertEquals(140L, l.slowest)
    }

    @Test fun gaugeStretchesTheLowEnd() {
        val stops = listOf(0, 10, 100, 1000)
        assertEquals(0f, gaugeAt(stops, 0f), 0.001f)
        assertEquals(1 / 6f, gaugeAt(stops, 5f), 0.001f)
        assertEquals(2 / 3f, gaugeAt(stops, 100f), 0.001f)
        assertEquals(1f, gaugeAt(stops, 5000f), 0.001f)
    }

    @Test fun formatsMbps() {
        assertEquals("48.2", mbps(48_200_000))
        assertEquals("0.50", mbps(500_000))
        assertEquals("250", mbps(250_000_000))
    }
}
