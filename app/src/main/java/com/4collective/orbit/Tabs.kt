package com.fourcollective.orbit

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.*
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.ui.graphics.TransformOrigin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
    var shownGroup by remember { mutableStateOf("") }
    var renaming by remember { mutableStateOf<String?>(null) }
    if (opened.isNotEmpty()) shownGroup = opened
    var origin by remember { mutableStateOf(TransformOrigin.Center) }
    var container by remember { mutableStateOf(Rect.Zero) }
    var selected by remember { mutableStateOf<Tab?>(null) }
    val scope = rememberCoroutineScope()
    val bounds = remember { mutableMapOf<Any, Rect>() }
    var dragged by remember { mutableStateOf<Tab?>(null) }
    var shift by remember { mutableStateOf(Offset.Zero) }
    var finger by remember { mutableStateOf(Offset.Zero) }
    val groups = browser.tabs.map { it.group }.filter { it.isNotEmpty() }.distinct()
    if (opened !in groups) opened = ""
    BackHandler(enabled = opened.isNotEmpty()) { opened = "" }

    fun fresh() = generateSequence(1) { it + 1 }.map { "Group $it" }.first { it !in groups }

    fun pick(tab: Tab) {
        scope.launch {
            selected = tab
            delay(200)
            browser.index = browser.tabs.indexOf(tab)
            onBack()
        }
    }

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

    val entries: List<Any> = (groups + browser.tabs.filter { it.group.isEmpty() }).sortedByDescending { entry ->
        if (entry is Tab) entry.pinned else browser.tabs.any { it.group == entry && it.pinned }
    }

    Box(Modifier.fillMaxSize().onGloballyPositioned { container = it.boundsInRoot() }) {
        Page("${browser.tabs.size} tabs", onExit, {
            FilledTonalButton({ browser.newTab() }) {
                Icon(Icons.Default.AddToPhotos, null)
                Text("  New tab")
            }
        }) {
            LazyVerticalGrid(GridCells.Adaptive(160.dp), Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(entries, key = { if (it is Tab) System.identityHashCode(it) else it }) { entry ->
                    DisposableEffect(entry) { onDispose { bounds.remove(entry) } }
                    Box(
                        Modifier
                            .animateItem()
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
                        if (entry is Tab) TabCard(browser, entry, groups, { fresh() }, selected) { pick(entry) }
                        else GroupCard(browser, entry as String, { renaming = entry }) {
                            bounds[entry]?.let { origin = TransformOrigin((it.center.x - container.left) / container.width, (it.center.y - container.top) / container.height) }
                            opened = entry
                        }
                    }
                }
            }
        }

        renaming?.let { old ->
            var name by remember(old) { mutableStateOf(old) }
            AlertDialog(
                onDismissRequest = { renaming = null },
                title = { Text("Rename group") },
                text = { OutlinedTextField(name, { name = it }, singleLine = true) },
                confirmButton = {
                    TextButton({
                        val value = name.trim()
                        when {
                            value.isEmpty() || value == "Tutorial" -> Notice.show("Enter a valid group name")
                            value != old && value in groups -> Notice.show("A group with this name already exists")
                            else -> {
                                browser.tabs.filter { it.group == old }.forEach { it.group = value }
                                if (opened == old) opened = value
                                if (shownGroup == old) shownGroup = value
                                renaming = null
                            }
                        }
                    }) { Text("Save") }
                },
                dismissButton = { TextButton({ renaming = null }) { Text("Cancel") } }
            )
        }

        AnimatedVisibility(
            opened.isNotEmpty(),
            enter = fadeIn(tween(200)) + scaleIn(tween(320, easing = FastOutSlowInEasing), 0.3f, origin),
            exit = fadeOut(tween(180)) + scaleOut(tween(260, easing = FastOutSlowInEasing), 0.3f, origin)
        ) {
            val members = browser.tabs.filter { it.group == shownGroup }
            var menu by remember { mutableStateOf(false) }
            Surface(Modifier.fillMaxSize().padding(top = 8.dp), shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 12.dp) {
                Column(Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton({ opened = "" }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                        Box(Modifier.size(12.dp).background(tint(shownGroup), CircleShape))
                        Text("$shownGroup · ${members.size} tabs", Modifier.weight(1f).padding(start = 10.dp), style = MaterialTheme.typography.titleMedium)
                        IconButton({ browser.newTab().group = shownGroup }) { Icon(Icons.Default.Add, "New tab in group") }
                        Box {
                            IconButton({ menu = true }) { Icon(Icons.Default.MoreVert, "Menu") }
                            DropdownMenu(menu, { menu = false }) { GroupOptions(browser, members, { renaming = shownGroup }) { menu = false } }
                        }
                    }
                    LazyVerticalGrid(GridCells.Adaptive(160.dp), Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(members, key = { System.identityHashCode(it) }) { TabCard(browser, it, groups, { fresh() }, selected) { pick(it) } }
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupOptions(browser: Browser, members: List<Tab>, onRename: () -> Unit, done: () -> Unit) {
    val pinned = members.any { it.pinned }
    val muted = members.isNotEmpty() && members.all { it.muted }
    Option("Rename group") { onRename(); done() }
    Option(if (pinned) "Unpin group" else "Pin group") { members.forEach { it.pinned = !pinned }; done() }
    Option(if (muted) "Unmute group" else "Mute group") { members.forEach { browser.mute(it, !muted) }; done() }
    Option("Copy all URLs") { browser.copy(members.joinToString("\n") { it.url }); done() }
    Option("Ungroup") { members.forEach { it.group = "" }; done() }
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
            IconButton(onClose, Modifier.size(32.dp)) { Icon(Icons.Default.Close, "Close") }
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
private fun TabCard(browser: Browser, item: Tab, groups: List<String>, fresh: () -> String, selected: Tab?, onPick: () -> Unit) {
    val scale by animateFloatAsState(if (selected == item) 1.07f else 1f, tween(200), label = "scale")
    val fade by animateFloatAsState(if (selected != null && selected != item) 0.3f else 1f, tween(200), label = "fade")
    Box(Modifier.graphicsLayer { scaleX = scale; scaleY = scale; alpha = fade }) { Frame(
        item.title.ifBlank { "New tab" }, if (item == browser.tab) MaterialTheme.colorScheme.primary else null, item.pinned, item.muted,
        onClick = onPick,
        onClose = { browser.close(item) },
        menu = { done ->
            Option("Copy URL") { browser.copy(item.url); done() }
            Option(if (item.pinned) "Unpin tab" else "Pin tab") { item.pinned = !item.pinned; done() }
            Option(if (item.muted) "Unmute tab" else "Mute tab") { browser.mute(item, !item.muted); done() }
            groups.filter { it != item.group }.forEach { name -> Option("Move to $name") { item.group = name; done() } }
            Option("New group") { item.group = fresh(); done() }
            if (item.group.isNotEmpty()) Option("Remove from group") { item.group = ""; done() }
        }
    ) { Shot(item, Modifier.fillMaxSize()) } }
}

@Composable
private fun GroupCard(browser: Browser, group: String, onRename: () -> Unit, onOpen: () -> Unit) {
    val members = browser.tabs.filter { it.group == group }
    val pinned = members.any { it.pinned }
    val muted = members.isNotEmpty() && members.all { it.muted }
    Frame(
        "$group · ${members.size}", tint(group), pinned, muted,
        onClick = onOpen,
        onClose = { members.forEach { browser.close(it) } },
        menu = { done -> GroupOptions(browser, members, onRename, done) }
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
