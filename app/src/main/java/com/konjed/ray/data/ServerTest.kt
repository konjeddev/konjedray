package com.konjed.ray.data

import kotlin.math.abs
import kotlin.math.roundToLong

const val SPEED_PING_URL = "https://speed.cloudflare.com/__down?bytes=0"
// Each direction runs for 6 seconds, or until this much has moved. Cloudflare refuses 100 MB and more.
const val SPEED_DOWN_BYTES = 99_000_000L
const val SPEED_UP_BYTES = 50_000_000L
// asked for instead when Cloudflare refuses the big one
const val SPEED_DOWN_SMALL = 10_000_000L
const val SPEED_UP_SMALL = 5_000_000L
fun speedDownUrl(bytes: Long) = "https://speed.cloudflare.com/__down?bytes=$bytes"
const val SPEED_UP_URL = "https://speed.cloudflare.com/__up"

/** The last speed test of a server, in bits per second. */
data class Speeds(val down: Long? = null, val up: Long? = null)

/** 48_200_000 bits per second -> "48.2" (Mbps). */
fun mbps(bits: Long): String = java.util.Locale.US.let { l ->
    val m = bits / 1_000_000.0
    if (m >= 100) "%.0f".format(l, m) else if (m >= 1) "%.1f".format(l, m) else "%.2f".format(l, m)
}

/** Where [value] sits on a gauge whose [stops] are evenly spaced, from 0 to 1. */
fun gaugeAt(stops: List<Int>, value: Float): Float {
    val i = stops.indexOfFirst { value <= it }
    if (i < 0) return 1f
    if (i == 0) return 0f
    val from = stops[i - 1]
    return (i - 1 + (value - from) / (stops[i] - from)) / (stops.size - 1)
}

/** Latency requests in order; null is a request that got no reply. */
data class Latency(val results: List<Long?> = emptyList()) {
    private val replies get() = results.filterNotNull()
    val average: Long? get() = replies.takeIf { it.isNotEmpty() }?.average()?.roundToLong()
    /** The average change between one reply and the next. */
    val jitter: Long? get() = replies.takeIf { it.size > 1 }?.zipWithNext { a, b -> abs(b - a) }?.average()?.roundToLong()
    val fastest: Long? get() = replies.minOrNull()
    val slowest: Long? get() = replies.maxOrNull()
    val failed: Int get() = results.count { it == null }
}
