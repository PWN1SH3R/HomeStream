package com.homestream.app.playback

import kotlin.math.pow

/** The volume sums, kept free of Android so they can be tested. */
object AudioMath {

    /**
     * Player volume for a ReplayGain value in dB. Loud songs are turned down; quiet ones are left
     * alone, because the player can't go above full volume. Songs with no tag play normally.
     */
    fun levelVolume(gainDb: Float?): Float {
        if (gainDb == null || gainDb.isNaN() || gainDb >= 0f) return 1f
        return 10f.pow(gainDb / 20f).coerceIn(0.1f, 1f)
    }

    /** 0..1: rises over the first [fadeMs] of a song and falls over the last [fadeMs]. */
    fun fadeVolume(positionMs: Long, durationMs: Long, fadeMs: Long): Float {
        if (fadeMs <= 0L || durationMs < fadeMs * 3) return 1f
        val fadeIn = positionMs.toFloat() / fadeMs
        val fadeOut = (durationMs - positionMs).toFloat() / fadeMs
        return minOf(fadeIn, fadeOut, 1f).coerceAtLeast(0.05f)
    }
}
