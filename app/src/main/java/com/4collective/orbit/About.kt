package com.fourcollective.orbit

import android.content.Context
import android.widget.ImageView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URL

private const val REPO = "4trays/Orbit-Browser"
private const val PROFILE = "https://github.com/4trays"
private val green = Color(0xFF4ADE80)
private val yellow = Color(0xFFFACC15)

object Updates {
    var state by mutableStateOf("idle")
    var tag by mutableStateOf("")
    var title by mutableStateOf("")
    var notes by mutableStateOf("")
    var link by mutableStateOf("")
    var tick by mutableStateOf(0)
    private var notified = ""

    private fun newer(latest: String, current: String): Boolean {
        fun parts(value: String) = value.split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val a = parts(latest)
        val b = parts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    suspend fun check(context: Context) {
        val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
        state = "checking"
        val release = withContext(Dispatchers.IO) {
            runCatching { JSONObject(URL("https://api.github.com/repos/$REPO/releases/latest").readText()) }.getOrNull()
        }
        if (release == null) {
            state = "error"
            return
        }
        tag = release.optString("tag_name").removePrefix("v")
        title = release.optString("name").ifBlank { "Version $tag" }
        notes = release.optString("body").replace(Regex("[#*`>_]"), "").trim()
        link = release.optString("html_url")
        state = if (newer(tag, version)) "available" else "latest"
        if (state == "available" && notified != tag) {
            notified = tag
            Notice.show("Update $tag is available")
        }
    }
}

@Composable
private fun Tag(text: String, color: Color) {
    Text(
        text,
        Modifier.background(color.copy(alpha = 0.16f), CircleShape).border(1.dp, color, CircleShape).padding(horizontal = 12.dp, vertical = 4.dp),
        color = color,
        style = MaterialTheme.typography.labelMedium,
        maxLines = 1
    )
}

@Composable
fun AboutCard() {
    val context = LocalContext.current
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
    val available = Updates.state == "available"
    val surface = MaterialTheme.colorScheme.surfaceContainerHighest

    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(6.dp), color = surface) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            AndroidView(
                factory = { ImageView(it).apply { setImageDrawable(it.packageManager.getApplicationIcon(it.packageName)) } },
                modifier = Modifier.size(56.dp).clip(RoundedCornerShape(16.dp))
            )
            Column(Modifier.padding(start = 14.dp)) {
                Text("Orbit Browser", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("Version $version", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    Surface(
        onClick = { Browser.current?.openLink = Updates.link },
        modifier = Modifier.fillMaxWidth(),
        enabled = available,
        shape = RoundedCornerShape(6.dp),
        color = surface
    ) {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.SystemUpdate, null, tint = if (available) yellow else MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Updates", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                when (Updates.state) {
                    "latest" -> {
                        Tag("Up to date", green)
                        Tag("v$version", MaterialTheme.colorScheme.outline)
                    }
                    "available" -> {
                        Tag("Update available", yellow)
                        Tag("v${Updates.tag}", yellow)
                    }
                    "error" -> Tag("Unable to check", MaterialTheme.colorScheme.outline)
                    else -> Tag("Checking...", MaterialTheme.colorScheme.outline)
                }
            }
            if (available) {
                Text(Updates.title, style = MaterialTheme.typography.titleMedium)
                if (Updates.notes.isNotBlank()) Text(Updates.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 4, overflow = TextOverflow.Ellipsis)
                Text("Tap to open the release", style = MaterialTheme.typography.labelSmall, color = yellow)
            }
        }
    }

    Surface(
        onClick = { Browser.current?.openLink = PROFILE },
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(6.dp),
        color = surface
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.developer), null, Modifier.size(52.dp).clip(CircleShape).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape), contentScale = ContentScale.Crop)
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text("Developer", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("4trays", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("github.com/4trays", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Tag("4collective", green)
        }
    }
}
