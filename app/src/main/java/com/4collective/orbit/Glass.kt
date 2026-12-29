package com.fourcollective.orbit

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.foundation.border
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
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

object Backdrop {
    var image by mutableStateOf<ImageBitmap?>(null)
    var size = IntSize.Zero

    fun capture(view: View) {
        if (view.width < 24 || view.height < 24) return
        runCatching {
            val small = Bitmap.createBitmap(view.width / 12, view.height / 12, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(small)
            canvas.scale(1f / 12, 1f / 12)
            view.draw(canvas)
            val soft = Bitmap.createScaledBitmap(small, maxOf(1, small.width / 2), maxOf(1, small.height / 2), true)
            size = IntSize(view.width, view.height)
            image = Bitmap.createScaledBitmap(soft, small.width * 2, small.height * 2, true).asImageBitmap()
        }
    }
}

fun Modifier.glassRim(shape: Shape) = border(
    1.dp,
    Brush.linearGradient(listOf(Color.White.copy(alpha = 0.45f), Color.White.copy(alpha = 0.05f), Color.White.copy(alpha = 0.22f))),
    shape
)

fun Modifier.liquidGlass(shape: Shape, tint: Color) = composed {
    var position by remember { mutableStateOf(Offset.Zero) }
    onGloballyPositioned { position = it.positionInRoot() }
        .clip(shape)
        .drawBehind {
            val image = Backdrop.image
            if (image != null) drawImage(image, dstOffset = IntOffset(-position.x.roundToInt(), -position.y.roundToInt()), dstSize = Backdrop.size)
            drawRect(tint.copy(alpha = if (image != null) 0.62f else 0.92f))
            drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.14f), Color.Transparent, Color.White.copy(alpha = 0.05f))))
            drawRect(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.12f), Color.Transparent), center = Offset.Zero, radius = size.width.coerceAtLeast(1f)))
        }
        .glassRim(shape)
}
