package com.homestream.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.homestream.app.data.Song
import kotlin.math.absoluteValue

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.ExtraBold,
        modifier = modifier.padding(top = 12.dp, bottom = 6.dp),
    )
}

@Composable
fun GenreBadge(genre: String, modifier: Modifier = Modifier) {
    Text(
        genre,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f))
            .padding(horizontal = 6.dp, vertical = 1.dp),
    )
}

/** The menu behind the three dots and long-press: playlist, like, play next, artist. */
@Composable
fun SongMenu(expanded: Boolean, onDismiss: () -> Unit, song: Song, actions: SongActions) {
    val liked = song.id in actions.likedIds
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuItem(
            text = { Text("Add to playlist") },
            onClick = {
                onDismiss()
                actions.onAddToPlaylist(song)
            },
        )
        DropdownMenuItem(
            text = { Text(if (liked) "Unlike" else "Like") },
            onClick = {
                onDismiss()
                actions.onToggleLike(song)
            },
        )
        DropdownMenuItem(
            text = { Text("Play next") },
            onClick = {
                onDismiss()
                actions.onPlayNext(song)
            },
        )
        DropdownMenuItem(
            text = { Text("Add to queue") },
            onClick = {
                onDismiss()
                actions.onAddToQueue(song)
            },
        )
        DropdownMenuItem(
            text = { Text("View artist") },
            onClick = {
                onDismiss()
                actions.onViewArtist(song)
            },
        )
        DropdownMenuItem(
            text = { Text(if (song.id in actions.pinnedSongIds) "Unpin from Speed Dial" else "Pin to Speed Dial") },
            onClick = {
                onDismiss()
                actions.onTogglePin(song)
            },
        )
        DropdownMenuItem(
            text = { Text("Why this song?") },
            onClick = {
                onDismiss()
                actions.onWhy(song)
            },
        )
        DropdownMenuItem(
            text = { Text("Hide song") },
            onClick = {
                onDismiss()
                actions.onHide(song)
            },
        )
        DropdownMenuItem(
            text = { Text("Don't recommend this artist") },
            onClick = {
                onDismiss()
                actions.onBlockArtist(song)
            },
        )
    }
}

/** A song: cover, title, artist, genre badge, like heart and context menu. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SongRow(
    song: Song,
    coverUrl: String?,
    actions: SongActions,
    onClick: () -> Unit,
    showGenre: Boolean = true,
) {
    var menu by remember { mutableStateOf(false) }
    val liked = song.id in actions.likedIds

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
            .combinedClickable(onClick = onClick, onLongClick = { menu = true })
            .padding(start = 8.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val current = song.id == NowMarker.id
        Box {
            Cover(coverUrl, Modifier.size(54.dp))
            if (current) {
                Box(Modifier.size(54.dp).background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
                    EqBars(NowMarker.playing, MaterialTheme.colorScheme.primary, Modifier.size(24.dp))
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                song.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                song.artist,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (showGenre && !song.genre.isNullOrBlank()) {
                GenreBadge(song.genre, Modifier.padding(top = 3.dp))
            }
        }
        IconButton(onClick = { actions.onToggleLike(song) }) {
            Icon(
                if (liked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                contentDescription = if (liked) "Unlike" else "Like",
                tint = if (liked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box {
            IconButton(onClick = { menu = true }) {
                Icon(Icons.Default.MoreVert, contentDescription = "More options")
            }
            SongMenu(menu, { menu = false }, song, actions)
        }
    }
}

/** 2x2 cover collage. Fewer than four covers are cycled to fill the grid. */
@Composable
fun Collage(urls: List<String?>, modifier: Modifier = Modifier) {
    val cells: List<String?> =
        if (urls.isEmpty()) List(4) { null } else List(4) { urls[it % urls.size] }
    Column(modifier.clip(RoundedCornerShape(8.dp))) {
        for (r in 0..1) {
            Row(Modifier.weight(1f)) {
                for (c in 0..1) {
                    Cover(cells[r * 2 + c], Modifier.weight(1f).fillMaxHeight(), RectangleShape)
                }
            }
        }
    }
}

/** A bold mix tile: cover collage (or a genre-coloured gradient when there is no art) and a Play button. */
@Composable
fun MixCard(
    title: String,
    subtitle: String,
    covers: List<String?>,
    accent: Color,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
    corner: androidx.compose.ui.unit.Dp = 18.dp,
) {
    val hue = (title.hashCode().absoluteValue % 360).toFloat()
    Box(modifier.clip(RoundedCornerShape(corner))) {
        if (covers.any { it != null }) {
            Collage(covers, Modifier.matchParentSize())
        } else {
            Box(
                Modifier.matchParentSize().background(
                    Brush.linearGradient(listOf(Color.hsv(hue, 0.6f, 0.55f), Color.hsv((hue + 40f) % 360f, 0.7f, 0.3f))),
                ),
            )
        }
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f))),
            ),
        )
        Column(
            Modifier.align(Alignment.BottomStart).padding(14.dp).fillMaxWidth(0.72f),
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.75f))
        }
        FilledIconButton(
            onClick = onPlay,
            modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp),
            colors = IconButtonDefaults.filledIconButtonColors(containerColor = accent, contentColor = Color.Black),
        ) {
            Icon(Icons.Default.PlayArrow, contentDescription = "Play $title")
        }
    }
}
