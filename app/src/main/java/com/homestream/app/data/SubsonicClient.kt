package com.homestream.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

@Serializable
data class Album(
    val id: String,
    val name: String = "",
    val artist: String = "",
    val coverArt: String? = null,
    val songCount: Int = 0,
    val year: Int = 0,
)

/** Loudness tags read from the file, in dB. */
@Serializable
data class ReplayGain(val trackGain: Float? = null)

@Serializable
data class Song(
    val id: String,
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val track: Int = 0,
    val duration: Int = 0,
    val coverArt: String? = null,
    val albumId: String? = null,
    val genre: String? = null,
    val bitRate: Int = 0,
    val suffix: String? = null,
    val path: String? = null,
    /** When the file was added to the server (ISO 8601). Used for New Additions. */
    val created: String? = null,
    val replayGain: ReplayGain? = null,
)

data class SearchResult(
    val songs: List<Song> = emptyList(),
    val albums: List<Album> = emptyList(),
)

private val json = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
}

private fun normalise(server: String): String {
    val s = server.trim().trimEnd('/')
    return if (s.startsWith("http://") || s.startsWith("https://")) s else "http://$s"
}

private fun md5(s: String): String =
    MessageDigest.getInstance("MD5").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

data class LyricLine(val startMs: Long?, val text: String)

data class Lyrics(val synced: Boolean, val lines: List<LyricLine>)

/** The server answered but refused the request (for example, a wrong password). */
class ServerRejected(message: String) : Exception(message)

/**
 * Minimal client for the Subsonic API, which Navidrome implements.
 *
 * Auth uses the salted-token scheme (token = md5(password + salt)), so the password itself is
 * never put in a URL. The salt is derived from the server and username so that cover-art URLs
 * stay identical between launches, which lets cached artwork load without the server.
 */
class SubsonicClient(server: String, private val user: String, password: String) {

    private val base: HttpUrl = normalise(server).toHttpUrl()
    private val salt: String = md5("homestream|$base|$user").take(16)
    private val token: String = md5(password + salt)

    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private fun url(endpoint: String, params: Map<String, String> = emptyMap()): HttpUrl =
        base.newBuilder()
            .addPathSegments("rest/$endpoint")
            .addQueryParameter("u", user)
            .addQueryParameter("t", token)
            .addQueryParameter("s", salt)
            .addQueryParameter("v", "1.16.1")
            .addQueryParameter("c", "HomeStream")
            .addQueryParameter("f", "json")
            .apply { params.forEach { (k, v) -> addQueryParameter(k, v) } }
            .build()

    private suspend fun call(endpoint: String, params: Map<String, String> = emptyMap()): JsonObject =
        withContext(Dispatchers.IO) {
            val request = Request.Builder().url(url(endpoint, params)).build()
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) error("Server replied HTTP ${response.code}")
                val text = response.body?.string() ?: error("Empty response from server")
                val root = json.parseToJsonElement(text).jsonObject["subsonic-response"]?.jsonObject
                    ?: error("That doesn't look like a Subsonic/Navidrome server")
                if (root["status"]?.jsonPrimitive?.content != "ok") {
                    val message = root["error"]?.jsonObject?.get("message")?.jsonPrimitive?.content
                    throw ServerRejected(message ?: "The server rejected the request")
                }
                root
            }
        }

    /** Throws if the server is unreachable or the credentials are wrong. */
    suspend fun ping() {
        call("ping")
    }

    suspend fun albums(size: Int = 500): List<Album> {
        val root = call(
            "getAlbumList2",
            mapOf("type" to "alphabeticalByName", "size" to size.toString()),
        )
        val albums = root["albumList2"]?.jsonObject?.get("album") ?: return emptyList()
        return json.decodeFromJsonElement<List<Album>>(albums)
    }

    suspend fun album(id: String): List<Song> {
        val root = call("getAlbum", mapOf("id" to id))
        val songs = root["album"]?.jsonObject?.get("song") ?: return emptyList()
        return json.decodeFromJsonElement<List<Song>>(songs).map { it.withPathMeta() }
    }

    suspend fun search(query: String): SearchResult {
        val root = call(
            "search3",
            mapOf(
                "query" to query,
                "songCount" to "40",
                "albumCount" to "10",
                "artistCount" to "0",
            ),
        )
        val result = root["searchResult3"]?.jsonObject ?: return SearchResult()
        val songs = (result["song"]?.let { json.decodeFromJsonElement<List<Song>>(it) } ?: emptyList())
            .map { it.withPathMeta() }
        val albums = result["album"]?.let { json.decodeFromJsonElement<List<Album>>(it) } ?: emptyList()
        return SearchResult(songs, albums)
    }

    /**
     * Every song on the server, via search3 with an empty query (Navidrome returns the whole
     * library for that), fetched in pages. Genre and artist come from each song's folder path.
     */
    suspend fun allSongs(pageSize: Int = 500): List<Song> {
        val all = ArrayList<Song>()
        var offset = 0
        while (offset < 200_000) {
            val root = call(
                "search3",
                mapOf(
                    "query" to "",
                    "songCount" to pageSize.toString(),
                    "songOffset" to offset.toString(),
                    "albumCount" to "0",
                    "artistCount" to "0",
                ),
            )
            val page = root["searchResult3"]?.jsonObject?.get("song")
                ?.let { json.decodeFromJsonElement<List<Song>>(it) }
                ?: emptyList()
            all += page.map { it.withPathMeta() }
            if (page.size < pageSize) break
            offset += pageSize
        }
        return all
    }

    /** Lyrics Navidrome found in the file's tags or a matching .lrc file, or null if it has none. */
    suspend fun lyrics(songId: String): Lyrics? {
        val root = call("getLyricsBySongId", mapOf("id" to songId))
        val all = root["lyricsList"]?.jsonObject?.get("structuredLyrics")?.jsonArray
            ?.map { it.jsonObject }.orEmpty()
        // Prefer a timed version when the file has both.
        val best = all.firstOrNull { it["synced"]?.jsonPrimitive?.content == "true" }
            ?: all.firstOrNull() ?: return null
        val synced = best["synced"]?.jsonPrimitive?.content == "true"
        val offset = best["offset"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L
        val lines = best["line"]?.jsonArray?.map { element ->
            val line = element.jsonObject
            val start = line["start"]?.jsonPrimitive?.content?.toLongOrNull()
            LyricLine(
                startMs = if (synced) start?.let { (it - offset).coerceAtLeast(0) } else null,
                text = line["value"]?.jsonPrimitive?.content.orEmpty(),
            )
        }.orEmpty()
        return if (lines.isEmpty()) null else Lyrics(synced, lines)
    }

    fun streamUrl(songId: String): String = url("stream", mapOf("id" to songId)).toString()

    fun coverUrl(coverId: String?, size: Int = 500): String? =
        coverId?.let { url("getCoverArt", mapOf("id" to it, "size" to size.toString())).toString() }
}
