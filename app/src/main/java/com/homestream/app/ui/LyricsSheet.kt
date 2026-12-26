package com.homestream.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.homestream.app.data.Lyrics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

private sealed interface LyricsState {
    data object Loading : LyricsState
    data object Missing : LyricsState
    data object Failed : LyricsState
    data class Found(val lyrics: Lyrics) : LyricsState
}

/** Lyrics for the current song. Timed lyrics follow the music, and tapping a line jumps to it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsSheet(
    songId: String,
    load: suspend (String) -> Lyrics?,
    position: () -> Long,
    onSeek: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val state by produceState<LyricsState>(LyricsState.Loading, songId) {
        value = LyricsState.Loading
        value = try {
            load(songId)?.let { LyricsState.Found(it) } ?: LyricsState.Missing
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            LyricsState.Failed
        }
    }
    var pos by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) {
            pos = position()
            delay(300)
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        val pad = Modifier.padding(24.dp)
        when (val s = state) {
            LyricsState.Loading -> Text("Loading lyrics\u2026", pad)
            LyricsState.Missing -> Text("No lyrics for this song. Add a .lrc file with the same name next to it.", pad)
            LyricsState.Failed -> Text("Couldn't load lyrics. Check the connection to your server.", pad)
            is LyricsState.Found -> {
                val lines = s.lyrics.lines
                val current = if (s.lyrics.synced) lines.indexOfLast { (it.startMs ?: Long.MAX_VALUE) <= pos } else -1
                val list = rememberLazyListState()
                LaunchedEffect(current) {
                    if (current >= 0) list.animateScrollToItem((current - 3).coerceAtLeast(0))
                }
                LazyColumn(
                    state = list,
                    modifier = Modifier.fillMaxWidth().fillMaxHeight(0.8f),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp),
                ) {
                    itemsIndexed(lines) { i, line ->
                        val start = line.startMs
                        Text(
                            line.text.ifBlank { "\u266a" },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = if (i == current) FontWeight.ExtraBold else FontWeight.Normal,
                            color = if (!s.lyrics.synced || i == current) MaterialTheme.colorScheme.onSurface
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = start != null) { start?.let(onSeek) }
                                .padding(vertical = 6.dp),
                        )
                    }
                }
            }
        }
    }
}
