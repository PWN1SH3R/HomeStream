package com.homestream.app

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import java.io.File
import kotlin.concurrent.thread

private const val COVER_CACHE_BYTES = 500L * 1024 * 1024

/**
 * The only thing stored for offline use is cover art, capped at 500 MB (oldest dropped first).
 * Music is always streamed.
 */
class HomeStreamApp : Application(), ImageLoaderFactory {

    override fun onCreate() {
        super.onCreate()
        // Version 0.2 cached songs; free that space.
        thread {
            File(filesDir, "audio").deleteRecursively()
            deleteDatabase("exoplayer_internal.db")
        }
    }

    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .diskCache {
                DiskCache.Builder()
                    .directory(File(filesDir, "covers")) // filesDir: Android won't purge it on its own
                    .maxSizeBytes(COVER_CACHE_BYTES)
                    .build()
            }
            .respectCacheHeaders(false)
            .crossfade(true)
            .build()
}
