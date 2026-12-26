package com.homestream.app.data

// Junk that download sites and video rips leave in titles. Only exact bracketed phrases are
// removed, so "(Remix)", "(Live)" and "(feat. X)" are kept.
private val BRACKET_JUNK = Regex(
    "\\s*[(\\[{]\\s*(official\\s+(music\\s+|lyrics?\\s+|hd\\s+)?(video|audio|visuali[sz]er)|" +
        "lyrics?(\\s+video)?|music\\s+video|audio|hd|hq|4k|\\d{2,3}\\s?kbps)\\s*[)\\]}]",
    RegexOption.IGNORE_CASE,
)
private val SITE_PREFIX = Regex("^\\s*(y2mate(\\.com)?|yt1s(\\.com)?|snaptube|spotifydown(\\.com)?)\\s*[-_]\\s*", RegexOption.IGNORE_CASE)
private val BITRATE_SUFFIX = Regex("[\\s_-]+\\d{2,3}\\s?kbps\\s*$", RegexOption.IGNORE_CASE)

/** "y2mate.com - Song (Official Video)" -> "Song". Never returns an empty string for a non-empty title. */
fun String.cleanTitle(): String {
    var out = replace(SITE_PREFIX, "").replace(BRACKET_JUNK, "").replace(BITRATE_SUFFIX, "")
    if (' ' !in out) out = out.replace('_', ' ')
    return out.trim().ifEmpty { trim() }
}
