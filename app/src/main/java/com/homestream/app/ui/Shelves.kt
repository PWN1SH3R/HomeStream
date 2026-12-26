package com.homestream.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.homestream.app.data.Song
import com.homestream.app.reco.DialItem
import com.homestream.app.reco.HomeShelves
import com.homestream.app.reco.MixItem
import com.homestream.app.reco.Shelf
import com.homestream.app.reco.SpotlightItem
import kotlin.math.absoluteValue

/** Reports what a shelf is showing, once per session, so shown-but-not-tapped can be told apart. */
@Composable
private fun SeenEffect(shelf: String, ids: List<String>, onSeen: (String, List<String>) -> Unit) {
    LaunchedEffect(shelf, ids) { if (ids.isNotEmpty()) onSeen(shelf, ids) }
}

@Composable
private fun ShelfHeader(title: String, trailing: @Composable (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 18.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.padding(end = 10.dp).size(width = 4.dp, height = 22.dp)
                .clip(CircleShape).background(MaterialTheme.colorScheme.primary),
        )
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.weight(1f),
        )
        trailing?.invoke()
    }
}

private val sidePadding = PaddingValues(horizontal = 16.dp)

/** The "All" view: shelves in habit order, with every empty shelf left out. */
@Composable
fun HomeShelvesView(
    shelves: HomeShelves,
    cover: (String?) -> String?,
    actions: SongActions,
    onPlaySingle: (Song) -> Unit,
    onPlayList: (List<Song>, Int) -> Unit,
    onRadio: (Song) -> Unit,
    onArtistRadio: (String) -> Unit,
    onTogglePin: (DialItem) -> Unit,
    onSeen: (String, List<String>) -> Unit,
    header: @Composable () -> Unit = {},
) {
    val visible = shelves.order.filterNot { shelves.isEmpty(it) }
    LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
        item(key = "header") { header() }
        if (visible.isEmpty()) {
            item(key = "empty") {
                EmptyHint(
                    "Play a few songs and your shelves will fill up here.",
                    Modifier.padding(horizontal = 16.dp),
                )
            }
        }
        visible.forEach { shelf ->
            item(key = shelf.name) {
                when (shelf) {
                    Shelf.SPEED_DIAL -> SpeedDialShelf(
                        shelves.speedDial, cover, onPlaySingle, onArtistRadio, onTogglePin, onSeen,
                    )

                    Shelf.LISTEN_AGAIN -> ListenAgainShelf(shelves.listenAgain, cover, onPlaySingle, onSeen)

                    Shelf.QUICK_PICKS -> QuickPicksShelf(
                        shelves.quickPicks, cover, actions, onRadio,
                        onPlayAll = { onPlayList(shelves.quickPicks, 0) }, onSeen = onSeen,
                    )

                    Shelf.MIXED_FOR_YOU -> MixedForYouShelf(shelves.mixes, { onPlayList(it.songs, 0) }, onSeen)

                    Shelf.FORGOTTEN -> SquareShelf(
                        "Rediscover", shelves.forgotten, cover,
                        onPlay = { _, index -> onPlayList(shelves.forgotten, index) }, onSeen = onSeen,
                    )

                    Shelf.SPOTLIGHT -> SpotlightShelf(shelves.spotlight, cover, { onPlayList(it.songs, 0) }, onSeen)

                    Shelf.SIMILAR -> shelves.similar?.let { sim ->
                        SimilarShelf(
                            artist = sim.artist,
                            chips = sim.artists.map { it.name to it.coverArt },
                            songs = sim.songs,
                            cover = cover,
                            onArtist = onArtistRadio,
                            onSong = onPlaySingle,
                            onSeen = onSeen,
                        )
                    }

                    Shelf.NEW_ADDITIONS -> SquareShelf(
                        "New Additions", shelves.newAdditions, cover,
                        onPlay = { song, _ -> onPlaySingle(song) }, onSeen = onSeen,
                    )

                    Shelf.GENRE -> Column {
                        shelves.genreShelves.forEach { g ->
                            SquareShelf(
                                g.genre, g.songs, cover,
                                onPlay = { _, index -> onPlayList(g.songs, index) }, onSeen = onSeen,
                            )
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// 1. Speed Dial: pages of 3 x 3 square tiles
// ---------------------------------------------------------------------------------------------

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SpeedDialShelf(
    items: List<DialItem>,
    cover: (String?) -> String?,
    onPlaySong: (Song) -> Unit,
    onPlayArtist: (String) -> Unit,
    onTogglePin: (DialItem) -> Unit,
    onSeen: (String, List<String>) -> Unit,
) {
    val pages = remember(items) { items.chunked(9) }
    val haptic = LocalHapticFeedback.current
    SeenEffect("Speed Dial", items.take(9).map { it.key }, onSeen)

    Column {
        ShelfHeader("Speed Dial")
        val state = rememberPagerState(pageCount = { pages.size })
        HorizontalPager(
            state = state,
            contentPadding = sidePadding,
            pageSpacing = 12.dp,
            verticalAlignment = Alignment.Top,
        ) { pageIndex ->
            val page = pages[pageIndex]
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (r in 0..2) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (c in 0..2) {
                            val item = page.getOrNull(r * 3 + c)
                            if (item == null) {
                                Spacer(Modifier.weight(1f).aspectRatio(1f))
                            } else {
                                DialTile(
                                    item = item,
                                    coverUrl = cover(item.coverArt),
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        if (item.song != null) onPlaySong(item.song)
                                        else item.artist?.let(onPlayArtist)
                                    },
                                    onLongClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onTogglePin(item)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DialTile(
    item: DialItem,
    coverUrl: String?,
    modifier: Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier
            .aspectRatio(1f)
            .clip(shape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Cover(coverUrl, Modifier.matchParentSize(), shape)
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.85f)),
            ),
        )
        Text(
            item.title,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.align(Alignment.BottomStart).padding(8.dp),
        )
        if (item.kind == "artist") {
            Icon(
                Icons.Default.Person,
                contentDescription = "Artist",
                tint = Color.White.copy(alpha = 0.9f),
                modifier = Modifier.align(Alignment.TopStart).padding(6.dp).size(16.dp),
            )
        }
        if (item.pinned) {
            Icon(
                Icons.Filled.PushPin,
                contentDescription = "Pinned",
                tint = Color.White,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f))
                    .padding(3.dp)
                    .size(14.dp),
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// 2. Listen Again: 2 rows x 3 columns, scrolls sideways
// ---------------------------------------------------------------------------------------------

@Composable
private fun ListenAgainShelf(
    songs: List<Song>,
    cover: (String?) -> String?,
    onPlay: (Song) -> Unit,
    onSeen: (String, List<String>) -> Unit,
) {
    SeenEffect("Listen Again", songs.take(6).map { it.id }, onSeen)
    Column {
        ShelfHeader("Listen Again")
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val tile = (maxWidth - 32.dp - 20.dp) / 3
            val cellHeight = tile + 24.dp
            LazyHorizontalGrid(
                rows = GridCells.Fixed(2),
                modifier = Modifier.fillMaxWidth().height(cellHeight * 2 + 10.dp),
                contentPadding = sidePadding,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(songs, key = { it.id }) { song ->
                    Column(Modifier.width(tile).clickable { onPlay(song) }) {
                        Cover(cover(song.coverArt), Modifier.size(tile), RoundedCornerShape(10.dp))
                        Text(
                            song.title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// 3. Quick Picks: pages of 4 rows, next page peeks in
// ---------------------------------------------------------------------------------------------

@Composable
private fun QuickPicksShelf(
    songs: List<Song>,
    cover: (String?) -> String?,
    actions: SongActions,
    onRadio: (Song) -> Unit,
    onPlayAll: () -> Unit,
    onSeen: (String, List<String>) -> Unit,
) {
    val pages = remember(songs) { songs.chunked(4) }
    SeenEffect("Quick Picks", songs.take(4).map { it.id }, onSeen)
    Column {
        ShelfHeader("Quick Picks") {
            TextButton(onClick = onPlayAll) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("Play all")
            }
        }
        val state = rememberPagerState(pageCount = { pages.size })
        HorizontalPager(
            state = state,
            contentPadding = PaddingValues(start = 16.dp, end = if (pages.size > 1) 56.dp else 16.dp),
            pageSpacing = 12.dp,
            verticalAlignment = Alignment.Top,
        ) { pageIndex ->
            Column(Modifier.fillMaxWidth()) {
                pages[pageIndex].forEach { song ->
                    var menu by remember { mutableStateOf(false) }
                    Row(
                        Modifier.fillMaxWidth().height(60.dp).clickable { onRadio(song) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Cover(cover(song.coverArt), Modifier.size(48.dp), RoundedCornerShape(8.dp))
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                song.artist,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// 4. Mixed For You: square gradient cards with featured artists underneath
// ---------------------------------------------------------------------------------------------

@Composable
private fun MixedForYouShelf(
    mixes: List<MixItem>,
    onPlay: (MixItem) -> Unit,
    onSeen: (String, List<String>) -> Unit,
) {
    SeenEffect("Mixed For You", mixes.take(3).map { it.key }, onSeen)
    Column {
        ShelfHeader("Mixed For You")
        LazyRow(contentPadding = sidePadding, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(mixes, key = { it.key }) { mix ->
                val hue = (mix.title.hashCode().absoluteValue % 360).toFloat()
                Column(Modifier.width(170.dp).clickable { onPlay(mix) }) {
                    Box(
                        Modifier
                            .size(170.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(Color.hsv(hue, 0.6f, 0.6f), Color.hsv((hue + 50f) % 360f, 0.7f, 0.28f)),
                                ),
                            ),
                    ) {
                        if (mix.smart) {
                            Text(
                                "48h",
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(10.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color.Black.copy(alpha = 0.35f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                        Text(
                            mix.title,
                            color = Color.White,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Black,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.align(Alignment.BottomStart).padding(14.dp),
                        )
                    }
                    Text(
                        mix.artists,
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

// ---------------------------------------------------------------------------------------------
// 5 and 8. Square song carousels (Forgotten Favorites, New Additions, genre shelves)
// ---------------------------------------------------------------------------------------------

@Composable
private fun SquareShelf(
    title: String,
    songs: List<Song>,
    cover: (String?) -> String?,
    onPlay: (Song, Int) -> Unit,
    onSeen: (String, List<String>) -> Unit,
) {
    SeenEffect(title, songs.take(3).map { it.id }, onSeen)
    Column {
        ShelfHeader(title)
        LazyRow(contentPadding = sidePadding, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            itemsIndexed(songs, key = { _, s -> s.id }) { index, song -> SquareSongCard(song, cover) { onPlay(song, index) } }
        }
    }
}

@Composable
private fun SquareSongCard(song: Song, cover: (String?) -> String?, onClick: () -> Unit) {
    Column(Modifier.width(132.dp).clickable(onClick = onClick)) {
        Cover(cover(song.coverArt), Modifier.size(132.dp), RoundedCornerShape(8.dp))
        Text(
            song.title,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 6.dp),
        )
        Text(
            song.artist,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ---------------------------------------------------------------------------------------------
// 6. Spotlight: 16:9 widescreen cards
// ---------------------------------------------------------------------------------------------

@Composable
private fun SpotlightShelf(
    items: List<SpotlightItem>,
    cover: (String?) -> String?,
    onPlay: (SpotlightItem) -> Unit,
    onSeen: (String, List<String>) -> Unit,
) {
    SeenEffect("Spotlight", items.take(2).map { it.key }, onSeen)
    Column {
        ShelfHeader("Spotlight")
        LazyRow(contentPadding = sidePadding, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(items, key = { it.key }) { item ->
                val shape = RoundedCornerShape(10.dp)
                Box(Modifier.width(280.dp).aspectRatio(16f / 9f).clip(shape).clickable { onPlay(item) }) {
                    Cover(cover(item.coverArt), Modifier.matchParentSize(), shape)
                    Box(
                        Modifier.matchParentSize().background(
                            Brush.verticalGradient(0.35f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.88f)),
                        ),
                    )
                    if (item.genre.isNotBlank()) {
                        Text(
                            item.genre,
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(10.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color.Black.copy(alpha = 0.45f))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) {
                        Text(
                            item.title,
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            item.stat,
                            color = Color.White.copy(alpha = 0.8f),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// 7. Similar to [Artist]: round artist avatars, then square songs
// ---------------------------------------------------------------------------------------------

@Composable
private fun SimilarShelf(
    artist: String,
    chips: List<Pair<String, String?>>,
    songs: List<Song>,
    cover: (String?) -> String?,
    onArtist: (String) -> Unit,
    onSong: (Song) -> Unit,
    onSeen: (String, List<String>) -> Unit,
) {
    SeenEffect("Similar to $artist", chips.take(3).map { "artist:" + it.first } + songs.take(2).map { it.id }, onSeen)
    Column {
        ShelfHeader("Similar to $artist")
        LazyRow(contentPadding = sidePadding, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(chips, key = { "a-" + it.first }) { (name, art) ->
                Column(
                    Modifier.width(96.dp).clickable { onArtist(name) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Cover(cover(art), Modifier.size(96.dp), CircleShape)
                    Text(
                        name,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
            items(songs, key = { "s-" + it.id }) { song -> SquareSongCard(song, cover) { onSong(song) } }
        }
    }
}
