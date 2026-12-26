package com.homestream.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.homestream.app.data.LibraryIndex
import com.homestream.app.data.SearchIndex
import com.homestream.app.data.Song
import com.homestream.app.data.SongList
import com.homestream.app.data.artistsOf
import com.homestream.app.data.searchKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** One search box for songs and artists. Works from the saved library, so it is instant. */
@Composable
fun SearchTab(
    library: LibraryIndex?,
    recent: List<String>,
    actions: SongActions,
    cover: (String?) -> String?,
    onPlaySingle: (Song) -> Unit,
    onArtist: (String) -> Unit,
    onOpen: (SongList) -> Unit,
    onRemember: (String) -> Unit,
    onClearRecent: () -> Unit,
    onShuffleAll: () -> Unit,
    onSurprise: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val songs = library?.songs.orEmpty()
    val index = remember(songs) { SearchIndex(songs) }
    val artists = remember(songs) { artistsOf(songs) }

    val results by produceState(emptyList<Song>(), query, index) {
        delay(150) // wait for a pause in typing
        value = withContext(Dispatchers.Default) { index.search(query) }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Songs and artists") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) { Icon(Icons.Default.Clear, contentDescription = "Clear") }
                }
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        )

        LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
            if (query.isBlank()) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onShuffleAll) { Text("Shuffle all") }
                        OutlinedButton(onClick = onSurprise) { Text("Surprise me") }
                    }
                }
                if (recent.isNotEmpty()) {
                    item { SectionTitle("Recent searches") }
                    items(recent) { text -> TextButton(onClick = { query = text }) { Text(text) } }
                    item { TextButton(onClick = onClearRecent) { Text("Clear history") } }
                }
                item { SectionTitle("Browse genres") }
                items(library?.genres.orEmpty()) { genre ->
                    val tracks = library?.tracksIn(genre).orEmpty()
                    BrowseRow(genre, "${tracks.size} songs", cover(tracks.firstNotNullOfOrNull { it.coverArt }), {
                        onOpen(SongList(genre, "Genre", tracks))
                    })
                }
            } else {
                val key = searchKey(query)
                val artistHits = if (key.isEmpty()) emptyList() else artists.filter { searchKey(it.name).contains(key) }.take(4)

                if (artistHits.isNotEmpty()) item { SectionTitle("Artists") }
                items(artistHits) { a ->
                    BrowseRow(a.name, "Artist \u00b7 ${a.songCount} songs", cover(a.coverArt), {
                        onRemember(query)
                        onArtist(a.name)
                    }, RoundShape)
                }
                if (results.isNotEmpty()) item { SectionTitle("Songs") }
                itemsIndexed(results) { _, song ->
                    SongRow(song, cover(song.coverArt), actions, onClick = {
                        onRemember(query)
                        onPlaySingle(song)
                    })
                }
                if (results.isEmpty() && artistHits.isEmpty()) {
                    item { EmptyHint("No matches for \"$query\".") }
                }
            }
        }
    }
}
