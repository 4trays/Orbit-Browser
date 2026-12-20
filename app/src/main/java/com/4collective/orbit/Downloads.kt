package com.fourcollective.orbit

import android.app.*
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.text.format.Formatter
import android.os.*
import android.provider.MediaStore
import android.webkit.CookieManager
import android.webkit.MimeTypeMap
import androidx.compose.runtime.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

enum class State { RUNNING, PAUSED, FAILED, DONE }

class Job(val id: Int, val link: String, val agent: String, val page: String, name: String, var mime: String) {
    var name by mutableStateOf(name)
    var state by mutableStateOf(State.RUNNING)
    var done by mutableStateOf(0L)
    var total by mutableStateOf(0L)
    var part by mutableStateOf(0)
    var parts by mutableStateOf(0)
    var uri = ""
    var speed by mutableStateOf(0L)
    var safe = 0L

    fun status(context: android.content.Context): String {
        val doneText = Formatter.formatFileSize(context, done)
        val size = if (total > 0) "$doneText / ${Formatter.formatFileSize(context, total)}" else doneText
        val rate = if (state == State.RUNNING && speed > 0) " · ${Formatter.formatFileSize(context, speed)}/s" else ""
        return when (state) {
            State.RUNNING -> "$size$rate"
            State.PAUSED -> "Paused · $size"
            State.FAILED -> error.ifEmpty { "Failed" }
            State.DONE -> Formatter.formatFileSize(context, total)
        }
    }
    var error by mutableStateOf("")
    @Volatile var run = 0
    val stream get() = link.substringBefore('?').endsWith(".m3u8")
    val percent get() = if (parts > 0) part * 100 / parts else if (total > 0) (done * 100 / total).toInt() else -1
}

object Downloads {
    val jobs = mutableStateListOf<Job>()
    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        runCatching {
            val array = JSONArray(context.getSharedPreferences("orbit", 0).getString("jobs", "[]"))
            for (i in 0 until array.length()) {
                val o = array.getJSONObject(i)
                jobs.add(Job(o.getInt("id"), o.getString("link"), o.getString("agent"), o.getString("page"), o.getString("name"), o.getString("mime")).apply {
                    state = State.valueOf(o.getString("state")).let { if (it == State.RUNNING) State.PAUSED else it }
                    done = o.getLong("done")
                    total = o.getLong("total")
                    part = o.getInt("part")
                    parts = o.getInt("parts")
                    safe = o.optLong("safe")
                    uri = o.getString("uri")
                })
            }
        }
    }

    fun save(context: Context) {
        val array = JSONArray()
        jobs.forEach {
            array.put(JSONObject().put("id", it.id).put("link", it.link).put("agent", it.agent).put("page", it.page).put("name", it.name).put("mime", it.mime)
                .put("state", it.state.name).put("done", it.done).put("total", it.total).put("part", it.part).put("parts", it.parts).put("safe", it.safe).put("uri", it.uri))
        }
        context.getSharedPreferences("orbit", 0).edit().putString("jobs", array.toString()).apply()
    }
}

class DownloadService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private val manager by lazy { getSystemService(NotificationManager::class.java) }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        manager.createNotificationChannel(NotificationChannel("dl", "Downloads", NotificationManager.IMPORTANCE_LOW))
        Downloads.load(this)
        val id = intent?.getIntExtra("id", 0) ?: 0
        val job = Downloads.jobs.firstOrNull { it.id == id }
        foreground(job?.id ?: 1, job?.let { note(it) } ?: builder().setContentTitle("Orbit").build())
        var cancelled = 0
        if (job != null) when (intent?.action) {
            "pause" -> {
                job.run++
                job.state = State.PAUSED
                job.speed = 0
            }
            "resume" -> begin(job)
            "cancel" -> {
                cancel(job)
                cancelled = job.id
            }
        }
        Downloads.save(this)
        promote()
        if (job == null) manager.cancel(1)
        if (cancelled != 0) manager.cancel(cancelled) else if (job != null) show(job)
        return START_NOT_STICKY
    }

    private fun foreground(key: Int, notification: Notification) {
        if (Build.VERSION.SDK_INT >= 29) startForeground(key, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else startForeground(key, notification)
    }

    private fun promote() {
        val running = Downloads.jobs.firstOrNull { it.state == State.RUNNING }
        if (running != null) foreground(running.id, note(running))
        else {
            stopForeground(STOP_FOREGROUND_DETACH)
            stopSelf()
        }
    }

    private fun builder() = Notification.Builder(this, "dl").setSmallIcon(android.R.drawable.stat_sys_download).setOnlyAlertOnce(true)

    private fun action(job: Job, name: String, label: String, icon: Int) = Notification.Action.Builder(
        android.graphics.drawable.Icon.createWithResource(this, icon), label,
        PendingIntent.getForegroundService(this, job.id * 31 + name.hashCode(), intent(this, name, job.id), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    ).build()

    private fun note(job: Job): Notification {
        val running = job.state == State.RUNNING
        val builder = builder().setContentTitle(job.name).setContentText(job.status(this)).setShowWhen(false)
        if (job.state == State.DONE) builder.setSmallIcon(android.R.drawable.stat_sys_download_done)
        else {
            builder.setOngoing(running)
            if (job.state != State.FAILED) builder.setProgress(100, job.percent.coerceAtLeast(0), running && job.percent < 0)
            builder.addAction(if (running) action(job, "pause", "Pause", android.R.drawable.ic_media_pause) else action(job, "resume", "Resume", android.R.drawable.ic_media_play))
            builder.addAction(action(job, "cancel", "Cancel", android.R.drawable.ic_menu_close_clear_cancel))
        }
        return builder.build()
    }

    private fun show(job: Job) = manager.notify(job.id, note(job))

    private fun settle() = promote()

    private fun temp(job: Job) = File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), ".part-${job.id}")

    private fun cancel(job: Job) {
        job.run++
        Downloads.jobs.remove(job)
        manager.cancel(job.id)
        thread { synchronized(job) { temp(job).delete() } }
    }

    private fun begin(job: Job) {
        val run = ++job.run
        job.state = State.RUNNING
        show(job)
        thread {
            synchronized(job) {
                if (run != job.run) return@thread
                val result = runCatching { if (job.stream) segments(job, run) else direct(job, run) }
                if (run != job.run) return@thread
                val saved = result.mapCatching { publish(job) }
                main.post {
                    if (run != job.run) return@post
                    saved.onSuccess { job.state = State.DONE }.onFailure {
                        job.state = State.FAILED
                        job.error = if (it is IllegalStateException) it.message.orEmpty() else "Download failed"
                    }
                    Downloads.save(this)
                    show(job)
                    settle()
                }
            }
        }
    }

    private fun connect(job: Job, url: URL, from: Long = 0) = (url.openConnection() as HttpURLConnection).apply {
        connectTimeout = 15000
        readTimeout = 30000
        setRequestProperty("User-Agent", job.agent)
        setRequestProperty("Referer", job.page)
        setRequestProperty("Accept-Encoding", "identity")
        CookieManager.getInstance().getCookie(url.toString())?.let { setRequestProperty("Cookie", it) }
        if (from > 0) setRequestProperty("Range", "bytes=$from-")
    }

    private fun copy(job: Job, run: Int, connection: HttpURLConnection, file: RandomAccessFile) {
        val buffer = ByteArray(65536)
        var last = 0L
        var lastBytes = file.filePointer
        connection.inputStream.use { input ->
            while (run == job.run) {
                val count = input.read(buffer)
                if (count < 0) break
                file.write(buffer, 0, count)
                job.done = file.filePointer
                if (System.currentTimeMillis() - last > 700) {
                    val now = System.currentTimeMillis()
                    if (last > 0) job.speed = (file.filePointer - lastBytes) * 1000 / (now - last).coerceAtLeast(1)
                    lastBytes = file.filePointer
                    last = now
                    main.post { if (run == job.run) show(job) }
                }
            }
        }
    }

    private fun direct(job: Job, run: Int) = RandomAccessFile(temp(job), "rw").use { file ->
        val connection = connect(job, URL(job.link), file.length())
        val code = connection.responseCode
        if (code != 416 || file.length() != job.total) {
            check(code in 200..299) { "Server refused ($code)" }
            if (code == 206) file.seek(file.length()) else file.setLength(0)
            val length = connection.contentLengthLong
            job.total = if (length > 0) file.filePointer + length else 0
            copy(job, run, connection, file)
            check(run != job.run || job.total == 0L || file.length() >= job.total) { "Connection lost" }
        }
    }

    private fun segments(job: Job, run: Int) {
        var url = URL(job.link)
        fun read() = connect(job, url).inputStream.bufferedReader().use { it.readText() }.lines().map { it.trim() }
        var lines = read()
        if (lines.any { it.startsWith("#EXT-X-STREAM-INF") }) {
            check(lines.none { it.startsWith("#EXT-X-MEDIA") && "TYPE=AUDIO" in it && "URI=" in it }) { "Separate audio tracks are not supported" }
            val best = lines.indices.filter { lines[it].startsWith("#EXT-X-STREAM-INF") }
                .maxBy { Regex("[:,]BANDWIDTH=(\\d+)").find(lines[it])?.groupValues?.get(1)?.toLong() ?: 0L }
            url = URL(url, lines.drop(best + 1).first { it.isNotEmpty() && !it.startsWith("#") })
            lines = read()
        }
        check(lines.none { it.startsWith("#EXT-X-KEY") && "METHOD=NONE" !in it }) { "This video is encrypted" }
        check(lines.any { it == "#EXT-X-ENDLIST" }) { "Live streams are not supported" }
        check(lines.none { it.startsWith("#EXT-X-BYTERANGE") }) { "Unsupported stream format" }
        val init = lines.firstOrNull { it.startsWith("#EXT-X-MAP") }?.substringAfter("URI=\"")?.substringBefore('"')
        val list = listOfNotNull(init) + lines.filter { it.isNotEmpty() && !it.startsWith("#") }
        job.parts = list.size
        job.mime = if (init != null) "video/mp4" else "video/mp2t"
        job.name = job.name.substringBeforeLast('.') + if (init != null) ".mp4" else ".ts"
        RandomAccessFile(temp(job), "rw").use { file ->
            file.setLength(job.safe)
            file.seek(job.safe)
            job.done = job.safe
            while (job.part < list.size && run == job.run) {
                val connection = connect(job, URL(url, list[job.part]))
                check(connection.responseCode in 200..299) { "Server refused (${connection.responseCode})" }
                copy(job, run, connection, file)
                if (run == job.run) {
                    job.safe = file.filePointer
                    job.part++
                    job.total = job.safe / job.part * job.parts
                }
            }
        }
    }

    private fun publish(job: Job) {
        val source = temp(job)
        if (job.mime.isBlank()) job.mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(job.name.substringAfterLast('.').lowercase()) ?: "application/octet-stream"
        job.total = source.length()
        job.done = job.total
        if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, job.name)
                put(MediaStore.Downloads.MIME_TYPE, job.mime)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }
            val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)!!
            contentResolver.openOutputStream(uri)!!.use { out -> source.inputStream().use { it.copyTo(out) } }
            source.delete()
            job.uri = uri.toString()
        } else {
            val folder = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).apply { mkdirs() }
            var file = File(folder, job.name)
            if (file.exists()) file = File(folder, "${job.id}-${job.name}")
            check(runCatching { source.copyTo(file) }.isSuccess) { "Storage permission denied" }
            source.delete()
            val system = getSystemService(DownloadManager::class.java)
            @Suppress("DEPRECATION")
            val id = system.addCompletedDownload(job.name, job.name, false, job.mime, file.absolutePath, file.length(), false)
            job.uri = system.getUriForDownloadedFile(id).toString()
        }
    }

    companion object {
        private fun intent(context: Context, action: String, id: Int) =
            Intent(context, DownloadService::class.java).setAction(action).putExtra("id", id)

        fun send(context: Context, action: String, id: Int) {
            context.startForegroundService(intent(context, action, id))
        }

        fun add(context: Context, link: String, agent: String, page: String, name: String, mime: String) {
            Downloads.load(context)
            val job = Job((System.currentTimeMillis() % 1000000000).toInt(), link, agent, page, name, mime)
            job.state = State.PAUSED
            Downloads.jobs.add(0, job)
            Downloads.save(context)
            send(context, "resume", job.id)
        }

        fun delete(context: Context, job: Job) {
            runCatching { context.contentResolver.delete(Uri.parse(job.uri), null, null) }
            Downloads.jobs.remove(job)
            Downloads.save(context)
            context.getSystemService(NotificationManager::class.java).cancel(job.id)
        }
    }
}
