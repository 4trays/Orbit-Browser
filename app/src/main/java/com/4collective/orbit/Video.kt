package com.fourcollective.orbit

import android.app.DownloadManager
import android.content.Context
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.widget.Toast
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

private fun connect(url: URL, agent: String, page: String) = (url.openConnection() as HttpURLConnection).apply {
    connectTimeout = 15000
    readTimeout = 30000
    setRequestProperty("User-Agent", agent)
    setRequestProperty("Referer", page)
    CookieManager.getInstance().getCookie(url.toString())?.let { setRequestProperty("Cookie", it) }
}.inputStream

fun saveStream(context: Context, link: String, agent: String, page: String) {
    val app = context.applicationContext
    fun toast(text: String) = Handler(Looper.getMainLooper()).post { Toast.makeText(app, text, Toast.LENGTH_LONG).show() }
    toast("Mengunduh video, jangan tutup aplikasi")
    thread {
        var file: File? = null
        runCatching {
            var url = URL(link)
            fun read() = connect(url, agent, page).bufferedReader().use { it.readText() }.lines().map { it.trim() }
            var lines = read()
            if (lines.any { it.startsWith("#EXT-X-STREAM-INF") }) {
                check(lines.none { it.startsWith("#EXT-X-MEDIA") && "TYPE=AUDIO" in it && "URI=" in it }) { "Audio terpisah belum didukung" }
                val best = lines.indices.filter { lines[it].startsWith("#EXT-X-STREAM-INF") }
                    .maxBy { Regex("[:,]BANDWIDTH=(\\d+)").find(lines[it])?.groupValues?.get(1)?.toLong() ?: 0L }
                url = URL(url, lines.drop(best + 1).first { it.isNotEmpty() && !it.startsWith("#") })
                lines = read()
            }
            check(lines.none { it.startsWith("#EXT-X-KEY") && "METHOD=NONE" !in it }) { "Video terenkripsi, tidak bisa diunduh" }
            check(lines.any { it == "#EXT-X-ENDLIST" }) { "Siaran langsung tidak bisa diunduh" }
            check(lines.none { it.startsWith("#EXT-X-BYTERANGE") }) { "Format stream belum didukung" }
            val init = lines.firstOrNull { it.startsWith("#EXT-X-MAP") }?.substringAfter("URI=\"")?.substringBefore('"')
            val parts = listOfNotNull(init) + lines.filter { it.isNotEmpty() && !it.startsWith("#") }
            val extension = if (init != null) "mp4" else "ts"
            val output = File(app.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "video-${System.currentTimeMillis()}.$extension")
            file = output
            output.outputStream().use { out ->
                parts.forEach { part -> connect(URL(url, part), agent, page).use { it.copyTo(out) } }
            }
            val mime = if (init != null) "video/mp4" else "video/mp2t"
            @Suppress("DEPRECATION")
            app.getSystemService(DownloadManager::class.java)
                .addCompletedDownload(output.name, output.name, false, mime, output.absolutePath, output.length(), true)
        }.onSuccess { toast("Video selesai diunduh") }.onFailure {
            file?.delete()
            toast(if (it is IllegalStateException) it.message.orEmpty() else "Unduhan video gagal")
        }
    }
}
