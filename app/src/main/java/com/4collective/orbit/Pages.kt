package com.fourcollective.orbit

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.URL
import java.net.URLEncoder

@Composable
fun Suggestions(browser: Browser, query: String, onFill: (String) -> Unit, onPick: (String) -> Unit) {
    var online by remember { mutableStateOf(emptyList<String>()) }
    LaunchedEffect(query) {
        if (query.isBlank()) {
            online = emptyList()
            return@LaunchedEffect
        }
        delay(200)
        online = withContext(Dispatchers.IO) {
            runCatching {
                val link = "https://suggestqueries.google.com/complete/search?client=firefox&ie=utf-8&oe=utf-8&q=" + URLEncoder.encode(query, "UTF-8")
                val array = JSONArray(URL(link).readText()).getJSONArray(1)
                List(array.length()) { array.getString(it) }
            }.getOrDefault(emptyList())
        }
    }
    val saved = browser.searches.filter { it.contains(query, true) }.take(if (query.isBlank()) 8 else 3)
    LazyColumn {
        items(saved) { Suggestion(it, Icons.Default.History, Icons.Default.Close, { browser.forget(it) }) { onPick(it) } }
        items(online.filter { it !in saved }.take(8)) { Suggestion(it, Icons.Default.Search, Icons.Default.NorthWest, { onFill(it) }) { onPick(it) } }
    }
}

@Composable
private fun Suggestion(text: String, lead: ImageVector, tail: ImageVector, onTail: () -> Unit, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        Icon(lead, null)
        Text(text, Modifier.weight(1f).padding(horizontal = 12.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        IconButton(onTail) { Icon(tail, null) }
    }
}

@Composable
fun HomePicker(browser: Browser) {
    var custom by remember { mutableStateOf(engines.none { it.second == browser.homepage }) }
    var url by remember { mutableStateOf(browser.homepage) }
    val index = engines.indexOfFirst { it.second == browser.homepage }
    Choice("Home", engines.map { it.first } + "Custom URL", if (custom || index < 0) engines.size else index) {
        custom = it == engines.size
        if (!custom) browser.saveHome(engines[it].second)
    }
    if (custom) {
        OutlinedTextField(url, { url = it }, Modifier.fillMaxWidth(), label = { Text("Homepage URL") }, singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { browser.saveHome(url) }))
        TextButton({ browser.saveHome(url) }) { Text("Save homepage") }
    }
}

@Composable
fun OrbSettings(browser: Browser) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) {
        if (it != null) browser.setOrbImage(it)
    }
    Choice("Orb style", orbShapes, browser.shape, { OrbPreview(browser, it, null) }) {
        if (it == 5) picker.launch("image/*") else browser.style(it, browser.loader)
    }
    Choice("Orb loading style", orbLoaders, browser.loader, { OrbPreview(browser, browser.shape, it) }) { browser.style(browser.shape, it) }
}

@Composable
fun Choice(label: String, options: List<String>, selected: Int, preview: (@Composable (Int) -> Unit)? = null, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(Modifier.padding(vertical = 4.dp)) {
        Surface({ open = true }, Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainerHighest, shape = RoundedCornerShape(6.dp)) {
            Row(Modifier.height(64.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                if (preview != null) {
                    preview(selected)
                    Spacer(Modifier.width(14.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    Text(options[selected])
                }
                Icon(Icons.Default.ArrowDropDown, null)
            }
        }
        DropdownMenu(open, { open = false }, Modifier.fillMaxWidth(0.85f)) {
            options.forEachIndexed { i, name ->
                DropdownMenuItem(
                    text = { Text(name) },
                    onClick = { open = false; onPick(i) },
                    leadingIcon = if (preview != null) { { preview(i) } } else null,
                    trailingIcon = if (i == selected) { { Icon(Icons.Default.Check, null) } } else null
                )
            }
        }
    }
}

@Composable
fun Page(title: String, onBack: () -> Unit, action: @Composable () -> Unit = {}, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                Text(title, Modifier.weight(1f).padding(12.dp), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                action()
            }
        content()
    }
}

@Composable
fun DownloadsPage(browser: Browser, onBack: () -> Unit) {
    val context = LocalContext.current
    remember { Downloads.load(context) }
    Page("Downloads", onBack) {
        val (finished, active) = Downloads.jobs.partition { it.state == State.DONE }
        if (Downloads.jobs.isEmpty()) Text("No downloads yet", Modifier.padding(12.dp))
        LazyColumn {
            item {
                if (active.isNotEmpty()) Group("In progress") { active.forEach { job -> key(job.id) { DownloadRow(job) {} } } }
                if (finished.isNotEmpty()) Group("Completed") { finished.forEach { job -> key(job.id) { DownloadRow(job) { browser.preview = job } } } }
            }
        }
    }
}

@Composable
private fun DownloadRow(job: Job, onOpen: () -> Unit) {
    val context = LocalContext.current
    val running = job.state == State.RUNNING
    val size = Formatter.formatFileSize(context, job.done)
    val percent = if (job.percent >= 0) " · ${job.percent}%" else ""
    val status = when (job.state) {
        State.RUNNING -> "Downloading $size$percent"
        State.PAUSED -> "Paused $size$percent"
        State.FAILED -> job.error.ifEmpty { "Failed" }
        State.DONE -> size
    }
    val icon = when {
        job.mime.startsWith("video") || job.stream -> Icons.Default.Movie
        job.mime.startsWith("image") -> Icons.Default.Image
        job.mime.startsWith("audio") -> Icons.Default.MusicNote
        else -> Icons.Default.InsertDriveFile
    }
    Column(Modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(6.dp))) {
        Item(icon, Color(0xFF93C5FD), job.name, status, onOpen) {
            if (job.state == State.DONE) IconButton({ DownloadService.delete(context, job) }) { Icon(Icons.Default.Delete, "Delete") }
            else {
                IconButton({ DownloadService.send(context, if (running) "pause" else "resume", job.id) }) {
                    Icon(if (running) Icons.Default.Pause else Icons.Default.PlayArrow, if (running) "Pause" else "Resume")
                }
                IconButton({ DownloadService.send(context, "cancel", job.id) }) { Icon(Icons.Default.Close, "Cancel") }
            }
        }
        if (job.state != State.DONE) {
            val bar = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 12.dp)
            if (job.percent >= 0) LinearProgressIndicator({ job.percent / 100f }, bar)
            else if (running) LinearProgressIndicator(bar)
        }
    }
}
