package com.homestream.app.playback

import android.content.Intent
import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.homestream.app.data.db.HomeDb
import com.homestream.app.prefs.UserPreferences
import com.homestream.app.prefs.UserPreferencesStore
import com.homestream.app.widget.PlayerWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Owns the player so music keeps going when the app is closed or the screen is off.
 * Media3 builds the notification and lock-screen controls from the MediaSession automatically.
 *
 * It also does everything that must keep working with the app closed: the listening log, the
 * sleep timer, fades, volume levelling, the equalizer and the home screen widget.
 */
class PlaybackService : MediaSessionService() {

    private var session: MediaSession? = null
    private var tracker: PlayTracker? = null
    private val eqProcessor = EqProcessor()
    private var settings = UserPreferences()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var timerJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this, object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink =
                DefaultAudioSink.Builder(context).setAudioProcessors(arrayOf(eqProcessor)).build()
        })
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true) // pause when headphones are unplugged
            .setWakeMode(C.WAKE_MODE_NETWORK) // keep Wi-Fi awake while streaming
            .build()

        tracker = PlayTracker(HomeDb.get(this), player).also { player.addListener(it) }
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                applyVolume(player)
                // Autoplay Next is off: let the track that just ended finish, but don't start the next.
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO && !settings.autoplayNext) player.pause()
            }

            override fun onEvents(player: Player, events: Player.Events) {
                if (events.containsAny(
                        Player.EVENT_MEDIA_ITEM_TRANSITION,
                        Player.EVENT_MEDIA_METADATA_CHANGED,
                        Player.EVENT_IS_PLAYING_CHANGED,
                    )
                ) {
                    updateWidget(player)
                }
            }
        })
        Spectrum.speed = 1f
        player.addListener(object : androidx.media3.common.Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) = Spectrum.setPlaying(isPlaying)
            override fun onPlaybackParametersChanged(playbackParameters: androidx.media3.common.PlaybackParameters) {
                Spectrum.speed = playbackParameters.speed
            }
        })
        session = MediaSession.Builder(this, player).build()
        running = this

        watchSettings(player)
        watchSleepTimer()
        keepVolume(player)
    }

    private fun watchSettings(player: Player) {
        val store = UserPreferencesStore(applicationContext)
        scope.launch {
            store.preferences.collect {
                settings = it
                applyEqualizer()
                applyVolume(player)
            }
        }
    }

    private fun applyVolume(player: Player) {
        val level = if (settings.levelVolume) AudioMath.levelVolume(player.currentMediaItem?.gainDb) else 1f
        val fade = AudioMath.fadeVolume(player.currentPosition, player.duration, settings.fadeSeconds * 1000L)
        player.volume = level * fade
    }

    /** Fades need the volume moved while a song plays. */
    private fun keepVolume(player: Player) {
        scope.launch {
            while (true) {
                val fading = player.isPlaying && settings.fadeSeconds > 0
                if (fading) applyVolume(player)
                delay(if (fading) 100L else 500L)
            }
        }
    }

    private fun applyEqualizer() {
        eqProcessor.setup = Eq.setup(settings.eqEnabled, settings.eqLevels)
    }

    private fun updateWidget(player: Player) {
        val meta = player.mediaMetadata
        PlayerWidget.update(
            this,
            title = meta.title?.toString(),
            artist = meta.artist?.toString(),
            playing = player.isPlaying,
        )
    }

    /** A tap on one of the widget's buttons. */
    fun onWidgetAction(action: String) {
        val player = session?.player ?: return
        when (action) {
            PlayerWidget.ACTION_PREVIOUS -> player.seekToPrevious()
            PlayerWidget.ACTION_NEXT -> player.seekToNextMediaItem()
            PlayerWidget.ACTION_TOGGLE -> if (player.isPlaying) {
                player.pause()
            } else {
                if (player.playbackState == Player.STATE_ENDED) player.seekTo(0L)
                player.prepare()
                player.play()
            }
        }
    }

    private fun watchSleepTimer() {
        val store = UserPreferencesStore(applicationContext)
        scope.launch {
            store.preferences
                .map { it.sleepTimerEndsAt }
                .distinctUntilChanged()
                .collect { endsAt ->
                    timerJob?.cancel()
                    if (endsAt > 0L) {
                        timerJob = launch {
                            val wait = endsAt - System.currentTimeMillis()
                            // A timer that expired while the service wasn't running is just cleared,
                            // so it can't pause music the user started later.
                            if (wait > 0L) {
                                delay(wait)
                                session?.player?.pause()
                            }
                            store.cancelSleepTimer()
                        }
                    }
                }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        running = null
        scope.cancel()
        tracker?.flush()
        tracker = null
        session?.run {
            player.release()
            release()
        }
        session = null
        PlayerWidget.update(this, title = null, artist = null, playing = false)
        super.onDestroy()
    }

    companion object {
        /** The live service, if there is one. The widget talks to it directly (same process). */
        @Volatile
        var running: PlaybackService? = null
            private set
    }
}
