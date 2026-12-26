package com.homestream.app.reco

import com.homestream.app.data.db.ListenEvent
import com.homestream.app.data.db.SongHistory

/** One line of the listening history: an open, and whether that open turned into a Full Play. */
data class HistoryRow(val entry: SongHistory, val fullPlay: Boolean)

object HistoryMatcher {

    /**
     * An open counts as a Full Play when a Full Play of the same song was recorded after it
     * opened and before the next time that song was opened.
     */
    fun match(history: List<SongHistory>, listens: List<ListenEvent>): List<HistoryRow> {
        val listensBySong = listens.groupBy { it.songId }
        val opensBySong = history.groupBy { it.songId }.mapValues { (_, rows) -> rows.map { it.openedAt }.sorted() }

        return history.map { row ->
            val nextOpen = opensBySong.getValue(row.songId).firstOrNull { it > row.openedAt } ?: Long.MAX_VALUE
            val full = listensBySong[row.songId].orEmpty()
                .any { it.playedAt >= row.openedAt && it.playedAt <= nextOpen }
            HistoryRow(row, full)
        }
    }
}
