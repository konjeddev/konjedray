package com.konjed.ray.ui.screens

import com.konjed.ray.ui.theme.Mono
import com.konjed.ray.ui.components.splitFlag
import com.konjed.ray.ui.components.Flags
import com.konjed.ray.ui.components.Flag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.material3.LocalTextStyle
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.material3.Icon
import androidx.compose.material.icons.rounded.Speed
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
import com.konjed.ray.data.gaugeAt
import com.konjed.ray.data.mbps
import com.konjed.ray.ui.AppViewModel
import com.konjed.ray.ui.Running
import com.konjed.ray.ui.rememberHaptics
import com.konjed.ray.ui.t
import com.konjed.ray.ui.theme.Grotesk
import com.konjed.ray.ui.theme.LocalPalette
import com.konjed.ray.ui.theme.Palette
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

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
                    // the pages differ in height: the card grows and shrinks smoothly when switching
                    Column(Modifier.animateContentSize(spring(dampingRatio = 0.9f, stiffness = 400f)), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (tab == 0) {
                            // the needle follows the running half, then settles on the download speed
                            val up = s.running == Running.Speed && s.uploading
                            val bits = if (up) s.up else s.down
                            Gauge(SPEED_STOPS, (bits ?: 0) / 1_000_000f, if (up) p.accent else p.ink, { if (bits == null && it < 0.05f) "0" else mbps((it * 1_000_000).toLong()) },
                                "Mbps · " + if (up) t("Upload") else t("Download"))
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Stat(null, p.ink, t("Ping"), s.ping?.toString(), Modifier.weight(1f)) {
                                    Text("ms", fontSize = 12.sp, color = p.muted)
                                }
                                Stat(Icons.Rounded.ArrowDownward, p.ink, t("Download"), s.down?.let { mbps(it) }, Modifier.weight(1f)) { Spark(s.downLine, p.ink) }
                                Stat(Icons.Rounded.ArrowUpward, p.upload, t("Upload"), s.up?.let { mbps(it) }, Modifier.weight(1f)) { Spark(s.upLine, p.accent) }
                            }
                            Text(if (s.used > 0) t("Used %s MB", "%.1f".format(java.util.Locale.US, s.used / 1_000_000.0))
                                else t("Uses up to %d MB of this server's data.", ((SPEED_DOWN_BYTES + SPEED_UP_BYTES) / 1_000_000).toInt()), fontSize = 12.sp, color = p.muted)
                            s.speedError?.let { Problem(it) }
                        } else {
                            val lat = s.latency
                            val running = s.running == Running.Latency
                            // each request moves the needle, then it settles on the average
                            val ms = if (running) lat.results.lastOrNull { it != null } else lat.average
                            Gauge(LATENCY_STOPS, (ms ?: 0).toFloat(), p.latency(ms ?: 0), { it.roundToInt().toString() },
                                if (running) "ms · ${lat.results.size} / ${s.count}" else if (ms != null) "ms · " + t("Average") else "ms")
                            Bars(lat.results, s.count, lat.average)
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Stat(null, p.ink, t("Fastest"), lat.fastest?.toString(), Modifier.weight(1f))
                                Stat(null, p.ink, t("Slowest"), lat.slowest?.toString(), Modifier.weight(1f))
                                Stat(null, p.ink, t("Jitter"), lat.jitter?.toString(), Modifier.weight(1f))
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(t("Requests"), fontSize = 12.sp, color = p.muted, modifier = Modifier.weight(1f))
                                listOf(10, 20, 50).forEach { n ->
                                    val on = s.count == n
                                    Box(Modifier.width(46.dp).height(32.dp).clip(RoundedCornerShape(50)).background(if (on) p.soft else Color.Transparent)
                                        .clickable(enabled = !running) { h.tick(); vm.tester.setCount(n) }, contentAlignment = Alignment.Center) {
                                        Text("$n", color = if (on) p.ink else p.muted, fontSize = 13.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal)
                                    }
                                }
                            }
                            Text(if (lat.failed > 0) t("Sent %d of %d · failed %d", lat.results.size, s.count, lat.failed) else testUrlSummary(store.settings.testUrl),
                                fontSize = 12.sp, color = p.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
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

private val SPEED_STOPS = listOf(0, 5, 10, 50, 100, 250, 500, 750, 1000)
private val LATENCY_STOPS = listOf(0, 25, 50, 100, 150, 200, 300, 500, 1000)

private fun Palette.latency(ms: Long) = if (ms < 100) good else if (ms < 200) mid else bad

/** A round speedometer: the needle and the arc swing to [value], and the number counts along. */
@Composable
private fun Gauge(stops: List<Int>, value: Float, arc: Color, number: (Float) -> String, unit: String) {
    val p = LocalPalette.current
    val at by animateFloatAsState(gaugeAt(stops, value), spring(dampingRatio = 0.85f, stiffness = 45f), label = "needle")
    val shown by animateFloatAsState(value, spring(dampingRatio = 1f, stiffness = 60f), label = "number")
    val color by animateColorAsState(arc, tween(300), label = "arc")
    val measurer = rememberTextMeasurer()
    val label = LocalTextStyle.current.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium)
    val labels = remember(stops, label, measurer) { stops.map { measurer.measure("$it", label) } }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            Box(Modifier.widthIn(max = 290.dp).fillMaxWidth().aspectRatio(300f / 250f)) {
                Canvas(Modifier.fillMaxSize()) {
                    val u = size.width / 300f
                    val c = Offset(150 * u, 132 * u)
                    val r = 118 * u
                    val box = Size(r * 2, r * 2)
                    val stroke = Stroke(14 * u, cap = StrokeCap.Round)
                    val pos = at.coerceIn(0f, 1f)
                    drawArc(p.soft, 150f, 240f, false, c - Offset(r, r), box, style = stroke)
                    if (pos > 0.004f) drawArc(color, 150f, 240f * pos, false, c - Offset(r, r), box, style = stroke)
                    labels.forEachIndexed { i, l ->
                        val t = i / (stops.size - 1f)
                        val a = Math.toRadians(150.0 + 240 * t)
                        val m = Offset(c.x + 91 * u * cos(a).toFloat(), c.y + 91 * u * sin(a).toFloat())
                        drawText(l, if (pos > 0.004f && t <= pos + 0.004f) p.ink else p.muted, m - Offset(l.size.width / 2f, l.size.height / 2f))
                    }
                    rotate(-120 + 240 * pos, c) {
                        drawPath(Path().apply {
                            moveTo(c.x - 4.5f * u, c.y)
                            lineTo(c.x - 1.2f * u, c.y - 70 * u)
                            quadraticTo(c.x, c.y - 73 * u, c.x + 1.2f * u, c.y - 70 * u)
                            lineTo(c.x + 4.5f * u, c.y)
                            close()
                        }, p.ink)
                    }
                    drawCircle(p.ink, 10 * u, c)
                    drawCircle(p.accent, 4 * u, c)
                }
                Column(Modifier.align(Alignment.BottomCenter), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(number(shown.coerceAtLeast(0f)), fontFamily = Grotesk, fontWeight = FontWeight.Bold, fontSize = 42.sp, lineHeight = 46.sp, maxLines = 1)
                    Text(unit, fontSize = 13.sp, color = p.muted, maxLines = 1)
                }
            }
        }
    }
}

/** A small number under its label, with something below it. */
@Composable
private fun Stat(icon: ImageVector?, tint: Color, label: String, value: String?, modifier: Modifier, below: @Composable () -> Unit = {}) {
    val p = LocalPalette.current
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            if (icon != null) Icon(icon, null, tint = tint, modifier = Modifier.size(14.dp))
            Text(label, fontSize = 12.sp, color = p.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(value ?: "–", fontFamily = Grotesk, fontWeight = FontWeight.Bold, fontSize = 20.sp, maxLines = 1)
        below()
    }
}

/** One bar per request in the color of its speed, with a dashed line at the average. */
@Composable
private fun Bars(results: List<Long?>, count: Int, average: Long?) {
    val p = LocalPalette.current
    Canvas(Modifier.fillMaxWidth().height(50.dp)) {
        val max = (results.filterNotNull().maxOrNull() ?: 0).coerceAtLeast(120)
        val n = maxOf(count, results.size)
        val slot = size.width / n
        for (i in 0 until n) {
            val ms = results.getOrNull(i)
            // a request that failed is a short red stub
            val h = if (ms == null) (if (i < results.size) 7 else 4).dp.toPx() else (size.height * ms / max).coerceAtLeast(4.dp.toPx())
            val color = if (i >= results.size) p.soft else if (ms == null) p.badText else p.latency(ms)
            drawRoundRect(color, Offset(i * slot + slot * 0.18f, size.height - h), Size(slot * 0.64f, h), CornerRadius(minOf(4.dp.toPx(), slot * 0.32f)))
        }
        if (average != null) {
            val y = size.height * (1 - average / max.toFloat())
            drawLine(p.ink, Offset(0f, y), Offset(size.width, y), 1.2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())))
        }
    }
}

/** How the speed went, as one thin line. */
@Composable
private fun Spark(values: List<Long>, color: Color) {
    Canvas(Modifier.fillMaxWidth().padding(top = 2.dp).height(16.dp)) {
        if (values.size < 2) return@Canvas
        val max = values.max().coerceAtLeast(1)
        // about 24 readings in 6 seconds, so the line grows from the left while it runs
        val gap = size.width / maxOf(24, values.size - 1)
        val pad = 1.dp.toPx()
        val path = Path()
        values.forEachIndexed { i, v ->
            val y = size.height - pad - (size.height - pad * 2) * v / max
            if (i == 0) path.moveTo(0f, y) else path.lineTo(i * gap, y)
        }
        drawPath(path, color, style = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round))
    }
}
