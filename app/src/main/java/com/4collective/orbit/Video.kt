package com.fourcollective.orbit

import android.app.DownloadManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.compose.runtime.*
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

class Job(val id: Int) {
    val name = "Video $id"
    var done by mutableStateOf(0)
    var total by mutableStateOf(0)
}

val jobs = mutableStateListOf<Job>()

class DownloadService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private var next = 1

    override fun onBind(intent: Intent?): IBinder? = null

    private fun builder() = Notification.Builder(this, "dl")

    private fun progress(job: Job) = builder()
        .setSmallIcon(android.R.drawable.stat_sys_download)
        .setContentTitle(job.name)
        .setOnlyAlertOnce(true)
        .setProgress(job.total, job.done, job.total == 0)
        .build()

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val link = intent?.getStringExtra("link") ?: return START_NOT_STICKY
        val agent = intent.getStringExtra("agent").orEmpty()
        val page = intent.getStringExtra("page").orEmpty()
        val app = applicationContext
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("dl", "Unduhan", NotificationManager.IMPORTANCE_LOW))
        val job = Job(++next + (System.currentTimeMillis() % 100000).toInt())
        jobs.add(job)
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, progress(job), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else startForeground(1, progress(job))
        fun toast(text: String) = main.post { Toast.makeText(app, text, Toast.LENGTH_LONG).show() }
        toast("Mengunduh video")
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
                    job.total = parts.size
                    parts.forEach { part ->
                        connect(URL(url, part), agent, page).use { it.copyTo(out) }
                        job.done++
                        manager.notify(1, progress(job))
                    }
                }
                val mime = if (init != null) "video/mp4" else "video/mp2t"
                @Suppress("DEPRECATION")
                app.getSystemService(DownloadManager::class.java)
                    .addCompletedDownload(output.name, output.name, false, mime, output.absolutePath, output.length(), true)
            }.onSuccess { toast("Video selesai diunduh") }.onFailure {
                manager.notify(job.id, builder().setSmallIcon(android.R.drawable.stat_notify_error).setContentTitle("Unduhan gagal").setContentText(job.name).build())
                file?.delete()
                toast(if (it is IllegalStateException) it.message.orEmpty() else "Unduhan video gagal")
            }
            main.post {
                jobs.remove(job)
                if (jobs.isEmpty()) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    companion object {
        fun start(context: Context, link: String, agent: String, page: String) {
            context.startForegroundService(Intent(context, DownloadService::class.java).putExtra("link", link).putExtra("agent", agent).putExtra("page", page))
        }
    }
}
