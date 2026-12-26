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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

enum class Mood { IDLE, PRESS, TAP, HOLD, UP, DOWN, THINK, LISTEN, DONE, ERROR, MUSIC, BORED, ANGRY, SLEEP }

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
        if (next != Mood.DONE && next != Mood.ERROR) lastInput = SystemClock.uptimeMillis()
    }

    fun current(now: Long, loading: Boolean, music: Boolean): Mood {
        val idle = now - lastInput
        return when {
            now < until -> mood
            loading -> Mood.THINK
            music -> Mood.MUSIC
            idle > 60000 -> Mood.SLEEP
            idle > 35000 -> Mood.ANGRY
            idle > 20000 -> Mood.BORED
            else -> Mood.IDLE
        }
    }
}

private const val LOOK_X = 0
private const val LOOK_Y = 1
private const val OPEN = 2
private const val ROUND = 3
private const val SLANT = 4
private const val HAPPY = 5
private const val ANGER = 6
private const val SCALE = 7
private const val THINKING = 8
private const val SMILE = 9
private const val MOUTH = 10
private const val MUSIC = 11
private const val ERROR = 12
private const val WINK = 13
private const val SHUT = 14
private const val HEADSET = 15

private class Face {
    var mood = Mood.IDLE
    var center = Offset.Unspecified
    val value = FloatArray(16).also {
        it[OPEN] = 1f
        it[ROUND] = 1f
        it[SCALE] = 1f
        it[SMILE] = 0.4f
    }
    var blink = 1f
    var spin = 0f
    var bob = 0f
    var tilt = 0f
    var busy = 0L
    var act = 0
    var actUntil = 0L
    var nextAct = 0L
}

private fun style(text: String): Int {
    val value = text.lowercase()
    return when {
        Regex("rock|metal|punk").containsMatchIn(value) -> 1
        Regex("\\bdj\\b|remix|edm|techno|phonk").containsMatchIn(value) -> 2
        Regex("lofi|lo-fi|chill|acoustic|akustik|sleep|piano|relax").containsMatchIn(value) -> 3
        Regex("dangdut|koplo|campursari|ambyar").containsMatchIn(value) -> 4
        else -> 0
    }
}

@Composable
fun Mascot(browser: Browser, modifier: Modifier) {
    val face = remember { Face() }
    var frame by remember { mutableIntStateOf(0) }
    val primary = MaterialTheme.colorScheme.primary
    val accent = MaterialTheme.colorScheme.tertiary
    val audio = androidx.compose.ui.platform.LocalContext.current.getSystemService(android.media.AudioManager::class.java)

    LaunchedEffect(Unit) {
        var last = SystemClock.uptimeMillis()
        val target = FloatArray(16)
        var plugged = false
        var checked = 0L
        while (true) {
            val now = SystemClock.uptimeMillis()
            if (now - checked > 1000) {
                checked = now
                plugged = audio.getDevices(android.media.AudioManager.GET_DEVICES_OUTPUTS).any { it.type in listOf(3, 4, 8, 22, 26) }
            }
            val step = (now - last).coerceIn(1, 64).toFloat()
            last = now
            val loading = browser.tab.progress < 100
            if (loading) face.busy = now + 900
            val music = Player.playing
            val mood = Gaze.current(now, loading || now < face.busy, music)
            val tracking = now - Gaze.lastInput < 3500

            if (mood == Mood.IDLE && !tracking && now > face.nextAct) {
                face.act = Random.nextInt(1, 6)
                face.actUntil = now + 1600
                face.nextAct = now + Random.nextLong(3200, 6500)
            }
            val act = if (mood == Mood.IDLE && !tracking && now < face.actUntil) face.act else 0

            target.fill(0f)
            target[OPEN] = 1f
            target[ROUND] = 1f
            target[SCALE] = 1f
            target[SMILE] = 0.4f
            var bob = sin(now / 620.0).toFloat() * 0.025f
            var tilt = 0f
            val point = Gaze.point
            if (tracking && point != Offset.Unspecified && face.center != Offset.Unspecified) {
                val delta = point - face.center
                val length = delta.getDistance()
                if (length > 1f) {
                    val reach = min(length / 110f, 1f)
                    target[LOOK_X] = delta.x / length * reach
                    target[LOOK_Y] = delta.y / length * reach
                }
            }
            when (act) {
                1 -> {
                    target[LOOK_X] = sin((face.actUntil - now) / 260.0).toFloat() * 0.9f
                    target[LOOK_Y] = -0.15f
                }
                2 -> {
                    target[WINK] = 1f
                    target[SMILE] = 1f
                    tilt = 8f
                }
                3 -> {
                    bob = -abs(sin((face.actUntil - now) / 130.0)).toFloat() * 0.12f
                    target[HAPPY] = 1f
                    target[SMILE] = 1f
                    target[MOUTH] = 0.6f
                }
                4 -> {
                    tilt = sin((face.actUntil - now) / 250.0).toFloat() * 14f
                    target[LOOK_Y] = -0.6f
                    target[ROUND] = 1.2f
                }
                5 -> {
                    target[OPEN] = 0.12f
                    target[MOUTH] = 1f
                    target[SCALE] = 1.05f
                }
            }
            when (mood) {
                Mood.PRESS -> {
                    target[OPEN] = 0.45f
                    target[SCALE] = 0.9f
                }
                Mood.TAP -> {
                    target[HAPPY] = 1f
                    target[SMILE] = 1f
                    target[MOUTH] = 0.5f
                }
                Mood.HOLD -> {
                    target[OPEN] = 1.15f
                    target[ROUND] = 1.6f
                    target[SCALE] = 1.07f
                    target[MOUTH] = 0.7f
                    target[SMILE] = 0f
                }
                Mood.UP, Mood.DOWN -> {
                    target[LOOK_X] = 0f
                    target[LOOK_Y] = if (mood == Mood.UP) -1f else 1f
                    target[OPEN] = 0.8f
                }
                Mood.THINK -> {
                    target[LOOK_X] = 0.55f
                    target[LOOK_Y] = -0.3f
                    target[OPEN] = 0.75f
                    target[THINKING] = 1f
                    target[SMILE] = 0f
                }
                Mood.LISTEN -> {
                    target[OPEN] = 1.2f
                    target[SMILE] = 0.6f
                    tilt = -7f
                }
                Mood.DONE -> {
                    target[SHUT] = 1f
                    target[SMILE] = 1f
                }
                Mood.ERROR -> {
                    target[ERROR] = 1f
                    target[SMILE] = -0.6f
                    tilt = sin(now / 140.0).toFloat() * 7f
                }
                Mood.MUSIC -> {
                    val kind = style("${Player.title} ${Player.artist}")
                    val tempo = when (kind) {
                        1 -> 140
                        2 -> 128
                        3 -> 70
                        4 -> 112
                        else -> 96
                    }
                    val beat = now % (120000L / tempo) / (60000f / tempo) * Math.PI.toFloat()
                    target[MUSIC] = 1f
                    target[SMILE] = 1f
                    target[HEADSET] = if (plugged) 1f else 0f
                    if (!tracking) {
                        target[LOOK_X] = sin(beat / 2) * 0.3f
                        target[LOOK_Y] = 0f
                    }
                    when (kind) {
                        1 -> {
                            bob = abs(sin(beat)) * 0.14f
                            target[SLANT] = 16f
                            target[OPEN] = 0.55f
                            target[MOUTH] = abs(sin(beat))
                        }
                        2 -> {
                            bob = -abs(sin(beat)) * 0.13f
                            target[HAPPY] = 1f
                            target[MOUTH] = abs(sin(beat)) * 0.8f
                        }
                        3 -> {
                            tilt = sin(beat) * 9f
                            target[SHUT] = 1f
                        }
                        4 -> {
                            tilt = sin(beat) * 17f
                            bob = -abs(cos(beat)) * 0.07f
                            target[HAPPY] = 1f
                            target[MOUTH] = 0.5f
                        }
                        else -> {
                            tilt = sin(beat) * 8f
                            bob = -abs(sin(beat)) * 0.06f
                            target[HAPPY] = 1f
                        }
                    }
                }
                Mood.BORED -> {
                    target[LOOK_X] = -0.55f
                    target[LOOK_Y] = 0.45f
                    target[OPEN] = 0.4f
                    target[SMILE] = 0f
                    tilt = -6f
                }
                Mood.ANGRY -> {
                    target[OPEN] = 0.55f
                    target[SLANT] = 24f
                    target[ANGER] = 1f
                    target[SMILE] = -1f
                }
                Mood.SLEEP -> {
                    target[LOOK_Y] = 0.4f
                    target[SHUT] = 1f
                    target[SMILE] = 0f
                    target[MOUTH] = 0.2f + abs(sin(now / 900.0)).toFloat() * 0.3f
                    bob = sin(now / 900.0).toFloat() * 0.04f
                }
                Mood.IDLE -> {}
            }

            var moving = false
            for (i in target.indices) {
                val gap = target[i] - face.value[i]
                if (abs(gap) > 0.002f) {
                    face.value[i] += gap * (1f - exp(-step / if (i <= LOOK_Y) 45f else 100f))
                    moving = true
                }
            }
            val ease = 1f - exp(-step / 60f)
            face.bob += (bob - face.bob) * ease
            face.tilt += (tilt - face.tilt) * ease
            val blink = if (now % 3600 < 140) 0.1f else 1f
            face.blink += (blink - face.blink) * (1f - exp(-step / 30f))
            face.mood = mood
            if (mood == Mood.THINK) face.spin = (face.spin + step * 0.36f) % 360f
            frame++

            when {
                mood == Mood.SLEEP -> delay(100)
                tracking || moving || music || act != 0 || mood == Mood.THINK -> withFrameNanos {}
                else -> delay(40)
            }
        }
    }

    Canvas(modifier.onGloballyPositioned { face.center = it.boundsInRoot().center }) {
        frame
        val v = face.value
        val r = size.minDimension * 0.39f * v[SCALE]
        val c = center
        drawCircle(Brush.radialGradient(0.6f to primary.copy(alpha = 0.55f), 1f to Color.Transparent, center = c, radius = r * 1.28f), r * 1.28f, c)
        translate(top = face.bob * r) {
            rotate(face.tilt, c) {
                val gear = (v[MUSIC] * v[HEADSET]).coerceIn(0f, 1f)
                if (gear > 0.01f) drawCups(c, r, accent, gear, v[LOOK_X], false)
                drawCircle(lerp(primary, Color.Black, 0.28f), r, c)
                drawCircle(Brush.radialGradient(0.52f to Color.Transparent, 1f to lerp(accent, Color.White, 0.45f), center = c - Offset(r * (0.24f - v[LOOK_X] * 0.2f), r * (0.3f - v[LOOK_Y] * 0.16f)), radius = r * 1.42f), r, c)
                drawCircle(Color.White.copy(alpha = 0.35f), r, c, style = Stroke(r * 0.03f))
                drawFace(face, c, r)
                if (gear > 0.01f) drawCups(c, r, accent, gear, v[LOOK_X], true)
            }
        }
        extras(face, c, r)
    }
}

private fun DrawScope.drawFace(face: Face, c: Offset, r: Float) {
    val v = face.value
    val lookX = v[LOOK_X]
    val happy = v[HAPPY].coerceIn(0f, 1f)
    val shut = v[SHUT].coerceIn(0f, 1f)
    val error = v[ERROR].coerceIn(0f, 1f)
    val base = c + Offset(lookX * r * 0.42f, v[LOOK_Y] * r * 0.34f + r * (-0.12f + 0.2f * v[THINKING]))
    for (side in listOf(-1f, 1f)) {
        val eye = base + Offset(side * r * 0.24f, 0f)
        val turn = lookX.coerceIn(-1f, 1f)
        val lean = v[LOOK_Y].coerceIn(-1f, 1f)
        val depth = 1f - side * turn * 0.16f
        val width = r * 0.17f * v[ROUND] * depth
        val wink = if (side > 0) v[WINK].coerceIn(0f, 1f) else 0f
        val height = r * 0.4f * v[OPEN] * face.blink * (1f - 0.9f * wink)
        val open = (1f - happy) * (1f - shut) * (1f - error)
        if (open > 0.01f) {
            val half = maxOf(0f, height - width) / 2
            val bend = turn * height * 0.34f
            val path = Path().apply {
                moveTo(eye.x - bend * 0.4f, eye.y - half - 0.1f)
                quadraticTo(eye.x + bend, eye.y - lean * width * 0.5f, eye.x - bend * 0.4f, eye.y + half + 0.1f)
            }
            rotate(-side * v[SLANT] - turn * lean * 16f, eye) {
                drawPath(path, Color.White.copy(alpha = open), style = Stroke(width, cap = StrokeCap.Round))
            }
        }
        if (happy > 0.01f && error < 0.5f) {
            val span = r * 0.26f * depth
            drawArc(Color.White.copy(alpha = happy), 200f, 140f, false, eye - Offset(span / 2, span / 4), Size(span, span), style = Stroke(r * 0.1f, cap = StrokeCap.Round))
        }
        if (shut > 0.01f && happy < 0.5f) {
            drawLine(Color.White.copy(alpha = shut), eye - Offset(r * 0.11f * depth, 0f), eye + Offset(r * 0.11f * depth, 0f), r * 0.075f, StrokeCap.Round)
        }
        if (error > 0.01f) {
            var radius = r * 0.14f
            var angle = 0f
            repeat(3) {
                drawArc(Color.White.copy(alpha = error), angle, 250f, false, eye - Offset(radius, radius), Size(radius * 2, radius * 2), style = Stroke(r * 0.045f, cap = StrokeCap.Round))
                radius *= 0.68f
                angle += 220f
            }
        }
        if (v[ANGER] > 0.01f) {
            drawLine(Color.White.copy(alpha = v[ANGER].coerceIn(0f, 1f)), eye + Offset(side * r * 0.16f, -r * 0.34f), eye + Offset(-side * r * 0.1f, -r * 0.19f), r * 0.07f, StrokeCap.Round)
        }
    }

    val mouth = c + Offset(lookX * r * 0.34f, v[LOOK_Y] * r * 0.26f + r * 0.27f)
    val open = v[MOUTH].coerceIn(0f, 1f)
    val smile = v[SMILE].coerceIn(-1f, 1f)
    val wide = r * 0.15f
    if (open > 0.12f) {
        val tall = r * 0.17f * open
        drawRoundRect(Color.White, mouth - Offset(wide * 0.75f, tall / 2), Size(wide * 1.5f, tall), CornerRadius(tall / 2))
    } else {
        val path = Path().apply {
            moveTo(mouth.x - wide, mouth.y)
            quadraticTo(mouth.x, mouth.y + wide * smile, mouth.x + wide, mouth.y)
        }
        drawPath(path, Color.White.copy(alpha = 0.9f), style = Stroke(r * 0.1f, cap = StrokeCap.Round))
    }
}

private fun DrawScope.drawCups(c: Offset, r: Float, accent: Color, alpha: Float, look: Float, front: Boolean) {
    val dark = Color(0xFF1B1D2A).copy(alpha = alpha)
    if (front) {
        val wide = r * 1.04f
        drawArc(dark, 185f, 170f, false, c + Offset(-wide - look * r * 0.1f, -wide), Size(wide * 2, wide * 2), style = Stroke(r * 0.13f, cap = StrokeCap.Round))
    }
    for (side in listOf(-1f, 1f)) {
        val away = side * look > 0.12f
        if (away == front) continue
        val scale = 1f - side * look * 0.35f
        val cup = c + Offset(r * (side * 0.98f - look * 0.34f), r * 0.02f)
        val half = Offset(r * 0.16f * scale, r * 0.29f * scale)
        drawRoundRect(dark, cup - half, Size(half.x * 2, half.y * 2), CornerRadius(half.x))
        drawRoundRect(accent.copy(alpha = alpha), cup - Offset(half.x * 0.45f, half.y * 0.6f), Size(half.x * 0.9f, half.y * 1.2f), CornerRadius(half.x * 0.45f))
    }
}

private fun DrawScope.extras(face: Face, c: Offset, r: Float) {
    val v = face.value
    val think = v[THINKING].coerceIn(0f, 1f)
    if (think > 0.01f) {
        val spot = c - Offset(0f, r * 0.6f)
        val ring = r * 0.17f
        drawCircle(Color.White.copy(alpha = 0.25f * think), ring, spot, style = Stroke(r * 0.07f))
        drawArc(Color.White.copy(alpha = think), face.spin, 110f, false, spot - Offset(ring, ring), Size(ring * 2, ring * 2), style = Stroke(r * 0.07f, cap = StrokeCap.Round))
    }
    val anger = v[ANGER].coerceIn(0f, 1f)
    if (anger > 0.01f) {
        val spot = c + Offset(r * 0.62f, -r * 0.62f)
        val s = r * 0.17f
        val ink = Color(0xFFFF6B6B).copy(alpha = anger)
        for (corner in 0..3) rotate(corner * 90f, spot) {
            drawArc(ink, 0f, 90f, false, spot + Offset(-s * 1.35f, -s * 1.35f), Size(s, s), style = Stroke(r * 0.065f, cap = StrokeCap.Round))
        }
    }
    val time = SystemClock.uptimeMillis() % 2400 / 2400f
    val tip = c + Offset(r * (0.6f + 0.25f * time), -r * (0.4f + 0.6f * time))
    val s = r * (0.1f + 0.08f * time)
    if (face.mood == Mood.SLEEP) {
        val ink = Color.White.copy(alpha = 1f - time)
        drawLine(ink, tip, tip + Offset(s, 0f), r * 0.04f, StrokeCap.Round)
        drawLine(ink, tip + Offset(s, 0f), tip + Offset(0f, s), r * 0.04f, StrokeCap.Round)
        drawLine(ink, tip + Offset(0f, s), tip + Offset(s, s), r * 0.04f, StrokeCap.Round)
    }
    if (face.mood == Mood.MUSIC) {
        val ink = Color.White.copy(alpha = 1f - time)
        drawCircle(ink, s * 0.5f, tip + Offset(0f, s * 1.6f))
        drawLine(ink, tip + Offset(s * 0.45f, s * 1.6f), tip + Offset(s * 0.45f, 0f), r * 0.05f, StrokeCap.Round)
        drawLine(ink, tip + Offset(s * 0.45f, 0f), tip + Offset(s * 1.2f, s * 0.45f), r * 0.05f, StrokeCap.Round)
    }
}
