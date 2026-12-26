package com.homestream.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.homestream.app.reco.ListeningStats

/** Period label to number of days; null is all time. */
val statPeriods: List<Pair<String, Int?>> = listOf("7 days" to 7, "30 days" to 30, "All time" to null)

@Composable
fun StatsSection(
    stats: ListeningStats,
    period: Int,
    onPeriod: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(bottom = 12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            statPeriods.forEachIndexed { i, (label, _) ->
                FilterChip(selected = i == period, onClick = { onPeriod(i) }, label = { Text(label) })
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Tile("Time listened", formatTotal(stats.listenedMs / 1000), Modifier.weight(1f))
            Tile("Plays", stats.plays.toString(), Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Tile("Songs / artists", "${stats.differentSongs} / ${stats.differentArtists}", Modifier.weight(1f))
            Tile("Skipped early", "${stats.skipPercent}%", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Tile("Day streak", stats.currentStreak.toString(), Modifier.weight(1f))
            Tile("Best streak", stats.longestStreak.toString(), Modifier.weight(1f))
        }

        Panel("Last 14 days") {
            val top = stats.lastDays.maxOrNull()?.coerceAtLeast(1L) ?: 1L
            Row(
                Modifier.fillMaxWidth().height(96.dp).semantics {
                    contentDescription = "Listening time per day. Today " + formatTotal(stats.lastDays.last() / 1000)
                },
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                stats.lastDays.forEach { ms ->
                    Box(
                        Modifier
                            .weight(1f)
                            .height((4 + 92 * ms.toFloat() / top).dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = if (ms > 0) 1f else 0.2f)),
                    )
                }
            }
            Text(
                "Busiest day: " + formatTotal((stats.lastDays.maxOrNull() ?: 0L) / 1000),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }

        Panel("Time of day") {
            val top = stats.byTimeOfDay.maxOrNull()?.coerceAtLeast(1L) ?: 1L
            listOf("Morning", "Afternoon", "Evening", "Night").zip(stats.byTimeOfDay).forEach { (label, ms) ->
                Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(label, Modifier.width(88.dp), style = MaterialTheme.typography.bodySmall)
                    Box(Modifier.weight(1f)) {
                        Box(
                            Modifier
                                .fillMaxWidth((ms.toFloat() / top).coerceIn(0.02f, 1f))
                                .height(10.dp)
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.primary),
                        )
                    }
                    Text(
                        formatTotal(ms / 1000),
                        Modifier.padding(start = 8.dp).width(72.dp),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

@Composable
private fun Tile(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
            .padding(14.dp),
    ) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun Panel(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
            .padding(16.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(12.dp))
        content()
    }
}
