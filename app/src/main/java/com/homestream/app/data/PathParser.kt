package com.homestream.app.data

/** What a song's folder path says about it: Genre/Artist/Track, read from the real file path. */
data class ParsedPath(val genre: String, val artist: String, val track: String)

/**
 * Reads the library layout `<root>/<Genre>/<Artist>/<Track.ext>` from the `path` field Navidrome
 * reports when "Report Real Path" is on.
 *
 * It counts segments from the END of the path (file, then artist folder, then genre folder), so
 * it doesn't matter what the library root is called or how deep it sits (`/music/...` inside
 * Docker, `/srv/music/...` on the host). No genre or artist names are hardcoded anywhere.
 */
object PathParser {

    fun parse(path: String?): ParsedPath? {
        if (path.isNullOrBlank()) return null
        val segments = path.replace('\\', '/').split('/').filter { it.isNotBlank() }
        if (segments.size < 3) return null

        val file = segments.last()
        val artist = segments[segments.size - 2].trim()
        val genre = segments[segments.size - 3].trim()
        if (genre.isEmpty() || artist.isEmpty()) return null

        return ParsedPath(
            genre = genre,
            artist = artist,
            track = file.substringBeforeLast('.', file).trim(),
        )
    }

    /** Number of path segments, used to spot libraries that don't follow one consistent layout. */
    fun depth(path: String?): Int? {
        if (path.isNullOrBlank()) return null
        return path.replace('\\', '/').split('/').count { it.isNotBlank() }
    }
}

private val AUDIO_EXTENSION = Regex("\\.(mp3|flac|m4a|ogg|opus|wav|aac|wma|alac|aiff?)$", RegexOption.IGNORE_CASE)

/** "Song Name.mp3" -> "Song Name". Used so file extensions never show up in the app. */
fun String.stripAudioExtension(): String = replace(AUDIO_EXTENSION, "").trim()

/**
 * Replaces the tag genre/artist with what the folders say and cleans the title.
 * Songs without a usable path keep their tag genre/artist.
 */
fun Song.withPathMeta(): Song {
    val cleaned = title.stripAudioExtension().cleanTitle()
    val parsed = PathParser.parse(path)
        ?: return if (cleaned == title) this else copy(title = cleaned)
    return copy(
        genre = parsed.genre,
        artist = parsed.artist,
        title = cleaned.ifBlank { parsed.track.cleanTitle() },
    )
}

data class PathDiagnostics(
    val total: Int,
    val withPath: Int,
    val parsed: Int,
    val distinctDepths: Int,
)

/** In-memory view of the synced library, grouped by the folder structure. */
class LibraryIndex(val songs: List<Song>) {

    private val structured: List<Song> = songs.filter { PathParser.parse(it.path) != null }

    private val byGenre: Map<String, List<Song>> = structured.groupBy { it.genre.orEmpty() }

    val genres: List<String> = byGenre.keys.sortedBy { it.lowercase() }

    val artistCount: Int = structured.map { it.genre.orEmpty() + "/" + it.artist }.distinct().size

    val diagnostics = PathDiagnostics(
        total = songs.size,
        withPath = songs.count { !it.path.isNullOrBlank() },
        parsed = structured.size,
        distinctDepths = songs.mapNotNull { PathParser.depth(it.path) }.distinct().size,
    )

    fun artistsIn(genre: String): List<String> =
        byGenre[genre].orEmpty().map { it.artist }.distinct().sortedBy { it.lowercase() }

    fun tracksBy(genre: String, artist: String): List<Song> =
        byGenre[genre].orEmpty().filter { it.artist == artist }.sortedBy { it.title.lowercase() }

    fun tracksByArtist(artist: String): List<Song> =
        structured.filter { it.artist == artist }.sortedBy { it.title.lowercase() }

    fun tracksIn(genre: String): List<Song> =
        byGenre[genre].orEmpty().sortedWith(compareBy({ it.artist.lowercase() }, { it.title.lowercase() }))
}
