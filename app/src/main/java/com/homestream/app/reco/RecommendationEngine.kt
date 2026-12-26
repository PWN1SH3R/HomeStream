package com.homestream.app.reco

import com.homestream.app.data.Song
import com.homestream.app.data.db.ListenEvent
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.min
import kotlin.math.pow
import kotlin.random.Random

internal const val DAY_MS = 24L * 60 * 60 * 1000

/** Tuning knobs. The defaults favour steady habits over one-off plays. */
data class EngineConfig(
    /** A play's weight halves every this many days. */
    val genreHalfLifeDays: Double = 14.0,
    val songHalfLifeDays: Double = 10.0,
    /** Extra multiplier per consecutive listening day, up to [streakCapDays]. */
    val streakBonusPerDay: Double = 0.15,
    val streakCapDays: Int = 7,
    /** Older plays than this are ignored entirely. */
    val lookbackDays: Int = 90,
    /** Smart Mix window: tracks stay while they have a Full Play inside it. */
    val smartMixWindowMs: Long = 48L * 60 * 60 * 1000,
)

data class GenreScore(
    val genre: String,
    val score: Double,
    /** This genre's fraction of all genre score, 0..1. The shares sum to 1. */
    val share: Double,
    val streakDays: Int,
    val fullPlays: Int,
)

data class RankedSong(
    val latest: ListenEvent,
    val score: Double,
    val fullPlays: Int,
    val activeDays: Int,
)

/** A genre's auto-generated mix. [qualifiedAt] is the most recent moment its rule was satisfied. */
data class SmartMix(
    val genre: String,
    val tracks: List<ListenEvent>,
    val qualifiedAt: Long,
)

data class ArtistStat(
    val artist: String,
    val fullPlays: Int,
    val listenedMs: Long,
    /** This artist's full plays as a percentage of the #1 artist's (so #1 is always 100). */
    val percentOfTop: Double,
)

data class RadarPoint(val genre: String, val value: Double, val fullPlays: Int)

/**
 * All the "what should I hear next" maths. It is pure Kotlin over a list of Full Play events, so
 * it can be unit tested without Android and never touches the network.
 *
 * Only [ListenEvent]s (Full Plays) feed it. Songs that were merely opened never count.
 */
class RecommendationEngine(
    internal val config: EngineConfig = EngineConfig(),
    internal val zone: ZoneId = ZoneId.systemDefault(),
) {

    internal fun decay(ageMs: Long, halfLifeDays: Double): Double {
        val days = (ageMs.coerceAtLeast(0L)).toDouble() / DAY_MS
        return 0.5.pow(days / halfLifeDays)
    }

    internal fun epochDay(now: Long): Long =
        LocalDate.ofInstant(Instant.ofEpochMilli(now), zone).toEpochDay()

    /** Consecutive days with a play, counting back from today (or yesterday if today has none yet). */
    internal fun streakDays(days: Set<Long>, today: Long): Int {
        var day = when {
            today in days -> today
            (today - 1) in days -> today - 1
            else -> return 0
        }
        var count = 0
        while (day in days) {
            count++
            day--
        }
        return count
    }

    internal fun inLookback(events: List<ListenEvent>, now: Long): List<ListenEvent> {
        val since = now - config.lookbackDays * DAY_MS
        return events.filter { it.playedAt in since..now }
    }

    // ---------------------------------------------------------------------------------------
    // Genre affinity (anti-whiplash)
    // ---------------------------------------------------------------------------------------

    /**
     * Each genre's score = (sum of its plays, each decayed by age) x (1 + streak bonus).
     * One stray play of a new genre adds at most 1.0, while a habit of regular plays builds up
     * both the decayed sum and the streak multiplier, so a single random song can't take over.
     */
    fun rankGenres(events: List<ListenEvent>, now: Long): List<GenreScore> {
        val today = epochDay(now)
        val grouped = inLookback(events, now).filter { it.genre != null }.groupBy { it.genre!! }

        val raw = grouped.map { (genre, plays) ->
            val decayed = plays.sumOf { decay(now - it.playedAt, config.genreHalfLifeDays) }
            val streak = streakDays(plays.map { it.dayEpoch }.toSet(), today)
            val multiplier = 1.0 + min(streak, config.streakCapDays) * config.streakBonusPerDay
            GenreScore(genre, decayed * multiplier, 0.0, streak, plays.size)
        }
        val total = raw.sumOf { it.score }
        if (total <= 0.0) return emptyList()

        return raw
            .map { it.copy(share = it.score / total) }
            .sortedWith(compareByDescending<GenreScore> { it.score }.thenBy { it.genre.lowercase() })
    }

    /**
     * Home filter chips: genres that exist in the library, best-affinity first, then the rest
     * alphabetically. [libraryGenres] comes from the real folder structure.
     */
    fun orderedGenres(libraryGenres: List<String>, events: List<ListenEvent>, now: Long): List<String> {
        val available = libraryGenres.toSet()
        val ranked = rankGenres(events, now).map { it.genre }.filter { it in available }
        val rest = libraryGenres.filter { it !in ranked }.sortedBy { it.lowercase() }
        return ranked + rest
    }

    // ---------------------------------------------------------------------------------------
    // Home feed
    // ---------------------------------------------------------------------------------------

    /**
     * Personalised feed. Only songs with at least one Full Play can appear. A song's score is its
     * decayed play count, boosted for playing on many days and on consecutive days, and boosted
     * again by how strong its genre currently is. Pass [genre] to see one genre's songs only.
     */
    fun homeFeed(events: List<ListenEvent>, now: Long, limit: Int = 50, genre: String? = null): List<RankedSong> {
        val today = epochDay(now)
        val shares = rankGenres(events, now).associate { it.genre to it.share }

        return inLookback(events, now)
            .filter { genre == null || it.genre == genre }
            .groupBy { it.songId }
            .map { (_, plays) ->
                val latest = plays.maxBy { it.playedAt }
                val days = plays.map { it.dayEpoch }.toSet()
                val decayed = plays.sumOf { decay(now - it.playedAt, config.songHalfLifeDays) }
                val dailyBonus = 1.0 + min(days.size, config.streakCapDays) * 0.2
                val streakBonus = 1.0 + min(streakDays(days, today), config.streakCapDays) * config.streakBonusPerDay
                val genreBoost = 1.0 + (latest.genre?.let { shares[it] } ?: 0.0)
                RankedSong(latest, decayed * dailyBonus * streakBonus * genreBoost, plays.size, days.size)
            }
            .sortedWith(compareByDescending<RankedSong> { it.score }.thenByDescending { it.latest.playedAt })
            .take(limit)
    }

    // ---------------------------------------------------------------------------------------
    // 48-hour Smart Mix playlists
    // ---------------------------------------------------------------------------------------

    /**
     * Rule: within a 48-hour window, Song A has 2+ Full Plays and a different Song B in the same
     * genre also has a Full Play. When that is true the genre gets a Smart Mix.
     *
     * The mix stays alive for 48 hours after the rule was last satisfied, and its tracks are the
     * distinct songs with a Full Play in the last 48 hours (newest first). A track drops out as
     * soon as its last Full Play is older than 48 hours.
     */
    fun smartMixes(events: List<ListenEvent>, now: Long): List<SmartMix> {
        val window = config.smartMixWindowMs
        return events
            .filter { it.genre != null && it.playedAt <= now }
            .groupBy { it.genre!! }
            .mapNotNull { (genre, plays) ->
                val sorted = plays.sortedBy { it.playedAt }
                val trigger = sorted
                    .lastOrNull { it.playedAt > now - window && qualifiesAt(sorted, it.playedAt, window) }
                    ?.playedAt
                    ?: return@mapNotNull null

                val members = sorted
                    .filter { it.playedAt > now - window }
                    .groupBy { it.songId }
                    .map { (_, songPlays) -> songPlays.maxBy { it.playedAt } }
                    .sortedByDescending { it.playedAt }

                if (members.isEmpty()) null else SmartMix(genre, members, trigger)
            }
            .sortedByDescending { it.qualifiedAt }
    }

    private fun qualifiesAt(sortedPlays: List<ListenEvent>, endAt: Long, window: Long): Boolean {
        val inWindow = sortedPlays.filter { it.playedAt > endAt - window && it.playedAt <= endAt }
        val counts = inWindow.groupingBy { it.songId }.eachCount()
        val repeated = counts.filterValues { it >= 2 }.keys
        return repeated.any { a -> counts.keys.any { b -> b != a } }
    }

    // ---------------------------------------------------------------------------------------
    // Analytics
    // ---------------------------------------------------------------------------------------

    /** Artists ranked by Full Plays, each with a percentage relative to the #1 artist. */
    fun artistLeaderboard(events: List<ListenEvent>, now: Long, sinceDays: Int? = null): List<ArtistStat> {
        val relevant = if (sinceDays == null) {
            events
        } else {
            events.filter { it.playedAt >= now - sinceDays * DAY_MS }
        }
        val rows = relevant
            .filter { it.artist.isNotBlank() }
            .groupBy { it.artist }
            .map { (artist, plays) -> Triple(artist, plays.size, plays.sumOf { it.listenedMs }) }
            .sortedWith(
                compareByDescending<Triple<String, Int, Long>> { it.second }
                    .thenByDescending { it.third }
                    .thenBy { it.first.lowercase() },
            )
        val top = rows.firstOrNull()?.second?.toDouble() ?: return emptyList()
        return rows.map { ArtistStat(it.first, it.second, it.third, it.second / top * 100.0) }
    }

    /**
     * One axis per genre in the library (alphabetical, so the web keeps its shape), each valued by
     * its current affinity score scaled so the strongest genre is 1.0. Unplayed genres are 0.
     */
    fun genreAffinityRadar(libraryGenres: List<String>, events: List<ListenEvent>, now: Long): List<RadarPoint> {
        val ranked = rankGenres(events, now)
        val byGenre = ranked.associateBy { it.genre }
        val top = ranked.firstOrNull()?.score ?: 0.0
        return libraryGenres.sortedBy { it.lowercase() }.map { genre ->
            val entry = byGenre[genre]
            RadarPoint(
                genre = genre,
                value = if (entry != null && top > 0.0) entry.score / top else 0.0,
                fullPlays = entry?.fullPlays ?: 0,
            )
        }
    }

    /** Genre axes for the spider chart: Full Play counts scaled so the biggest genre is 1.0. */
    fun genreRadar(events: List<ListenEvent>, maxAxes: Int = 8): List<RadarPoint> {
        val counts = events
            .filter { it.genre != null }
            .groupBy { it.genre!! }
            .map { (genre, plays) -> genre to plays.size }
            .sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first.lowercase() })
            .take(maxAxes)
        val top = counts.firstOrNull()?.second?.toDouble() ?: return emptyList()
        return counts.map { RadarPoint(it.first, it.second / top, it.second) }
    }

    // ---------------------------------------------------------------------------------------
    // Smart Autoplay Next
    // ---------------------------------------------------------------------------------------

    /** Inside a Mix or playlist: the next track in that list (null at the end unless [wrap]). */
    fun nextInList(list: List<Song>, currentId: String, wrap: Boolean = false): Song? {
        val index = list.indexOfFirst { it.id == currentId }
        if (index < 0) return null
        val next = index + 1
        return when {
            next < list.size -> list[next]
            wrap && list.isNotEmpty() -> list.first()
            else -> null
        }
    }

    /**
     * Outside a Mix or playlist: choose a genre in proportion to current affinity (every genre
     * keeps a small floor so something new can still come up), then a random song from it.
     */
    fun pickNextByAffinity(
        pool: List<Song>,
        events: List<ListenEvent>,
        now: Long,
        excludeIds: Set<String>,
        random: Random = Random.Default,
    ): Song? {
        val candidates = pool.filter { it.id !in excludeIds }
        if (candidates.isEmpty()) return null

        val shares = rankGenres(events, now).associate { it.genre to it.share }
        val byGenre = candidates.groupBy { it.genre.orEmpty() }
        val genres = byGenre.keys.toList()
        val weights = genres.map { (shares[it] ?: 0.0) + 0.02 }

        var roll = random.nextDouble() * weights.sum()
        var chosen = genres.last()
        for (i in genres.indices) {
            roll -= weights[i]
            if (roll <= 0.0) {
                chosen = genres[i]
                break
            }
        }
        val songs = byGenre.getValue(chosen)
        return songs[random.nextInt(songs.size)]
    }
}
