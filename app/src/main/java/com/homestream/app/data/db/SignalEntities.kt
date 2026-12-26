package com.homestream.app.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.homestream.app.data.Song

/**
 * What was shown, so "shown but not tapped" can be told apart from "never seen".
 * [itemId] is a song id, or "artist:<name>" for an artist tile. [surface] is "home" or "discover".
 */
@Entity(tableName = "impressions", indices = [Index("timestamp")])
data class Impression(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val itemId: String,
    val surface: String,
    val shelfName: String,
    val position: Int,
    val timestamp: Long,
)

/**
 * One row per track play (any length of 1 second or more). [origin] is "list", "radio",
 * "single" or "autoplay". [sessionSongIds] holds the previous ~10 song ids of this listening
 * session, comma separated, newest last.
 */
@Entity(tableName = "playback_metrics", indices = [Index("timestamp"), Index("songId")])
data class PlaybackMetric(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val songId: String,
    val dwellMs: Long,
    val durationMs: Long,
    val completionRatio: Double,
    val pauseCount: Int,
    val seekCount: Int,
    val isBounce: Boolean,
    val fullPlay: Boolean,
    val origin: String,
    val timeBucket: String,
    val dayOfWeek: Int,
    val sessionSongIds: String,
    val timestamp: Long,
)

/** type is one of: like, unlike, hide, block_artist, add_to_playlist, pin, unpin. */
@Entity(tableName = "feedback_events", indices = [Index("type"), Index("timestamp")])
data class FeedbackEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    val songId: String?,
    val artist: String?,
    val genre: String?,
    val timestamp: Long,
)

/** Something pinned to Speed Dial: a song or an artist. [itemKey] is "song:<id>" or "artist:<name>". */
@Entity(tableName = "pinned_items")
data class PinnedItem(
    @PrimaryKey val itemKey: String,
    val kind: String,
    val title: String,
    val subtitle: String,
    val coverArt: String?,
    val genre: String?,
    val songId: String?,
    val durationSec: Int,
    val pinnedAt: Long,
)

fun songKey(id: String) = "song:$id"
fun artistKey(name: String) = "artist:$name"

fun Song.toPinned(now: Long) = PinnedItem(
    itemKey = songKey(id), kind = "song", title = title, subtitle = artist,
    coverArt = coverArt, genre = genre, songId = id, durationSec = duration, pinnedAt = now,
)

fun pinnedArtist(name: String, coverArt: String?, genre: String?, now: Long) = PinnedItem(
    itemKey = artistKey(name), kind = "artist", title = name, subtitle = "",
    coverArt = coverArt, genre = genre, songId = null, durationSec = 0, pinnedAt = now,
)

fun PinnedItem.toSong(): Song? = songId?.let {
    Song(id = it, title = title, artist = subtitle, duration = durationSec, coverArt = coverArt, genre = genre)
}
