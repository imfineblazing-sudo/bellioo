package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.LocalConfigCache
import com.example.model.BellioConfig
import com.example.model.BellioI18n
import com.example.model.ScheduleEngine
import com.example.model.ScheduleMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BellioWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val cfg = LocalConfigCache(context.applicationContext).load()
                appWidgetIds.forEach { widgetId ->
                    val options = appWidgetManager.getAppWidgetOptions(widgetId)
                    val views = buildRemoteViews(context, cfg, options)
                    appWidgetManager.updateAppWidget(widgetId, views)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val cfg = LocalConfigCache(context.applicationContext).load()
                val views = buildRemoteViews(context, cfg, newOptions)
                appWidgetManager.updateAppWidget(appWidgetId, views)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, BellioWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return
            val intent = Intent(context, BellioWidgetProvider::class.java).apply {
                action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
            }
            context.sendBroadcast(intent)
        }

        fun buildRemoteViews(
            context: Context,
            cfg: BellioConfig,
            options: Bundle?
        ): RemoteViews {
            val isForest = cfg.theme == "forest"
            val accentColor = Color.parseColor(if (isForest) "#6F9B7A" else "#FF9F43")
            val countdownColor = Color.parseColor(if (isForest) "#DCE5DE" else "#FFB66D")
            val doneEmoji = if (isForest) "🌲" else "🍊"

            val dict = BellioI18n.of(cfg.lang)
            val nowMs = System.currentTimeMillis()
            val plan = ScheduleEngine.plan(nowMs, cfg, dict)
            val hero = ScheduleEngine.heroData(plan, nowMs, doneEmoji, dict)

            val minWidth = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 220) ?: 220
            val showUpcoming = minWidth >= 200

            val views = RemoteViews(context.packageName, R.layout.widget_bellio)
            views.setInt(
                R.id.widget_root,
                "setBackgroundResource",
                if (isForest) R.drawable.widget_bg_forest else R.drawable.widget_bg_orange
            )
            views.setInt(
                R.id.widget_chip,
                "setBackgroundResource",
                if (isForest) R.drawable.widget_chip_forest else R.drawable.widget_chip_orange
            )
            views.setTextColor(R.id.widget_chip, accentColor)
            views.setTextColor(R.id.widget_countdown, countdownColor)
            views.setTextColor(R.id.widget_upcoming_heading, accentColor)

            val chipLabel = if (hero.chip == dict.over) dict.done else hero.chip
            views.setTextViewText(R.id.widget_chip, chipLabel)
            views.setTextViewText(R.id.widget_extra, hero.extra ?: "")
            views.setTextViewText(R.id.widget_title, "${hero.emoji} ${hero.title}".trim())

            val timeSpan = hero.activeLesson?.let { "${it.startText}–${it.endText}" } ?: ""
            val subtitle = listOf(hero.subtitle, timeSpan).filter { it.isNotBlank() }.joinToString(" • ")
            views.setTextViewText(R.id.widget_subtitle, subtitle)

            if (hero.targetTimeMs != null && hero.countdownLabel != null) {
                val mins = ScheduleEngine.formatMinutesRemaining(hero.targetTimeMs, nowMs)
                views.setTextViewText(R.id.widget_countdown, "${mins}m ${hero.countdownLabel}")
                views.setViewVisibility(R.id.widget_countdown, View.VISIBLE)
            } else {
                views.setTextViewText(R.id.widget_countdown, hero.dateLabel)
                views.setViewVisibility(R.id.widget_countdown, View.VISIBLE)
            }

            if (hero.progress != null) {
                views.setProgressBar(
                    R.id.widget_progress,
                    100,
                    (hero.progress * 100f).toInt().coerceIn(0, 100),
                    false
                )
                views.setViewVisibility(R.id.widget_progress, View.VISIBLE)
            } else {
                views.setViewVisibility(R.id.widget_progress, View.GONE)
            }

            if (showUpcoming) {
                views.setViewVisibility(R.id.widget_upcoming_container, View.VISIBLE)
                val headingText = if (plan.mode == ScheduleMode.OFF) hero.dayName else dict.ui.upcomingHeading
                views.setTextViewText(R.id.widget_upcoming_heading, headingText.uppercase())

                val startFrom = (hero.activeLesson?.index ?: -1) + 1
                val upcoming = plan.lessons.filter { it.index >= startFrom }.take(3)
                val rowIds = listOf(R.id.widget_next_1, R.id.widget_next_2, R.id.widget_next_3)
                if (upcoming.isEmpty()) {
                    views.setTextViewText(R.id.widget_next_1, dict.last)
                    views.setViewVisibility(R.id.widget_next_1, View.VISIBLE)
                    views.setViewVisibility(R.id.widget_next_2, View.GONE)
                    views.setViewVisibility(R.id.widget_next_3, View.GONE)
                } else {
                    rowIds.forEachIndexed { idx, viewId ->
                        val item = upcoming.getOrNull(idx)
                        if (item != null) {
                            views.setTextViewText(viewId, "${item.emoji} ${item.name} • ${item.startText}")
                            views.setViewVisibility(viewId, View.VISIBLE)
                        } else {
                            views.setViewVisibility(viewId, View.GONE)
                        }
                    }
                }
            } else {
                views.setViewVisibility(R.id.widget_upcoming_container, View.GONE)
            }

            val launchIntent = Intent(context, MainActivity::class.java)
            val pi = PendingIntent.getActivity(
                context,
                0,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, pi)

            return views
        }
    }
}
