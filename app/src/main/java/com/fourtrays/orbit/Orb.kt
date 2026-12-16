package com.fourtrays.orbit

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt

enum class Flick { Left, Right, Up, Down }

@Composable
fun Orb(progress: Int, modifier: Modifier, onTap: () -> Unit, onFlick: (Flick) -> Unit) {
    var position by remember { mutableStateOf(Offset.Zero) }
    val haptic = LocalHapticFeedback.current
    val tap by rememberUpdatedState(onTap)
    val flick by rememberUpdatedState(onFlick)

    Box(
        modifier
            .offset { IntOffset(position.x.roundToInt(), position.y.roundToInt()) }
            .size(68.dp)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    var total = Offset.Zero
                    val dragged = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                        var result = false
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            total += change.positionChange()
                            change.consume()
                            if (total.getDistance() > viewConfiguration.touchSlop) result = true
                            if (!change.pressed) break
                        }
                        result
                    }
                    when (dragged) {
                        false -> tap()
                        true -> flick(
                            if (abs(total.x) > abs(total.y)) {
                                if (total.x < 0) Flick.Left else Flick.Right
                            } else {
                                if (total.y < 0) Flick.Up else Flick.Down
                            }
                        )
                        null -> {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            while (true) {
                                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                position += change.positionChange()
                                change.consume()
                                if (!change.pressed) break
                            }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.size(60.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            shadowElevation = 8.dp
        ) {
            Box(contentAlignment = Alignment.Center) {
                Surface(Modifier.size(18.dp), CircleShape, MaterialTheme.colorScheme.primary) {}
            }
        }
        CircularProgressIndicator(
            progress = { if (progress < 100) progress / 100f else 0f },
            modifier = Modifier.size(68.dp)
        )
    }
}
