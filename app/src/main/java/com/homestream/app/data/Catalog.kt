package com.homestream.app.data

import java.text.Normalizer

/** A named set of songs with its own page: for example a genre. */
data class SongList(val title: String, val subtitle: String, val songs: List<Song>)

data class ArtistGroup(val name: String, val coverArt: String?, val songCount: Int)

fun artistsOf(songs: List<Song>): List<ArtistGroup> = songs
    .filter { it.artist.isNotBlank() }
    .groupBy { it.artist }
    .map { (name, tracks) -> ArtistGroup(name, tracks.firstNotNullOfOrNull { it.coverArt }, tracks.size) }
    .sortedBy { it.name.lowercase() }

private val MARKS = Regex("\\p{Mn}+")
private val APOSTROPHES = Regex("['\u2019]")
private val SEPARATORS = Regex("[^\\p{L}\\p{N}]+")

/** Lower case, no accents or punctuation: "Beyoncé - Don't" -> "beyonce dont". */
fun searchKey(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFD)
    .replace(MARKS, "")
    .lowercase()
    .replace(APOSTROPHES, "")
    .replace(SEPARATORS, " ")
    .trim()

/** True when the two words differ by one typo: a wrong, missing, extra or swapped letter. */
internal fun oneTypo(a: String, b: String): Boolean {
    if (a == b) return true
    if (kotlin.math.abs(a.length - b.length) > 1) return false
    var i = 0
    while (i < a.length && i < b.length && a[i] == b[i]) i++
    return when {
        a.length > b.length -> a.substring(i + 1) == b.substring(i)
        a.length < b.length -> a.substring(i) == b.substring(i + 1)
        else -> a.substring(i + 1) == b.substring(i + 1) ||
            (i + 1 < a.length && a[i] == b[i + 1] && a[i + 1] == b[i] && a.substring(i + 2) == b.substring(i + 2))
    }
}

private fun wordScore(token: String, words: List<String>): Int = when {
    words.any { it == token } -> 10
    words.any { it.startsWith(token) } -> 7
    words.any { it.contains(token) } -> 4
    token.length >= 4 && words.any { oneTypo(token, it) || (it.length > token.length && oneTypo(token, it.take(token.length))) } -> 2
    else -> 0
}

/** Search over the whole library, built once so typing stays quick. */
class SearchIndex(songs: List<Song>) {

    private class Entry(val song: Song, val title: List<String>, val artist: List<String>, val other: List<String>)

    private val entries = songs.map {
        Entry(
            it,
            searchKey(it.title).split(' '),
            searchKey(it.artist).split(' '),
            searchKey(it.album + " " + it.genre.orEmpty()).split(' '),
        )
    }

    /** Best matches first. Every word typed has to match something. */
    fun search(query: String, limit: Int = 60): List<Song> {
        val tokens = searchKey(query).split(' ').filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return emptyList()
        return entries.mapNotNull { e ->
            var total = 0
            for (token in tokens) {
                val best = maxOf(
                    wordScore(token, e.title) * 3,
                    wordScore(token, e.artist) * 2,
                    wordScore(token, e.other),
                )
                if (best == 0) return@mapNotNull null
                total += best
            }
            e.song to total
        }
            .sortedWith(compareByDescending<Pair<Song, Int>> { it.second }.thenBy { it.first.title.lowercase() })
            .take(limit)
            .map { it.first }
    }
}
