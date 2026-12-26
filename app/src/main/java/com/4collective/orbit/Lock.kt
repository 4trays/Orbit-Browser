package com.fourcollective.orbit

import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.foundation.focusable
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.util.Base64
import android.widget.ImageView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import java.security.MessageDigest
import java.security.SecureRandom

object AppLock {
    var kind by mutableStateOf("none")
    var locked by mutableStateOf(false)

    private fun hash(salt: String, secret: String) =
        Base64.encodeToString(MessageDigest.getInstance("SHA-256").digest((salt + secret).toByteArray()), Base64.NO_WRAP)

    fun load(context: Context) {
        kind = context.getSharedPreferences("orbit", 0).getString("lock", "none").orEmpty()
        locked = kind != "none"
        biometric = context.getSharedPreferences("orbit", 0).getBoolean("lockBiometric", false)
    }

    fun set(context: Context, type: String, secret: String) {
        val salt = Base64.encodeToString(ByteArray(16).also { SecureRandom().nextBytes(it) }, Base64.NO_WRAP)
        context.getSharedPreferences("orbit", 0).edit().putString("lock", type).putString("lockSalt", salt).putString("lockHash", hash(salt, secret)).apply()
        kind = type
    }

    var biometric by mutableStateOf(false)

    fun setBiometric(context: Context, value: Boolean) {
        biometric = value
        context.getSharedPreferences("orbit", 0).edit().putBoolean("lockBiometric", value).apply()
    }

    fun available(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 28) return false
        if (Build.VERSION.SDK_INT < 29) return true
        val manager = context.getSystemService(BiometricManager::class.java)
        return if (Build.VERSION.SDK_INT >= 30) manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS
        else manager.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS
    }

    fun authenticate(context: Context, onSuccess: () -> Unit) {
        if (Build.VERSION.SDK_INT < 28) return
        val builder = BiometricPrompt.Builder(context).setTitle("Unlock Orbit Browser")
            .setNegativeButton("Cancel", context.mainExecutor) { _, _ -> }
        if (Build.VERSION.SDK_INT >= 30) builder.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
        builder.build().authenticate(CancellationSignal(), context.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
        })
    }

    fun clear(context: Context) {
        setBiometric(context, false)
        context.getSharedPreferences("orbit", 0).edit().putString("lock", "none").remove("lockSalt").remove("lockHash").apply()
        kind = "none"
    }

    fun until(context: Context) = context.getSharedPreferences("orbit", 0).getLong("lockUntil", 0)

    private var failures = 0

    fun fail(context: Context) {
        if (++failures >= 4) {
            failures = 0
            context.getSharedPreferences("orbit", 0).edit().putLong("lockUntil", System.currentTimeMillis() + 30000).apply()
        }
    }

    fun verify(context: Context, secret: String): Boolean {
        val prefs = context.getSharedPreferences("orbit", 0)
        return hash(prefs.getString("lockSalt", "").orEmpty(), secret) == prefs.getString("lockHash", "")
    }
}

@Composable
fun SecretInput(type: String, error: String, tick: Int = 0, onSecret: (String) -> Unit) {
    val shake = remember { Animatable(0f) }
    LaunchedEffect(tick) {
        if (tick > 0) for (offset in listOf(-22f, 22f, -16f, 16f, -8f, 8f, 0f)) shake.animateTo(offset, tween(45))
    }
    Text(error, Modifier.height(24.dp).offset { IntOffset(shake.value.roundToInt(), 0) }, color = MaterialTheme.colorScheme.error)
    if (type == "pin") PinPad(onSecret) else PatternPad(onSecret)
}

@Composable
private fun PinPad(onSecret: (String) -> Unit) {
    val wide = isLandscape()
    val keySize = if (wide) 52.dp else 68.dp
    val accent = MaterialTheme.colorScheme.primary
    var pin by remember { mutableStateOf("") }
    val requester = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { requester.requestFocus() } }
    fun press(key: String) {
        if (key == "<") pin = pin.dropLast(1)
        else if (pin.length < 4) {
            pin += key
            if (pin.length == 4) {
                val entered = pin
                pin = ""
                onSecret(entered)
            }
        }
    }
    Column(
        Modifier.focusRequester(requester).onKeyEvent {
            val character = it.nativeKeyEvent.unicodeChar.toChar()
            if (it.type != KeyEventType.KeyDown) false
            else if (character.isDigit()) {
                press(character.toString())
                true
            } else if (it.key == Key.Backspace) {
                press("<")
                true
            } else false
        }.focusable(),
        Arrangement.spacedBy(if (wide) 4.dp else 20.dp),
        Alignment.CenterHorizontally
    ) {
    Row(Modifier.height(20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(4) { Box(Modifier.size(14.dp).background(if (it < pin.length) accent else Color.Transparent, CircleShape).border(1.5.dp, accent, CircleShape)) }
    }
    val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "", "0", "<")
    for (row in keys.chunked(3)) Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        row.forEach { key ->
            if (key.isEmpty()) Spacer(Modifier.size(keySize))
            else FilledTonalIconButton({ press(key) }, Modifier.size(keySize)) {
                if (key == "<") Icon(Icons.AutoMirrored.Filled.Backspace, "Delete") else Text(key, style = MaterialTheme.typography.titleLarge)
            }
        }
    }
    }
}

@Composable
private fun PatternPad(onSecret: (String) -> Unit) {
    val line = MaterialTheme.colorScheme.primary
    val idle = MaterialTheme.colorScheme.outline
    var path by remember { mutableStateOf(listOf<Int>()) }
    var finger by remember { mutableStateOf<Offset?>(null) }
    val screenHeight = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp
    val side = if (isLandscape()) minOf(260.dp, screenHeight - 72.dp) else 280.dp
    Canvas(
        Modifier.size(side).pointerInput(Unit) {
            val cell = size.width / 3f
            fun hit(point: Offset): Int? {
                for (i in 0..8) {
                    val center = Offset((i % 3 + 0.5f) * cell, (i / 3 + 0.5f) * cell)
                    if ((point - center).getDistance() < cell * 0.32f) return i
                }
                return null
            }
            detectDragGestures(
                onDragStart = { point -> finger = point; path = listOfNotNull(hit(point)) },
                onDrag = { change, _ ->
                    change.consume()
                    finger = change.position
                    hit(change.position)?.let { if (it !in path) path = path + it }
                },
                onDragEnd = {
                    val result = path.joinToString("-")
                    val enough = path.size >= 4
                    path = emptyList()
                    finger = null
                    if (enough) onSecret(result) else Notice.show("Connect at least 4 dots")
                },
                onDragCancel = { path = emptyList(); finger = null }
            )
        }
    ) {
        val cell = size.width / 3f
        fun center(i: Int) = Offset((i % 3 + 0.5f) * cell, (i / 3 + 0.5f) * cell)
        for (n in 1 until path.size) drawLine(line, center(path[n - 1]), center(path[n]), 10f)
        finger?.let { if (path.isNotEmpty()) drawLine(line, center(path.last()), it, 10f) }
        for (i in 0..8) {
            drawCircle(if (i in path) line else idle, if (i in path) 18f else 12f, center(i))
            if (i in path) drawCircle(line, 34f, center(i), style = Stroke(3f))
        }
    }
}

@Composable
fun LockScreen(onUnlock: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var error by remember { mutableStateOf("") }
    var tick by remember { mutableStateOf(0) }
    var until by remember { mutableStateOf(AppLock.until(context)) }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(until) {
        while (now < until) {
            now = System.currentTimeMillis()
            delay(250)
        }
    }
    val waiting = until > now
    LaunchedEffect(Unit) {
        if (AppLock.biometric && !waiting) AppLock.authenticate(context, onUnlock)
    }
    Surface(Modifier.fillMaxSize()) {
        LockLayout(
            header = {
                AndroidView(
                    factory = { ImageView(it).apply { setImageDrawable(it.packageManager.getApplicationIcon(it.packageName)) } },
                    modifier = Modifier.size(72.dp).clip(RoundedCornerShape(20.dp))
                )
                Text("Orbit Browser", style = MaterialTheme.typography.headlineMedium)
                if (!waiting) Text(if (AppLock.kind == "pin") "Enter your PIN" else "Draw your pattern")
            },
            input = {
                if (waiting) {
                    Text("Too many attempts", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.titleMedium)
                    Text("Try again in ${(until - now + 999) / 1000} seconds", color = MaterialTheme.colorScheme.error)
                } else {
                    if (AppLock.biometric) TextButton({ AppLock.authenticate(context, onUnlock) }) { Text("Use face or fingerprint") }
                    SecretInput(AppLock.kind, error, tick) { secret ->
                        if (AppLock.verify(context, secret)) onUnlock() else {
                            AppLock.fail(context)
                            until = AppLock.until(context)
                            now = System.currentTimeMillis()
                            error = if (AppLock.kind == "pin") "Wrong PIN" else "Wrong pattern"
                            tick++
                        }
                    }
                }
            }
        )
    }
}

@Composable
fun LockFlow(mode: String, onDone: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var first by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf("") }
    var tick by remember { mutableStateOf(0) }
    val type = if (mode == "off") AppLock.kind else mode
    val title = when {
        mode == "off" -> "Confirm to turn off App lock"
        first == null -> if (type == "pin") "Create a 4-digit PIN" else "Draw a new pattern"
        else -> "Confirm your ${if (type == "pin") "PIN" else "pattern"}"
    }
    Surface(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().systemBarsPadding()) {
            TextButton(onDone, Modifier.align(Alignment.TopStart)) { Text("Cancel") }
            LockLayout(
                header = { Text(title, style = MaterialTheme.typography.titleLarge) },
                input = {
                    SecretInput(type, error, tick) { secret ->
                        when {
                            mode == "off" -> if (AppLock.verify(context, secret)) {
                                AppLock.clear(context)
                                Notice.show("App lock turned off")
                                onDone()
                            } else { error = "Incorrect, try again"; tick++ }
                            first == null -> { first = secret; error = "" }
                            first == secret -> {
                                AppLock.set(context, mode, secret)
                                Notice.show("App lock turned on")
                                onDone()
                            }
                            else -> { first = null; error = "Entries did not match, start again"; tick++ }
                        }
                    }
                }
            )
        }
    }
}

@Composable
private fun LockLayout(header: @Composable ColumnScope.() -> Unit, input: @Composable ColumnScope.() -> Unit) {
    if (isLandscape()) Row(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally, content = header)
        Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(4.dp, Alignment.CenterVertically), Alignment.CenterHorizontally, content = input)
    } else Column(Modifier.fillMaxSize().systemBarsPadding(), Arrangement.spacedBy(20.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        header()
        input()
    }
}
