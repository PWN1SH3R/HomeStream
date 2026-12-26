package com.homestream.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.homestream.app.playback.Eq
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.pow
import com.homestream.app.prefs.UserPreferences
import kotlin.math.roundToInt

/** Fades, volume levelling and the equalizer. */
@Composable
fun SoundSettings(
    preferences: UserPreferences,
    onFade: (Int) -> Unit,
    onLevelVolume: (Boolean) -> Unit,
    onEqualizer: (Boolean, String) -> Unit,
) {
    Text("Fade between songs")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(0, 2, 4, 8).forEach { s ->
            FilterChip(
                selected = preferences.fadeSeconds == s,
                onClick = { onFade(s) },
                label = { Text(if (s == 0) "Off" else "${s}s") },
            )
        }
    }
    Spacer(Modifier.height(12.dp))
    ToggleRow(
        "Level the volume",
        "Turns loud songs down. Only works on files with ReplayGain tags.",
        preferences.levelVolume,
        onLevelVolume,
    )
    Spacer(Modifier.height(12.dp))
    val text = preferences.eqLevels
    ToggleRow("15-band equaliser", "Affects HomeStream only.", preferences.eqEnabled) { onEqualizer(it, text) }
    if (!preferences.eqEnabled) return

    var pasting by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }
    val apo = Eq.isApo(text)
    val levels = Eq.sliders(text)
    val setup = remember(text) { Eq.setup(true, text) }

    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item { FilterChip(selected = apo, onClick = { pasting = true }, label = { Text("Paste APO / AutoEq") }) }
        items(Eq.PRESETS) { (name, preset) ->
            FilterChip(
                selected = !apo && levels == preset,
                onClick = { onEqualizer(true, preset.joinToString(",")) },
                label = { Text(name) },
            )
        }
    }
    val accent = MaterialTheme.colorScheme.primary
    Canvas(Modifier.fillMaxWidth().height(100.dp)) {
        val path = Path()
        for (n in 0..100) {
            val db = Eq.response(setup.filters, 20 * 1000.0.pow(n / 100.0)).toFloat().coerceIn(-15f, 15f)
            val x = size.width * n / 100
            val y = size.height * (0.5f - db / 30f)
            if (n == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawLine(accent.copy(alpha = 0.25f), Offset(0f, size.height / 2), Offset(size.width, size.height / 2))
        drawPath(path, accent, style = Stroke(2.dp.toPx()))
    }
    Text("Preamp ${"%.1f".format(setup.preampDb)} dB", style = MaterialTheme.typography.bodySmall)
    if (apo) {
        Text("${setup.filters.size} pasted filters in use. Choose a preset to return to the sliders.")
    } else {
        Eq.BANDS.forEachIndexed { i, hz ->
            var value by remember(levels[i]) { mutableStateOf(levels[i].toFloat()) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (hz >= 1000) "${hz / 1000f}".removeSuffix(".0") + " kHz" else "$hz Hz",
                    Modifier.width(68.dp),
                    style = MaterialTheme.typography.bodySmall,
                )
                Slider(
                    value = value,
                    onValueChange = { value = it },
                    onValueChangeFinished = {
                        val changed = levels.toMutableList().also { it[i] = value.roundToInt() }
                        onEqualizer(true, changed.joinToString(","))
                    },
                    valueRange = -12f..12f,
                    modifier = Modifier.weight(1f),
                )
                Text("${value.roundToInt()} dB", Modifier.width(52.dp), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    if (pasting) AlertDialog(
        onDismissRequest = { pasting = false },
        title = { Text("Paste filter settings") },
        text = { OutlinedTextField(draft, { draft = it }, minLines = 5, maxLines = 10, label = { Text("Preamp and Filter lines") }) },
        confirmButton = {
            TextButton(enabled = Eq.apoFilters(draft).isNotEmpty(), onClick = {
                onEqualizer(true, draft)
                pasting = false
            }) { Text("Use these") }
        },
        dismissButton = { TextButton(onClick = { pasting = false }) { Text("Cancel") } },
    )
}

@Composable
private fun ToggleRow(title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title)
            Text(
                detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
