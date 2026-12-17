package com.fourcollective.orbit

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URL

private const val REPO = "4trays/Orbit-Browser"

@Composable
fun AboutCard() {
    val context = LocalContext.current
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
    var status by remember { mutableStateOf("Tap to check for updates") }
    val scope = rememberCoroutineScope()
    fun check() {
        if (REPO.isEmpty()) {
            status = "Update source is not configured"
            return
        }
        status = "Checking..."
        scope.launch {
            val latest = withContext(Dispatchers.IO) {
                runCatching { JSONObject(URL("https://api.github.com/repos/$REPO/releases/latest").readText()).getString("tag_name").removePrefix("v") }.getOrNull()
            }
            status = when (latest) {
                null -> "Unable to check for updates"
                version -> "You are using the latest version"
                else -> "Version $latest is available"
            }
        }
    }
    Surface({ check() }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(6.dp)) {
            Text("About Us", style = MaterialTheme.typography.titleMedium)
            Text("Orbit Browser $version")
            Text("Updates: $status", style = MaterialTheme.typography.bodySmall)
            Text("Developer: Luki · 4Collective", style = MaterialTheme.typography.bodySmall)
        }
    }
}
