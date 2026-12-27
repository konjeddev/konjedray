package com.konjed.ray.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.konjed.ray.data.RouteRule
import com.konjed.ray.ui.AppViewModel
import com.konjed.ray.ui.I18n
import com.konjed.ray.ui.rememberHaptics
import com.konjed.ray.ui.t
import com.konjed.ray.ui.theme.LocalPalette
import java.util.Locale

@Composable
fun RoutingDialog(vm: AppViewModel, onDismiss: () -> Unit) {
    val p = LocalPalette.current
    val h = rememberHaptics()
    val store by vm.store.collectAsState()
    val settings = store.settings
    val rules = settings.routeRules
    var editing by remember { mutableStateOf<Int?>(null) }
    val options = remember(store.profiles) {
        listOf("direct" to "direct", "proxy" to "proxy", "block" to "block") +
            store.profiles.map { "server:" + it.id to "${it.name} · ${it.address.ifBlank { it.protocol }}" }
    }
    fun save(items: List<RouteRule>) = vm.updateSettings { it.copy(routeRules = items) }
    fun move(from: Int, to: Int) {
        h.tick()
        save(rules.toMutableList().apply { add(to, removeAt(from)) })
    }
    val index = editing
    if (index != null) {
        RuleEditor(vm, rules.getOrNull(index), options, { editing = null }) { updated ->
            val list = rules.toMutableList()
            if (updated == null) list.removeAt(index)
            else if (index == list.size) list.add(updated) else list[index] = updated
            save(list)
            editing = null
        }
        return
    }
    SheetDialog(t("Routing"), onDismiss, bottom = {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoftButton(t("Done"), Modifier.weight(1f)) { h.tap(); onDismiss() }
            SoftButton(t("Add rule"), Modifier.weight(1f), filled = true) { h.tap(); editing = rules.size }
        }
    }) {
        LazyColumn(contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Toggle(t("Enable routing"), settings.routingEnabled, h, t("GeoSite and GeoIP are included.")) {
                    vm.updateSettings { it.copy(routingEnabled = !it.routingEnabled) }
                }
                Text(t("First matching rule wins. Tap a rule to edit it."), fontSize = 12.sp,
                    color = p.muted, modifier = Modifier.padding(vertical = 8.dp))
            }
            itemsIndexed(rules) { i, rule ->
                val label = options.firstOrNull { it.first == rule.outbound }?.second
                val shape = RoundedCornerShape(14.dp)
                Row(Modifier.fillMaxWidth().clip(shape).background(p.bg).border(1.dp, p.line, shape)
                    .clickable { h.tap(); editing = i }.padding(10.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("${i+1}  ·  " + (label ?: t("Missing server · blocked")), fontWeight = FontWeight.Bold,
                            color = if (label == null) p.badText else p.ink, fontSize = 14.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text((rule.sites + rule.ips).joinToString(", ") { it.removePrefix("domain:") },
                            fontSize = 12.sp, color = p.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    if (i > 0) IconSquare(Icons.Rounded.KeyboardArrowUp, t("Move up")) { move(i, i-1) }
                    if (i < rules.lastIndex) IconSquare(Icons.Rounded.KeyboardArrowDown, t("Move down")) { move(i, i+1) }
                    IconSquare(Icons.Rounded.Edit, t("Edit rule")) { h.tap(); editing = i }
                }
            }
        }
    }
}

@Composable
private fun RuleEditor(vm: AppViewModel, rule: RouteRule?, options: List<Pair<String, String>>,
                       close: () -> Unit, save: (RouteRule?) -> Unit) {
    val p = LocalPalette.current
    val h = rememberHaptics()
    var sites by remember { mutableStateOf(rule?.sites.orEmpty().joinToString(", ") { it.removePrefix("domain:") }) }
    var ips by remember { mutableStateOf(rule?.ips.orEmpty().joinToString(", ")) }
    var tag by remember { mutableStateOf(rule?.outbound ?: "direct") }
    var open by remember { mutableStateOf(false) }
    var groups by remember { mutableStateOf<Set<String>?>(null) }
    var picker by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf(false) }
    LaunchedEffect(vm) {
        try { groups = vm.routeGroups().toSet() }
        catch (e: java.io.IOException) { error = t("Could not read routing files") }
        catch (e: IllegalArgumentException) { error = t("Could not read routing files") }
    }
    val prefix = picker
    if (prefix != null) {
        val site = prefix == "geosite:"
        GroupPicker(groups.orEmpty().filter { it.startsWith(prefix) }, if (site) sites else ips, { picker = null }) {
            if (site) sites = it else ips = it
            error = null
            picker = null
        }
        return
    }
    fun fail(message: String) { error = message; h.error() }
    SheetDialog(t(if (rule == null) "Add rule" else "Edit rule"), close, error, bottom = {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (rule != null) IconSquare(Icons.Rounded.Delete, t("Delete")) { h.tick(); deleting = !deleting }
            SoftButton(t("Cancel"), Modifier.weight(1f)) { if (deleting) deleting = false else close() }
            SoftButton(t(if (deleting) "Delete" else "Save"), Modifier.weight(1f), filled = true) {
                if (deleting) { h.tap(); save(null); return@SoftButton }
                val domains = RouteRule.split(sites)
                val addresses = RouteRule.split(ips)
                if (domains.isEmpty() && addresses.isEmpty()) return@SoftButton fail(t("Enter a site or IP address"))
                if (options.none { it.first == tag }) return@SoftButton fail(t("Choose an outbound"))
                if (groups == null && (domains + addresses).any { it.startsWith("geo", true) && ':' in it })
                    return@SoftButton fail(t("Routing files are not ready"))
                val normalized = domains.map {
                    runCatching { RouteRule.site(it, groups.orEmpty(), com.konjed.ray.core.Core::validRegex) }.getOrElse { _ -> return@SoftButton fail(t("Invalid destination: %s", it)) }
                }
                val networks = addresses.map {
                    runCatching { RouteRule.ip(it, groups.orEmpty()) }.getOrElse { _ -> return@SoftButton fail(t("Invalid destination: %s", it)) }
                }
                h.success()
                save(RouteRule(normalized.distinct(), networks.distinct(), tag))
            }
        }
    }) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (deleting) {
                Text(t("Delete this rule?"), color = p.badText, fontWeight = FontWeight.Bold)
                return@Column
            }
            Text(t("Separate entries with commas. A site or IP match applies this rule."), color = p.muted, fontSize = 13.sp)
            Input(t("Sites"), sites, { sites = it; error = null }, mono = true, placeholder = "example.org, regexp:\\.ir$") {
                IconSquare(Icons.Rounded.Search, "GeoSite") { h.tap(); picker = "geosite:" }
            }
            Input(t("IP addresses"), ips, { ips = it; error = null }, mono = true, placeholder = "10.0.0.0/8, geoip:ir") {
                IconSquare(Icons.Rounded.Search, "GeoIP") { h.tap(); picker = "geoip:" }
            }
            Dropdown(t("Outbound tag"), if (options.any { it.first == tag }) tag else "", options, open, h,
                onToggle = { open = !open }) { tag = it; open = false; error = null }
            if (tag == "direct") Text(t("Selected destinations bypass the proxy and see your real IP."), color = p.muted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun GroupPicker(groups: List<String>, value: String, close: () -> Unit, done: (String) -> Unit) {
    val h = rememberHaptics()
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf(RouteRule.split(value).toSet()) }
    val lang = I18n.lang
    val labels = remember(groups, lang) {
        groups.associateWith { key ->
            val code = key.substringAfter(':')
            if (key.startsWith("geoip:") && code.length == 2)
                Locale("", code.uppercase()).getDisplayCountry(Locale.forLanguageTag(lang)) else key
        }
    }
    SheetDialog(t("Search groups or countries"), close, bottom = {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoftButton(t("Cancel"), Modifier.weight(1f)) { close() }
            SoftButton(t("Done"), Modifier.weight(1f), filled = true) { h.tap(); done(selected.joinToString(", ")) }
        }
    }) {
        Column(Modifier.padding(horizontal = 18.dp)) {
            Input("GeoSite · GeoIP", query, { query = it }, placeholder = t("Search groups or countries"))
            val visible = groups.filter { (it + " " + labels[it]).contains(query.trim(), true) }
            LazyColumn(Modifier.heightIn(max = 400.dp), contentPadding = PaddingValues(vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)) {
                if (visible.isEmpty()) item { Text(t("No matches")) }
                items(visible, key = { it }) { key ->
                    val on = key in selected
                    ModeRow(labels.getValue(key), if (labels[key] == key) key.substringBefore(':') else key, on) {
                        h.tick()
                        selected = if (on) selected - key else selected + key
                    }
                }
            }
        }
    }
}
