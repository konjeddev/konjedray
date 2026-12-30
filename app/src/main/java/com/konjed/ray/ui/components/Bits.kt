package com.konjed.ray.ui.components

import kotlin.math.cos
import androidx.compose.ui.geometry.CornerRadius
import android.graphics.BlurMaskFilter
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.konjed.ray.ui.theme.LocalPalette

enum class BirdMood { Idle, Busy, Happy, Chill, Sleep, Morning, Flying, Trouble, Party }

private const val TAU = (2 * PI).toFloat()

private fun blinkAt(t: Float): Float {
    val ms = (t * 1000f) % 3400f
    return when {
        ms < 3100f -> 1f
        ms < 3200f -> 1f - 0.9f * (ms - 3100f) / 100f
        else -> min(1f, 0.1f + 0.9f * (ms - 3200f) / 120f)
    }
}

/**
 * The cockatiel logo, drawn on a 64×64 grid (with a 4-unit margin for the rings) like the design.
 *  - Idle: breathes softly and blinks; when you disconnect the crest droops, then slowly lifts again
 *  - Busy (connecting): bounces hard, crest flaps wide, head shakes, cheeks pulse
 *  - Happy (connected): pops bigger with the crest flared up and two rings rippling out,
 *    then sways its crest, tilts its head, blinks, glows its cheeks and does a little double hop
 *  - Chill (connected for a while): headphones, head bobbing to the beat
 *  - Sleep (at night): eyes shut, crest down, slow breathing and drifting z's
 *  - Morning: a sleepy blink and a big yawn under a rising sun
 *  - Flying (speed test): goggles on, crest swept back, wind rushing past
 *  - Trouble (couldn't connect): worried eye, trembling, a sliding drop
 *  - Party (New Year): party hat, confetti and hops
 */
@Composable
fun Cockatiel(body: Color, modifier: Modifier = Modifier, mood: BirdMood = BirdMood.Idle, rings: Boolean = true,
              /** For screenshots: draw the frame this many seconds after the mood started. */ previewAt: Float? = null) {
    val cheekColor = com.konjed.ray.ui.theme.LocalPalette.current.cheek
    var t by remember { mutableFloatStateOf(previewAt ?: 0f) }
    LaunchedEffect(previewAt) {
        if (previewAt != null) return@LaunchedEffect
        val start = withInfiniteAnimationFrameNanos { it }
        while (true) withInfiniteAnimationFrameNanos { t = (it - start) / 1_000_000_000f }
    }
    var since by remember { mutableFloatStateOf(if (previewAt != null) 0f else -10f) }
    var prev by remember { mutableStateOf(mood) }
    var current by remember { mutableStateOf(mood) }
    LaunchedEffect(mood) {
        if (mood != current) { prev = current; current = mood; since = t }
    }
    Canvas(modifier) {
        val e = t - since
        var crest: Float; var head = 0f; var ty = 0f; var sx = 1f; var sy = 1f; var eye = 1f; var cheek = 5.5f
        var r1 = 0f; var a1 = 0f; var r2 = 0f; var a2 = 0f
        var tx = 0f; var beak = 0f; var closed = 0  // closed: 1 = asleep, 2 = smiling
        when (mood) {
            BirdMood.Idle -> {
                val br = sin(t * TAU / 3.2f)
                sx = 1f + 0.02f * br; sy = sx; crest = -3f - 3f * br; eye = blinkAt(t + 1.1f)
                if (prev != BirdMood.Idle && e < 1.2f) { val d = exp(-4f * e); crest += 22f * d; ty = 2f * d }
            }
            BirdMood.Busy -> {
                val hh = abs(sin(PI.toFloat() * t / 0.3f))
                crest = -30f * hh; ty = -4f * hh; sy = 1f + 0.06f * hh; sx = 1f - 0.04f * hh
                head = 9f * sin(TAU * t / 0.9f); cheek = 5.5f + 0.8f * hh
            }
            BirdMood.Happy -> {
                val pop = 0.34f * exp(-4.5f * e) * sin(13f * e)
                sx = 1f + pop; sy = sx
                crest = -38f * exp(-3f * e) + 16f * sin(TAU * t / 1.2f)
                head = 10f * sin(TAU * t / 2.4f); eye = blinkAt(t)
                val ph = t % 3.6f
                if (ph < 0.6f) ty = -5f * abs(sin(ph * TAU / 0.6f))
                cheek = 5.5f + 0.9f * (0.5f + 0.5f * sin(TAU * t / 1.8f))
                if (rings && e in 0f..0.9f) { r1 = 8f + 34f * (e / 0.9f); a1 = 1f - e / 0.9f }
                val e2 = e - 0.18f
                if (rings && e2 in 0f..0.9f) { r2 = 8f + 34f * (e2 / 0.9f); a2 = (1f - e2 / 0.9f) * 0.7f }
            }
            BirdMood.Chill -> {
                val b = (t * 1.6f) % 1f
                val hit = exp(-5f * b)
                head = -3f + 11f * hit; ty = 1.5f * hit; tx = 1.2f * sin(PI.toFloat() * t * 1.6f)
                crest = -8f * sin(TAU * t * 1.6f - 0.9f); closed = 2
            }
            BirdMood.Sleep -> {
                val br = 0.5f - 0.5f * cos(t * TAU / 4.2f)
                sx = 1f + 0.035f * br; sy = sx; head = 13f + 2.5f * br; ty = 2f + br; crest = 24f + 3f * br; closed = 1
                // now and then one eye peeks
                if (t % 11f in 7f..8.2f) { closed = 0; eye = 0.55f; head = 5f; crest = 8f }
            }
            BirdMood.Morning -> {
                val c = (t % 6f) / 6f
                val yawn = bump(c, 0.18f, 0.55f)
                head = 7f - 20f * yawn; crest = 16f - 36f * yawn; beak = 28f * yawn; ty = 1.5f - 3f * yawn
                sy = 1f + 0.06f * yawn
                if (c < 0.62f) closed = 1 else eye = if (c > 0.9f) 0.3f else blinkAt(t)
                if (c in 0.66f..0.8f) head += 5f * sin(t * 40f)
            }
            BirdMood.Flying -> {
                ty = 2.5f * sin(TAU * t / 0.55f); tx = 1.5f + sin(TAU * t / 1.3f)
                head = 8f + 2f * sin(TAU * t / 0.55f); crest = -34f + 7f * sin(TAU * t / 0.16f); sx = 1.03f; sy = 0.97f
            }
            BirdMood.Trouble -> {
                tx = 0.7f * sin(t * 45f) * bump((t % 2.4f) / 2.4f, 0f, 0.4f)
                head = -6f + 4f * sin(TAU * t / 2.4f); crest = 22f + 3f * sin(t * 9f); eye = blinkAt(t * 1.6f); cheek = 4.6f
            }
            BirdMood.Party -> {
                val j = (t % 1.2f) / 1.2f
                // a bit smaller, so the hat stays inside the tile when he hops
                sx = 0.9f; sy = 0.9f
                if (j < 0.5f) ty = -3.5f * abs(sin(j * TAU)) else { val q = bump(j, 0.5f, 0.7f); sy -= 0.07f * q; sx += 0.05f * q }
                head = 9f * sin(TAU * t / 2.4f); crest = -14f + 8f * sin(TAU * t / 0.6f); closed = 2
                cheek = 5.8f + 0.6f * sin(TAU * t / 1.2f)
            }
        }
        val k = size.minDimension / 72f
        translate(4f * k, 4f * k) {
            scale(k, k, pivot = Offset.Zero) {
                if (a1 > 0f) drawCircle(body.copy(alpha = a1), r1, Offset(32f, 37f), style = Stroke(2.5f))
                if (a2 > 0f) drawCircle(body.copy(alpha = a2), r2, Offset(32f, 37f), style = Stroke(1.5f))
                behind(mood, t, body)
                translate(tx, ty) {
                    scale(sx, sy, pivot = Offset(32f, 55f)) {
                        rotate(head, pivot = Offset(32f, 50f)) {
                            rotate(crest, pivot = Offset(32f, 22f)) {
                                drawPath(Path().apply { moveTo(23f, 24f); quadraticTo(17f, 7f, 29f, 2f); quadraticTo(27f, 13f, 31f, 21f); close() }, body)
                                drawPath(Path().apply { moveTo(29f, 21f); quadraticTo(29f, 5f, 41f, 2f); quadraticTo(35f, 12f, 37f, 21f); close() }, body)
                            }
                            drawCircle(body, 18f, Offset(32f, 37f))
                            drawCircle(cheekColor, cheek, Offset(38f, 41f))
                            val dark = Color(0xFF17140F)
                            if (closed == 0) drawOval(dark, topLeft = Offset(33.6f, 33f - 2.4f * eye), size = Size(4.8f, 4.8f * eye))
                            else drawPath(Path().apply {
                                if (closed == 1) { moveTo(33f, 32.5f); quadraticTo(36f, 35.8f, 39f, 32.5f) }
                                else { moveTo(33f, 34.2f); quadraticTo(36f, 30f, 39f, 34.2f) }
                            }, dark, style = Stroke(1.8f, cap = StrokeCap.Round))
                            if (beak > 0.5f) drawPath(Path().apply { moveTo(46f, 41f); lineTo(55f, 44f); lineTo(52f, 50f); close() },
                                Color(0xFF5A2A22).copy(alpha = (beak / 12f).coerceAtMost(1f)))
                            // curved, hooked beak: smaller lower part tucked under the hooked upper part
                            rotate(beak, pivot = Offset(46f, 42f)) {
                                drawPath(Path().apply { moveTo(46.5f, 40.5f); quadraticTo(52.5f, 40f, 53.5f, 43.2f); quadraticTo(51f, 46.8f, 46f, 45.6f); close() }, Color(0xFF9C917E))
                            }
                            drawPath(Path().apply { moveTo(45.8f, 31.2f); cubicTo(52.5f, 29.6f, 58.6f, 35f, 56f, 45f); quadraticTo(53.6f, 39.6f, 46.4f, 40.8f); close() }, Color(0xFFC2B7A4))
                            worn(mood)
                        }
                    }
                }
                inFront(mood, t, body)
            }
        }
    }
}

/** 0 → 1 → 0, smoothly, while [x] goes from [from] to [to]. */
private fun bump(x: Float, from: Float, to: Float): Float =
    if (x <= from || x >= to) 0f else sin(PI.toFloat() * (x - from) / (to - from)).let { it * (2f - it) }

private val Cream = Color(0xFFF6F3EC)
private val Orange = Color(0xFFE8663A)

private fun DrawScope.behind(mood: BirdMood, t: Float, body: Color) {
    if (mood == BirdMood.Morning) {
        val c = Offset(8f, 14f - 4f * bump((t % 6f) / 6f, 0f, 1f))
        drawCircle(Color(0xFFF6B93B), 5f, c)
        rotate(t * 25f, c) {
            for (i in 0 until 8) rotate(i * 45f, c) { drawLine(Color(0xFFF6B93B), c + Offset(0f, -7f), c + Offset(0f, -9.5f), 1.4f, StrokeCap.Round) }
        }
    }
    if (mood == BirdMood.Flying) for (i in 0 until 3) {
        val x = 20f - ((t * 2.2f + i * 0.37f) % 1f) * 26f
        val y = 30f + i * 11f
        drawLine(Cream.copy(alpha = 0.65f), Offset(x - 9f, y), Offset(x, y), 1.6f, StrokeCap.Round)
    }
}

/** Things he puts on; they move with his head. */
private fun DrawScope.worn(mood: BirdMood) {
    when (mood) {
        BirdMood.Chill -> {
            drawPath(Path().apply { moveTo(22f, 36f); cubicTo(20f, 12f, 42f, 12f, 44f, 24f) }, Cream, style = Stroke(2.6f, cap = StrokeCap.Round))
            drawRoundRect(Orange, Offset(17f, 31f), Size(10f, 14f), CornerRadius(5f))
            drawRoundRect(Cream, Offset(17f, 31f), Size(10f, 14f), CornerRadius(5f), style = Stroke(1.6f))
        }
        BirdMood.Flying -> {
            drawLine(Orange, Offset(15.5f, 33f), Offset(31f, 33f), 3f)
            drawCircle(Color(0x887FC4E8), 6f, Offset(36f, 33f))
            drawCircle(Orange, 6f, Offset(36f, 33f), style = Stroke(2.2f))
        }
        BirdMood.Party -> {
            drawPath(Path().apply { moveTo(20f, 24f); lineTo(27f, 1f); lineTo(41f, 21f); close() }, Color(0xFF5B7FD1))
            drawLine(Color(0xFFF28BA8), Offset(23f, 14f), Offset(35f, 12.5f), 2.2f, StrokeCap.Round)
            drawCircle(Cream, 3.2f, Offset(27f, 1.5f))
        }
        BirdMood.Trouble -> drawLine(Color(0xFF17140F), Offset(32.5f, 29f), Offset(38f, 26.5f), 1.6f, StrokeCap.Round)
        else -> {}
    }
}

private fun DrawScope.inFront(mood: BirdMood, t: Float, body: Color) {
    when (mood) {
        BirdMood.Sleep -> for (i in 0 until 3) {
            val f = (t / 3f + i / 3f) % 1f
            val s = 2f + 3.5f * f
            val x = 50f + 10f * f + 2f * sin(f * 9f); val y = 24f - 24f * f
            drawPath(Path().apply { moveTo(x, y); lineTo(x + s, y); lineTo(x, y + s); lineTo(x + s, y + s) },
                Cream.copy(alpha = sin(PI.toFloat() * f)), style = Stroke(1.3f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        BirdMood.Chill -> for (i in 0 until 2) {
            val f = (t / 2.4f + i / 2f) % 1f
            note(Offset(if (i == 0) 58f else 8f, 30f - 24f * f), if (i == 0) body else Cream, sin(PI.toFloat() * f), 1f)
        }
        BirdMood.Trouble -> {
            val f = (t / 1.6f) % 1f
            val x = 54f; val y = 14f + 14f * f * f
            drawPath(Path().apply { moveTo(x, y - 6f); quadraticTo(x + 4.5f, y + 1f, x, y + 3f); quadraticTo(x - 4.5f, y + 1f, x, y - 6f); close() },
                Color(0xFF7FC4E8).copy(alpha = (1f - f * f * f)))
        }
        BirdMood.Party -> for (i in 0 until 9) {
            val f = (t * (0.35f + 0.05f * (i % 3)) + i * 0.137f) % 1f
            val x = (i * 23 % 64).toFloat() + 3f * sin(t * 2f + i); val y = -4f + 72f * f
            val c = listOf(Color(0xFFF28BA8), Color(0xFF9AD6A6), Color(0xFF7FC4E8), Cream)[i % 4]
            rotate(t * 200f + i * 40f, Offset(x, y)) { drawRect(c, Offset(x - 1.6f, y - 0.9f), Size(3.2f, 1.8f)) }
        }
        else -> {}
    }
}

/** A little ♪ whose head sits at [at]. */
internal fun DrawScope.note(at: Offset, color: Color, alpha: Float, s: Float) {
    val c = color.copy(alpha = alpha.coerceIn(0f, 1f))
    drawOval(c, at + Offset(-3f * s, -2f * s), Size(6f * s, 4.4f * s))
    drawPath(Path().apply { moveTo(at.x + 2.6f * s, at.y); lineTo(at.x + 2.6f * s, at.y - 11f * s); lineTo(at.x + 7f * s, at.y - 7.5f * s) },
        c, style = Stroke(1.5f * s, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** A round, softly glowing status light with a spreading halo — green tick or red cross. */
@Composable
fun GlowBadge(color: Color, ok: Boolean, modifier: Modifier = Modifier, size: Dp = 46.dp) {
    val t = rememberInfiniteTransition(label = "glow")
    val halo by t.animateFloat(0f, 1f, infiniteRepeatable(tween(2200, easing = LinearEasing)), label = "halo")
    val breathe by t.animateFloat(0.92f, 1.04f, infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "breathe")
    val pop = remember { Animatable(0.4f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, androidx.compose.animation.core.spring(0.45f, 400f)) }
    val f = size.value / 46f
    Canvas(modifier.size(size)) {
        val c = center
        val R = this.size.minDimension / 2
        // spreading halo
        val hs = 0.55f + 0.8f * halo
        drawCircle(color.copy(alpha = 0.22f * (1f - halo)), R * hs, c)
        // breathing ring
        drawCircle(color.copy(alpha = 0.16f), (R - 6.dp.toPx() * f) * breathe, c)
        val core = 13.dp.toPx() * f * pop.value
        // soft round glow behind the core
        drawIntoCanvas { cv ->
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color.copy(alpha = 0.65f).toArgb()
                maskFilter = BlurMaskFilter(9.dp.toPx() * f, BlurMaskFilter.Blur.NORMAL)
            }
            cv.nativeCanvas.drawCircle(c.x, c.y, core + 2.dp.toPx() * f, paint)
        }
        drawCircle(color.copy(alpha = 0.25f), core + 3.dp.toPx() * f, c)
        drawCircle(color, core, c)
        val w = 2.6.dp.toPx() * f
        if (ok) {
            val p = Path().apply {
                moveTo(c.x - core * 0.42f, c.y + core * 0.02f); lineTo(c.x - core * 0.1f, c.y + core * 0.34f); lineTo(c.x + core * 0.45f, c.y - core * 0.3f)
            }
            drawPath(p, Color.White, style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))
        } else {
            val d = core * 0.34f
            drawLine(Color.White, Offset(c.x - d, c.y - d), Offset(c.x + d, c.y + d), w, StrokeCap.Round)
            drawLine(Color.White, Offset(c.x + d, c.y - d), Offset(c.x - d, c.y + d), w, StrokeCap.Round)
        }
    }
}

@Composable
fun Spinner(track: Color, head: Color, modifier: Modifier = Modifier, size: Dp = 26.dp, stroke: Dp = 3.dp) {
    val t = rememberInfiniteTransition(label = "spin")
    val a by t.animateFloat(0f, 360f, infiniteRepeatable(tween(800, easing = LinearEasing)), label = "a")
    Canvas(modifier.size(size)) {
        val s = stroke.toPx()
        drawCircle(track, this.size.minDimension / 2 - s / 2, style = Stroke(s))
        rotate(a) {
            drawArc(head, -90f, 90f, false, topLeft = Offset(s / 2, s / 2), size = Size(this.size.width - s, this.size.height - s),
                style = Stroke(s, cap = StrokeCap.Round))
        }
    }
}

/** Upload/download chart that draws its lines in when it appears. */
@Composable
fun SpeedChart(history: List<Pair<Long, Long>>, maxValue: Float, modifier: Modifier = Modifier, /** how many readings fill the width */ points: Int = 60) {
    val p = LocalPalette.current
    val draw = remember { Animatable(0f) }
    LaunchedEffect(Unit) { draw.animateTo(1f, tween(1000, 150, FastOutSlowInEasing)) }
    Canvas(modifier) {
        listOf(0.06f, 0.5f, 0.94f).forEach { y ->
            drawLine(p.soft, Offset(0f, size.height * y), Offset(size.width, size.height * y), 1.dp.toPx())
        }
        if (history.size < 2) return@Canvas
        series(history.map { it.second }, maxValue, p.ink, draw.value, points)
        series(history.map { it.first }, maxValue, p.upload, draw.value, points)
    }
}

private fun DrawScope.series(values: List<Long>, maxV: Float, color: Color, progress: Float, n: Int) {
    val step = size.width / (n - 1)
    val pts = values.takeLast(n).let { v -> v.mapIndexed { i, y ->
        Offset((n - v.size + i) * step, size.height * 0.94f - (y / maxV).coerceIn(0f, 1f) * size.height * 0.88f) } }
    val path = Path().apply {
        moveTo(pts[0].x, pts[0].y)
        for (i in 1 until pts.size) { val a = pts[i - 1]; val b = pts[i]; val mx = (a.x + b.x) / 2; cubicTo(mx, a.y, mx, b.y, b.x, b.y) }
    }
    val pm = PathMeasure().apply { setPath(path, false) }
    val out = Path()
    pm.getSegment(0f, pm.length * progress, out, true)
    drawPath(out, color, style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** Splits a leading flag emoji from a name. */
fun splitFlag(name: String): Pair<String?, String> {
    val cps = name.codePoints().toArray()
    if (cps.size >= 2 && cps[0] in 0x1F1E6..0x1F1FF && cps[1] in 0x1F1E6..0x1F1FF) {
        return String(cps, 0, 2) to String(cps, 2, cps.size - 2).trim()
    }
    return null to name
}

@Composable
fun Dot(color: Color, size: Dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) { drawCircle(color) }
    }
}

fun Color.argb() = toArgb()
