package com.homestream.app.data.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface PlayEventDao {
    @Query("SELECT * FROM play_events ORDER BY startedAt DESC")
    fun all(): Flow<List<PlayEvent>>

    @Insert
    suspend fun insert(event: PlayEvent)

    @Query(
        "SELECT albumId, album, artist, coverArt, MAX(startedAt) AS lastPlayed " +
            "FROM play_events WHERE albumId IS NOT NULL " +
            "GROUP BY albumId ORDER BY lastPlayed DESC LIMIT :limit",
    )
    fun recentAlbums(limit: Int): Flow<List<RecentAlbum>>

    @Query(
        "SELECT songId, title, artist, album, albumId, coverArt, genre, " +
            "MAX(durationMs) AS durationMs, SUM(listenedMs) AS totalMs " +
            "FROM play_events GROUP BY songId ORDER BY totalMs DESC LIMIT :limit",
    )
    fun heavyTracks(limit: Int): Flow<List<HeavyTrack>>

    @Query("SELECT COUNT(*) FROM play_events")
    fun count(): Flow<Int>
}

@Dao
interface LikedDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(track: LikedTrack)

    @Query("DELETE FROM liked_tracks WHERE songId = :id")
    suspend fun delete(id: String)

    @Query("SELECT EXISTS(SELECT 1 FROM liked_tracks WHERE songId = :id)")
    suspend fun isLiked(id: String): Boolean

    @Query("SELECT * FROM liked_tracks ORDER BY likedAt DESC")
    fun all(): Flow<List<LikedTrack>>
}

@Dao
interface SearchDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: SearchHistory)

    @Query("SELECT * FROM search_history ORDER BY lastUsed DESC LIMIT :limit")
    fun recent(limit: Int): Flow<List<SearchHistory>>

    @Query("DELETE FROM search_history")
    suspend fun clear()
}

@Database(
    entities = [
        PlayEvent::class,
        LikedTrack::class,
        SearchHistory::class,
        SongHistory::class,
        ListenEvent::class,
        CustomPlaylist::class,
        PlaylistTrack::class,
        Impression::class,
        PlaybackMetric::class,
        FeedbackEvent::class,
        PinnedItem::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class HomeDb : RoomDatabase() {
    abstract fun playEvents(): PlayEventDao
    abstract fun liked(): LikedDao
    abstract fun searches(): SearchDao
    abstract fun history(): HistoryDao
    abstract fun listens(): ListenDao
    abstract fun playlists(): PlaylistDao
    abstract fun impressions(): ImpressionDao
    abstract fun metrics(): MetricDao
    abstract fun feedback(): FeedbackDao
    abstract fun pins(): PinDao

    companion object {
        @Volatile
        private var instance: HomeDb? = null

        fun get(context: Context): HomeDb = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                HomeDb::class.java,
                "homestream.db",
            ).addMigrations(MIGRATION_1_2, MIGRATION_2_3).build().also { instance = it }
        }
    }
}
