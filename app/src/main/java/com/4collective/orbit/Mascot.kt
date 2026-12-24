package com.fourcollective.orbit

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min

enum class Mood { IDLE, PRESS, TAP, HOLD, UP, DOWN, THINK, BORED, ANGRY, SLEEP }

object Gaze {
    var point = Offset.Unspecified
    var lastInput = SystemClock.uptimeMillis()
    private var mood = Mood.IDLE
    private var until = 0L

    fun look(x: Float, y: Float) {
        point = Offset(x, y)
        lastInput = SystemClock.uptimeMillis()
    }

    fun react(next: Mood, millis: Long) {
        mood = next
        until = SystemClock.uptimeMillis() + millis
        lastInput = SystemClock.uptimeMillis()
    }

    fun current(now: Long, loading: Boolean): Mood {
        val idle = now - lastInput
        return when {
            now < until -> mood
            loading -> Mood.THINK
            idle > 60000 -> Mood.SLEEP
            idle > 30000 -> Mood.ANGRY
            idle > 12000 -> Mood.BORED
            else -> Mood.IDLE
        }
    }
}

private class Face {
    var mood = Mood.IDLE
    var center = Offset.Unspecified
    val value = floatArrayOf(0f, 0f, 1f, 1f, 0f, 0f, 0f, 1f, 0f)
    var busy = 0L
    var blink = 1f
    var spin = 0f
}

@Composable
fun Mascot(browser: Browser, modifier: Modifier) {
    val face = remember { Face() }
    var frame by remember { mutableIntStateOf(0) }
    val primary = MaterialTheme.colorScheme.primary
    val accent = MaterialTheme.colorScheme.tertiary

    LaunchedEffect(Unit) {
        var last = SystemClock.uptimeMillis()
        val target = FloatArray(9)
        while (true) {
            val now = SystemClock.uptimeMillis()
            val step = (now - last).coerceIn(1, 64).toFloat()
            last = now
            val loading = browser.tab.progress < 100
            if (loading) face.busy = now + 1600
            val mood = Gaze.current(now, loading || now < face.busy)

            var lookX = 0f
            var lookY = 0f
            val point = Gaze.point
            if (point != Offset.Unspecified && face.center != Offset.Unspecified && now - Gaze.lastInput < 15000) {
                val delta = point - face.center
                val length = delta.getDistance()
                if (length > 1f) {
                    val reach = min(length / 110f, 1f)
                    lookX = delta.x / length * reach
                    lookY = delta.y / length * reach
                }
            }
            var open = 1f
            var round = 1f
            var slant = 0f
            when (mood) {
                Mood.PRESS -> open = 0.45f
                Mood.HOLD -> {
                    open = 1.15f
                    round = 1.6f
                }
                Mood.UP -> {
                    lookY = -1f
                    open = 0.8f
                }
                Mood.DOWN -> {
                    lookY = 1f
                    open = 0.8f
                }
                Mood.THINK -> {
                    lookX = 0.5f
                    lookY = -0.25f
                    open = 0.75f
                }
                Mood.BORED -> {
                    lookX = -0.5f
                    lookY = 0.45f
                    open = 0.42f
                }
                Mood.ANGRY -> {
                    open = 0.6f
                    slant = 24f
                }
                Mood.SLEEP -> {
                    lookY = 0.4f
                    open = 0.08f
                }
                else -> {}
            }
            target[0] = lookX
            target[1] = lookY
            target[2] = open
            target[3] = round
            target[4] = slant
            target[5] = if (mood == Mood.TAP) 1f else 0f
            target[6] = if (mood == Mood.ANGRY) 1f else 0f
            target[7] = when (mood) {
                Mood.PRESS -> 0.9f
                Mood.HOLD -> 1.08f
                else -> 1f
            }
            target[8] = if (mood == Mood.THINK) 1f else 0f

            var moving = false
            for (i in 0..8) {
                val gap = target[i] - face.value[i]
                if (abs(gap) > 0.002f) {
                    val speed = if (i < 2) 40f else 110f
                    face.value[i] += gap * (1f - exp(-step / speed))
                    moving = true
                }
            }
            val blink = if (mood != Mood.SLEEP && now % 3600 < 150) 0.1f else 1f
            val changed = blink != face.blink || mood != face.mood
            face.blink += (blink - face.blink) * (1f - exp(-step / 30f))
            face.mood = mood
            if (loading || mood == Mood.THINK) face.spin = (face.spin + step * 0.36f) % 360f

            val awake = now - Gaze.lastInput < 5000
            if (moving || changed || mood == Mood.THINK || mood == Mood.SLEEP || abs(blink - face.blink) > 0.01f) frame++
            if (awake || moving || mood == Mood.THINK) withFrameNanos {} else delay(32)
        }
    }

    Canvas(modifier.onGloballyPositioned { face.center = it.boundsInRoot().center }) {
        frame
        val v = face.value
        val r = size.minDimension * 0.4f * v[7]
        val c = center
        val dark = lerp(primary, Color.Black, 0.28f)
        val light = lerp(accent, Color.White, 0.45f)
        drawCircle(Brush.radialGradient(0.6f to primary.copy(alpha = 0.6f), 1f to Color.Transparent, center = c, radius = r * 1.25f), r * 1.25f, c)
        drawCircle(dark, r, c)
        drawCircle(Brush.radialGradient(0.55f to Color.Transparent, 1f to light, center = c - Offset(r * 0.24f, r * 0.3f), radius = r * 1.42f), r, c)
        drawCircle(Color.White.copy(alpha = 0.35f), r, c, style = Stroke(r * 0.03f))

        val lookX = v[0]
        val lookY = v[1]
        val happy = v[5].coerceIn(0f, 1f)
        val eyes = c + Offset(lookX * r * 0.46f, lookY * r * 0.4f + r * (-0.08f + 0.2f * v[8]))
        for (side in listOf(-1f, 1f)) {
            val depth = 1f + side * lookX * 0.14f
            val width = r * 0.17f * v[3] * depth
            val height = maxOf(width * 0.3f, r * 0.42f * v[2] * face.blink * depth * (1f - 0.6f * happy))
            val eye = eyes + Offset(side * r * 0.23f, 0f)
            if (happy < 0.99f) {
                rotate(-side * v[4], eye) {
                    drawRoundRect(Color.White.copy(alpha = 1f - happy), eye - Offset(width / 2, height / 2), Size(width, height), CornerRadius(minOf(width, height) / 2))
                }
            }
            if (happy > 0.01f) {
                val span = r * 0.27f
                drawArc(Color.White.copy(alpha = happy), 200f, 140f, false, eye - Offset(span / 2, span / 4), Size(span, span), style = Stroke(r * 0.11f, cap = StrokeCap.Round))
            }
            if (v[6] > 0.01f) {
                drawLine(Color.White.copy(alpha = v[6].coerceIn(0f, 1f)), eye + Offset(side * r * 0.14f, -r * 0.36f), eye + Offset(-side * r * 0.1f, -r * 0.22f), r * 0.07f, StrokeCap.Round)
            }
        }

        val think = v[8].coerceIn(0f, 1f)
        if (think > 0.01f) {
            val spot = c - Offset(0f, r * 0.55f)
            val ring = r * 0.17f
            drawCircle(Color.White.copy(alpha = 0.25f * think), ring, spot, style = Stroke(r * 0.07f))
            drawArc(Color.White.copy(alpha = think), face.spin, 110f, false, spot - Offset(ring, ring), Size(ring * 2, ring * 2), style = Stroke(r * 0.07f, cap = StrokeCap.Round))
        }
        if (face.mood == Mood.SLEEP) {
            val time = SystemClock.uptimeMillis() % 2400 / 2400f
            val tip = c + Offset(r * (0.45f + 0.3f * time), -r * (0.45f + 0.55f * time))
            val s = r * (0.1f + 0.1f * time)
            val ink = Color.White.copy(alpha = 1f - time)
            drawLine(ink, tip, tip + Offset(s, 0f), r * 0.04f, StrokeCap.Round)
            drawLine(ink, tip + Offset(s, 0f), tip + Offset(0f, s), r * 0.04f, StrokeCap.Round)
            drawLine(ink, tip + Offset(0f, s), tip + Offset(s, s), r * 0.04f, StrokeCap.Round)
        }
    }
}
