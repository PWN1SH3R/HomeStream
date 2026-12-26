package com.homestream.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.homestream.app.data.db.PlayEvent
import com.homestream.app.reco.heatmap
import com.homestream.app.reco.recap
import com.homestream.app.reco.topArtists
import com.homestream.app.reco.weekCompare
import java.time.YearMonth
import java.time.format.DateTimeFormatter

private val DAYS = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

/** This week against last, when you listen, who you listen to, and monthly or yearly recaps. */
@Composable
fun InsightsSection(plays: List<PlayEvent>) {
    val now = rememberNow()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(bottom = 12.dp)) {
        Panel("This week") {
            val week = remember(plays, now) { weekCompare(plays, System.currentTimeMillis()) }
            Text(formatTotal(week.thisWeekMs / 1000), style = MaterialTheme.typography.headlineMedium)
            val difference = week.thisWeekMs - week.lastWeekSoFarMs
            Text(
                when {
                    week.lastWeekTotalMs == 0L -> "Nothing last week to compare with."
                    difference >= 0 -> formatTotal(difference / 1000) + " more than this time last week"
                    else -> formatTotal(-difference / 1000) + " less than this time last week"
                },
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                "Last week in total: " + formatTotal(week.lastWeekTotalMs / 1000),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Panel("When you listen") {
            val grid = remember(plays) { heatmap(plays) }
            val top = grid.maxOf { it.max() }.coerceAtLeast(1L)
            val accent = MaterialTheme.colorScheme.primary
            DAYS.forEachIndexed { day, label ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(label, Modifier.width(36.dp), style = MaterialTheme.typography.labelSmall)
                    Canvas(
                        Modifier.weight(1f).height(18.dp).semantics {
                            contentDescription = label + ": " + formatTotal(grid[day].sum() / 1000)
                        },
                    ) {
                        val cell = size.width / 24f
                        val gap = 2.dp.toPx()
                        for (hour in 0..23) {
                            val strength = grid[day][hour].toFloat() / top
                            drawRoundRect(
                                color = accent.copy(alpha = if (strength > 0f) 0.3f + 0.7f * strength else 0.08f),
                                topLeft = Offset(hour * cell, gap / 2),
                                size = Size((cell - gap).coerceAtLeast(1f), size.height - gap),
                                cornerRadius = CornerRadius(3.dp.toPx()),
                            )
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(start = 36.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf("00:00", "06:00", "12:00", "18:00", "23:00").forEach {
                    Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        Panel("Top artists, all time") {
            val artists = remember(plays) { topArtists(plays) }
            if (artists.isEmpty()) EmptyHint("Play some music to see this.")
            val top = artists.firstOrNull()?.listenedMs?.coerceAtLeast(1L) ?: 1L
            artists.forEach {
                Row(Modifier.padding(top = 6.dp)) {
                    Text(it.artist, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(formatTotal(it.listenedMs / 1000), style = MaterialTheme.typography.bodySmall)
                }
                LinearProgressIndicator(
                    progress = { it.listenedMs.toFloat() / top },
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                )
            }
        }

        Panel("Recap") { RecapContent(plays) }
    }
}

@Composable
private fun RecapContent(plays: List<PlayEvent>) {
    var yearly by rememberSaveable { mutableStateOf(false) }
    var back by rememberSaveable { mutableIntStateOf(0) }
    val month = YearMonth.now().minusMonths(if (yearly) 0L else back.toLong())
    val year = if (yearly) YearMonth.now().year - back else month.year
    val result = remember(plays, yearly, back) { recap(plays, year, if (yearly) null else month.monthValue) }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = !yearly, onClick = { yearly = false; back = 0 }, label = { Text("Month") })
        FilterChip(selected = yearly, onClick = { yearly = true; back = 0 }, label = { Text("Year") })
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { back++ }) { Text("Earlier") }
        Text(
            if (yearly) year.toString() else month.format(DateTimeFormatter.ofPattern("MMMM yyyy")),
            Modifier.weight(1f),
            style = MaterialTheme.typography.titleSmall,
        )
        TextButton(onClick = { back-- }, enabled = back > 0) { Text("Later") }
    }
    if (result == null) {
        EmptyHint("Nothing played then.")
        return
    }
    Text(formatTotal(result.listenedMs / 1000), style = MaterialTheme.typography.headlineMedium)
    Text("${result.plays} plays, ${result.newSongs} songs you hadn't heard before")
    result.topGenre?.let { Text("Top genre: $it") }
    result.busiestDay?.let { Text("Biggest day: " + it.format(DateTimeFormatter.ofPattern("d MMMM"))) }
    Ranked("Top songs", result.topSongs)
    Ranked("Top artists", result.topArtists)
}

@Composable
private fun Ranked(title: String, rows: List<String>) {
    if (rows.isEmpty()) return
    Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 10.dp))
    rows.forEachIndexed { i, row -> Text("${i + 1}. $row", maxLines = 1, overflow = TextOverflow.Ellipsis) }
}
