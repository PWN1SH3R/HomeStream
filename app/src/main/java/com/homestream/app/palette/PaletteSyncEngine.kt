package com.homestream.app.palette

import android.content.Context
import android.graphics.drawable.BitmapDrawable
import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.palette.graphics.Palette
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Colours pulled from one cover.
 *
 * Every gradient stop (dominant, vibrant, dark) is luminance-locked to stay dark, so white text
 * and icons always have strong contrast on top of them, whatever the cover looks like.
 * [accent] is the opposite: lifted to stay bright, for scrubbers, toggles and highlights.
 */
@Immutable
data class CoverPalette(
    val dominant: Color,
    val vibrant: Color,
    val dark: Color,
    val accent: Color,
) {
    companion object {
        val Default = CoverPalette(
            dominant = Color(0xFF1B3B36),
            vibrant = Color(0xFF16423B),
            dark = Color(0xFF0C1715),
            accent = Color(0xFF5EEAD4),
        )
    }
}

private fun lockDark(c: Color, maxLuminance: Float): Color {
    var x = c
    var guard = 0
    while (x.luminance() > maxLuminance && guard < 30) {
        x = lerp(x, Color.Black, 0.1f)
        guard++
    }
    return x
}

private fun liftBright(c: Color, minLuminance: Float): Color {
    var x = c
    var guard = 0
    while (x.luminance() < minLuminance && guard < 30) {
        x = lerp(x, Color.White, 0.1f)
        guard++
    }
    return x
}

/** Extracts and caches cover palettes from small downsampled copies of the artwork. */
class PaletteSyncEngine(private val context: Context) {

    private val cache = LruCache<String, CoverPalette>(96)

    suspend fun paletteFor(url: String?): CoverPalette {
        if (url == null) return CoverPalette.Default
        cache.get(url)?.let { return it }

        val request = ImageRequest.Builder(context)
            .data(url)
            .size(128)
            .allowHardware(false) // Palette needs a readable software bitmap
            .build()
        val drawable = (context.imageLoader.execute(request) as? SuccessResult)?.drawable
        val bitmap = (drawable as? BitmapDrawable)?.bitmap ?: return CoverPalette.Default

        val swatches = withContext(Dispatchers.Default) {
            Palette.from(bitmap).maximumColorCount(16).generate()
        }
        val fallback = CoverPalette.Default.dominant.toArgbInt()
        val dominantInt = swatches.getDominantColor(fallback)
        val vibrantInt = swatches.getVibrantColor(swatches.getLightVibrantColor(dominantInt))
        val darkInt = swatches.getDarkMutedColor(swatches.getDarkVibrantColor(dominantInt))

        val result = CoverPalette(
            dominant = lockDark(Color(dominantInt), 0.16f),
            vibrant = lockDark(Color(vibrantInt), 0.16f),
            dark = lockDark(Color(darkInt), 0.05f),
            accent = liftBright(Color(vibrantInt), 0.4f),
        )
        cache.put(url, result)
        return result
    }
}

private fun Color.toArgbInt(): Int {
    val a = (alpha * 255f + 0.5f).toInt()
    val r = (red * 255f + 0.5f).toInt()
    val g = (green * 255f + 0.5f).toInt()
    val b = (blue * 255f + 0.5f).toInt()
    return (a shl 24) or (r shl 16) or (g shl 8) or b
}

/** The palette for [url], with every colour smoothly animating when the track changes. */
@Composable
fun rememberAnimatedPalette(
    engine: PaletteSyncEngine,
    url: String?,
    fallback: CoverPalette = CoverPalette.Default,
): CoverPalette {
    var target by remember { mutableStateOf(fallback) }
    LaunchedEffect(url, fallback) {
        target = if (url == null) {
            fallback
        } else {
            engine.paletteFor(url).let { if (it === CoverPalette.Default) fallback else it }
        }
    }

    val spec = tween<Color>(durationMillis = 700)
    val dominant by animateColorAsState(target.dominant, spec, label = "dominant")
    val vibrant by animateColorAsState(target.vibrant, spec, label = "vibrant")
    val dark by animateColorAsState(target.dark, spec, label = "dark")
    val accent by animateColorAsState(target.accent, spec, label = "accent")
    return CoverPalette(dominant, vibrant, dark, accent)
}
