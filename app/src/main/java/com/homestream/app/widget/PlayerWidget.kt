package com.homestream.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.homestream.app.MainActivity
import com.homestream.app.R
import com.homestream.app.playback.PlaybackService

/** Home screen widget: what's playing, with previous, play/pause and next. */
class PlayerWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        // Android asks for a fresh drawing, for example after a reboot.
        manager.updateAppWidget(ids, views(context, null, null, false))
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action == ACTION_PREVIOUS || action == ACTION_TOGGLE || action == ACTION_NEXT) {
            PlaybackService.running?.onWidgetAction(action)
        } else {
            super.onReceive(context, intent)
        }
    }

    companion object {
        const val ACTION_PREVIOUS = "com.homestream.app.widget.PREVIOUS"
        const val ACTION_TOGGLE = "com.homestream.app.widget.TOGGLE"
        const val ACTION_NEXT = "com.homestream.app.widget.NEXT"

        fun update(context: Context, title: String?, artist: String?, playing: Boolean) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, PlayerWidget::class.java))
            if (ids.isNotEmpty()) manager.updateAppWidget(ids, views(context, title, artist, playing))
        }

        private fun views(context: Context, title: String?, artist: String?, playing: Boolean): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_player)
            val open = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
            )
            views.setTextViewText(R.id.widget_title, title ?: "HomeStream")
            views.setTextViewText(R.id.widget_artist, artist ?: "Tap to open")
            views.setOnClickPendingIntent(R.id.widget_text, open)
            views.setImageViewResource(
                R.id.widget_toggle,
                if (playing) R.drawable.ic_widget_pause else R.drawable.ic_widget_play,
            )
            // With nothing loaded the buttons just open the app.
            fun button(id: Int, action: String) = views.setOnClickPendingIntent(
                id,
                if (title == null) {
                    open
                } else {
                    PendingIntent.getBroadcast(
                        context, 0,
                        Intent(context, PlayerWidget::class.java).setAction(action),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    )
                },
            )
            button(R.id.widget_previous, ACTION_PREVIOUS)
            button(R.id.widget_toggle, ACTION_TOGGLE)
            button(R.id.widget_next, ACTION_NEXT)
            return views
        }
    }
}
