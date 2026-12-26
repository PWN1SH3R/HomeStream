package com.homestream.app.ui

import coil.imageLoader
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.background
import androidx.compose.material3.TextButton
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.homestream.app.data.LibraryIndex
import com.homestream.app.data.Song
import com.homestream.app.data.db.LikedTrack
import com.homestream.app.data.db.ListenEvent
import com.homestream.app.data.db.PinnedItem
import com.homestream.app.data.db.pinnedArtist
import com.homestream.app.data.db.toPinned
import com.homestream.app.data.db.toSong
import com.homestream.app.reco.DailyMix
import com.homestream.app.reco.HistoryRow
import com.homestream.app.reco.RecommendationEngine
import com.homestream.app.reco.Signals
import com.homestream.app.reco.buildHomeShelves

private const val ALL = "all"
private const val MIXES = "mixes"
private const val LIKED = "liked"
private const val GENRE_PREFIX = "g:"

/**
 * Home: filter chips (All, Mixes, Liked, then every genre by current affinity) over a feed made
 * only of songs that have a Full Play. Nothing unplayed ever shows up here.
 */
@Composable
fun HomeTab(
    engine: RecommendationEngine,
    events: List<ListenEvent>,
    libraryGenres: List<String>,
    liked: List<LikedTrack>,
    actions: SongActions,
    cover: (String?) -> String?,
    onPlaySingle: (Song) -> Unit,
    onPlayList: (List<Song>, Int) -> Unit,
    library: LibraryIndex?,
    signals: Signals,
    pins: List<PinnedItem>,
    history: List<HistoryRow>,
    originCounts: Map<String, Int>,
    onRadio: (Song) -> Unit,
    onArtistRadio: (String) -> Unit,
    onTogglePin: (PinnedItem) -> Unit,
    onSeen: (String, List<String>) -> Unit,
    dailyMixes: List<DailyMix>,
    nowPlaying: Song?,
    onOpenPlayer: () -> Unit,
) {
    val now = rememberNow()
    var selected by rememberSaveable { mutableStateOf(ALL) }

    val genres = remember(libraryGenres, events, now) { engine.orderedGenres(libraryGenres, events, now) }
    val mixes = remember(events, now) { engine.smartMixes(events, now) }
    val likedSongs = remember(liked) { liked.map { it.toSong() } }
    val heroMixes = remember(mixes, signals) {
        mixes.mapNotNull { mix ->
            val songs = mix.tracks.map { it.toSong() }.filter { signals.allows(it) }
            if (songs.isEmpty()) null
            else HeroMix("sm-" + mix.genre, mix.genre, "${songs.size} tracks \u00b7 Active for 48h", songs)
        }
    }
    val shelves = remember(events, signals, pins, history, originCounts, library, mixes) {
        buildHomeShelves(
            engine = engine,
            events = events,
            signals = signals,
            pins = pins,
            history = history.map { it.entry },
            originCounts = originCounts,
            library = library,
            smartMixes = mixes,
            now = System.currentTimeMillis(),
        )
    }

    val active = when {
        selected == ALL || selected == MIXES || selected == LIKED -> selected
        selected.removePrefix(GENRE_PREFIX) in genres -> selected
        else -> ALL
    }

    var opened by remember { mutableStateOf<List<Song>?>(null) }
    val open: (List<Song>, Int) -> Unit = { songs, i -> if (i == 0) opened = songs else onPlayList(songs, i) }
    opened?.let { songs ->
        androidx.activity.compose.BackHandler { opened = null }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
            item {
                val context = androidx.compose.ui.platform.LocalContext.current
                var art by remember(songs) { mutableStateOf<Any?>(cover(songs.firstOrNull()?.coverArt)) }
                androidx.compose.runtime.LaunchedEffect(songs) {
                    var area = 0
                    songs.mapNotNull { it.coverArt }.distinct().take(12).forEach { id ->
                        val url = cover(id)?.replace("size=300", "size=2000") ?: return@forEach
                        val d = context.imageLoader.execute(
                            coil.request.ImageRequest.Builder(context).data(url).size(coil.size.Size.ORIGINAL)
                                .memoryCacheKey("big-$id").diskCacheKey("big-$id").build(),
                        ).drawable ?: return@forEach
                        if (d.intrinsicWidth * d.intrinsicHeight > area) { area = d.intrinsicWidth * d.intrinsicHeight; art = d }
                    }
                }
                Column(
                    Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(MaterialTheme.colorScheme.primary.copy(alpha = 0.7f), Color.Transparent))).padding(16.dp),
                ) {
                    TextButton(onClick = { opened = null }) { Text("Back", color = MaterialTheme.colorScheme.onBackground) }
                    coil.compose.AsyncImage(art, null, Modifier.fillMaxWidth(0.6f).aspectRatio(1f).align(Alignment.CenterHorizontally), contentScale = ContentScale.Crop)
                    Text("${songs.size} songs", Modifier.padding(top = 16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { onPlayList(songs, 0) }) { Text("Play") }
                        OutlinedButton(onClick = { onPlayList(songs.shuffled(), 0) }) { Text("Shuffle") }
                    }
                }
            }
            itemsIndexed(songs) { i, s -> SongRow(s, cover(s.coverArt), actions, onClick = { onPlayList(songs, i) }) }
        }
        return
    }

    Column(Modifier.fillMaxSize()) {
        Greeting()

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                FilterChip(selected = active == ALL, onClick = { selected = ALL }, label = { Text("All") })
            }
            item {
                FilterChip(
                    selected = active == MIXES,
                    onClick = { selected = MIXES },
                    label = { Text(if (mixes.isEmpty()) "Mixes" else "Mixes (${mixes.size})") },
                )
            }
            item {
                FilterChip(selected = active == LIKED, onClick = { selected = LIKED }, label = { Text("Liked") })
            }
            items(genres, key = { GENRE_PREFIX + it }) { genre ->
                FilterChip(
                    selected = active == GENRE_PREFIX + genre,
                    onClick = { selected = GENRE_PREFIX + genre },
                    label = { Text(genre) },
                )
            }
        }

        when {
            active == ALL -> HomeShelvesView(
                shelves = shelves,
                cover = cover,
                actions = actions,
                onPlaySingle = onPlaySingle,
                onPlayList = open,
                onRadio = onRadio,
                onArtistRadio = onArtistRadio,
                onTogglePin = { item ->
                    val now0 = System.currentTimeMillis()
                    val pin = item.song?.toPinned(now0)
                        ?: pinnedArtist(item.title, item.coverArt, item.genre, now0)
                    onTogglePin(pin)
                },
                onSeen = { shelf, ids -> onSeen(shelf, ids) },
                header = {
                    Column {
                        val last = history.firstOrNull()?.entry?.toSong()?.takeIf { signals.allows(it) }
                        val hero = nowPlaying ?: last
                        if (hero != null) {
                            ContinueCard(
                                song = hero,
                                coverUrl = cover(hero.coverArt),
                                playing = nowPlaying != null,
                                onClick = { if (nowPlaying != null) onOpenPlayer() else onPlaySingle(hero) },
                            )
                        }
                        DailyMixShelf(dailyMixes, cover, onPlayList)
                    }
                },
            )

            active == MIXES -> {
                LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                    if (mixes.isEmpty()) {
                        item(key = "no-mixes") {
                            EmptyHint(
                                "No active mixes. Play a song twice and another song in the same genre " +
                                    "within 48 hours to start one.",
                            )
                        }
                    }
                    if (mixes.isNotEmpty()) {
                        item(key = "mixes-row") { MixCarousel(heroMixes, cover, open) }
                    }
                    mixes.forEach { mix ->
                        val songs = mix.tracks.map { it.toSong() }.filter { signals.allows(it) }
                        item(key = "mix-title-" + mix.genre) { SectionTitle(mix.genre) }
                        itemsIndexed(songs, key = { _, s -> "mt-" + mix.genre + "-" + s.id }) { index, song ->
                            SongRow(song, cover(song.coverArt), actions, onClick = { onPlayList(songs, index) })
                        }
                    }
                }
            }

            active == LIKED -> {
                LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                    item(key = "liked-actions") {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { onPlayList(likedSongs, 0) }, enabled = likedSongs.isNotEmpty()) {
                                Text("Play all")
                            }
                            OutlinedButton(onClick = { onPlayList(likedSongs.shuffled(), 0) }, enabled = likedSongs.isNotEmpty()) {
                                Text("Shuffle")
                            }
                        }
                    }
                    if (likedSongs.isEmpty()) {
                        item(key = "liked-empty") { EmptyHint("Tap the heart on any song to keep it here.") }
                    }
                    itemsIndexed(likedSongs, key = { _, s -> "l-" + s.id }) { index, song ->
                        SongRow(song, cover(song.coverArt), actions, onClick = { onPlayList(likedSongs, index) })
                    }
                }
            }

            else -> {
                val genre = active.removePrefix(GENRE_PREFIX)
                val feed = remember(events, now, genre, signals) {
                    engine.homeFeed(events, now, 200, genre).filter { signals.allows(it.latest.toSong()) }
                }
                val genreHeroes = remember(heroMixes, feed, genre) {
                    val list = heroMixes.filter { it.title == genre }.toMutableList()
                    val top = feed.take(25).map { it.latest.toSong() }
                    if (top.size >= 2) list += HeroMix("top-$genre", "Top $genre", "${top.size} tracks \u00b7 Your most played", top)
                    list.toList()
                }
                LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                    if (genreHeroes.isNotEmpty()) {
                        item(key = "genre-heroes-title") { SectionTitle("Featured $genre mixes") }
                        item(key = "genre-heroes") { MixCarousel(genreHeroes, cover, open) }
                    }
                    if (feed.isEmpty()) {
                        item(key = "genre-empty") { EmptyHint("You haven't listened to any $genre yet.") }
                    }
                    itemsIndexed(feed, key = { _, r -> "gf-" + r.latest.songId }) { _, ranked ->
                        val song = ranked.latest.toSong()
                        SongRow(song, cover(song.coverArt), actions, onClick = { onPlaySingle(song) }, showGenre = false)
                    }
                }
            }
        }
    }
}

private data class HeroMix(val key: String, val title: String, val subtitle: String, val songs: List<Song>)

/** Horizontal carousel of tall 3:4 mix cards with 22dp corners. */
@Composable
private fun MixCarousel(
    mixes: List<HeroMix>,
    cover: (String?) -> String?,
    onPlayList: (List<Song>, Int) -> Unit,
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
    ) {
        items(mixes, key = { it.key }) { mix ->
            MixCard(
                title = mix.title,
                subtitle = mix.subtitle,
                covers = mix.songs.mapNotNull { it.coverArt }.distinct().take(4).map { cover(it) },
                accent = MaterialTheme.colorScheme.primary,
                onPlay = { onPlayList(mix.songs, 0) },
                modifier = Modifier.width(190.dp).aspectRatio(3f / 4f),
                corner = 22.dp,
            )
        }
    }
}
