package com.fourcollective.orbit

import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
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
    Choice("Beranda", engines.map { it.first } + "URL kustom", if (custom || index < 0) engines.size else index) {
        custom = it == engines.size
        if (!custom) browser.saveHome(engines[it].second)
    }
    if (custom) {
        OutlinedTextField(url, { url = it }, Modifier.fillMaxWidth(), label = { Text("URL beranda") }, singleLine = true)
        TextButton({ browser.saveHome(url) }) { Text("Simpan beranda") }
    }
}

@Composable
fun BanList(browser: Browser) {
    var open by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    TextButton({ open = !open }) { Text("Situs diblokir (${browser.banned.size})") }
    if (!open) return
    OutlinedTextField(input, { input = it }, Modifier.fillMaxWidth(), label = { Text("contoh.com") }, singleLine = true)
    Row {
        TextButton({ browser.ban(input); input = "" }) { Text("Blokir") }
        TextButton({ browser.ban(browser.tab.url) }) { Text("Blokir situs ini") }
    }
    browser.banned.toList().forEach { host ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(host, Modifier.weight(1f))
            IconButton({ browser.unban(host) }) { Icon(Icons.Default.Close, "Buka blokir") }
        }
    }
}

@Composable
fun OrbSettings(browser: Browser) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) {
        if (it != null) browser.setOrbImage(it)
    }
    Choice("Bentuk orb", orbShapes, browser.shape, { OrbPreview(browser, it, null) }) {
        if (it == 5) picker.launch("image/*") else browser.style(it, browser.loader)
    }
    Choice("Loading orb", orbLoaders, browser.loader, { OrbPreview(browser, browser.shape, it) }) { browser.style(browser.shape, it) }
}

@Composable
private fun Choice(label: String, options: List<String>, selected: Int, preview: (@Composable (Int) -> Unit)? = null, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(Modifier.padding(vertical = 4.dp)) {
        OutlinedCard({ open = true }, Modifier.fillMaxWidth()) {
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
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.systemBarsPadding().padding(horizontal = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Kembali") }
                Text(title, Modifier.weight(1f).padding(12.dp), style = MaterialTheme.typography.titleLarge)
                action()
            }
            content()
        }
    }
}

@Composable
fun TabsPage(browser: Browser, onBack: () -> Unit) {
    val groups = browser.tabs.map { it.group }.filter { it.isNotEmpty() }.distinct()
    val bounds = remember { mutableMapOf<Tab, Rect>() }
    var dragged by remember { mutableStateOf<Tab?>(null) }
    var shift by remember { mutableStateOf(Offset.Zero) }
    var finger by remember { mutableStateOf(Offset.Zero) }

    fun drop() {
        val item = dragged
        val target = browser.tabs.firstOrNull { it != item && bounds[it]?.contains(finger) == true }
        if (item != null && target != null) {
            if (target.group.isEmpty()) target.group = generateSequence(1) { it + 1 }.map { "Grup $it" }.first { it !in groups }
            item.group = target.group
        }
        dragged = null
        shift = Offset.Zero
    }

    Page("${browser.tabs.size} tab", onBack, {
        Button({ browser.newTab(); onBack() }) {
            Icon(Icons.Default.AddToPhotos, null)
            Text("  Tab baru")
        }
    }) {
        LazyVerticalGrid(GridCells.Fixed(2), Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            (groups + "").forEach { group ->
                val members = browser.tabs.filter { it.group == group }
                if (groups.isNotEmpty() && members.isNotEmpty()) item(span = { GridItemSpan(2) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(group.ifEmpty { "Tanpa grup" }, Modifier.weight(1f), color = MaterialTheme.colorScheme.primary)
                        if (group.isNotEmpty()) TextButton({ members.forEach { browser.close(it) } }) { Text("Tutup grup") }
                    }
                }
                items(members) { item ->
                    DisposableEffect(item) { onDispose { bounds.remove(item) } }
                    Box(
                        Modifier
                            .zIndex(if (dragged == item) 1f else 0f)
                            .onGloballyPositioned { bounds[item] = it.boundsInRoot() }
                            .graphicsLayer {
                                if (dragged == item) {
                                    translationX = shift.x
                                    translationY = shift.y
                                    alpha = 0.85f
                                }
                            }
                            .pointerInput(item) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        dragged = item
                                        finger = (bounds[item]?.topLeft ?: Offset.Zero) + it
                                    },
                                    onDrag = { change, amount ->
                                        change.consume()
                                        shift += amount
                                        finger += amount
                                    },
                                    onDragEnd = { drop() },
                                    onDragCancel = { dragged = null; shift = Offset.Zero }
                                )
                            }
                    ) { TabCard(browser, item, groups, onBack) }
                }
            }
        }
    }
}

@Composable
private fun TabCard(browser: Browser, item: Tab, groups: List<String>, onBack: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val active = item == browser.tab
    Card(
        onClick = { browser.index = browser.tabs.indexOf(item); onBack() },
        border = if (active) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(item.title.ifBlank { "Tab baru" }, Modifier.weight(1f).padding(start = 10.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Box {
                IconButton({ menu = true }, Modifier.size(32.dp)) { Icon(Icons.Default.MoreVert, "Grup") }
                DropdownMenu(menu, { menu = false }) {
                    groups.filter { it != item.group }.forEach { name ->
                        DropdownMenuItem({ Text("Pindah ke $name") }, { item.group = name; menu = false })
                    }
                    DropdownMenuItem({ Text("Grup baru") }, {
                        item.group = generateSequence(1) { it + 1 }.map { "Grup $it" }.first { it !in groups }
                        menu = false
                    })
                    if (item.group.isNotEmpty()) DropdownMenuItem({ Text("Keluarkan dari grup") }, { item.group = ""; menu = false })
                }
            }
            IconButton({ browser.close(item) }, Modifier.size(32.dp)) { Icon(Icons.Default.Close, "Tutup") }
        }
        Box(Modifier.fillMaxWidth().height(200.dp).background(MaterialTheme.colorScheme.surface), Alignment.Center) {
            val shot = item.shot
            if (shot != null) Image(shot, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
            else Text(pretty(item.url), Modifier.padding(8.dp), maxLines = 3)
        }
    }
}

@Composable
fun DownloadsPage(onBack: () -> Unit) {
    val context = LocalContext.current
    remember { Downloads.load(context) }
    var preview by remember { mutableStateOf<Job?>(null) }
    preview?.let {
        Preview(Uri.parse(it.uri), it.name, it.mime) { preview = null }
        return
    }
    Page("Unduhan", onBack) {
        if (Downloads.jobs.isEmpty()) Text("Belum ada unduhan", Modifier.padding(12.dp))
        LazyColumn {
            items(Downloads.jobs.toList(), key = { it.id }) { job ->
                ListItem(
                    headlineContent = { Text(job.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                    supportingContent = {
                        Column {
                            val size = Formatter.formatFileSize(context, job.done)
                            val percent = if (job.percent >= 0) " (${job.percent}%)" else ""
                            Text(when (job.state) {
                                State.RUNNING -> "Mengunduh $size$percent"
                                State.PAUSED -> "Dijeda $size$percent"
                                State.FAILED -> job.error.ifEmpty { "Gagal" }
                                State.DONE -> size
                            })
                            if (job.state != State.DONE && job.percent >= 0) LinearProgressIndicator({ job.percent / 100f }, Modifier.fillMaxWidth())
                            else if (job.state == State.RUNNING) LinearProgressIndicator(Modifier.fillMaxWidth())
                        }
                    },
                    trailingContent = {
                        Row {
                            if (job.state == State.DONE) IconButton({ DownloadService.delete(context, job) }) { Icon(Icons.Default.Delete, "Hapus") }
                            else {
                                val running = job.state == State.RUNNING
                                IconButton({ DownloadService.send(context, if (running) "pause" else "resume", job.id) }) {
                                    Icon(if (running) Icons.Default.Pause else Icons.Default.PlayArrow, if (running) "Jeda" else "Lanjut")
                                }
                                IconButton({ DownloadService.send(context, "cancel", job.id) }) { Icon(Icons.Default.Close, "Batal") }
                            }
                        }
                    },
                    modifier = Modifier.clickable { if (job.state == State.DONE) preview = job }
                )
            }
        }
    }
}
