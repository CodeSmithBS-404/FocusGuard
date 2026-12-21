package com.focusguard.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.focusguard.app.FocusGuardApplication
import com.focusguard.app.MainActivity
import com.focusguard.app.R
import com.focusguard.app.core.notifications.NotificationHelper
import com.focusguard.app.domain.ear.EarSafetyEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Clean Material 3 dark Home Screen Widget showing Screen Health Score, Ear Health Status,
 * Study Streak, and a 1-tap Start Pomodoro button.
 */
class FocusGuardWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                updateWidgets(context, appWidgetManager, appWidgetIds)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(
                ComponentName(context, FocusGuardWidgetProvider::class.java)
            )
            if (ids.isEmpty()) return
            CoroutineScope(Dispatchers.IO).launch {
                updateWidgets(context, manager, ids)
            }
        }

        private suspend fun updateWidgets(
            context: Context,
            manager: AppWidgetManager,
            ids: IntArray
        ) {
            val app = context.applicationContext as? FocusGuardApplication ?: return
            val settings = app.container.preferencesRepository.settings.first()
            val earToday = app.container.earHealthRepository.getToday()
            val synced = app.container.usageHistoryRepository.snapshot.value.history

            val recMin = (synced.todayDistractionSeconds / 60L).toInt()
            val budget = settings.dailyRecreationalBudgetMinutes.coerceAtLeast(15)
            val screenScore = (100 - ((recMin.toFloat() / budget.toFloat()) * 45f).toInt()).coerceIn(0, 100)

            val earMin = (earToday.totalListeningSeconds / 60L).toInt()
            val earScore = EarSafetyEngine.computeEarHealthScore(
                safeSeconds = earToday.safeSeconds,
                cautionSeconds = earToday.cautionSeconds,
                dangerSeconds = earToday.dangerSeconds,
                dailyBudgetMinutes = settings.dailyEarBudgetMinutes
            )
            val earLabel = when {
                earToday.dangerSeconds >= 180L -> "${earMin}m · High Vol"
                earScore < 70 -> "${earMin}m · Caution"
                else -> "${earMin}m · Safe"
            }
            val streakLabel = "${settings.currentStudyStreakDays}d streak"

            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(NotificationHelper.EXTRA_NAV_DESTINATION, "home")
            }
            val openPending = PendingIntent.getActivity(
                context,
                9101,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val pomodoroIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(NotificationHelper.EXTRA_NAV_DESTINATION, "study")
            }
            val pomodoroPending = PendingIntent.getActivity(
                context,
                9102,
                pomodoroIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            ids.forEach { widgetId ->
                val views = RemoteViews(context.packageName, R.layout.widget_focus_guard).apply {
                    setTextViewText(R.id.widget_health_score, "$screenScore/100")
                    setTextViewText(R.id.widget_ear_status, earLabel)
                    setTextViewText(R.id.widget_streak, streakLabel)
                    setOnClickPendingIntent(R.id.widget_root, openPending)
                    setOnClickPendingIntent(R.id.widget_start_pomodoro, pomodoroPending)
                }
                runCatching { manager.updateAppWidget(widgetId, views) }
            }
        }
    }
}
