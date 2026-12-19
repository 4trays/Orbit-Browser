package com.fourcollective.orbit

import android.widget.ImageView
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URL

private const val REPO = "4trays/Orbit-Browser"

object Updates {
    var status by mutableStateOf("Update status not checked")
    private var notified = ""

    suspend fun check(context: android.content.Context) {
        val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
        val latest = withContext(Dispatchers.IO) {
            runCatching { JSONObject(URL("https://api.github.com/repos/$REPO/releases/latest").readText()).getString("tag_name").removePrefix("v") }.getOrNull()
        }
        status = when (latest) {
            null -> "Unable to check for updates"
            version -> "You are using the latest version"
            else -> "Version $latest is available"
        }
        if (latest != null && latest != version && notified != latest) {
            notified = latest
            Notice.show(status)
        }
    }
}

@Composable
fun AboutCard() {
    val context = LocalContext.current
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
    val green = Color(0xFF4ADE80)
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            AndroidView(
                factory = { ImageView(it).apply { setImageDrawable(it.packageManager.getApplicationIcon(it.packageName)) } },
                modifier = Modifier.size(56.dp).clip(RoundedCornerShape(16.dp))
            )
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text("Orbit Browser", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("Version $version", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                "4collective",
                Modifier.background(green.copy(alpha = 0.16f), CircleShape).border(1.dp, green, CircleShape).padding(horizontal = 12.dp, vertical = 4.dp),
                color = green,
                style = MaterialTheme.typography.labelMedium
            )
        }
    }
    Item(Icons.Default.Person, Color(0xFF93C5FD), "Developer", "4trays", {})
    Item(Icons.Default.SystemUpdate, Color(0xFF86EFAC), "Updates", Updates.status + " · checked every 30 minutes", {})
}
