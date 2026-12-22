package com.fourcollective.orbit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

@Composable
private fun Handle(modifier: Modifier, onDrag: (Offset) -> Unit) {
    Box(
        modifier.size(36.dp).background(MaterialTheme.colorScheme.primary, CircleShape).pointerInput(Unit) {
            detectDragGestures { change, amount ->
                change.consume()
                onDrag(amount)
            }
        }
    )
}

@Composable
fun AreaEditor(browser: Browser, kind: String) {
    val density = LocalDensity.current
    val accent = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(20.dp)
    val right = browser.orbSide == 0
    val orb = browser.orbSize.toFloat()
    var x by remember { mutableStateOf(browser.refreshX) }
    var y by remember { mutableStateOf(browser.refreshY) }
    var areaWidth by remember { mutableStateOf(browser.refreshW) }
    var areaHeight by remember { mutableStateOf(browser.refreshH) }
    var swipeWidth by remember { mutableStateOf(maxOf(browser.swipeW, browser.orbSize).toFloat()) }
    var swipeHeight by remember { mutableStateOf(maxOf(browser.swipeH, browser.orbSize).toFloat()) }

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.65f)).pointerInput(Unit) { detectTapGestures {} }) {
        val width = constraints.maxWidth.toFloat()
        val height = constraints.maxHeight.toFloat()
        val maxSwipeWidth = maxWidth.value * 0.7f
        val maxSwipeHeight = maxHeight.value * 0.8f

        if (kind == "refresh") {
            Box(
                Modifier
                    .offset { IntOffset((x * width).roundToInt(), (y * height).roundToInt()) }
                    .size(with(density) { (areaWidth * width).toDp() }, with(density) { (areaHeight * height).toDp() })
                    .background(accent.copy(alpha = 0.14f), shape)
                    .border(2.dp, accent, shape)
                    .pointerInput(Unit) {
                        detectDragGestures { change, amount ->
                            change.consume()
                            x = (x + amount.x / width).coerceIn(0f, maxOf(0f, 1f - areaWidth))
                            y = (y + amount.y / height).coerceIn(0f, maxOf(0f, 1f - areaHeight))
                        }
                    }
            ) {
                Text("Refresh area\nDrag to move, use the dot to resize", Modifier.align(Alignment.Center), color = Color.White, textAlign = TextAlign.Center)
                Handle(Modifier.align(Alignment.BottomEnd)) {
                    areaWidth = (areaWidth + it.x / width).coerceIn(0.2f, maxOf(0.2f, 1f - x))
                    areaHeight = (areaHeight + it.y / height).coerceIn(0.08f, maxOf(0.08f, 1f - y))
                }
            }
        } else {
            Box(
                Modifier
                    .align(if (right) Alignment.CenterEnd else Alignment.CenterStart)
                    .size(swipeWidth.dp, swipeHeight.dp)
                    .background(accent.copy(alpha = 0.14f), shape)
                    .border(2.dp, accent, shape)
            ) {
                OrbFace(browser, browser.shape, Modifier.align(if (right) Alignment.CenterEnd else Alignment.CenterStart).size(browser.orbSize.dp))
                Handle(Modifier.align(if (right) Alignment.BottomStart else Alignment.BottomEnd)) {
                    val dx = with(density) { it.x.toDp().value }
                    val dy = with(density) { it.y.toDp().value }
                    swipeWidth = (swipeWidth + if (right) -dx else dx).coerceIn(orb, maxSwipeWidth)
                    swipeHeight = (swipeHeight + dy * 2).coerceIn(orb, maxSwipeHeight)
                }
            }
        }

        Column(Modifier.align(Alignment.BottomCenter).padding(24.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
            if (kind == "orb") Text("Used inside tab groups. Page touches are blocked inside this zone.", color = Color.White, textAlign = TextAlign.Center)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton({
                    if (kind == "refresh") {
                        x = 0f
                        y = 0.12f
                        areaWidth = 1f
                        areaHeight = 0.38f
                    } else {
                        swipeWidth = orb
                        swipeHeight = orb
                    }
                }) { Text("Reset") }
                FilledTonalButton({ browser.editArea = null }) { Text("Cancel") }
                Button({
                    if (kind == "refresh") browser.saveRefreshArea(x, y, areaWidth, areaHeight)
                    else browser.saveSwipeArea(swipeWidth.roundToInt(), swipeHeight.roundToInt())
                    browser.editArea = null
                }) { Text("Save") }
            }
        }
    }
}
