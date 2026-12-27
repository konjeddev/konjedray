package com.konjed.ray.data

import kotlinx.serialization.Serializable
import java.net.IDN
import java.net.InetAddress

@Serializable
data class RouteRule(
    val sites: List<String> = emptyList(),
    val ips: List<String> = emptyList(),
    val outbound: String = "direct",
) {
    val needsGeo get() = sites.any { it.startsWith("geosite:") } || ips.any { it.startsWith("geoip:") }

    companion object {
        // Commas inside RE2 repetitions, character classes and quoted literals
        // belong to the expression, not to the surrounding list.
        fun split(text: String): List<String> {
            val result = linkedSetOf<String>()
            var start = 0
            var inClass = false
            var quoted = false
            var i = 0
            while (i < text.length) {
                val c = text[i]
                if (c == '\\' && i + 1 < text.length) {
                    val next = text[i + 1]
                    if (next == 'Q' && !inClass) quoted = true
                    if (next == 'E') quoted = false
                    i += 2
                    continue
                }
                if (!quoted) {
                    if (c == '[') inClass = true
                    if (c == ']') inClass = false
                    if (!inClass && c == '{') {
                        val repeat = repetition.matchAt(text, i)
                        if (repeat != null) { i = repeat.range.last + 1; continue }
                    }
                    if (!inClass && c in ",،，\n") {
                        result += text.substring(start, i).trim()
                        start = i + 1
                    }
                }
                i++
            }
            result += text.substring(start).trim()
            return result.filter { it.isNotEmpty() }
        }

        private val repetition = Regex("""\{[0-9]+,[0-9]*\}""")

        fun site(value: String, groups: Set<String>, validRegex: (String) -> Boolean = { false }): String {
            if (value.startsWith("regexp:", ignoreCase = true)) {
                val pattern = value.substringAfter(':')
                require(pattern.isNotBlank() && validRegex(pattern))
                return "regexp:$pattern"
            }
            val v = value.lowercase()
            if (v.startsWith("geosite:")) return v.also { require(it in groups) }
            val kind = v.substringBefore(':', "domain")
            require(kind in setOf("domain", "full", "keyword"))
            val host = v.substringAfter(':').removePrefix("*.").trimEnd('.')
            require(host.isNotBlank())
            val ascii = IDN.toASCII(host, IDN.USE_STD3_ASCII_RULES)
            require(ascii.length <= 253 && ascii.split('.').all { it.isNotBlank() })
            return "$kind:$ascii"
        }

        fun ip(value: String, groups: Set<String>): String {
            val v = value.lowercase()
            if (v.startsWith("geoip:")) return v.also { require(it in groups) }
            val addr = v.substringBefore('/')
            val ipv6 = ':' in addr
            if (ipv6) {
                require(addr.matches(Regex("[0-9a-f:]+")))
                InetAddress.getByName(addr)
            } else {
                val parts = addr.split('.')
                require(parts.size == 4 && parts.all { it.matches(Regex("0|[1-9][0-9]{0,2}")) && it.toInt() <= 255 })
            }
            if ('/' in v) {
                val bits = v.substringAfter('/')
                require(bits.matches(Regex("[0-9]{1,3}")) && bits.toInt() <= if (ipv6) 128 else 32)
            }
            return v
        }
    }
}

fun Settings.migrateRoutes(): Settings {
    if (directRoutes.isEmpty()) return this
    val rule = RouteRule(directRoutes.filter { it.startsWith("geosite:") }, directRoutes.filter { it.startsWith("geoip:") })
    return copy(routingEnabled = true, routeRules = routeRules + rule, directRoutes = emptyList())
}
