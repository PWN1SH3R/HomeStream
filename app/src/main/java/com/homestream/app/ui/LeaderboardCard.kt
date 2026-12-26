package com.homestream.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.homestream.app.reco.BoardMode

/** Top half of the leaderboard card: the Weekly | Monthly switch and the period being shown. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LeaderboardHeader(
    mode: BoardMode,
    onMode: (BoardMode) -> Unit,
    label: String,
    back: Int,
    canGoBack: Boolean,
    onBack: (Int) -> Unit,
    status: String?,
    onSaveMonth: () -> Unit,
    canSave: Boolean,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
            .padding(16.dp),
    ) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            BoardMode.values().forEachIndexed { i, item ->
                SegmentedButton(
                    selected = item == mode,
                    onClick = { onMode(item) },
                    shape = SegmentedButtonDefaults.itemShape(index = i, count = BoardMode.values().size),
                ) { Text(item.label) }
            }
        }
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onBack(back + 1) }, enabled = canGoBack) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Earlier")
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    "Top ${mode.size} songs by full plays",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = { onBack(back - 1) }, enabled = back > 0) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Later")
            }
        }
        if (mode == BoardMode.MONTHLY) {
            OutlinedButton(
                onClick = onSaveMonth,
                enabled = canSave,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) { Text("Save Monthly Top 50") }
            status?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

@Composable
fun LeaderboardRow(
    rank: Int,
    title: String,
    artist: String,
    coverUrl: String?,
    plays: Int,
    activeDays: Int,
    percent: Int,
    onClick: () -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    val fraction by animateFloatAsState((percent / 100f).coerceIn(0.02f, 1f), label = "bar")
    Row(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "#$rank",
            Modifier.width(38.dp),
            fontWeight = FontWeight.Bold,
            color = if (rank <= 3) accent else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Cover(coverUrl, Modifier.size(46.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
            Text(
                "$artist \u00b7 $plays ${if (plays == 1) "play" else "plays"} \u00b7 ${activeDays}d",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Box(
                Modifier
                    .padding(top = 5.dp)
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(fraction)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(50))
                        .background(accent),
                )
            }
        }
        Text("$percent%", Modifier.width(54.dp), textAlign = TextAlign.End, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun LeaderboardFooter() {
    Box(
        Modifier
            .fillMaxWidth()
            .height(16.dp)
            .clip(RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)),
    )
}
