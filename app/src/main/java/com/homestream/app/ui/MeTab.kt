package com.homestream.app.ui

import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.rememberCoroutineScope
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.homestream.app.data.LibraryIndex
import com.homestream.app.data.UploadDraft
import com.homestream.app.data.stripAudioExtension
import com.homestream.app.prefs.UserPreferences
import com.homestream.app.reco.HistoryRow

/** Me: themes, sleep timer, autoplay, history, upload, connection, local data, and the library scan. */
@Composable
fun MeTab(
    preferences: UserPreferences,
    library: LibraryIndex?,
    syncing: Boolean,
    uploadStatus: String?,
    historyRows: List<HistoryRow>,
    serverUrl: String?,
    latencyMs: Long?,
    listenedCount: Int,
    likedCount: Int,
    impressionCount: Int,
    bounceCount: Int,
    fullPlayCount: Int,
    hiddenCount: Int,
    blockedCount: Int,
    onResetHiddenBlocked: () -> Unit,
    cover: (String?) -> String?,
    onTheme: (String) -> Unit,
    onAutoplay: (Boolean) -> Unit,
    onSleepTimer: (Int) -> Unit,
    onUpload: (UploadDraft) -> Unit,
    onClearUploadStatus: () -> Unit,
    onMeasure: () -> Unit,
    onWipe: () -> Unit,
    onSignOut: () -> Unit,
    onVariety: (Int) -> Unit,
    onFade: (Int) -> Unit,
    onLevelVolume: (Boolean) -> Unit,
    onEqualizer: (Boolean, String) -> Unit,
) {
    var showHistory by rememberSaveable { mutableStateOf(false) }
    var showUpload by rememberSaveable { mutableStateOf(false) }
    var confirmWipe by remember { mutableStateOf(false) }

    BackHandler(enabled = showHistory) { showHistory = false }

    if (showHistory) {
        HistoryScreen(historyRows, cover) { showHistory = false }
        return
    }

    androidx.compose.runtime.LaunchedEffect(Unit) { onMeasure() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineSmall)

        Card("Theme") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(AppThemes.all, key = { it.id }) { theme ->
                    ThemeSwatch(
                        theme = theme,
                        selected = AppThemes.byId(preferences.themeId).id == theme.id,
                        onClick = { onTheme(theme.id) },
                    )
                }
            }
        }

        Card("Playback") {
            SleepTimerRow(preferences, onSleepTimer)
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Autoplay next")
                    Text(
                        "When your queue runs out, keep going with similar songs.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Switch(checked = preferences.autoplayNext, onCheckedChange = onAutoplay)
            }
            Spacer(Modifier.height(12.dp))
            Text("Variety in recommendations")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Familiar", "Balanced", "Adventurous").forEachIndexed { i, label ->
                    FilterChip(selected = preferences.variety == i, onClick = { onVariety(i) }, label = { Text(label) })
                }
            }
        }

        Card("Sound") { SoundSettings(preferences, onFade, onLevelVolume, onEqualizer) }

        Card("Listening") {
            NavRow("Listening history", "Every song you've opened") { showHistory = true }
            Spacer(Modifier.height(4.dp))
            NavRow("Upload to server", "Add a song to your library") {
                onClearUploadStatus()
                showUpload = true
            }
        }

        Card("Connection") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(
                    Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(if (latencyMs != null) Color(0xFF4ADE80) else Color(0xFFFF6B6B)),
                )
                Spacer(Modifier.width(8.dp))
                Text(if (latencyMs != null) "Connected" else "Not reachable")
            }
            Spacer(Modifier.height(8.dp))
            KeyValue("Server", serverUrl ?: "-")
            KeyValue("Latency", latencyMs?.let { "$it ms" } ?: "-")
            OutlinedButton(onClick = onMeasure, modifier = Modifier.padding(top = 8.dp)) { Text("Test again") }
        }

        Card("On this phone") {
            KeyValue("Songs played", listenedCount.toString())
            KeyValue("Liked songs", likedCount.toString())
            Text(
                "Your listening history, likes, playlists and settings are stored only on this " +
                    "phone. HomeStream never sends plays, stars or ratings to your server.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { confirmWipe = true }) { Text("Wipe local data") }
                OutlinedButton(onClick = onSignOut) { Text("Sign out") }
            }
        }

        Card("Recommendation signals") {
            KeyValue("Impressions", impressionCount.toString())
            KeyValue("Bounces", bounceCount.toString())
            KeyValue("Full plays", fullPlayCount.toString())
            KeyValue("Hidden songs", hiddenCount.toString())
            KeyValue("Blocked artists", blockedCount.toString())
            if (hiddenCount > 0 || blockedCount > 0) {
                OutlinedButton(onClick = onResetHiddenBlocked, modifier = Modifier.padding(top = 8.dp)) {
                    Text("Bring back hidden songs and artists")
                }
            }
        }

        Card("Offline cover art") { CoverStorage() }

        Card("Backup") {
            Text(
                "History, likes, playlists and settings, saved as one file.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            BackupButtons()
        }

        Card("Library scan") {
            when {
                syncing -> Text("Scanning your library...", color = MaterialTheme.colorScheme.onSurfaceVariant)
                library == null -> Text("Not scanned yet", color = MaterialTheme.colorScheme.onSurfaceVariant)
                else -> {
                    val d = library.diagnostics
                    KeyValue("Songs", d.total.toString())
                    KeyValue("Sorted by genre", "${d.parsed} of ${d.total}")
                    KeyValue("Genres", library.genres.size.toString())
                    KeyValue("Artists", library.artistCount.toString())
                    if (d.parsed < d.total || d.distinctDepths > 1) {
                        Text(
                            "Some songs couldn't be sorted into a genre and artist. Check that Report " +
                                "Real Path is turned on in Navidrome, then sign in again to rescan.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            }
        }
    }

    if (showUpload) {
        UploadSheet(
            library = library,
            status = uploadStatus,
            onSubmit = onUpload,
            onDismiss = { showUpload = false },
        )
    }

    if (confirmWipe) {
        AlertDialog(
            onDismissRequest = { confirmWipe = false },
            title = { Text("Wipe local data?") },
            text = {
                Text(
                    "This deletes your listening history, liked songs, playlists and Smart Mixes " +
                        "on this phone. Music on your server is not touched.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmWipe = false
                    onWipe()
                }) { Text("Wipe") }
            },
            dismissButton = { TextButton(onClick = { confirmWipe = false }) { Text("Cancel") } },
        )
    }
}

@OptIn(ExperimentalCoilApi::class)
@Composable
private fun CoverStorage() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var used by remember { mutableLongStateOf(context.imageLoader.diskCache?.size ?: 0L) }
    Text("${used / (1024 * 1024)} MB of 500 MB used")
    Text(
        "Only artwork is saved on this phone. Music is always streamed.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    OutlinedButton(
        onClick = {
            scope.launch {
                withContext(Dispatchers.IO) { context.imageLoader.diskCache?.clear() }
                context.imageLoader.memoryCache?.clear()
                used = 0L
            }
        },
        modifier = Modifier.padding(top = 8.dp),
    ) { Text("Clear cover art") }
}

@Composable
private fun Card(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
            .padding(16.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(10.dp))
        content()
    }
}

@Composable
private fun KeyValue(key: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(key, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(120.dp))
        Text(value, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun NavRow(title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
    }
}

@Composable
private fun ThemeSwatch(theme: AppTheme, selected: Boolean, onClick: () -> Unit) {
    val border = if (selected) BorderStroke(2.dp, theme.accent) else BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
    Column(
        Modifier
            .width(124.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(theme.background)
            .border(border, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(10.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Spacer(Modifier.size(22.dp).clip(CircleShape).background(theme.accent))
            Spacer(Modifier.size(22.dp).clip(CircleShape).background(theme.surface).border(1.dp, Color.White.copy(alpha = 0.15f), CircleShape))
            Spacer(Modifier.size(22.dp).clip(CircleShape).background(theme.surfaceVariant))
        }
        Spacer(Modifier.height(10.dp))
        Text(
            theme.name,
            color = if (theme.light) Color.Black else Color.White,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (selected) {
            Text("Active", color = theme.accent, style = MaterialTheme.typography.labelSmall)
        }
    }
}

private val timerPresets = listOf(0 to "Off", 15 to "15m", 30 to "30m", 45 to "45m", 60 to "1h", 120 to "2h")

@Composable
private fun SleepTimerRow(preferences: UserPreferences, onSelect: (Int) -> Unit) {
    val now = rememberNow(1_000L)
    val active = preferences.sleepTimerActive(now)
    val remainingSec = ((preferences.sleepTimerEndsAt - now) / 1000L).coerceAtLeast(0L)

    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Sleep timer", Modifier.weight(1f))
        if (active) {
            Text(
                "Stops in ${formatCountdown(remainingSec)}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.primary)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
    Spacer(Modifier.height(8.dp))
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(timerPresets, key = { it.first }) { (minutes, label) ->
            val selected = if (minutes == 0) !active else active && preferences.sleepTimerMinutes == minutes
            FilterChip(selected = selected, onClick = { onSelect(minutes) }, label = { Text(label) })
        }
    }
}

private fun formatCountdown(totalSeconds: Long): String {
    val h = totalSeconds / 3600
    val m = (totalSeconds % 3600) / 60
    val s = totalSeconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

// -------------------------------------------------------------------------------------------------
// Listening history
// -------------------------------------------------------------------------------------------------

@Composable
private fun HistoryScreen(rows: List<HistoryRow>, cover: (String?) -> String?, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text("Listening history", style = MaterialTheme.typography.titleLarge)
        }
        Text(
            "Every song you've opened. A tick means you heard at least 90% of it.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 12.dp, bottom = 8.dp),
        )
        if (rows.isEmpty()) EmptyHint("Nothing yet. Songs appear here the moment you open them.")
        LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
            items(rows, key = { it.entry.id }) { row ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Cover(cover(row.entry.coverArt), Modifier.size(46.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(row.entry.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            row.entry.artist,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            formatWhen(row.entry.openedAt),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Icon(
                            if (row.fullPlay) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                            contentDescription = if (row.fullPlay) "Full play" else "Opened only",
                            tint = if (row.fullPlay) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            if (row.fullPlay) "Full play" else "Opened",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (row.fullPlay) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

// -------------------------------------------------------------------------------------------------
// Upload sheet (the server side arrives in Phase 3)
// -------------------------------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UploadSheet(
    library: LibraryIndex?,
    status: String?,
    onSubmit: (UploadDraft) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var uri by remember { mutableStateOf<Uri?>(null) }
    var fileName by remember { mutableStateOf("") }
    var genre by remember { mutableStateOf("") }
    var artist by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { picked ->
        if (picked != null) {
            uri = picked
            fileName = context.contentResolver.query(picked, null, null, null, null)?.use { cursor ->
                val column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (column >= 0 && cursor.moveToFirst()) cursor.getString(column) else null
            } ?: "Selected song"
        }
    }

    val genres = library?.genres.orEmpty()
    val artists = if (genre.isBlank()) emptyList() else library?.artistsIn(genre).orEmpty()
    val ready = uri != null && genre.isNotBlank() && artist.isNotBlank()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Upload to server", style = MaterialTheme.typography.titleLarge)

            OutlinedButton(onClick = { picker.launch(arrayOf("audio/*")) }, modifier = Modifier.fillMaxWidth()) {
                Text(if (uri == null) "Choose a song" else "Change song")
            }
            if (uri != null) {
                Text(fileName.stripAudioExtension(), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }

            PickerField(
                label = "Genre",
                value = genre,
                options = genres,
                editable = false,
                onValue = {
                    genre = it
                    artist = ""
                },
            )
            PickerField(
                label = "Artist (pick one or type a new name)",
                value = artist,
                options = artists,
                editable = true,
                onValue = { artist = it },
            )

            Button(
                onClick = { uri?.let { onSubmit(UploadDraft(it, fileName, genre, artist.trim())) } },
                enabled = ready,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Upload") }

            if (status != null) {
                Text(
                    status,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PickerField(
    label: String,
    value: String,
    options: List<String>,
    editable: Boolean,
    onValue: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val shown = if (editable) options.filter { it.contains(value, ignoreCase = true) } else options

    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = value,
            onValueChange = {
                if (editable) {
                    onValue(it)
                    expanded = true
                }
            },
            readOnly = !editable,
            label = { Text(label) },
            singleLine = true,
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier.menuAnchor().fillMaxWidth(),
        )
        if (shown.isNotEmpty()) {
            ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                shown.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option) },
                        onClick = {
                            onValue(option)
                            expanded = false
                        },
                    )
                }
            }
        }
    }
}
