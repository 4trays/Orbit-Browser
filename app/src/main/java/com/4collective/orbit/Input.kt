package com.fourcollective.orbit

import android.view.KeyEvent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.remember
import androidx.compose.ui.composed
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type

object Shortcuts {
    var handler: ((KeyEvent) -> Boolean)? = null
}

fun Modifier.onEnter(action: () -> Unit) = onPreviewKeyEvent {
    if (it.key == Key.Enter || it.key == Key.NumPadEnter) {
        if (it.type == KeyEventType.KeyDown) action()
        true
    } else false
}

fun Modifier.clickableNoRipple(action: () -> Unit) = composed {
    clickable(remember { MutableInteractionSource() }, null, onClick = action)
}
