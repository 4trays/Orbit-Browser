package com.fourcollective.orbit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
            android.widget.Toast.makeText(context, status, android.widget.Toast.LENGTH_LONG).show()
        }
    }
}

@Composable
fun AboutCard() {
    val context = LocalContext.current
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
    val scope = rememberCoroutineScope()
    fun check() {
        Updates.status = "Checking..."
        scope.launch { Updates.check(context) }
    }
    val green = Color(0xFF4ADE80)
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        Column(Modifier.padding(20.dp), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
            Box(
                Modifier.size(72.dp).background(Brush.linearGradient(listOf(Color(0xFF22D3EE), Color(0xFF8B5CF6))), RoundedCornerShape(22.dp)),
                Alignment.Center
            ) {
                Icon(Icons.Default.Public, null, Modifier.size(40.dp), Color.White)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Orbit Browser", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                Text("Version $version", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                "4collective package",
                Modifier.background(green.copy(alpha = 0.16f), CircleShape).border(1.dp, green, CircleShape).padding(horizontal = 14.dp, vertical = 6.dp),
                color = green,
                style = MaterialTheme.typography.labelMedium
            )
            HorizontalDivider()
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Text("Developer", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("4trays", fontWeight = FontWeight.SemiBold)
            }
            Text(Updates.status, style = MaterialTheme.typography.bodySmall)
            FilledTonalButton({ check() }, Modifier.fillMaxWidth()) {
                Icon(Icons.Default.SystemUpdate, null)
                Text("  Check for updates")
            }
        }
    }
}
