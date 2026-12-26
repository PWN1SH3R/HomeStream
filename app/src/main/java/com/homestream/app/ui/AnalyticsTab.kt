package com.homestream.app.ui

import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.homestream.app.data.LibraryIndex
import com.homestream.app.data.db.toSong
import com.homestream.app.reco.BoardMode
import com.homestream.app.reco.boardWindow
import com.homestream.app.reco.monthOf
import com.homestream.app.reco.rankSongs
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import com.homestream.app.data.Song
import com.homestream.app.data.db.PlayEvent
import com.homestream.app.reco.listeningStats
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.homestream.app.data.db.ListenEvent
import com.homestream.app.reco.RadarPoint
import com.homestream.app.reco.RecommendationEngine
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

@Composable
fun AnalyticsTab(
    allPlays: List<com.homestream.app.data.db.PlayEvent>,
    engine: RecommendationEngine,
    events: List<ListenEvent>,
    libraryGenres: List<String>,
    accent: Color,
    plays: List<PlayEvent>,
    cover: (String?) -> String?,
    listensBetween: (Long, Long) -> Flow<List<ListenEvent>>,
    library: LibraryIndex?,
    onPlayList: (List<Song>, Int) -> Unit,
    monthStatus: String?,
    onSaveMonth: (YearMonth) -> Unit,
) {
    val now = rememberNow()
    var period by rememberSaveable { mutableIntStateOf(0) }
    val days = statPeriods[period].second
    val stats = remember(plays, now, period) { listeningStats(plays, System.currentTimeMillis(), days) }

    var mode by rememberSaveable { mutableStateOf(BoardMode.WEEKLY) }
    var back by rememberSaveable { mutableIntStateOf(0) }
    val zone = ZoneId.systemDefault()
    // Also keyed on events so a new play just after a week or month turns over is picked up at once.
    val window = remember(mode, back, now, events) { boardWindow(mode, System.currentTimeMillis(), back, zone) }
    val inWindow by remember(window.from, window.until) { listensBetween(window.from, window.until) }
        .collectAsStateWithLifecycle(emptyList())
    val ranks = remember(inWindow, mode) { rankSongs(inWindow, mode.size) }
    // Prefer the library's folder-parsed title and artist in case files have been re-organised.
    val byId = remember(library) { library?.songs.orEmpty().associateBy { it.id } }
    val rankedSongs = remember(ranks, byId) { ranks.map { byId[it.latest.songId] ?: it.latest.toSong() } }
    val oldest = remember(events) { events.minOfOrNull { it.playedAt } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
    ) {
        item(key = "title") {
            Text(
                "Your stats",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(top = 16.dp, bottom = 12.dp),
            )
        }

        item(key = "board-header") {
            LeaderboardHeader(
                mode = mode,
                onMode = {
                    mode = it
                    back = 0
                },
                label = window.label,
                back = back,
                canGoBack = oldest != null && oldest < window.from,
                onBack = { back = it },
                status = monthStatus,
                onSaveMonth = { onSaveMonth(monthOf(window.from, zone)) },
                canSave = ranks.isNotEmpty(),
            )
        }
        if (ranks.isEmpty()) {
            item(key = "board-empty") {
                EmptyHint("Nothing played in this period yet.", Modifier.padding(horizontal = 16.dp))
            }
        }
        itemsIndexed(ranks, key = { _, r -> "rank-" + r.latest.songId }) { index, row ->
            val song = rankedSongs[index]
            LeaderboardRow(
                rank = index + 1,
                title = song.title,
                artist = song.artist,
                coverUrl = cover(song.coverArt),
                plays = row.plays,
                activeDays = row.activeDays,
                percent = row.percent,
                onClick = { onPlayList(rankedSongs, index) },
            )
        }
        item(key = "board-footer") {
            LeaderboardFooter()
            Spacer(Modifier.height(20.dp))
        }

        item(key = "stats") { StatsSection(stats, period, { period = it }) }
        item(key = "insights") { InsightsSection(allPlays) }

        

    }
}
