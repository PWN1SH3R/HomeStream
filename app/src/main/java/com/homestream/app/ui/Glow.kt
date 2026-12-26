package com.homestream.app.ui

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import com.homestream.app.playback.Spectrum
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.*
import android.content.Intent
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Which song is on, so any row can light itself up. */
object NowMarker {
    var id by mutableStateOf<String?>(null)
    var playing by mutableStateOf(false)
    var speed by mutableFloatStateOf(Spectrum.speed)
}

@Composable
private fun loop(millis: Int): State<Float> = rememberInfiniteTransition(label = "loop").animateFloat(
    0f, (2 * PI).toFloat(), infiniteRepeatable(tween(millis, easing = LinearEasing)), label = "phase",
)

/** Two slowly drifting pools of colour behind a screen. */
@Composable
fun Modifier.aurora(base: Color, first: Color, second: Color, strength: Float): Modifier {
    val t = loop(18_000)
    return drawBehind {
        drawRect(base)
        fun pool(c: Color, x: Float, y: Float) {
            val centre = Offset(size.width * x, size.height * y)
            val radius = size.width * 1.1f
            drawCircle(Brush.radialGradient(listOf(c.copy(alpha = strength), c.copy(alpha = 0f)), centre, radius), radius, centre)
        }
        pool(first, 0.2f + 0.3f * sin(t.value), 0.12f + 0.1f * cos(t.value))
        pool(second, 0.8f + 0.25f * cos(t.value), 0.55f + 0.2f * sin(t.value))
    }
}

/** A glow that breathes behind the cover while music plays. */
@Composable
fun Modifier.halo(color: Color, playing: Boolean): Modifier {
    val t = loop(3_000)
    return drawBehind {
        val radius = size.width * (0.72f + if (playing) 0.1f * sin(t.value) else 0f)
        drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.7f), color.copy(alpha = 0f)), center, radius), radius)
    }
}

/** Live spectrum of the song. Styles: 0 bars, 1 mirrored, 2 wave. */
@Composable
fun EqBars(playing: Boolean, base: Color, modifier: Modifier, bars: Int = 4, style: Int = 0) {
    val color = VisualTint.color ?: base
    val levels = remember { FloatArray(Spectrum.BANDS) }
    var tick by remember { mutableLongStateOf(0L) }
    LaunchedEffect(playing) {
        while (playing || tick == 0L || levels.any { it > 0.07f }) {
            withFrameNanos { time ->
                val frame = if (playing) Spectrum.frame() else null
                for (i in levels.indices) levels[i] = maxOf(frame?.get(i) ?: 0f, levels[i] * 0.88f)
                tick = time
            }
        }
    }
    Canvas(modifier) {
        if (tick < 0) return@Canvas // reading tick redraws every frame
        val slot = size.width / bars
        var last = Offset(0f, size.height / 2)
        for (i in 0 until bars) {
            val level = levels[(i * Spectrum.BANDS + Spectrum.BANDS / 2) / bars].coerceAtLeast(0.06f)
            val h = size.height * level
            if (style == 2) {
                val next = Offset((i + 0.5f) * slot, size.height / 2 + (if (i % 2 == 0) -h else h) / 2)
                drawLine(color, last, next, strokeWidth = 5f, cap = StrokeCap.Round)
                last = next
            } else {
                val y = if (style == 1) (size.height - h) / 2 else size.height - h
                drawRoundRect(color, Offset(i * slot, y), Size(slot * 0.6f, h), CornerRadius(slot))
            }
        }
    }
}

/** A heart that bursts over the cover on double-tap. */
@Composable
fun HeartBurst(trigger: Int, color: Color, modifier: Modifier) {
    val fade = remember { Animatable(0f) }
    LaunchedEffect(trigger) {
        if (trigger > 0) {
            fade.snapTo(1f)
            fade.animateTo(0f, tween(800))
        }
    }
    Icon(
        Icons.Default.Favorite, contentDescription = null, tint = color,
        modifier = modifier.size(140.dp).graphicsLayer {
            alpha = fade.value
            scaleX = 1.6f - 0.6f * fade.value
            scaleY = scaleX
        },
    )
}

/** A soft rounded button background. */
fun Modifier.pill(): Modifier = padding(4.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.12f))

/** Speed, share, and a panel holding every other tool. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExtrasRow(title: String, artist: String, onSpeed: (Float) -> Unit, extra: @Composable () -> Unit = {}) {
    val context = LocalContext.current
    var open by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { NowMarker.speed = Spectrum.speed }
    Column(Modifier.fillMaxWidth()) {
        // Kept composed while closed, so a running loop or torch carries on.
        FlowRow(
            Modifier.fillMaxWidth().then(if (open) Modifier else Modifier.height(0.dp)).clipToBounds(),
            horizontalArrangement = Arrangement.Center,
        ) { extra() }
        Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            TextButton(modifier = Modifier.pill(), onClick = {
                val speeds = listOf(1f, 1.25f, 1.5f, 0.75f)
                val speed = speeds[(speeds.indexOf(Spectrum.speed) + 1) % speeds.size]
                Spectrum.speed = speed
                NowMarker.speed = speed
                onSpeed(speed)
            }) { Text("Speed ${NowMarker.speed}×", color = Color.White) }
            TextButton(modifier = Modifier.pill(), onClick = {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, "$title, by $artist")
                context.startActivity(Intent.createChooser(send, "Share song"))
            }) { Text("Share", color = Color.White) }
            TextButton(modifier = Modifier.pill(), onClick = { open = !open }) {
                Text(if (open) "Hide tools" else "All tools", color = Color.White)
            }
        }
    }
}
