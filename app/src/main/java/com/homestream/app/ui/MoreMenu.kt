package com.homestream.app.ui

import androidx.compose.ui.Modifier
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.homestream.app.playback.PlayerUiState
import com.homestream.app.playback.Spectrum

@Composable
fun MoreMenu(state: PlayerUiState, position: () -> Long, onSeek: (Long) -> Unit) {
    val context = LocalContext.current
    val marks = remember { context.getSharedPreferences("bookmarks", Context.MODE_PRIVATE) }
    val audio = remember { context.getSystemService(AudioManager::class.java) }
    var open by remember { mutableStateOf(false) }
    val key = state.song?.id?.toString()

    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    fun launch(intent: Intent) {
        runCatching { context.startActivity(intent) }.onFailure { toast("Nothing on this phone can open that") }
    }
    fun web(query: String) = launch(Intent(Intent.ACTION_VIEW, Uri.parse("https://duckduckgo.com/?q=" + Uri.encode(query))))
    fun volume(change: Int) = audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, change, AudioManager.FLAG_SHOW_UI)

    @Composable
    fun Item(label: String, action: () -> Unit) {
        DropdownMenuItem(text = { Text(label) }, onClick = { open = false; action() })
    }

    Box {
        TextButton(onClick = { open = true }, modifier = Modifier.pill()) { Text("More", color = Color.White) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            val left = ((state.durationMs - position()).coerceAtLeast(0L) / Spectrum.speed).toLong()
            Item("Ends at " + formatWhen(System.currentTimeMillis() + left).substringAfter(", ")) {}
            Item("Restart song") { onSeek(0L) }
            Item("Bookmark this moment") {
                if (key != null) {
                    marks.edit().putLong(key, position()).apply()
                    toast("Bookmarked")
                }
            }
            Item("Jump to bookmark") {
                val at = key?.let { marks.getLong(it, -1L) } ?: -1L
                if (at >= 0) onSeek(at) else toast("No bookmark for this song yet")
            }
            Item("Volume") { volume(AudioManager.ADJUST_SAME) }
            Item("Mute or unmute") { volume(AudioManager.ADJUST_TOGGLE_MUTE) }
            Item("Copy song name") {
                val clip = ClipData.newPlainText("Song", "${state.title}, by ${state.artist}")
                context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
            }
            Item("Find lyrics online") { web("${state.title} ${state.artist} lyrics") }
            Item("Look up the artist") { web("${state.artist} musician") }
            Item("Bluetooth settings") { launch(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
        }
    }
}
