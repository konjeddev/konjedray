package com.konjed.ray.ui.components

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.konjed.ray.ui.theme.LocalPalette
import java.time.LocalDateTime
import java.time.Month
import kotlin.math.*
import kotlin.random.Random

const val SNOW_AUTO = 0
const val SNOW_ALWAYS = 1
const val SNOW_OFF = 2

/** Auto = December, January and February. */
fun snowing(mode: Int, now: LocalDateTime): Boolean = mode == SNOW_ALWAYS ||
    mode == SNOW_AUTO && (now.month == Month.DECEMBER || now.month == Month.JANUARY || now.month == Month.FEBRUARY)

/** Past this tilt the piled snow slides off. */
private const val SLIDE_DEGREES = 22f
/** About this long until a pile is as deep as it gets. */
private const val FULL_SECONDS = 240f

/** The cards snow can settle on, and how much lies on each. Heights are kept while the app is running. */
object SnowPiles {
    class Pile(val maxDp: Float, val inList: Boolean) {
        var rect = Rect.Zero
        var shown = false
        var heights = FloatArray(0)
    }
    val all = LinkedHashMap<String, Pile>()
    /** The visible part of the server list: rows scrolled outside it get no pile. */
    var list = Rect.Zero
    fun clear() = all.values.forEach { it.heights.fill(0f) }
}

/** Lets snow settle on top of this card. */
fun Modifier.snowSurface(key: String, maxDp: Float, inList: Boolean = false): Modifier = composed {
    val pile = remember(key) { SnowPiles.all.getOrPut(key) { SnowPiles.Pile(maxDp, inList) } }
    DisposableEffect(key) { pile.shown = true; onDispose { pile.shown = false } }
    onGloballyPositioned { c ->
        pile.shown = true
        pile.rect = Rect(c.positionInRoot(), Size(c.size.width.toFloat(), c.size.height.toFloat()))
    }
}

/** Marks the scrolling area of the server list. */
fun Modifier.snowList(): Modifier = onGloballyPositioned { c ->
    SnowPiles.list = Rect(c.positionInRoot(), Size(c.size.width.toFloat(), c.size.height.toFloat()))
}

/**
 * How far the phone is tipped sideways, in degrees (positive = right side down), from the accelerometer.
 * @param ax @param ay the reading along the screen's right and up directions
 */
fun tiltDegrees(ax: Float, ay: Float): Float =
    if (hypot(ax, ay) < 3f) 0f // lying flat: there is no sideways
    else Math.toDegrees(atan2(-ax, ay).toDouble()).toFloat().coerceIn(-45f, 45f)

@Composable
private fun rememberTilt(): State<Float> {
    val context = LocalContext.current
    val view = LocalView.current
    val owner = LocalLifecycleOwner.current
    val tilt = remember { mutableFloatStateOf(0f) }
    DisposableEffect(owner) {
        val sensors = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = sensors?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val listener = object : SensorEventListener {
            var x = 0f
            var y = 9.8f
            override fun onSensorChanged(e: SensorEvent) {
                val (sx, sy) = when (view.display?.rotation) {
                    Surface.ROTATION_90 -> -e.values[1] to e.values[0]
                    Surface.ROTATION_180 -> -e.values[0] to -e.values[1]
                    Surface.ROTATION_270 -> e.values[1] to -e.values[0]
                    else -> e.values[0] to e.values[1]
                }
                // smooth out hand shake
                x += (sx - x) * 0.15f; y += (sy - y) * 0.15f
                tilt.floatValue = tiltDegrees(x, y)
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        fun on() { if (sensor != null) sensors.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME) }
        fun off() { sensors?.unregisterListener(listener) }
        val watch = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) on() else if (event == Lifecycle.Event.ON_PAUSE) off()
        }
        owner.lifecycle.addObserver(watch)
        onDispose { owner.lifecycle.removeObserver(watch); off() }
    }
    return tilt
}

/** x and y in dp; [z] is how near the flake is (bigger and faster). */
private class Flake(var x: Float, var y: Float, val z: Float, val phase: Float) {
    val r = 0.8f + z * z * 3.2f
    val v = 16f + z * 44f
}

/** Snow falling over whatever is underneath. It takes no touches. */
@Composable
fun SnowOverlay(modifier: Modifier = Modifier, /** screenshots only */ previewSeconds: Float? = null) {
    val p = LocalPalette.current
    val tilt = rememberTilt()
    var time by remember { mutableFloatStateOf(previewSeconds ?: 0f) }
    LaunchedEffect(previewSeconds) {
        if (previewSeconds != null) return@LaunchedEffect
        val start = withInfiniteAnimationFrameNanos { it }
        while (true) withInfiniteAnimationFrameNanos { time = (it - start) / 1_000_000_000f }
    }
    val rnd = remember { Random(7) }
    val flakes = remember { ArrayList<Flake>() }
    // plain holders, not Compose state: writing them while drawing must not ask for another frame
    val last = remember { floatArrayOf(0f) }
    val previewed = remember { booleanArrayOf(false) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val color = if (p.dark) Color.White else Color(0xFF87A5C8)
    Canvas(modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }) {
        val now = time
        val dt = if (previewSeconds != null) 0f else (now - last[0]).coerceIn(0f, 0.05f)
        last[0] = now
        val d = density
        val w = size.width / d
        val h = size.height / d
        fun flake(y: Float) = Flake(rnd.nextFloat() * (w + 200f) - 100f, y, rnd.nextFloat(), rnd.nextFloat() * 7f)
        while (flakes.size < 120) flakes += flake(rnd.nextFloat() * h)
        val angle = tilt.value
        val rad = angle * PI.toFloat() / 180f
        val side = sin(rad) * 2.2f

        // while previewing, grow the piles in one go
        if (previewSeconds != null && !previewed[0]) {
            previewed[0] = true
            SnowPiles.all.values.forEach { grow(it, previewSeconds, rnd, d) }
        }
        SnowPiles.all.values.forEach { pile ->
            if (!pile.shown || pile.rect.width <= 0f) return@forEach
            if (abs(angle) > SLIDE_DEGREES) slide(pile, (abs(angle) - SLIDE_DEGREES) / 23f * dt * 8f, angle > 0, flakes, origin, d, rnd)
            else grow(pile, dt, rnd, d)
        }
        SnowPiles.all.values.forEach { pile ->
            val top = pile.rect.top
            if (!pile.shown || pile.heights.isEmpty() || pile.inList && (top < SnowPiles.list.top - 1f || top > SnowPiles.list.bottom)) return@forEach
            drawPile(pile, origin, if (p.dark) Color(0xFFF6F3EC) else Color.White, if (p.dark) null else color.copy(alpha = 0.75f))
        }

        var i = flakes.size - 1
        while (i >= 0) {
            val f = flakes[i]
            f.y += f.v * dt * cos(rad * 0.6f)
            f.x += (f.v * side + sin(now * 1.1f + f.phase) * 12f) * f.z * dt
            if (f.y > h + 8f) {
                if (flakes.size > 120) flakes.removeAt(i) else flakes[i] = flake(-8f)
            } else {
                if (f.x < -100f) f.x += w + 200f
                if (f.x > w + 100f) f.x -= w + 200f
                drawCircle(color.copy(alpha = 0.35f + f.z * 0.55f), f.r * d, Offset(f.x * d, f.y * d))
            }
            i--
        }
    }
}

private const val COLUMN_DP = 5f

/** Drops little heaps at random places, so a pile rises slowly and unevenly. */
private fun DrawScope.grow(pile: SnowPiles.Pile, seconds: Float, rnd: Random, d: Float) {
    val columns = ceil(pile.rect.width / d / COLUMN_DP).toInt().coerceAtLeast(1)
    if (pile.heights.size != columns) pile.heights = FloatArray(columns)
    val heap = 1.2f // dp at the middle; with its slopes a heap adds 4 times this in total
    var drops = seconds * pile.maxDp * columns / (FULL_SECONDS * heap * 4f)
    while (drops > 0f) {
        if (drops >= 1f || rnd.nextFloat() < drops) {
            val at = rnd.nextInt(columns)
            for (o in -3..3) {
                val j = at + o
                if (j in 0 until columns) pile.heights[j] = min(pile.maxDp, pile.heights[j] + heap * (1f - abs(o) / 4f))
            }
        }
        drops -= 1f
    }
}

private fun slide(pile: SnowPiles.Pile, amount: Float, right: Boolean, flakes: ArrayList<Flake>, origin: Offset, d: Float, rnd: Random) {
    for (j in pile.heights.indices) {
        if (pile.heights[j] <= 0f) continue
        val lost = min(pile.heights[j], amount * (0.5f + rnd.nextFloat()))
        pile.heights[j] -= lost
        if (rnd.nextFloat() < lost * 0.4f && flakes.size < 260) {
            val edge = if (right) pile.rect.right - rnd.nextFloat() * 20f * d else pile.rect.left + rnd.nextFloat() * 20f * d
            flakes += Flake((edge - origin.x) / d, (pile.rect.top - origin.y) / d, 0.7f, rnd.nextFloat() * 7f)
        }
    }
}

private fun DrawScope.drawPile(pile: SnowPiles.Pile, origin: Offset, fill: Color, edge: Color?) {
    val n = pile.heights.size
    if (n < 5 || pile.heights.all { it < 0.3f }) return
    val left = pile.rect.left - origin.x
    val top = pile.rect.top - origin.y
    val d = density
    val path = Path().apply {
        moveTo(left + 10f * d, top + 1f * d)
        for (i in 2 until n - 2) {
            var s = 0f
            for (o in -2..2) s += pile.heights[i + o]
            lineTo(left + i * COLUMN_DP * d, top - s / 5f * d)
        }
        lineTo(left + pile.rect.width - 10f * d, top + 1f * d)
        close()
    }
    drawPath(path, fill)
    if (edge != null) drawPath(path, edge, style = Stroke(1.dp.toPx()))
}
