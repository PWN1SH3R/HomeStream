package com.homestream.app.playback

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.homestream.app.data.ReplayGain
import com.homestream.app.data.Song
import com.homestream.app.data.SubsonicClient

private const val KEY_ALBUM = "albumName"
private const val KEY_COVER = "cover"
private const val KEY_ALBUM_ID = "albumId"
private const val KEY_GENRE = "genre"
private const val KEY_DURATION_MS = "durationMs"
private const val KEY_BITRATE = "bitRate"
private const val KEY_SUFFIX = "suffix"
private const val KEY_ORIGIN = "origin"
private const val KEY_GAIN = "gainDb"

const val ORIGIN_LIST = "list"
const val ORIGIN_SINGLE = "single"
const val ORIGIN_RADIO = "radio"
const val ORIGIN_AUTOPLAY = "autoplay"

/** How this item got into the queue. */
val MediaItem.origin: String get() = mediaMetadata.extras?.getString(KEY_ORIGIN) ?: ORIGIN_SINGLE

/** ReplayGain for this item in dB, or null when the file has no tag. */
val MediaItem.gainDb: Float?
    get() = mediaMetadata.extras?.let { if (it.containsKey(KEY_GAIN)) it.getFloat(KEY_GAIN) else null }

/** Builds a playable item that carries everything the app needs to rebuild the Song later. */
fun Song.toMediaItem(client: SubsonicClient, origin: String = ORIGIN_SINGLE): MediaItem {
    val extras = Bundle().apply {
        putString(KEY_ALBUM, album)
        putString(KEY_COVER, coverArt)
        putString(KEY_ALBUM_ID, albumId)
        putString(KEY_GENRE, genre)
        putLong(KEY_DURATION_MS, duration * 1000L)
        putInt(KEY_BITRATE, bitRate)
        putString(KEY_SUFFIX, suffix)
        putString(KEY_ORIGIN, origin)
        replayGain?.trackGain?.let { putFloat(KEY_GAIN, it) }
    }
    return MediaItem.Builder()
        .setMediaId(id)
        .setUri(client.streamUrl(id))
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist)
                .setArtworkUri(client.coverUrl(coverArt)?.let { Uri.parse(it) })
                .setExtras(extras)
                .build(),
        )
        .build()
}

fun MediaItem.toSong(): Song {
    val meta = mediaMetadata
    val x = meta.extras
    return Song(
        id = mediaId,
        title = meta.title?.toString().orEmpty(),
        artist = meta.artist?.toString().orEmpty(),
        album = x?.getString(KEY_ALBUM).orEmpty(),
        duration = ((x?.getLong(KEY_DURATION_MS) ?: 0L) / 1000).toInt(),
        coverArt = x?.getString(KEY_COVER),
        albumId = x?.getString(KEY_ALBUM_ID),
        genre = x?.getString(KEY_GENRE),
        bitRate = x?.getInt(KEY_BITRATE) ?: 0,
        suffix = x?.getString(KEY_SUFFIX),
        replayGain = gainDb?.let { ReplayGain(it) },
    )
}
