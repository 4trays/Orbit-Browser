package com.fourcollective.orbit

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.border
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

object Backdrop {
    var image by mutableStateOf<ImageBitmap?>(null)
    var size = IntSize.Zero

    fun capture(view: View) {
        if (view.width < 32 || view.height < 32) return
        runCatching {
            val small = Bitmap.createBitmap(view.width / 14, view.height / 14, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(small)
            canvas.scale(1f / 14, 1f / 14)
            view.draw(canvas)
            val soft = Bitmap.createScaledBitmap(small, maxOf(1, small.width / 2), maxOf(1, small.height / 2), true)
            size = IntSize(view.width, view.height)
            image = Bitmap.createScaledBitmap(soft, small.width * 3, small.height * 3, true).asImageBitmap()
        }
    }
}

object Glass {
    var clarity by mutableStateOf(0.55f)
}

fun Modifier.glassRim(shape: Shape) = border(
    1.2.dp,
    Brush.linearGradient(
        0f to Color.White.copy(alpha = 0.7f),
        0.18f to Color(0xFF8FC7FF).copy(alpha = 0.28f),
        0.45f to Color.White.copy(alpha = 0.04f),
        0.78f to Color(0xFFFFC08A).copy(alpha = 0.26f),
        1f to Color.White.copy(alpha = 0.55f)
    ),
    shape
)

fun Modifier.liquidGlass(shape: Shape, tint: Color) = composed {
    var position by remember { mutableStateOf(Offset.Zero) }
    onGloballyPositioned { position = it.positionOnScreen() }
        .clip(shape)
        .drawBehind {
            val image = Backdrop.image
            val full = Backdrop.size
            if (image != null) {
                val wide = (full.width * 1.06f).roundToInt()
                val tall = (full.height * 1.06f).roundToInt()
                drawImage(image, dstOffset = IntOffset((-position.x - (wide - full.width) / 2).roundToInt(), (-position.y - (tall - full.height) / 2).roundToInt()), dstSize = IntSize(wide, tall))
            }
            val cover = 0.86f - Glass.clarity * 0.74f
            drawRect(tint.copy(alpha = if (image != null) cover else maxOf(cover, 0.78f)))
            drawRect(Brush.verticalGradient(0f to Color.White.copy(alpha = 0.12f), 0.3f to Color.Transparent, 0.9f to Color.Transparent, 1f to Color.White.copy(alpha = 0.1f)))
            drawRect(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.14f), Color.Transparent), center = Offset.Zero, radius = maxOf(1f, size.width * 0.8f)))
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
