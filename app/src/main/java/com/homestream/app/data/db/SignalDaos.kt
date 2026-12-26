package com.homestream.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

data class SongMetricAgg(val songId: String, val plays: Int, val bounces: Int, val avgCompletion: Double)

data class OriginCount(val origin: String, val n: Int)

@Dao
interface ImpressionDao {
    @Insert
    suspend fun insertAll(items: List<Impression>)

    @Query("SELECT COUNT(*) FROM impressions")
    fun count(): Flow<Int>

    @Query("DELETE FROM impressions WHERE timestamp < :before")
    suspend fun pruneBefore(before: Long)
}

@Dao
interface MetricDao {
    @Insert
    suspend fun insert(metric: PlaybackMetric)

    @Query(
        "SELECT songId, COUNT(*) AS plays, SUM(isBounce) AS bounces, " +
            "AVG(completionRatio) AS avgCompletion FROM playback_metrics GROUP BY songId",
    )
    fun perSong(): Flow<List<SongMetricAgg>>

    @Query("SELECT origin, COUNT(*) AS n FROM playback_metrics GROUP BY origin")
    fun origins(): Flow<List<OriginCount>>

    @Query("SELECT COUNT(*) FROM playback_metrics WHERE isBounce = 1")
    fun bounceCount(): Flow<Int>
}

@Dao
interface FeedbackDao {
    @Insert
    suspend fun insert(event: FeedbackEvent)

    @Query("SELECT DISTINCT songId FROM feedback_events WHERE type = 'hide' AND songId IS NOT NULL")
    fun hiddenIds(): Flow<List<String>>

    @Query("SELECT DISTINCT artist FROM feedback_events WHERE type = 'block_artist' AND artist IS NOT NULL")
    fun blockedArtists(): Flow<List<String>>

    @Query("DELETE FROM feedback_events WHERE type IN ('hide', 'block_artist')")
    suspend fun clearHiddenAndBlocked()
}

@Dao
interface PinDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: PinnedItem)

    @Query("DELETE FROM pinned_items WHERE itemKey = :key")
    suspend fun delete(key: String)

    @Query("SELECT * FROM pinned_items ORDER BY pinnedAt DESC")
    fun all(): Flow<List<PinnedItem>>
}
