package com.fourcollective.orbit

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

@Composable
fun SearchBubble(browser: Browser, query: String, onQuery: (String) -> Unit, onGo: (String) -> Unit, onImage: () -> Unit, onVoice: () -> Unit) {
    val right = browser.orbSide == 0
    val origin = remember { browser.orbRect.center }
    var target by remember { mutableStateOf(Offset.Zero) }
    val progress = remember { Animatable(0f) }
    val requester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val view = LocalView.current
    var field by remember { mutableStateOf(TextFieldValue(query, TextRange(query.length))) }

    fun fill(value: String) {
        field = TextFieldValue(value, TextRange(value.length))
        onQuery(value)
    }

    LaunchedEffect(Unit) {
        progress.animateTo(1f, spring(dampingRatio = 0.78f, stiffness = 320f))
    }
    LaunchedEffect(Unit) {
        browser.tab.web.clearFocus()
        view.requestFocus()
        delay(100)
        requester.requestFocus()
        keyboard?.show()
    }

    @Composable
    fun Orb() {
        OrbFace(
            browser, browser.shape,
            Modifier
                .size(browser.orbSize.dp)
                .onGloballyPositioned { if (target == Offset.Zero) target = it.boundsInRoot().center }
                .graphicsLayer {
                    if (target != Offset.Zero && origin != Offset.Zero) {
                        translationX = (origin.x - target.x) * (1f - progress.value)
                        translationY = (origin.y - target.y) * (1f - progress.value)
                    }
                }
        )
    }

    Box(Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(horizontal = 8.dp, vertical = 10.dp), Alignment.BottomCenter) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (!right) Orb()
            Column(
                Modifier.weight(1f).graphicsLayer {
                    scaleX = progress.value
                    scaleY = progress.value
                    alpha = progress.value.coerceIn(0f, 1f)
                    transformOrigin = TransformOrigin(if (right) 1f else 0f, 1f)
                },
                Arrangement.spacedBy(8.dp)
            ) {
                Surface(Modifier.fillMaxWidth().weight(1f, fill = false), shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Box(Modifier.heightIn(max = 300.dp).padding(horizontal = 12.dp)) {
                        Suggestions(browser, field.text, { fill(it) }, onGo)
                    }
                }
                Surface(
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = if (right) 28.dp else 6.dp, bottomEnd = if (right) 6.dp else 28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    shadowElevation = 8.dp
                ) {
                    TextField(
                        value = field,
                        onValueChange = {
                            field = it
                            onQuery(it.text)
                        },
                        modifier = Modifier.fillMaxWidth().focusRequester(requester),
                        placeholder = { Text("Search", maxLines = 1) },
                        leadingIcon = { IconButton(onImage) { Icon(Icons.Default.Add, "Search by image") } },
                        trailingIcon = { IconButton(onVoice) { Icon(Icons.Default.Mic, "Voice search") } },
                        singleLine = true,
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = { onGo(field.text) })
                    )
                }
            }
            if (right) Orb()
        }
    }
}
