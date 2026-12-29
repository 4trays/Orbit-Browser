package com.fourcollective.orbit

import android.os.Handler
import android.os.Looper
import androidx.compose.animation.*
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

object Notice {
    var message by mutableStateOf("")
    var id by mutableStateOf(0)

    fun show(text: String) {
        Handler(Looper.getMainLooper()).post {
            message = text
            id++
        }
    }
}

@Composable
fun NoticeHost(browser: Browser) {
    var text by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Notice.id) {
        if (Notice.id == 0) return@LaunchedEffect
        text = Notice.message
        visible = true
        delay(2600)
        visible = false
    }
    Box(Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp), Alignment.TopEnd) {
        AnimatedVisibility(
            visible,
            enter = expandHorizontally(spring(dampingRatio = 0.85f, stiffness = 380f), Alignment.End) + fadeIn() + slideInHorizontally { it / 3 },
            exit = shrinkHorizontally(spring(stiffness = 500f), Alignment.End) + fadeOut() + slideOutHorizontally { it / 3 }
        ) {
            Surface(Modifier.widthIn(max = 320.dp).liquidGlass(CircleShape, MaterialTheme.colorScheme.background), shape = CircleShape, color = androidx.compose.ui.graphics.Color.Transparent) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(Modifier.size(8.dp), shape = CircleShape, color = MaterialTheme.colorScheme.primary) {}
                    Text(text, Modifier.padding(start = 10.dp), fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
