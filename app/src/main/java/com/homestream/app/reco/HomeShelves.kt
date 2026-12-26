package com.homestream.app.reco

import com.homestream.app.data.LibraryIndex
import com.homestream.app.data.Song
import com.homestream.app.data.db.ListenEvent
import com.homestream.app.data.db.PinnedItem
import com.homestream.app.data.db.SongHistory
import com.homestream.app.data.db.artistKey
import com.homestream.app.data.db.songKey
import com.homestream.app.data.db.toSong
import kotlin.random.Random

/** A Speed Dial tile: a song or an artist, pinned by the user or filled in from what you play most. */
data class DialItem(
    val key: String,
    val kind: String, // "song" or "artist"
    val title: String,
    val coverArt: String?,
    val song: Song?,
    val artist: String?,
    val genre: String?,
    val pinned: Boolean,
)

data class MixItem(val key: String, val title: String, val artists: String, val songs: List<Song>, val smart: Boolean)

data class SpotlightItem(
    val key: String,
    val genre: String,
    val title: String,
    val stat: String,
    val coverArt: String?,
    val songs: List<Song>,
)

data class ArtistChip(val name: String, val coverArt: String?)

data class SimilarData(val artist: String, val artists: List<ArtistChip>, val songs: List<Song>)

data class GenreShelf(val genre: String, val songs: List<Song>)

/** Everything the "All" view of Home shows. A shelf with nothing eligible is simply empty. */
data class HomeShelves(
    val order: List<Shelf>,
    val speedDial: List<DialItem>,
    val listenAgain: List<Song>,
    val quickPicks: List<Song>,
    val mixes: List<MixItem>,
    val forgotten: List<Song>,
    val spotlight: List<SpotlightItem>,
    val similar: SimilarData?,
    val newAdditions: List<Song>,
    val genreShelves: List<GenreShelf>,
) {
    fun isEmpty(shelf: Shelf): Boolean = when (shelf) {
        Shelf.SPEED_DIAL -> speedDial.isEmpty()
        Shelf.LISTEN_AGAIN -> listenAgain.isEmpty()
        Shelf.QUICK_PICKS -> quickPicks.isEmpty()
        Shelf.MIXED_FOR_YOU -> mixes.isEmpty()
        Shelf.FORGOTTEN -> forgotten.isEmpty()
        Shelf.SPOTLIGHT -> spotlight.isEmpty()
        Shelf.SIMILAR -> similar == null
        Shelf.NEW_ADDITIONS -> newAdditions.isEmpty()
        Shelf.GENRE -> genreShelves.isEmpty()
    }
}

private fun artistsText(songs: List<Song>) = songs.map { it.artist }.filter { it.isNotBlank() }.distinct().take(4).joinToString(", ")

/**
 * Builds every shelf from local data only. Nothing here is hardcoded: genres, artists and songs
 * all come from the synced library and your own listening.
 */
fun buildHomeShelves(
    engine: RecommendationEngine,
    events: List<ListenEvent>,
    signals: Signals,
    pins: List<PinnedItem>,
    history: List<SongHistory>,
    originCounts: Map<String, Int>,
    library: LibraryIndex?,
    smartMixes: List<SmartMix>,
    now: Long,
): HomeShelves {
    // Same inputs give the same shelves; they only reshuffle when your listening changes.
    val random = Random(events.size * 31L + (library?.songs?.size ?: 0))
    val pool: List<Song> = library?.let { lib -> lib.genres.flatMap { lib.tracksIn(it) } }.orEmpty()
        .filter { signals.allows(it) }
    val hasHistory = events.isNotEmpty()
    val ranked = engine.rankGenres(events, now)
    val libraryGenres = library?.genres.orEmpty().toSet()
    val topGenres = ranked.filter { it.genre in libraryGenres }

    fun recs(limit: Int, genre: String? = null, seed: Song? = null, rate: Double = signals.exploreRate) =
        engine.recommend(pool, events, signals, now, limit, seed = seed, genre = genre, exploreRate = rate, random = random)

    // ---- Speed Dial ----
    val dial = LinkedHashMap<String, DialItem>()
    pins.forEach { p ->
        when (p.kind) {
            "song" -> p.toSong()?.takeIf { signals.allows(it) }?.let {
                dial[p.itemKey] = DialItem(p.itemKey, "song", p.title, p.coverArt, it, it.artist, it.genre, true)
            }
            "artist" -> if (p.title !in signals.blockedArtists) {
                dial[p.itemKey] = DialItem(p.itemKey, "artist", p.title, p.coverArt, null, p.title, p.genre, true)
            }
        }
    }
    engine.artistLeaderboard(events, now, 30).filter { it.artist !in signals.blockedArtists }.take(3).forEach { stat ->
        val key = artistKey(stat.artist)
        if (key !in dial) {
            val latest = events.filter { it.artist == stat.artist }.maxByOrNull { it.playedAt }
            dial[key] = DialItem(key, "artist", stat.artist, latest?.coverArt, null, stat.artist, latest?.genre, false)
        }
    }
    engine.homeFeed(events, now, 20).forEach { r ->
        val song = r.latest.toSong()
        val key = songKey(song.id)
        if (key !in dial && signals.allows(song)) {
            dial[key] = DialItem(key, "song", song.title, song.coverArt, song, song.artist, song.genre, false)
        }
    }
    val speedDial = dial.values.take(18)

    // ---- Listen Again ----
    val listenAgain = history.map { it.toSong() }.filter { signals.allows(it) }.distinctBy { it.id }.take(20)

    // ---- Quick Picks ----
    val quickPicks = recs(20).map { it.song }

    // ---- Mixed For You ----
    val mixes = ArrayList<MixItem>()
    smartMixes.forEach { m ->
        val songs = m.tracks.map { it.toSong() }.filter { signals.allows(it) }
        if (songs.isNotEmpty()) mixes += MixItem("sm-" + m.genre, m.genre, artistsText(songs), songs, true)
    }
    if (hasHistory) {
        recs(30).map { it.song }.takeIf { it.size >= 5 }?.let {
            mixes += MixItem("supermix", "My Supermix", artistsText(it), it, false)
        }
        engine.homeFeed(events, now, 25).map { it.latest.toSong() }.filter { signals.allows(it) }
            .takeIf { it.size >= 3 }?.let { mixes += MixItem("replay", "Replay Mix", artistsText(it), it, false) }
    }
    recs(25, rate = 0.5).filter { Source.EXPLORE in it.sources }.map { it.song }.takeIf { it.size >= 5 }?.let {
        mixes += MixItem("discover", "Discover Mix", artistsText(it), it, false)
    }
    if (hasHistory) {
        topGenres.take(2).forEach { g ->
            recs(25, genre = g.genre).map { it.song }.takeIf { it.size >= 3 }?.let {
                mixes += MixItem("genre-" + g.genre, g.genre + " Mix", artistsText(it), it, false)
            }
        }
    }

    // ---- Forgotten Favorites ----
    val forgotten = engine.forgottenFavorites(events, now, 20).map { it.toSong() }.filter { signals.allows(it) }

    // ---- Spotlight (16:9) ----
    val spotlight = ArrayList<SpotlightItem>()
    topGenres.take(3).forEach { g ->
        val songs = recs(30, genre = g.genre).map { it.song }
        if (songs.size >= 3) {
            val latest = events.filter { it.genre == g.genre }.maxByOrNull { it.playedAt }
            val streak = if (g.streakDays >= 2) " · ${g.streakDays}-day streak" else ""
            spotlight += SpotlightItem(
                key = "spot-" + g.genre, genre = g.genre, title = g.genre,
                stat = "${g.fullPlays} plays$streak", coverArt = latest?.coverArt ?: songs.first().coverArt,
                songs = songs,
            )
        }
    }
    val newest = pool.filter { !it.created.isNullOrBlank() }.sortedByDescending { it.created }
    newest.take(2).forEach { s ->
        spotlight += SpotlightItem(
            key = "new-" + s.id, genre = s.genre.orEmpty(), title = s.title,
            stat = "New · " + s.artist, coverArt = s.coverArt, songs = listOf(s),
        )
    }

    // ---- Similar to [Artist] ----
    val similar = engine.bingedArtist(events, now)?.takeIf { it !in signals.blockedArtists }?.let { artist ->
        val latest = events.filter { it.artist == artist }.maxByOrNull { it.playedAt }
        val seed = latest?.toSong()
        val picks = recs(24, seed = seed).map { it.song }.filter { it.artist != artist }
        val names = picks.map { it.artist }.distinct().toMutableList()
        val latestGenre = latest?.genre
        if (names.size < 3 && library != null && latestGenre != null) {
            library.artistsIn(latestGenre).filter { it != artist && it !in names && it !in signals.blockedArtists }
                .take(5 - names.size).forEach { names += it }
        }
        val chips = names.take(6).map { n ->
            ArtistChip(n, picks.firstOrNull { it.artist == n }?.coverArt ?: library?.tracksByArtist(n)?.firstOrNull()?.coverArt)
        }
        if (chips.isEmpty() && picks.isEmpty()) null else SimilarData(artist, chips, picks.take(10))
    }

    // ---- New Additions and genre shelves ----
    val newAdditions = newest.take(20)
    val genreShelves = engine.orderedGenres(library?.genres.orEmpty(), events, now).take(3).mapNotNull { g ->
        recs(20, genre = g).map { it.song }.takeIf { it.size >= 3 }?.let { GenreShelf(g, it) }
    }

    return HomeShelves(
        order = engine.shelfOrder(events, originCounts, now),
        speedDial = speedDial,
        listenAgain = listenAgain,
        quickPicks = quickPicks,
        mixes = mixes,
        forgotten = forgotten,
        spotlight = spotlight,
        similar = similar,
        newAdditions = newAdditions,
        genreShelves = genreShelves,
    )
}
