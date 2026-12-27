package com.example.widgets

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.AdhkarRepository
import com.example.model.PrayerId
import com.example.model.PrayerSchedule
import com.example.model.PrayerSettings
import com.example.notifications.AzkarNotificationManager
import com.example.security.IntentSecurityHelper
import com.example.util.AdhanCalculator
import kotlinx.coroutines.flow.first

data class PrayerWidgetSnapshot(
  val locationTitle: String,
  val nextPrayerId: PrayerId,
  val nextPrayerLabelAr: String,
  val nextPrayerTimeFormatted: String,
  val nextPrayerTimeMillis: Long,
  val isTomorrow: Boolean,
  val timesByPrayerId: Map<PrayerId, String>,
  val schedule: PrayerSchedule,
)

object PrayerWidgetUpdater {

  const val ACTION_REFRESH_WIDGETS = "com.aistudio.azkari.action.REFRESH_WIDGETS"
  private const val WIDGET_CLICK_REQUEST_CODE = 7701
  private const val WIDGET_REFRESH_REQUEST_CODE = 7702
  private const val WIDGET_BOUNDARY_ALARM_CODE = 7703

  private const val COLOR_GOLD = 0xFFD4AF37.toInt()
  private const val COLOR_WHITE = 0xFFFFFFFF.toInt()
  private const val COLOR_MUTED = 0xFF9FB8AA.toInt()

  fun buildSnapshot(
    settings: PrayerSettings,
    nowMillis: Long = System.currentTimeMillis(),
  ): PrayerWidgetSnapshot {
    val schedule = AdhanCalculator.calculateSchedule(settings, nowMillis)
    val upcoming = schedule.entries.firstOrNull { it.timeMillis > nowMillis }
    val nextPrayerId = upcoming?.prayerId ?: PrayerId.FAJR
    val nextPrayerTimeFormatted = upcoming?.formattedTime ?: schedule.tomorrowFajrFormatted
    val nextPrayerTimeMillis = upcoming?.timeMillis ?: schedule.tomorrowFajrMillis
    val timesMap = schedule.entries.associate { it.prayerId to it.formattedTime }
    return PrayerWidgetSnapshot(
      locationTitle = settings.resolvedLocationTitle(),
      nextPrayerId = nextPrayerId,
      nextPrayerLabelAr = nextPrayerId.labelAr,
      nextPrayerTimeFormatted = nextPrayerTimeFormatted,
      nextPrayerTimeMillis = nextPrayerTimeMillis,
      isTomorrow = upcoming == null,
      timesByPrayerId = timesMap,
      schedule = schedule,
    )
  }

  fun hasAnyActiveWidgets(context: Context): Boolean {
    val manager = AppWidgetManager.getInstance(context) ?: return false
    val nextIds = manager.getAppWidgetIds(ComponentName(context, PrayerNextWidgetProvider::class.java))
    val timesIds = manager.getAppWidgetIds(ComponentName(context, PrayerTimesWidgetProvider::class.java))
    return nextIds.isNotEmpty() || timesIds.isNotEmpty()
  }

  suspend fun updateAllWidgetsFromRepository(context: Context, nowMillis: Long = System.currentTimeMillis()) {
    val appContext = context.applicationContext
    if (!hasAnyActiveWidgets(appContext)) return
    val repo = AdhkarRepository(appContext)
    if (IntentSecurityHelper.getCachedInstallSecret() == null) {
      repo.ensureInternalIntentSecret()
    }
    val prayerSettings = repo.prayerSettingsFlow.first()
    updateAllWidgets(appContext, prayerSettings, nowMillis)
  }

  fun updateAllWidgets(
    context: Context,
    prayerSettings: PrayerSettings,
    nowMillis: Long = System.currentTimeMillis(),
  ) {
    val appContext = context.applicationContext
    val manager = AppWidgetManager.getInstance(appContext) ?: return
    val nextIds = manager.getAppWidgetIds(ComponentName(appContext, PrayerNextWidgetProvider::class.java))
    val timesIds = manager.getAppWidgetIds(ComponentName(appContext, PrayerTimesWidgetProvider::class.java))
    if (nextIds.isEmpty() && timesIds.isEmpty()) return

    val snapshot = buildSnapshot(prayerSettings, nowMillis)
    val openPrayerIntent = buildOpenPrayerPendingIntent(appContext)
    val refreshIntent = buildRefreshPendingIntent(appContext)

    if (nextIds.isNotEmpty()) {
      val views = buildNextPrayerRemoteViews(appContext, snapshot, nowMillis, openPrayerIntent)
      manager.updateAppWidget(nextIds, views)
    }
    if (timesIds.isNotEmpty()) {
      val views = buildFullPrayerTimesRemoteViews(
        context = appContext,
        snapshot = snapshot,
        nowMillis = nowMillis,
        openPrayerIntent = openPrayerIntent,
        refreshIntent = refreshIntent,
      )
      manager.updateAppWidget(timesIds, views)
    }

    scheduleNextBoundaryRefresh(appContext, snapshot.nextPrayerTimeMillis, nowMillis)
  }

  private fun buildNextPrayerRemoteViews(
    context: Context,
    snapshot: PrayerWidgetSnapshot,
    nowMillis: Long,
    openPrayerIntent: PendingIntent,
  ): RemoteViews {
    val views = RemoteViews(context.packageName, R.layout.widget_prayer_next)
    val subtitle = "الأذان القادم • ${snapshot.locationTitle}"
    views.setTextViewText(R.id.widget_next_location, subtitle)
    views.setTextViewText(R.id.widget_next_prayer_name, snapshot.nextPrayerLabelAr)
    views.setTextViewText(R.id.widget_next_prayer_time, snapshot.nextPrayerTimeFormatted)
    bindCountdownChronometer(views, R.id.widget_next_countdown, snapshot.nextPrayerTimeMillis, nowMillis)
    views.setOnClickPendingIntent(R.id.widget_next_root, openPrayerIntent)
    return views
  }

  private fun buildFullPrayerTimesRemoteViews(
    context: Context,
    snapshot: PrayerWidgetSnapshot,
    nowMillis: Long,
    openPrayerIntent: PendingIntent,
    refreshIntent: PendingIntent,
  ): RemoteViews {
    val views = RemoteViews(context.packageName, R.layout.widget_prayer_times)
    views.setTextViewText(R.id.widget_times_location, snapshot.locationTitle)
    views.setTextViewText(R.id.widget_times_next_label, snapshot.nextPrayerLabelAr)
    bindCountdownChronometer(views, R.id.widget_times_countdown, snapshot.nextPrayerTimeMillis, nowMillis)

    val slots = listOf(
      Triple(PrayerId.FAJR, R.id.widget_slot_fajr, R.id.widget_label_fajr to R.id.widget_time_fajr),
      Triple(PrayerId.SUNRISE, R.id.widget_slot_sunrise, R.id.widget_label_sunrise to R.id.widget_time_sunrise),
      Triple(PrayerId.DHUHR, R.id.widget_slot_dhuhr, R.id.widget_label_dhuhr to R.id.widget_time_dhuhr),
      Triple(PrayerId.ASR, R.id.widget_slot_asr, R.id.widget_label_asr to R.id.widget_time_asr),
      Triple(PrayerId.MAGHRIB, R.id.widget_slot_maghrib, R.id.widget_label_maghrib to R.id.widget_time_maghrib),
      Triple(PrayerId.ISHA, R.id.widget_slot_isha, R.id.widget_label_isha to R.id.widget_time_isha),
    )

    for ((prayerId, containerId, textIds) in slots) {
      val (labelId, timeId) = textIds
      val isNext = prayerId == snapshot.nextPrayerId
      views.setInt(
        containerId,
        "setBackgroundResource",
        if (isNext) R.drawable.widget_prayer_item_next_bg else R.drawable.widget_prayer_item_bg,
      )
      views.setTextViewText(labelId, prayerId.labelAr)
      views.setTextColor(labelId, if (isNext) COLOR_GOLD else COLOR_MUTED)
      views.setTextViewText(timeId, snapshot.timesByPrayerId[prayerId] ?: "--:--")
      views.setTextColor(timeId, if (isNext) COLOR_GOLD else COLOR_WHITE)
    }

    views.setOnClickPendingIntent(R.id.widget_times_root, openPrayerIntent)
    views.setOnClickPendingIntent(R.id.widget_times_refresh, refreshIntent)
    return views
  }

  private fun bindCountdownChronometer(
    views: RemoteViews,
    viewId: Int,
    targetMillis: Long,
    nowMillis: Long,
  ) {
    val remaining = (targetMillis - nowMillis).coerceAtLeast(0L)
    val baseElapsed = SystemClock.elapsedRealtime() + remaining
    views.setChronometerCountDown(viewId, true)
    views.setChronometer(viewId, baseElapsed, null, true)
  }

  private fun buildOpenPrayerPendingIntent(context: Context): PendingIntent {
    val targetTab = "PRAYER_TIMES"
    val authTag = IntentSecurityHelper.getCachedInstallSecret()?.let { secret ->
      IntentSecurityHelper.signNavigationPayload(
        secretToken = secret,
        targetTab = targetTab,
        targetCategoryId = null,
        targetCycleKey = null,
      )
    }
    val intent = Intent(context, MainActivity::class.java).apply {
      action = IntentSecurityHelper.ACTION_OPEN_NOTIFICATION
      setPackage(context.packageName)
      flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
      putExtra(AzkarNotificationManager.EXTRA_TARGET_TAB, targetTab)
      if (!authTag.isNullOrBlank()) {
        putExtra(IntentSecurityHelper.EXTRA_INTENT_AUTH_TAG, authTag)
      }
    }
    return PendingIntent.getActivity(
      context,
      WIDGET_CLICK_REQUEST_CODE,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }

  private fun buildRefreshPendingIntent(context: Context): PendingIntent {
    val intent = Intent(context, PrayerTimesWidgetProvider::class.java).apply {
      action = ACTION_REFRESH_WIDGETS
      setPackage(context.packageName)
    }
    return PendingIntent.getBroadcast(
      context,
      WIDGET_REFRESH_REQUEST_CODE,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }

  internal fun computeBoundaryTriggerAt(
    nextPrayerMillis: Long,
    nowMillis: Long,
  ): Long = maxOf(nextPrayerMillis + 2_000L, nowMillis + 5_000L)

  private fun scheduleNextBoundaryRefresh(
    context: Context,
    nextPrayerMillis: Long,
    nowMillis: Long,
  ) {
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
    val triggerAt = computeBoundaryTriggerAt(nextPrayerMillis, nowMillis)
    val intent = Intent(context, PrayerTimesWidgetProvider::class.java).apply {
      action = ACTION_REFRESH_WIDGETS
      setPackage(context.packageName)
    }
    val pendingIntent = PendingIntent.getBroadcast(
      context,
      WIDGET_BOUNDARY_ALARM_CODE,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    try {
      alarmManager.set(AlarmManager.RTC, triggerAt, pendingIntent)
    } catch (_: Exception) {
      // Passive widget refresh is best-effort only
    }
  }
}
