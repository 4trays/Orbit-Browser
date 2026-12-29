package com.fourcollective.orbit

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
private fun Picture(modifier: Modifier) {
    val art = Player.art
    Box(modifier.clip(RoundedCornerShape(20.dp)), Alignment.Center) {
        Surface(Modifier.matchParentSize(), color = MaterialTheme.colorScheme.secondaryContainer) {}
        if (art != null) Image(art.asImageBitmap(), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        else Icon(Icons.Default.MusicNote, null, Modifier.size(32.dp), MaterialTheme.colorScheme.onSecondaryContainer)
    }
}

@Composable
private fun Names(modifier: Modifier) {
    Column(modifier) {
        Text(Player.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(Player.artist.ifBlank { Player.site }, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun clock(seconds: Float) = "%d:%02d".format(seconds.toInt() / 60, seconds.toInt() % 60)

@Composable
private fun Seek() {
    var dragging by remember { mutableStateOf<Float?>(null) }
    val duration = Player.duration
    val value = dragging ?: if (duration > 0) (Player.position / duration).coerceIn(0f, 1f) else 0f
    Column {
        Slider(
            value, { dragging = it }, Modifier.fillMaxWidth().height(28.dp), enabled = duration > 0,
            onValueChangeFinished = {
                dragging?.let { Player.command("seek", it * duration) }
                dragging = null
            }
        )
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Text(clock(value * duration), style = MaterialTheme.typography.labelSmall)
            Text(if (duration > 0) clock(duration) else "Live", style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun Controls() {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        FilledTonalIconButton({ Player.command("previous") }, Modifier.weight(1f).height(48.dp)) { Icon(Icons.Default.SkipPrevious, "Previous") }
        FilledIconButton({ Player.command("toggle") }, Modifier.weight(1.5f).height(48.dp), shape = RoundedCornerShape(if (Player.playing) 16.dp else 24.dp)) {
            Icon(if (Player.playing) Icons.Default.Pause else Icons.Default.PlayArrow, "Play or pause", Modifier.size(28.dp))
        }
        FilledTonalIconButton({ Player.command("next") }, Modifier.weight(1f).height(48.dp)) { Icon(Icons.Default.SkipNext, "Next") }
    }
}

@Composable
fun MediaCard(modifier: Modifier, large: Boolean = false) {
    Surface(modifier.liquidGlass(RoundedCornerShape(32.dp), MaterialTheme.colorScheme.background), shape = RoundedCornerShape(32.dp), color = Color.Transparent) {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(10.dp)) {
            if (large) {
                Picture(Modifier.weight(1f).fillMaxWidth())
                Names(Modifier.fillMaxWidth())
            } else Row(verticalAlignment = Alignment.CenterVertically) {
                Picture(Modifier.size(72.dp))
                Names(Modifier.weight(1f).padding(start = 14.dp))
            }
            Seek()
            Controls()
        }
    }
}
