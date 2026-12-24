package com.example

import com.example.model.NotificationSoundOption
import com.example.model.NotificationType
import com.example.model.PrayerId
import com.example.model.PrayerSettings
import com.example.notifications.AzkarNotificationManager
import com.example.widgets.PrayerWidgetUpdater
import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetAndAdhanSoundTest {

  @Test
  fun widgetSnapshotShowsUpcomingPrayerAndAllSixTimesAndRollsToTomorrowFajr() {
    val cairoTz = TimeZone.getTimeZone("Africa/Cairo")
    val settings = PrayerSettings(useGpsLocation = false, selectedCityId = "cairo")

    val midDayCal = Calendar.getInstance(cairoTz).apply {
      clear()
      set(2026, Calendar.DECEMBER, 24, 13, 0, 0)
    }
    val middaySnapshot = PrayerWidgetUpdater.buildSnapshot(settings, midDayCal.timeInMillis)
    assertFalse(middaySnapshot.isTomorrow)
    assertEquals(PrayerId.ASR, middaySnapshot.nextPrayerId)
    assertEquals("العصر", middaySnapshot.nextPrayerLabelAr)
    assertEquals(6, middaySnapshot.timesByPrayerId.size)
    PrayerId.entries.forEach { id ->
      assertTrue("Missing time for $id", !middaySnapshot.timesByPrayerId[id].isNullOrBlank())
    }
    assertTrue(middaySnapshot.nextPrayerTimeMillis > midDayCal.timeInMillis)

    val lateNightCal = Calendar.getInstance(cairoTz).apply {
      clear()
      set(2026, Calendar.DECEMBER, 24, 23, 0, 0)
    }
    val nightSnapshot = PrayerWidgetUpdater.buildSnapshot(settings, lateNightCal.timeInMillis)
    assertTrue(nightSnapshot.isTomorrow)
    assertEquals(PrayerId.FAJR, nightSnapshot.nextPrayerId)
    assertTrue(nightSnapshot.nextPrayerTimeMillis > lateNightCal.timeInMillis)
  }

  @Test
  fun adhanSoundOptionsResolveChannelIdsAndResourcesSafely() {
    assertEquals(NotificationSoundOption.DEFAULT, NotificationSoundOption.fromId(null))
    assertEquals(NotificationSoundOption.DEFAULT, NotificationSoundOption.fromId("unknown"))
    assertEquals(NotificationSoundOption.TAKBEER, NotificationSoundOption.fromId("takbeer"))
    assertEquals(NotificationSoundOption.ADHAN_SHORT, NotificationSoundOption.fromId("adhan_short"))

    // Distinct channel IDs per Adhan sound so Android 8+ honors user changes immediately
    val defaultId = AzkarNotificationManager.channelIdFor(NotificationType.ADHAN, NotificationSoundOption.DEFAULT)
    val takbeerId = AzkarNotificationManager.channelIdFor(NotificationType.ADHAN, NotificationSoundOption.TAKBEER)
    val shortId = AzkarNotificationManager.channelIdFor(NotificationType.ADHAN, NotificationSoundOption.ADHAN_SHORT)
    assertEquals(NotificationType.ADHAN.channelId, defaultId)
    assertNotEquals(defaultId, takbeerId)
    assertNotEquals(defaultId, shortId)
    assertNotEquals(takbeerId, shortId)

    // Non-Adhan notification channels stay unchanged regardless of Adhan sound selection
    assertEquals(
      NotificationType.PRE_PRAYER.channelId,
      AzkarNotificationManager.channelIdFor(NotificationType.PRE_PRAYER, NotificationSoundOption.TAKBEER),
    )
    assertEquals(
      NotificationType.MORNING_ADHKAR.channelId,
      AzkarNotificationManager.channelIdFor(NotificationType.MORNING_ADHKAR, NotificationSoundOption.ADHAN_SHORT),
    )

    assertNull(AzkarNotificationManager.rawResIdFor(NotificationSoundOption.DEFAULT))
    assertNotNull(AzkarNotificationManager.rawResIdFor(NotificationSoundOption.TAKBEER))
    assertNotNull(AzkarNotificationManager.rawResIdFor(NotificationSoundOption.ADHAN_SHORT))
  }
}
