package com.homestream.app.ui

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.homestream.app.playback.Spectrum
import kotlinx.coroutines.delay
import kotlin.math.*
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import com.homestream.app.playback.PlayerUiState

@Composable
fun MoreControls(
    state: PlayerUiState, color: Color, position: () -> Long, onSeek: (Long) -> Unit,
    onToggle: () -> Unit, onNext: () -> Unit, onPrevious: () -> Unit,
) {
    var a by remember(state.song?.id) { mutableStateOf<Long?>(null) }
    var b by remember(state.song?.id) { mutableStateOf<Long?>(null) }
    var visual by remember { mutableStateOf(false) }
    var drive by remember { mutableStateOf(false) }
    LaunchedEffect(a, b) {
        val start = a ?: return@LaunchedEffect
        val end = b ?: return@LaunchedEffect
        while (true) {
            if (position() >= end) onSeek(start)
            delay(200)
        }
    }
    fun skip(ms: Long) = onSeek((position() + ms).coerceIn(0L, maxOf(state.durationMs, 0L)))

    Chip("−10s") { skip(-10_000) }
    Chip("+10s") { skip(10_000) }
    Chip(if (a == null) "Loop from here" else if (b == null) "Loop to here" else "Stop loop") {
        val from = a
        if (from == null) {
            a = position()
        } else if (b == null) {
            if (position() > from + 1000) b = position()
        } else {
            a = null
            b = null
        }
    }
    Chip("Visualiser") { visual = true }
    Chip("Drive") { drive = true }
    MoreMenu(state, position, onSeek)
    FunMenu(state, position, onSeek, onToggle)

    if (visual) FullScreen({ visual = false }) {
        ShakeToSkip(onNext)
        var angle by remember { mutableFloatStateOf(0f) }
        LaunchedEffect(state.isPlaying) {
            while (state.isPlaying) withFrameNanos { angle = (angle + 0.4f) % 360f }
        }
        Box(Modifier.weight(1f, fill = false).aspectRatio(1f), contentAlignment = Alignment.Center) {
            Ring(state.isPlaying, color, Modifier.fillMaxSize())
            Cover(state.artworkUri, Modifier.fillMaxSize(0.52f).graphicsLayer { rotationZ = angle }, CircleShape)
        }
        Text(state.title, color = Color.White, style = MaterialTheme.typography.headlineSmall)
        Text("Shake to skip", color = Color.Gray)
        Chip("Close") { visual = false }
    }
    if (drive) FullScreen({ drive = false }) {
        Text(state.title, color = Color.White, style = MaterialTheme.typography.displaySmall, maxLines = 2)
        Text(state.artist, color = Color.Gray, style = MaterialTheme.typography.headlineSmall, maxLines = 1)
        Spacer(Modifier.height(48.dp))
        Big(if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, "Play or pause", color, 180, onToggle)
        Spacer(Modifier.height(32.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(48.dp)) {
            Big(Icons.Default.SkipPrevious, "Previous", Color.White, 110, onPrevious)
            Big(Icons.Default.SkipNext, "Next", Color.White, 110, onNext)
        }
        Spacer(Modifier.height(32.dp))
        Chip("Close") { drive = false }
    }
}

@Composable
private fun Chip(label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.pill()) { Text(label, color = Color.White) }
}

@Composable
private fun Big(icon: ImageVector, label: String, tint: Color, size: Int, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(size.dp)) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.fillMaxSize())
    }
}

/** A black full-screen page that keeps the display awake. */
@Composable
private fun FullScreen(onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val view = LocalView.current
        DisposableEffect(Unit) {
            view.keepScreenOn = true
            onDispose { view.keepScreenOn = false }
        }
        Column(
            Modifier.fillMaxSize().background(Color.Black).padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content,
        )
    }
}

/** The live spectrum wrapped into a circle. */
@Composable
private fun Ring(playing: Boolean, base: Color, modifier: Modifier) {
    val color = VisualTint.color ?: base
    val levels = remember { FloatArray(Spectrum.BANDS) }
    var tick by remember { mutableLongStateOf(0L) }
    LaunchedEffect(playing) {
        while (true) withFrameNanos { time ->
            val frame = if (playing) Spectrum.frame() else null
            for (i in levels.indices) levels[i] = maxOf(frame?.get(i) ?: 0f, levels[i] * 0.88f)
            tick = time
        }
    }
    Canvas(modifier) {
        if (tick < 0) return@Canvas
        val inner = size.width * 0.29f
        for (i in 0 until Spectrum.BANDS * 2) {
            // Mirrored left and right so the ring joins up cleanly.
            val level = levels[if (i < Spectrum.BANDS) i else Spectrum.BANDS * 2 - 1 - i]
            val angle = i * PI.toFloat() / Spectrum.BANDS - PI.toFloat() / 2
            val direction = Offset(cos(angle), sin(angle))
            drawLine(color, center + direction * inner, center + direction * (inner + 8f + level * size.width * 0.2f), 9f, StrokeCap.Round)
        }
    }
}

@Composable
private fun ShakeToSkip(onShake: () -> Unit) {
    val context = LocalContext.current
    val shake by rememberUpdatedState(onShake)
    DisposableEffect(Unit) {
        val manager = context.getSystemService(SensorManager::class.java)
        var last = SystemClock.elapsedRealtime()
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val (x, y, z) = event.values
                val now = SystemClock.elapsedRealtime()
                if (sqrt(x * x + y * y + z * z) > 2.5f * SensorManager.GRAVITY_EARTH && now - last > 1200) {
                    last = now
                    shake()
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
            manager.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI)
        }
        onDispose { manager.unregisterListener(listener) }
    }
}
