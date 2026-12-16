package com.fourcollective.orbit

import android.app.DownloadManager
import android.content.Intent
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

private enum class Panel { None, Search, Nav, Tabs, Settings, History }

@Composable
fun BrowserScreen(incoming: String?, onConsumed: () -> Unit) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val browser = remember { Browser(context) }
    val tab = browser.tab
    var panel by remember { mutableStateOf(Panel.None) }
    var query by remember { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) {
        if (it != null) browser.searchImage(it)
    }

    fun close() {
        panel = Panel.None
        focus.clearFocus()
    }

    fun go(input: String) {
        browser.open(input)
        query = ""
        close()
    }

    fun share() {
        if (tab.url.isEmpty()) return
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, tab.url)
        context.startActivity(Intent.createChooser(send, null))
    }

    LaunchedEffect(incoming) {
        if (incoming != null) {
            go(incoming)
            onConsumed()
        }
    }

    BackHandler(enabled = panel != Panel.None || !tab.home) {
        if (panel != Panel.None) close() else browser.back()
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        key(tab) {
            AndroidView(
                factory = { tab.view.also { (it.parent as? ViewGroup)?.removeView(it) } },
                modifier = Modifier.fillMaxSize().systemBarsPadding().imePadding()
            )
        }

        if (tab.home) {
            Column(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).pointerInput(Unit) {}.padding(32.dp),
                verticalArrangement = Arrangement.Center
            ) {
                Text("orbit", fontSize = 72.sp, fontWeight = FontWeight.Thin, color = MaterialTheme.colorScheme.primary)
                Text("Ketuk orb untuk mencari, tahan untuk navigasi", color = MaterialTheme.colorScheme.onBackground)
            }
        }

        if (panel != Panel.None) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).clickable { close() })
            Surface(
                modifier = Modifier.align(if (panel == Panel.Search) Alignment.TopCenter else Alignment.BottomCenter),
                shape = RoundedCornerShape(32.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Column(
                    Modifier.fillMaxWidth().systemBarsPadding().imePadding().heightIn(max = 520.dp).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    when (panel) {
                        Panel.Search -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Action(Icons.Default.Add, "Cari dengan gambar") { picker.launch("image/*"); close() }
                                Spacer(Modifier.width(8.dp))
                                TextField(
                                    value = query,
                                    onValueChange = { query = it },
                                    modifier = Modifier.weight(1f),
                                    placeholder = { Text("Cari atau ketik alamat") },
                                    singleLine = true,
                                    shape = CircleShape,
                                    colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                    keyboardActions = KeyboardActions(onGo = { go(query) })
                                )
                            }
                            if (!tab.home && tab.url.isNotEmpty()) Entry(tab.title, pretty(tab.url)) { query = tab.url }
                        }
                        Panel.Nav -> {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Action(Icons.AutoMirrored.Filled.ArrowBack, "Kembali") { browser.back(); close() }
                                Action(Icons.AutoMirrored.Filled.ArrowForward, "Maju") { browser.forward(); close() }
                                Action(Icons.Default.Refresh, "Muat ulang") { tab.web.reload(); close() }
                                Action(Icons.Default.Home, "Beranda") { browser.goHome(); close() }
                                Action(Icons.Default.Share, "Bagikan") { share(); close() }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Button({ panel = Panel.Tabs }) { Text("Halaman (${browser.tabs.size})") }
                                Action(Icons.Default.Add, "Halaman baru") { browser.newTab(); close() }
                                Action(Icons.Default.Settings, "Pengaturan") { panel = Panel.Settings }
                            }
                        }
                        Panel.Tabs -> {
                            LazyColumn(Modifier.weight(1f, false)) {
                                items(browser.tabs.toList()) { item ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(Modifier.weight(1f)) {
                                            val name = if (item.home) "Beranda" else item.title
                                            Entry(if (item == tab) "● $name" else name, if (item.home) "" else pretty(item.url)) {
                                                browser.index = browser.tabs.indexOf(item)
                                                close()
                                            }
                                        }
                                        IconButton({ browser.close(item) }) { Icon(Icons.Default.Close, "Tutup") }
                                    }
                                }
                            }
                            Button({ browser.newTab(); close() }) { Text("Halaman baru") }
                        }
                        Panel.Settings -> {
                            var home by remember { mutableStateOf(browser.homepage) }
                            LazyColumn {
                                item {
                                    Toggle("Mode desktop", browser.desktop) { browser.toggle(it, browser.offline) }
                                    Toggle("Utamakan cache", browser.offline) { browser.toggle(browser.desktop, it) }
                                    OutlinedTextField(home, { home = it }, Modifier.fillMaxWidth(), label = { Text("URL beranda (kosong = bawaan)") }, singleLine = true)
                                    TextButton({ browser.saveHome(home) }) { Text("Simpan beranda") }
                                    Entry("Riwayat", "") { panel = Panel.History }
                                    Entry("Unduhan", "") { context.startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)); close() }
                                    Entry("Terjemahkan halaman", "") { browser.translate(); close() }
                                    Entry("Hapus data penjelajahan", "Riwayat, cookie, cache, penyimpanan situs") { browser.clearData(); close() }
                                }
                            }
                        }
                        Panel.History -> {
                            if (browser.history.isEmpty()) Text("Riwayat kosong")
                            LazyColumn {
                                items(browser.history.toList()) { Entry(it.title, pretty(it.url)) { go(it.url) } }
                            }
                        }
                        Panel.None -> {}
                    }
                }
            }
        }

        if (panel == Panel.None) {
            Orb(browser, tab.progress, onTap = { panel = Panel.Search }, onHold = { panel = Panel.Nav })
        }
    }
}

@Composable
private fun Action(icon: ImageVector, label: String, onClick: () -> Unit) {
    FilledTonalIconButton(onClick = onClick, modifier = Modifier.size(52.dp)) {
        Icon(icon, contentDescription = label)
    }
}

@Composable
private fun Entry(title: String, subtitle: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp)) {
        Text(title.ifBlank { subtitle }, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Toggle(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(label)
        Switch(value, onChange)
    }
}
