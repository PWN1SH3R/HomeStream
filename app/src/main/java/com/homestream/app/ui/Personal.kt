package com.homestream.app.ui

import java.util.zip.ZipOutputStream
import java.util.zip.ZipInputStream
import java.util.zip.ZipEntry
import java.io.File
import androidx.compose.foundation.layout.Row
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import android.content.Context
import com.homestream.app.data.db.HomeDb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import androidx.compose.animation.Crossfade

@Composable
fun Greeting() {
    val prefs = LocalContext.current.getSharedPreferences("me", Context.MODE_PRIVATE)
    var name by remember { mutableStateOf(prefs.getString("name", "").orEmpty()) }
    var draft by remember { mutableStateOf("") }
    val hour = java.time.LocalTime.now().hour
    val text = remember(hour, name) {
        val you = name.ifBlank { "friend" }
        val day = java.time.LocalDate.now().dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH)
        val timed = when (hour) {
            in 5..11 -> listOf("Ready to dive in?", "Here\u2019s your lineup", "Fresh start", "Rise and shine, $you", "Hope your coffee\u2019s strong", "New day, new energy")
            in 12..17 -> listOf("Keep the momentum going", "Afternoon check-in", "Midday snapshot", "How\u2019s the day treating you?", "Happy $day")
            in 18..22 -> listOf("Hope today was kind to you", "Time to unplug", "After-hours listening")
            else -> listOf("Still up, $you?", "Late-night sessions", "Night owl rotation", "After-hours listening")
        }
        val any = listOf("What\u2019s the vibe today?", "Set the mood, $you", "What are we spinning?", "Find your frequency", "Ready to press play?")
        (if (Math.random() < 0.25) any else timed).random()
    }
    Text(text, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp))
    if (name.isBlank()) AlertDialog(
        onDismissRequest = {},
        title = { Text("What should we call you?") },
        dismissButton = { BackupButtons(restoreOnly = true) },
        text = { OutlinedTextField(draft, { draft = it.take(20) }, singleLine = true, label = { Text("Your name") }) },
        confirmButton = {
            TextButton(enabled = draft.isNotBlank(), onClick = {
                name = draft.trim(); prefs.edit().putString("name", name).apply()
            }) { Text("Start listening") }
        },
    )
}

@Composable
fun BackupButtons(restoreOnly: Boolean = false) {
    val c = LocalContext.current
    val files = listOf("databases/homestream.db", "databases/homestream.db-wal", "files/datastore/user_prefs.preferences_pb", "shared_prefs/me.xml")
    val scope = rememberCoroutineScope()
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) scope.launch(Dispatchers.IO) {
            runCatching {
                // Move recent changes into the main database file first, so the copy is complete.
                HomeDb.get(c).query("PRAGMA wal_checkpoint(FULL)", null).use { it.moveToFirst() }
                ZipOutputStream(c.contentResolver.openOutputStream(uri)!!).use { zip ->
                    files.map { File(c.dataDir, it) to it }.filter { it.first.exists() }.forEach { (f, n) ->
                        zip.putNextEntry(ZipEntry(n)); f.inputStream().use { it.copyTo(zip) }
                    }
                }
            }
        }
    }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            ZipInputStream(c.contentResolver.openInputStream(uri)!!).use { zip ->
                generateSequence { zip.nextEntry }.filter { it.name in files }.forEach { e ->
                    if (e.name == files[0]) { File(c.dataDir, files[1]).delete(); File(c.dataDir, files[0] + "-shm").delete() }
                    File(c.dataDir, e.name).apply { parentFile?.mkdirs() }.outputStream().use { zip.copyTo(it) }
                }
            }
            android.os.Process.killProcess(android.os.Process.myPid())
        }
    }
    Row {
        if (!restoreOnly) TextButton(onClick = { save.launch("HomeStream-backup.zip") }) { Text("Back up my data") }
        TextButton(onClick = { load.launch(arrayOf("application/zip")) }) { Text("Restore backup") }
    }
}
