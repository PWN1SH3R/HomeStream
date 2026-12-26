package com.homestream.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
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
import com.homestream.app.data.SongList
import com.homestream.app.data.artistsOf

private val SECTIONS = listOf("Playlists", "Liked", "Songs", "Artists", "Genres", "Smart")
private val SORTS = listOf("A-Z", "Recently added", "Most played")

/** Everything you own, in one place. */
@Composable
fun LibraryTab(
    library: LibraryIndex?,
    liked: List<Song>,
    playCounts: Map<String, Int>,
    actions: SongActions,
    cover: (String?) -> String?,
    onPlayList: (List<Song>, Int) -> Unit,
    onArtist: (String) -> Unit,
    onOpen: (SongList) -> Unit,
    playlists: @Composable () -> Unit,
    smart: @Composable () -> Unit,
) {
    var section by rememberSaveable { mutableStateOf(SECTIONS.first()) }
    var sort by rememberSaveable { mutableStateOf(SORTS.first()) }
    val songs = library?.songs.orEmpty()

    Column(Modifier.fillMaxSize()) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(SECTIONS) { name ->
                FilterChip(selected = section == name, onClick = { section = name }, label = { Text(name) })
            }
        }

        val padding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp)
        when (section) {
            "Playlists" -> playlists()

            "Liked", "Songs" -> {
                val isSongs = section == "Songs"
                val shown = remember(songs, liked, sort, playCounts, isSongs) {
                    when {
                        !isSongs -> liked
                        sort == "Recently added" -> songs.sortedByDescending { it.created.orEmpty() }
                        sort == "Most played" -> songs.sortedByDescending { playCounts[it.id] ?: 0 }
                        else -> songs.sortedBy { it.title.lowercase() }
                    }
                }
                LazyColumn(contentPadding = padding) {
                    if (isSongs) {
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SORTS.forEach { name ->
                                    FilterChip(selected = sort == name, onClick = { sort = name }, label = { Text(name) })
                                }
                            }
                        }
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { onPlayList(shown.take(QUEUE_LIMIT), 0) }, enabled = shown.isNotEmpty()) {
                                Text("Play")
                            }
                            OutlinedButton(
                                onClick = { onPlayList(shown.shuffled().take(QUEUE_LIMIT), 0) },
                                enabled = shown.isNotEmpty(),
                            ) { Text("Shuffle") }
                        }
                    }
                    if (shown.isEmpty()) {
                        item { EmptyHint(if (isSongs) "No songs yet." else "Tap the heart on any song to keep it here.") }
                    }
                    itemsIndexed(shown) { i, song ->
                        SongRow(song, cover(song.coverArt), actions, onClick = { playFrom(shown, i, onPlayList) })
                    }
                }
            }

            "Artists" -> {
                val artists = remember(songs) { artistsOf(songs) }
                val list = rememberLazyListState()
                val scope = rememberCoroutineScope()
                val letters = remember(artists) {
                    artists.withIndex()
                        .groupBy { it.value.name.first().uppercaseChar().let { c -> if (c.isLetter()) c else '#' } }
                        .mapValues { it.value.first().index }
                }
                Row(Modifier.fillMaxSize()) {
                    LazyColumn(Modifier.weight(1f), state = list, contentPadding = padding) {
                        items(artists, key = { it.name }) { a ->
                            BrowseRow(a.name, "${a.songCount} songs", cover(a.coverArt), { onArtist(a.name) }, RoundShape)
                        }
                    }
                    LazyColumn(Modifier.padding(end = 4.dp)) {
                        items(letters.entries.toList()) { (letter, index) ->
                            Text(
                                letter.toString(),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.clickable { scope.launch { list.scrollToItem(index) } }
                                    .padding(horizontal = 10.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            }

            "Smart" -> smart()

            else -> LazyColumn(contentPadding = padding) {
                items(library?.genres.orEmpty()) { genre ->
                    val tracks = library?.tracksIn(genre).orEmpty()
                    BrowseRow(genre, "${tracks.size} songs", cover(tracks.firstNotNullOfOrNull { it.coverArt }), {
                        onOpen(SongList(genre, "Genre", tracks))
                    })
                }
            }
        }
    }
}
