package com.fourcollective.orbit

import android.annotation.SuppressLint
import android.app.Activity
import android.content.pm.ActivityInfo
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.core.view.WindowCompat
import androidx.webkit.ScriptHandler
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.os.Handler
import android.os.Looper
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.net.Uri
import android.os.Message
import android.util.Base64
import android.view.ViewGroup.LayoutParams
import android.webkit.*
import android.widget.Toast
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URL
import kotlin.concurrent.thread

data class Visit(val title: String, val url: String, val time: Long = System.currentTimeMillis())

class Tab(val web: WebView, val view: SwipeRefreshLayout) {
    var url by mutableStateOf("")
    var title by mutableStateOf("")
    var progress by mutableStateOf(100)
    var canBack by mutableStateOf(false)
    var group by mutableStateOf("")
    val videos = mutableListOf<String>()
    var opener: String? = null
    var parent: Tab? = null
    var locked = false
    var guard: ScriptHandler? = null
    var pinned by mutableStateOf(false)
    var muted by mutableStateOf(false)
    var shot by mutableStateOf<ImageBitmap?>(null)

    fun snap() {
        if (web.width == 0 || web.height == 0) return
        val bitmap = Bitmap.createBitmap(web.width / 3, web.height / 3, Bitmap.Config.RGB_565)
        val canvas = Canvas(bitmap)
        canvas.scale(1f / 3, 1f / 3)
        canvas.translate(-web.scrollX.toFloat(), -web.scrollY.toFloat())
        web.draw(canvas)
        shot = bitmap.asImageBitmap()
    }
}

val engines = listOf(
    Triple("DuckDuckGo", "https://duckduckgo.com/", "https://duckduckgo.com/?q="),
    Triple("Yahoo", "https://search.yahoo.com/", "https://search.yahoo.com/search?p="),
    Triple("Yandex", "https://yandex.com/", "https://yandex.com/search/?text="),
    Triple("Google", "https://www.google.com/", "https://www.google.com/search?q="),
    Triple("Brave", "https://search.brave.com/", "https://search.brave.com/search?q=")
)

fun isAddress(text: String) = text.startsWith("http://") || text.startsWith("https://") || (!text.contains(' ') && text.contains('.'))

fun toUrl(input: String, search: String): String {
    val text = input.trim()
    return when {
        text.startsWith("http://") || text.startsWith("https://") -> text
        isAddress(text) -> "https://$text"
        else -> search + Uri.encode(text)
    }
}

fun pretty(url: String): String {
    val uri = Uri.parse(url)
    val host = uri.host?.removePrefix("www.") ?: return url
    val query = if (uri.path.orEmpty().startsWith("/search") || host == "duckduckgo.com") uri.getQueryParameter("q") ?: uri.getQueryParameter("text") else null
    return if (query != null) "$host › $query" else host + uri.path.orEmpty().trimEnd('/').replace("/", " › ")
}

class Slide(val from: Tab, val to: Tab, val dir: Int)

data class Media(val url: String, val video: Boolean, val frame: String)

private val adHosts = listOf("doubleclick.net", "googlesyndication.com", "googleadservices.com", "adservice.google.com", "google-analytics.com", "googletagservices.com", "adnxs.com", "adsrvr.org", "criteo.com", "criteo.net", "taboola.com", "outbrain.com", "popads.net", "popcash.net", "propellerads.com", "onclickads.net", "adsterra.com", "exoclick.com", "mgid.com", "pubmatic.com", "rubiconproject.com", "openx.net", "amazon-adsystem.com", "an.yandex.ru", "scorecardresearch.com", "adform.net", "smartadserver.com", "unityads.unity3d.com", "applovin.com", "hilltopads.net")

private const val GUARD = """(()=>{if(window!==top){const open=window.open;window.open=function(u,...a){try{const t=new URL(u||'about:blank',location.href);if(t.host===location.host||/^(accounts\.google\.com|appleid\.apple\.com|login\.microsoftonline\.com|www\.facebook\.com|m\.facebook\.com|github\.com)$/.test(t.host))return open.call(window,u,...a)}catch(_){}return{closed:false,focus(){},blur(){},close(){},location:{}}}}
const clean=ev=>{const p=ev.touches?ev.touches[0]:ev;if(!p)return;for(let i=0;i<5;i++){const e=document.elementFromPoint(p.clientX,p.clientY);if(!e||e===document.body||e===document.documentElement||/^(VIDEO|IFRAME|CANVAS|INPUT|BUTTON)$/.test(e.tagName))return;const c=getComputedStyle(e),r=e.getBoundingClientRect(),ad=(+c.zIndex>=1000||e.tagName==='A'&&e.host!==location.host)&&r.width*r.height>innerWidth*innerHeight/4&&!e.textContent.trim()&&!e.querySelector('video,button,input,iframe,svg,canvas')&&/transparent|, 0\)$/.test(c.backgroundColor);if(!ad)return;e.style.setProperty('display','none','important')}};
for(const n of['touchstart','pointerdown','mousedown','click'])addEventListener(n,clean,true)})()"""

private val verification = Regex("recaptcha|hcaptcha|arkoselabs|funcaptcha|challenges\\.cloudflare|gstatic\\.com|accounts\\.google")

private val gambling = Regex("slot\\d|slotgacor|gacor|togel|judionline|sbobet|maxwin|casino|bet\\d{2,}")

private const val SKIP_ADS = """(()=>{if(window.__skip)return;window.__skip=1;const host=location.host;
if(/(^|\.)youtube\.com$/.test(host)){let muted=false;setInterval(()=>{const video=document.querySelector('.ad-showing video,.ad-interrupting video');const skip=document.querySelector('.ytp-ad-skip-button,.ytp-ad-skip-button-modern,.ytp-skip-ad-button,.ytp-ad-overlay-close-button');if(skip)skip.click();if(video){video.muted=true;muted=true;if(isFinite(video.duration))video.currentTime=video.duration-0.1}else if(muted){const main=document.querySelector('video');if(main)main.muted=false;muted=false}},300)}
if(host==='open.spotify.com'){const all=new Set();let muted=false;const play=HTMLMediaElement.prototype.play;HTMLMediaElement.prototype.play=function(){all.add(this);return play.apply(this,arguments)};setInterval(()=>{const data=navigator.mediaSession&&navigator.mediaSession.metadata;const ad=/advertisement|iklan/i.test(document.title+' '+(data?data.title:''));if(ad!==muted){muted=ad;all.forEach(e=>e.muted=ad)}},500)}})()"""

private const val HIDE_ADS = """(()=>{if(window.__ob)return;window.__ob=1;const s=document.createElement('style');s.textContent='ins.adsbygoogle,[id^="google_ads"],[id^="div-gpt-ad"],iframe[src*="doubleclick"],.ad-banner,.adsbox,.advertisement{display:none!important}';document.documentElement.appendChild(s);
const bad=/slot|gacor|togel|judi|casino|bet\d|maxwin/i,hide=e=>e.style.setProperty('display','none','important');
const seen=new WeakSet(),run=()=>document.querySelectorAll('a[href]').forEach(a=>{if(seen.has(a))return;if(a.firstElementChild)seen.add(a);const out=a.host&&a.host!==location.host,img=a.querySelector('img');if(out&&(bad.test(a.href)||img&&(/\.gif/i.test(img.src)||/sponsored|nofollow/.test(a.rel)||bad.test(img.alt))))hide(a);else if(out){const c=getComputedStyle(a),r=a.getBoundingClientRect();if(/fixed|absolute/.test(c.position)&&r.width*r.height>innerWidth*innerHeight/2)hide(a)}});
let t=0;new MutationObserver(()=>{if(!t)t=setTimeout(()=>{t=0;run()},2000)}).observe(document.documentElement,{childList:true,subtree:true});run()})()"""

class Browser(private val context: Context) {
    var category by mutableStateOf(0)
    var gpsOn by mutableStateOf(context.getSharedPreferences("orbit", 0).getBoolean("gpsOn", false))
    var gpsLat by mutableStateOf(context.getSharedPreferences("orbit", 0).getString("gpsLat", null)?.toDoubleOrNull() ?: -6.2)
    var gpsLon by mutableStateOf(context.getSharedPreferences("orbit", 0).getString("gpsLon", null)?.toDoubleOrNull() ?: 106.816)
    var showGps by mutableStateOf(false)
    private val spoofs = mutableMapOf<WebView, ScriptHandler>()

    private fun spoof(web: WebView) {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) return
        spoofs.remove(web)?.remove()
        if (!gpsOn) return
        val script = """(()=>{const g=navigator.geolocation;if(!g)return;const p=()=>({coords:{latitude:$gpsLat,longitude:$gpsLon,accuracy:20,altitude:null,altitudeAccuracy:null,heading:null,speed:null},timestamp:Date.now()});
g.getCurrentPosition=s=>{setTimeout(()=>s(p()),60)};g.watchPosition=s=>{setTimeout(()=>s(p()),60);return 1};g.clearWatch=()=>{};
if(navigator.permissions){const q=navigator.permissions.query.bind(navigator.permissions);navigator.permissions.query=d=>d&&d.name==='geolocation'?Promise.resolve({state:'granted',onchange:null,addEventListener(){},removeEventListener(){}}):q(d)}})()"""
        spoofs[web] = WebViewCompat.addDocumentStartJavaScript(web, script, setOf("*"))
    }

    fun setGps(on: Boolean, lat: Double = gpsLat, lon: Double = gpsLon) {
        if (on && !WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) return toast("Update Android System WebView to use Fake GPS")
        gpsOn = on
        gpsLat = lat
        gpsLon = lon
        prefs.edit().putBoolean("gpsOn", on).putString("gpsLat", lat.toString()).putString("gpsLon", lon.toString()).apply()
        tabs.forEach { spoof(it.web) }
        tab.web.reload()
        toast(if (on) "Fake GPS is on" else "Fake GPS is off")
    }

    val logins = mutableStateMapOf<String, String>()
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private var online = connectivity.activeNetwork != null
    val prefs = context.getSharedPreferences("orbit", Context.MODE_PRIVATE)
    val tabs = mutableStateListOf<Tab>()
    var index by mutableStateOf(0)
    var desktop by mutableStateOf(prefs.getBoolean("desktop", false))
    var offline by mutableStateOf(prefs.getBoolean("offline", true))
    var homepage by mutableStateOf(prefs.getString("home", "").orEmpty().ifBlank { engines[0].second })
    var adblock by mutableStateOf(prefs.getBoolean("adblock", true))
    var shape by mutableStateOf(prefs.getInt("shape", 6))
    var loader by mutableStateOf(prefs.getInt("loader", 0))
    var orbX by mutableStateOf(prefs.getFloat("x", 1f))
    var orbY by mutableStateOf(prefs.getFloat("y", 0.5f))
    var orbSize by mutableStateOf(prefs.getInt("size", 68))
    var media by mutableStateOf<Media?>(null)
    var preview by mutableStateOf<Job?>(null)
    var slide by mutableStateOf<Slide?>(null)
    var openLink by mutableStateOf<String?>(null)
    var orbRect by mutableStateOf(androidx.compose.ui.geometry.Rect.Zero)
    var tabRect by mutableStateOf(androidx.compose.ui.geometry.Rect.Zero)
    private val authHosts = setOf("accounts.google.com", "appleid.apple.com", "login.microsoftonline.com", "www.facebook.com", "m.facebook.com", "github.com", "login.live.com")

    fun startDemo(): Tab {
        tabs.firstOrNull { it.group == "Tutorial" }?.let {
            index = tabs.indexOf(it)
            return it
        }
        val demo = listOf("https://m.youtube.com/", "https://www.pinterest.com/", "https://m.facebook.com/").map { link ->
            newTab(false).also {
                it.group = "Tutorial"
                it.web.loadUrl(link)
            }
        }
        index = tabs.indexOf(demo[0])
        return demo[0]
    }

    fun endDemo(origin: Tab) {
        tabs.filter { it.group == "Tutorial" }.forEach { close(it) }
        slide = null
        if (origin in tabs) index = tabs.indexOf(origin)
    }

    fun swipe(dir: Int) {
        if (slide != null) return
        val current = tab
        val members = tabs.filter { it.group == current.group }
        if (current.group.isEmpty() || members.size < 2) return Notice.show("Sliding works only inside tab groups")
        val next = members[(members.indexOf(current) + dir + members.size) % members.size]
        slide = Slide(current, next, dir)
        index = tabs.indexOf(next)
    }
    var video by mutableStateOf<String?>(null)
    var fullscreen by mutableStateOf<View?>(null)
    val banned = mutableStateListOf<String>().apply { addAll(prefs.getStringSet("banned", emptySet()).orEmpty()) }

    fun isBanned(host: String?) = host != null && banned.any { host == it || host.endsWith(".$it") }

    fun ban(input: String) {
        val text = input.trim().lowercase()
        val host = Uri.parse(if ("://" in text) text else "https://$text").host?.removePrefix("www.")
        if (host == null || '.' !in host) return toast("Invalid address")
        if (host !in banned) banned.add(host)
        prefs.edit().putStringSet("banned", banned.toSet()).apply()
        toast("$host blocked")
    }

    fun unban(host: String) {
        banned.remove(host)
        prefs.edit().putStringSet("banned", banned.toSet()).apply()
    }

    fun mute(target: Tab, value: Boolean) {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.MUTE_AUDIO)) return toast("Update WebView to mute tabs")
        WebViewCompat.setAudioMuted(target.web, value)
        target.muted = value
    }

    private fun guard(target: Tab) {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) return
        target.guard?.remove()
        target.guard = if (adblock) WebViewCompat.addDocumentStartJavaScript(target.web, "$GUARD;\n$SKIP_ADS", setOf("*")) else null
    }
    private var exit: WebChromeClient.CustomViewCallback? = null

    private fun immersive(on: Boolean) {
        val activity = context as Activity
        val bars = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars.hide(WindowInsetsCompat.Type.systemBars())
        activity.requestedOrientation = if (on) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }

    fun exitFullscreen() {
        val view = fullscreen ?: return
        fullscreen = null
        (view.parent as? ViewGroup)?.removeView(view)
        immersive(false)
        exit?.onCustomViewHidden()
        exit = null
    }
    var orbVersion by mutableStateOf(0)
    @Volatile private var hosts = emptySet<String>()
    private var devtools: String? = null
    val searches = mutableStateListOf<String>()
    val history = mutableStateListOf<Visit>()
    val tab get() = tabs[index]

    init {
        runCatching {
            val array = JSONArray(prefs.getString("history", "[]"))
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                history.add(Visit(item.getString("t"), item.getString("u"), item.optLong("w")))
            }
        }
        runCatching {
            val array = JSONArray(prefs.getString("searches", "[]"))
            for (i in 0 until array.length()) searches.add(array.getString(i))
        }
        current = this
        loadLogins()
        restoreTabs()
        loadHosts()
        watchNetwork()
    }

    fun saveTabs() {
        tabs.forEach { rememberLogin(it.url) }
        val saved = tabs.filter { it.group != "Tutorial" && it.url.startsWith("http") }
        val array = JSONArray()
        saved.forEach { array.put(JSONObject().put("u", it.url).put("g", it.group).put("p", it.pinned).put("t", it.title)) }
        prefs.edit().putString("tabs", array.toString()).putInt("currentIndex", saved.indexOf(tab).coerceAtLeast(0)).apply()
    }

    private fun restoreTabs() {
        val saved = runCatching { JSONArray(prefs.getString("tabs", "[]")) }.getOrDefault(JSONArray())
        for (i in 0 until saved.length()) {
            val item = saved.getJSONObject(i)
            val restored = newTab(false)
            restored.url = item.getString("u")
            restored.title = item.optString("t")
            restored.group = item.optString("g")
            restored.pinned = item.optBoolean("p")
            restored.web.loadUrl(restored.url)
        }
        if (tabs.isEmpty()) newTab() else index = prefs.getInt("currentIndex", 0).coerceIn(0, tabs.lastIndex)
    }

    companion object {
        var current: Browser? = null
    }

    private fun loadHosts() = thread {
        val file = File(context.filesDir, "hosts")
        fun parse() {
            if (file.exists()) hosts = file.useLines { lines -> lines.filter { it.startsWith("0.0.0.0 ") }.map { it.substring(8).substringBefore(' ') }.toHashSet() }
        }
        runCatching {
            parse()
            if (System.currentTimeMillis() - file.lastModified() > 7 * 86400000L) {
                val temp = File(context.filesDir, "hosts.tmp")
                URL("https://raw.githubusercontent.com/StevenBlack/hosts/master/alternates/gambling/hosts").openStream().use { input -> temp.outputStream().use { input.copyTo(it) } }
                temp.renameTo(file)
                parse()
            }
        }
    }

    private fun blocked(host: String): Boolean {
        if (verification.containsMatchIn(host)) return false
        if (engines.any { host == Uri.parse(it.second).host }) return false
        if (gambling.containsMatchIn(host) || adHosts.any { host == it || host.endsWith(".$it") }) return true
        return generateSequence(host) { it.substringAfter('.', "").takeIf { rest -> '.' in rest } }.any { it in hosts }
    }

    fun setOrbImage(uri: Uri) {
        runCatching {
            context.contentResolver.openInputStream(uri)!!.use { input -> File(context.filesDir, "orb").outputStream().use { input.copyTo(it) } }
        }.onSuccess {
            orbVersion++
            style(5, loader)
        }.onFailure { toast("Unable to read image") }
    }

    fun inspect() {
        val target = tab
        fun show() = target.web.evaluateJavascript("if(!window.__dev){(function(){try{eruda.init({tool:['console','elements','network','resources','sources','info','snippets','settings'],defaults:{displaySize:70,transparency:1,theme:'Dark'}});[window.erudaMonitor,window.erudaFeatures,window.erudaTiming,window.erudaCode].forEach(p=>p&&eruda.add(p))}catch(e){}window.__dev=1;eruda.show('elements')})()}else{window.__dev=3-window.__dev;window.__dev==1?eruda.show('elements'):eruda.hide()}", null)
        if (devtools != null) return show().also { Notice.show("Elements tab: tap the select icon, then touch any element") }
        Notice.show("Loading Inspect Element...")
        thread {
            val code = runCatching {
                listOf("eruda@3.4.3/eruda.min.js", "eruda-monitor@1.1.2/eruda-monitor.min.js", "eruda-features@2.1.0/eruda-features.min.js", "eruda-timing@2.0.1/eruda-timing.min.js", "eruda-code@2.2.0/eruda-code.min.js")
                    .joinToString("\n") { "(function(define,module,exports){" + URL("https://cdn.jsdelivr.net/npm/$it").readText() + "\n}).call(window);" }
            }.getOrNull()
            target.view.post {
                if (code == null) return@post Notice.show("Unable to load Inspect Element")
                target.web.evaluateJavascript(code, null)
                devtools = code
                show()
                Notice.show("Elements tab: tap the select icon, then touch any element")
            }
        }
    }

    private fun saveSearches() = prefs.edit().putString("searches", JSONArray(searches.toList()).toString()).apply()

    fun findVideo() {
        val target = tab
        video = null
        val script = "(()=>{const v=[...document.querySelectorAll('video')],e=v.find(n=>!n.paused)||v.find(n=>n.currentTime>0);return e?e.currentSrc||e.src:''})()"
        target.web.evaluateJavascript(script) { result ->
            val playing = result.trim('"')
            video = playing.takeIf { it.startsWith("http") }
                ?: target.videos.firstOrNull { it.contains(".m3u8") }
                ?: target.videos.lastOrNull()
        }
    }

    fun saveVideo(url: String) {
        save(url)
    }

    fun toggleAds() {
        adblock = !adblock
        prefs.edit().putBoolean("adblock", adblock).apply()
        tabs.forEach { guard(it) }
        tab.web.reload()
        toast(if (adblock) "Ad blocker on" else "Ad blocker off")
    }

    fun resize(value: Int) {
        orbSize = value
        prefs.edit().putInt("size", value).apply()
    }

    fun style(newShape: Int, newLoader: Int) {
        shape = newShape
        loader = newLoader
        prefs.edit().putInt("shape", shape).putInt("loader", loader).apply()
    }

    fun copy(text: String) {
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("url", text))
        toast("Copied")
    }

    fun save(url: String) = download(url, tab.web.settings.userAgentString, null, MimeTypeMap.getSingleton().getMimeTypeFromExtension(MimeTypeMap.getFileExtensionFromUrl(url)))

    fun lens(item: Media) {
        val source = item.frame.ifEmpty { item.url }
        if (source.startsWith("data:")) upload(tab, source.substringAfter(","))
        else if (source.startsWith("http") && !(item.video && item.frame.isEmpty())) open("https://lens.google.com/uploadbyurl?url=${Uri.encode(source)}")
        else toast("This video cannot be searched")
    }

    private fun upload(target: Tab, data: String) {
        val html = """<form method="post" enctype="multipart/form-data" action="https://lens.google.com/v3/upload?ep=ccm&st=${System.currentTimeMillis()}"><input type="file" name="encoded_image"></form>
<script>const b=atob("$data"),a=new Uint8Array(b.length);for(let i=0;i<b.length;i++)a[i]=b.charCodeAt(i);const d=new DataTransfer();d.items.add(new File([a],"image.jpg",{type:"image/jpeg"}));document.forms[0][0].files=d.files;document.forms[0].submit()</script>"""
        target.web.loadDataWithBaseURL("https://lens.google.com/", html, "text/html", "utf-8", null)
    }

    private fun probe(web: WebView, x: Float, y: Float, image: String?) {
        val script = """(()=>{const v=window.visualViewport,l=document.elementsFromPoint(v.offsetLeft+$x*v.width,v.offsetTop+$y*v.height);
let e=l.find(n=>n.tagName==='VIDEO');if(e){let f='';try{const c=document.createElement('canvas');c.width=e.videoWidth;c.height=e.videoHeight;c.getContext('2d').drawImage(e,0,0);if(c.width)f=c.toDataURL('image/jpeg',0.8)}catch(_){}
return{u:e.currentSrc||e.src,v:true,f:f||e.poster}}e=l.find(n=>n.tagName==='IMG');return e?{u:e.currentSrc||e.src,v:false,f:''}:null})()"""
        web.evaluateJavascript(script) { result ->
            val found = runCatching { JSONObject(result) }.getOrNull()
            if (found != null) media = Media(found.getString("u"), found.getBoolean("v"), found.optString("f"))
            else if (image != null) media = Media(image, false, "")
        }
    }

    private fun lockRefresh(web: WebView, x: Float, y: Float) {
        val target = tabs.firstOrNull { it.web == web } ?: return
        if (target.locked) return
        val script = """(()=>{const v=window.visualViewport,d=document.scrollingElement||document.documentElement;let e=document.elementFromPoint($x*v.width,$y*v.height);
for(;e&&e!==d&&e!==document.body;e=e.parentElement){const c=getComputedStyle(e);if(c.scrollSnapType!=='none'||/auto|scroll/.test(c.overflowY)&&e.scrollTop>0)return true}
return d.scrollHeight<=innerHeight+2&&!!document.querySelector('video')})()"""
        web.evaluateJavascript(script) { target.locked = it == "true" }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun longPress(web: WebView) {
        var x = 0f
        var y = 0f
        web.setOnTouchListener { _, event ->
            x = event.x / web.width
            y = event.y / web.height
            if (event.actionMasked == MotionEvent.ACTION_DOWN) lockRefresh(web, x, y)
            false
        }
        web.setOnContextClickListener { web.performLongClick() }
        web.setOnLongClickListener {
            val hit = web.hitTestResult
            val image = hit.extra.takeIf { hit.type == WebView.HitTestResult.IMAGE_TYPE || hit.type == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE }
            probe(web, x, y, image)
            image != null
        }
    }

    fun forget(text: String) {
        searches.remove(text)
        saveSearches()
    }

    private fun toast(text: String) = Notice.show(text)

    fun removeVisit(visit: Visit) {
        history.remove(visit)
        saveHistory()
    }

    private fun saveHistory() {
        val array = JSONArray()
        history.forEach { array.put(JSONObject().put("t", it.title).put("u", it.url).put("w", it.time)) }
        prefs.edit().putString("history", array.toString()).apply()
    }

    fun newTab(load: Boolean = true): Tab {
        val web = OrbitWebView(context)
        val view = RefreshLayout(context)
        val tab = Tab(web, view)
        setup(tab)
        view.addView(web, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        view.setOnChildScrollUpCallback { _, _ -> web.scrollY > 0 || tab.locked }
        view.onDown = { x, y -> tab.locked = x < refreshX || x > refreshX + refreshW || y < refreshY || y > refreshY + refreshH }
        view.setOnRefreshListener { web.reload() }
        tabs.add(tab)
        index = tabs.lastIndex
        if (load) goHome()
        return tab
    }

    fun close(target: Tab) {
        val i = tabs.indexOf(target)
        if (i < 0) return
        if (tabs.size == 1) newTab()
        val active = tab
        tabs.remove(target)
        index = tabs.indexOf(active).takeIf { it >= 0 } ?: i.coerceAtMost(tabs.lastIndex)
        target.view.removeView(target.web)
        Player.clear(target.web)
        spoofs.remove(target.web)
        target.web.destroy()
    }

    fun open(input: String) {
        val text = input.trim()
        if (text.isEmpty()) return
        if (!isAddress(text)) {
            searches.remove(text)
            searches.add(0, text)
            while (searches.size > 50) searches.removeAt(searches.lastIndex)
            saveSearches()
        }
        if (isAddress(text) && isBanned(Uri.parse(toUrl(text, "")).host)) return toast("This site is blocked")
        val search = engines.firstOrNull { it.second == homepage }?.third ?: engines[0].third
        tab.web.loadUrl(toUrl(text, search))
    }

    fun goHome() = tab.web.loadUrl(toUrl(homepage, engines[0].third))

    fun back() {
        val child = tab
        val parent = child.parent
        if (child.web.canGoBack()) child.web.goBack()
        else if (parent != null && parent in tabs) {
            index = tabs.indexOf(parent)
            close(child)
        }
    }

    fun forward() {
        if (tab.web.canGoForward()) tab.web.goForward()
    }

    fun saveHome(value: String) {
        homepage = value.trim().ifBlank { engines[0].second }
        prefs.edit().putString("home", homepage).apply()
        toast("Homepage saved")
        goHome()
    }

    private fun apply(web: WebView) = web.settings.run {
        val mobile = WebSettings.getDefaultUserAgent(context).replace("; wv", "").replace("Version/4.0 ", "")
        userAgentString = if (desktop) mobile.replace(Regex("\\(Linux[^)]*\\)"), "(X11; Linux x86_64)").replace("Mobile ", "") else mobile
        cacheMode = if (offline && !online) WebSettings.LOAD_CACHE_ELSE_NETWORK else WebSettings.LOAD_DEFAULT
    }

    fun toggle(desktopMode: Boolean, offlineMode: Boolean) {
        val reload = desktopMode != desktop
        desktop = desktopMode
        offline = offlineMode
        prefs.edit().putBoolean("desktop", desktop).putBoolean("offline", offline).apply()
        tabs.forEach { apply(it.web) }
        if (reload) tabs.forEach { it.web.reload() }
    }

    fun clearData() {
        history.clear()
        searches.clear()
        saveSearches()
        saveHistory()
        tabs.forEach {
            it.web.clearCache(true)
            it.web.clearHistory()
            it.web.clearFormData()
        }
        toast("History and cache cleared")
    }

    private fun watchNetwork() {
        connectivity.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = update(true)

            override fun onLost(network: Network) = update(false)

            private fun update(value: Boolean) {
                Handler(Looper.getMainLooper()).post {
                    online = value
                    tabs.forEach { apply(it.web) }
                }
            }
        })
    }

    private fun saveLogins() {
        prefs.edit().putString("logins", JSONObject(logins.toMap()).toString()).apply()
    }

    private fun loadLogins() {
        runCatching {
            val saved = JSONObject(prefs.getString("logins", "{}"))
            val manager = CookieManager.getInstance()
            saved.keys().forEach { host ->
                val header = saved.getString(host)
                logins[host] = header
                val link = "https://$host"
                if (manager.getCookie(link).isNullOrBlank()) header.split("; ").filter { it.contains('=') }.forEach {
                    manager.setCookie(link, "$it; Max-Age=31536000; Path=/; Secure")
                }
            }
            manager.flush()
        }
    }

    fun rememberLogin(url: String) {
        if (!url.startsWith("http")) return
        val host = Uri.parse(url).host ?: return
        val header = CookieManager.getInstance().getCookie(url).orEmpty()
        if (header.isBlank()) {
            if (logins.remove(host) != null) saveLogins()
            return
        }
        if (logins[host] == header) return
        logins[host] = header
        while (logins.size > 300) logins.remove(logins.keys.first())
        saveLogins()
    }

    fun deleteLogin(host: String) {
        val manager = CookieManager.getInstance()
        val names = (logins[host].orEmpty().split("; ") + manager.getCookie("https://$host").orEmpty().split("; "))
            .map { it.substringBefore('=') }.filter { it.isNotBlank() }.toSet()
        val parts = host.split('.')
        val domains = (0..(parts.size - 2).coerceAtLeast(0)).map { parts.drop(it).joinToString(".") }
        names.forEach { name ->
            manager.setCookie("https://$host", "$name=; Max-Age=0; Path=/")
            domains.forEach { manager.setCookie("https://$host", "$name=; Domain=$it; Max-Age=0; Path=/") }
        }
        manager.flush()
        WebStorage.getInstance().deleteOrigin("https://$host")
        logins.remove(host)
        saveLogins()
        toast("Login data for $host deleted")
    }

    fun clearAllLogins() {
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
        WebStorage.getInstance().deleteAllData()
        logins.clear()
        saveLogins()
        toast("All login data deleted")
    }

    var editArea by mutableStateOf<String?>(null)
    var refreshX by mutableStateOf(prefs.getFloat("refreshX", 0f))
    var refreshY by mutableStateOf(prefs.getFloat("refreshY", 0.12f))
    var refreshW by mutableStateOf(prefs.getFloat("refreshW", 1f))
    var refreshH by mutableStateOf(prefs.getFloat("refreshH", 0.38f))

    fun saveRefreshArea(x: Float, y: Float, width: Float, height: Float) {
        refreshX = x
        refreshY = y
        refreshW = width
        refreshH = height
        prefs.edit().putFloat("refreshX", x).putFloat("refreshY", y).putFloat("refreshW", width).putFloat("refreshH", height).apply()
        toast("Refresh area saved")
    }

    var orbSide by mutableStateOf(prefs.getInt("orbSide", 0))
    var translateRect by mutableStateOf(androidx.compose.ui.geometry.Rect.Zero)
    var trFrom by mutableStateOf(prefs.getString("trFrom", "auto").orEmpty())
    var trTo by mutableStateOf(prefs.getString("trTo", "id").orEmpty())

    fun moveOrb(side: Int) {
        orbSide = side
        prefs.edit().putInt("orbSide", side).apply()
    }

    fun setTranslate(from: String, to: String) {
        trFrom = from
        trTo = to
        prefs.edit().putString("trFrom", from).putString("trTo", to).apply()
    }

    fun translate() {
        val current = Uri.parse(tab.url)
        val host = current.host.orEmpty()
        val source = when {
            host == "translate.google.com" -> current.getQueryParameter("u") ?: tab.url
            host.endsWith(".translate.goog") -> {
                val original = host.removeSuffix(".translate.goog").replace("--", "|").replace('-', '.').replace('|', '-')
                val clean = current.buildUpon().authority(original).clearQuery()
                current.queryParameterNames.filterNot { it.startsWith("_x_tr_") }.forEach { key -> current.getQueryParameters(key).forEach { clean.appendQueryParameter(key, it) } }
                clean.build().toString()
            }
            else -> tab.url
        }
        if (source.startsWith("http")) open("https://translate.google.com/translate?sl=$trFrom&tl=$trTo&u=${Uri.encode(source)}")
    }

    fun searchImage(uri: Uri) {
        val target = tab
        thread {
            val data = runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, bounds) }
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1200) sample *= 2
                val options = BitmapFactory.Options().apply { inSampleSize = sample }
                val bitmap = context.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, options) }!!
                val out = ByteArrayOutputStream()
                bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
                Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            }.getOrNull()
            target.view.post {
                if (data == null) return@post toast("Unable to read image")
                upload(target, data)
            }
        }
    }

    private fun download(url: String, agent: String, disposition: String?, mime: String?) {
        if (!url.startsWith("http")) return toast("This download type is not supported")
        val name = if (url.substringBefore('?').endsWith(".m3u8")) "video-${System.currentTimeMillis()}.ts" else URLUtil.guessFileName(url, disposition, mime)
        DownloadService.add(context, url, agent, tab.url, name, mime.orEmpty())
        toast("Downloading $name")
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setup(tab: Tab) = tab.web.run {
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        settings.builtInZoomControls = true
        settings.displayZoomControls = false
        settings.setSupportMultipleWindows(true)
        settings.mediaPlaybackRequiresUserGesture = false
        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
        apply(this)
        longPress(this)
        guard(tab)
        spoof(tab.web)
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            tab.web.addJavascriptInterface(Player.bridge(tab.web), "OrbitMedia")
            WebViewCompat.addDocumentStartJavaScript(tab.web, Player.SCRIPT, setOf("*"))
        }
        setDownloadListener { url, agent, disposition, mime, _ -> download(url, agent, disposition, mime) }
        webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                tab.progress = newProgress
                if (newProgress == 100) tab.view.isRefreshing = false
            }

            override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                if (fullscreen != null) return callback.onCustomViewHidden()
                fullscreen = view
                exit = callback
                view.setBackgroundColor(android.graphics.Color.BLACK)
                ((this@Browser.context as Activity).window.decorView as ViewGroup).addView(view, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
                immersive(true)
            }

            override fun onHideCustomView() = exitFullscreen()

            override fun onReceivedTitle(view: WebView, title: String) {
                tab.title = title
            }

            override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message): Boolean {
                if (!isUserGesture || (adblock && fullscreen != null)) return false
                val link = view.hitTestResult.type.let { it == WebView.HitTestResult.SRC_ANCHOR_TYPE || it == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE }
                val source = if (link) "" else Uri.parse(tab.url).host.orEmpty()
                val child = newTab(false)
                child.opener = source
                child.parent = tab
                (resultMsg.obj as WebView.WebViewTransport).webView = child.web
                resultMsg.sendToTarget()
                return true
            }

            override fun onCloseWindow(window: WebView) = close(tab)
        }
        webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                Player.clear(view)
                tab.videos.clear()
                val host = Uri.parse(url).host
                val opener = tab.opener
                if (host != null) {
                    tab.opener = null
                    if (isBanned(host) || (adblock && opener != null && (blocked(host) || (host !in authHosts && opener.isNotEmpty() && host != opener)))) view.post {
                        if (isBanned(host) && view.canGoBack()) view.goBack() else if (tab.parent != null) {
                            tab.parent?.let { if (it in tabs) index = tabs.indexOf(it) }
                            close(tab)
                        }
                    }
                }
                tab.url = url
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) Gaze.react(Mood.ERROR, 5000)
            }

            override fun onPageFinished(view: WebView, url: String) {
                if (view == this@Browser.tab.web && url.startsWith("http")) Gaze.react(Mood.DONE, 900)
                if (Uri.parse(url).host.orEmpty().endsWith(".translate.goog")) {
                    view.evaluateJavascript("(()=>{const s=document.createElement('style');s.textContent='#gt-nvframe,.goog-te-banner-frame{display:none!important}html,body{margin-top:0!important;top:0!important}';document.documentElement.appendChild(s)})()", null)
                }
                if (!url.startsWith("http")) return
                CookieManager.getInstance().flush()
                rememberLogin(url)
                saveTabs()
                if (adblock) view.evaluateJavascript(HIDE_ADS, null)
                history.removeAll { it.url == url }
                history.add(0, Visit(view.title.orEmpty(), url))
                while (history.size > 200) history.removeAt(history.lastIndex)
                saveHistory()
            }

            override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                tab.url = url
                tab.canBack = view.canGoBack()
            }

            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                val host = request.url.host ?: return null
                val ad = isBanned(host) || (adblock && !request.isForMainFrame && blocked(host))
                val path = request.url.path.orEmpty().lowercase()
                if (!ad && listOf(".m3u8", ".mp4", ".webm").any { path.endsWith(it) }) {
                    val link = request.url.toString()
                    view.post { if (link !in tab.videos) tab.videos.add(link) }
                }
                if (!ad) return null
                return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
            }

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val scheme = request.url.scheme
                if (scheme == "http" || scheme == "https") {
                    val host = request.url.host.orEmpty()
                    val stop = isBanned(host) || (adblock && blocked(host))
                    if (stop && request.isForMainFrame) {
                        toast("Blocked: $host")
                        if (view.url.isNullOrEmpty() && tab.parent != null) view.post {
                            tab.parent?.let { if (it in tabs) index = tabs.indexOf(it) }
                            close(tab)
                        }
                    }
                    return stop
                }
                if (scheme == "intent") {
                    val fallback = runCatching { Intent.parseUri(request.url.toString(), Intent.URI_INTENT_SCHEME).getStringExtra("browser_fallback_url") }.getOrNull()
                    if (fallback?.startsWith("http") == true) view.loadUrl(fallback)
                } else if (request.hasGesture()) {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, request.url)) }
                }
                return true
            }
        }
    }
}

class RefreshLayout(context: Context) : SwipeRefreshLayout(context) {
    var onDown: (Float, Float) -> Unit = { _, _ -> }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN && width > 0 && height > 0) onDown(event.x / width, event.y / height)
        return super.dispatchTouchEvent(event)
    }
}
