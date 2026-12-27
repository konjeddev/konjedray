package com.konjed.ray.data

import kotlinx.serialization.Serializable

@Serializable
data class Sniffing(
    val enabled: Boolean = true,
    val protocols: List<String> = listOf("http", "tls", "quic"),
    val routeOnly: Boolean = false,
    val metadataOnly: Boolean = false,
    val domains: List<String> = emptyList(),
    val ips: List<String> = emptyList(),
)
