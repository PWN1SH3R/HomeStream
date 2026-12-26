package com.homestream.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.homestream.app.data.Song
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** The current time, refreshed every [intervalMs] so time-based lists (48h mixes) stay accurate. */
@Composable
fun rememberNow(intervalMs: Long = 60_000L): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(intervalMs) {
        while (true) {
            delay(intervalMs)
            now = System.currentTimeMillis()
        }
    }
    return now
}

/** Everything a song row's heart and context menu can do. */
@Immutable
class SongActions(
    val likedIds: Set<String>,
    val pinnedSongIds: Set<String>,
    val onToggleLike: (Song) -> Unit,
    val onAddToPlaylist: (Song) -> Unit,
    val onPlayNext: (Song) -> Unit,
    val onAddToQueue: (Song) -> Unit,
    val onViewArtist: (Song) -> Unit,
    val onTogglePin: (Song) -> Unit,
    val onHide: (Song) -> Unit,
    val onBlockArtist: (Song) -> Unit,
    val onWhy: (Song) -> Unit,
)

fun formatTotal(seconds: Long): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    return when {
        h > 0 -> "$h h $m min"
        m > 0 -> "$m min"
        else -> "${seconds}s"
    }
}

private val whenFormat = DateTimeFormatter.ofPattern("d MMM, HH:mm")

fun formatWhen(epochMs: Long): String =
    whenFormat.format(Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()))

@Composable
fun EmptyHint(text: String, modifier: Modifier = Modifier) {
    Box(modifier.padding(vertical = 24.dp)) {
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
