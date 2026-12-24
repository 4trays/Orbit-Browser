package com.fourcollective.orbit

import androidx.compose.runtime.SideEffect
import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

private enum class Panel { None, Search, Nav, Tabs, Settings, History, Downloads, Banned, Logins, Translate, Gps }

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

    val keyboardController = LocalSoftwareKeyboardController.current

    fun close() {
        keyboardController?.hide()
        panel = Panel.None
        focus.clearFocus()
    }

    var voice by remember { mutableStateOf(false) }
    val microphone = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) voice = true else Notice.show("Microphone permission denied")
    }

    fun listen() {
        val permission = android.Manifest.permission.RECORD_AUDIO
        if (context.checkSelfPermission(permission) == android.content.pm.PackageManager.PERMISSION_GRANTED) voice = true
        else microphone.launch(permission)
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

    val storage = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (android.os.Build.VERSION.SDK_INT < 29) storage.launch(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
    }

    LaunchedEffect(incoming) {
        if (incoming != null) {
            go(incoming)
            onConsumed()
        }
    }

    fun backPanel() {
        when (panel) {
            Panel.Settings, Panel.Downloads, Panel.Tabs, Panel.Translate -> {
                focus.clearFocus()
                panel = Panel.Nav
            }
            Panel.History, Panel.Banned, Panel.Logins, Panel.Gps -> panel = Panel.Settings
            else -> close()
        }
    }

    var pressed by remember { mutableStateOf(0L) }
    BackHandler(enabled = panel == Panel.None && !tab.canBack && tab.parent == null) {
        val now = System.currentTimeMillis()
        if (now - pressed < 2000) {
            val activity = context as android.app.Activity
            if (Player.playing) activity.moveTaskToBack(true) else activity.finish()
        }
        else {
            pressed = now
            Notice.show("Press back again to exit")
        }
    }

    BackHandler(enabled = panel != Panel.None || tab.canBack || tab.parent != null) {
        if (panel != Panel.None) backPanel() else browser.back()
    }

    LaunchedEffect(Updates.tick) {
        Updates.check(context)
    }

    LaunchedEffect(browser.showGps) {
        if (browser.showGps) {
            browser.showGps = false
            panel = Panel.Gps
        }
    }

    LaunchedEffect(browser.openLink) {
        browser.openLink?.let {
            browser.openLink = null
            go(it)
        }
    }

    val root = LocalView.current
    LaunchedEffect(panel) {
        if (panel != Panel.None) {
            tab.web.clearFocus()
            root.requestFocus()
        }
    }

    var lockFlow by remember { mutableStateOf<String?>(null) }

    var searching by remember { mutableStateOf(false) }

    SideEffect {
        Shortcuts.handler = handler@{ event ->
            if (AppLock.locked) return@handler false
            val code = event.keyCode
            val current = browser.tab
            fun cycle(step: Int) {
                browser.index = (browser.index + step + browser.tabs.size) % browser.tabs.size
            }
            when {
                code == android.view.KeyEvent.KEYCODE_ESCAPE && panel != Panel.None -> close()
                code == android.view.KeyEvent.KEYCODE_ESCAPE && browser.fullscreen != null -> browser.exitFullscreen()
                code == android.view.KeyEvent.KEYCODE_F5 -> current.web.reload()
                code == android.view.KeyEvent.KEYCODE_FORWARD -> browser.forward()
                event.isAltPressed && code == android.view.KeyEvent.KEYCODE_DPAD_LEFT -> browser.back()
                event.isAltPressed && code == android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> browser.forward()
                event.isAltPressed && code == android.view.KeyEvent.KEYCODE_MOVE_HOME -> browser.goHome()
                !event.isCtrlPressed -> return@handler false
                code == android.view.KeyEvent.KEYCODE_L || code == android.view.KeyEvent.KEYCODE_K -> panel = Panel.Search
                code == android.view.KeyEvent.KEYCODE_T -> browser.newTab()
                code == android.view.KeyEvent.KEYCODE_W -> browser.close(current)
                code == android.view.KeyEvent.KEYCODE_R -> current.web.reload()
                code == android.view.KeyEvent.KEYCODE_TAB -> cycle(if (event.isShiftPressed) -1 else 1)
                code == android.view.KeyEvent.KEYCODE_J -> panel = Panel.Downloads
                code == android.view.KeyEvent.KEYCODE_H -> panel = Panel.History
                code == android.view.KeyEvent.KEYCODE_COMMA -> panel = Panel.Settings
                code == android.view.KeyEvent.KEYCODE_M -> panel = Panel.Nav
                code == android.view.KeyEvent.KEYCODE_E -> {
                    current.snap()
                    panel = Panel.Tabs
                }
                else -> return@handler false
            }
            true
        }
    }

    LaunchedEffect(panel, browser.tab) {
        if (panel == Panel.None) browser.tab.web.requestFocus()
    }
    var bubble by remember { mutableStateOf(false) }
    if (panel == Panel.Search) bubble = true
    LaunchedEffect(panel) {
        if (panel == Panel.Search) searching = true
        else if (searching) {
            delay(400)
            searching = false
        }
    }

    BackHandler(enabled = browser.fullscreen != null) { browser.exitFullscreen() }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val slide = browser.slide
        val progress = remember { Animatable(0f) }
        LaunchedEffect(slide) {
            if (slide != null) {
                listOf(slide.from, slide.to).forEach { it.view.setLayerType(android.view.View.LAYER_TYPE_HARDWARE, null) }
                progress.snapTo(0f)
                progress.animateTo(1f, tween(340, easing = FastOutSlowInEasing))
                progress.snapTo(0f)
                listOf(slide.from, slide.to).forEach { it.view.setLayerType(android.view.View.LAYER_TYPE_NONE, null) }
                browser.slide = null
            }
        }
        val alive = browser.tabs.filter { (it.group.isNotEmpty() || it.web == Player.source) && it != tab && it != slide?.from }
        (alive + listOfNotNull(slide?.from) + tab).forEach { page ->
            key(page) {
                AndroidView(
                    factory = { page.view.also { (it.parent as? ViewGroup)?.removeView(it) } },
                    modifier = Modifier.fillMaxSize().systemBarsPadding()
                        .then(if (searching || panel == Panel.Search) Modifier else Modifier.imePadding())
                        .graphicsLayer {
                            val s = browser.slide
                            val p = progress.value
                            if (page != browser.tab && page != s?.from) { alpha = 0f }
                            else if (s != null) {
                                val leaving = page == s.from
                                translationY = if (leaving) -s.dir * p * size.height else s.dir * (1 - p) * size.height
                                val scale = if (leaving) 1f - 0.1f * p else 0.9f + 0.1f * p
                                scaleX = scale
                                scaleY = scale
                            }
                        }
                )
            }
        }

        val last = remember { arrayOf(Panel.Nav) }
        if (panel != Panel.None) last[0] = panel
        val shown = last[0]
        val open = panel == shown

        AnimatedVisibility(open, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).clickable { close() })
        }
        val top = shown == Panel.Search
        val landscape = isLandscape()
        AnimatedVisibility(
            open && shown != Panel.Search,
            Modifier.align(
                when {
                    top -> Alignment.TopCenter
                    landscape && shown == Panel.Nav -> if (browser.orbSide == 0) Alignment.CenterEnd else Alignment.CenterStart
                    else -> Alignment.BottomCenter
                }
            ),
            enter = if (top) fadeIn(tween(90)) else slideInVertically(tween(200)) { it } + fadeIn(),
            exit = if (top) fadeOut(tween(90)) else slideOutVertically(tween(160)) { it } + fadeOut()
        ) {
            Column {
                val found = browser.video
                if (shown == Panel.Nav) {
                    Row(Modifier.padding(start = 16.dp, bottom = 8.dp), Arrangement.spacedBy(8.dp)) {
                        if (found != null) Action(Icons.Default.Download, "Download video", false) { browser.saveVideo(found) }
                        if (browser.desktop) Action(Icons.Default.Code, "Inspect element", false) { browser.inspect() }
                    }
                }
                if (shown == Panel.Nav && !landscape && Player.active) {
                    MediaCard(
                        Modifier.align(if (browser.orbSide == 0) Alignment.End else Alignment.Start)
                            .fillMaxWidth(0.5f).padding(horizontal = 8.dp).padding(bottom = 8.dp)
                    )
                }
                Sheet(shown, onClose = { close() }) {
                    when (shown) {
                        Panel.Nav -> Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            UrlCard(tab.url, { browser.copy(it) }) { go(it) }
                            NetworkCards()
                            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                                Action(Icons.Default.Settings, "Settings") { panel = Panel.Settings }
                                Action(Icons.Default.Download, "Downloads") { panel = Panel.Downloads }
                                Action(Icons.Default.Translate, "Translate", true, { browser.translateRect = it }, { panel = Panel.Translate }) { browser.translate() }
                                Action(if (browser.adblock) Icons.Default.Shield else Icons.Default.GppBad, "Ad block") { browser.toggleAds() }
                                Action(Icons.Default.FilterNone, "Tab (${browser.tabs.size})", true, { browser.tabRect = it }) { tab.snap(); panel = Panel.Tabs }
                            }
                            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                                Action(Icons.AutoMirrored.Filled.ArrowBack, "Back") { browser.back() }
                                Action(Icons.AutoMirrored.Filled.ArrowForward, "Forward") { browser.forward() }
                                Action(Icons.Default.Refresh, "Reload") { tab.web.reload() }
                                Action(Icons.Default.Home, "Home") { browser.goHome() }
                                Action(Icons.Default.Share, "Share") { share(); close() }
                            }
                        }
                        Panel.Settings -> SettingsFrame(browser, {}) {
                        SettingsList(browser, { panel = Panel.History }, { panel = Panel.Banned }, { panel = Panel.Logins }, { choice ->
                            val current = listOf("none", "pin", "pattern").indexOf(AppLock.kind)
                            if (choice != current) lockFlow = if (choice == 0) "off" else if (AppLock.kind != "none") "off" else listOf("", "pin", "pattern")[choice]
                        }) { browser.clearData(); close() }
                        }
                        Panel.History -> SettingsFrame(browser, { panel = Panel.Settings }) { HistoryList(browser, { panel = Panel.Settings }) { go(it) } }
                        Panel.Banned -> SettingsFrame(browser, { panel = Panel.Settings }) { BannedList(browser) { panel = Panel.Settings } }
                        Panel.Logins -> SettingsFrame(browser, { panel = Panel.Settings }) { LoginList(browser) { panel = Panel.Settings } }
                        Panel.Translate -> TranslatePage(browser) { close() }
                        Panel.Gps -> SettingsFrame(browser, { panel = Panel.Settings }) { FakeGpsPage(browser) { panel = Panel.Settings } }
                        Panel.Tabs -> TabsPage(browser, { backPanel() }) { close() }
                        Panel.Downloads -> DownloadsPage(browser) { close() }
                        else -> {}
                    }
                }
            }
        }

        browser.preview?.let { job ->
            BackHandler { browser.preview = null }
            Preview(Uri.parse(job.uri), job.name, job.mime) { browser.preview = null }
        }

        if (bubble) {
            SearchBubble(
                browser, panel == Panel.Search, { bubble = false }, query, { query = it }, { go(it) },
                onImage = {
                    picker.launch("image/*")
                    close()
                },
                onVoice = {
                    focus.clearFocus()
                    listen()
                }
            )
        }

        if (Player.active && browser.fullscreen == null) {
            val screen = LocalConfiguration.current.screenWidthDp.dp
            val side = if (browser.orbSide == 0) Alignment.BottomEnd else Alignment.BottomStart
            if (panel == Panel.None) {
                MediaCard(Modifier.align(side).systemBarsPadding().padding(8.dp).width(if (isLandscape()) 300.dp else screen * 0.5f))
            } else if (panel == Panel.Nav && isLandscape()) {
                MediaCard(
                    Modifier.align(if (browser.orbSide == 0) Alignment.CenterStart else Alignment.CenterEnd)
                        .padding(12.dp).fillMaxHeight().width((screen - 464.dp).coerceIn(200.dp, 420.dp)),
                    large = true
                )
            }
        }

        browser.media?.let { item ->
            val kind = if (item.video) "video" else "image"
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
                        Entry("Copy URL", "") { act { browser.copy(item.url) } }
                        Entry("Search $kind with Google Lens", "") { act { browser.lens(item) } }
                    }
                }
            )
        }

        AnimatedVisibility(
            panel == Panel.None && !bubble,
            enter = EnterTransition.None,
            exit = if (panel == Panel.Search) ExitTransition.None else fadeOut(tween(150))
        ) {
            Orb(browser, tab.progress, onTap = { panel = Panel.Search }, onHold = { browser.findVideo(); panel = Panel.Nav }, onSwipe = { browser.swipe(it) })
        }

        lockFlow?.let { mode ->
            BackHandler { lockFlow = null }
            LockFlow(mode) { lockFlow = null }
        }

        var tutorial by remember { mutableStateOf(!browser.prefs.getBoolean("tutorial", false)) }
        if (tutorial && !AppLock.locked) {
            Tutorial(browser, panel == Panel.Search, panel == Panel.Nav, panel == Panel.Tabs, panel == Panel.Translate, panel != Panel.None, { close() }) {
                browser.prefs.edit().putBoolean("tutorial", true).apply()
                tutorial = false
            }
        }

        if (voice) VoiceSearch(
            onResult = {
                voice = false
                go(it)
            },
            onDismiss = { voice = false }
        )

        if (browser.editArea != null) {
            BackHandler { browser.editArea = null }
            AreaEditor(browser)
        }

        if (AppLock.locked) {
            BackHandler { (context as android.app.Activity).finish() }
            LockScreen { AppLock.locked = false }
        }

        NoticeHost(browser)
    }
}

@Composable
private fun Sheet(panel: Panel, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val density = LocalDensity.current
    val max = LocalConfiguration.current.screenHeightDp.dp * 0.9f
    var height by remember(panel) {
        mutableStateOf<Dp?>(
            when (panel) {
                Panel.Gps -> max
                Panel.Downloads -> minOf(560.dp, max)
                else -> null
            }
        )
    }
    var measured by remember { mutableStateOf(0.dp) }
    if (isLandscape()) {
        Surface(
            if (panel == Panel.Nav) Modifier.fillMaxHeight().width(440.dp) else Modifier.fillMaxHeight().fillMaxWidth(0.96f),
            shape = RoundedCornerShape(32.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(16.dp), Arrangement.spacedBy(12.dp), content = content)
        }
        return
    }
    Surface(shape = RoundedCornerShape(32.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(
            Modifier.fillMaxWidth().systemBarsPadding()
                .then(if (panel == Panel.Search) Modifier.heightIn(max = 420.dp) else Modifier.imePadding())
                .then(if (panel == Panel.Search) Modifier else height?.let { Modifier.height(it) } ?: Modifier.heightIn(max = 560.dp).animateContentSize())
                .onSizeChanged { measured = with(density) { it.height.toDp() } }
                .padding(horizontal = 16.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (panel != Panel.Search) {
                Box(
                    Modifier.fillMaxWidth().height(28.dp).pointerInput(panel) {
                        detectVerticalDragGestures(
                            onDragStart = { height = measured },
                            onDragEnd = { if ((height ?: max) < 130.dp) onClose() }
                        ) { change, amount ->
                            change.consume()
                            height = ((height ?: measured) - with(density) { amount.toDp() }).coerceIn(100.dp, max)
                        }
                    },
                    Alignment.Center
                ) {
                    Box(Modifier.size(36.dp, 4.dp).background(MaterialTheme.colorScheme.outline, CircleShape))
                }
            } else Spacer(Modifier.height(4.dp))
            content()
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Action(icon: ImageVector, label: String, named: Boolean = true, onPlaced: ((androidx.compose.ui.geometry.Rect) -> Unit)? = null, onLong: (() -> Unit)? = null, onClick: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val position = if (onPlaced != null) Modifier.onGloballyPositioned { onPlaced(it.boundsInRoot()) } else Modifier
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (onLong == null) FilledTonalIconButton(onClick = onClick, modifier = Modifier.size(52.dp).then(position)) {
            Icon(icon, contentDescription = label)
        } else Surface(
            Modifier.size(52.dp).then(position).combinedClickable(
                onClick = onClick,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLong()
                }
            ),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.secondaryContainer
        ) {
            Box(Modifier.fillMaxSize(), Alignment.Center) { Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.onSecondaryContainer) }
        }
        if (named) Text(label, Modifier.width(64.dp), fontSize = 11.sp, maxLines = 1, textAlign = TextAlign.Center)
    }
}

@Composable
private fun Entry(title: String, subtitle: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp)) {
        Text(title.ifBlank { subtitle }, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
