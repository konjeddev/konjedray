package com.konjed.ray.ui.screens

import com.konjed.ray.ui.theme.Mono
import com.konjed.ray.ui.components.splitFlag
import com.konjed.ray.ui.components.Flags
import com.konjed.ray.ui.components.Flag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.material3.Icon
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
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
                    Header(prof) { h.tap(); onDismiss() }
                    var tab by remember(prof.id) { mutableIntStateOf(0) }
                    Switch(tab) { h.tick(); tab = it }
                    // both pages keep at least the same height, so the card doesn't jump when switching
                    Column(Modifier.heightIn(min = 218.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (tab == 0) {
                            val speeding = s.running == Running.Speed
                            Row {
                                Stat(Icons.Rounded.ArrowDownward, p.ink, t("Download"), s.down?.let { mbps(it) }, "Mbps", Modifier.weight(1f))
                                Stat(Icons.Rounded.ArrowUpward, p.upload, t("Upload"), s.up?.let { mbps(it) }, "Mbps", Modifier.weight(1f))
                            }
                            Graph(s.downLine, s.upLine)
                            if (s.ping != null) Row {
                                Text(t("Ping %d ms", s.ping!!.toInt()), fontSize = 12.sp, color = p.muted, modifier = Modifier.weight(1f))
                                Text(t("Used %s MB", "%.1f".format(java.util.Locale.US, s.used / 1_000_000.0)), fontSize = 12.sp, color = p.muted)
                            } else Text(t("Uses up to %d MB of this server's data.", ((SPEED_DOWN_BYTES + SPEED_UP_BYTES) / 1_000_000).toInt()), fontSize = 12.sp, color = p.muted)
                            s.speedError?.let { Problem(it) }
                        } else {
                            val lat = s.latency
                            Row {
                                Stat(Icons.Rounded.Schedule, p.ink, t("Average"), lat.average?.toString(), "ms", Modifier.weight(1f))
                                Stat(Icons.Rounded.Waves, p.upload, t("Jitter"), lat.jitter?.toString(), "ms", Modifier.weight(1f))
                            }
                            Bars(lat.results, s.count, lat.average)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(t("Requests"), fontSize = 12.sp, color = p.muted, modifier = Modifier.weight(1f))
                                Row(Modifier.clip(RoundedCornerShape(50)).background(p.soft).padding(3.dp)) {
                                    listOf(10, 20, 50).forEach { n ->
                                        val on = s.count == n
                                        Box(Modifier.width(46.dp).height(30.dp).clip(RoundedCornerShape(50)).background(if (on) p.ink else Color.Transparent)
                                            .clickable(enabled = s.running != Running.Latency) { h.tick(); vm.tester.setCount(n) }, contentAlignment = Alignment.Center) {
                                            Text("$n", color = if (on) p.onInk else p.ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                            Text(testUrlSummary(store.settings.testUrl), fontSize = 12.sp, color = p.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (lat.results.isNotEmpty()) Text(t("Sent %d of %d · failed %d", lat.results.size, s.count, lat.failed), fontSize = 12.sp, color = p.muted)
                            s.latencyError?.let { Problem(it) }
                        }
                    }
                    val busy = s.running == if (tab == 0) Running.Speed else Running.Latency
                    SoftButton(if (busy) t("Stop") else if (tab == 0) t("Start speed test") else t("Start latency test"), Modifier.fillMaxWidth(), filled = true) {
                        h.tap()
                        if (busy) vm.tester.stop() else if (tab == 0) vm.tester.speed(prof) else vm.tester.latency(prof, store.settings.testUrl)
                    }
                }
            }
        }
    }
}

/** Flag, name and protocol, like the server's row, with a big close button. */
@Composable
private fun Header(prof: Profile, onClose: () -> Unit) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val country = remember(prof.name) { Flags.countryFor(ctx, prof.name) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Flag(country, 36.dp)
        Column(Modifier.weight(1f)) {
            Text(splitFlag(prof.name).second.ifBlank { prof.name }, fontFamily = Grotesk, fontWeight = FontWeight.Bold, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOf(protoOf(prof), endpointDetail(prof)).filter { it.isNotEmpty() }.joinToString(" · "), fontFamily = Mono, fontSize = 11.sp, color = p.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).border(1.dp, p.line, RoundedCornerShape(16.dp)).clickable(onClick = onClose),
            contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Close, t("Close"), tint = p.ink, modifier = Modifier.size(30.dp))
        }
    }
}

/** Speed or Latency: the dark block slides to the one that's chosen. */
@Composable
private fun Switch(tab: Int, onPick: (Int) -> Unit) {
    val p = LocalPalette.current
    val at by animateFloatAsState(tab.toFloat(), spring(dampingRatio = 0.7f, stiffness = 500f), label = "tab")
    BoxWithConstraints(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(p.soft).padding(4.dp)) {
        val half = maxWidth / 2
        Box(Modifier.offset(x = half * at).width(half).height(52.dp).clip(RoundedCornerShape(15.dp)).background(p.ink))
        Row {
            listOf(Triple(Icons.Rounded.Speed, t("Speed"), 0), Triple(Icons.AutoMirrored.Rounded.ShowChart, t("Latency"), 1)).forEach { (icon, label, i) ->
                val on = tab == i
                Row(Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(15.dp)).selectable(selected = on, role = Role.Tab) { onPick(i) },
                    horizontalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon, null, tint = if (on) p.accent else p.muted, modifier = Modifier.size(28.dp))
                    Text(label, color = if (on) p.onInk else p.muted, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun Problem(text: String) = Text(text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = LocalPalette.current.badText)

/** A number with its round icon, like the traffic card. */
@Composable
private fun Stat(icon: ImageVector, tint: Color, label: String, value: String?, unit: String, modifier: Modifier) {
    val p = LocalPalette.current
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(32.dp).clip(CircleShape).background(p.soft), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = tint, modifier = Modifier.size(21.dp))
            }
            Text(label.uppercase(), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = p.muted, maxLines = 1)
        }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(value ?: "—", fontFamily = Grotesk, fontWeight = FontWeight.Bold, fontSize = 28.sp, maxLines = 1, modifier = Modifier.alignByBaseline())
                Text(unit, fontSize = 12.sp, color = p.muted, modifier = Modifier.alignByBaseline())
            }
        }
    }
}

/** One bar per request, with a dashed line at the average. */
@Composable
private fun Bars(results: List<Long?>, count: Int, average: Long?) {
    val p = LocalPalette.current
    Canvas(Modifier.fillMaxWidth().height(56.dp)) {
        drawLine(p.soft, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
        val max = results.filterNotNull().maxOrNull()?.coerceAtLeast(1) ?: return@Canvas
        val slot = size.width / maxOf(count, results.size)
        results.forEachIndexed { i, ms ->
            // a request that failed is a short red stub
            val h = if (ms == null) 6.dp.toPx() else (size.height - 4.dp.toPx()) * ms / max
            drawRoundRect(if (ms == null) p.badText else p.ink, Offset(i * slot + slot * 0.25f, size.height - h), Size(slot * 0.5f, h), CornerRadius(slot * 0.25f))
        }
        if (average != null) {
            val y = size.height - (size.height - 4.dp.toPx()) * average / max
            drawLine(p.accent, Offset(0f, y), Offset(size.width, y), 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())))
        }
    }
}

/** Download in the ink color on the left half, upload in the accent on the right, on one shared scale. */
@Composable
private fun Graph(down: List<Long>, up: List<Long>) {
    val p = LocalPalette.current
    val ink: Color = p.ink
    Canvas(Modifier.fillMaxWidth().height(64.dp)) {
        listOf(0.04f, 0.5f, 0.96f).forEach { y -> drawLine(p.soft, Offset(0f, size.height * y), Offset(size.width, size.height * y), 1.dp.toPx()) }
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
