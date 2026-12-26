package com.homestream.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface HistoryDao {
    @Insert
    suspend fun insert(entry: SongHistory)

    @Query("SELECT * FROM song_history ORDER BY openedAt DESC LIMIT :limit")
    fun recent(limit: Int): Flow<List<SongHistory>>

    @Query("SELECT COUNT(*) FROM song_history")
    fun count(): Flow<Int>

    @Query("DELETE FROM song_history")
    suspend fun clear()
}

@Dao
interface ListenDao {
    @Insert
    suspend fun insert(event: ListenEvent)

    @Query("SELECT * FROM listen_events ORDER BY playedAt DESC")
    fun allFlow(): Flow<List<ListenEvent>>

    @Query("SELECT * FROM listen_events WHERE playedAt >= :since ORDER BY playedAt DESC")
    suspend fun since(since: Long): List<ListenEvent>

    /** Full Plays with from <= playedAt < until; updates as soon as a new one is recorded. */
    @Query("SELECT * FROM listen_events WHERE playedAt >= :from AND playedAt < :until")
    fun between(from: Long, until: Long): Flow<List<ListenEvent>>

    @Query("SELECT * FROM listen_events")
    suspend fun allOnce(): List<ListenEvent>

    @Query("SELECT COUNT(*) FROM listen_events")
    fun count(): Flow<Int>
}

@Dao
interface PlaylistDao {
    @Insert
    suspend fun insertPlaylist(playlist: CustomPlaylist): Long

    @Query("UPDATE custom_playlists SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)

    @Query("DELETE FROM custom_playlists WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT COUNT(*) FROM custom_playlists WHERE name = :name")
    suspend fun countNamed(name: String): Int

    @Query("SELECT * FROM custom_playlists ORDER BY createdAt DESC")
    fun playlists(): Flow<List<CustomPlaylist>>

    @Insert
    suspend fun insertTrack(track: PlaylistTrack)

    @Query("SELECT * FROM playlist_tracks WHERE playlistId = :playlistId ORDER BY position")
    fun tracks(playlistId: Long): Flow<List<PlaylistTrack>>

    @Query("SELECT * FROM playlist_tracks WHERE playlistId = :playlistId ORDER BY position")
    suspend fun tracksOnce(playlistId: Long): List<PlaylistTrack>

    @Query("SELECT * FROM playlist_tracks ORDER BY playlistId, position")
    fun allTracks(): Flow<List<PlaylistTrack>>

    @Query("SELECT MAX(position) FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun maxPosition(playlistId: Long): Int?

    @Query("DELETE FROM playlist_tracks WHERE id = :trackId")
    suspend fun deleteTrack(trackId: Long)

    @Query("UPDATE playlist_tracks SET position = :position WHERE id = :trackId")
    suspend fun setPosition(trackId: Long, position: Int)
}
