package com.homestream.app.playback

import android.os.SystemClock
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.homestream.app.data.Song
import com.homestream.app.data.db.HomeDb
import com.homestream.app.data.db.ListenEvent
import com.homestream.app.data.db.PlayEvent
import com.homestream.app.data.db.PlaybackMetric
import com.homestream.app.data.db.SongHistory
import com.homestream.app.reco.timeBucketFor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Calendar

private const val SESSION_GAP_MS = 30L * 60 * 1000

/**
 * The local listening log. It lives in the playback service, so plays are still counted after the
 * app has been swiped away. Every track start is written to History at once, and when the track
 * ends or is replaced it is classified as a Full Play (90 percent or finished) or not.
 * Nothing is reported to the server.
 */
class PlayTracker(private val db: HomeDb, private val player: Player) : Player.Listener {

    /** Never cancelled: the last play must still be written while the service shuts down. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private class Tracking(
        val song: Song,
        val startedAt: Long,
        val hour: Int,
        val origin: String,
        val sessionBefore: String,
    ) {
        var listenedMs = 0L
        var playingSince: Long? = null
        var seeks = 0
        var pauses = 0
    }

    /** The last ~10 songs opened in this listening session (a gap of 30+ minutes starts a new one). */
    private val session = ArrayDeque<String>()
    private var lastOpenAt = 0L

    private var tracking: Tracking? = null

    private fun now() = SystemClock.elapsedRealtime()

    private fun resumeClock() {
        tracking?.let { if (it.playingSince == null) it.playingSince = now() }
    }

    private fun pauseClock() {
        tracking?.let { t ->
            t.playingSince?.let { t.listenedMs += now() - it }
            t.playingSince = null
        }
    }

    /**
     * Starts tracking [item]. When [logOpen] is true the song is written to History immediately
     * (an "open"), whether or not it is ever listened to in full.
     */
    private fun begin(
        item: MediaItem?,
        playing: Boolean,
        logOpen: Boolean,
        viaAutoplay: Boolean,
        origin: String = "single",
    ) {
        val startedAt = System.currentTimeMillis()
        if (logOpen && startedAt - lastOpenAt > SESSION_GAP_MS) session.clear()
        val before = session.joinToString(",")
        tracking = item?.let {
            Tracking(
                it.toSong(), startedAt, Calendar.getInstance().get(Calendar.HOUR_OF_DAY), origin, before,
            )
        }
        if (logOpen && item != null) {
            session.addLast(item.mediaId)
            while (session.size > 10) session.removeFirst()
            lastOpenAt = startedAt
        }
        if (playing) resumeClock()

        val opened = tracking ?: return
        if (!logOpen) return
        val s = opened.song
        val entry = SongHistory(
            songId = s.id,
            title = s.title,
            artist = s.artist,
            album = s.album,
            albumId = s.albumId,
            coverArt = s.coverArt,
            genre = s.genre,
            durationSec = s.duration,
            openedAt = opened.startedAt,
            viaAutoplay = viaAutoplay,
        )
        scope.launch { db.history().insert(entry) }
    }

    private fun finish(endedNaturally: Boolean) {
        val t = tracking ?: return
        pauseClock()
        tracking = null
        if (t.listenedMs < 1_000L) return
        val durationMs = t.song.duration * 1000L
        val completed = FullPlayDetector.isFullPlay(t.listenedMs, durationMs, endedNaturally)
        val skippedEarly = !completed && t.listenedMs < 30_000L
        val countable = t.listenedMs >= 2_000L // ignore accidental taps for plays and Full Plays

        val ratio = if (durationMs > 0) (t.listenedMs.toDouble() / durationMs).coerceIn(0.0, 1.0) else 0.0
        val metric = PlaybackMetric(
            songId = t.song.id,
            dwellMs = t.listenedMs,
            durationMs = durationMs,
            completionRatio = if (completed) 1.0 else ratio,
            pauseCount = t.pauses,
            seekCount = t.seeks,
            isBounce = t.listenedMs < 3_000L || skippedEarly,
            fullPlay = completed && countable,
            origin = t.origin,
            timeBucket = timeBucketFor(t.hour),
            dayOfWeek = Calendar.getInstance().apply { timeInMillis = t.startedAt }.get(Calendar.DAY_OF_WEEK),
            sessionSongIds = t.sessionBefore,
            timestamp = System.currentTimeMillis(),
        )
        val event = PlayEvent(
            songId = t.song.id,
            title = t.song.title,
            artist = t.song.artist,
            album = t.song.album,
            albumId = t.song.albumId,
            coverArt = t.song.coverArt,
            genre = t.song.genre,
            durationMs = durationMs,
            startedAt = t.startedAt,
            listenedMs = t.listenedMs,
            completed = completed,
            skippedEarly = skippedEarly,
            seekCount = t.seeks,
            hourOfDay = t.hour,
            bitRate = t.song.bitRate,
            codec = t.song.suffix,
        )
        val fullPlay = if (completed && countable) {
            ListenEvent(
                songId = t.song.id,
                title = t.song.title,
                artist = t.song.artist,
                album = t.song.album,
                albumId = t.song.albumId,
                coverArt = t.song.coverArt,
                genre = t.song.genre,
                durationSec = t.song.duration,
                listenedMs = t.listenedMs,
                playedAt = System.currentTimeMillis(),
                dayEpoch = LocalDate.now().toEpochDay(),
            )
        } else {
            null
        }
        scope.launch {
            db.metrics().insert(metric)
            if (countable) {
                db.playEvents().insert(event)
                fullPlay?.let { db.listens().insert(it) }
            }
        }
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        val auto = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO
        val repeated = reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT
        finish(auto || repeated)
        val origin = mediaItem?.origin ?: ORIGIN_SINGLE
        val viaAutoplay = auto || repeated || origin == ORIGIN_AUTOPLAY
        begin(mediaItem, player.isPlaying, logOpen = true, viaAutoplay = viaAutoplay, origin = origin)
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        if (isPlaying) resumeClock() else pauseClock()
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST) {
            tracking?.let { it.pauses++ }
        }
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        when (playbackState) {
            Player.STATE_ENDED -> finish(true)
            // The same song started again after the queue had ended.
            Player.STATE_BUFFERING, Player.STATE_READY ->
                if (tracking == null) {
                    player.currentMediaItem?.let { begin(it, player.isPlaying, logOpen = true, viaAutoplay = false) }
                }
            else -> Unit
        }
    }

    override fun onPositionDiscontinuity(
        oldPosition: Player.PositionInfo,
        newPosition: Player.PositionInfo,
        reason: Int,
    ) {
        if (reason == Player.DISCONTINUITY_REASON_SEEK) tracking?.let { it.seeks++ }
    }

    /** Writes whatever was playing; called as the service closes. */
    fun flush() = finish(false)
}
