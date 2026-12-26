package com.homestream.app.reco

import com.homestream.app.data.Song
import com.homestream.app.data.db.ListenEvent
import java.time.Instant
import java.time.ZoneId
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

// -------------------------------------------------------------------------------------------
// Signals
// -------------------------------------------------------------------------------------------

/** Per-song playback summary: how often it was played, how often it was a bounce, how much of it was heard. */
data class SongStat(val plays: Int, val bounces: Int, val avgCompletion: Double)

/** Everything the funnel knows beyond Full Plays. All of it comes from this phone. */
data class Signals(
    val likedIds: Set<String> = emptySet(),
    val pinnedSongIds: Set<String> = emptySet(),
    val hiddenIds: Set<String> = emptySet(),
    val blockedArtists: Set<String> = emptySet(),
    val songStats: Map<String, SongStat> = emptyMap(),
    /** Songs skipped early in the last day; pushed well down for now. */
    val recentlySkipped: Set<String> = emptySet(),
    /** Share of slots given to never-played songs (the Variety setting). */
    val exploreRate: Double = 0.08,
) {
    fun allows(song: Song) = song.id !in hiddenIds && song.artist !in blockedArtists
}

enum class Source { AFFINITY, COVISIT, ARTIST, EXPLORE }

data class Recommendation(val song: Song, val score: Double, val sources: Set<Source>)

data class FunnelConfig(
    /** Two Full Plays closer together than this count as one session (A then B). */
    val covisitGapMs: Long = 30L * 60 * 1000,
    /** A song fully played this recently is not suggested again. */
    val cooldownMs: Long = 2L * 60 * 60 * 1000,
    /** The same artist can't repeat within this many positions. */
    val artistGap: Int = 3,
    val freshnessBoost: Double = 0.1,
    val freshAfterDays: Int = 14,
    /** A genre needs this many Full Plays before it counts at full strength (anti-whiplash). */
    val fullEvidencePlays: Int = 3,
)

fun timeBucketFor(hour: Int): String = when (hour) {
    in 5..11 -> "morning"
    in 12..16 -> "afternoon"
    in 17..21 -> "evening"
    else -> "night"
}

// -------------------------------------------------------------------------------------------
// The 4-stage funnel
// -------------------------------------------------------------------------------------------

private class Cand(val song: Song) {
    val sources = mutableSetOf<Source>()
    var affinity = 0.0
    var covisit = 0.0
    var artistBoost = 0.0
}

private class Scored(val cand: Cand, val score: Double)

/** A -> B pairs: B was fully played within the session gap after A. */
private fun covisitNeighbors(events: List<ListenEvent>, gapMs: Long): Map<String, Map<String, Int>> {
    val out = HashMap<String, HashMap<String, Int>>()
    val sorted = events.sortedBy { it.playedAt }
    for (i in 1 until sorted.size) {
        val a = sorted[i - 1]
        val b = sorted[i]
        if (a.songId == b.songId || b.playedAt - a.playedAt > gapMs) continue
        val row = out.getOrPut(a.songId) { HashMap() }
        row[b.songId] = (row[b.songId] ?: 0) + 1
    }
    return out
}

/**
 * Runs the whole local funnel and returns up to [limit] songs, best first.
 *
 *  1. Candidates: genre affinity, co-visitation neighbours (A -> B), recently binged artists,
 *     and a small pool of songs never played before.
 *  2. Filter: hidden songs, blocked artists, duplicates, the seed itself, anything in
 *     [recentIds] and anything fully played inside the cooldown.
 *  3. Score: genre affinity (damped until a genre has enough Full Plays, so one stray play can't
 *     take over), streak bonus, co-visitation, completion rate, likes and pins, minus bounces.
 *  4. Re-rank: freshness boost, no same artist inside [FunnelConfig.artistGap] positions, and
 *     roughly [exploreRate] of the slots handed to songs never played before.
 *
 * Pass [seed] for a song radio, [seedArtist] for an artist radio and [genre] to stay in one genre.
 */
fun RecommendationEngine.recommend(
    pool: List<Song>,
    events: List<ListenEvent>,
    signals: Signals,
    now: Long,
    limit: Int,
    seed: Song? = null,
    seedArtist: String? = null,
    genre: String? = null,
    recentIds: Set<String> = emptySet(),
    exploreRate: Double = signals.exploreRate,
    random: Random = Random.Default,
    fc: FunnelConfig = FunnelConfig(),
): List<Recommendation> {
    if (limit <= 0) return emptyList()
    val eligible = pool.filter { it.genre != null && it.artist.isNotBlank() && (genre == null || it.genre == genre) }
    if (eligible.isEmpty()) return emptyList()

    val byId = eligible.associateBy { it.id }
    val byGenre = eligible.groupBy { it.genre!! }
    val byArtist = eligible.groupBy { it.artist }
    val genreScores = rankGenres(events, now)
    val genreById = genreScores.associateBy { it.genre }
    val played = events.mapTo(HashSet()) { it.songId }
    fun evidence(plays: Int) = min(1.0, plays.toDouble() / fc.fullEvidencePlays)
    fun genreStrength(g: String?): Double = genreById[g]?.let { it.share * evidence(it.fullPlays) } ?: 0.0

    // ---- Stage 1: candidates ----
    val cands = LinkedHashMap<String, Cand>()
    fun cand(s: Song) = cands.getOrPut(s.id) { Cand(s) }

    genreScores.take(5).forEach { gs ->
        byGenre[gs.genre]?.forEach {
            cand(it).apply {
                sources += Source.AFFINITY
                affinity = max(affinity, genreStrength(gs.genre))
            }
        }
    }
    if (genre != null) {
        byGenre[genre]?.forEach {
            cand(it).apply {
                sources += Source.AFFINITY
                affinity = max(affinity, genreStrength(genre))
            }
        }
    }

    val neighbors = covisitNeighbors(events, fc.covisitGapMs)
    val anchors = seed?.let { listOf(it.id) }
        ?: events.sortedByDescending { it.playedAt }.map { it.songId }.distinct().take(5)
    anchors.forEachIndexed { i, anchor ->
        val weight = (1.0 - i * 0.12).coerceAtLeast(0.3)
        neighbors[anchor]?.forEach { (b, count) ->
            byId[b]?.let { cand(it).apply { sources += Source.COVISIT; covisit += count * weight } }
        }
    }

    val bingeSince = now - 7 * DAY_MS
    val binged = events.filter { it.playedAt >= bingeSince && it.artist.isNotBlank() }
        .groupingBy { it.artist }.eachCount().entries
        .sortedByDescending { it.value }.take(3).map { it.key }
    val artistTargets = LinkedHashMap<String, Double>()
    binged.forEach { artistTargets[it] = 0.3 }
    seed?.artist?.takeIf { it.isNotBlank() }?.let { artistTargets[it] = 0.45 }
    seedArtist?.let { artistTargets[it] = 0.6 }
    // Artists you've hearted something by.
    signals.likedIds.mapNotNull { byId[it]?.artist }.forEach { artistTargets[it] = max(artistTargets[it] ?: 0.0, 0.2) }
    artistTargets.forEach { (name, boost) ->
        byArtist[name]?.forEach { cand(it).apply { sources += Source.ARTIST; artistBoost = max(artistBoost, boost) } }
    }

    eligible.filter { it.id !in played }.shuffled(random).take(max(limit, 12)).forEach {
        cand(it).sources += Source.EXPLORE
    }

    // ---- Stage 2: filter and dedupe ----
    val lastPlayed = events.groupBy { it.songId }.mapValues { (_, v) -> v.maxOf { it.playedAt } }
    val seenTitles = HashSet<String>()
    val kept = cands.values.filter { c ->
        val s = c.song
        signals.allows(s) &&
            !signals.oftenSkipped(s.id) &&
            s.id != seed?.id &&
            s.id !in recentIds &&
            (lastPlayed[s.id]?.let { now - it > fc.cooldownMs } ?: true) &&
            seenTitles.add(s.title.lowercase() + "|" + s.artist.lowercase())
    }

    // ---- Stage 3: multi-signal score ----
    val today = epochDay(now)
    val songDays = events.groupBy { it.songId }.mapValues { (_, v) -> v.map { it.dayEpoch }.toSet() }
    val freshBefore = now - fc.freshAfterDays * DAY_MS

    // What you tend to play at this time of day.
    fun bucketAt(ms: Long) = timeBucketFor(Instant.ofEpochMilli(ms).atZone(zone).hour)
    val bucket = bucketAt(now)
    val atThisTime = events.filter { bucketAt(it.playedAt) == bucket }
    val songAtThisTime = atThisTime.groupingBy { it.songId }.eachCount()
    val genreAtThisTime = atThisTime.groupingBy { it.genre }.eachCount()

    fun score(c: Cand): Double {
        val s = c.song
        val streak = songDays[s.id]?.let { min(streakDays(it, today), config.streakCapDays) } ?: 0
        val streakMul = 1.0 + streak * config.streakBonusPerDay
        var sc = max(c.affinity, genreStrength(s.genre)) * streakMul
        sc += min(c.covisit, 5.0) / 5.0 * 0.8
        sc += c.artistBoost
        signals.songStats[s.id]?.takeIf { it.plays > 0 }?.let { st ->
            sc += (st.avgCompletion - 0.7) * 0.6
            sc -= 0.8 * st.bounces.toDouble() / st.plays + 0.1 * min(st.bounces, 3)
        }
        if (s.id in signals.likedIds) sc += 0.4
        if (s.id in signals.pinnedSongIds) sc += 0.6
        sc += min(songAtThisTime[s.id] ?: 0, 3) / 3.0 * 0.25
        if (atThisTime.size >= fc.fullEvidencePlays) {
            sc += (genreAtThisTime[s.genre] ?: 0).toDouble() / atThisTime.size * 0.2
        }
        if (s.id in signals.recentlySkipped) sc -= 1.0
        return sc
    }

    // ---- Stage 4: re-rank ----
    val scored = kept.map { c ->
        val fresh = (lastPlayed[c.song.id]?.let { it < freshBefore } ?: true)
        Scored(c, score(c) + (if (fresh) fc.freshnessBoost else 0.0) + random.nextDouble() * 0.02)
    }.sortedByDescending { it.score }

    val pureExplore = scored.filter { it.cand.sources == setOf(Source.EXPLORE) }.shuffled(random).toMutableList()
    val main = scored.filter { it.cand.sources != setOf(Source.EXPLORE) }.toMutableList()

    val slotEvery = (1.0 / exploreRate.coerceIn(0.02, 0.9)).roundToInt().coerceAtLeast(2)
    val out = ArrayList<Recommendation>()
    while (out.size < limit && (main.isNotEmpty() || pureExplore.isNotEmpty())) {
        val wantExplore = (out.size + 1) % slotEvery == 0
        val from = when {
            wantExplore && pureExplore.isNotEmpty() -> pureExplore
            main.isNotEmpty() -> main
            else -> pureExplore
        }
        val lastArtists = out.takeLast(fc.artistGap).map { it.song.artist }.toSet()
        val idx = from.indexOfFirst { it.cand.song.artist !in lastArtists }.let { if (it < 0) 0 else it }
        val pick = from.removeAt(idx)
        out += Recommendation(pick.cand.song, pick.score, pick.cand.sources)
    }
    return out
}

// -------------------------------------------------------------------------------------------
// Habits and shelf helpers
// -------------------------------------------------------------------------------------------

enum class Shelf { QUICK_PICKS, MIXED_FOR_YOU, SPEED_DIAL, LISTEN_AGAIN, FORGOTTEN, SPOTLIGHT, SIMILAR, NEW_ADDITIONS, GENRE }

/**
 * Orders the Home shelves for the "All" view from listening habits. With no history the default
 * order applies. Heavy repeat listeners get Speed Dial and Listen Again up top, people who mostly
 * play mixes get Mixed For You first, and mornings lift Quick Picks and Speed Dial.
 */
fun RecommendationEngine.shelfOrder(
    events: List<ListenEvent>,
    originCounts: Map<String, Int>,
    now: Long,
    nowHour: Int = java.time.LocalTime.now().hour,
): List<Shelf> {
    val recent = events.filter { it.playedAt >= now - 30 * DAY_MS }
    val perSong = recent.groupingBy { it.songId }.eachCount()
    val repeatRatio = if (recent.isEmpty()) 0.0 else recent.count { (perSong[it.songId] ?: 0) >= 2 }.toDouble() / recent.size
    val total = originCounts.values.sum()
    val mixShare = if (total == 0) 0.0 else ((originCounts["list"] ?: 0) + (originCounts["radio"] ?: 0)).toDouble() / total

    val weights = Shelf.values().associateWith { (Shelf.values().size - it.ordinal).toDouble() }.toMutableMap()
    fun bump(s: Shelf, by: Double) { weights[s] = weights.getValue(s) + by }
    bump(Shelf.SPEED_DIAL, repeatRatio * 6.0)
    bump(Shelf.LISTEN_AGAIN, repeatRatio * 6.5)
    bump(Shelf.MIXED_FOR_YOU, mixShare * 6.0)
    if (timeBucketFor(nowHour) == "morning") {
        bump(Shelf.QUICK_PICKS, 2.0)
        bump(Shelf.SPEED_DIAL, 1.5)
    }
    return Shelf.values().sortedByDescending { weights.getValue(it) }
}

/** Songs with a long Full Play history that haven't been played in a while. */
fun RecommendationEngine.forgottenFavorites(events: List<ListenEvent>, now: Long, limit: Int = 20): List<ListenEvent> {
    val rows = events.groupBy { it.songId }.map { (_, v) -> Triple(v.maxBy { it.playedAt }, v.size, v.maxOf { it.playedAt }) }
    val strict = rows.filter { it.second >= 3 && now - it.third > 14 * DAY_MS }
    // Young database: fall back to anything played at least twice that has gone quiet for a few days.
    val chosen = strict.ifEmpty { rows.filter { it.second >= 2 && now - it.third > 3 * DAY_MS } }
    return chosen.sortedWith(compareByDescending<Triple<ListenEvent, Int, Long>> { it.second }.thenBy { it.third })
        .take(limit).map { it.first }
}

/** The artist you've been playing the most over the last week (3+ Full Plays), or null. */
fun RecommendationEngine.bingedArtist(events: List<ListenEvent>, now: Long): String? {
    val week = events.filter { it.playedAt >= now - 7 * DAY_MS && it.artist.isNotBlank() }
    val recentThree = now - 3 * DAY_MS
    return week.groupBy { it.artist }
        .filter { it.value.size >= 3 }
        .maxByOrNull { (_, v) -> v.size + v.count { it.playedAt >= recentThree } * 2 }
        ?.key
}
