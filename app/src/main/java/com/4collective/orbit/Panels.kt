package com.fourcollective.orbit

import androidx.compose.animation.animateContentSize
import androidx.compose.ui.platform.LocalConfiguration
import android.content.res.Configuration
import android.net.TrafficStats
import android.os.Environment
import android.os.StatFs
import android.net.Uri
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

@Composable
fun NetworkCards() {
    val context = LocalContext.current
    var down by remember { mutableStateOf(0L) }
    var up by remember { mutableStateOf(0L) }
    LaunchedEffect(Unit) {
        var rx = TrafficStats.getTotalRxBytes()
        var tx = TrafficStats.getTotalTxBytes()
        while (true) {
            delay(1000)
            val newRx = TrafficStats.getTotalRxBytes()
            val newTx = TrafficStats.getTotalTxBytes()
            down = newRx - rx
            up = newTx - tx
            rx = newRx
            tx = newTx
        }
    }
    fun speed(bytes: Long) = Formatter.formatShortFileSize(context, bytes) + "/s"
    val storage = remember { StatFs(Environment.getDataDirectory().path) }
    val total = storage.totalBytes
    val free = storage.availableBytes
    fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes)
    Surface(Modifier.fillMaxWidth().glassRim(RoundedCornerShape(28.dp)), shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(14.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Stat(Icons.Default.ArrowDownward, Color(0xFF86EFAC), "Download", speed(down), Modifier.weight(1f))
                Stat(Icons.Default.ArrowUpward, Color(0xFF93C5FD), "Upload", speed(up), Modifier.weight(1f))
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    Text("Storage ${size(total)}", style = MaterialTheme.typography.labelMedium)
                    Text("${size(free)} free", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
                LinearProgressIndicator({ 1f - free.toFloat() / total }, Modifier.fillMaxWidth().height(8.dp))
            }
        }
    }
}

@Composable
private fun Stat(icon: ImageVector, tint: Color, label: String, value: String, modifier: Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(36.dp).background(tint, CircleShape), Alignment.Center) { Icon(icon, null, tint = Color(0xFF10131A)) }
        Column(Modifier.padding(start = 10.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleMedium, maxLines = 1)
        }
    }
}

@Composable
fun UrlCard(url: String, onCopy: (String) -> Unit, onGo: (String) -> Unit) {
    var text by remember(url) { mutableStateOf(url) }
    TextField(
        text, { text = it }, Modifier.fillMaxWidth().onEnter { onGo(text) },
        placeholder = { Text("Search or enter address") },
        leadingIcon = { Icon(Icons.Default.Public, null) },
        trailingIcon = { IconButton({ onCopy(text) }) { Icon(Icons.Default.ContentCopy, "Copy URL") } },
        singleLine = true,
        shape = RoundedCornerShape(28.dp),
        colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
        keyboardActions = KeyboardActions(onGo = { onGo(text) })
    )
}

@Composable
fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    Text(title, Modifier.padding(start = 12.dp, top = 16.dp, bottom = 8.dp), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
    Column(Modifier, Arrangement.spacedBy(6.dp), content = content)
}

@Composable
fun Item(icon: ImageVector, tint: Color, title: String, subtitle: String, onClick: () -> Unit, trailing: @Composable () -> Unit = {}) {
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Surface(onClick, Modifier.fillMaxWidth().pressScale(source).glassRim(RoundedCornerShape(14.dp)), interactionSource = source, shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).background(tint, CircleShape), Alignment.Center) { Icon(icon, null, tint = Color(0xFF10131A)) }
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            trailing()
        }
    }
}

private val settingsScroll = LazyListState()

@Composable
fun SettingsList(browser: Browser, onHistory: () -> Unit, onBanned: () -> Unit, onLogins: () -> Unit, onLock: (Int) -> Unit, onClear: () -> Unit) {
    val only = if (isLandscape()) browser.category else -1
    LazyColumn(state = settingsScroll) {
        item {
            if (only < 0) Text("Settings", Modifier.padding(start = 12.dp), style = MaterialTheme.typography.headlineMedium)
            if (only < 0 || only == 0) Group("Browsing") {
                HomePicker(browser)
                Item(Icons.Default.MyLocation, Color(0xFFFCA5A5), "Fake GPS", if (browser.gpsOn) "On: ${"%.4f, %.4f".format(browser.gpsLat, browser.gpsLon)}" else "Off", { browser.showGps = true })
                Item(Icons.Default.Crop, Color(0xFF86EFAC), "Refresh area", "Where pull to refresh can start", { browser.editArea = "refresh" })
                Item(Icons.Default.DesktopWindows, Color(0xFF93C5FD), "Desktop mode", "Request desktop sites", { browser.toggle(!browser.desktop, browser.offline) }) {
                    Switch(browser.desktop, { browser.toggle(it, browser.offline) })
                }
                Item(Icons.Default.Storage, Color(0xFF86EFAC), "Prefer cache", "Show saved pages when offline", { browser.toggle(browser.desktop, !browser.offline) }) {
                    Switch(browser.offline, { browser.toggle(browser.desktop, it) })
                }
            }
            if (only < 0 || only == 1) Group("Appearance") {
                Choice("Orb position", listOf("Middle right (default)", "Middle left"), browser.orbSide) { browser.moveOrb(it) }
                OrbSettings(browser)
                Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Text("Orb size: ${browser.orbSize}")
                        Slider(browser.orbSize.toFloat(), { browser.resize(it.toInt()) }, valueRange = 44f..92f, steps = 3)
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                            listOf("44", "56", "68", "80", "92").forEach { Text(it, style = MaterialTheme.typography.labelSmall) }
                        }
                    }
                }
                ThemePicker(browser)
                GlassSettings(browser)
            }
            if (only < 0 || only == 2) Group("Privacy") {
                Choice("App lock", listOf("Off", "PIN", "Pattern"), listOf("none", "pin", "pattern").indexOf(AppLock.kind).coerceAtLeast(0)) { onLock(it) }
                Item(Icons.Default.Block, Color(0xFFFCA5A5), "Site blocker", "${browser.banned.size} sites", onBanned)
                Item(Icons.Default.Key, Color(0xFFA5B4FC), "Login data", "${browser.logins.size} sites", onLogins)
                Item(Icons.Default.History, Color(0xFFFCD34D), "History", "${browser.history.size} pages", onHistory)
            }
            if (only < 0 || only == 3) Group("About") {
                AboutCard()
            }
        }
    }
}

@Composable
private fun Header(title: String, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
        Text(title, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
fun HistoryList(browser: Browser, onBack: () -> Unit, onOpen: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { Header("History", onBack) }
        TextButton({ browser.clearData() }) { Text("Clear browsing data") }
    }
    Text("Clears history, searches and cache. Logins are kept.", Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.bodySmall)
    OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), placeholder = { Text("Search history") }, leadingIcon = { Icon(Icons.Default.Search, null) }, singleLine = true, shape = CircleShape)
    val days = browser.history.filter { it.title.contains(query, true) || it.url.contains(query, true) }.groupBy {
        if (it.time == 0L) "Earlier" else DateUtils.getRelativeTimeSpanString(it.time, System.currentTimeMillis(), DateUtils.DAY_IN_MILLIS).toString()
    }
    if (days.isEmpty()) Text("No history", Modifier.padding(12.dp))
    LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        days.forEach { (day, visits) ->
            item { Text(day, Modifier.padding(12.dp), color = MaterialTheme.colorScheme.primary) }
            items(visits) { visit ->
                val clock = if (visit.time == 0L) "" else android.text.format.DateFormat.getTimeFormat(LocalContext.current).format(visit.time) + " · "
                Item(Icons.Default.Public, Color(0xFF93C5FD), visit.title.ifBlank { pretty(visit.url) }, clock + Uri.parse(visit.url).host.orEmpty(), { onOpen(visit.url) }) {
                    IconButton({ browser.removeVisit(visit) }) { Icon(Icons.Default.Close, "Delete") }
                }
            }
        }
    }
}

@Composable
fun BannedList(browser: Browser, onBack: () -> Unit) {
    var input by remember { mutableStateOf("") }
    Header("Site blocker (${browser.banned.size})", onBack)
    OutlinedTextField(input, { input = it }, Modifier.fillMaxWidth().onEnter { browser.ban(input); input = "" }, placeholder = { Text("example.com") }, singleLine = true, shape = CircleShape,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { browser.ban(input); input = "" }),
        )
    if (browser.tab.url.startsWith("http")) TextButton({ browser.ban(browser.tab.url) }) { Text("Block ${Uri.parse(browser.tab.url).host}") }
    if (browser.banned.isEmpty()) Text("No blocked sites", Modifier.padding(12.dp))
    LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        items(browser.banned.toList()) { host ->
            Item(Icons.Default.Block, Color(0xFFFCA5A5), host, "Includes all subdomains", {}) {
                TextButton({ browser.unban(host) }) { Text("Unblock") }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ThemePicker(browser: Browser) {
    val pager = rememberPagerState { 4 }
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        Column(Modifier.padding(vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Theme", Modifier.align(Alignment.Start).padding(start = 16.dp, bottom = 10.dp), style = MaterialTheme.typography.labelLarge)
            HorizontalPager(pager) { page ->
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
                    for (i in page * 4 until page * 4 + 4) {
                        val palette = palettes[i]
                        val selected = ThemeState.index == i
                        Canvas(
                            Modifier.size(64.dp)
                                .clip(CircleShape)
                                .border(if (selected) 3.dp else 0.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                .clickable {
                                    ThemeState.index = i
                                    browser.prefs.edit().putInt("theme", i).apply()
                                }
                        ) {
                            drawRect(palette.primary, size = Size(size.width, size.height / 2))
                            drawRect(palette.secondary, Offset(0f, size.height / 2), Size(size.width / 2, size.height / 2))
                            drawRect(palette.tertiary, Offset(size.width / 2, size.height / 2), Size(size.width / 2, size.height / 2))
                            drawLine(Color.Black, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 3f)
                            drawLine(Color.Black, Offset(size.width / 2, size.height / 2), Offset(size.width / 2, size.height), 3f)
                        }
                    }
                }
            }
            Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp)) {
                repeat(4) {
                    Box(Modifier.size(8.dp).background(if (pager.currentPage == it) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline, CircleShape))
                }
            }
        }
    }
}

val languages = listOf(
    "auto" to "Detect language", "en" to "English", "id" to "Indonesian", "es" to "Spanish", "fr" to "French", "de" to "German",
    "pt" to "Portuguese", "ru" to "Russian", "ar" to "Arabic", "hi" to "Hindi", "zh-CN" to "Chinese (Simplified)", "ja" to "Japanese",
    "ko" to "Korean", "tr" to "Turkish", "it" to "Italian", "nl" to "Dutch", "th" to "Thai", "vi" to "Vietnamese", "ms" to "Malay"
)

@Composable
fun TranslatePage(browser: Browser, onBack: () -> Unit) {
    val targets = languages.drop(1)
    Page("Translate", onBack) {
        LazyColumn {
            item {
                Group("Languages") {
                    Choice("Translate from", languages.map { it.second }, languages.indexOfFirst { it.first == browser.trFrom }.coerceAtLeast(0)) {
                        browser.setTranslate(languages[it].first, browser.trTo)
                    }
                    Choice("Translate to", targets.map { it.second }, targets.indexOfFirst { it.first == browser.trTo }.coerceAtLeast(0)) {
                        browser.setTranslate(browser.trFrom, targets[it].first)
                    }
                }
            }
        }
    }
}

@Composable
fun LoginList(browser: Browser, onBack: () -> Unit) {
    var query by remember { mutableStateOf("") }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { Header("Login data (${browser.logins.size})", onBack) }
        if (browser.logins.isNotEmpty()) TextButton({ browser.clearAllLogins() }) { Text("Delete all") }
    }
    OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), placeholder = { Text("Search websites") }, leadingIcon = { Icon(Icons.Default.Search, null) }, singleLine = true, shape = CircleShape)
    val sites = browser.logins.keys.filter { it.contains(query, true) }.sorted()
    if (sites.isEmpty()) Text("No saved logins", Modifier.padding(12.dp))
    LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        items(sites) { host ->
            val count = browser.logins[host].orEmpty().split("; ").count { it.contains('=') }
            Item(Icons.Default.Key, Color(0xFFA5B4FC), host, "$count cookies", {}) {
                IconButton({ browser.deleteLogin(host) }) { Icon(Icons.Default.Close, "Delete") }
            }
        }
    }
}

@Composable
fun isLandscape() = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

@Composable
fun SettingsFrame(browser: Browser, onSelect: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    if (!isLandscape()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
        return
    }
    val categories = listOf(
        "Browsing" to Icons.Default.Public, "Appearance" to Icons.Default.Palette,
        "Privacy" to Icons.Default.Lock, "About" to Icons.Default.Info
    )
    Row(Modifier.fillMaxSize(), Arrangement.spacedBy(16.dp)) {
        LazyColumn(Modifier.width(210.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            item { Text("Settings", Modifier.padding(start = 12.dp, bottom = 8.dp), style = MaterialTheme.typography.headlineSmall) }
            items(categories.size) { index ->
                val selected = browser.category == index
                Surface(
                    onClick = {
                        browser.category = index
                        onSelect()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = CircleShape,
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
                ) {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(categories[index].second, null, Modifier.size(20.dp))
                        Text(categories[index].first, Modifier.padding(start = 12.dp))
                    }
                }
            }
        }
        Column(Modifier.weight(1f).fillMaxHeight()) {
            val column = this
            Motion(browser.category) { column.content() }
        }
    }
}

@Composable
private fun Level(label: String, value: Float, max: Float, text: String, browser: Browser, onChange: (Float) -> Unit) {
    Text("$label: $text", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall)
    Slider(value, onChange, valueRange = 0f..max, onValueChangeFinished = { Glass.save(browser.prefs) })
}

private fun percent(value: Float) = "${(value * 100).toInt()}%"

@Composable
fun GlassSettings(browser: Browser) {
    var open by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(14.dp)
    Surface(Modifier.fillMaxWidth().glassRim(shape), shape = shape, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        Column(Modifier.animateContentSize().padding(14.dp)) {
            Row(Modifier.fillMaxWidth().clickable { open = !open }, verticalAlignment = Alignment.CenterVertically) {
                Text("Liquid Glass", Modifier.weight(1f))
                Icon(if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null)
            }
            if (open) {
                Level("Backdrop blur", Glass.blur, 50f, "${Glass.blur.toInt()} px", browser) { Glass.blur = it }
                Level("Glass opacity", Glass.opacity, 0.5f, percent(Glass.opacity), browser) { Glass.opacity = it }
                Level("Border", Glass.border, 0.45f, percent(Glass.border), browser) { Glass.border = it }
                Level("Refraction", Glass.refraction, 1f, percent(Glass.refraction), browser) { Glass.refraction = it }
                Level("Chromatic aberration", Glass.chroma, 1f, percent(Glass.chroma), browser) { Glass.chroma = it }
                Level("Specular highlight", Glass.highlight, 1f, percent(Glass.highlight), browser) { Glass.highlight = it }
                Level("Inner shadow", Glass.shadow, 1f, percent(Glass.shadow), browser) { Glass.shadow = it }
                Level("Readability dim", Glass.dim, 0.4f, percent(Glass.dim), browser) { Glass.dim = it }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Animated light", Modifier.weight(1f))
                    Switch(Glass.animated, {
                        Glass.animated = it
                        Glass.save(browser.prefs)
                    })
                }
                TextButton({ Glass.reset(browser.prefs) }) { Text("Reset to default") }
            }
        }
    }
}
