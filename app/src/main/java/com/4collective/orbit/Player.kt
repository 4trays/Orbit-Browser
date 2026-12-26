package com.fourcollective.orbit

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Shader
import android.widget.RemoteViews
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.compose.runtime.*
import org.json.JSONObject
import java.net.URL
import kotlin.concurrent.thread

class OrbitWebView(context: Context) : WebView(context) {
    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(if (Player.playing && Player.source == this) View.VISIBLE else visibility)
    }
}

object Player {
    var active by mutableStateOf(false)
    var playing by mutableStateOf(false)
    var title by mutableStateOf("")
    var artist by mutableStateOf("")
    var site by mutableStateOf("")
    var position by mutableStateOf(0f)
    var duration by mutableStateOf(0f)
    var art by mutableStateOf<Bitmap?>(null)
    var logo by mutableStateOf<Bitmap?>(null)
    var source by mutableStateOf<WebView?>(null)
    private var artUrl = ""
    private val main = Handler(Looper.getMainLooper())

    fun bridge(web: WebView) = object {
        @JavascriptInterface
        fun report(json: String) {
            main.post { update(web, json) }
        }
    }

    private fun update(web: WebView, json: String) {
        val data = runCatching { JSONObject(json) }.getOrNull() ?: return
        val nowPlaying = data.optBoolean("playing")
        if (source != web && !nowPlaying) return
        source = web
        playing = nowPlaying
        title = data.optString("title")
        artist = data.optString("artist")
        site = Uri.parse(web.url.orEmpty()).host.orEmpty().removePrefix("www.")
        position = data.optDouble("position", 0.0).toFloat()
        duration = data.optDouble("duration", 0.0).toFloat()
        logo = web.favicon
        artwork(data.optString("art"))
        active = true
        sync(web.context)
    }

    private fun artwork(link: String) {
        if (link == artUrl) return
        artUrl = link
        art = null
        if (!link.startsWith("https://")) return
        thread {
            val bitmap = runCatching {
                val bytes = URL(link).openStream().use { it.readBytes() }
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                val options = BitmapFactory.Options().apply { inSampleSize = maxOf(1, maxOf(bounds.outWidth, bounds.outHeight) / 400) }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            }.getOrNull()
            main.post {
                if (link == artUrl) {
                    art = bitmap
                    MediaService.instance?.refresh()
                }
            }
        }
    }

    private fun sync(context: Context) {
        val service = MediaService.instance
        if (service != null) service.refresh()
        else if (playing) runCatching { context.startForegroundService(Intent(context, MediaService::class.java)) }
    }

    fun command(name: String, value: Float = 0f) {
        source?.evaluateJavascript("window.__orbitMedia&&window.__orbitMedia('$name',$value)", null)
    }

    fun clear(web: WebView) {
        if (source == web) stop()
    }

    fun stop() {
        command("pause")
        active = false
        playing = false
        source = null
        artUrl = ""
        art = null
        MediaService.instance?.refresh()
    }

    const val SCRIPT = """(()=>{if(window!==top||window.__orbitMedia)return;const handlers={};let session=navigator.mediaSession,current=null,sent=false;
if(!session){session={metadata:null,playbackState:'none',setActionHandler(a,f){handlers[a]=f},setPositionState(){}};Object.defineProperty(navigator,'mediaSession',{value:session,configurable:true});window.MediaMetadata=function(d){Object.assign(this,d)}}
else{const set=session.setActionHandler.bind(session);session.setActionHandler=(a,f)=>{handlers[a]=f;set(a,f)}}
const take=e=>{if(e&&!e.muted&&!(e.duration<30))current=e};
const play=HTMLMediaElement.prototype.play;HTMLMediaElement.prototype.play=function(){take(this);return play.apply(this,arguments)};
document.addEventListener('playing',e=>take(e.target),true);
const run=(a,f)=>handlers[a]?handlers[a]({action:a}):f();
window.__orbitMedia=(c,v)=>{const e=current;if(!e)return;if(c==='toggle')c=e.paused?'play':'pause';
if(c==='play')run('play',()=>e.play());else if(c==='pause')run('pause',()=>e.pause());else if(c==='next')run('nexttrack',()=>e.currentTime+=10);else if(c==='previous')run('previoustrack',()=>e.currentTime-=10);else if(c==='seek')e.currentTime=v};
setInterval(()=>{const e=current;if(!e||!e.currentSrc||e.muted&&!sent)return;const m=session.metadata,list=m&&m.artwork,og=document.querySelector('meta[property="og:image"]');sent=true;
OrbitMedia.report(JSON.stringify({title:m&&m.title||document.title,artist:m&&m.artist||'',art:list&&list.length?new URL(list[list.length-1].src,location.href).href:og?og.content:'',playing:!e.paused&&!e.ended,position:e.currentTime,duration:isFinite(e.duration)?e.duration:0}))},1000)})()"""
}

class MediaService : Service() {
    private var session: MediaSession? = null
    private var shown = ""

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("media", "Media playback", NotificationManager.IMPORTANCE_LOW))
        session = MediaSession(this, "orbit").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() = Player.command("play")
                override fun onPause() = Player.command("pause")
                override fun onSkipToNext() = Player.command("next")
                override fun onSkipToPrevious() = Player.command("previous")
                override fun onSeekTo(pos: Long) = Player.command("seek", pos / 1000f)
            })
            isActive = true
        }
        instance = this
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        intent?.action?.let { if (it == "stop") Player.stop() else Player.command(it) }
        shown = ""
        refresh()
        return START_NOT_STICKY
    }

    fun refresh() {
        val current = session ?: return
        current.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, Player.title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, Player.artist.ifBlank { Player.site })
                .putLong(MediaMetadata.METADATA_KEY_DURATION, (Player.duration * 1000).toLong())
                .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, Player.art)
                .build()
        )
        current.setPlaybackState(
            PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or PlaybackState.ACTION_SEEK_TO)
                .setState(if (Player.playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED, (Player.position * 1000).toLong(), if (Player.playing) 1f else 0f)
                .build()
        )
        val key = "${Player.title}${Player.artist}${Player.playing}${Player.art?.generationId}${Player.active}${(Player.position / 5).toInt()}"
        if (key == shown) return
        shown = key
        fun intent(name: String) = PendingIntent.getService(this, name.hashCode(), Intent(this, MediaService::class.java).setAction(name), PendingIntent.FLAG_IMMUTABLE)
        val palette = palettes[getSharedPreferences("orbit", 0).getInt("theme", 0).coerceIn(palettes.indices)]
        val primary = palette.primary.toArgb()
        val surface = lerp(Color(0xFF16161C), palette.primary, 0.1f).toArgb()
        val soft = lerp(Color(0xFF2A2A33), palette.primary, 0.22f).toArgb()
        val view = RemoteViews(packageName, R.layout.media_card).apply {
            setInt(R.id.back, "setColorFilter", surface)
            setTextViewText(R.id.title, Player.title)
            setTextViewText(R.id.artist, Player.artist.ifBlank { Player.site })
            setTextColor(R.id.title, 0xFFF2F2F7.toInt())
            setTextColor(R.id.artist, 0xFFB9B9C6.toInt())
            val art = Player.art
            if (art != null) setImageViewBitmap(R.id.art, rounded(art)) else setImageViewResource(R.id.art, android.R.drawable.ic_media_play)
            setProgressBar(R.id.progress, 1000, if (Player.duration > 0) (Player.position / Player.duration * 1000).toInt() else 0, false)
            setImageViewResource(R.id.toggle_icon, if (Player.playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play)
            setInt(R.id.previous_bg, "setColorFilter", soft)
            setInt(R.id.next_bg, "setColorFilter", soft)
            setInt(R.id.toggle_bg, "setColorFilter", primary)
            setInt(R.id.toggle_icon, "setColorFilter", 0xFF10131A.toInt())
            setOnClickPendingIntent(R.id.previous, intent("previous"))
            setOnClickPendingIntent(R.id.toggle, intent("toggle"))
            setOnClickPendingIntent(R.id.next, intent("next"))
        }
        fun action(name: String, icon: Int) = Notification.Action.Builder(Icon.createWithResource(this, icon), name, intent(name)).build()
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
        val notification = Notification.Builder(this, "media")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(Player.title)
            .setContentText(Player.artist)
            .setSubText(Player.site)
            .setContentIntent(open)
            .setOngoing(Player.playing)
            .setOnlyAlertOnce(true)
            .setDeleteIntent(intent("stop"))
            .addAction(action("previous", android.R.drawable.ic_media_previous))
            .addAction(action("toggle", if (Player.playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play))
            .addAction(action("next", android.R.drawable.ic_media_next))
            .setCustomBigContentView(view)
            .setStyle(Notification.DecoratedCustomViewStyle())
            .build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(77, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK) else startForeground(77, notification)
        if (!Player.active) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun rounded(source: Bitmap): Bitmap {
        val side = minOf(source.width, source.height)
        val square = Bitmap.createBitmap(source, (source.width - side) / 2, (source.height - side) / 2, side, side)
        val small = Bitmap.createScaledBitmap(square, 216, 216, true)
        val result = Bitmap.createBitmap(216, 216, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = BitmapShader(small, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        Canvas(result).drawRoundRect(0f, 0f, 216f, 216f, 48f, 48f, paint)
        return result
    }

    override fun onDestroy() {
        session?.release()
        session = null
        instance = null
        super.onDestroy()
    }

    companion object {
        var instance: MediaService? = null
    }
}
