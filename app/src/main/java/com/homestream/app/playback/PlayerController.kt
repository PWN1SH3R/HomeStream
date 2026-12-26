package com.homestream.app.playback

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.homestream.app.data.Song
import com.homestream.app.data.SubsonicClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class PlayerUiState(
    val song: Song? = null,
    val title: String = "",
    val artist: String = "",
    val artworkUri: String? = null,
    val isPlaying: Boolean = false,
    val hasMedia: Boolean = false,
    val durationMs: Long = 0,
    val queue: List<Song> = emptyList(),
    val queueIndex: Int = 0,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val error: String? = null,
)

/**
 * How a queue was started, recorded with each play. LIST: a mix or playlist. SINGLE: one song
 * picked on its own. RADIO: a radio station built from a seed.
 */
enum class QueueKind(val origin: String) { LIST(ORIGIN_LIST), SINGLE(ORIGIN_SINGLE), RADIO(ORIGIN_RADIO) }

/**
 * The UI's handle on the background PlaybackService. When the last song in the queue starts, it
 * asks [onQueueLow] for more, so the music doesn't stop (endless radio).
 */
class PlayerController(context: Context) {

    private val appContext = context.applicationContext
    private var controller: MediaController? = null

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    /** Autoplay Next switch. When off, nothing is added to the queue. */
    var autoplayEnabled: Boolean = true

    /** Asked for more songs to follow [lastSongId]. */
    var onQueueLow: ((lastSongId: String) -> List<Song>)? = null

    private var extendedAfter: String? = null

    /** Adds radio songs behind the last one. Safe to call often. */
    fun extendIfNeeded(client: SubsonicClient? = lastClient) {
        val c = controller ?: return
        val active = client ?: return
        if (!autoplayEnabled || c.repeatMode != Player.REPEAT_MODE_OFF) return
        if (c.mediaItemCount == 0 || c.currentMediaItemIndex != c.mediaItemCount - 1) return
        val lastId = c.currentMediaItem?.mediaId ?: return
        if (lastId == extendedAfter) return
        val more = onQueueLow?.invoke(lastId).orEmpty()
        if (more.isEmpty()) return
        extendedAfter = lastId
        c.addMediaItems(more.map { it.toMediaItem(active, ORIGIN_AUTOPLAY) })
    }

    private var lastClient: SubsonicClient? = null

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            refresh(player, events.contains(Player.EVENT_TIMELINE_CHANGED))
            if (events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION)) extendIfNeeded()
        }
    }

    init {
        val token = SessionToken(appContext, ComponentName(appContext, PlaybackService::class.java))
        val future = MediaController.Builder(appContext, token).buildAsync()
        future.addListener(
            {
                try {
                    val connected = future.get()
                    controller = connected
                    connected.addListener(listener)
                    refresh(connected, queueChanged = true)
                } catch (_: Exception) {
                    // Service couldn't start; controls simply stay disabled.
                }
            },
            ContextCompat.getMainExecutor(appContext),
        )
    }

    private fun refresh(player: Player, queueChanged: Boolean) {
        val meta = player.mediaMetadata
        _state.value = PlayerUiState(
            song = player.currentMediaItem?.toSong(),
            title = meta.title?.toString().orEmpty(),
            artist = meta.artist?.toString().orEmpty(),
            artworkUri = meta.artworkUri?.toString(),
            isPlaying = player.isPlaying,
            hasMedia = player.mediaItemCount > 0,
            durationMs = player.duration.coerceAtLeast(0),
            queue = if (queueChanged) {
                List(player.mediaItemCount) { player.getMediaItemAt(it).toSong() }
            } else {
                _state.value.queue
            },
            queueIndex = player.currentMediaItemIndex,
            repeatMode = player.repeatMode,
            error = player.playerError?.let { "Can't play this track. Check the connection, then press play." },
        )
    }

    fun play(songs: List<Song>, startIndex: Int, client: SubsonicClient, kind: QueueKind = QueueKind.LIST) {
        val c = controller ?: return
        if (songs.isEmpty()) return
        lastClient = client
        extendedAfter = null
        c.setMediaItems(songs.map { it.toMediaItem(client, kind.origin) }, startIndex.coerceIn(0, songs.lastIndex), 0L)
        c.prepare()
        c.play()
    }

    /** Queues [song] right after the current one (or starts it if nothing is playing). */
    fun playNext(song: Song, client: SubsonicClient) {
        val c = controller ?: return
        if (c.mediaItemCount == 0 || c.playbackState == Player.STATE_ENDED) {
            play(listOf(song), 0, client, QueueKind.SINGLE)
            return
        }
        lastClient = client
        c.addMediaItem(c.currentMediaItemIndex + 1, song.toMediaItem(client, ORIGIN_LIST))
    }

    /** Puts [song] at the end of the queue (or starts it if nothing is playing). */
    fun addToQueue(song: Song, client: SubsonicClient) {
        val c = controller ?: return
        if (c.mediaItemCount == 0 || c.playbackState == Player.STATE_ENDED) {
            play(listOf(song), 0, client, QueueKind.SINGLE)
            return
        }
        lastClient = client
        // Ahead of any radio songs, so what you add plays before them.
        val radio = (c.currentMediaItemIndex + 1 until c.mediaItemCount)
            .firstOrNull { c.getMediaItemAt(it).origin == ORIGIN_AUTOPLAY }
        c.addMediaItem(radio ?: c.mediaItemCount, song.toMediaItem(client, ORIGIN_LIST))
    }

    fun setSpeed(speed: Float) {
        controller?.setPlaybackSpeed(speed)
    }

    fun toggle() {
        val c = controller ?: return
        if (c.isPlaying) {
            c.pause()
            return
        }
        if (c.playbackState == Player.STATE_ENDED) c.seekTo(0L)
        c.prepare() // recovers after a network error; does nothing otherwise
        c.play()
    }

    fun jumpTo(index: Int) {
        val c = controller ?: return
        if (index !in 0 until c.mediaItemCount) return
        c.seekTo(index, 0L)
        c.prepare()
        c.play()
    }

    fun removeFromQueue(index: Int) {
        val c = controller ?: return
        if (index in 0 until c.mediaItemCount && index != c.currentMediaItemIndex) c.removeMediaItem(index)
    }

    fun moveInQueue(from: Int, to: Int) {
        val c = controller ?: return
        if (from in 0 until c.mediaItemCount && to in 0 until c.mediaItemCount) c.moveMediaItem(from, to)
    }

    /** Shuffles everything after the current song, so the queue on screen is the real play order. */
    fun shuffleUpNext() {
        val c = controller ?: return
        for (i in c.currentMediaItemIndex + 1 until c.mediaItemCount - 1) {
            c.moveMediaItem((i until c.mediaItemCount).random(), i)
        }
    }

    fun cycleRepeat() {
        val c = controller ?: return
        c.repeatMode = when (c.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun pause() {
        controller?.pause()
    }

    fun next() {
        val c = controller ?: return
        if (!c.hasNextMediaItem()) extendIfNeeded()
        if (c.hasNextMediaItem()) {
            c.seekToNextMediaItem()
            c.prepare()
        }
    }

    fun previous() {
        controller?.run {
            seekToPrevious()
            prepare()
        }
    }

    fun seekTo(positionMs: Long) {
        controller?.seekTo(positionMs)
    }

    fun position(): Long = controller?.currentPosition ?: 0L

    fun stop() {
        controller?.run {
            stop()
            clearMediaItems()
        }
    }

    fun release() {
        controller?.release()
        controller = null
    }
}
