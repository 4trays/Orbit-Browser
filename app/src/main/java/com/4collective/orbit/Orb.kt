package com.fourcollective.orbit

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

@Composable
fun Orb(browser: Browser, progress: Int, onTap: () -> Unit, onHold: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val tap by rememberUpdatedState(onTap)
    val hold by rememberUpdatedState(onHold)
    var x by remember { mutableStateOf(browser.prefs.getFloat("x", 0.5f)) }
    var y by remember { mutableStateOf(browser.prefs.getFloat("y", 0.95f)) }
    val spin by rememberInfiniteTransition(label = "orb").animateFloat(
        0f, 360f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "spin"
    )
    val loading = progress < 100

    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
        val size = with(LocalDensity.current) { 68.dp.toPx() }
        val width by rememberUpdatedState(constraints.maxWidth - size)
        val height by rememberUpdatedState(constraints.maxHeight - size)

        fun move(delta: Offset) {
            x = (x + delta.x / width).coerceIn(0f, 1f)
            y = (y + delta.y / height).coerceIn(0f, 1f)
        }

        Box(
            Modifier
                .offset { IntOffset((x * width).roundToInt(), (y * height).roundToInt()) }
                .size(68.dp)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        var total = Offset.Zero
                        val dragged = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                            while (true) {
                                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                total += change.positionChange()
                                change.consume()
                                if (!change.pressed || total.getDistance() > viewConfiguration.touchSlop) break
                            }
                            total.getDistance() > viewConfiguration.touchSlop
                        }
                        if (dragged == false) tap()
                        if (dragged == null) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            hold()
                        }
                        if (dragged == true) move(total)
                        while (currentEvent.changes.any { it.pressed }) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (dragged == true) move(change.positionChange())
                            change.consume()
                        }
                        if (dragged == true) browser.prefs.edit().putFloat("x", x).putFloat("y", y).apply()
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val cyan = Color(0xFF22D3EE)
                val violet = Color(0xFF8B5CF6)
                val r = this.size.minDimension / 2
                drawCircle(Brush.radialGradient(listOf(Color(0xFF312E81), Color(0xFF0B1020)), center, r), r * 0.86f)
                drawCircle(Brush.linearGradient(listOf(cyan, violet)), r * 0.26f)
                rotate(-25f) {
                    drawOval(Color.White.copy(alpha = 0.7f), Offset(r * 0.32f, r * 0.72f), Size(r * 1.36f, r * 0.56f), style = Stroke(r * 0.06f))
                    drawCircle(cyan, r * 0.1f, Offset(r * 1.68f, r))
                }
                if (loading) rotate(spin) {
                    drawCircle(Brush.sweepGradient(listOf(Color.Transparent, violet, cyan)), r * 0.92f, style = Stroke(r * 0.12f))
                    drawCircle(Color.White, r * 0.09f, Offset(center.x + r * 0.92f, center.y))
                } else drawCircle(violet.copy(alpha = 0.6f), r * 0.9f, style = Stroke(r * 0.05f, cap = StrokeCap.Round))
            }
            if (loading) Text("$progress", color = Color.White, fontSize = 11.sp)
        }
    }
}
