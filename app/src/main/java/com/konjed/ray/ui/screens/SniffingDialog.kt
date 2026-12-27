package com.konjed.ray.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.konjed.ray.core.Core
import com.konjed.ray.data.RouteRule
import com.konjed.ray.data.Sniffing
import com.konjed.ray.ui.AppViewModel
import com.konjed.ray.ui.rememberHaptics
import com.konjed.ray.ui.t
import com.konjed.ray.ui.theme.LocalPalette

@Composable
fun SniffingDialog(vm: AppViewModel, onDismiss: () -> Unit) {
    val h = rememberHaptics()
    val p = LocalPalette.current
    val store by vm.store.collectAsState()
    val legacy = store.settings.legacyCore
    var config by remember { mutableStateOf(store.settings.sniffing ?: Sniffing()) }
    var domains by remember { mutableStateOf(config.domains.joinToString(", ")) }
    var ips by remember { mutableStateOf(config.ips.joinToString(", ")) }
    var error by remember { mutableStateOf<String?>(null) }
    fun fail(message: String) { error = message; h.error() }
    SheetDialog(t("Sniffing"), onDismiss, error, bottom = {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoftButton(t("Cancel"), Modifier.weight(1f)) { h.tap(); onDismiss() }
            SoftButton(t("Save"), Modifier.weight(1f), filled = true) {
                if (config.enabled) {
                    if (config.protocols.isEmpty()) return@SoftButton fail(t("Select a protocol"))
                    val hosts = RouteRule.split(domains).map { entry ->
                        runCatching {
                            val parsed = RouteRule.site(entry, emptySet(), Core::validRegex)
                            if (':' in entry) parsed else parsed.removePrefix("domain:")
                        }.getOrElse { return@SoftButton fail(t("Invalid destination: %s", entry)) }
                    }
                    val networks = if (legacy) config.ips else RouteRule.split(ips).map { entry ->
                        runCatching { RouteRule.ip(entry, emptySet()) }
                            .getOrElse { return@SoftButton fail(t("Invalid destination: %s", entry)) }
                    }
                    config = config.copy(domains = hosts, ips = networks)
                }
                vm.updateSettings { it.copy(sniffing = config) }
                h.success()
                onDismiss()
            }
        }
    }) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Toggle(t("Enable sniffing"), config.enabled, h, t("Detect domains for routing when apps connect by IP.")) {
                config = config.copy(enabled = !config.enabled)
                error = null
            }
            if (config.enabled) {
                Text(t("Destination override"), fontWeight = FontWeight.SemiBold, color = p.muted, fontSize = 12.sp)
                for (key in listOf("http", "tls", "quic", "fakedns")) {
                    val on = key in config.protocols
                    Toggle(if (key == "fakedns") "FakeDNS" else key.uppercase(), on, h) {
                        config = config.copy(protocols = if (on) config.protocols - key else config.protocols + key)
                        error = null
                    }
                }
                Toggle(t("Route only"), config.routeOnly, h, t("Keep the original destination after routing.")) {
                    config = config.copy(routeOnly = !config.routeOnly)
                }
                Toggle(t("Metadata only"), config.metadataOnly, h, t("Skips HTTP, TLS and QUIC inspection. Only FakeDNS can supply a domain.")) {
                    config = config.copy(metadataOnly = !config.metadataOnly)
                }
                if ("fakedns" in config.protocols) Text(t("Requires FakeDNS in the Xray configuration."), color = p.muted, fontSize = 12.sp)
                Input(t("Excluded domains"), domains, { domains = it; error = null }, mono = true, placeholder = "example.org, example.net")
                if (!legacy) Input(t("Excluded IPs"), ips, { ips = it; error = null }, mono = true, placeholder = "10.0.0.0/8, 192.168.1.1")
                else Text(t("IP exclusions require the newest core."), color = p.muted, fontSize = 12.sp)
            }
        }
    }
}
