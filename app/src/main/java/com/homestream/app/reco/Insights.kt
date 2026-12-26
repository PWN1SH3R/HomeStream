package com.homestream.app.reco

import com.homestream.app.data.db.PlayEvent
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters

private fun at(ms: Long, zone: ZoneId): ZonedDateTime = Instant.ofEpochMilli(ms).atZone(zone)

private fun startOfDay(date: LocalDate, zone: ZoneId): Long = date.atStartOfDay(zone).toInstant().toEpochMilli()

/** Listening time by weekday (0 is Monday) and hour of the day. */
fun heatmap(plays: List<PlayEvent>, zone: ZoneId = ZoneId.systemDefault()): Array<LongArray> {
    val grid = Array(7) { LongArray(24) }
    plays.forEach {
        val t = at(it.startedAt, zone)
        grid[t.dayOfWeek.value - 1][t.hour] += it.listenedMs
    }
    return grid
}

data class ArtistTime(val artist: String, val listenedMs: Long, val plays: Int)

fun topArtists(plays: List<PlayEvent>, limit: Int = 5): List<ArtistTime> = plays
    .filter { it.artist.isNotBlank() }
    .groupBy { it.artist }
    .map { (artist, v) -> ArtistTime(artist, v.sumOf { it.listenedMs }, v.count { !it.skippedEarly }) }
    .sortedByDescending { it.listenedMs }
    .take(limit)

/** This week so far against the same stretch of last week (weeks start on Monday). */
data class WeekCompare(val thisWeekMs: Long, val lastWeekSoFarMs: Long, val lastWeekTotalMs: Long)

fun weekCompare(plays: List<PlayEvent>, now: Long, zone: ZoneId = ZoneId.systemDefault()): WeekCompare {
    val today = at(now, zone)
    val monday = today.toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val start = startOfDay(monday, zone)
    val lastStart = startOfDay(monday.minusWeeks(1), zone)
    // Same weekday and clock time a week ago, so clock changes don't skew it.
    val lastSoFar = today.minusWeeks(1).toInstant().toEpochMilli()
    fun total(from: Long, until: Long) = plays.filter { it.startedAt in from until until }.sumOf { it.listenedMs }
    return WeekCompare(total(start, now + 1), total(lastStart, lastSoFar + 1), total(lastStart, start))
}

/** A look back at one month or one year. */
data class Recap(
    val label: String,
    val listenedMs: Long,
    val plays: Int,
    val topSongs: List<String>,
    val topArtists: List<String>,
    val topGenre: String?,
    val busiestDay: LocalDate?,
    /** Songs heard for the first time in this period. */
    val newSongs: Int,
)

/** [month] null means the whole of [year]. Returns null when nothing was played then. */
fun recap(plays: List<PlayEvent>, year: Int, month: Int?, zone: ZoneId = ZoneId.systemDefault()): Recap? {
    val first = LocalDate.of(year, month ?: 1, 1)
    val end = if (month == null) first.plusYears(1) else first.plusMonths(1)
    val from = startOfDay(first, zone)
    val until = startOfDay(end, zone)
    val inPeriod = plays.filter { it.startedAt in from until until }
    if (inPeriod.isEmpty()) return null

    val heard = inPeriod.filter { !it.skippedEarly }
    val before = plays.filter { it.startedAt < from && !it.skippedEarly }.mapTo(HashSet()) { it.songId }
    val label = if (month == null) {
        year.toString()
    } else {
        YearMonth.of(year, month).month.name.lowercase().replaceFirstChar { it.uppercase() } + " " + year
    }
    return Recap(
        label = label,
        listenedMs = inPeriod.sumOf { it.listenedMs },
        plays = heard.size,
        topSongs = heard.groupBy { it.songId }.values
            .sortedWith(compareByDescending<List<PlayEvent>> { it.size }.thenByDescending { g -> g.sumOf { it.listenedMs } })
            .take(5).map { g -> g.maxBy { it.startedAt }.let { "${it.title} - ${it.artist}" } },
        topArtists = topArtists(inPeriod).map { it.artist },
        topGenre = heard.mapNotNull { it.genre }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key,
        busiestDay = inPeriod.groupBy { at(it.startedAt, zone).toLocalDate() }
            .maxByOrNull { (_, v) -> v.sumOf { it.listenedMs } }?.key,
        newSongs = heard.map { it.songId }.toSet().count { it !in before },
    )
}
