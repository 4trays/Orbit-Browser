package com.fourcollective.orbit

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Message
import android.util.Base64
import android.view.ViewGroup.LayoutParams
import android.webkit.*
import android.widget.Toast
import androidx.compose.runtime.*
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import kotlin.concurrent.thread

data class Visit(val title: String, val url: String)

class Tab(val web: WebView, val view: SwipeRefreshLayout) {
    var url by mutableStateOf("")
    var title by mutableStateOf("")
    var progress by mutableStateOf(100)
    var home by mutableStateOf(true)
}

fun toUrl(input: String): String {
    val text = input.trim()
    return when {
        text.startsWith("http://") || text.startsWith("https://") -> text
        !text.contains(' ') && text.contains('.') -> "https://$text"
        else -> "https://www.google.com/search?q=${Uri.encode(text)}"
    }
}

fun pretty(url: String): String {
    val uri = Uri.parse(url)
    val host = uri.host?.removePrefix("www.") ?: return url
    val query = if (uri.path == "/search") uri.getQueryParameter("q") else null
    return if (query != null) "$host › $query" else host + uri.path.orEmpty().trimEnd('/').replace("/", " › ")
}

class Browser(private val context: Context) {
    val prefs = context.getSharedPreferences("orbit", Context.MODE_PRIVATE)
    val tabs = mutableStateListOf<Tab>()
    var index by mutableStateOf(0)
    var desktop by mutableStateOf(prefs.getBoolean("desktop", false))
    var offline by mutableStateOf(prefs.getBoolean("offline", false))
    var homepage by mutableStateOf(prefs.getString("home", "").orEmpty())
    val history = mutableStateListOf<Visit>()
    val tab get() = tabs[index]

    init {
        runCatching {
            val array = JSONArray(prefs.getString("history", "[]"))
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                history.add(Visit(item.getString("t"), item.getString("u")))
            }
        }
        newTab()
    }

    private fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

    private fun saveHistory() {
        val array = JSONArray()
        history.forEach { array.put(JSONObject().put("t", it.title).put("u", it.url)) }
        prefs.edit().putString("history", array.toString()).apply()
    }

    fun newTab(load: Boolean = true): Tab {
        val web = WebView(context)
        val view = SwipeRefreshLayout(context)
        val tab = Tab(web, view)
        setup(tab)
        view.addView(web, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        view.setOnChildScrollUpCallback { _, _ -> web.scrollY > 0 }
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
        target.web.destroy()
    }

    fun open(input: String) {
        if (input.isBlank()) return
        tab.home = false
        tab.web.loadUrl(toUrl(input))
    }

    fun goHome() {
        if (homepage.isBlank()) tab.home = true else open(homepage)
    }

    fun back() {
        if (tab.web.canGoBack()) tab.web.goBack() else tab.home = true
    }

    fun forward() {
        if (tab.home && tab.url.isNotEmpty()) tab.home = false
        else if (tab.web.canGoForward()) tab.web.goForward()
    }

    fun saveHome(value: String) {
        homepage = value.trim()
        prefs.edit().putString("home", homepage).apply()
        toast("Beranda disimpan")
    }

    private fun apply(web: WebView) = web.settings.run {
        val mobile = WebSettings.getDefaultUserAgent(context).replace("; wv", "").replace("Version/4.0 ", "")
        userAgentString = if (desktop) mobile.replace(Regex("\\(Linux[^)]*\\)"), "(X11; Linux x86_64)").replace("Mobile ", "") else mobile
        cacheMode = if (offline) WebSettings.LOAD_CACHE_ELSE_NETWORK else WebSettings.LOAD_DEFAULT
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
        saveHistory()
        CookieManager.getInstance().removeAllCookies(null)
        WebStorage.getInstance().deleteAllData()
        tabs.forEach {
            it.web.clearCache(true)
            it.web.clearHistory()
            it.web.clearFormData()
        }
        toast("Data penjelajahan dihapus")
    }

    fun translate() {
        if (tab.url.startsWith("http")) open("https://translate.google.com/translate?sl=auto&tl=id&u=${Uri.encode(tab.url)}")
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
                if (data == null) return@post toast("Gambar gagal dibaca")
                target.home = false
                val html = """<form method="post" enctype="multipart/form-data" action="https://lens.google.com/v3/upload?ep=ccm&st=${System.currentTimeMillis()}"><input type="file" name="encoded_image"></form>
<script>const b=atob("$data"),a=new Uint8Array(b.length);for(let i=0;i<b.length;i++)a[i]=b.charCodeAt(i);const d=new DataTransfer();d.items.add(new File([a],"image.jpg",{type:"image/jpeg"}));document.forms[0][0].files=d.files;document.forms[0].submit()</script>"""
                target.web.loadDataWithBaseURL("https://lens.google.com/", html, "text/html", "utf-8", null)
            }
        }
    }

    private fun download(url: String, agent: String, disposition: String?, mime: String?) {
        if (!url.startsWith("http")) return toast("Jenis unduhan ini belum didukung")
        val name = URLUtil.guessFileName(url, disposition, mime)
        runCatching {
            val request = DownloadManager.Request(Uri.parse(url))
                .setTitle(name)
                .setMimeType(mime)
                .addRequestHeader("User-Agent", agent)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            CookieManager.getInstance().getCookie(url)?.let { request.addRequestHeader("Cookie", it) }
            if (Build.VERSION.SDK_INT >= 29) request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)
            else request.setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, name)
            context.getSystemService(DownloadManager::class.java).enqueue(request)
        }.onSuccess { toast("Mengunduh $name") }.onFailure { toast("Unduhan gagal") }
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
        setDownloadListener { url, agent, disposition, mime, _ -> download(url, agent, disposition, mime) }
        webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                tab.progress = newProgress
                if (newProgress == 100) tab.view.isRefreshing = false
            }

            override fun onReceivedTitle(view: WebView, title: String) {
                tab.title = title
            }

            override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message): Boolean {
                if (!isUserGesture) return false
                val child = newTab(false)
                child.home = false
                (resultMsg.obj as WebView.WebViewTransport).webView = child.web
                resultMsg.sendToTarget()
                return true
            }

            override fun onCloseWindow(window: WebView) = close(tab)
        }
        webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                tab.url = url
            }

            override fun onPageFinished(view: WebView, url: String) {
                if (!url.startsWith("http")) return
                history.removeAll { it.url == url }
                history.add(0, Visit(view.title.orEmpty(), url))
                while (history.size > 200) history.removeAt(history.lastIndex)
                saveHistory()
            }

            override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                tab.url = url
            }

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val scheme = request.url.scheme
                if (scheme == "http" || scheme == "https") return false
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
