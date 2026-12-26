package com.homestream.app.playback

/**
 * The single rule that separates "opened" from "Full Play".
 * A track is a Full Play when it finished naturally, or when the listener actually heard at least
 * 90 percent of its duration. Listening time is measured as real playing time (paused and
 * buffering time excluded), so skipping to the end doesn't count as having heard it.
 */
object FullPlayDetector {
    const val THRESHOLD = 0.9

    fun isFullPlay(listenedMs: Long, durationMs: Long, endedNaturally: Boolean): Boolean {
        if (endedNaturally) return true
        return durationMs > 0 && listenedMs >= (durationMs * THRESHOLD).toLong()
    }
}
