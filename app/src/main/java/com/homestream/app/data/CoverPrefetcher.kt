package com.homestream.app.data

import android.content.Context
import android.net.ConnectivityManager
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest

/** Saves covers ahead of time so the library has artwork offline. Skipped on metered connections. */
object CoverPrefetcher {
    suspend fun run(context: Context, songs: List<Song>, client: SubsonicClient) {
        val network = context.getSystemService(ConnectivityManager::class.java)
        for (id in songs.mapNotNull { it.coverArt }.distinct()) {
            if (network.isActiveNetworkMetered) return
            val request = ImageRequest.Builder(context)
                .data(client.coverUrl(id, 300))
                .size(64) // the full file is saved; only a tiny copy is decoded
                .memoryCachePolicy(CachePolicy.DISABLED)
                .build()
            context.imageLoader.execute(request)
        }
    }
}
