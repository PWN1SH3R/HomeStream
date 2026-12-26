package com.homestream.app.ui

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.homestream.app.data.Song
import com.homestream.app.reco.DailyMix
import com.homestream.app.reco.SmartPlaylist

/** The docked bottom bar. An accent line marks the selected tab. */
@Composable
fun BottomBar(items: List<Pair<String, ImageVector>>, selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .navigationBarsPadding(),
    ) {
        items.forEachIndexed { index, (label, icon) ->
            val tint by animateColorAsState(
                if (index == selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                label = "navTint",
            )
            Column(
                Modifier.weight(1f).clickable { onSelect(index) }.padding(bottom = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier
                        .padding(bottom = 8.dp)
                        .size(width = 28.dp, height = 3.dp)
                        .background(if (index == selected) tint else Color.Transparent),
                )
                val pop by animateFloatAsState(
                    if (index == selected) 1.25f else 1f, spring(dampingRatio = 0.4f), label = "pop",
                )
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.graphicsLayer { scaleX = pop; scaleY = pop })
                Text(label, color = tint, style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
        }
    }
}

/** The big card at the top of Home: what's on now, or the last thing you played. */
@Composable
fun ContinueCard(song: Song, coverUrl: String?, playing: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .fillMaxWidth()
            .aspectRatio(16f / 10f)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
    ) {
        val zoom by rememberInfiniteTransition(label = "hero").animateFloat(
            1f, 1.15f, infiniteRepeatable(tween(12_000), RepeatMode.Reverse), label = "zoom",
        )
        Cover(coverUrl, Modifier.fillMaxSize().graphicsLayer { scaleX = zoom; scaleY = zoom }, RoundedCornerShape(10.dp))
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f)))),
        )
        Row(
            Modifier.align(Alignment.BottomStart).padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (playing) "Now playing" else "Continue listening",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.75f),
                )
                Text(
                    song.title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(song.artist, color = Color.White.copy(alpha = 0.75f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(12.dp))
            Box(
                Modifier.size(56.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Default.PlayArrow,
                    contentDescription = if (playing) "Open player" else "Play",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(32.dp),
                )
            }
        }
    }
}

@Composable
fun DailyMixShelf(mixes: List<DailyMix>, cover: (String?) -> String?, onPlay: (List<Song>, Int) -> Unit) {
    if (mixes.isEmpty()) return
    Column {
        SectionTitle("Daily mixes", Modifier.padding(horizontal = 16.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(mixes, key = { it.key }) { mix ->
                Column(Modifier.width(156.dp).clickable { onPlay(mix.songs, 0) }) {
                    Box {
                        Collage(
                            mix.songs.mapNotNull { it.coverArt }.distinct().take(4).map { cover(it) },
                            Modifier.size(156.dp).clip(RoundedCornerShape(10.dp)),
                        )
                        Text(
                            mix.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(10.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.65f))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                    Text(
                        mix.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun SmartPlaylistsSection(
    playlists: List<SmartPlaylist>,
    actions: SongActions,
    cover: (String?) -> String?,
    onPlayList: (List<Song>, Int) -> Unit,
) {
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    val open = playlists.firstOrNull { it.id == openId }
    BackHandler(enabled = open != null) { openId = null }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
        if (open == null) {
            if (playlists.isEmpty()) {
                item { EmptyHint("These fill themselves as your library loads and you listen.") }
            }
            items(playlists, key = { it.id }) { list ->
                BrowseRow(
                    list.name,
                    "${list.songs.size} songs \u00b7 ${list.rule}",
                    cover(list.songs.firstNotNullOfOrNull { it.coverArt }),
                    { openId = list.id },
                )
            }
        } else {
            item {
                TextButton(onClick = { openId = null }) { Text("Back") }
                Text(open.name, style = MaterialTheme.typography.headlineSmall)
                Text(open.rule, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row {
                    TextButton(onClick = { onPlayList(open.songs.take(QUEUE_LIMIT), 0) }) { Text("Play") }
                    TextButton(onClick = { onPlayList(open.songs.shuffled().take(QUEUE_LIMIT), 0) }) { Text("Shuffle") }
                }
            }
            itemsIndexed(open.songs, key = { _, s -> s.id }) { index, song ->
                SongRow(song, cover(song.coverArt), actions, onClick = { playFrom(open.songs, index, onPlayList) })
            }
        }
    }
}

@Composable
fun WhyDialog(title: String, reasons: List<String>, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Why \u201c$title\u201d?") },
        text = {
            Column {
                reasons.forEach { Text(it, Modifier.padding(vertical = 4.dp)) }
                Spacer(Modifier.height(1.dp))
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Got it") } },
    )
}
