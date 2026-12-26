package com.homestream.app.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import java.nio.ByteBuffer
import kotlin.math.*

data class EqFilter(val type: String, val hz: Double, val db: Double, val q: Double) {
    /** RBJ cookbook biquad as b0, b1, b2, a1, a2 (all divided by a0). */
    fun coefficients(rate: Int): DoubleArray {
        val a = 10.0.pow(db / 40)
        val w = 2 * PI * hz / rate
        val c = cos(w)
        val al = sin(w) / (2 * q)
        val k = 2 * sqrt(a) * al
        val s = if (type.startsWith("H")) -1.0 else 1.0
        val v = if (type == "PK") {
            doubleArrayOf(1 + al * a, -2 * c, 1 - al * a, 1 + al / a, -2 * c, 1 - al / a)
        } else {
            doubleArrayOf(
                a * (a + 1 - s * (a - 1) * c + k), s * 2 * a * (a - 1 - s * (a + 1) * c), a * (a + 1 - s * (a - 1) * c - k),
                a + 1 + s * (a - 1) * c + k, s * -2 * (a - 1 + s * (a + 1) * c), a + 1 + s * (a - 1) * c - k,
            )
        }
        return doubleArrayOf(v[0] / v[3], v[1] / v[3], v[2] / v[3], v[4] / v[3], v[5] / v[3])
    }
}

data class EqSetup(val on: Boolean, val filters: List<EqFilter>, val preampDb: Double)

object Eq {
    val BANDS = listOf(25, 40, 63, 100, 160, 250, 400, 630, 1000, 1600, 2500, 4000, 6300, 10000, 16000)
    val PRESETS = listOf(
        "Flat" to List(15) { 0 },
        "Bass boost" to listOf(6, 6, 5, 4, 3, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0),
        "Treble boost" to listOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 2, 3, 4, 5, 5),
        "Vocal" to listOf(-3, -3, -2, -1, 0, 0, 1, 2, 3, 4, 3, 2, 0, -1, -1),
        "Loudness" to listOf(5, 5, 4, 3, 1, 0, -1, -1, -1, 0, 1, 2, 3, 4, 4),
    )
    private val LINE = Regex("""Filter\s*\d*:\s*ON\s+(PK|LSC|LS|HSC|HS)\s+Fc\s+([\d.]+)\s*Hz\s+Gain\s+([-+]?[\d.]+)\s*dB(?:\s+Q\s+([\d.]+))?""", RegexOption.IGNORE_CASE)
    private val PREAMP = Regex("""Preamp:\s*([-+]?[\d.]+)\s*dB""", RegexOption.IGNORE_CASE)

    /** True when the saved text is pasted Equalizer APO / AutoEq settings, not slider values. */
    fun isApo(text: String) = text.contains("Filter", ignoreCase = true)

    fun apoFilters(text: String) = LINE.findAll(text).mapNotNull { m ->
        val (type, hz, db, q) = m.destructured
        val f = hz.toDoubleOrNull() ?: return@mapNotNull null
        val g = db.toDoubleOrNull() ?: return@mapNotNull null
        EqFilter(type.uppercase(), f, g.coerceIn(-30.0, 30.0), q.toDoubleOrNull()?.takeIf { it > 0 } ?: 0.707)
    }.toList()

    /** The 15 slider values. Settings saved by the old five-band equaliser are spread across them. */
    fun sliders(text: String): List<Int> {
        val v = text.split(',').mapNotNull { it.trim().toIntOrNull()?.coerceIn(-12, 12) }
        return when (v.size) {
            15 -> v
            5 -> BANDS.map { hz ->
                val old = listOf(60, 230, 910, 3600, 14000)
                val i = old.indexOfFirst { it >= hz }
                when (i) {
                    0 -> v[0]
                    -1 -> v[4]
                    else -> (v[i - 1] + (v[i] - v[i - 1]) * ln(hz.toDouble() / old[i - 1]) / ln(old[i].toDouble() / old[i - 1])).roundToInt()
                }
            }
            else -> List(15) { 0 }
        }
    }

    /** Combined boost or cut of all the filters at [hz], in dB. */
    fun response(filters: List<EqFilter>, hz: Double, rate: Int = 48000): Double = filters.sumOf {
        val k = it.coefficients(rate)
        val w = 2 * PI * hz / rate
        fun power(x: Double, y: Double, z: Double) =
            (x + y * cos(w) + z * cos(2 * w)).pow(2) + (y * sin(w) + z * sin(2 * w)).pow(2)
        10 * log10(power(k[0], k[1], k[2]) / power(1.0, k[3], k[4]))
    }

    fun setup(on: Boolean, text: String): EqSetup {
        val filters = if (isApo(text)) apoFilters(text) else {
            BANDS.zip(sliders(text)).filter { it.second != 0 }.map { (hz, db) -> EqFilter("PK", hz.toDouble(), db.toDouble(), 2.1) }
        }
        // Without a preamp of its own, turn down by the biggest boost so loud songs don't clip.
        val preamp = PREAMP.find(text)?.groupValues?.get(1)?.toDoubleOrNull()
            ?: -(0..200).maxOf { response(filters, 20 * 1000.0.pow(it / 200.0)) }.coerceAtLeast(0.0)
        return EqSetup(on, filters, preamp)
    }
}

/** Runs the filters on the app's own audio, so it works the same on every phone. */
class EqProcessor : BaseAudioProcessor() {
    @Volatile var setup = EqSetup(false, emptyList(), 0.0)
    private var built: EqSetup? = null
    private var k = emptyList<DoubleArray>()
    private var z = DoubleArray(0)

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        return inputAudioFormat
    }

    override fun onFlush() {
        built = null
        z = DoubleArray(0)
        Spectrum.clear()
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return
        val out = replaceOutputBuffer(inputBuffer.remaining())
        val s = setup
        val channels = inputAudioFormat.channelCount
        val rate = inputAudioFormat.sampleRate
        if (s !== built) {
            k = s.filters.filter { it.hz < rate * 0.45 }.map { it.coefficients(rate) }
            if (z.size != k.size * channels * 2) z = DoubleArray(k.size * channels * 2)
            built = s
        }
        if (!s.on) {
            out.put(inputBuffer)
        } else {
            val gain = 10.0.pow(s.preampDb / 20)
            var channel = 0
            while (inputBuffer.remaining() >= 2) {
                var x = inputBuffer.short * gain
                for (i in k.indices) {
                    val c = k[i]
                    val at = (i * channels + channel) * 2
                    val y = c[0] * x + z[at]
                    z[at] = c[1] * x - c[3] * y + z[at + 1]
                    z[at + 1] = c[2] * x - c[4] * y
                    x = y
                }
                out.putShort(x.roundToInt().coerceIn(-32768, 32767).toShort())
                channel = (channel + 1) % channels
            }
        }
        out.flip()
        Spectrum.feed(out, channels, rate)
    }
}
