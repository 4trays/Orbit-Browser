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
import kotlinx.coroutines.launch
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing

@Composable
fun SearchBubble(browser: Browser, active: Boolean, onClosed: () -> Unit, query: String, onQuery: (String) -> Unit, onGo: (String) -> Unit, onImage: () -> Unit, onVoice: () -> Unit) {
    val right = browser.orbSide == 0
    val origin = remember { browser.orbRect.center }
    var target by remember { mutableStateOf(Offset.Zero) }
    val progress = remember { Animatable(0f) }
    val reveal = remember { Animatable(0f) }
    var picked by remember { mutableStateOf<TextRange?>(null) }
    val scope = rememberCoroutineScope()
    val closed by rememberUpdatedState(onClosed)
    val requester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val view = LocalView.current
    var field by remember { mutableStateOf(TextFieldValue(query, TextRange(query.length))) }

    fun fill(value: String) {
        field = TextFieldValue(value, TextRange(value.length))
        onQuery(value)
    }

    LaunchedEffect(active) {
        if (active) {
            progress.animateTo(1f, tween(280, easing = FastOutSlowInEasing))
            reveal.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = 420f))
        } else {
            reveal.animateTo(0f, tween(90))
            progress.animateTo(0f, tween(260, easing = FastOutSlowInEasing))
            closed()
        }
    }
    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        browser.tab.web.clearFocus()
        view.requestFocus()
        delay(16)
        requester.requestFocus()
        keyboard?.show()
    }

    fun select() {
        val text = field.text
        if (text.isEmpty()) return
        val cursor = field.selection.start.coerceIn(0, text.length)
        val current = picked
        val range = if (current != null && cursor in current.min..current.max) {
            picked = null
            TextRange(0, text.length)
        } else {
            var start = cursor
            var end = cursor
            while (start > 0 && !text[start - 1].isWhitespace()) start--
            while (end < text.length && !text[end].isWhitespace()) end++
            TextRange(start, end).also { picked = it }
        }
        field = field.copy(selection = range)
    }

    @Composable
    fun FlyingOrb() {
        val size = browser.orbSize.dp
        Box(
            Modifier.width(size).height(56.dp).onGloballyPositioned { target = it.boundsInRoot().center },
            Alignment.Center
        ) {
            OrbFace(
                browser, browser.shape,
                Modifier
                    .requiredSize(size)
                    .graphicsLayer {
                        if (target != Offset.Zero && origin != Offset.Zero) {
                            translationX = (origin.x - target.x) * (1f - progress.value)
                            translationY = (origin.y - target.y) * (1f - progress.value)
                        } else alpha = 0f
                    }
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, enabled = active) { onGo(field.text) }
            )
        }
    }

    Box(Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(horizontal = 8.dp, vertical = 10.dp), Alignment.BottomCenter) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (!right) FlyingOrb()
            Column(
                Modifier.weight(1f).graphicsLayer {
                    scaleX = reveal.value
                    scaleY = reveal.value
                    alpha = reveal.value.coerceIn(0f, 1f)
                    transformOrigin = TransformOrigin(if (right) 1f else 0f, 1f)
                },
                Arrangement.spacedBy(8.dp)
            ) {
                Surface(Modifier.fillMaxWidth().weight(1f, fill = false).liquidGlass(RoundedCornerShape(24.dp), MaterialTheme.colorScheme.background), shape = RoundedCornerShape(24.dp), color = Color.Transparent) {
                    Box(Modifier.heightIn(max = 300.dp).padding(horizontal = 12.dp)) {
                        Suggestions(browser, field.text, { fill(it) }, onGo)
                    }
                }
                val bubble = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = if (right) 28.dp else 6.dp, bottomEnd = if (right) 6.dp else 28.dp)
                Surface(Modifier.liquidGlass(bubble, MaterialTheme.colorScheme.background), shape = bubble, color = Color.Transparent) {
                    TextField(
                        value = field,
                        onValueChange = {
                            if (it.text != field.text) picked = null
                            field = it
                            Gaze.react(Mood.LISTEN, 1800)
                            onQuery(it.text)
                        },
                        modifier = Modifier.fillMaxWidth().focusRequester(requester).onEnter { onGo(field.text) }.pointerInput(Unit) {
                            var last = 0L
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                val up = waitForUpOrCancellation(PointerEventPass.Initial)
                                if (up != null) {
                                    if (up.uptimeMillis - last < 320) {
                                        last = 0L
                                        scope.launch {
                                            delay(90)
                                            select()
                                        }
                                    } else last = up.uptimeMillis
                                }
                            }
                        },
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
            if (right) FlyingOrb()
        }
    }
}
