package com.homestream.app.ui

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.Canvas
import androidx.compose.ui.draw.clip
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.homestream.app.palette.CoverPalette
import com.homestream.app.playback.PlayerUiState
import kotlinx.coroutines.delay

private val OnTint = Color.White
private val OnTintMuted = Color.White.copy(alpha = 0.7f)

/** Floating card tinted with the current cover. Swipe sideways to skip, or up to open. */
@Composable
fun MiniPlayer(
    state: PlayerUiState,
    cp: CoverPalette,
    position: () -> Long,
    onToggle: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onExpand: () -> Unit,
) {
    var pos by remember { mutableLongStateOf(0L) }
    LaunchedEffect(state.song?.id, state.isPlaying) {
        while (true) {
            pos = position()
            delay(500)
        }
    }
    val next by rememberUpdatedState(onNext)
    val previous by rememberUpdatedState(onPrevious)
    val expand by rememberUpdatedState(onExpand)
    val shape = RoundedCornerShape(10.dp)

    Surface(color = Color.Transparent, contentColor = OnTint) {
        Column(
            Modifier
                .padding(horizontal = 10.dp)
                .fillMaxWidth()
                .shadow(14.dp, shape)
                .clip(shape)
                .background(Brush.horizontalGradient(listOf(cp.dominant, cp.dark)))
                .border(1.5.dp, Brush.linearGradient(listOf(cp.accent, Color.Transparent, cp.vibrant)), shape)
                .pointerInput(Unit) {
                    var dragged = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { dragged = 0f },
                        onDragEnd = {
                            if (dragged < -60.dp.toPx()) next()
                            if (dragged > 60.dp.toPx()) previous()
                        },
                    ) { _, amount -> dragged += amount }
                }
                .pointerInput(Unit) {
                    var dragged = 0f
                    detectVerticalDragGestures(
                        onDragStart = { dragged = 0f },
                        onDragEnd = { if (dragged < -30.dp.toPx()) expand() },
                    ) { _, amount -> dragged += amount }
                }
                .clickable(onClick = onExpand),
        ) {
            Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Cover(state.artworkUri, Modifier.size(46.dp), RoundedCornerShape(10.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        state.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleSmall,
                        color = OnTint,
                    )
                    Text(
                        state.error ?: state.artist,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                        color = OnTintMuted,
                    )
                }
                if (state.isPlaying) EqBars(true, cp.accent, Modifier.padding(end = 8.dp).size(18.dp))
                IconButton(onClick = onToggle, modifier = Modifier.background(cp.accent, CircleShape)) {
                    Icon(
                        if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (state.isPlaying) "Pause" else "Play",
                        tint = if (cp.accent.luminance() > 0.4f) Color.Black else Color.White,
                    )
                }
                IconButton(onClick = onNext) {
                    Icon(Icons.Default.SkipNext, contentDescription = "Next", tint = OnTint)
                }
            }
            LinearProgressIndicator(
                progress = { if (state.durationMs > 0) (pos.toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 4.dp).height(2.dp),
                color = cp.accent,
                trackColor = Color.White.copy(alpha = 0.15f),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NowPlayingScreen(
    state: PlayerUiState,
    cp: CoverPalette,
    liked: Boolean,
    position: () -> Long,
    onSeek: (Long) -> Unit,
    onToggle: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onLike: () -> Unit,
    onClose: () -> Unit,
    onRepeat: () -> Unit,
    onQueue: () -> Unit,
    onLyrics: () -> Unit,
    onWhy: () -> Unit,
    onSpeed: (Float) -> Unit,
) {
    var style by rememberSaveable { mutableIntStateOf(0) }
    var burst by remember { mutableIntStateOf(0) }
    val heart by rememberUpdatedState { if (!liked) onLike(); burst++ }
    val next by rememberUpdatedState(onNext)
    val previous by rememberUpdatedState(onPrevious)
    val close by rememberUpdatedState(onClose)
    var pos by remember { mutableLongStateOf(0L) }
    var dragging by remember { mutableStateOf<Float?>(null) }
    val haptic = LocalHapticFeedback.current

    // The player doesn't push position updates, so poll twice a second while this screen is open.
    LaunchedEffect(Unit) {
        while (true) {
            pos = position()
            delay(500)
        }
    }

    // The cover eases back when paused and springs forward when playing.
    val coverScale by animateFloatAsState(
        targetValue = if (state.isPlaying) 1f else 0.9f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "coverScale",
    )

    Surface(Modifier.fillMaxSize(), color = Color.Transparent, contentColor = OnTint) {
        Box(
            Modifier
                .fillMaxSize()
                .aurora(Color.Black, cp.vibrant, cp.dominant, 0.65f)
                // Swipe down anywhere to close.
                .pointerInput(Unit) {
                    var dragged = 0f
                    detectVerticalDragGestures(
                        onDragStart = { dragged = 0f },
                        onDragEnd = { if (dragged > 120.dp.toPx()) close() },
                    ) { _, amount -> dragged += amount }
                },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose) {
                        Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Close", tint = OnTint)
                    }
                    Text(
                        "NOW PLAYING",
                        style = MaterialTheme.typography.labelMedium,
                        color = OnTintMuted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(48.dp))
                }

                // The cover takes whatever height is left, so short screens don't get cut off.
                Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier
                            .aspectRatio(1f)
                            // Swipe the cover to skip: left for next, right for previous.
                            .pointerInput(Unit) {
                                var dragged = 0f
                                detectHorizontalDragGestures(
                                    onDragStart = { dragged = 0f },
                                    onDragEnd = {
                                        if (dragged < -80.dp.toPx()) next()
                                        if (dragged > 80.dp.toPx()) previous()
                                    },
                                ) { _, amount -> dragged += amount }
                            }
                            .pointerInput(Unit) { detectTapGestures(onDoubleTap = { heart() }) }
                            .graphicsLayer {
                                scaleX = coverScale
                                scaleY = coverScale
                            }
                            .halo(cp.vibrant, state.isPlaying)
                            .shadow(
                                elevation = 32.dp,
                                shape = RoundedCornerShape(10.dp),
                                ambientColor = cp.vibrant,
                                spotColor = cp.vibrant,
                            ),
                    ) {
                        AnimatedContent(
                            targetState = state.artworkUri,
                            transitionSpec = {
                                (fadeIn(tween(350)) + scaleIn(tween(350), initialScale = 0.94f)) togetherWith fadeOut(tween(250))
                            },
                            label = "cover",
                        ) { art -> Cover(art, Modifier.fillMaxSize(), RoundedCornerShape(10.dp)) }
                        HeartBurst(burst, cp.accent, Modifier.align(Alignment.Center))
                    }
                }

                EqBars(state.isPlaying, cp.accent, Modifier.fillMaxWidth().height(64.dp).padding(bottom = 8.dp).clickable { style = (style + 1) % 3 }, bars = 32, style = style)

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            state.title,
                            style = MaterialTheme.typography.headlineSmall,
                            maxLines = 1,
                            color = OnTint,
                            modifier = Modifier.basicMarquee(),
                        )
                        Text(
                            state.artist,
                            color = OnTintMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onLike()
                    }) {
                        Icon(
                            if (liked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = if (liked) "Unlike" else "Like",
                            tint = if (liked) cp.accent else OnTint,
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))

                Box(contentAlignment = Alignment.Center) {
                    // Decorative bars, shaped by the title. The invisible slider on top handles seeking.
                    Canvas(Modifier.fillMaxWidth().height(44.dp)) {
                        val played = (dragging ?: pos.toFloat()) / state.durationMs.coerceAtLeast(1L)
                        val random = kotlin.random.Random(state.title.hashCode())
                        val step = size.width / 56
                        repeat(56) { n ->
                            val h = size.height * (0.25f + 0.75f * random.nextFloat())
                            drawRoundRect(
                                color = if (n / 56f < played) cp.accent else Color.White.copy(alpha = 0.25f),
                                topLeft = androidx.compose.ui.geometry.Offset(n * step, (size.height - h) / 2),
                                size = androidx.compose.ui.geometry.Size(step * 0.6f, h),
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(step),
                            )
                        }
                    }
                Slider(
                    value = dragging ?: pos.toFloat(),
                    onValueChange = { dragging = it },
                    onValueChangeFinished = {
                        dragging?.let { onSeek(it.toLong()) }
                        dragging = null
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    },
                    valueRange = 0f..state.durationMs.coerceAtLeast(1L).toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = Color.Transparent,
                        activeTrackColor = Color.Transparent,
                        inactiveTrackColor = Color.Transparent,
                    ),
                )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(fmt(dragging?.toLong() ?: pos), style = MaterialTheme.typography.bodySmall, color = OnTintMuted)
                    Text(fmt(state.durationMs), style = MaterialTheme.typography.bodySmall, color = OnTintMuted)
                }
                Spacer(Modifier.height(8.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    IconButton(onClick = onPrevious, modifier = Modifier.size(56.dp)) {
                        Icon(
                            Icons.Default.SkipPrevious,
                            contentDescription = "Previous",
                            tint = OnTint,
                            modifier = Modifier.size(36.dp),
                        )
                    }
                    FilledIconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggle()
                        },
                        modifier = Modifier.size(72.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = cp.accent,
                            contentColor = Color.Black,
                        ),
                    ) {
                        Icon(
                            if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (state.isPlaying) "Pause" else "Play",
                            modifier = Modifier.size(40.dp),
                        )
                    }
                    IconButton(onClick = onNext, modifier = Modifier.size(56.dp)) {
                        Icon(
                            Icons.Default.SkipNext,
                            contentDescription = "Next",
                            tint = OnTint,
                            modifier = Modifier.size(36.dp),
                        )
                    }
                }
                ExtrasRow(state.title, state.artist, onSpeed) {
                    MoreControls(state, cp.accent, position, onSeek, onToggle, onNext, onPrevious)
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.08f)),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onLyrics) { Text("Lyrics", color = OnTint) }
                    TextButton(onClick = onWhy) { Text("Why this?", color = OnTint) }
                    IconButton(onClick = onQueue) {
                        Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = "Queue", tint = OnTint)
                    }
    IconButton(onClick = onRepeat) {
                        Icon(
                            if (state.repeatMode == Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                            contentDescription = when (state.repeatMode) {
                                Player.REPEAT_MODE_ONE -> "Repeating this song"
                                Player.REPEAT_MODE_ALL -> "Repeating the queue"
                                else -> "Repeat off"
                            },
                            tint = if (state.repeatMode == Player.REPEAT_MODE_OFF) OnTintMuted else cp.accent,
                        )
                    }
                }
                state.error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = OnTint) }
            }
        }
    }
}
