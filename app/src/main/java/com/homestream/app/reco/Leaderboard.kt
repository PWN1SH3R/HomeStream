package com.homestream.app.reco

import com.homestream.app.data.db.ListenEvent
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.roundToInt

enum class BoardMode(val label: String, val size: Int) { WEEKLY("Weekly", 20), MONTHLY("Monthly", 50) }

/** A time range [from, until) in epoch milliseconds, with the text shown for it. */
data class BoardWindow(val from: Long, val until: Long, val label: String)

data class SongRank(val latest: ListenEvent, val plays: Int, val activeDays: Int, val percent: Int)

private val dayLabel = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH)
private val monthLabel = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)

private fun LocalDate.startMs(zone: ZoneId) = atStartOfDay(zone).toInstant().toEpochMilli()

fun monthOf(ms: Long, zone: ZoneId): YearMonth = YearMonth.from(Instant.ofEpochMilli(ms).atZone(zone))

/** Weeks run Monday 00:00 to the next Monday 00:00, local time. [back] = 0 is the current week. */
fun weekWindow(now: Long, back: Int, zone: ZoneId): BoardWindow {
    val monday = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        .minusWeeks(back.toLong())
    val label = dayLabel.format(monday) + " \u2013 " + dayLabel.format(monday.plusDays(6))
    return BoardWindow(monday.startMs(zone), monday.plusWeeks(1).startMs(zone), label)
}

fun monthWindow(month: YearMonth, zone: ZoneId): BoardWindow = BoardWindow(
    month.atDay(1).startMs(zone),
    month.plusMonths(1).atDay(1).startMs(zone),
    monthLabel.format(month),
)

fun boardWindow(mode: BoardMode, now: Long, back: Int, zone: ZoneId = ZoneId.systemDefault()): BoardWindow =
    when (mode) {
        BoardMode.WEEKLY -> weekWindow(now, back, zone)
        BoardMode.MONTHLY -> monthWindow(monthOf(now, zone).minusMonths(back.toLong()), zone)
    }

/**
 * Most played songs among [fullPlays] (already limited to one window). Ties on play count go to
 * the song played on more days, then the most recently played. Percentages are relative to #1.
 */
fun rankSongs(fullPlays: List<ListenEvent>, limit: Int): List<SongRank> {
    val rows = fullPlays.groupBy { it.songId }.values
        .map { plays -> Triple(plays.maxBy { it.playedAt }, plays.size, plays.map { it.dayEpoch }.distinct().size) }
        .sortedWith(
            compareByDescending<Triple<ListenEvent, Int, Int>> { it.second }
                .thenByDescending { it.third }
                .thenByDescending { it.first.playedAt }
                .thenBy { it.first.songId },
        )
        .take(limit)
    val max = rows.firstOrNull()?.second ?: return emptyList()
    return rows.map { (latest, plays, days) ->
        SongRank(latest, plays, days, (plays.toFloat() / max.toFloat() * 100f).roundToInt())
    }
}

/** Months before the current one that have Full Plays and no playlist yet, oldest first. */
fun monthsNeedingPlaylist(playedAt: List<Long>, generated: Set<String>, now: Long, zone: ZoneId): List<YearMonth> {
    val current = monthOf(now, zone)
    return playedAt.map { monthOf(it, zone) }.distinct()
        .filter { it < current && it.toString() !in generated }
        .sorted()
}
