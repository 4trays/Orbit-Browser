package com.fourtrays.orbit

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

@Composable
fun BrowserScreen(incoming: String?, onConsumed: () -> Unit) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val state = remember { BrowserState() }
    val web = remember { createWebView(context, state) }
    var deck by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }

    fun closeDeck() {
        deck = false
        focus.clearFocus()
    }

    fun open(input: String) {
        if (input.isBlank()) return
        state.home = false
        web.loadUrl(toUrl(input))
        query = ""
        closeDeck()
    }

    fun back() {
        if (web.canGoBack()) web.goBack() else state.home = true
    }

    fun forward() {
        if (state.home && state.url.isNotEmpty()) state.home = false
        else if (web.canGoForward()) web.goForward()
    }

    fun share() {
        if (state.url.isEmpty()) return
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, state.url)
        context.startActivity(Intent.createChooser(send, null))
    }

    LaunchedEffect(incoming) {
        if (incoming != null) {
            open(incoming)
            onConsumed()
        }
    }

    BackHandler(enabled = deck || !state.home) {
        if (deck) closeDeck() else back()
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        AndroidView(
            factory = { web },
            modifier = Modifier.fillMaxSize().systemBarsPadding().imePadding()
        )

        if (state.home) {
            Column(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .clickable { deck = true }
                    .systemBarsPadding()
                    .padding(32.dp),
                verticalArrangement = Arrangement.Center
            ) {
                Text("orbit", fontSize = 72.sp, fontWeight = FontWeight.Thin, color = MaterialTheme.colorScheme.primary)
                Text("Ketuk orb untuk mulai menjelajah", color = MaterialTheme.colorScheme.onBackground)
            }
        }

        if (deck) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .clickable { closeDeck() }
            )
        }

        AnimatedVisibility(
            visible = deck,
            modifier = Modifier.align(Alignment.TopCenter),
            enter = slideInVertically { -it },
            exit = slideOutVertically { -it }
        ) {
            Surface(
                shape = RoundedCornerShape(bottomStart = 48.dp, bottomEnd = 48.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Column(
                    Modifier.fillMaxWidth().statusBarsPadding().padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    if (!state.home) {
                        Column {
                            Text(state.title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(state.url, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    TextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Cari atau ketik alamat") },
                        singleLine = true,
                        shape = CircleShape,
                        colors = TextFieldDefaults.colors(
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = { open(query) })
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Action(Icons.AutoMirrored.Filled.ArrowBack, "Kembali") { back(); closeDeck() }
                        Action(Icons.AutoMirrored.Filled.ArrowForward, "Maju") { forward(); closeDeck() }
                        Action(Icons.Default.Refresh, "Muat ulang") { web.reload(); closeDeck() }
                        Action(Icons.Default.Home, "Beranda") { state.home = true; closeDeck() }
                        Action(Icons.Default.Share, "Bagikan") { share() }
                    }
                }
            }
        }

        Orb(
            progress = state.progress,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 20.dp),
            onTap = { if (deck) closeDeck() else deck = true },
            onFlick = {
                when (it) {
                    Flick.Left -> back()
                    Flick.Right -> forward()
                    Flick.Up -> web.reload()
                    Flick.Down -> state.home = true
                }
            }
        )
    }
}

@Composable
private fun Action(icon: ImageVector, label: String, onClick: () -> Unit) {
    FilledTonalIconButton(onClick = onClick, modifier = Modifier.size(52.dp)) {
        Icon(icon, contentDescription = label)
    }
}
