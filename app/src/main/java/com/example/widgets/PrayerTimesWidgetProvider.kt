package com.example.widgets

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class PrayerTimesWidgetProvider : AppWidgetProvider() {

  override fun onUpdate(
    context: Context,
    appWidgetManager: AppWidgetManager,
    appWidgetIds: IntArray,
  ) {
    refreshAsync(context)
  }

  override fun onReceive(context: Context, intent: Intent) {
    super.onReceive(context, intent)
    if (intent.action == PrayerWidgetUpdater.ACTION_REFRESH_WIDGETS) {
      refreshAsync(context)
    }
  }

  private fun refreshAsync(context: Context) {
    val appContext = context.applicationContext
    val pendingResult = goAsync()
    CoroutineScope(Dispatchers.IO).launch {
      try {
        PrayerWidgetUpdater.updateAllWidgetsFromRepository(appContext)
      } catch (_: Exception) {
        // Never crash launcher widget host
      } finally {
        pendingResult.finish()
      }
    }
  }
}
