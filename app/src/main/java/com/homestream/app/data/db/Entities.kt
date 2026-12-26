package com.homestream.app.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.homestream.app.data.Album
import com.homestream.app.data.Song

/** One row per listen. Everything here stays on the phone; nothing is ever sent to the server. */
@Entity(
    tableName = "play_events",
    indices = [Index("songId"), Index("startedAt"), Index("albumId")],
)
data class PlayEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val songId: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: String?,
    val coverArt: String?,
    val genre: String?,
    val durationMs: Long,
    val startedAt: Long,
    val listenedMs: Long,
    val completed: Boolean,
    val skippedEarly: Boolean,
    val seekCount: Int,
    val hourOfDay: Int,
    val bitRate: Int,
    val codec: String?,
)

@Entity(tableName = "liked_tracks")
data class LikedTrack(
    @PrimaryKey val songId: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: String?,
    val coverArt: String?,
    val genre: String?,
    val durationSec: Int,
    val likedAt: Long,
)

@Entity(
    tableName = "search_history",
    indices = [Index(value = ["query"], unique = true)],
)
data class SearchHistory(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val query: String,
    val lastUsed: Long,
)

/** Query result shapes (not tables). */
data class RecentAlbum(
    val albumId: String,
    val album: String,
    val artist: String,
    val coverArt: String?,
    val lastPlayed: Long,
)

data class HeavyTrack(
    val songId: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: String?,
    val coverArt: String?,
    val genre: String?,
    val durationMs: Long,
    val totalMs: Long,
)

fun LikedTrack.toSong() = Song(
    id = songId, title = title, artist = artist, album = album,
    duration = durationSec, coverArt = coverArt, albumId = albumId, genre = genre,
)

fun HeavyTrack.toSong() = Song(
    id = songId, title = title, artist = artist, album = album,
    duration = (durationMs / 1000).toInt(), coverArt = coverArt, albumId = albumId, genre = genre,
)

fun RecentAlbum.toAlbum() = Album(id = albumId, name = album, artist = artist, coverArt = coverArt)

fun Song.toLiked(now: Long) = LikedTrack(
    songId = id, title = title, artist = artist, album = album, albumId = albumId,
    coverArt = coverArt, genre = genre, durationSec = duration, likedAt = now,
)
