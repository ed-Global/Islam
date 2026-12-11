package com.example

import com.example.data.coerceFiniteDouble
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BackupValidationTest {

  @Test
  fun coerceFiniteDouble_rejectsNaNAndInfinityAndClampsBounds() {
    assertNull(coerceFiniteDouble(Double.NaN, 20.0, 48.0))
    assertNull(coerceFiniteDouble(Double.POSITIVE_INFINITY, -89.9, 89.9))
    assertNull(coerceFiniteDouble(Double.NEGATIVE_INFINITY, -180.0, 180.0))

    assertEquals(20.0, coerceFiniteDouble(12.0, 20.0, 48.0)!!, 0.0)
    assertEquals(48.0, coerceFiniteDouble(64.0, 20.0, 48.0)!!, 0.0)
    assertEquals(30.5, coerceFiniteDouble(30.5, 20.0, 48.0)!!, 0.0)
    assertEquals(-89.9, coerceFiniteDouble(-95.0, -89.9, 89.9)!!, 0.0)
    assertEquals(180.0, coerceFiniteDouble(185.0, -180.0, 180.0)!!, 0.0)
  }
}
