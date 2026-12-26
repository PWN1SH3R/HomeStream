package com.homestream.app.data

import android.content.Context
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** The last synced song list, so the app opens instantly and works without the server. */
class LibraryCache(context: Context) {

    private val file = File(context.filesDir, "library.json")
    private val serializer = ListSerializer(Song.serializer())
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun load(): List<Song>? = withContext(Dispatchers.IO) {
        runCatching { json.decodeFromString(serializer, file.readText()) }.getOrNull()
    }

    suspend fun save(songs: List<Song>) {
        withContext(Dispatchers.IO) {
            runCatching {
                val temp = File(file.path + ".tmp")
                temp.writeText(json.encodeToString(serializer, songs))
                temp.renameTo(file)
            }
        }
    }

    fun clear() {
        file.delete()
    }
}
