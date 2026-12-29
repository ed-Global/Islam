package com.example

import com.example.audio.QuranPlaybackService
import com.example.model.NotificationSoundOption
import com.example.model.NotificationType
import com.example.notifications.AzkarNotificationManager
import com.example.notifications.NotificationScheduler
import com.example.security.IntentSecurityHelper
import com.example.widgets.PrayerWidgetUpdater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdhanFallbackAndCleanActionsTest {

  @Test
  fun fallbackAdhanSoundNeverFallsBackToSilentDefault() {
    assertEquals(
      NotificationSoundOption.ADHAN_SHORT,
      AzkarNotificationManager.resolveFallbackAdhanSound(NotificationSoundOption.DEFAULT),
    )
    assertEquals(
      NotificationSoundOption.TAKBEER,
      AzkarNotificationManager.resolveFallbackAdhanSound(NotificationSoundOption.TAKBEER),
    )
    assertEquals(
      NotificationSoundOption.ABDULBASIT,
      AzkarNotificationManager.resolveFallbackAdhanSound(NotificationSoundOption.ABDULBASIT),
    )
    assertEquals(
      NotificationSoundOption.DEGHREERI,
      AzkarNotificationManager.resolveFallbackAdhanSound(NotificationSoundOption.DEGHREERI),
    )
  }

  @Test
  fun customAdhanChannelsUseV3SuffixForAlarmAttributesMigration() {
    for (option in NotificationSoundOption.entries) {
      if (option == NotificationSoundOption.DEFAULT) continue
      val channelId = AzkarNotificationManager.channelIdFor(NotificationType.ADHAN, option)
      assertTrue("Expected _v3 suffix for $option, got $channelId", channelId.endsWith("_v3"))
    }
  }

  @Test
  fun internalActionConstantsContainNoAiStudioTrace() {
    val actions = listOf(
      NotificationScheduler.ACTION_TRIGGER_AZKARI_ALARM,
      IntentSecurityHelper.ACTION_OPEN_NOTIFICATION,
      PrayerWidgetUpdater.ACTION_REFRESH_WIDGETS,
    )
    for (action in actions) {
      assertFalse("Action $action still contains aistudio", action.lowercase().contains("aistudio"))
    }
  }

  @Test
  fun legacyAdhanChannelIdsIncludeEveryV2Variant() {
    val legacy = AzkarNotificationManager.LEGACY_ADHAN_CHANNEL_IDS.toSet()
    for (option in NotificationSoundOption.entries) {
      if (option == NotificationSoundOption.DEFAULT) continue
      val expectedV2 = "${NotificationType.ADHAN.channelId}_${option.id}_v2"
      assertTrue("Missing legacy channel $expectedV2 in cleanup list", expectedV2 in legacy)
    }
  }

  @Test
  fun adhanFallbackNotificationIdDoesNotCollideWithForegroundNotificationId() {
    assertTrue(
      "Fallback ID must differ from ADHAN_NOTIFICATION_ID so stopAdhanPlayback cannot cancel it",
      QuranPlaybackService.ADHAN_FALLBACK_NOTIFICATION_ID != QuranPlaybackService.ADHAN_NOTIFICATION_ID,
    )
  }
}
