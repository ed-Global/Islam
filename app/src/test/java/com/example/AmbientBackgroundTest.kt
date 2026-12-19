package com.example

import com.example.model.AmbientBackgroundItem
import com.example.model.AmbientBackgroundKind
import com.example.model.AmbientBackgroundSerializer
import com.example.model.AmbientBackgroundState
import com.example.model.BuiltInAmbientBackgrounds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AmbientBackgroundTest {

  @Test
  fun builtInCatalogContainsExpectedOfflineThemes() {
    val builtIns = BuiltInAmbientBackgrounds.all
    assertEquals(4, builtIns.size)
    assertTrue(builtIns.any { it.id == "builtin_night_sky" && it.kind == AmbientBackgroundKind.BUILT_IN_DRAWABLE })
    assertTrue(builtIns.any { it.id == "builtin_lantern" && it.kind == AmbientBackgroundKind.BUILT_IN_DRAWABLE })
    assertTrue(builtIns.any { it.id == "builtin_geometric" && it.kind == AmbientBackgroundKind.BUILT_IN_DRAWABLE })
    assertTrue(builtIns.any { it.id == "builtin_warm_gradient" && it.kind == AmbientBackgroundKind.BUILT_IN_GRADIENT })
  }

  @Test
  fun customBackgroundsJsonRoundTripPreservesSafeEntries() {
    val items = listOf(
      AmbientBackgroundItem(
        id = "custom_1",
        titleAr = "صورتي 1",
        kind = AmbientBackgroundKind.CUSTOM_IMAGE,
        fileName = "custom_abc123.jpg",
        isCustom = true,
        addedAtMillis = 123456L,
      ),
      AmbientBackgroundItem(
        id = "custom_2",
        titleAr = "صورتي 2",
        kind = AmbientBackgroundKind.CUSTOM_IMAGE,
        fileName = "custom_def456.png",
        isCustom = true,
        addedAtMillis = 789012L,
      ),
    )

    val json = AmbientBackgroundSerializer.encodeCustomBackgroundsJson(items)
    val decoded = AmbientBackgroundSerializer.decodeCustomBackgroundsJson(json)
    assertEquals(2, decoded.size)
    assertEquals("custom_1", decoded[0].id)
    assertEquals("custom_abc123.jpg", decoded[0].fileName)
    assertEquals("صورتي 1", decoded[0].titleAr)
    assertTrue(decoded[0].isCustom)
    assertEquals(123456L, decoded[0].addedAtMillis)
    assertEquals("custom_def456.png", decoded[1].fileName)
  }

  @Test
  fun pathTraversalAndUnsafeFilenamesAreRejected() {
    assertFalse(AmbientBackgroundSerializer.isSafeCustomFileName("../secret.jpg"))
    assertFalse(AmbientBackgroundSerializer.isSafeCustomFileName("sub/image.jpg"))
    assertFalse(AmbientBackgroundSerializer.isSafeCustomFileName("sub\\image.jpg"))
    assertFalse(AmbientBackgroundSerializer.isSafeCustomFileName("image.exe"))
    assertFalse(AmbientBackgroundSerializer.isSafeCustomFileName(""))
    assertTrue(AmbientBackgroundSerializer.isSafeCustomFileName("custom_a1b2c3.jpg"))
    assertTrue(AmbientBackgroundSerializer.isSafeCustomFileName("photo_1.webp"))
  }

  @Test
  fun activeItemFallsBackToDefaultWhenCustomMissing() {
    val state = AmbientBackgroundState(
      activeId = "deleted_custom_id",
      customBackgrounds = emptyList(),
    )
    assertEquals(BuiltInAmbientBackgrounds.DEFAULT_ID, state.activeItem().id)
  }

  @Test
  fun activeItemResolvesCustomWhenPresent() {
    val custom = AmbientBackgroundItem(
      id = "custom_99",
      titleAr = "صورتي",
      kind = AmbientBackgroundKind.CUSTOM_IMAGE,
      fileName = "custom_99.jpg",
      isCustom = true,
    )
    val state = AmbientBackgroundState(
      activeId = "custom_99",
      customBackgrounds = listOf(custom),
    )
    assertEquals("custom_99", state.activeItem().id)
    assertTrue(state.hasBackground("custom_99"))
  }
}
