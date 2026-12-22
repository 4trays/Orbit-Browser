package com.fourcollective.orbit

import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
fun VoiceSearch(onResult: (String) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val result by rememberUpdatedState(onResult)
    var heard by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Listening...") }
    var level by remember { mutableStateOf(0f) }
    var attempt by remember { mutableStateOf(0) }

    DisposableEffect(attempt) {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            status = "Voice recognition is not available on this device"
            onDispose {}
        } else {
            val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
            fun text(bundle: Bundle?) = bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    status = "Listening..."
                }

                override fun onBeginningOfSpeech() {}

                override fun onRmsChanged(rmsdB: Float) {
                    level = rmsdB.coerceIn(0f, 10f)
                }

                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {
                    status = "Processing..."
                }

                override fun onError(error: Int) {
                    level = 0f
                    status = "Nothing was recognized"
                }

                override fun onResults(results: Bundle?) {
                    val value = text(results)
                    if (value.isNotBlank()) result(value) else status = "Nothing was recognized"
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    heard = text(partialResults)
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            recognizer.startListening(
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            )
            onDispose { recognizer.destroy() }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Voice search") },
        text = {
            Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
                Box(Modifier.size(104.dp), Alignment.Center) {
                    Box(Modifier.size((68 + level * 3.6f).dp).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.25f), CircleShape))
                    Box(Modifier.size(64.dp).background(MaterialTheme.colorScheme.primary, CircleShape), Alignment.Center) {
                        Icon(Icons.Default.Mic, null, tint = MaterialTheme.colorScheme.onPrimary)
                    }
                }
                Text(heard.ifEmpty { status })
            }
        },
        confirmButton = {
            TextButton({
                heard = ""
                status = "Listening..."
                attempt++
            }) { Text("Try again") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } }
    )
}
