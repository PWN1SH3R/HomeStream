package com.homestream.app.reco

import com.homestream.app.data.db.PlayEvent
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class TopSong(val latest: PlayEvent, val plays: Int, val listenedMs: Long)

data class ListeningStats(
    val listenedMs: Long,
    val plays: Int,
    val differentSongs: Int,
    val differentArtists: Int,
    /** Percentage of plays skipped within the first 30 seconds. */
    val skipPercent: Int,
    val currentStreak: Int,
    val longestStreak: Int,
    /** Listening time for each of the last 14 days, oldest first; the last entry is today. */
    val lastDays: List<Long>,
    /** Listening time for morning, afternoon, evening, night. */
    val byTimeOfDay: List<Long>,
    val topSongs: List<TopSong>,
)

val TIME_BUCKETS = listOf("morning", "afternoon", "evening", "night")

/**
 * Totals cover the last [days] calendar days including today (null means all time). Streaks and
 * the 14-day chart always use the whole history.
 */
fun listeningStats(events: List<PlayEvent>, now: Long, days: Int?, zone: ZoneId = ZoneId.systemDefault()): ListeningStats {
    fun day(ms: Long) = LocalDate.ofInstant(Instant.ofEpochMilli(ms), zone).toEpochDay()
    val today = day(now)
    val period = if (days == null) events else events.filter { day(it.startedAt) > today - days }

    val timeByDay = events.groupBy { day(it.startedAt) }.mapValues { (_, v) -> v.sumOf { it.listenedMs } }
    var longest = 0
    var run = 0
    var previous: Long? = null
    for (d in timeByDay.keys.sorted()) {
        run = if (previous != null && d == previous + 1) run + 1 else 1
        longest = maxOf(longest, run)
        previous = d
    }
    var cursor = if (today in timeByDay) today else today - 1
    var current = 0
    while (cursor in timeByDay) {
        current++
        cursor--
    }

    return ListeningStats(
        listenedMs = period.sumOf { it.listenedMs },
        plays = period.size,
        differentSongs = period.distinctBy { it.songId }.size,
        differentArtists = period.map { it.artist }.filter { it.isNotBlank() }.distinct().size,
        skipPercent = if (period.isEmpty()) 0 else period.count { it.skippedEarly } * 100 / period.size,
        currentStreak = current,
        longestStreak = longest,
        lastDays = (13 downTo 0).map { timeByDay[today - it] ?: 0L },
        byTimeOfDay = TIME_BUCKETS.map { bucket ->
            period.filter { timeBucketFor(it.hourOfDay) == bucket }.sumOf { it.listenedMs }
        },
        topSongs = period.groupBy { it.songId }
            .map { (_, v) -> TopSong(v.maxBy { it.startedAt }, v.count { !it.skippedEarly }, v.sumOf { it.listenedMs }) }
            .filter { it.plays > 0 }
            .sortedWith(compareByDescending<TopSong> { it.plays }.thenByDescending { it.listenedMs })
            .take(10),
    )
}
