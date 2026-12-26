package com.homestream.app.reco

import com.homestream.app.data.Song
import com.homestream.app.data.db.ListenEvent
import java.time.Instant
import kotlin.random.Random

data class DailyMix(val key: String, val title: String, val subtitle: String, val songs: List<Song>)

data class SmartPlaylist(val id: String, val name: String, val rule: String, val songs: List<Song>)

private const val MIX_SIZE = 25

/** A song you nearly always skip: kept out of automatic picks unless you've liked or pinned it. */
fun Signals.oftenSkipped(songId: String): Boolean {
    if (songId in likedIds || songId in pinnedSongIds) return false
    val s = songStats[songId] ?: return false
    return s.plays >= 3 && s.bounces.toDouble() / s.plays >= 0.6
}

/**
 * Up to [count] mixes, one for each of your strongest genres. Each starts from that genre's
 * favourite song and is filled by the funnel, which favours songs you play together. The random
 * seed is the date, so a mix holds still for the day and is fresh tomorrow.
 */
fun RecommendationEngine.dailyMixes(
    pool: List<Song>,
    events: List<ListenEvent>,
    signals: Signals,
    now: Long,
    count: Int = 4,
): List<DailyMix> {
    val today = epochDay(now)
    val byId = pool.associateBy { it.id }
    val favourites = homeFeed(events, now, 200)
    return rankGenres(events, now).mapNotNull { g ->
        val random = Random(today * 31 + g.genre.hashCode())
        val seed = favourites.firstOrNull { it.latest.genre == g.genre }
            ?.let { byId[it.latest.songId] }?.takeIf { signals.allows(it) }
        // No cooldown here: a mix should not reshuffle just because you played something from it.
        val picks = recommend(
            pool, events, signals, now, MIX_SIZE - 1, seed = seed, genre = g.genre,
            random = random, fc = FunnelConfig(cooldownMs = 0L),
        ).map { it.song }
        val songs = listOfNotNull(seed) + picks
        if (songs.size < 5) {
            null
        } else {
            val artists = songs.map { it.artist }.distinct().take(3).joinToString(", ")
            DailyMix("daily-" + g.genre, g.genre, artists, songs)
        }
    }.take(count)
}

/** Plain-language reasons this song would be suggested to you, based only on what's on this phone. */
fun RecommendationEngine.reasonsFor(
    song: Song,
    events: List<ListenEvent>,
    signals: Signals,
    now: Long,
): List<String> {
    val out = ArrayList<String>()
    if (song.id in signals.likedIds) out += "You liked it."
    if (song.id in signals.pinnedSongIds) out += "You pinned it to Speed Dial."
    val own = events.filter { it.songId == song.id }
    if (own.isNotEmpty()) {
        out += "You've played it all the way through ${own.size} ${if (own.size == 1) "time" else "times"}."
        val days = (epochDay(now) - epochDay(own.maxOf { it.playedAt }))
        if (days >= 14) out += "You haven't heard it in $days days."
    }
    val artistPlays = events.count { it.artist == song.artist && it.playedAt >= now - 7 * DAY_MS }
    if (artistPlays >= 2) out += "You've played ${song.artist} $artistPlays times this week."
    rankGenres(events, now).firstOrNull { it.genre == song.genre }?.let {
        val percent = (it.share * 100).toInt()
        if (percent >= 10) out += "${it.genre} is $percent% of your recent listening."
    }
    val bucket = timeBucketFor(Instant.ofEpochMilli(now).atZone(zone).hour)
    val atThisTime = own.count { timeBucketFor(Instant.ofEpochMilli(it.playedAt).atZone(zone).hour) == bucket }
    if (atThisTime >= 2) out += "You often play it in the $bucket."
    if (own.isEmpty()) out += "You haven't played it yet, so it's a chance to try something new."
    return out
}

/** Ready-made playlists that update themselves. Empty ones are left out. */
fun RecommendationEngine.smartPlaylists(
    pool: List<Song>,
    liked: Set<String>,
    events: List<ListenEvent>,
    signals: Signals,
    now: Long,
): List<SmartPlaylist> {
    val songs = pool.filter { signals.allows(it) }
    val plays = events.groupingBy { it.songId }.eachCount()
    val last = events.groupBy { it.songId }.mapValues { (_, v) -> v.maxOf { it.playedAt } }
    val week = events.filter { it.playedAt >= now - 7 * DAY_MS }.groupingBy { it.songId }.eachCount()
    val month = events.filter { it.playedAt >= now - 30 * DAY_MS }.groupingBy { it.songId }.eachCount()

    return listOf(
        SmartPlaylist(
            "on-repeat", "On repeat", "3 or more full plays in the last 7 days",
            songs.filter { (week[it.id] ?: 0) >= 3 }.sortedByDescending { week[it.id] },
        ),
        SmartPlaylist(
            "month", "This month's favourites", "Most played in the last 30 days",
            songs.filter { (month[it.id] ?: 0) > 0 }.sortedByDescending { month[it.id] }.take(50),
        ),
        SmartPlaylist(
            "liked-quiet", "Liked, but not lately", "Liked songs not played in 30 days",
            songs.filter { it.id in liked && (last[it.id] ?: 0L) < now - 30 * DAY_MS },
        ),
        SmartPlaylist(
            "rediscover", "Rediscover", "Played 3 or more times, quiet for 30 days",
            songs.filter { (plays[it.id] ?: 0) >= 3 && (last[it.id] ?: 0L) < now - 30 * DAY_MS }
                .sortedByDescending { plays[it.id] },
        ),
        SmartPlaylist(
            "never", "Never played", "Songs you haven't finished yet",
            songs.filter { it.id !in plays }.shuffled(Random(epochDay(now))).take(100),
        ),
        SmartPlaylist(
            "new", "Recently added", "Newest 50 songs on your server",
            songs.filter { !it.created.isNullOrBlank() }.sortedByDescending { it.created }.take(50),
        ),
    ).filter { it.songs.isNotEmpty() }
}
