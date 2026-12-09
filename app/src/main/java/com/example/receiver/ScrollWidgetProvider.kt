package com.example.receiver

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.RemoteViews
import com.example.R
import com.example.ScrollApplication
import com.example.data.DailyScroll
import com.example.ui.components.brainLevelFor
import com.example.ui.components.mascotMoodFor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Calendar
import kotlin.math.max

class ScrollWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        updateWidgets(context, appWidgetManager, appWidgetIds)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        updateWidgets(context, appWidgetManager, intArrayOf(appWidgetId))
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == "com.example.ACTION_COUNT_UPDATED" || intent.action == AppWidgetManager.ACTION_APPWIDGET_UPDATE) {
            val appWidgetManager = AppWidgetManager.getInstance(context)
            val appWidgetIds = appWidgetManager.getAppWidgetIds(
                ComponentName(context, ScrollWidgetProvider::class.java)
            )
            updateWidgets(context, appWidgetManager, appWidgetIds)
        }
    }

    private fun updateWidgets(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        if (appWidgetIds.isEmpty()) return
        val repository = (context.applicationContext as ScrollApplication).repository
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val todayScroll = try {
                    withTimeoutOrNull(1000L) {
                        repository.getTodayScrollFlow().first()
                    } ?: DailyScroll(date = repository.getTodayDateString())
                } catch (_: Exception) {
                    DailyScroll(date = repository.getTodayDateString())
                }

                val dailyGoal = try {
                    withTimeoutOrNull(1000L) {
                        repository.preferencesManager.dailyGoalFlow.first()
                    } ?: 200
                } catch (_: Exception) {
                    200
                }

                val streak = try {
                    withTimeoutOrNull(1000L) {
                        repository.preferencesManager.currentStreakFlow.first()
                    } ?: 0
                } catch (_: Exception) {
                    0
                }

                val isOver = todayScroll.total >= dailyGoal && dailyGoal > 0
                val left = max(0, dailyGoal - todayScroll.total)
                val over = max(0, todayScroll.total - dailyGoal)
                val statusLine = when {
                    over > 0 -> "$over over $dailyGoal 😴"
                    isOver -> "Limit hit 😴"
                    else -> "$left left of $dailyGoal"
                }

                val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                val sceneBgRes = when {
                    isOver -> R.drawable.widget_bg_losing
                    streak > 0 && todayScroll.total < dailyGoal * 0.35f -> R.drawable.widget_bg_win
                    hour in 6..18 -> R.drawable.widget_bg_morning
                    else -> R.drawable.widget_background
                }
                val ratio = if (dailyGoal > 0) todayScroll.total.toFloat() / dailyGoal.toFloat() else 0f
                val estimatedMinutes = (todayScroll.total * 12) / 60
                val mood = mascotMoodFor(ratio, estimatedMinutes)
                val mascotRes = when (brainLevelFor(mood)) {
                    1 -> R.drawable.brain_widget_1
                    2 -> R.drawable.brain_widget_2
                    3 -> R.drawable.brain_widget_3
                    4 -> R.drawable.brain_widget_4
                    else -> R.drawable.brain_widget_5
                }

                val mainActivityIntent = Intent(context, Class.forName("com.example.MainActivity")).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val pendingIntent = PendingIntent.getActivity(
                    context,
                    0,
                    mainActivityIntent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )

                appWidgetIds.forEach { appWidgetId ->
                    val options = appWidgetManager.getAppWidgetOptions(appWidgetId)
                    val minWidthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 110)
                    val isMedium = minWidthDp >= 200
                    val layoutRes = if (isMedium) R.layout.scroll_widget_medium else R.layout.scroll_widget

                    val views = RemoteViews(context.packageName, layoutRes)
                    views.setInt(R.id.widget_root, "setBackgroundResource", sceneBgRes)
                    views.setImageViewResource(R.id.widget_mascot_icon, mascotRes)
                    views.setTextViewText(
                        R.id.widget_title,
                        if (isMedium) "Scroly • 🔥 $streak streak" else "Scroly 🔥 $streak"
                    )
                    views.setTextViewText(R.id.widget_total_count, "${todayScroll.total}")
                    views.setTextViewText(R.id.widget_status_line, statusLine)
                    views.setTextViewText(R.id.widget_instagram_count, "IG ${todayScroll.instagram}")
                    views.setTextViewText(R.id.widget_youtube_count, "YT ${todayScroll.youtube}")
                    views.setTextViewText(R.id.widget_facebook_count, "FB ${todayScroll.facebook}")

                    views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)
                    views.setOnClickPendingIntent(R.id.total_container, pendingIntent)

                    appWidgetManager.updateAppWidget(appWidgetId, views)
                }
            } catch (e: Exception) {
                android.util.Log.e("ScrollWidget", "Error updating widgets", e)
            }
        }
    }

    companion object {
        fun updateAllWidgets(context: Context) {
            val intent = Intent(context, ScrollWidgetProvider::class.java).apply {
                action = "com.example.ACTION_COUNT_UPDATED"
            }
            context.sendBroadcast(intent)
        }
    }
}
