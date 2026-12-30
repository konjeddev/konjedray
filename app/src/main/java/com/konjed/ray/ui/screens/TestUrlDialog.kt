package com.konjed.ray.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.konjed.ray.data.Repository
import com.konjed.ray.data.TEST_URL_CLOUDFLARE
import com.konjed.ray.data.TEST_URL_GSTATIC
import com.konjed.ray.data.cleanTestUrl
import com.konjed.ray.ui.AppViewModel
import com.konjed.ray.ui.rememberHaptics
import com.konjed.ray.ui.t
import com.konjed.ray.ui.theme.LocalPalette

private val TestUrlPresets = listOf("Cloudflare" to TEST_URL_CLOUDFLARE, "Google" to TEST_URL_GSTATIC)

/** How the test address is shown in Settings: the preset's name, or the address without "https://". */
internal fun testUrlSummary(url: String): String =
    TestUrlPresets.firstOrNull { it.second == url }?.let { it.first + " · " + it.second.removePrefix("https://").substringBefore('/') }
        ?: url.removePrefix("https://")

@Composable
fun TestUrlDialog(vm: AppViewModel, onDismiss: () -> Unit) {
    val p = LocalPalette.current
    val h = rememberHaptics()
    val start = Repository.settings.testUrl
    val preset = TestUrlPresets.any { it.second == start }
    var choice by remember { mutableStateOf(if (preset) start else "custom") }
    var custom by remember { mutableStateOf(if (preset) "" else start) }
    var error by remember { mutableStateOf<String?>(null) }
    SheetDialog(t("Test URL"), onDismiss, error, bottom = {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoftButton(t("Cancel"), Modifier.weight(1f)) { h.tap(); onDismiss() }
            SoftButton(t("Save"), Modifier.weight(1f), filled = true) {
                val url = if (choice == "custom") cleanTestUrl(custom) else choice
                if (url == null) { h.error(); error = t("Enter a web address, like https://example.com/generate_204"); return@SoftButton }
                h.success()
                vm.setTestUrl(url)
                onDismiss()
            }
        }
    }) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            TestUrlPresets.forEach { (name, url) ->
                ModeRow(name, url.removePrefix("https://"), choice == url) { h.tick(); choice = url; error = null }
            }
            ModeRow(t("Custom"), t("Your own address"), choice == "custom") { h.tick(); choice = "custom" }
            AnimatedVisibility(choice == "custom") {
                Box(Modifier.padding(top = 4.dp)) {
                    Input("URL", custom, { custom = it; error = null }, mono = true, placeholder = "https://example.com/generate_204", keyboard = KeyboardType.Uri)
                }
            }
            Text(t("Used by the server tests and the connection check. The address should answer with code 204 or 200."),
                fontSize = 12.sp, color = p.muted)
        }
    }
}
