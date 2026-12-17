package com.fourcollective.orbit

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex

private val colors = listOf(Color(0xFF8AB4F8), Color(0xFFF28B82), Color(0xFFFDD663), Color(0xFF81C995), Color(0xFFD7AEFB), Color(0xFF78D9EC))
private fun tint(group: String) = colors[(group.hashCode() and 0x7FFFFFFF) % colors.size]

@Composable
fun TabsPage(browser: Browser, onExit: () -> Unit, onBack: () -> Unit) {
    var opened by remember { mutableStateOf("") }
    val bounds = remember { mutableMapOf<Any, Rect>() }
    var dragged by remember { mutableStateOf<Tab?>(null) }
    var shift by remember { mutableStateOf(Offset.Zero) }
    var finger by remember { mutableStateOf(Offset.Zero) }
    val groups = browser.tabs.map { it.group }.filter { it.isNotEmpty() }.distinct()
    if (opened !in groups) opened = ""
    BackHandler(enabled = opened.isNotEmpty()) { opened = "" }

    fun fresh() = generateSequence(1) { it + 1 }.map { "Grup $it" }.first { it !in groups }

    fun drop() {
        val item = dragged
        val target = bounds.entries.firstOrNull { it.key != item && it.value.contains(finger) }?.key
        if (item != null && target is String) item.group = target
        if (item != null && target is Tab) {
            if (target.group.isEmpty()) target.group = fresh()
            item.group = target.group
        }
        dragged = null
        shift = Offset.Zero
    }

    val entries: List<Any> = if (opened.isNotEmpty()) browser.tabs.filter { it.group == opened }
    else (groups + browser.tabs.filter { it.group.isEmpty() }).sortedByDescending { entry ->
        if (entry is Tab) entry.pinned else browser.tabs.any { it.group == entry && it.pinned }
    }

    Page(opened.ifEmpty { "${browser.tabs.size} tab" }, { if (opened.isEmpty()) onExit() else opened = "" }, {
        FilledTonalButton({
            val tab = browser.newTab()
            tab.group = opened
            onBack()
        }) {
            Icon(Icons.Default.AddToPhotos, null)
            Text("  Tab baru")
        }
    }) {
        LazyVerticalGrid(GridCells.Fixed(2), Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(entries) { entry ->
                DisposableEffect(entry) { onDispose { bounds.remove(entry) } }
                Box(
                    Modifier
                        .zIndex(if (dragged == entry) 1f else 0f)
                        .onGloballyPositioned { bounds[entry] = it.boundsInRoot() }
                        .graphicsLayer {
                            if (dragged == entry) {
                                translationX = shift.x
                                translationY = shift.y
                                alpha = 0.85f
                            }
                        }
                        .pointerInput(entry) {
                            if (entry is Tab) detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    dragged = entry
                                    finger = (bounds[entry]?.topLeft ?: Offset.Zero) + it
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
                ) {
                    if (entry is Tab) TabCard(browser, entry, groups, { fresh() }, onBack)
                    else GroupCard(browser, entry as String) { opened = entry }
                }
            }
        }
    }
}

@Composable
private fun Frame(title: String, color: Color?, pinned: Boolean, muted: Boolean, onClick: () -> Unit, onClose: () -> Unit, menu: @Composable (() -> Unit) -> Unit, body: @Composable () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Card(onClick = onClick, border = color?.let { BorderStroke(2.dp, it) }, shape = RoundedCornerShape(18.dp)) {
        Row(Modifier.padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (pinned) Icon(Icons.Default.PushPin, null, Modifier.size(14.dp))
            if (muted) Icon(Icons.Default.VolumeOff, null, Modifier.size(14.dp))
            Text(title, Modifier.weight(1f).padding(start = 4.dp), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Box {
                IconButton({ open = true }, Modifier.size(32.dp)) { Icon(Icons.Default.MoreVert, "Menu") }
                DropdownMenu(open, { open = false }) { menu { open = false } }
            }
            IconButton(onClose, Modifier.size(32.dp)) { Icon(Icons.Default.Close, "Tutup") }
        }
        Box(Modifier.fillMaxWidth().height(200.dp).background(MaterialTheme.colorScheme.surface), Alignment.Center) { body() }
    }
}

@Composable
private fun Option(label: String, onClick: () -> Unit) = DropdownMenuItem({ Text(label) }, onClick)

@Composable
private fun Shot(tab: Tab, modifier: Modifier) {
    val shot = tab.shot
    Box(modifier, Alignment.Center) {
        if (shot != null) Image(shot, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
        else Text(pretty(tab.url), Modifier.padding(4.dp), style = MaterialTheme.typography.labelSmall, maxLines = 3)
    }
}

@Composable
private fun TabCard(browser: Browser, item: Tab, groups: List<String>, fresh: () -> String, onBack: () -> Unit) {
    Frame(
        item.title.ifBlank { "Tab baru" }, if (item == browser.tab) MaterialTheme.colorScheme.primary else null, item.pinned, item.muted,
        onClick = { browser.index = browser.tabs.indexOf(item); onBack() },
        onClose = { browser.close(item) },
        menu = { done ->
            Option("Salin URL") { browser.copy(item.url); done() }
            Option(if (item.pinned) "Lepas pin" else "Pin tab") { item.pinned = !item.pinned; done() }
            Option(if (item.muted) "Suarakan tab" else "Bisukan tab") { browser.mute(item, !item.muted); done() }
            groups.filter { it != item.group }.forEach { name -> Option("Pindah ke $name") { item.group = name; done() } }
            Option("Grup baru") { item.group = fresh(); done() }
            if (item.group.isNotEmpty()) Option("Keluarkan dari grup") { item.group = ""; done() }
        }
    ) { Shot(item, Modifier.fillMaxSize()) }
}

@Composable
private fun GroupCard(browser: Browser, group: String, onOpen: () -> Unit) {
    val members = browser.tabs.filter { it.group == group }
    val pinned = members.any { it.pinned }
    val muted = members.isNotEmpty() && members.all { it.muted }
    Frame(
        "$group · ${members.size}", tint(group), pinned, muted,
        onClick = onOpen,
        onClose = { members.forEach { browser.close(it) } },
        menu = { done ->
            Option(if (pinned) "Lepas pin grup" else "Pin grup") { members.forEach { it.pinned = !pinned }; done() }
            Option(if (muted) "Suarakan grup" else "Bisukan grup") { members.forEach { browser.mute(it, !muted) }; done() }
            Option("Salin semua URL") { browser.copy(members.joinToString("\n") { it.url }); done() }
            Option("Pisahkan grup") { members.forEach { it.group = "" }; done() }
        }
    ) {
        Column(Modifier.padding(4.dp), Arrangement.spacedBy(4.dp)) {
            for (row in 0..1) Row(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                for (column in 0..1) {
                    val member = members.getOrNull(row * 2 + column)
                    if (member != null) Shot(member, Modifier.weight(1f).fillMaxHeight().background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(8.dp)))
                    else Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}
