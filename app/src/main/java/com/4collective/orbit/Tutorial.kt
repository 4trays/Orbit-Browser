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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

private class Step(val title: String, val body: String, val info: Boolean = false)

private val steps = listOf(
    Step("Tap the orb", "Tap the orb once to open the search bar. Try it now."),
    Step("Hold the orb", "Press and hold the orb to open the navigation card. Try it now."),
    Step("Translate pages", "Hold the translate button to choose the languages. A single tap translates the page. Try holding it now."),
    Step("Go back", "Press the back button on your phone to return to the navigation card."),
    Step("Open your tabs", "Tap the tabs button in the navigation card."),
    Step("Tab groups", "Tabs can be grouped: hold a tab and drop it on another one. Grouped tabs keep playing in the background.", true),
    Step("Slide up", "Slide the orb up to open the next page of the group."),
    Step("Slide down", "Now slide the orb down to go back to the previous page."),
    Step("You are ready", "Enjoy Orbit Browser.", true)
)

@Composable
fun Tutorial(browser: Browser, searchOpen: Boolean, navOpen: Boolean, tabsOpen: Boolean, translateOpen: Boolean, panelOpen: Boolean, closePanels: () -> Unit, onFinish: () -> Unit) {
    var step by remember { mutableStateOf(browser.prefs.getInt("tutorialStep", 0).let { if (it >= 6) 5 else it.coerceAtLeast(0) }.let { if (it in 1..4) 0 else it }) }
    LaunchedEffect(step) { browser.prefs.edit().putInt("tutorialStep", step).apply() }
    var card by remember { mutableStateOf(Rect.Zero) }
    val origin = remember { browser.tab }
    var baseline by remember { mutableStateOf(browser.tab) }
    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(0f, 1f, infiniteRepeatable(tween(1200)), label = "p")
    val white = Color.White

    fun finish() {
        browser.prefs.edit().remove("tutorialStep").apply()
        browser.endDemo(origin)
        onFinish()
    }

    LaunchedEffect(searchOpen, step) {
        if (step == 0 && searchOpen) {
            delay(900)
            closePanels()
            step = 1
        }
    }
    LaunchedEffect(navOpen, step) {
        if (step == 1 && navOpen) {
            delay(500)
            step = 2
        } else if (step == 3 && navOpen) {
            delay(400)
            step = 4
        }
    }
    LaunchedEffect(translateOpen, step) {
        if (step == 2 && translateOpen) {
            delay(500)
            step = 3
        }
    }
    LaunchedEffect(tabsOpen, step) {
        if (step == 4 && tabsOpen) {
            delay(400)
            baseline = browser.startDemo()
            step = 5
        }
    }
    LaunchedEffect(browser.tab, step) {
        if ((step == 6 || step == 7) && browser.tab.group != "Tutorial" && baseline in browser.tabs) {
            browser.index = browser.tabs.indexOf(baseline)
            return@LaunchedEffect
        }
        if ((step == 6 || step == 7) && browser.tab != baseline && browser.tab.group == "Tutorial") {
            baseline = browser.tab
            delay(700)
            step++
        }
    }

    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            val target = when {
                step == 2 && navOpen -> browser.translateRect
                step == 4 && navOpen -> browser.tabRect
                step == 3 || step == 5 || step == 8 || panelOpen -> Rect.Zero
                else -> browser.orbRect
            }
            if (target == Rect.Zero) {
                drawRect(Color.Black.copy(alpha = if (panelOpen) 0.3f else 0.6f))
                return@Canvas
            }
            val center = target.center
            val radius = target.width / 2
            val hole = Path().apply {
                addRect(Rect(Offset.Zero, size))
                addOval(Rect(center, radius * 1.25f))
                fillType = androidx.compose.ui.graphics.PathFillType.EvenOdd
            }
            drawPath(hole, Color.Black.copy(alpha = 0.6f))
            drawCircle(white, radius * 1.25f, center, style = Stroke(3f))
            drawCircle(white.copy(alpha = 1f - pulse), radius * (1.25f + 0.45f * pulse), center, style = Stroke(4f))
            if (step == 1) drawArc(white, -90f, 360f * pulse, false, Offset(center.x - radius * 1.45f, center.y - radius * 1.45f), Size(radius * 2.9f, radius * 2.9f), style = Stroke(6f, cap = StrokeCap.Round))
            if (step < 6) {
                val down = step == 2 || step == 4
                val leftSide = !down && center.x < size.width / 2
                val start = Offset(if (down || leftSide) card.left + 70.dp.toPx() else card.right - 70.dp.toPx(), card.bottom + 6.dp.toPx())
                val end = if (down) Offset(center.x, center.y - radius * 1.5f) else if (leftSide) Offset(center.x + radius * 1.5f, center.y) else Offset(center.x - radius * 1.5f, center.y)
                val first = if (down) Offset(start.x, start.y + 120.dp.toPx()) else Offset(start.x, end.y)
                val second = if (down) Offset(end.x, end.y - 120.dp.toPx()) else if (leftSide) Offset(end.x + 90.dp.toPx(), end.y) else Offset(end.x - 90.dp.toPx(), end.y)
                val path = Path().apply {
                    moveTo(start.x, start.y)
                    cubicTo(first.x, first.y, second.x, second.y, end.x, end.y)
                }
                drawPath(path, white, style = Stroke(5f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(22f, 16f))))
                val angle = atan2(end.y - second.y, end.x - second.x)
                for (side in listOf(-0.5f, 0.5f)) drawLine(white, end, Offset(end.x - 30f * cos(angle + side), end.y - 30f * sin(angle + side)), 5f, StrokeCap.Round)
            } else {
                val active = if (step == 6) -1 else 1
                for (direction in listOf(-1, 1)) {
                    val on = direction == active
                    val gap = radius * 1.8f + if (on) 18.dp.toPx() * pulse else 0f
                    val tip = Offset(center.x, center.y + direction * gap)
                    val alpha = if (on) 1f - pulse * 0.6f else 0.25f
                    drawLine(white.copy(alpha = alpha), tip, Offset(tip.x - 16.dp.toPx(), tip.y + direction * 12.dp.toPx()), 6f, StrokeCap.Round)
                    drawLine(white.copy(alpha = alpha), tip, Offset(tip.x + 16.dp.toPx(), tip.y + direction * 12.dp.toPx()), 6f, StrokeCap.Round)
                }
            }
        }
        Surface(
            Modifier.align(Alignment.TopCenter).padding(top = 72.dp, start = 20.dp, end = 20.dp).onGloballyPositioned { card = it.boundsInRoot() },
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.3f))
        ) {
            Column(Modifier.padding(20.dp), Arrangement.spacedBy(14.dp)) {
                AnimatedContent(step, transitionSpec = { (fadeIn(tween(220)) + slideInVertically { it / 6 }) togetherWith fadeOut(tween(120)) }, label = "step") { index ->
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(steps[index].title, style = MaterialTheme.typography.titleLarge)
                        Text(steps[index].body, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(steps.size) {
                        Box(Modifier.size(if (it == step) 18.dp else 8.dp, 8.dp).background(if (it == step) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape))
                    }
                }
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    TextButton({ finish() }) { Text("Skip tutorial") }
                    if (steps[step].info) Button({
                        if (step == 5) {
                            val demo = browser.tabs.firstOrNull { it.group == "Tutorial" } ?: browser.startDemo()
                            browser.index = browser.tabs.indexOf(demo)
                            closePanels()
                            baseline = demo
                            step = 6
                        } else finish()
                    }) { Text(if (step == 5) "Continue" else "Finish") }
                    else Text("Waiting for you...", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
