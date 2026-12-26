package com.homestream.app

import androidx.compose.runtime.SideEffect
import com.homestream.app.ui.NowMarker
import com.homestream.app.ui.aurora
import androidx.compose.ui.graphics.luminance
import androidx.compose.animation.Crossfade
import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.homestream.app.palette.CoverPalette
import com.homestream.app.palette.rememberAnimatedPalette
import com.homestream.app.ui.AddToPlaylistDialog
import com.homestream.app.ui.AnalyticsTab
import com.homestream.app.ui.AppThemes
import com.homestream.app.ui.ArtistScreen
import com.homestream.app.ui.LibraryTab
import com.homestream.app.ui.LyricsSheet
import com.homestream.app.ui.SearchTab
import com.homestream.app.ui.SongListScreen
import com.homestream.app.data.db.toSong
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.layout.Arrangement
import com.homestream.app.ui.HomeStreamTheme
import com.homestream.app.ui.HomeTab
import com.homestream.app.ui.LoginScreen
import com.homestream.app.ui.MeTab
import com.homestream.app.ui.MiniPlayer
import com.homestream.app.ui.NowPlayingScreen
import com.homestream.app.ui.PlaylistsTab
import com.homestream.app.ui.QueueSheet
import com.homestream.app.ui.SongActions
import com.homestream.app.reco.RecommendationEngine
import com.homestream.app.reco.smartPlaylists
import com.homestream.app.ui.BottomBar
import com.homestream.app.ui.SmartPlaylistsSection
import com.homestream.app.ui.WhyDialog

class MainActivity : ComponentActivity() {

    private val vm: AppViewModel by viewModels()

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* optional */ }

    /** Runs on launch and whenever the app comes back, so a new month is noticed. */
    override fun onStart() {
        super.onStart()
        vm.generateMonthlyPlaylists()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Android 13+ needs this for the playback notification / lock-screen controls.
        if (Build.VERSION.SDK_INT >= 33) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContent {
            val preferences by vm.preferences.collectAsStateWithLifecycle()
            HomeStreamTheme(AppThemes.byId(preferences.themeId)) {
                App(vm)
            }
        }
    }
}

private enum class Tab(val label: String, val icon: ImageVector) {
    Home("Home", Icons.Default.Home),
    Search("Search", Icons.Default.Search),
    Library("Library", Icons.Default.LibraryMusic),
    You("You", Icons.Default.Person),
}

@Composable
private fun App(vm: AppViewModel) {
    val colors = MaterialTheme.colorScheme
    val background = colors.background

    val playerState by vm.player.state.collectAsStateWithLifecycle()
    val preferences by vm.preferences.collectAsStateWithLifecycle()
    val listens by vm.listens.collectAsStateWithLifecycle()
    val liked by vm.liked.collectAsStateWithLifecycle()
    val likedIds by vm.likedIds.collectAsStateWithLifecycle()
    val playlists by vm.playlists.collectAsStateWithLifecycle()
    val playlistTracks by vm.playlistTracks.collectAsStateWithLifecycle()
    val historyRows by vm.historyRows.collectAsStateWithLifecycle()
    val listenedCount by vm.listenedCount.collectAsStateWithLifecycle()
    val signals by vm.signals.collectAsStateWithLifecycle()
    val pins by vm.pins.collectAsStateWithLifecycle()
    val originCounts by vm.originCounts.collectAsStateWithLifecycle()
    val impressionCount by vm.impressionCount.collectAsStateWithLifecycle()
    val bounceCount by vm.bounceCount.collectAsStateWithLifecycle()
    val fullPlayCount by vm.fullPlayCount.collectAsStateWithLifecycle()
    val hiddenCount by vm.hiddenCount.collectAsStateWithLifecycle()
    val blockedCount by vm.blockedCount.collectAsStateWithLifecycle()
    val plays by vm.plays.collectAsStateWithLifecycle()
    val dailyMixes by vm.dailyMixes.collectAsStateWithLifecycle()

    // With nothing playing, the backdrop is tinted from the chosen theme; while playing it follows the cover.
    val idlePalette = remember(colors.background, colors.primary) {
        CoverPalette(
            dominant = lerp(colors.background, colors.primary, 0.22f),
            vibrant = lerp(colors.background, colors.primary, 0.3f),
            dark = colors.background,
            accent = colors.primary,
        )
    }
    val cp = rememberAnimatedPalette(vm.palette, playerState.artworkUri, idlePalette)

    var tabIndex by rememberSaveable { mutableIntStateOf(0) }
    val tab = Tab.values()[tabIndex]
    var showQueue by remember { mutableStateOf(false) }
    var showLyrics by remember { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    val recentSearches by vm.recentSearches.collectAsStateWithLifecycle()
    val client = vm.client

    Surface(modifier = Modifier.fillMaxSize(), color = background) {
        when {
            !vm.ready -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }

            client == null -> Box(
                Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding(),
            ) {
                LoginScreen(
                    initial = vm.saved,
                    loading = vm.loading,
                    error = vm.error,
                    onLogin = vm::login,
                )
            }

            else -> {
                val library = vm.library
                val engine: RecommendationEngine = vm.engine
                val cover: (String?) -> String? = { client.coverUrl(it, 300) }
                val actions = remember(likedIds, signals.pinnedSongIds) {
                    SongActions(
                        likedIds = likedIds,
                        pinnedSongIds = signals.pinnedSongIds,
                        onToggleLike = vm::toggleLike,
                        onAddToPlaylist = vm::requestAddToPlaylist,
                        onPlayNext = vm::playNext,
                        onAddToQueue = vm::addToQueue,
                        onViewArtist = { vm.openArtist(it.artist) },
                        onTogglePin = vm::toggleSongPin,
                        onHide = vm::hideSong,
                        onBlockArtist = vm::blockArtist,
                        onWhy = { vm.whySong = it },
                    )
                }
                val artist = vm.openArtistName
                val openList = vm.openList

                // The cover-tinted wash behind every screen, fading to the app background.
                SideEffect {
                    NowMarker.id = playerState.song?.id
                    NowMarker.playing = playerState.isPlaying
                }

                val glow = if (background.luminance() > 0.5f) 0.12f else 0.45f
                Box(Modifier.fillMaxSize().aurora(background, cp.vibrant, MaterialTheme.colorScheme.primary, glow)) {
                    Column(Modifier.fillMaxSize().statusBarsPadding()) {
                        if (vm.offline) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "Offline. You can browse, but playing needs your server.",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = vm::reconnect) { Text("Retry") }
                            }
                        }
                        Box(Modifier.weight(1f)) {
                            if (artist != null) {
                                ArtistScreen(
                                    artist = artist,
                                    songs = library?.tracksByArtist(artist).orEmpty(),
                                    actions = actions,
                                    cover = cover,
                                    onBack = vm::closeArtist,
                                    onPlayList = vm::playList,
                                )
                            } else if (openList != null) {
                                SongListScreen(
                                    list = openList,
                                    actions = actions,
                                    cover = cover,
                                    onBack = vm::closeList,
                                    onPlayList = vm::playList,
                                )
                            } else {
                                Crossfade(targetState = tab, label = "tab") { current -> when (current) {
                                    Tab.Home -> HomeTab(
                                        engine = engine,
                                        events = listens,
                                        libraryGenres = library?.genres.orEmpty(),
                                        liked = liked,
                                        actions = actions,
                                        cover = cover,
                                        onPlaySingle = vm::playSingle,
                                        onPlayList = vm::playList,
                                        library = library,
                                        signals = signals,
                                        pins = pins,
                                        history = historyRows,
                                        originCounts = originCounts,
                                        onRadio = vm::playRadio,
                                        onArtistRadio = vm::playArtistRadio,
                                        onTogglePin = vm::togglePinItem,
                                        onSeen = { shelf, ids -> vm.logImpressions("home", shelf, ids) },
                                        dailyMixes = dailyMixes,
                                        nowPlaying = playerState.song,
                                        onOpenPlayer = { vm.showNowPlaying = true },
                                    )

                                    Tab.Search -> SearchTab(
                                        library = library,
                                        recent = recentSearches,
                                        actions = actions,
                                        cover = cover,
                                        onPlaySingle = vm::playSingle,
                                        onArtist = vm::openArtist,
                                        onOpen = vm::open,
                                        onRemember = vm::rememberSearch,
                                        onClearRecent = vm::clearSearches,
                                        onShuffleAll = vm::shuffleAll,
                                        onSurprise = vm::surpriseMe,
                                    )

                                    Tab.Library -> LibraryTab(
                                        library = library,
                                        liked = liked.map { it.toSong() },
                                        playCounts = listens.groupingBy { it.songId }.eachCount(),
                                        actions = actions,
                                        cover = cover,
                                        onPlayList = vm::playList,
                                        onArtist = vm::openArtist,
                                        onOpen = vm::open,
                                        playlists = {
                                            PlaylistsTab(
                                                engine = engine,
                                                events = listens,
                                                playlists = playlists,
                                                tracksByPlaylist = playlistTracks,
                                                cover = cover,
                                                onPlayList = vm::playList,
                                                onCreate = vm::createPlaylist,
                                                onRename = vm::renamePlaylist,
                                                onDelete = vm::deletePlaylist,
                                                onRemoveTrack = vm::removePlaylistTrack,
                                                onMove = vm::movePlaylistTrack,
                                            )
                                        },
                                        smart = {
                                            val smart = remember(library, listens, likedIds, signals) {
                                                engine.smartPlaylists(
                                                    library?.songs.orEmpty(), likedIds, listens, signals,
                                                    System.currentTimeMillis(),
                                                )
                                            }
                                            SmartPlaylistsSection(smart, actions, cover, vm::playList)
                                        },
                                    )

                                    Tab.You -> Column(Modifier.fillMaxSize()) {
                                        Row(
                                            Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            FilterChip(
                                                selected = !showSettings,
                                                onClick = { showSettings = false },
                                                label = { Text("Your stats") },
                                            )
                                            FilterChip(
                                                selected = showSettings,
                                                onClick = { showSettings = true },
                                                label = { Text("Settings") },
                                            )
                                        }
                                        Box(Modifier.weight(1f)) {
                                            if (!showSettings) {
                                                AnalyticsTab(
                                                    allPlays = vm.plays.collectAsStateWithLifecycle().value,
                                                    engine = engine,
                                                    events = listens,
                                                    libraryGenres = library?.genres.orEmpty(),
                                                    accent = colors.primary,
                                                    plays = plays,
                                                    cover = cover,
                                                    listensBetween = vm::listensBetween,
                                                    library = library,
                                                    onPlayList = vm::playList,
                                                    monthStatus = vm.monthStatus,
                                                    onSaveMonth = vm::saveMonthlyTop,
                                                )
                                            } else {
                                                MeTab(
                                                    preferences = preferences,
                                                    library = library,
                                                    syncing = vm.librarySyncing,
                                                    uploadStatus = vm.uploadStatus,
                                                    historyRows = historyRows,
                                                    serverUrl = vm.saved?.server,
                                                    latencyMs = vm.latencyMs,
                                                    listenedCount = listenedCount,
                                                    likedCount = liked.size,
                                                    impressionCount = impressionCount,
                                                    bounceCount = bounceCount,
                                                    fullPlayCount = fullPlayCount,
                                                    hiddenCount = hiddenCount,
                                                    blockedCount = blockedCount,
                                                    onResetHiddenBlocked = vm::resetHiddenAndBlocked,
                                                    cover = cover,
                                                    onTheme = vm::setTheme,
                                                    onAutoplay = vm::setAutoplayNext,
                                                    onSleepTimer = vm::setSleepTimer,
                                                    onUpload = vm::submitUpload,
                                                    onClearUploadStatus = vm::clearUploadStatus,
                                                    onMeasure = vm::measureLatency,
                                                    onWipe = vm::wipeLocalData,
                                                    onSignOut = vm::signOut,
                                                    onVariety = vm::setVariety,
                                                    onFade = vm::setFadeSeconds,
                                                    onLevelVolume = vm::setLevelVolume,
                                                    onEqualizer = vm::setEqualizer,
                                                )
                                            }
                                        }
                                    }
                                } }
                            }
                        }

                        if (playerState.hasMedia) {
                            MiniPlayer(
                                state = playerState,
                                cp = cp,
                                position = vm.player::position,
                                onToggle = vm.player::toggle,
                                onNext = vm.player::next,
                                onPrevious = vm.player::previous,
                                onExpand = { vm.showNowPlaying = true },
                            )
                        }

                        BottomBar(
                            items = Tab.values().map { it.label to it.icon },
                            selected = tabIndex,
                            onSelect = { index ->
                                vm.closeArtist()
                                vm.closeList()
                                tabIndex = index
                            },
                        )
                    }

                    // Registered after the tabs so these take priority over a tab's own back handling.
                    BackHandler(enabled = openList != null) { vm.closeList() }
                    BackHandler(enabled = artist != null) { vm.closeArtist() }
                    BackHandler(enabled = vm.showNowPlaying) { vm.showNowPlaying = false }

                    AnimatedVisibility(
                        visible = vm.showNowPlaying,
                        enter = slideInVertically(
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                            initialOffsetY = { it },
                        ) + fadeIn(),
                        exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                    ) {
                        HomeStreamTheme(AppThemes.all.first()) { NowPlayingScreen(
                            state = playerState,
                            cp = cp,
                            liked = playerState.song?.id in likedIds,
                            position = vm.player::position,
                            onSeek = vm.player::seekTo,
                            onToggle = vm.player::toggle,
                            onNext = vm.player::next,
                            onPrevious = vm.player::previous,
                            onLike = { playerState.song?.let(vm::toggleLike) },
                            onClose = { vm.showNowPlaying = false },
                            onRepeat = vm.player::cycleRepeat,
                            onQueue = { showQueue = true },
                            onLyrics = { showLyrics = true },
                            onWhy = { playerState.song?.let { vm.whySong = it } },
                            onSpeed = vm.player::setSpeed,
                        ) }
                    }
                }

                if (showQueue && playerState.hasMedia) {
                    QueueSheet(
                        queue = playerState.queue,
                        currentIndex = playerState.queueIndex,
                        onJump = vm.player::jumpTo,
                        onMove = vm.player::moveInQueue,
                        onRemove = vm.player::removeFromQueue,
                        onShuffle = vm.player::shuffleUpNext,
                        onDismiss = { showQueue = false },
                    )
                }

                val lyricsFor = playerState.song?.id
                if (showLyrics && vm.showNowPlaying && lyricsFor != null) {
                    LyricsSheet(
                        songId = lyricsFor,
                        load = vm::lyrics,
                        position = vm.player::position,
                        onSeek = vm.player::seekTo,
                        onDismiss = { showLyrics = false },
                    )
                }

                vm.whySong?.let { song ->
                    WhyDialog(song.title, remember(song.id) { vm.reasons(song) }) { vm.whySong = null }
                }

                vm.playlistPickerSong?.let { song ->
                    AddToPlaylistDialog(
                        song = song,
                        playlists = playlists,
                        onPick = { vm.addToPlaylist(it, song) },
                        onCreate = { vm.createPlaylistAndAdd(it, song) },
                        onDismiss = vm::dismissPlaylistPicker,
                    )
                }
            }
        }
    }
}
