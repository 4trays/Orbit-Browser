package com.fourcollective.orbit

import android.app.DownloadManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.webkit.MimeTypeMap
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

@Composable
fun Preview(manager: DownloadManager, id: Long, name: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val uri = remember(id) { manager.getUriForDownloadedFile(id) }
    val mime = remember(id) {
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase())
            ?: manager.getMimeTypeForDownloadedFile(id).orEmpty()
    }
    fun external() {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        }.onFailure { Toast.makeText(context, "File tidak bisa dibuka", Toast.LENGTH_SHORT).show() }
    }
    BackHandler(onBack = onBack)
    Page(name, onBack, { IconButton({ external() }) { Icon(Icons.Default.OpenInNew, "Buka di aplikasi lain") } }) {
        when {
            uri == null -> Text("File sudah tidak ada")
            mime.startsWith("image/") -> Picture(uri)
            mime.startsWith("video/") || mime.startsWith("audio/") -> AndroidView(
                factory = {
                    VideoView(it).apply {
                        setMediaController(MediaController(it).also { controller -> controller.setAnchorView(this) })
                        setVideoURI(uri)
                        start()
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
            mime == "application/pdf" -> Pdf(uri)
            mime.startsWith("text/") || mime == "application/json" -> {
                val text = remember(uri) {
                    runCatching { context.contentResolver.openInputStream(uri)!!.bufferedReader().use { reader -> CharArray(100000).let { String(it, 0, reader.read(it).coerceAtLeast(0)) } } }.getOrDefault("Gagal membaca file")
                }
                Text(text, Modifier.verticalScroll(rememberScrollState()))
            }
            else -> Button({ external() }) { Text("Buka di aplikasi lain") }
        }
    }
}

@Composable
private fun Picture(uri: Uri) {
    val context = LocalContext.current
    val bitmap = remember(uri) {
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 2048) sample *= 2
            context.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }!!.asImageBitmap()
        }.getOrNull()
    }
    var zoom by remember { mutableStateOf(1f) }
    var shift by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    if (bitmap == null) Text("Gambar gagal dibaca")
    else Box(
        Modifier.fillMaxSize().clipToBounds().pointerInput(Unit) {
            detectTransformGestures { _, pan, change, _ ->
                zoom = (zoom * change).coerceIn(1f, 6f)
                shift = if (zoom == 1f) androidx.compose.ui.geometry.Offset.Zero else shift + pan
            }
        }
    ) {
        Image(bitmap, null, Modifier.fillMaxSize().graphicsLayer(scaleX = zoom, scaleY = zoom, translationX = shift.x, translationY = shift.y))
    }
}

@Composable
private fun Pdf(uri: Uri) {
    val context = LocalContext.current
    val renderer = remember(uri) { runCatching { PdfRenderer(context.contentResolver.openFileDescriptor(uri, "r")!!) }.getOrNull() }
    DisposableEffect(renderer) { onDispose { renderer?.close() } }
    if (renderer == null) Text("PDF gagal dibuka")
    else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(renderer.pageCount) { index ->
            val page = remember(index) {
                renderer.openPage(index).use {
                    val bitmap = Bitmap.createBitmap(1080, 1080 * it.height / it.width, Bitmap.Config.ARGB_8888)
                    bitmap.eraseColor(android.graphics.Color.WHITE)
                    it.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bitmap.asImageBitmap()
                }
            }
            Image(page, null, Modifier.fillMaxWidth())
        }
    }
}
