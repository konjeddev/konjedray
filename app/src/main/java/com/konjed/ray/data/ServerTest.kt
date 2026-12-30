package com.konjed.ray.data

import kotlin.math.abs
import kotlin.math.roundToLong

const val SPEED_PING_URL = "https://speed.cloudflare.com/__down?bytes=0"
const val SPEED_DOWN_BYTES = 10_000_000L
const val SPEED_UP_BYTES = 5_000_000L
const val SPEED_DOWN_URL = "https://speed.cloudflare.com/__down?bytes=$SPEED_DOWN_BYTES"
const val SPEED_UP_URL = "https://speed.cloudflare.com/__up"

/** The last speed test of a server, in bits per second. */
data class Speeds(val down: Long? = null, val up: Long? = null)

/** 48_200_000 bits per second -> "48.2" (Mbps). */
fun mbps(bits: Long): String = java.util.Locale.US.let { l ->
    val m = bits / 1_000_000.0
    if (m >= 100) "%.0f".format(l, m) else if (m >= 1) "%.1f".format(l, m) else "%.2f".format(l, m)
}

/** Latency requests in order; null is a request that got no reply. */
data class Latency(val results: List<Long?> = emptyList()) {
    private val replies get() = results.filterNotNull()
    val average: Long? get() = replies.takeIf { it.isNotEmpty() }?.average()?.roundToLong()
    /** The average change between one reply and the next. */
    val jitter: Long? get() = replies.takeIf { it.size > 1 }?.zipWithNext { a, b -> abs(b - a) }?.average()?.roundToLong()
    val failed: Int get() = results.count { it == null }
}
