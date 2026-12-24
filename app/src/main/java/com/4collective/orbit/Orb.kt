package com.fourcollective.orbit

import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.os.Build
import android.widget.ImageView
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import java.io.File
import kotlin.math.roundToInt

@Composable
fun Orb(browser: Browser, progress: Int, onTap: () -> Unit, onHold: () -> Unit, onSwipe: (Int) -> Unit) {
    val haptic = LocalHapticFeedback.current
    val tap by rememberUpdatedState(onTap)
    val hold by rememberUpdatedState(onHold)
    val swipe by rememberUpdatedState(onSwipe)
    var pull by remember { mutableStateOf(0f) }
    val shown by animateFloatAsState(pull, spring(dampingRatio = 0.45f, stiffness = 320f), label = "pull")

    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
        val size = with(LocalDensity.current) { browser.orbSize.dp.toPx() }
        val reach = with(LocalDensity.current) { 56.dp.toPx() }
        Box(
            Modifier
                .offset { IntOffset((if (browser.orbSide == 0) constraints.maxWidth - size else 0f).roundToInt(), ((constraints.maxHeight - size) / 2 + shown).roundToInt()) }
                .size(browser.orbSize.dp)
                .onGloballyPositioned { browser.orbRect = it.boundsInRoot() }
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            val delta = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                            if (event.type == PointerEventType.Scroll && delta != 0f) swipe(if (delta > 0) 1 else -1)
                        }
                    }
                }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        Gaze.react(Mood.PRESS, 2500)
                        if (currentEvent.buttons.isSecondaryPressed) {
                            Gaze.react(Mood.HOLD, 3200)
                            hold()
                            return@awaitEachGesture
                        }
                        var total = Offset.Zero
                        val moved = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                            while (true) {
                                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                total += change.positionChange()
                                change.consume()
                                if (!change.pressed || total.getDistance() > viewConfiguration.touchSlop) break
                            }
                            total.getDistance() > viewConfiguration.touchSlop
                        }
                        when (moved) {
                            false -> {
                                Gaze.react(Mood.TAP, 2600)
                                tap()
                            }
                            null -> {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                Gaze.react(Mood.HOLD, 3200)
                                hold()
                            }
                            true -> {
                                pull = total.y.coerceIn(-reach, reach)
                                while (true) {
                                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                    total += change.positionChange()
                                    pull = total.y.coerceIn(-reach, reach)
                                    change.consume()
                                    if (!change.pressed) break
                                }
                                if (kotlin.math.abs(total.y) > reach && kotlin.math.abs(total.y) > kotlin.math.abs(total.x)) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    Gaze.react(if (total.y < 0) Mood.UP else Mood.DOWN, 2200)
                                    swipe(if (total.y < 0) 1 else -1)
                                } else {
                                    Gaze.react(Mood.IDLE, 0)
                                }
                                pull = 0f
                            }
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            OrbFace(browser, browser.shape, Modifier.fillMaxSize())
        }
    }
}

val orbShapes = listOf("Mascot", "Gallery image")

@Composable
fun OrbFace(browser: Browser, shape: Int, modifier: Modifier) {
    val file = File(LocalContext.current.filesDir, "orb")
    if (shape == 5 && file.exists()) {
        Box(modifier) {
            key(browser.orbVersion) {
                AndroidView(
                    factory = { context ->
                        ImageView(context).apply {
                            scaleType = ImageView.ScaleType.CENTER_CROP
                            runCatching {
                                if (Build.VERSION.SDK_INT >= 28) {
                                    val drawable = ImageDecoder.decodeDrawable(ImageDecoder.createSource(file)) { decoder, info, _ ->
                                        decoder.setTargetSampleSize(maxOf(1, maxOf(info.size.width, info.size.height) / 300))
                                    }
                                    setImageDrawable(drawable)
                                    (drawable as? AnimatedImageDrawable)?.start()
                                } else setImageBitmap(BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = 4 }))
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize().clip(CircleShape)
                )
            }
            if (browser.tab.progress < 100) Pulse()
        }
    } else Mascot(browser, modifier)
}

@Composable
private fun Pulse() {
    val time by rememberInfiniteTransition(label = "pulse").animateFloat(0f, 1f, infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "wave")
    val color = MaterialTheme.colorScheme.primary
    Canvas(Modifier.fillMaxSize()) {
        for (i in 0 until 3) {
            val wave = (time + i / 3f) % 1f
            drawCircle(color.copy(alpha = 1f - wave), size.minDimension / 2 * wave, style = Stroke(size.minDimension * 0.04f))
        }
    }
}
