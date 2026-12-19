package com.fourcollective.orbit

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

private val steps = listOf(
    "Tap the orb" to "A single tap opens the search bar. Type a search or an address and press enter.",
    "Hold the orb" to "Press and hold to open the navigation card: back, forward, reload, downloads, tabs, settings and more.",
    "Slide the orb" to "Inside a tab group, slide the orb up or down to move through the pages of that group, like short videos.",
    "Tabs and groups" to "Open Tabs from the navigation card. Hold a tab and drop it on another one to create a group."
)

@Composable
fun Tutorial(browser: Browser, onFinish: () -> Unit) {
    var step by remember { mutableStateOf(0) }
    var card by remember { mutableStateOf(Rect.Zero) }
    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(0f, 1f, infiniteRepeatable(tween(1200)), label = "p")
    val white = Color.White

    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f)).pointerInput(Unit) {}) {
        Canvas(Modifier.fillMaxSize()) {
            val orbRadius = browser.orbSize.dp.toPx() / 2
            val orb = Offset(size.width - orbRadius, size.height / 2)
            if (step < 3) {
                val ring = orbRadius * (1.25f + 0.35f * pulse)
                drawCircle(white.copy(alpha = 1f - pulse), ring, orb, style = Stroke(4f))
                drawCircle(white, orbRadius * 1.2f, orb, style = Stroke(3f))
                val start = Offset(card.right - 56.dp.toPx(), card.bottom)
                val end = Offset(orb.x - orbRadius * 1.3f, orb.y - 8.dp.toPx())
                val control = Offset(start.x, end.y)
                val path = Path().apply {
                    moveTo(start.x, start.y)
                    quadraticTo(control.x, control.y, end.x, end.y)
                }
                drawPath(path, white, style = Stroke(5f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(22f, 16f))))
                val angle = atan2(end.y - control.y, end.x - control.x)
                for (side in listOf(-0.5f, 0.5f)) {
                    drawLine(white, end, Offset(end.x - 26f * cos(angle + side), end.y - 26f * sin(angle + side)), 5f, StrokeCap.Round)
                }
            }
            if (step == 2) {
                for (direction in listOf(-1, 1)) {
                    val shift = direction * (30.dp.toPx() + 14.dp.toPx() * pulse)
                    val tip = Offset(orb.x, orb.y + direction * orbRadius * 1.9f + shift * 0.4f)
                    drawLine(white.copy(alpha = 1f - pulse), tip, Offset(tip.x - 16.dp.toPx(), tip.y - direction * 12.dp.toPx()), 6f, StrokeCap.Round)
                    drawLine(white.copy(alpha = 1f - pulse), tip, Offset(tip.x + 16.dp.toPx(), tip.y - direction * 12.dp.toPx()), 6f, StrokeCap.Round)
                }
            }
        }
        Surface(
            Modifier.align(Alignment.TopCenter).padding(top = 96.dp, start = 20.dp, end = 20.dp).onGloballyPositioned { card = it.boundsInRoot() },
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 12.dp
        ) {
            Column(Modifier.padding(20.dp), Arrangement.spacedBy(14.dp)) {
                AnimatedContent(step, transitionSpec = { (fadeIn(tween(220)) + slideInVertically { it / 6 }) togetherWith fadeOut(tween(120)) }, label = "step") { index ->
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(steps[index].first, style = MaterialTheme.typography.titleLarge)
                        Text(steps[index].second, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(steps.size) {
                        Box(Modifier.size(if (it == step) 18.dp else 8.dp, 8.dp).background(if (it == step) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape))
                    }
                }
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    TextButton(onFinish) { Text("Skip tutorial") }
                    Button({ if (step == steps.lastIndex) onFinish() else step++ }) { Text(if (step == steps.lastIndex) "Get started" else "Continue") }
                }
            }
        }
    }
}
