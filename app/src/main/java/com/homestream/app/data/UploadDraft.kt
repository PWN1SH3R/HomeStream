package com.homestream.app.data

import android.net.Uri

/** What the user has chosen to upload. The server side arrives in Phase 3. */
data class UploadDraft(
    val uri: Uri,
    val fileName: String,
    val genre: String,
    val artist: String,
)
