package com.fourcollective.orbit

import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.PointerEventType
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.os.Build
import android.widget.ImageView
import androidx.compose.animation.core.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import java.io.File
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun Orb(browser: Browser, progress: Int, onTap: () -> Unit, onHold: () -> Unit, onSwipe: (Int) -> Unit) {
    val haptic = LocalHapticFeedback.current
    val tap by rememberUpdatedState(onTap)
    val hold by rememberUpdatedState(onHold)
    val swipe by rememberUpdatedState(onSwipe)
    val loading = progress < 100
    val spin = if (loading) {
        val value by rememberInfiniteTransition(label = "orb").animateFloat(
            0f, 360f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "spin"
        )
        value
    } else 0f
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
                        if (currentEvent.buttons.isSecondaryPressed) {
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
                            false -> tap()
                            null -> {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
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
                                    swipe(if (total.y < 0) 1 else -1)
                                }
                                pull = 0f
                            }
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            OrbFace(browser, browser.shape, Modifier.fillMaxSize())
            if (loading) Canvas(Modifier.fillMaxSize()) { orbLoading(browser.loader, spin, progress) }
            if (loading) Text("$progress", color = Color.White, fontSize = 11.sp)
        }
    }
}

val orbShapes = listOf("Planet", "Atom", "Hexagon", "Crystal", "Star", "Gallery image", "Rocket Earth")
val orbLoaders = listOf("Comet", "Radar", "Dots", "Segments", "Pulse")

private val cyan = Color(0xFF22D3EE)
private val violet = Color(0xFF8B5CF6)

private fun DrawScope.polygon(points: Int, outer: Float, inner: Float = outer) = Path().apply {
    val count = if (inner == outer) points else points * 2
    for (i in 0 until count) {
        val radius = if (i % 2 == 0) outer else inner
        val angle = i * 2 * PI / count - PI / 2
        val x = center.x + radius * cos(angle).toFloat()
        val y = center.y + radius * sin(angle).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

private fun DrawScope.orbBody(shape: Int) {
    val r = size.minDimension / 2
    val dark = Color(0xFF0B1020)
    val glow = Brush.linearGradient(listOf(cyan, violet))
    when (shape) {
        1 -> {
            drawCircle(dark, r * 0.86f)
            for (angle in listOf(0f, 60f, 120f)) rotate(angle) {
                drawOval(cyan, Offset(r * 0.28f, r * 0.74f), Size(r * 1.44f, r * 0.52f), style = Stroke(r * 0.05f))
            }
            drawCircle(violet, r * 0.18f)
        }
        2 -> {
            drawPath(polygon(6, r * 0.86f), dark)
            drawPath(polygon(6, r * 0.86f), glow, style = Stroke(r * 0.09f))
            drawPath(polygon(6, r * 0.36f), glow)
        }
        3 -> {
            drawPath(polygon(4, r * 0.88f), Brush.verticalGradient(listOf(Color(0xFFA5F3FC), Color(0xFF4F46E5))))
            drawPath(polygon(4, r * 0.48f), Color.White.copy(alpha = 0.45f))
        }
        4 -> {
            drawCircle(dark, r * 0.86f)
            drawPath(polygon(5, r * 0.66f, r * 0.29f), Brush.linearGradient(listOf(Color(0xFFFDE68A), Color(0xFFF97316))))
        }
        else -> {
            drawCircle(Brush.radialGradient(listOf(Color(0xFF312E81), dark), center, r), r * 0.86f)
            drawCircle(glow, r * 0.26f)
            rotate(-25f) {
                drawOval(Color.White.copy(alpha = 0.7f), Offset(r * 0.32f, r * 0.72f), Size(r * 1.36f, r * 0.56f), style = Stroke(r * 0.06f))
                drawCircle(cyan, r * 0.1f, Offset(r * 1.68f, r))
            }
        }
    }
}

private fun DrawScope.orbLoading(style: Int, spin: Float, progress: Int) {
    val r = size.minDimension / 2
    val inset = Offset(r * 0.06f, r * 0.06f)
    val box = Size(r * 1.88f, r * 1.88f)
    when (style) {
        1 -> rotate(spin) {
            drawCircle(Brush.sweepGradient(listOf(Color.Transparent, Color(0x9922C55E))), r * 0.86f)
            drawLine(Color(0xFF4ADE80), center, Offset(center.x + r * 0.86f, center.y), r * 0.06f)
        }
        2 -> rotate(spin) {
            for (i in 0 until 8) rotate(i * 45f) {
                drawCircle(cyan.copy(alpha = (i + 1) / 8f), r * (0.04f + i * 0.01f), Offset(center.x, r * 0.1f))
            }
        }
        3 -> for (i in 0 until 12) {
            val color = if (i < progress * 12 / 100 || i == (spin / 30).toInt()) Color(0xFFFBBF24) else Color.White.copy(alpha = 0.2f)
            drawArc(color, i * 30f - 90f, 20f, false, inset, box, style = Stroke(r * 0.12f))
        }
        4 -> for (i in 0 until 3) {
            val wave = (spin / 360f + i / 3f) % 1f
            drawCircle(Color(0xFFF472B6).copy(alpha = 1f - wave), r * wave, style = Stroke(r * 0.08f))
        }
        else -> rotate(spin) {
            drawCircle(Brush.sweepGradient(listOf(Color.Transparent, violet, cyan)), r * 0.92f, style = Stroke(r * 0.12f))
            drawCircle(Color.White, r * 0.09f, Offset(center.x + r * 0.92f, center.y))
        }
    }
}

@Composable
fun OrbFace(browser: Browser, shape: Int, modifier: Modifier) {
    val file = File(LocalContext.current.filesDir, "orb")
    if (shape == 6 || (shape == 5 && file.exists())) key(shape, browser.orbVersion) {
        AndroidView(
            factory = { context ->
                ImageView(context).apply {
                    scaleType = if (shape == 6) ImageView.ScaleType.FIT_CENTER else ImageView.ScaleType.CENTER_CROP
                    runCatching {
                        if (Build.VERSION.SDK_INT >= 28) {
                            val drawable = ImageDecoder.decodeDrawable(if (shape == 6) ImageDecoder.createSource(context.resources, R.raw.orb) else ImageDecoder.createSource(file)) { decoder, info, _ ->
                                decoder.setTargetSampleSize(maxOf(1, maxOf(info.size.width, info.size.height) / 300))
                            }
                            setImageDrawable(drawable)
                            (drawable as? AnimatedImageDrawable)?.start()
                        } else if (shape == 6) setImageResource(R.raw.orb)
                        else setImageBitmap(BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = 4 }))
                    }
                }
            },
            modifier = if (shape == 6) modifier else modifier.clip(CircleShape)
        )
    } else Canvas(modifier) { orbBody(shape) }
}

@Composable
fun OrbPreview(browser: Browser, shape: Int, loader: Int?) {
    val spin by rememberInfiniteTransition(label = "preview").animateFloat(
        0f, 360f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "spin"
    )
    Box(Modifier.size(40.dp)) {
        OrbFace(browser, shape, Modifier.fillMaxSize().graphicsLayer { if (loader == null && shape < 5) rotationZ = spin })
        if (loader != null) Canvas(Modifier.fillMaxSize()) { orbLoading(loader, spin, (spin / 3.6f).toInt()) }
    }
}
