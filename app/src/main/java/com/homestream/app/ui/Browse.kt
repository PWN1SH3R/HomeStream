package com.homestream.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.homestream.app.data.Song
import com.homestream.app.data.SongList

/** A row that leads to an artist, album or genre page. */
@Composable
internal fun BrowseRow(
    title: String,
    subtitle: String,
    coverUrl: String?,
    onClick: () -> Unit,
    shape: Shape = RoundedCornerShape(6.dp),
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(coverUrl, Modifier.size(54.dp), shape)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                subtitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

internal val RoundShape: Shape = CircleShape

/** Genre page: big cover, Play, Shuffle and the tracks. */
@Composable
fun SongListScreen(
    list: SongList,
    actions: SongActions,
    cover: (String?) -> String?,
    onBack: () -> Unit,
    onPlayList: (List<Song>, Int) -> Unit,
) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
        item {
            Column(Modifier.fillMaxWidth()) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Cover(
                    cover(list.songs.firstNotNullOfOrNull { it.coverArt }),
                    Modifier.size(200.dp).align(Alignment.CenterHorizontally),
                )
                Text(list.title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 12.dp))
                Text(
                    "${list.subtitle} \u00b7 ${list.songs.size} songs \u00b7 " +
                        formatTotal(list.songs.sumOf { it.duration.toLong() }),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onPlayList(list.songs.take(QUEUE_LIMIT), 0) }) { Text("Play") }
                    OutlinedButton(onClick = { onPlayList(list.songs.shuffled().take(QUEUE_LIMIT), 0) }) { Text("Shuffle") }
                }
            }
        }
        itemsIndexed(list.songs) { index, song ->
            SongRow(song, cover(song.coverArt), actions, onClick = { playFrom(list.songs, index, onPlayList) })
        }
    }
}

/** Very long queues are slow to hand to the player, so only this many songs are queued at once. */
internal const val QUEUE_LIMIT = 300

internal fun playFrom(songs: List<Song>, index: Int, onPlayList: (List<Song>, Int) -> Unit) {
    onPlayList(songs.subList(index, minOf(songs.size, index + QUEUE_LIMIT)), 0)
}
