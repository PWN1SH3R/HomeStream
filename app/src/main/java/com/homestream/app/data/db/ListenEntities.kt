package com.homestream.app.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.homestream.app.data.Song

/**
 * Every song the user opened, logged the moment it starts.
 * [viaAutoplay] is true when the track began because the previous one finished.
 */
@Entity(tableName = "song_history", indices = [Index("songId"), Index("openedAt")])
data class SongHistory(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val songId: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: String?,
    val coverArt: String?,
    val genre: String?,
    val durationSec: Int,
    val openedAt: Long,
    val viaAutoplay: Boolean,
)

/**
 * One row per Full Play: at least 90 percent of the track listened to, or it finished naturally.
 * [dayEpoch] is the local calendar day (LocalDate.toEpochDay) used for streak maths.
 */
@Entity(tableName = "listen_events", indices = [Index("songId"), Index("genre"), Index("playedAt")])
data class ListenEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val songId: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: String?,
    val coverArt: String?,
    val genre: String?,
    val durationSec: Int,
    val listenedMs: Long,
    val playedAt: Long,
    val dayEpoch: Long,
)

@Entity(tableName = "custom_playlists")
data class CustomPlaylist(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long,
)

@Entity(
    tableName = "playlist_tracks",
    foreignKeys = [
        ForeignKey(
            entity = CustomPlaylist::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["playlistId", "position"])],
)
data class PlaylistTrack(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val playlistId: Long,
    val position: Int,
    val songId: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: String?,
    val coverArt: String?,
    val genre: String?,
    val durationSec: Int,
    val addedAt: Long,
)

fun ListenEvent.toSong() = Song(
    id = songId, title = title, artist = artist, album = album,
    duration = durationSec, coverArt = coverArt, albumId = albumId, genre = genre,
)

fun PlaylistTrack.toSong() = Song(
    id = songId, title = title, artist = artist, album = album,
    duration = durationSec, coverArt = coverArt, albumId = albumId, genre = genre,
)

fun Song.toPlaylistTrack(playlistId: Long, position: Int, now: Long) = PlaylistTrack(
    playlistId = playlistId, position = position, songId = id, title = title, artist = artist,
    album = album, albumId = albumId, coverArt = coverArt, genre = genre,
    durationSec = duration, addedAt = now,
)

fun SongHistory.toSong() = Song(
    id = songId, title = title, artist = artist, album = album,
    duration = durationSec, coverArt = coverArt, albumId = albumId, genre = genre,
)
