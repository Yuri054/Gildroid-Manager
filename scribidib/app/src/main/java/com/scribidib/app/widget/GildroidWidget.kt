package com.scribidib.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.scribidib.app.R
import kotlin.concurrent.thread

/** What a widget shows: a big line, a smaller one under it, an optional bar and the streak. */
data class WidgetContent(
    val headline: String,
    val detail: String,
    /** 0 to 1, or null for no bar. */
    val progress: Double? = null,
    val streak: Int = 0,
)

/**
 * The Gildroid home-screen widget: the app's name and streak along the top, then [WidgetContent].
 * Each app subclasses it with its own [content]. It refreshes every half hour, and whenever the app
 * calls [refresh] (on leaving the app), so it's never far behind.
 */
abstract class GildroidWidget : AppWidgetProvider() {
    /** Reads the app's data. Called off the main thread. */
    abstract fun content(context: Context): WidgetContent

    /** What a tap opens: the app, unless overridden. */
    open fun tapIntent(context: Context): Intent? =
        context.packageManager.getLaunchIntentForPackage(context.packageName)

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        thread(name = "widget") {
            try {
                val content = runCatching { content(context) }
                    .getOrElse { WidgetContent(context.getString(R.string.app_name), "Tap to open") }
                val views = views(context, content)
                ids.forEach { manager.updateAppWidget(it, views) }
            } finally {
                pending.finish()
            }
        }
    }

    private fun views(context: Context, c: WidgetContent) = RemoteViews(context.packageName, R.layout.gildroid_widget).apply {
        setTextViewText(R.id.widget_headline, c.headline)
        setTextViewText(R.id.widget_detail, c.detail)
        setViewVisibility(R.id.widget_detail, if (c.detail.isBlank()) View.GONE else View.VISIBLE)
        if (c.streak > 0) {
            setTextViewText(R.id.widget_streak, if (c.streak == 1) "1 day" else "${c.streak} days")
            setViewVisibility(R.id.widget_streak, View.VISIBLE)
        } else {
            setViewVisibility(R.id.widget_streak, View.GONE)
        }
        if (c.progress != null) {
            setProgressBar(R.id.widget_progress, 1000, (c.progress.coerceIn(0.0, 1.0) * 1000).toInt(), false)
            setViewVisibility(R.id.widget_progress, View.VISIBLE)
        } else {
            setViewVisibility(R.id.widget_progress, View.GONE)
        }
        tapIntent(context)?.let { intent ->
            val pi = PendingIntent.getActivity(
                context, 0, intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            setOnClickPendingIntent(android.R.id.background, pi)
        }
    }

    companion object {
        /** Redraws every widget of [cls] on the home screen; does nothing if there are none. */
        fun refresh(context: Context, cls: Class<out GildroidWidget>) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = runCatching { manager.getAppWidgetIds(ComponentName(context, cls)) }.getOrNull()
            if (ids == null || ids.isEmpty()) return
            context.sendBroadcast(
                Intent(context, cls)
                    .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids),
            )
        }
    }
}
