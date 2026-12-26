package com.homestream.app.playback

import android.os.SystemClock
import java.nio.ByteBuffer
import kotlin.math.*

/** Turns the audio being played into 32 frequency bands, timed to when it is heard. */
object Spectrum {
    const val BANDS = 32
    private const val N = 1024
    private val window = FloatArray(N) { (0.5 - 0.5 * cos(2 * PI * it / (N - 1))).toFloat() }
    private val mono = FloatArray(N)
    private var fill = 0
    private val queue = ArrayDeque<Pair<Long, FloatArray>>()
    private var current = FloatArray(BANDS)
    private var lastDue = 0L
    private var pausedAt = 0L
    @Volatile var speed = 1f
    private var playing = false

    @Synchronized
    fun feed(pcm: ByteBuffer, channels: Int, rate: Int) {
        val data = pcm.duplicate().order(pcm.order())
        while (data.remaining() >= 2 * channels) {
            var sum = 0f
            repeat(channels) { sum += data.short / 32768f }
            mono[fill++] = sum / channels
            if (fill == N) {
                // The player buffers ahead, so schedule each frame one frame-length after the last.
                lastDue = max(lastDue + (N * 1000f / rate / speed).toLong(), SystemClock.elapsedRealtime())
                queue.addLast(lastDue to analyse(rate))
                if (queue.size > 200) queue.removeFirst()
                fill = 0
            }
        }
    }

    @Synchronized
    fun frame(): FloatArray {
        val now = SystemClock.elapsedRealtime()
        while (queue.isNotEmpty() && queue.first().first <= now) current = queue.removeFirst().second
        return current
    }

    @Synchronized
    fun setPlaying(playing: Boolean) {
        this.playing = playing
        val now = SystemClock.elapsedRealtime()
        if (!playing) {
            pausedAt = now
        } else if (pausedAt > 0) {
            val gap = now - pausedAt
            val moved = queue.map { (due, bands) -> (due + gap) to bands }
            queue.clear()
            queue.addAll(moved)
            lastDue += gap
            pausedAt = 0
        }
    }

    @Synchronized
    fun clear() {
        queue.clear()
        fill = 0
        lastDue = 0
        pausedAt = if (playing) 0 else SystemClock.elapsedRealtime()
    }

    private fun analyse(rate: Int): FloatArray {
        val re = FloatArray(N) { mono[it] * window[it] }
        val im = FloatArray(N)
        var j = 0
        for (i in 1 until N) {
            var bit = N shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j or bit
            if (i < j) re[i] = re[j].also { re[j] = re[i] }
        }
        var len = 2
        while (len <= N) {
            val angle = -2 * PI / len
            for (k in 0 until len / 2) {
                val wr = cos(angle * k).toFloat()
                val wi = sin(angle * k).toFloat()
                for (a in k until N step len) {
                    val b = a + len / 2
                    val tr = re[b] * wr - im[b] * wi
                    val ti = re[b] * wi + im[b] * wr
                    re[b] = re[a] - tr; im[b] = im[a] - ti
                    re[a] += tr; im[a] += ti
                }
            }
            len *= 2
        }
        val top = min(16000f, rate / 2f)
        return FloatArray(BANDS) { band ->
            val from = (40f * (top / 40f).pow(band / BANDS.toFloat()) * N / rate).toInt().coerceIn(1, N / 2 - 1)
            val to = (40f * (top / 40f).pow((band + 1) / BANDS.toFloat()) * N / rate).toInt().coerceIn(from + 1, N / 2)
            var peak = 0f
            for (i in from until to) peak = max(peak, hypot(re[i], im[i]))
            ((20 * log10(peak / (N / 4f) + 1e-6f) + 60) / 60).coerceIn(0f, 1f)
        }
    }
}
