package com.homestream.app.ui

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import com.homestream.app.playback.PlayerUiState
import com.homestream.app.playback.Spectrum
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** A visualiser colour picked by the listener; null follows the cover art. */
object VisualTint {
    var color by mutableStateOf<Color?>(null)
}

@Composable
fun FunMenu(state: PlayerUiState, position: () -> Long, onSeek: (Long) -> Unit, onToggle: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val saved = remember { context.getSharedPreferences("songinfo", Context.MODE_PRIVATE) }
    val playing by rememberUpdatedState(state.isPlaying)
    val toggle by rememberUpdatedState(onToggle)
    val id = state.song?.id.toString()
    var open by remember { mutableStateOf(false) }
    var dialog by remember(id) { mutableStateOf("") }
    var torch by remember { mutableStateOf(false) }
    var buzz by remember { mutableStateOf(false) }
    var fade by remember { mutableStateOf<Job?>(null) }

    // Both beat effects follow the bass, at most 2.5 times a second.
    if (torch || buzz) LaunchedEffect(torch, buzz) {
        val camera = context.getSystemService(CameraManager::class.java)
        val flash = runCatching {
            camera.cameraIdList.firstOrNull {
                camera.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        }.getOrNull()
        fun light(on: Boolean) {
            if (flash != null) runCatching { camera.setTorchMode(flash, on) }
        }
        var usual = 0f
        var last = 0L
        try {
            while (true) {
                val bass = if (playing) Spectrum.frame().take(6).average().toFloat() else 0f
                val now = SystemClock.elapsedRealtime()
                if (bass > 0.5f && bass > usual * 1.12f && now - last > 400) {
                    last = now
                    if (buzz) view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    if (torch) light(true)
                }
                if (now - last > 80) light(false)
                usual = usual * 0.9f + bass * 0.1f
                delay(25)
            }
        } finally {
            light(false)
        }
    }

    fun web(url: String) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }

    @Composable
    fun Item(label: String, action: () -> Unit) {
        DropdownMenuItem(text = { Text(label) }, onClick = { open = false; action() })
    }

    Box {
        TextButton(onClick = { open = true }, modifier = Modifier.pill()) { Text("Fun", color = Color.White) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            val stars = saved.getInt("stars:$id", 0)
            Item(if (stars == 0) "Rate this song" else "Rated " + "★".repeat(stars)) { dialog = "rate" }
            Item("Song note") { dialog = "note" }
            val bpm = saved.getInt("bpm:$id", 0)
            Item(if (bpm == 0) "Tap the tempo" else "Tempo: $bpm BPM") { dialog = "tempo" }
            Item("Change visualiser colour") {
                val colours = listOf(null, Color.Cyan, Color.Magenta, Color.Yellow, Color.Green, Color.White)
                VisualTint.color = colours[(colours.indexOf(VisualTint.color) + 1) % colours.size]
            }
            Item("Share this moment") {
                val seconds = position() / 1000
                val time = "%d:%02d".format(seconds / 60, seconds % 60)
                val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, "Listen at $time: ${state.title}, by ${state.artist}")
                context.startActivity(Intent.createChooser(send, "Share moment"))
            }
            Item("Fade out and pause") {
                if (fade?.isActive != true) fade = scope.launch {
                    val audio = context.getSystemService(AudioManager::class.java)
                    val start = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
                    try {
                        for (level in start - 1 downTo 0) {
                            audio.setStreamVolume(AudioManager.STREAM_MUSIC, level, 0)
                            delay(20_000L / start)
                        }
                        if (playing) toggle()
                        delay(600)
                    } finally {
                        audio.setStreamVolume(AudioManager.STREAM_MUSIC, start, 0)
                    }
                }
            }
            Item("Jump somewhere random") {
                if (state.durationMs > 0) onSeek((0L until state.durationMs * 8 / 10 + 1).random())
            }
            Item("Find on YouTube") {
                web("https://www.youtube.com/results?search_query=" + Uri.encode("${state.title} ${state.artist}"))
            }
            Item(if (torch) "Stop torch" else "Torch to the beat (flashes)") { torch = !torch }
            Item(if (buzz) "Stop vibration" else "Feel the bass") { buzz = !buzz }
        }
    }

    val close = { dialog = "" }
    if (dialog == "rate") AlertDialog(
        onDismissRequest = close,
        title = { Text("Rate this song") },
        text = {
            Row {
                for (n in 1..5) TextButton(onClick = { saved.edit().putInt("stars:$id", n).apply(); close() }) {
                    Text(if (n <= saved.getInt("stars:$id", 0)) "★" else "☆")
                }
            }
        },
        confirmButton = { TextButton(onClick = close) { Text("Close") } },
    )
    if (dialog == "note") {
        var note by remember { mutableStateOf(saved.getString("note:$id", "").orEmpty()) }
        AlertDialog(
            onDismissRequest = close,
            title = { Text("Song note") },
            text = { OutlinedTextField(note, { note = it }) },
            confirmButton = {
                TextButton(onClick = { saved.edit().putString("note:$id", note).apply(); close() }) { Text("Save") }
            },
        )
    }
    if (dialog == "tempo") {
        var taps by remember { mutableStateOf(listOf<Long>()) }
        val bpm = if (taps.size < 2) 0 else (60_000L * (taps.size - 1) / (taps.last() - taps.first()).coerceAtLeast(1L)).toInt()
        AlertDialog(
            onDismissRequest = close,
            title = { Text(if (bpm == 0) "Tap along to the beat" else "$bpm BPM") },
            text = {
                Button(onClick = {
                    val now = SystemClock.elapsedRealtime()
                    taps = if (taps.isNotEmpty() && now - taps.last() > 2000) listOf(now) else taps + now
                }, modifier = Modifier.fillMaxWidth().height(96.dp)) { Text("Tap") }
            },
            confirmButton = {
                TextButton(onClick = { if (bpm > 0) saved.edit().putInt("bpm:$id", bpm).apply(); close() }) { Text("Save") }
            },
        )
    }
}
