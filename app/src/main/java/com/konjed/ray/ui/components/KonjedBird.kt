package com.konjed.ray.ui.components

import kotlin.math.max
import kotlin.math.exp
import kotlin.math.cos
import kotlin.math.abs
import com.konjed.ray.core.VpnState
import com.konjed.ray.core.Status
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.konjed.ray.ui.t
import com.konjed.ray.ui.theme.LocalPalette
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin

private fun path(d: String): Path = PathParser().parsePathString(d).toPath()

/** Konjed himself: a lutino cockatiel on a branch, with the logo's head. Drawn on a 380×520 canvas (the bird at 2.8×). */
private object Bird {
    val tailBack = path("M7 82L-9 124Q-10 133 -3 131L22 96Z")
    val tail = path("M12 84L-4 128Q-2 134 3 129L26 96Z")
    val branch = path("M-31 101.5Q20 97 82 101Q85 103.5 82 106Q20 109 -31 106.5Q-33 104 -31 101.5Z")
    val grain = path("M-26 104Q8 101.5 44 104")
    val twig = path("M66 101Q72 94 78 92")
    val leaf = path("M77 93Q78 84 86 83Q86 92 77 93Z")
    val body = path("M16 42C7 54 1 72 5 88C10 100 30 103 41 95C57 84 59 60 48 43Z")
    val bibSoft = path("M16 42Q13 46 11.2 50Q15 54 18 52Q21 59 26 55.5Q30 62 35 57Q40 63 44 57Q50 60 54.3 55Q52 48 48 43Z")
    val bib = path("M16 41Q14.5 43 13.2 46Q17 50 20 48Q23 55 28 52Q32 58 37 53Q42 58 45 52Q49 54 52 50Q50.5 46 48 42Z")
    val wing = path("M17 58C8 66 2 82 0 104C17 100 36 89 37 72C37 61 27 53 17 58Z")
    val wingTop = path("M17 58C12 62 8 69 6 77C16 81 28 78 36 68C34 59 25 54 17 58Z")
    val feathers = path("M8 84Q20 87 32 82M5 92Q14 93 23 90")
    val crest1 = path("M23 24Q17 7 29 2Q27 13 31 21Z")
    val crest2 = path("M29 21Q29 5 41 2Q35 12 37 21Z")
    val beakLow = path("M46.5 40.5Q52.5 40 53.5 43.2Q51 46.8 46 45.6Z")
    val beak = path("M45.8 31.2C52.5 29.6 58.6 35 56 45Q53.6 39.6 46.4 40.8Z")
    val toes = path("M26 98V103M30 98V104M34 98V103")
    val toes2 = path("M40 97V102.5M44 96.5V103.5M48 97.5V102.5")
    val bubbleTail = path("M256 84L258 114L276 84Z")
}

private val Yellow = Color(0xFFF2C230)
private val Dark = Color(0xFF17140F)
private val BubbleColor = Color(0xFFF6F3EC)

/** Value at time [x] of a looping movement given as (time, value) points, eased in between. */
private fun keys(x: Float, vararg k: Pair<Float, Float>): Float {
    val i = k.indexOfLast { it.first <= x }.coerceAtLeast(0)
    if (i == k.lastIndex) return k[i].second
    val (t0, v0) = k[i]; val (t1, v1) = k[i + 1]
    val f = ((x - t0) / (t1 - t0)).coerceIn(0f, 1f)
    return v0 + (v1 - v0) * (f * f * (3 - 2 * f))
}

private fun wave(t: Float, period: Float) = 0.5f - 0.5f * kotlin.math.cos(2 * PI.toFloat() * t / period)

/**
 * The full-body Konjed on a dark tile. He breathes, blinks, tilts his head and sways his tail;
 * tap him and he hops and says hello.
 * @param greet say hello right away (used when he opens from the logo)
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun KonjedBird(modifier: Modifier = Modifier, greet: Boolean = false, onTap: () -> Unit = {}, /** screenshots only */ previewAt: Float? = null, previewScene: Scene? = null) {
    val p = LocalPalette.current
    val status by VpnState.status.collectAsState()
    val auto = bigScene(rememberNow(30_000), status == Status.Connected)
    // hold him to see the other scenes, without waiting for the right time of day or year
    var picked by remember { mutableStateOf<Scene?>(null) }
    val scene = previewScene ?: picked ?: auto
    var time by remember { mutableFloatStateOf(previewAt ?: 0f) }
    var hopAt by remember { mutableFloatStateOf(-10f) }
    var hellos by remember { mutableIntStateOf(0) }
    var talking by remember { mutableStateOf(false) }
    LaunchedEffect(previewAt) {
        if (previewAt != null) return@LaunchedEffect
        val start = withInfiniteAnimationFrameNanos { it }
        while (true) withInfiniteAnimationFrameNanos { time = (it - start) / 1_000_000_000f }
    }
    LaunchedEffect(greet) { if (greet) { delay(350); hellos++ } }
    LaunchedEffect(hellos) { if (hellos > 0) { hopAt = time; talking = true; delay(3000); talking = false } }
    val bubble by animateFloatAsState(if (talking) 1f else 0f,
        if (talking) spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow) else spring(stiffness = Spring.StiffnessMedium), label = "bubble")

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(modifier.aspectRatio(380f / 520f).clip(RoundedCornerShape(26.dp)).background(if (p.dark) p.soft else p.ink)
            .combinedClickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button,
                onClickLabel = t("Say hello"), onLongClick = { onTap(); picked = Scene.entries[(scene.ordinal + 1) % Scene.entries.size] },
                onClick = { onTap(); hellos++ })) {
            val u = maxWidth / 380f
            Canvas(Modifier.fillMaxSize()) { bird(scene, time, time - hopAt) }
            if (bubble > 0.01f) Box(Modifier.fillMaxSize().graphicsLayer {
                val s = 0.3f + 0.7f * bubble
                scaleX = s; scaleY = s; alpha = bubble.coerceIn(0f, 1f); transformOrigin = TransformOrigin(258f / 380f, 114f / 520f)
            }) {
                Canvas(Modifier.fillMaxSize()) { scale(size.width / 380f, size.width / 380f, Offset.Zero) { drawPath(Bird.bubbleTail, BubbleColor) } }
                Box(Modifier.align(Alignment.TopEnd).padding(top = u * 28, end = u * 24).wrapContentWidth(unbounded = true).height(u * 58)
                    .background(BubbleColor, RoundedCornerShape(u * 18)).padding(horizontal = u * 22), contentAlignment = Alignment.Center) {
                    Text(t("Hey! I am konjed!"), color = Dark, fontWeight = FontWeight.SemiBold, fontSize = if (maxOf(u.value, 0f) < 0.72f) 13.sp else 15.sp, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

/** Where every part of him is at one moment. Angles are in degrees, distances on the logo's grid. */
private class Pose {
    var head = 0f; var dx = 0f; var dy = 0f; var crest = 0f; var wing = 0f; var eye = 1f; var beak = 0f
    var breath = 0f; var squash = 0f; var lift = 0f; var foot = 0f; var tail = 0f; var smile = false
}

private fun blink(t: Float, period: Float = 3.4f) = keys((t % period) / period, 0f to 1f, .91f to 1f, .95f to .1f, 1f to 1f)

private fun pose(scene: Scene, t: Float): Pose = Pose().apply {
    breath = wave(t, 3.2f); tail = -1.5f + 4f * wave(t, 4.5f)
    val pi = PI.toFloat()
    when (scene) {
        Scene.Day -> {
            val c = (t % 9f) / 9f
            head = keys(c, 0f to 0f, .22f to 0f, .30f to 8f, .46f to 8f, .56f to -5f, .74f to -5f, .84f to 0f, 1f to 0f)
            crest = keys(c, 0f to 0f, .20f to 0f, .29f to -16f, .34f to -11f, .44f to -11f, .58f to 5f, .72f to 5f, 1f to 0f)
            wing = keys(c, 0f to 0f, .76f to 0f, .79f to 5f, .815f to 1f, .84f to 5f, .87f to 1f, .90f to 0f, 1f to 0f)
            eye = blink(t)
        }
        Scene.Night -> {
            val c = (t % 11f) / 11f
            breath = wave(t, 4.2f)
            head = keys(c, 0f to 16f, .5f to 17f, .57f to 4f, .72f to 5f, .82f to 17f, 1f to 16f) + breath * 1.5f
            dy = keys(c, 0f to 5f, .5f to 5f, .58f to 0f, .72f to 0f, .83f to 5f, 1f to 5f) + breath
            // half wakes, peeks with one eye, dozes off again
            eye = keys(c, 0f to 0f, .55f to 0f, .6f to .55f, .64f to .55f, .67f to .1f, .7f to .7f, .76f to 0f, 1f to 0f)
            crest = keys(c, 0f to 28f, .53f to 28f, .6f to 6f, .72f to 8f, .85f to 28f, 1f to 28f)
        }
        Scene.Morning -> {
            val c = (t % 10f) / 10f
            eye = keys(c, 0f to .1f, .08f to .45f, .13f to .15f, .18f to 0f, .34f to 0f, .4f to 1f, .66f to 1f, .7f to .1f, .8f to 0f, .88f to 1f, 1f to .1f)
            beak = keys(c, 0f to 0f, .14f to 0f, .22f to 30f, .3f to 30f, .36f to 0f, 1f to 0f)
            head = keys(c, 0f to 8f, .16f to 4f, .24f to -16f, .31f to -16f, .4f to 0f, .5f to 0f, .58f to 34f, .68f to 34f, .76f to -4f, 1f to 8f)
            dx = keys(c, 0f to 0f, .5f to 0f, .58f to 9f, .68f to 9f, .77f to 0f, 1f to 0f)
            dy = keys(c, 0f to 3f, .18f to 2f, .25f to -4f, .33f to -3f, .4f to 0f, .5f to 0f, .58f to 22f, .68f to 23f, .77f to 0f, 1f to 3f)
            wing = keys(c, 0f to 0f, .18f to 0f, .26f to 28f, .31f to 26f, .39f to 0f, 1f to 0f)
            crest = keys(c, 0f to 22f, .16f to 18f, .25f to -20f, .32f to -20f, .42f to 0f, .8f to -8f, 1f to 22f)
            if (c > .6f && c < .68f) beak = 6f + 6f * sin(t * 22f)   // sipping
            if (c > .76f && c < .86f) { head += sin(t * 38f) * 6f; wing += abs(sin(t * 30f)) * 8f; smile = true }
        }
        Scene.Nowruz, Scene.NewYear -> {
            val c = (t % 8f) / 8f
            val j = (t % 1.1f) / 1.1f
            if (c < .55f) {
                if (j < .5f) { lift = -7f * sin(j * 2 * pi); wing = abs(sin(j * 4 * pi)) * 22f }
                if (j > .5f && j < .7f) squash = .05f * sin((j - .5f) * 5 * pi)
                head = sin(t * 2 * pi / 2.2f) * 9f; crest = -10f; smile = true
            } else {
                head = keys(c, .55f to 0f, .65f to -20f, .76f to -20f, .86f to 14f, .95f to 14f, 1f to 0f)
                crest = keys(c, .55f to -10f, .66f to -4f, .86f to -18f, 1f to -10f)
                if (c > .62f && c < .76f) beak = max(0f, sin(t * 20f)) * 16f   // chirping
                eye = blink(t)
            }
        }
        Scene.Music -> {
            val beats = t * 1.9f
            val b = beats % 1f
            val hit = exp(-5f * b)
            head = -3f + 13f * hit; dx = sin(beats * pi) * 3.5f; dy = hit * 4f; squash = .04f * hit; breath = hit; smile = true
            if (b < .5f) foot = -4f * sin(b * 2 * pi)
            if ((t % 8.4f) / 8.4f > .7f) {   // breaks into a dance
                head = sin(beats * pi) * 22f; wing = 18f + abs(sin(beats * pi * 2)) * 16f; crest = -18f
                lift = -3f * abs(sin(beats * pi))
            }
        }
    }
}

private val Cream = Color(0xFFF6F3EC)
private val Orange = Color(0xFFE8663A)

private fun DrawScope.bird(scene: Scene, t: Float, hop: Float) {
    val k = size.width / 380f
    val q = pose(scene, t)
    // the crest lags a moment behind the head, like real feathers
    val drag = (pose(scene, max(0f, t - .12f)).head - q.head).coerceIn(-25f, 25f)
    var crest = q.crest + drag * .8f
    if (hop in 0f..0.7f) {
        q.lift -= 12f * abs(sin(hop * PI.toFloat() / .35f)) * (1f - hop / .7f)
        q.wing += abs(sin(hop * 25f)) * 25f; crest = -22f; q.eye = 1f; q.smile = false
    } else if (hop in 0.7f..2.6f && scene == Scene.Night) { q.eye = 1f; q.head = 2f; q.dy = 0f; crest = 0f }
    val line = Stroke(1f, cap = StrokeCap.Round)
    scale(k, k, Offset.Zero) {
        sky(scene, t)
        translate(116f, 106f) { scale(2.8f, 2.8f, Offset.Zero) {
            translate(0f, q.lift * .7f) { rotate(q.tail - q.lift * .8f, Offset(14f, 88f)) {
                drawPath(Bird.tailBack, Color(0xFFE6D9AE)); drawPath(Bird.tail, Color(0xFFF7EBC0))
                drawLine(Color(0xFFD3C28C), Offset(11f, 98f), Offset(0f, 125f), 1f, StrokeCap.Round)
            } }
            drawPath(Bird.branch, Color(0xFF7A7368)); drawPath(Bird.grain, Color(0xFF655F55), style = line)
            drawPath(Bird.twig, Color(0xFF7A7368), style = Stroke(2.5f, cap = StrokeCap.Round))
            rotate(4f * sin(t * 2f), Offset(77f, 93f)) { drawPath(Bird.leaf, Color(0xFF9AD6A6)) }
            translate(0f, q.lift) {
                scale(1f + .02f * q.breath + q.squash * .5f, 1f + .015f * q.breath - q.squash, Offset(30f, 98f)) {
                    drawPath(Bird.body, Color(0xFFFBF6E6)); drawPath(Bird.bibSoft, Color(0xFFF8E08A)); drawPath(Bird.bib, Yellow)
                    rotate(q.wing, Offset(22f, 56f)) {
                        drawPath(Bird.wing, Color(0xFFEFE5C6)); drawPath(Bird.wingTop, Color(0xFFFFFDF5))
                        drawPath(Bird.feathers, Color(0xFFD3C28C), style = line)
                    }
                    // when he leans down to his chai, a thick neck joins the head to the bib
                    if (q.dy > 6f) {
                        // round off the top of the bib, which the head normally hides
                        drawPath(Path().apply { moveTo(15.5f, 43f); quadraticTo(26f, 31f, 48.5f, 43.5f); close() }, Yellow)
                        val a = q.head * PI.toFloat() / 180f
                        drawLine(Yellow, Offset(29f, 56f), Offset(32f + q.dx + 13f * sin(a), 50f + q.dy - 13f * cos(a)), 27f, StrokeCap.Round)
                    }
                    translate(q.dx, q.dy) { rotate(q.head, Offset(32f, 50f)) {
                        rotate(crest * 1.15f, Offset(27f, 22f)) { drawPath(Bird.crest1, Yellow) }
                        rotate(crest * .8f, Offset(33f, 22f)) { drawPath(Bird.crest2, Yellow) }
                        drawCircle(Yellow, 18f, Offset(32f, 37f))
                        drawCircle(Orange, 5.5f * (1f + .08f * q.breath), Offset(38f, 41f))
                        if (q.smile || q.eye < .2f) drawPath(Path().apply {
                            if (q.smile) { moveTo(33f, 34.2f); quadraticTo(36f, 30f, 39f, 34.2f) }
                            else { moveTo(33f, 32.5f); quadraticTo(36f, 35.8f, 39f, 32.5f) }
                        }, Dark, style = Stroke(1.7f, cap = StrokeCap.Round))
                        else {
                            drawOval(Dark, Offset(33.6f, 33f - 2.6f * q.eye), Size(4.8f, 5.2f * q.eye))
                            if (q.eye > .7f) drawCircle(Color.White, .8f, Offset(36.8f, 32f))
                        }
                        if (q.beak > .5f) drawPath(Path().apply { moveTo(46f, 41f); lineTo(56f, 44f); lineTo(52f, 52f); close() },
                            Color(0xFF5A2A22).copy(alpha = (q.beak / 12f).coerceAtMost(1f)))
                        rotate(q.beak, Offset(46f, 42f)) { drawPath(Bird.beakLow, Color(0xFF9C917E)) }
                        drawPath(Bird.beak, Color(0xFFC2B7A4))
                        worn(scene, t, q.head)
                    } }
                }
                drawPath(Bird.toes, Color(0xFFD9A79A), style = Stroke(2.8f, cap = StrokeCap.Round))
                translate(0f, q.foot) { drawPath(Bird.toes2, Color(0xFFD9A79A), style = Stroke(2.8f, cap = StrokeCap.Round)) }
            }
            props(scene, t, q.lift)
        } }
        effects(scene, t)
    }
}

private fun DrawScope.sky(scene: Scene, t: Float) {
    when (scene) {
        Scene.Night -> {
            for (i in 0 until 18) drawCircle(Cream.copy(alpha = .25f + .75f * abs(sin(t * (.6f + i % 5 * .2f) + i))),
                1f + i % 3 * .6f, Offset(20f + i * 97 % 345, 20f + i * 53 % 230))
            val moon = Path().apply { addOval(androidx.compose.ui.geometry.Rect(Offset(72f, 100f), 30f)) }
            val bite = Path().apply { addOval(androidx.compose.ui.geometry.Rect(Offset(88f, 90f), 27f)) }
            drawPath(Path.combine(PathOperation.Difference, moon, bite), Color(0xFFF6E7A8))
        }
        Scene.Morning -> {
            val c = (t % 10f) / 10f
            val sun = Offset(66f, keys(c, 0f to 175f, .45f to 125f, .85f to 120f, 1f to 175f))
            drawCircle(Color(0xFFF6B93B), 30f, sun)
            for (i in 0 until 8) rotate(i * 45f + t * 14f, sun) {
                drawLine(Color(0xFFF6B93B), sun + Offset(0f, -42f), sun + Offset(0f, -54f), 5f, StrokeCap.Round)
            }
        }
        Scene.Nowruz, Scene.NewYear -> for (i in 0 until 18) {
            val f = (t * (.09f + i % 4 * .02f) + i * .173f) % 1f
            val at = Offset(15f + i * 83 % 350 + sin(t * 1.4f + i) * 18f, -10f + f * 540f)
            val colors = if (scene == Scene.Nowruz) listOf(Color(0xFFF28BA8), Color(0xFFFAC4D3), Cream)
                else listOf(Color(0xFFF28BA8), Color(0xFF9AD6A6), Color(0xFF7FC4E8), Yellow)
            rotate(t * 60f + i * 40f, at) {
                val h = 8f * (.4f + .6f * abs(cos(t * 2f + i)))
                if (scene == Scene.Nowruz) drawOval(colors[i % colors.size], at + Offset(-7f, -h / 2), Size(14f, h))
                else drawRect(colors[i % colors.size], at + Offset(-6f, -h / 2), Size(12f, h))
            }
        }
        Scene.Music -> for (i in 0 until 3) {
            val f = (t * 1.9f / 3f + i / 3f) % 1f
            drawCircle(Orange.copy(alpha = (1f - f) * .35f), 60f + f * 150f, Offset(206f, 220f), style = Stroke(2f))
        }
        Scene.Day -> {}
    }
}

/** Night cap, party hat or headphones; drawn with the head so they move with it. */
private fun DrawScope.worn(scene: Scene, t: Float, head: Float) {
    when (scene) {
        Scene.Night -> {
            val blue = Color(0xFF5B7FD1)
            rotate(sin(t * 1.5f) * 5f - head * .5f, Offset(26f, 16f)) {
                drawPath(Path().apply { moveTo(26f, 16f); quadraticTo(10f, 11f, 8f, 30f) }, blue, style = Stroke(7f, cap = StrokeCap.Round))
                drawCircle(Cream, 5f, Offset(8f, 32f))
            }
            drawPath(Path().apply { moveTo(19f, 25f); quadraticTo(30f, 5f, 47f, 25f); quadraticTo(33f, 20f, 19f, 25f); close() }, blue)
        }
        Scene.NewYear -> {
            drawPath(Path().apply { moveTo(20f, 24f); lineTo(27f, -1f); lineTo(42f, 22f); close() }, Color(0xFF5B7FD1))
            drawLine(Color(0xFFF28BA8), Offset(23f, 13f), Offset(35f, 11.5f), 2.4f, StrokeCap.Round)
            drawCircle(Cream, 3.4f, Offset(27f, -.5f))
        }
        Scene.Music -> {
            drawPath(Path().apply { moveTo(22f, 36f); cubicTo(20f, 12f, 42f, 12f, 44f, 24f) }, Cream, style = Stroke(2.6f, cap = StrokeCap.Round))
            drawRoundRect(Orange, Offset(17f, 31f), Size(10f, 14f), CornerRadius(5f))
            drawRoundRect(Cream, Offset(17f, 31f), Size(10f, 14f), CornerRadius(5f), style = Stroke(1.6f))
        }
        else -> {}
    }
}

/** Things standing on the branch: the chai glass, or the Nowruz sabzeh and goldfish. */
private fun DrawScope.props(scene: Scene, t: Float, lift: Float) {
    if (scene == Scene.Morning) {
        val glass = Path().apply { moveTo(60f, 84f); lineTo(74f, 84f); lineTo(72f, 101f); lineTo(62f, 101f); close() }
        drawPath(glass, Color(0xFFD9822B)); drawPath(glass, Cream, style = Stroke(1.6f, join = StrokeJoin.Round))
        for (i in 0 until 2) {
            val s = sin(t * 3f + i * 2) * 3f; val x = 64f + i * 6f
            drawPath(Path().apply { moveTo(x, 81f); quadraticTo(x + s, 77f, x, 73f); quadraticTo(x - s, 69f, x, 65f) },
                Cream.copy(alpha = .45f + .4f * sin(t * 2f + i * 3)), style = Stroke(1.4f, cap = StrokeCap.Round))
        }
    }
    if (scene == Scene.Nowruz) {
        listOf(64f, 66.5f, 69f, 71.5f, 74f, 76f).forEachIndexed { i, x ->
            val s = sin(t * 2.4f + i * .7f) * 3f - lift * .3f
            drawPath(Path().apply { moveTo(x, 90f); quadraticTo(x, 80f, x + s, 68f + i % 3 * 4) }, Color(0xFF7BC96F), style = Stroke(1.8f, cap = StrokeCap.Round))
        }
        drawPath(Path().apply { moveTo(62f, 90f); lineTo(64f, 101f); lineTo(76f, 101f); lineTo(78f, 90f); close() }, Color(0xFFC7543A))
        drawLine(Color(0xFFE0343F), Offset(63.5f, 90f), Offset(76.5f, 90f), 2.5f)
        val bowl = Offset(-17f, 90f)
        drawCircle(Color(0xBF7FC4E8), 13f, bowl)
        val swim = sin(t * 1.3f) * 5f
        val fish = Offset(-17f + swim, 90f + sin(t * 2.6f) * 2f)
        scale(if (cos(t * 1.3f) > 0) 1f else -1f, 1f, fish) {
            drawPath(Path().apply {
                moveTo(fish.x - 5f, fish.y); quadraticTo(fish.x, fish.y - 5f, fish.x + 5f, fish.y); quadraticTo(fish.x, fish.y + 5f, fish.x - 5f, fish.y)
                lineTo(fish.x - 9f, fish.y + 3f); lineTo(fish.x - 9f, fish.y - 3f); close()
            }, Color(0xFFE8553A))
            drawCircle(Dark, .9f, fish + Offset(2f, -1f))
        }
        for (i in 0 until 2) {
            val f = (t * .5f + i * .5f) % 1f
            drawCircle(Color.White.copy(alpha = 1f - f), 1.3f - i * .4f, Offset(-17f + swim + sin(f * 8f), 88f - f * 10f))
        }
    }
}

/** z's while he sleeps, music notes while he dances. */
private fun DrawScope.effects(scene: Scene, t: Float) {
    if (scene == Scene.Night) for (i in 0 until 3) {
        val f = (t / 3.6f + i / 3f) % 1f
        val s = 12f + i * 4f
        val x = 272f + f * 55f + sin(f * 9f) * 9f; val y = 210f - f * 125f
        drawPath(Path().apply { moveTo(x, y); lineTo(x + s, y); lineTo(x, y + s); lineTo(x + s, y + s) },
            Cream.copy(alpha = sin(f * PI.toFloat())), style = Stroke(3.5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    if (scene == Scene.Music) for (i in 0 until 5) {
        val f = (t / 3f + i / 5f) % 1f
        val side = if (i % 2 == 1) 1 else -1
        val colors = listOf(Yellow, Color(0xFF9AD6A6), Color(0xFF7FC4E8), Color(0xFFF28BA8), Cream)
        note(Offset(196f + side * (95f + f * 55f) + sin(f * 8f + i) * 12f, 300f - f * 220f), colors[i], sin(f * PI.toFloat()), 2.2f + i % 3 * .4f)
    }
}
