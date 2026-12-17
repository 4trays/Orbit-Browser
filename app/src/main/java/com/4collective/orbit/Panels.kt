package com.fourcollective.orbit

import android.net.TrafficStats
import android.net.Uri
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        Row(Modifier.padding(16.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Icon(Icons.Default.Speed, null, tint = MaterialTheme.colorScheme.primary)
            listOf("↓ Download" to down, "↑ Upload" to up).forEach { (label, bytes) ->
                Column {
                    Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(speed(bytes), style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

@Composable
fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    Text(title, Modifier.padding(start = 12.dp, top = 16.dp, bottom = 8.dp), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
    Column(Modifier.clip(RoundedCornerShape(24.dp)), Arrangement.spacedBy(2.dp), content = content)
}

@Composable
fun Item(icon: ImageVector, tint: Color, title: String, subtitle: String, onClick: () -> Unit, trailing: @Composable () -> Unit = {}) {
    Surface(onClick, Modifier.fillMaxWidth(), shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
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

@Composable
fun SettingsList(browser: Browser, onHistory: () -> Unit, onBanned: () -> Unit, onClear: () -> Unit) {
    LazyColumn {
        item {
            Text("Setelan", Modifier.padding(start = 12.dp), style = MaterialTheme.typography.headlineMedium)
            Group("Tampilan") {
                HomePicker(browser)
                OrbSettings(browser)
                Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Text("Ukuran orb: ${browser.orbSize}")
                        Slider(browser.orbSize.toFloat(), { browser.resize(it.toInt()) }, valueRange = 44f..92f, steps = 3)
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                            listOf("44", "56", "68", "80", "92").forEach { Text(it, style = MaterialTheme.typography.labelSmall) }
                        }
                    }
                }
            }
            Group("Penjelajahan") {
                Item(Icons.Default.DesktopWindows, Color(0xFF93C5FD), "Mode desktop", "Tampilkan situs versi komputer", { browser.toggle(!browser.desktop, browser.offline) }) {
                    Switch(browser.desktop, { browser.toggle(it, browser.offline) })
                }
                Item(Icons.Default.Storage, Color(0xFF86EFAC), "Utamakan cache", "Hemat data", { browser.toggle(browser.desktop, !browser.offline) }) {
                    Switch(browser.offline, { browser.toggle(browser.desktop, it) })
                }
            }
            Group("Privasi") {
                Item(Icons.Default.History, Color(0xFFFCD34D), "Riwayat", "${browser.history.size} halaman", onHistory)
                Item(Icons.Default.Block, Color(0xFFFCA5A5), "Situs diblokir", "${browser.banned.size} situs", onBanned)
                Item(Icons.Default.DeleteSweep, Color(0xFFD8B4FE), "Hapus data penjelajahan", "Riwayat, cookie, cache", onClear)
            }
        }
    }
}

@Composable
private fun Header(title: String, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Kembali") }
        Text(title, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
fun HistoryList(browser: Browser, onBack: () -> Unit, onOpen: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    Header("Riwayat", onBack)
    OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), placeholder = { Text("Cari riwayat") }, leadingIcon = { Icon(Icons.Default.Search, null) }, singleLine = true, shape = CircleShape)
    val days = browser.history.filter { it.title.contains(query, true) || it.url.contains(query, true) }.groupBy {
        if (it.time == 0L) "Sebelumnya" else DateUtils.getRelativeTimeSpanString(it.time, System.currentTimeMillis(), DateUtils.DAY_IN_MILLIS).toString()
    }
    if (days.isEmpty()) Text("Tidak ada riwayat", Modifier.padding(12.dp))
    LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        days.forEach { (day, visits) ->
            item { Text(day, Modifier.padding(12.dp), color = MaterialTheme.colorScheme.primary) }
            items(visits) { visit ->
                val clock = if (visit.time == 0L) "" else android.text.format.DateFormat.getTimeFormat(LocalContext.current).format(visit.time) + " · "
                Item(Icons.Default.Public, Color(0xFF93C5FD), visit.title.ifBlank { pretty(visit.url) }, clock + Uri.parse(visit.url).host.orEmpty(), { onOpen(visit.url) }) {
                    IconButton({ browser.removeVisit(visit) }) { Icon(Icons.Default.Close, "Hapus") }
                }
            }
        }
    }
}

@Composable
fun BannedList(browser: Browser, onBack: () -> Unit) {
    var input by remember { mutableStateOf("") }
    Header("Situs diblokir (${browser.banned.size})", onBack)
    OutlinedTextField(input, { input = it }, Modifier.fillMaxWidth(), placeholder = { Text("contoh.com") }, singleLine = true, shape = CircleShape,
        trailingIcon = { IconButton({ browser.ban(input); input = "" }) { Icon(Icons.Default.Add, "Blokir") } })
    if (browser.tab.url.startsWith("http")) TextButton({ browser.ban(browser.tab.url) }) { Text("Blokir ${Uri.parse(browser.tab.url).host}") }
    if (browser.banned.isEmpty()) Text("Belum ada situs yang diblokir", Modifier.padding(12.dp))
    LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        items(browser.banned.toList()) { host ->
            Item(Icons.Default.Block, Color(0xFFFCA5A5), host, "Termasuk semua subdomain", {}) {
                TextButton({ browser.unban(host) }) { Text("Buka") }
            }
        }
    }
}
