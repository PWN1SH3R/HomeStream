package com.homestream.app

import com.homestream.app.data.MonthlyPlaylistGenerator
import java.time.YearMonth
import kotlinx.coroutines.withContext
import com.homestream.app.data.CoverPrefetcher
import kotlinx.coroutines.Job
import android.app.Application
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.homestream.app.data.Credentials
import com.homestream.app.data.LibraryCache
import com.homestream.app.data.LibraryIndex
import com.homestream.app.data.Lyrics
import com.homestream.app.data.SongList
import com.homestream.app.data.db.SearchHistory
import com.homestream.app.data.ServerRejected
import com.homestream.app.data.SettingsStore
import com.homestream.app.data.Song
import com.homestream.app.data.SubsonicClient
import com.homestream.app.data.UploadDraft
import com.homestream.app.data.db.FeedbackEvent
import com.homestream.app.data.db.HomeDb
import com.homestream.app.data.db.Impression
import com.homestream.app.data.db.PinnedItem
import com.homestream.app.data.db.PlaylistRepository
import com.homestream.app.data.db.toLiked
import com.homestream.app.data.db.toPinned
import com.homestream.app.data.stripAudioExtension
import com.homestream.app.palette.PaletteSyncEngine
import com.homestream.app.playback.PlayerController
import com.homestream.app.playback.QueueKind
import com.homestream.app.prefs.UserPreferences
import com.homestream.app.prefs.UserPreferencesStore
import com.homestream.app.reco.HistoryMatcher
import com.homestream.app.reco.RecommendationEngine
import com.homestream.app.reco.Signals
import com.homestream.app.reco.SongStat
import com.homestream.app.reco.recommend
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.scan
import androidx.compose.runtime.snapshotFlow
import com.homestream.app.reco.DailyMix
import com.homestream.app.reco.dailyMixes
import com.homestream.app.reco.reasonsFor
import java.time.LocalDate
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val settings = SettingsStore(app)
    private val db = HomeDb.get(app)
    private val libraryCache = LibraryCache(app)
    private val prefsStore = UserPreferencesStore(app)

    val player = PlayerController(app)
    val palette = PaletteSyncEngine(app)
    val engine = RecommendationEngine()
    private val playlistRepo = PlaylistRepository(db)

    private fun <T> Flow<T>.state(initial: T) =
        stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)

    // Everything below lives only on this phone.
    val preferences = prefsStore.preferences.stateIn(viewModelScope, SharingStarted.Eagerly, UserPreferences())
    val listens = db.listens().allFlow().state(emptyList())
    val liked = db.liked().all().state(emptyList())
    val likedIds = liked.map { list -> list.map { it.songId }.toSet() }.state(emptySet())
    val playlists = playlistRepo.playlists().state(emptyList())
    val playlistTracks = playlistRepo.allTracks().map { list -> list.groupBy { it.playlistId } }.state(emptyMap())
    val historyRows = combine(db.history().recent(500), db.listens().allFlow()) { history, listens ->
        HistoryMatcher.match(history, listens)
    }.state(emptyList())
    val listenedCount = db.playEvents().count().state(0)
    val plays = db.playEvents().all().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private var prefetchJob: Job? = null
    private val monthly = MonthlyPlaylistGenerator(db, playlistRepo, prefsStore)

    var monthStatus by mutableStateOf<String?>(null)
        private set

    fun listensBetween(from: Long, until: Long) = db.listens().between(from, until)

    /** Makes the Top 50 playlist for any finished month that doesn't have one yet. */
    fun generateMonthlyPlaylists() {
        viewModelScope.launch(Dispatchers.IO) {
            // A failure here (say, a full disk) is retried on the next launch.
            runCatching { monthly.run() }
        }
    }

    fun saveMonthlyTop(month: YearMonth) {
        viewModelScope.launch {
            monthStatus = runCatching { withContext(Dispatchers.IO) { monthly.save(month) } }
                .getOrDefault("Couldn't save the playlist. Try again.")
        }
    }

    val recentSearches = db.searches().recent(8).map { list -> list.map { it.query } }.state(emptyList())

    fun rememberSearch(query: String) {
        val text = query.trim()
        if (text.length < 2) return
        viewModelScope.launch(Dispatchers.IO) {
            db.searches().upsert(SearchHistory(query = text, lastUsed = System.currentTimeMillis()))
        }
    }

    fun clearSearches() {
        viewModelScope.launch(Dispatchers.IO) { db.searches().clear() }
    }

    suspend fun lyrics(songId: String): Lyrics? = client?.lyrics(songId)

    /** Album or genre page currently open, or null. */
    var openList by mutableStateOf<SongList?>(null)
        private set

    fun open(list: SongList) {
        openList = list
    }

    fun closeList() {
        openList = null
    }

    // Signals for the recommendation funnel. Eagerly shared so background autoplay sees fresh data.
    val pins = db.pins().all().state(emptyList())
    private val hiddenIds = db.feedback().hiddenIds()
    private val blockedArtists = db.feedback().blockedArtists()
    val hiddenCount = hiddenIds.map { it.size }.state(0)
    val blockedCount = blockedArtists.map { it.size }.state(0)
    val signals = combine(
        likedIds,
        pins,
        hiddenIds,
        blockedArtists,
        db.metrics().perSong(),
    ) { likedSet, pinned, hidden, blocked, stats ->
        Signals(
            likedIds = likedSet,
            pinnedSongIds = pinned.filter { it.kind == "song" }.mapNotNull { it.songId }.toSet(),
            hiddenIds = hidden.toSet(),
            blockedArtists = blocked.toSet(),
            songStats = stats.associate { it.songId to SongStat(it.plays, it.bounces, it.avgCompletion) },
        )
    }.combine(plays) { base, events ->
        val since = System.currentTimeMillis() - 24L * 60 * 60 * 1000
        base.copy(recentlySkipped = events.filter { it.skippedEarly && it.startedAt >= since }.map { it.songId }.toSet())
    }.combine(preferences) { base, prefs ->
        base.copy(exploreRate = when (prefs.variety) { 0 -> 0.03; 2 -> 0.25; else -> 0.08 })
    }.stateIn(viewModelScope, SharingStarted.Eagerly, Signals())
    val originCounts = db.metrics().origins().map { rows -> rows.associate { it.origin to it.n } }.state(emptyMap())
    val impressionCount = db.impressions().count().state(0)
    val bounceCount = db.metrics().bounceCount().state(0)
    val fullPlayCount = db.listens().count().state(0)

    /** Impressions already written this session, so scrolling back and forth doesn't log them twice. */
    private val seenImpressions = HashSet<String>()

    /** False until we've checked for a saved login, so the login form doesn't flash. */
    var ready by mutableStateOf(false)
        private set

    var loading by mutableStateOf(false)
        private set

    var error by mutableStateOf<String?>(null)
        private set

    var saved by mutableStateOf<Credentials?>(null)
        private set

    var client by mutableStateOf<SubsonicClient?>(null)
        private set

    /** The synced library, grouped by the real Genre/Artist folder structure. */
    var library by mutableStateOf<LibraryIndex?>(null)
        private set

    var librarySyncing by mutableStateOf(false)
        private set

    /** True when the server couldn't be reached and the saved library is being shown. */
    var offline by mutableStateOf(false)
        private set

    var latencyMs by mutableStateOf<Long?>(null)
        private set

    var showNowPlaying by mutableStateOf(false)

    /** Artist whose page is open (reached from "View artist"), or null. */
    var openArtistName by mutableStateOf<String?>(null)
        private set

    /** Song waiting to be added to a playlist (drives the picker dialog), or null. */
    var playlistPickerSong by mutableStateOf<Song?>(null)
        private set

    var uploadStatus by mutableStateOf<String?>(null)
        private set

    init {
        viewModelScope.launch(Dispatchers.IO) {
            db.impressions().pruneBefore(System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000)
        }
        player.onQueueLow = ::radioAfter
        viewModelScope.launch {
            preferences.collect {
                player.autoplayEnabled = it.autoplayNext
                player.extendIfNeeded(client)
            }
        }
        viewModelScope.launch {
            val stored = settings.credentials.first()
            if (stored != null) {
                saved = stored
                // Open straight into the saved library, then talk to the server.
                val c = runCatching { SubsonicClient(stored.server, stored.user, stored.password) }.getOrNull()
                if (c != null) {
                    library = libraryCache.load()?.let { LibraryIndex(it) }
                    client = c
                    reconnect()
                }
            }
            ready = true
        }
    }

    // -----------------------------------------------------------------------------------------
    // Connection and library
    // -----------------------------------------------------------------------------------------

    fun login(server: String, user: String, password: String) {
        viewModelScope.launch { connect(Credentials(server.trim(), user.trim(), password)) }
    }

    private suspend fun connect(credentials: Credentials) {
        loading = true
        error = null
        try {
            val next = SubsonicClient(credentials.server, credentials.user, credentials.password)
            next.ping()
            val previous = saved
            if (previous != null && (previous.server != credentials.server || previous.user != credentials.user)) {
                library = null // a different account: don't show the old one's songs
                libraryCache.clear()
            }
            settings.save(credentials)
            saved = credentials
            client = next
            offline = false
            syncLibrary(next)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: "Couldn't reach the server"
        } finally {
            loading = false
        }
    }

    /** Checks the server again. A refused login goes back to the sign-in screen. */
    fun reconnect() {
        val c = client ?: return
        val credentials = saved ?: return
        viewModelScope.launch {
            try {
                c.ping()
                if (client !== c) return@launch
                offline = false
                settings.save(credentials) // also encrypts a password saved by an older version
                syncLibrary(c)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ServerRejected) {
                if (client === c) {
                    error = e.message
                    client = null
                }
            } catch (_: Exception) {
                if (client === c) offline = true
            }
        }
    }

    /** Reads every song once (in the background) and groups it by the folder structure. */
    fun syncLibrary(c: SubsonicClient? = client) {
        val active = c ?: return
        viewModelScope.launch {
            librarySyncing = true
            try {
                val songs = active.allSongs()
                if (client === active) {
                    library = LibraryIndex(songs)
                    offline = false
                    libraryCache.save(songs)
                    generateMonthlyPlaylists()
                    prefetchJob?.cancel()
                    prefetchJob = viewModelScope.launch { CoverPrefetcher.run(getApplication(), songs, active) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (client === active) offline = true // keep whatever we already have
            } finally {
                librarySyncing = false
            }
        }
    }

    fun measureLatency() {
        val c = client ?: return
        viewModelScope.launch {
            latencyMs = runCatching {
                val start = SystemClock.elapsedRealtime()
                c.ping()
                SystemClock.elapsedRealtime() - start
            }.getOrNull()
        }
    }

    // -----------------------------------------------------------------------------------------
    // Playback
    // -----------------------------------------------------------------------------------------

    /** Fills in details (such as loudness tags) that saved history and playlists don't keep. */
    private fun full(songs: List<Song>): List<Song> {
        val byId = libraryById
        return songs.map { byId[it.id] ?: it }
    }

    private val libraryById: Map<String, Song>
        get() {
            val current = library
            if (current !== indexedLibrary) {
                indexedLibrary = current
                indexed = current?.songs.orEmpty().associateBy { it.id }
            }
            return indexed
        }
    private var indexedLibrary: LibraryIndex? = null
    private var indexed: Map<String, Song> = emptyMap()

    private fun play(songs: List<Song>, index: Int, kind: QueueKind) {
        client?.let { player.play(full(songs), index, it, kind) }
    }

    /** Plays a fixed list (Mix, playlist, Liked, artist) in order. */
    fun playList(songs: List<Song>, index: Int) = play(songs, index, QueueKind.LIST)

    /** Plays one song picked on its own. Radio follows it. */
    fun playSingle(song: Song) = play(listOf(song), 0, QueueKind.SINGLE)

    fun addToQueue(song: Song) {
        client?.let { player.addToQueue(full(listOf(song)).first(), it) }
    }

    fun playNext(song: Song) {
        client?.let { player.playNext(full(listOf(song)).first(), it) }
    }

    /** Endless radio: the songs that follow once the queue reaches its last one. */
    private fun radioAfter(lastId: String): List<Song> {
        val pool = library?.songs.orEmpty()
        val now = System.currentTimeMillis()
        val queued = player.state.value.queue.takeLast(50).map { it.id }
        val recent = (historyRows.value.take(20).map { it.entry.songId } + queued + lastId).toSet()
        val seed = libraryById[lastId]
        val picks = engine.recommend(pool, listens.value, signals.value, now, 10, seed = seed, recentIds = recent)
            .map { it.song }
        if (picks.isNotEmpty()) return picks
        // Little or no history yet: anything allowed that hasn't just played.
        return pool.filter { signals.value.allows(it) && it.id !in recent }.shuffled().take(10)
    }

    /** Up to 300 songs from the whole library in random order, leaving out hidden ones. */
    fun shuffleAll() {
        val songs = library?.songs.orEmpty().filter { signals.value.allows(it) }.shuffled().take(300)
        if (songs.isNotEmpty()) playList(songs, 0)
    }

    /** Starts a radio from a random favourite, or from any song when there are none yet. */
    fun surpriseMe() {
        val songs = library?.songs.orEmpty().filter { signals.value.allows(it) }
        val favourites = songs.filter { it.id in likedIds.value }
        (favourites.ifEmpty { songs }).randomOrNull()?.let(::playRadio)
    }

    /** A radio queue seeded by [seed]: the song itself, then 30 picks from the local funnel. */
    fun playRadio(seed: Song) {
        val c = client ?: return
        val recs = engine.recommend(
            library?.songs.orEmpty(), listens.value, signals.value, System.currentTimeMillis(), 30, seed = seed,
        ).map { it.song }
        player.play(listOf(seed) + recs, 0, c, QueueKind.RADIO)
    }

    /** An artist radio: their most-played track first, then picks leaning on that artist and similar ones. */
    fun playArtistRadio(artist: String) {
        val c = client ?: return
        val lib = library ?: return
        val own = lib.tracksByArtist(artist).filter { signals.value.allows(it) }
        if (own.isEmpty()) return
        val plays = listens.value.filter { it.artist == artist }.groupingBy { it.songId }.eachCount()
        val seed = own.maxByOrNull { plays[it.id] ?: 0 } ?: own.first()
        val recs = engine.recommend(
            lib.songs, listens.value, signals.value, System.currentTimeMillis(), 30,
            seed = seed, seedArtist = artist,
        ).map { it.song }
        player.play(listOf(seed) + recs, 0, c, QueueKind.RADIO)
    }

    // -----------------------------------------------------------------------------------------
    // Signals: impressions and explicit feedback (all stored on this phone)
    // -----------------------------------------------------------------------------------------

    /** Records that these items were shown on a shelf, in order. Repeats within a session are skipped. */
    fun logImpressions(surface: String, shelf: String, ids: List<String>) {
        val now = System.currentTimeMillis()
        val fresh = ids.mapIndexedNotNull { index, id ->
            if (seenImpressions.add("$surface|$shelf|$id")) Impression(
                itemId = id, surface = surface, shelfName = shelf, position = index, timestamp = now,
            ) else null
        }
        if (fresh.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) { db.impressions().insertAll(fresh) }
    }

    private fun feedback(type: String, song: Song? = null, artist: String? = song?.artist, genre: String? = song?.genre) {
        val event = FeedbackEvent(
            type = type, songId = song?.id, artist = artist, genre = genre, timestamp = System.currentTimeMillis(),
        )
        viewModelScope.launch(Dispatchers.IO) { db.feedback().insert(event) }
    }

    fun hideSong(song: Song) = feedback("hide", song)

    fun blockArtist(song: Song) = feedback("block_artist", song)

    fun resetHiddenAndBlocked() {
        viewModelScope.launch(Dispatchers.IO) { db.feedback().clearHiddenAndBlocked() }
    }

    fun toggleSongPin(song: Song) = togglePinItem(song.toPinned(System.currentTimeMillis()))

    /** Pins the item to Speed Dial, or unpins it if it is already there. */
    fun togglePinItem(item: PinnedItem) {
        val exists = pins.value.any { it.itemKey == item.itemKey }
        viewModelScope.launch(Dispatchers.IO) {
            if (exists) db.pins().delete(item.itemKey) else db.pins().upsert(item)
            db.feedback().insert(
                FeedbackEvent(
                    type = if (exists) "unpin" else "pin",
                    songId = item.songId,
                    artist = if (item.kind == "artist") item.title else item.subtitle,
                    genre = item.genre,
                    timestamp = System.currentTimeMillis(),
                ),
            )
        }
    }

    fun toggleLike(song: Song) {
        viewModelScope.launch(Dispatchers.IO) {
            val dao = db.liked()
            val wasLiked = dao.isLiked(song.id)
            if (wasLiked) dao.delete(song.id) else dao.insert(song.toLiked(System.currentTimeMillis()))
            db.feedback().insert(
                FeedbackEvent(
                    type = if (wasLiked) "unlike" else "like", songId = song.id, artist = song.artist,
                    genre = song.genre, timestamp = System.currentTimeMillis(),
                ),
            )
        }
    }

    fun openArtist(artist: String) {
        openArtistName = artist
    }

    fun closeArtist() {
        openArtistName = null
    }

    // -----------------------------------------------------------------------------------------
    // Playlists
    // -----------------------------------------------------------------------------------------

    fun requestAddToPlaylist(song: Song) {
        playlistPickerSong = song
    }

    fun dismissPlaylistPicker() {
        playlistPickerSong = null
    }

    fun addToPlaylist(playlistId: Long, song: Song) {
        viewModelScope.launch(Dispatchers.IO) { playlistRepo.addTrack(playlistId, song) }
        feedback("add_to_playlist", song)
        playlistPickerSong = null
    }

    fun createPlaylistAndAdd(name: String, song: Song) {
        viewModelScope.launch(Dispatchers.IO) {
            val id = playlistRepo.create(name)
            playlistRepo.addTrack(id, song)
        }
        feedback("add_to_playlist", song)
        playlistPickerSong = null
    }

    fun createPlaylist(name: String) {
        viewModelScope.launch(Dispatchers.IO) { playlistRepo.create(name) }
    }

    fun renamePlaylist(id: Long, name: String) {
        viewModelScope.launch(Dispatchers.IO) { playlistRepo.rename(id, name) }
    }

    fun deletePlaylist(id: Long) {
        viewModelScope.launch(Dispatchers.IO) { playlistRepo.delete(id) }
    }

    fun removePlaylistTrack(playlistId: Long, trackId: Long) {
        viewModelScope.launch(Dispatchers.IO) { playlistRepo.removeTrack(playlistId, trackId) }
    }

    fun movePlaylistTrack(playlistId: Long, from: Int, to: Int) {
        viewModelScope.launch(Dispatchers.IO) { playlistRepo.move(playlistId, from, to) }
    }

    // -----------------------------------------------------------------------------------------
    // Daily mixes and "Why this song?"
    // -----------------------------------------------------------------------------------------

    /**
     * Worked out once a day (and again if the library or your hidden list changes), so a mix
     * doesn't reshuffle while you listen to it.
     */
    val dailyMixes = combine(snapshotFlow { library }, db.listens().allFlow(), signals) { lib, events, current ->
        Triple(lib, events, current)
    }.scan("" to emptyList<DailyMix>()) { previous, (lib, events, current) ->
        val songs = lib?.songs.orEmpty()
        val now = System.currentTimeMillis()
        val key = "${LocalDate.now()}|${songs.size}|${current.hiddenIds.size}|${current.blockedArtists.size}"
        if (previous.first == key && previous.second.isNotEmpty()) {
            previous
        } else {
            key to engine.dailyMixes(songs, events, current, now)
        }
    }.map { it.second }.flowOn(Dispatchers.Default).state(emptyList())

    /** Song whose "Why this song?" box is open, or null. */
    var whySong by mutableStateOf<Song?>(null)

    fun reasons(song: Song): List<String> =
        engine.reasonsFor(song, listens.value, signals.value, System.currentTimeMillis())

    // -----------------------------------------------------------------------------------------
    // Settings
    // -----------------------------------------------------------------------------------------

    fun setTheme(id: String) {
        viewModelScope.launch { prefsStore.setTheme(id) }
    }

    fun setFadeSeconds(seconds: Int) {
        viewModelScope.launch { prefsStore.setFadeSeconds(seconds) }
    }

    fun setLevelVolume(enabled: Boolean) {
        viewModelScope.launch { prefsStore.setLevelVolume(enabled) }
    }

    fun setEqualizer(enabled: Boolean, levels: String) {
        viewModelScope.launch { prefsStore.setEqualizer(enabled, levels) }
    }

    fun setVariety(variety: Int) {
        viewModelScope.launch { prefsStore.setVariety(variety) }
    }

    fun setAutoplayNext(enabled: Boolean) {
        viewModelScope.launch { prefsStore.setAutoplayNext(enabled) }
    }

    /** Starts the sleep timer for [minutes], or cancels it when [minutes] is 0. */
    fun setSleepTimer(minutes: Int) {
        viewModelScope.launch {
            if (minutes <= 0) prefsStore.cancelSleepTimer() else prefsStore.startSleepTimer(minutes)
        }
    }

    /** Phase 3 wires this to the upload service; for now it just confirms what was chosen. */
    fun submitUpload(draft: UploadDraft) {
        uploadStatus = "Ready to upload \"${draft.fileName.stripAudioExtension()}\" to " +
            "${draft.genre}, ${draft.artist}. The upload service isn't connected yet."
    }

    fun clearUploadStatus() {
        uploadStatus = null
    }

    /** Deletes listening history, likes, playlists and history on this phone. The server is untouched. */
    fun wipeLocalData() {
        viewModelScope.launch(Dispatchers.IO) {
            db.clearAllTables()
            prefsStore.clearGeneratedMonths()
        }
    }

    fun signOut() {
        viewModelScope.launch {
            player.stop()
            settings.clear()
            libraryCache.clear()
            prefetchJob?.cancel()
            offline = false
            client = null
            saved = null
            library = null
            openArtistName = null
            openList = null
            showNowPlaying = false
        }
    }

    override fun onCleared() {
        player.release()
    }
}
