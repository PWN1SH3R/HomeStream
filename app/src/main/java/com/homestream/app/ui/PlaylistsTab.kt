package com.homestream.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.homestream.app.data.Song
import com.homestream.app.data.db.CustomPlaylist
import com.homestream.app.data.db.ListenEvent
import com.homestream.app.data.db.PlaylistTrack
import com.homestream.app.data.db.toSong
import com.homestream.app.reco.RecommendationEngine

@Composable
fun PlaylistsTab(
    engine: RecommendationEngine,
    events: List<ListenEvent>,
    playlists: List<CustomPlaylist>,
    tracksByPlaylist: Map<Long, List<PlaylistTrack>>,
    cover: (String?) -> String?,
    onPlayList: (List<Song>, Int) -> Unit,
    onCreate: (String) -> Unit,
    onRename: (Long, String) -> Unit,
    onDelete: (Long) -> Unit,
    onRemoveTrack: (playlistId: Long, trackId: Long) -> Unit,
    onMove: (playlistId: Long, from: Int, to: Int) -> Unit,
) {
    var openId by rememberSaveable { mutableLongStateOf(-1L) }
    var creating by remember { mutableStateOf(false) }
    val now = rememberNow()
    val mixes = remember(events, now) { engine.smartMixes(events, now) }

    val open = playlists.firstOrNull { it.id == openId }
    BackHandler(enabled = open != null) { openId = -1L }

    if (open != null) {
        PlaylistDetail(
            playlist = open,
            tracks = tracksByPlaylist[open.id].orEmpty(),
            cover = cover,
            onBack = { openId = -1L },
            onPlayList = onPlayList,
            onRename = { onRename(open.id, it) },
            onDelete = {
                openId = -1L
                onDelete(open.id)
            },
            onRemoveTrack = { onRemoveTrack(open.id, it) },
            onMove = { from, to -> onMove(open.id, from, to) },
        )
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
    ) {
        item(key = "title") {
            Text(
                "Playlists",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(top = 16.dp),
            )
        }

        item(key = "auto-title") { SectionTitle("Auto mixes (48h)") }
        if (mixes.isEmpty()) {
            item(key = "auto-empty") {
                EmptyHint(
                    "None right now. A mix appears when you play one song twice and another song " +
                        "in the same genre within 48 hours.",
                )
            }
        }
        mixes.forEach { mix ->
            val songs = mix.tracks.map { it.toSong() }
            item(key = "mix-" + mix.genre) {
                PlaylistLine(
                    title = mix.genre,
                    subtitle = "${songs.size} tracks",
                    badge = "Auto-generated • Active for 48h",
                    covers = songs.mapNotNull { it.coverArt }.distinct().take(4).map { cover(it) },
                    onClick = { onPlayList(songs, 0) },
                    onPlay = { onPlayList(songs, 0) },
                )
            }
        }

        item(key = "mine-header") {
            Row(
                Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "My playlists",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Button(onClick = { creating = true }) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("New playlist")
                }
            }
        }
        if (playlists.isEmpty()) {
            item(key = "mine-empty") {
                EmptyHint("Make a playlist, then add songs from the three-dot menu on any track.")
            }
        }
        playlists.forEach { playlist ->
            val songs = tracksByPlaylist[playlist.id].orEmpty().map { it.toSong() }
            val total = songs.sumOf { it.duration.toLong() }
            item(key = "pl-" + playlist.id) {
                PlaylistLine(
                    title = playlist.name,
                    subtitle = "${songs.size} tracks · ${formatTotal(total)}",
                    badge = null,
                    covers = songs.mapNotNull { it.coverArt }.distinct().take(4).map { cover(it) },
                    onClick = { openId = playlist.id },
                    onPlay = if (songs.isEmpty()) null else ({ onPlayList(songs, 0) }),
                )
            }
        }
    }

    if (creating) {
        NameDialog(
            title = "New playlist",
            initial = "",
            confirmLabel = "Create",
            onConfirm = {
                creating = false
                onCreate(it)
            },
            onDismiss = { creating = false },
        )
    }
}

@Composable
private fun PlaylistLine(
    title: String,
    subtitle: String,
    badge: String?,
    covers: List<String?>,
    onClick: () -> Unit,
    onPlay: (() -> Unit)?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Collage(covers, Modifier.size(72.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (badge != null) {
                Text(
                    badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        if (onPlay != null) {
            FilledIconButton(onClick = onPlay) {
                Icon(Icons.Default.PlayArrow, contentDescription = "Play $title")
            }
        }
    }
}

@Composable
private fun PlaylistDetail(
    playlist: CustomPlaylist,
    tracks: List<PlaylistTrack>,
    cover: (String?) -> String?,
    onBack: () -> Unit,
    onPlayList: (List<Song>, Int) -> Unit,
    onRename: (String) -> Unit,
    onDelete: () -> Unit,
    onRemoveTrack: (Long) -> Unit,
    onMove: (from: Int, to: Int) -> Unit,
) {
    var renaming by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val songs = tracks.map { it.toSong() }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text(
                playlist.name,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { renaming = true }) {
                Icon(Icons.Default.Edit, contentDescription = "Rename playlist")
            }
            IconButton(onClick = { confirmDelete = true }) {
                Icon(Icons.Default.Delete, contentDescription = "Delete playlist")
            }
        }
        Text(
            "${songs.size} tracks · ${formatTotal(songs.sumOf { it.duration.toLong() })}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 12.dp, bottom = 8.dp),
        )
        Button(onClick = { onPlayList(songs, 0) }, enabled = songs.isNotEmpty()) {
            Icon(Icons.Default.PlayArrow, contentDescription = null)
            Spacer(Modifier.width(4.dp))
            Text("Play")
        }
        Spacer(Modifier.height(8.dp))

        if (songs.isEmpty()) {
            EmptyHint("This playlist is empty. Add songs from the three-dot menu on any track.")
        }
        LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
            itemsIndexed(tracks, key = { _, t -> t.id }) { index, track ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onPlayList(songs, index) }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Cover(cover(track.coverArt), Modifier.size(48.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            track.artist,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { onMove(index, index - 1) }, enabled = index > 0) {
                        Icon(Icons.Default.ArrowUpward, contentDescription = "Move up")
                    }
                    IconButton(onClick = { onMove(index, index + 1) }, enabled = index < tracks.lastIndex) {
                        Icon(Icons.Default.ArrowDownward, contentDescription = "Move down")
                    }
                    IconButton(onClick = { onRemoveTrack(track.id) }) {
                        Icon(Icons.Default.Close, contentDescription = "Remove from playlist")
                    }
                }
            }
        }
    }

    if (renaming) {
        NameDialog(
            title = "Rename playlist",
            initial = playlist.name,
            confirmLabel = "Save",
            onConfirm = {
                renaming = false
                onRename(it)
            },
            onDismiss = { renaming = false },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete playlist?") },
            text = { Text("\"${playlist.name}\" will be removed from this phone. Your music isn't touched.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}
