package com.example.receiver

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.R
import com.example.ScrollApplication
import com.example.data.DailyScroll
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class ScrollWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        // Trigger background update
        updateWidgets(context, appWidgetManager, appWidgetIds)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        // Check for counts changed broadcasts or general updates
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
                // Safeguard against DB or DataStore blocking with 1s timeout and fallback
                val todayScroll = try {
                    withTimeoutOrNull(1000L) {
                        repository.getTodayScrollFlow().first()
                    } ?: DailyScroll(date = repository.getTodayDateString())
                } catch (e: Exception) {
                    DailyScroll(date = repository.getTodayDateString())
                }

                val dailyGoal = try {
                    withTimeoutOrNull(1000L) {
                        repository.preferencesManager.dailyGoalFlow.first()
                    } ?: 200
                } catch (e: Exception) {
                    200
                }

                appWidgetIds.forEach { appWidgetId ->
                    val views = RemoteViews(context.packageName, R.layout.scroll_widget)

                    // Set counts and labels
                    views.setTextViewText(R.id.widget_title, "Scroll")
                    views.setTextViewText(R.id.widget_total_count, "${todayScroll.total} / $dailyGoal")
                    views.setTextViewText(R.id.widget_instagram_count, todayScroll.instagram.toString())
                    views.setTextViewText(R.id.widget_youtube_count, todayScroll.youtube.toString())
                    views.setTextViewText(R.id.widget_facebook_count, todayScroll.facebook.toString())

                    // PendingIntent to launch App when clicked
                    val mainActivityIntent = Intent(context, Class.forName("com.example.MainActivity")).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    }
                    val pendingIntent = PendingIntent.getActivity(
                        context,
                        0,
                        mainActivityIntent,
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                    )
                    // Set onClick click listener for entire widget root and total container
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
