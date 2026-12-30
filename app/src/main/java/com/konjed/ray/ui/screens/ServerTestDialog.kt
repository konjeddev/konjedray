package com.konjed.ray.ui.screens

import com.konjed.ray.ui.components.BirdMood
import com.konjed.ray.ui.components.Cockatiel
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.konjed.ray.data.Profile
import com.konjed.ray.data.SPEED_DOWN_BYTES
import com.konjed.ray.data.SPEED_UP_BYTES
import com.konjed.ray.data.mbps
import com.konjed.ray.ui.AppViewModel
import com.konjed.ray.ui.Running
import com.konjed.ray.ui.rememberHaptics
import com.konjed.ray.ui.t
import com.konjed.ray.ui.theme.Grotesk
import com.konjed.ray.ui.theme.LocalPalette

/** Speed and latency tests of one server. Closing it stops whatever is running. */
@Composable
fun ServerTestDialog(vm: AppViewModel, prof: Profile, onDismiss: () -> Unit) {
    val p = LocalPalette.current
    val h = rememberHaptics()
    val s by vm.tester.state.collectAsState()
    val store by vm.store.collectAsState()
    remember(prof.id) { vm.tester.open(prof) }
    DisposableEffect(prof.id) { onDispose { vm.tester.stop() } }
    // the whole card, text included, is drawn at 90% of the usual size
    val density = LocalDensity.current
    PopupWindow(onDismiss) {
        CompositionLocalProvider(LocalDensity provides Density(density.density * 0.9f, density.fontScale)) {
            Column(Modifier.width((LocalConfiguration.current.screenWidthDp - 40).dp).clip(RoundedCornerShape(26.dp)).background(p.card)
                .border(1.dp, p.line, RoundedCornerShape(26.dp))) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(t("Server test"), fontFamily = Grotesk, fontWeight = FontWeight.Bold, fontSize = 19.sp)
                            Text(prof.name, fontSize = 13.sp, color = p.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        IconSquare(Icons.Rounded.Close, t("Close")) { h.tap(); onDismiss() }
                    }

                    val speeding = s.running == Running.Speed
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Section(t("Speed"))
                        Spacer(Modifier.weight(1f))
                        // Konjed flies while the test runs
                        if (speeding) Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(p.ink)) {
                            Cockatiel(p.accent, Modifier.size(34.dp), mood = BirdMood.Flying, rings = false)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Tile(t("Download"), s.down?.let { "↓ " + mbps(it) }, "Mbps", speeding && !s.uploading, Modifier.weight(1f))
                        Tile(t("Upload"), s.up?.let { "↑ " + mbps(it) }, "Mbps", speeding && s.uploading, Modifier.weight(1f))
                    }
                    if (s.downLine.isNotEmpty()) Graph(s.downLine, s.upLine)
                    if (s.ping != null) Row {
                        Text(t("Ping %d ms", s.ping!!.toInt()), fontSize = 12.sp, color = p.muted, modifier = Modifier.weight(1f))
                        Text(t("Used %s MB", "%.1f".format(java.util.Locale.US, s.used / 1_000_000.0)), fontSize = 12.sp, color = p.muted)
                    }
                    s.speedError?.let { Problem(it) }
                    SoftButton(if (speeding) t("Stop") else t("Start speed test"), Modifier.fillMaxWidth(), filled = true) {
                        h.tap(); if (speeding) vm.tester.stop() else vm.tester.speed(prof)
                    }
                    Text(t("Uses up to %d MB of this server's data.", ((SPEED_DOWN_BYTES + SPEED_UP_BYTES) / 1_000_000).toInt()), fontSize = 12.sp, color = p.muted)

                    Box(Modifier.padding(top = 4.dp).fillMaxWidth().height(1.dp).background(p.line))
                    Section(t("Latency"))
                    Text(testUrlSummary(store.settings.testUrl), fontSize = 12.sp, color = p.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val pinging = s.running == Running.Latency
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(10, 20, 50).forEach { n ->
                            val on = s.count == n
                            Box(Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(12.dp)).background(if (on) p.ink else p.soft)
                                .clickable(enabled = !pinging) { h.tick(); vm.tester.setCount(n) }, contentAlignment = Alignment.Center) {
                                Text(t("%d requests", n), color = if (on) p.onInk else p.ink, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                    }
                    val lat = s.latency
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Tile(t("Average"), lat.average?.toString(), "ms", false, Modifier.weight(1f))
                        Tile(t("Jitter"), lat.jitter?.toString(), "ms", false, Modifier.weight(1f))
                    }
                    if (lat.results.isNotEmpty()) Text(t("Sent %d of %d · failed %d", lat.results.size, s.count, lat.failed), fontSize = 12.sp, color = p.muted)
                    s.latencyError?.let { Problem(it) }
                    SoftButton(if (pinging) t("Stop") else t("Start latency test"), Modifier.fillMaxWidth(), filled = true) {
                        h.tap(); if (pinging) vm.tester.stop() else vm.tester.latency(prof, store.settings.testUrl)
                    }
                }
            }
        }
    }
}

@Composable
private fun Section(title: String) = Text(title, fontFamily = Grotesk, fontWeight = FontWeight.Bold, fontSize = 15.sp)

@Composable
private fun Problem(text: String) = Text(text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = LocalPalette.current.badText)

@Composable
private fun Tile(label: String, value: String?, unit: String, active: Boolean, modifier: Modifier) {
    val p = LocalPalette.current
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(p.bg).border(if (active) 2.dp else 1.dp, if (active) p.ink else p.line, RoundedCornerShape(12.dp))
        .padding(horizontal = 12.dp, vertical = 9.dp)) {
        Text(label, fontSize = 12.sp, color = p.muted, maxLines = 1)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Text(value ?: "—", fontFamily = Grotesk, fontWeight = FontWeight.Bold, fontSize = 24.sp, maxLines = 1)
            Text(unit, fontSize = 11.sp, color = p.muted)
        }
    }
}

/** Download in the ink color on the left half, upload in the accent on the right, on one shared scale. */
@Composable
private fun Graph(down: List<Long>, up: List<Long>) {
    val p = LocalPalette.current
    val ink: Color = p.ink
    Canvas(Modifier.fillMaxWidth().height(56.dp)) {
        val max = (down + up).maxOrNull()?.coerceAtLeast(1) ?: 1
        fun draw(values: List<Long>, left: Float, color: Color) {
            if (values.isEmpty()) return
            val width = size.width / 2 - 6.dp.toPx()
            val points = values.mapIndexed { i, v ->
                Offset(left + width * i / (values.size - 1).coerceAtLeast(1), size.height - 2.dp.toPx() - (size.height - 4.dp.toPx()) * v / max)
            }
            val path = Path().apply { moveTo(points[0].x, points[0].y); points.drop(1).forEach { lineTo(it.x, it.y) } }
            drawPath(path, color, style = Stroke(2.dp.toPx()))
        }
        draw(down, 0f, ink)
        draw(up, size.width / 2 + 6.dp.toPx(), p.accent)
    }
}
