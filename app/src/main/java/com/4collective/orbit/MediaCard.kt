package com.fourcollective.orbit

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
private fun Picture(modifier: Modifier) {
    val art = Player.art
    Surface(modifier.clip(RoundedCornerShape(14.dp)), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        if (art != null) Image(art.asImageBitmap(), null, contentScale = ContentScale.Crop)
        else Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.MusicNote, null) }
    }
}

@Composable
private fun Logo(modifier: Modifier) {
    val logo = Player.logo
    if (logo != null) Image(logo.asImageBitmap(), Player.site, modifier)
    else Icon(Icons.Default.Public, Player.site, modifier)
}

@Composable
private fun Controls(size: Int) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
        IconButton({ Player.command("previous") }, Modifier.size(size.dp)) { Icon(Icons.Default.SkipPrevious, "Previous") }
        FilledIconButton({ Player.command("toggle") }, Modifier.size(size.dp)) { Icon(if (Player.playing) Icons.Default.Pause else Icons.Default.PlayArrow, "Play or pause") }
        IconButton({ Player.command("next") }, Modifier.size(size.dp)) { Icon(Icons.Default.SkipNext, "Next") }
    }
}

@Composable
private fun Progress() {
    LinearProgressIndicator({ if (Player.duration > 0) (Player.position / Player.duration).coerceIn(0f, 1f) else 0f }, Modifier.fillMaxWidth())
}

@Composable
fun MediaCard(modifier: Modifier, large: Boolean = false) {
    Surface(modifier, shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 8.dp) {
        if (large) Column(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Logo(Modifier.size(22.dp))
                Text(Player.site, Modifier.weight(1f).padding(horizontal = 8.dp), maxLines = 1, style = MaterialTheme.typography.labelLarge)
                IconButton({ Player.stop() }, Modifier.size(28.dp)) { Icon(Icons.Default.Close, "Close player") }
            }
            Picture(Modifier.weight(1f).fillMaxWidth())
            Text(Player.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
            if (Player.artist.isNotBlank()) Text(Player.artist, maxLines = 1, style = MaterialTheme.typography.bodySmall)
            Progress()
            Controls(44)
        } else Row(Modifier.padding(8.dp).height(64.dp), verticalAlignment = Alignment.CenterVertically) {
            Logo(Modifier.size(16.dp))
            Picture(Modifier.padding(horizontal = 6.dp).size(48.dp))
            Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(Player.title, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
                    Icon(Icons.Default.Close, "Close player", Modifier.size(14.dp).clickableNoRipple { Player.stop() })
                }
                Progress()
                Controls(30)
            }
        }
    }
}
