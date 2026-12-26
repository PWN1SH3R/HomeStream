package com.homestream.app.data

import com.homestream.app.data.db.HomeDb
import com.homestream.app.data.db.ListenEvent
import com.homestream.app.data.db.PlaylistRepository
import com.homestream.app.data.db.toSong
import com.homestream.app.prefs.UserPreferencesStore
import com.homestream.app.reco.BoardMode
import com.homestream.app.reco.monthOf
import com.homestream.app.reco.monthWindow
import com.homestream.app.reco.monthsNeedingPlaylist
import com.homestream.app.reco.rankSongs
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Turns each finished month's Full Plays into a permanent "Top 50" playlist, once. It only reads
 * the listening history; nothing is ever removed from it.
 */
class MonthlyPlaylistGenerator(
    private val db: HomeDb,
    private val playlists: PlaylistRepository,
    private val prefs: UserPreferencesStore,
) {
    private val lock = Mutex()

    /** Creates any missing playlists for past months, including ones the app slept through. */
    suspend fun run(now: Long = System.currentTimeMillis()) = lock.withLock {
        val zone = ZoneId.systemDefault()
        val events = db.listens().allOnce()
        val due = monthsNeedingPlaylist(events.map { it.playedAt }, prefs.generatedMonths(), now, zone)
        for (month in due) {
            val name = nameFor(month, zone)
            if (!playlists.exists(name)) playlists.createWithTracks(name, topSongs(events, month, zone))
            prefs.markMonthGenerated(month.toString())
        }
    }

    /**
     * The manual button. An unfinished month is saved as "(so far)" and is not marked as done,
     * so the final playlist is still made when the month ends. Returns a message for the screen.
     */
    suspend fun save(month: YearMonth, now: Long = System.currentTimeMillis()): String = lock.withLock {
        val zone = ZoneId.systemDefault()
        val finished = month < monthOf(now, zone)
        val name = nameFor(month, zone) + if (finished) "" else " (so far)"
        val songs = topSongs(db.listens().allOnce(), month, zone)
        when {
            songs.isEmpty() -> "No full plays in that month yet."
            playlists.exists(name) -> "\"$name\" is already in Playlists. Delete it there to save a fresh one."
            else -> {
                playlists.createWithTracks(name, songs)
                if (finished) prefs.markMonthGenerated(month.toString())
                "Saved \"$name\" to Playlists."
            }
        }
    }

    private fun nameFor(month: YearMonth, zone: ZoneId) = "Top 50 \u00b7 " + monthWindow(month, zone).label

    private fun topSongs(events: List<ListenEvent>, month: YearMonth, zone: ZoneId): List<Song> {
        val window = monthWindow(month, zone)
        val inMonth = events.filter { it.playedAt >= window.from && it.playedAt < window.until }
        return rankSongs(inMonth, BoardMode.MONTHLY.size).map { it.latest.toSong() }
    }
}
