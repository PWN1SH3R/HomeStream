package com.homestream.app.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * v1 -> v2: adds song_history, listen_events, custom_playlists and playlist_tracks.
 * Existing tables (play_events, liked_tracks, search_history) and their data are untouched.
 * The SQL must match what Room generates for the entities in ListenEntities.kt exactly.
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `song_history` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`songId` TEXT NOT NULL, " +
                "`title` TEXT NOT NULL, " +
                "`artist` TEXT NOT NULL, " +
                "`album` TEXT NOT NULL, " +
                "`albumId` TEXT, " +
                "`coverArt` TEXT, " +
                "`genre` TEXT, " +
                "`durationSec` INTEGER NOT NULL, " +
                "`openedAt` INTEGER NOT NULL, " +
                "`viaAutoplay` INTEGER NOT NULL)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_song_history_songId` ON `song_history` (`songId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_song_history_openedAt` ON `song_history` (`openedAt`)")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `listen_events` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`songId` TEXT NOT NULL, " +
                "`title` TEXT NOT NULL, " +
                "`artist` TEXT NOT NULL, " +
                "`album` TEXT NOT NULL, " +
                "`albumId` TEXT, " +
                "`coverArt` TEXT, " +
                "`genre` TEXT, " +
                "`durationSec` INTEGER NOT NULL, " +
                "`listenedMs` INTEGER NOT NULL, " +
                "`playedAt` INTEGER NOT NULL, " +
                "`dayEpoch` INTEGER NOT NULL)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_listen_events_songId` ON `listen_events` (`songId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_listen_events_genre` ON `listen_events` (`genre`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_listen_events_playedAt` ON `listen_events` (`playedAt`)")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `custom_playlists` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`name` TEXT NOT NULL, " +
                "`createdAt` INTEGER NOT NULL)",
        )

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `playlist_tracks` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`playlistId` INTEGER NOT NULL, " +
                "`position` INTEGER NOT NULL, " +
                "`songId` TEXT NOT NULL, " +
                "`title` TEXT NOT NULL, " +
                "`artist` TEXT NOT NULL, " +
                "`album` TEXT NOT NULL, " +
                "`albumId` TEXT, " +
                "`coverArt` TEXT, " +
                "`genre` TEXT, " +
                "`durationSec` INTEGER NOT NULL, " +
                "`addedAt` INTEGER NOT NULL, " +
                "FOREIGN KEY(`playlistId`) REFERENCES `custom_playlists`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_playlist_tracks_playlistId_position` " +
                "ON `playlist_tracks` (`playlistId`, `position`)",
        )
    }
}

/**
 * v2 -> v3: adds impressions, playback_metrics, feedback_events and pinned_items.
 * Nothing existing is touched. The SQL must match the entities in SignalEntities.kt exactly.
 */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `impressions` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`itemId` TEXT NOT NULL, " +
                "`surface` TEXT NOT NULL, " +
                "`shelfName` TEXT NOT NULL, " +
                "`position` INTEGER NOT NULL, " +
                "`timestamp` INTEGER NOT NULL)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_impressions_timestamp` ON `impressions` (`timestamp`)")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `playback_metrics` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`songId` TEXT NOT NULL, " +
                "`dwellMs` INTEGER NOT NULL, " +
                "`durationMs` INTEGER NOT NULL, " +
                "`completionRatio` REAL NOT NULL, " +
                "`pauseCount` INTEGER NOT NULL, " +
                "`seekCount` INTEGER NOT NULL, " +
                "`isBounce` INTEGER NOT NULL, " +
                "`fullPlay` INTEGER NOT NULL, " +
                "`origin` TEXT NOT NULL, " +
                "`timeBucket` TEXT NOT NULL, " +
                "`dayOfWeek` INTEGER NOT NULL, " +
                "`sessionSongIds` TEXT NOT NULL, " +
                "`timestamp` INTEGER NOT NULL)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_playback_metrics_timestamp` ON `playback_metrics` (`timestamp`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_playback_metrics_songId` ON `playback_metrics` (`songId`)")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `feedback_events` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`type` TEXT NOT NULL, " +
                "`songId` TEXT, " +
                "`artist` TEXT, " +
                "`genre` TEXT, " +
                "`timestamp` INTEGER NOT NULL)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_feedback_events_type` ON `feedback_events` (`type`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_feedback_events_timestamp` ON `feedback_events` (`timestamp`)")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `pinned_items` (" +
                "`itemKey` TEXT NOT NULL, " +
                "`kind` TEXT NOT NULL, " +
                "`title` TEXT NOT NULL, " +
                "`subtitle` TEXT NOT NULL, " +
                "`coverArt` TEXT, " +
                "`genre` TEXT, " +
                "`songId` TEXT, " +
                "`durationSec` INTEGER NOT NULL, " +
                "`pinnedAt` INTEGER NOT NULL, " +
                "PRIMARY KEY(`itemKey`))",
        )
    }
}
