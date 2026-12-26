package com.homestream.app.data.db

import androidx.room.withTransaction
import com.homestream.app.data.Song
import kotlinx.coroutines.flow.Flow

/** Custom playlists, stored only on this phone. */
class PlaylistRepository(private val db: HomeDb) {

    private val dao = db.playlists()

    fun playlists(): Flow<List<CustomPlaylist>> = dao.playlists()

    fun tracks(playlistId: Long): Flow<List<PlaylistTrack>> = dao.tracks(playlistId)

    fun allTracks(): Flow<List<PlaylistTrack>> = dao.allTracks()

    suspend fun create(name: String): Long =
        dao.insertPlaylist(CustomPlaylist(name = name.trim(), createdAt = System.currentTimeMillis()))

    suspend fun exists(name: String): Boolean = dao.countNamed(name) > 0

    /** Creates a playlist holding [songs] in order, all or nothing. */
    suspend fun createWithTracks(name: String, songs: List<Song>) {
        db.withTransaction {
            val now = System.currentTimeMillis()
            val id = dao.insertPlaylist(CustomPlaylist(name = name, createdAt = now))
            songs.forEachIndexed { index, song -> dao.insertTrack(song.toPlaylistTrack(id, index, now)) }
        }
    }

    suspend fun rename(playlistId: Long, name: String) = dao.rename(playlistId, name.trim())

    suspend fun delete(playlistId: Long) = dao.delete(playlistId)

    suspend fun addTrack(playlistId: Long, song: Song) {
        db.withTransaction {
            val next = (dao.maxPosition(playlistId) ?: -1) + 1
            dao.insertTrack(song.toPlaylistTrack(playlistId, next, System.currentTimeMillis()))
        }
    }

    suspend fun removeTrack(playlistId: Long, trackId: Long) {
        db.withTransaction {
            dao.deleteTrack(trackId)
            renumber(playlistId)
        }
    }

    /** Moves the track at [from] to [to] (both zero-based positions). */
    suspend fun move(playlistId: Long, from: Int, to: Int) {
        db.withTransaction {
            val list = dao.tracksOnce(playlistId).toMutableList()
            if (from !in list.indices || to !in list.indices || from == to) return@withTransaction
            list.add(to, list.removeAt(from))
            list.forEachIndexed { index, track ->
                if (track.position != index) dao.setPosition(track.id, index)
            }
        }
    }

    private suspend fun renumber(playlistId: Long) {
        dao.tracksOnce(playlistId).forEachIndexed { index, track ->
            if (track.position != index) dao.setPosition(track.id, index)
        }
    }
}
