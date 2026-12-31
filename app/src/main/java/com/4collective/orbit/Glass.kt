package com.fourcollective.orbit

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import kotlin.concurrent.thread

object Backdrop {
    var image by mutableStateOf<ImageBitmap?>(null)
    var size = IntSize.Zero
    private const val SCALE = 6

    fun capture(view: View) {
        if (view.width < 32 || view.height < 32) return
        runCatching {
            val small = Bitmap.createBitmap(view.width / SCALE, view.height / SCALE, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(small)
            canvas.scale(1f / SCALE, 1f / SCALE)
            view.draw(canvas)
            val radius = (Glass.blur / SCALE).roundToInt()
            val full = IntSize(view.width, view.height)
            thread {
                blur(small, radius)
                Handler(Looper.getMainLooper()).post {
                    size = full
                    image = small.asImageBitmap()
                }
            }
        }
    }

    private fun blur(bitmap: Bitmap, radius: Int) {
        if (radius < 1) return
        val width = bitmap.width
        val height = bitmap.height
        val source = IntArray(width * height)
        val target = IntArray(width * height)
        bitmap.getPixels(source, 0, width, 0, 0, width, height)
        fun pass(input: IntArray, output: IntArray, lines: Int, length: Int, line: Int, step: Int) {
            val count = radius * 2 + 1
            for (l in 0 until lines) {
                var red = 0
                var green = 0
                var blue = 0
                fun at(i: Int) = input[l * line + i.coerceIn(0, length - 1) * step]
                for (i in -radius..radius) {
                    val p = at(i)
                    red += p shr 16 and 255
                    green += p shr 8 and 255
                    blue += p and 255
                }
                for (i in 0 until length) {
                    output[l * line + i * step] = -16777216 or (red / count shl 16) or (green / count shl 8) or (blue / count)
                    val add = at(i + radius + 1)
                    val drop = at(i - radius)
                    red += (add shr 16 and 255) - (drop shr 16 and 255)
                    green += (add shr 8 and 255) - (drop shr 8 and 255)
                    blue += (add and 255) - (drop and 255)
                }
            }
        }
        repeat(2) {
            pass(source, target, height, width, width, 1)
            pass(target, source, width, height, 1, width)
        }
        bitmap.setPixels(source, 0, width, 0, 0, width, height)
    }
}

object Glass {
    var blur by mutableStateOf(30f)
    var opacity by mutableStateOf(0.18f)
    var border by mutableStateOf(0.18f)
    var refraction by mutableStateOf(0.5f)
    var chroma by mutableStateOf(0.35f)
    var highlight by mutableStateOf(0.5f)
    var shadow by mutableStateOf(0.35f)
    var dim by mutableStateOf(0.14f)
    var animated by mutableStateOf(true)

    fun load(prefs: SharedPreferences) {
        blur = prefs.getFloat("glassBlur", 30f)
        opacity = prefs.getFloat("glassOpacity", 0.18f)
        border = prefs.getFloat("glassBorder", 0.18f)
        refraction = prefs.getFloat("glassRefraction", 0.5f)
        chroma = prefs.getFloat("glassChroma", 0.35f)
        highlight = prefs.getFloat("glassHighlight", 0.5f)
        shadow = prefs.getFloat("glassShadow", 0.35f)
        dim = prefs.getFloat("glassDim", 0.14f)
        animated = prefs.getBoolean("glassAnimated", true)
    }

    fun save(prefs: SharedPreferences) {
        prefs.edit().putFloat("glassBlur", blur).putFloat("glassOpacity", opacity).putFloat("glassBorder", border)
            .putFloat("glassRefraction", refraction).putFloat("glassChroma", chroma).putFloat("glassHighlight", highlight)
            .putFloat("glassShadow", shadow).putFloat("glassDim", dim).putBoolean("glassAnimated", animated).apply()
    }

    fun reset(prefs: SharedPreferences) {
        val editor = prefs.edit()
        listOf("Blur", "Opacity", "Border", "Refraction", "Chroma", "Highlight", "Shadow", "Dim", "Animated").forEach { editor.remove("glass$it") }
        editor.apply()
        load(prefs)
    }
}

fun Modifier.glassRim(shape: Shape) = drawWithContent {
    drawContent()
    val outline = shape.createOutline(size, layoutDirection, this)
    val line = Stroke(1.dp.toPx())
    if (Glass.chroma > 0f) {
        val shift = 1.2.dp.toPx() * Glass.chroma
        translate(-shift, -shift / 2) { drawOutline(outline, Color(0xFF55D9FF).copy(alpha = 0.3f * Glass.chroma), style = line) }
        translate(shift, shift / 2) { drawOutline(outline, Color(0xFFFF6FB1).copy(alpha = 0.3f * Glass.chroma), style = line) }
    }
    drawOutline(
        outline,
        Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = (Glass.border * 2.2f).coerceAtMost(1f)),
                Color.White.copy(alpha = Glass.border * 0.6f),
                Color.White.copy(alpha = (Glass.border * 1.5f).coerceAtMost(1f))
            )
        ),
        style = line
    )
}

fun Modifier.liquidGlass(shape: Shape, tint: Color) = composed {
    var position by remember { mutableStateOf(Offset.Zero) }
    val light = if (Glass.animated) {
        rememberInfiniteTransition(label = "light").animateFloat(0f, 1f, infiniteRepeatable(tween(7000, easing = LinearEasing)), label = "sweep")
    } else null
    onGloballyPositioned { position = it.positionOnScreen() }
        .clip(shape)
        .drawBehind {
            val image = Backdrop.image
            val full = Backdrop.size
            if (image != null) {
                fun backdrop(zoom: Float) {
                    val centerX = position.x + size.width / 2
                    val centerY = position.y + size.height / 2
                    drawImage(
                        image,
                        dstOffset = IntOffset((size.width / 2 - centerX * zoom).roundToInt(), (size.height / 2 - centerY * zoom).roundToInt()),
                        dstSize = IntSize((full.width * zoom).roundToInt(), (full.height * zoom).roundToInt())
                    )
                }
                backdrop(1f + 0.02f * Glass.refraction)
                if (Glass.refraction > 0f) {
                    val edge = 14.dp.toPx()
                    val inner = Path().apply {
                        addRoundRect(RoundRect(edge, edge, size.width - edge, size.height - edge, CornerRadius(20.dp.toPx())))
                    }
                    clipPath(inner, ClipOp.Difference) { backdrop(1f + 0.14f * Glass.refraction) }
                }
                drawRect(Color.Black.copy(alpha = Glass.dim))
            } else drawRect(Color(0xFF24262C).copy(alpha = 0.82f))
            drawRect(Color.White.copy(alpha = Glass.opacity * 0.6f))
            val shine = Glass.highlight
            drawRect(Brush.verticalGradient(0f to Color.White.copy(alpha = 0.22f * shine), 0.22f to Color.Transparent))
            drawRect(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.24f * shine), Color.Transparent), center = Offset.Zero, radius = maxOf(1f, size.width * 0.7f)))
            drawRect(Brush.verticalGradient(0.82f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.3f * Glass.shadow)))
            drawRect(Brush.horizontalGradient(0f to Color.Black.copy(alpha = 0.14f * Glass.shadow), 0.06f to Color.Transparent, 0.94f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.14f * Glass.shadow)))
            if (light != null) {
                val start = -size.width + light.value * size.width * 3
                drawRect(
                    Brush.linearGradient(
                        listOf(Color.Transparent, Color.White.copy(alpha = 0.1f * shine), Color.Transparent),
                        start = Offset(start, 0f), end = Offset(start + size.width * 0.6f, size.height * 0.5f)
                    )
                )
            }
        }
        .glassRim(shape)
}

fun Modifier.pressScale(source: MutableInteractionSource) = composed {
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, spring(dampingRatio = 0.55f, stiffness = 500f), label = "press")
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

@Composable
fun Motion(key: Any, content: @Composable ColumnScope.() -> Unit) {
    val progress = remember { Animatable(1f) }
    LaunchedEffect(key) {
        progress.snapTo(0f)
        progress.animateTo(1f, spring(dampingRatio = 0.85f, stiffness = 360f))
    }
    Column(
        Modifier.graphicsLayer {
            val value = progress.value
            alpha = value.coerceIn(0f, 1f)
            translationX = (1f - value) * 70f
            scaleX = 0.97f + 0.03f * value
            scaleY = 0.97f + 0.03f * value
        },
        Arrangement.spacedBy(12.dp),
        content = content
    )
}

@Composable
fun GlassMenu(expanded: Boolean, onDismiss: () -> Unit, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    DropdownMenu(
        expanded, onDismiss, modifier.liquidGlass(shape, MaterialTheme.colorScheme.background),
        shape = shape, containerColor = Color.Transparent, tonalElevation = 0.dp, content = content
    )
}
