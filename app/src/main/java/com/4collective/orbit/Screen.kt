package com.fourcollective.orbit

import android.content.Intent
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import kotlinx.coroutines.delay
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

private enum class Panel { None, Search, Nav, Tabs, Settings, History, Downloads }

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

    val notify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (android.os.Build.VERSION.SDK_INT >= 33) notify.launch(android.Manifest.permission.POST_NOTIFICATIONS)
    }

    LaunchedEffect(incoming) {
        if (incoming != null) {
            go(incoming)
            onConsumed()
        }
    }

    BackHandler(enabled = panel != Panel.None || tab.canBack || tab.parent != null) {
        if (panel != Panel.None) close() else browser.back()
    }

    BackHandler(enabled = browser.fullscreen != null) { browser.exitFullscreen() }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        key(tab) {
            AndroidView(
                factory = { tab.view.also { (it.parent as? ViewGroup)?.removeView(it) } },
                modifier = Modifier.fillMaxSize().systemBarsPadding().imePadding()
            )
        }

        if (panel != Panel.None && panel != Panel.Tabs && panel != Panel.Downloads) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).clickable { close() })
            Column(Modifier.align(if (panel == Panel.Search) Alignment.TopCenter else Alignment.BottomCenter)) {
            val found = browser.video
            if (panel == Panel.Nav) {
                Row(Modifier.padding(start = 16.dp, bottom = 8.dp), Arrangement.spacedBy(8.dp)) {
                    if (found != null) Action(Icons.Default.Download, "Download video") { browser.saveVideo(found); close() }
                    if (browser.desktop) Action(Icons.Default.Code, "Inspect element") { browser.inspect(); close() }
                }
            }
            Surface(
                shape = RoundedCornerShape(32.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Column(
                    Modifier.fillMaxWidth().systemBarsPadding().imePadding().heightIn(max = 520.dp).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    when (panel) {
                        Panel.Search -> {
                            val requester = remember { FocusRequester() }
                            val keyboard = LocalSoftwareKeyboardController.current
                            val view = LocalView.current
                            LaunchedEffect(Unit) {
                                tab.web.clearFocus()
                                view.requestFocus()
                                delay(150)
                                requester.requestFocus()
                                keyboard?.show()
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Action(Icons.Default.Add, "Cari dengan gambar") { picker.launch("image/*"); close() }
                                Spacer(Modifier.width(8.dp))
                                TextField(
                                    value = query,
                                    onValueChange = { query = it },
                                    modifier = Modifier.weight(1f).focusRequester(requester),
                                    placeholder = { Text("Cari atau ketik alamat") },
                                    singleLine = true,
                                    shape = CircleShape,
                                    colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                    keyboardActions = KeyboardActions(onGo = { go(query) })
                                )
                            }
                            Suggestions(browser, query, { query = it }) { go(it) }
                        }
                        Panel.Nav -> {
                            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                                Action(Icons.Default.Settings, "Pengaturan") { panel = Panel.Settings }
                                Action(Icons.Default.Download, "Unduhan") { panel = Panel.Downloads }
                                Action(Icons.Default.Translate, "Terjemahkan") { browser.translate(); close() }
                                Action(if (browser.adblock) Icons.Default.Shield else Icons.Default.GppBad, "Pemblokir iklan") { browser.toggleAds(); close() }
                                FilledTonalIconButton({ tab.snap(); panel = Panel.Tabs }, Modifier.size(52.dp)) {
                                    Box(Modifier.size(26.dp).border(2.dp, LocalContentColor.current, RoundedCornerShape(7.dp)), Alignment.Center) {
                                        Text("${browser.tabs.size}", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Action(Icons.AutoMirrored.Filled.ArrowBack, "Kembali") { browser.back(); close() }
                                Action(Icons.AutoMirrored.Filled.ArrowForward, "Maju") { browser.forward(); close() }
                                Action(Icons.Default.Refresh, "Muat ulang") { tab.web.reload(); close() }
                                Action(Icons.Default.Home, "Beranda") { browser.goHome(); close() }
                                Action(Icons.Default.Share, "Bagikan") { share(); close() }
                            }
                        }
                        Panel.Settings -> {
                            LazyColumn {
                                item {
                                    Toggle("Mode desktop", browser.desktop) { browser.toggle(it, browser.offline) }
                                    Toggle("Utamakan cache", browser.offline) { browser.toggle(browser.desktop, it) }
                                    HomePicker(browser)
                                    OrbSettings(browser)
                                    BanList(browser)
                                    Entry("Riwayat", "") { panel = Panel.History }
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
                        else -> {}
                    }
                }
            }
            }
        }

        if (panel == Panel.Tabs) TabsPage(browser) { close() }
        if (panel == Panel.Downloads) DownloadsPage { close() }

        browser.media?.let { item ->
            val kind = if (item.video) "video" else "gambar"
            fun act(block: () -> Unit) {
                block()
                browser.media = null
            }
            AlertDialog(
                onDismissRequest = { browser.media = null },
                confirmButton = {},
                title = { Text(item.url, maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 14.sp) },
                text = {
                    Column {
                        Entry("Download $kind", "") { act { browser.save(item.url) } }
                        Entry("Salin URL", "") { act { browser.copy(item.url) } }
                        Entry("Cari $kind di Google Lens", "") { act { browser.lens(item) } }
                    }
                }
            )
        }

        if (panel == Panel.None) {
            Orb(browser, tab.progress, onTap = { panel = Panel.Search }, onHold = { browser.findVideo(); panel = Panel.Nav })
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
