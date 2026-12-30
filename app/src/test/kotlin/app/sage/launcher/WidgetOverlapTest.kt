package app.sage.launcher

import app.sage.launcher.data.WidgetPlacement
import app.sage.launcher.ui.overlapStateChanged
import app.sage.launcher.ui.overlaps
import app.sage.launcher.ui.resolveWidgetOverlaps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetOverlapTest {

  private val weather = WidgetPlacement(1, 12f, 12f, 183.28f, 123.33f)
  private val clock = WidgetPlacement(2, 48.5f, 201.5f, 183.28f, 77.67f)

  @Test
  fun rectanglesDetectOverlapAndSeparation() {
    assertFalse(weather.overlaps(clock))
    assertTrue(weather.overlaps(clock.copy(yDp = 60f)))
    assertFalse(weather.overlaps(clock.copy(xDp = 195.3f)))
  }

  @Test
  fun movingIntoAnotherWidgetIsBlockedButPullingApartIsAllowed() {
    val movedInto = clock.copy(yDp = 120f)
    assertFalse(overlapStateChanged(clock, movedInto, listOf(weather, clock), clock.widgetId))

    val lockedTogether = clock.copy(yDp = 130f)
    val movedOut = clock.copy(yDp = 150f)
    assertTrue(overlapStateChanged(lockedTogether, lockedTogether, listOf(weather, lockedTogether), lockedTogether.widgetId))
    assertTrue(overlapStateChanged(lockedTogether, movedOut, listOf(weather, lockedTogether), lockedTogether.widgetId))
  }

  @Test
  fun resolutionSeparatesExistingOverlapInsideTheBoard() {
    val overlapping = listOf(weather, clock.copy(yDp = 80f, xDp = 30f))
    val resolved = resolveWidgetOverlaps(overlapping, boardWidthDp = 316f, boardHeightDp = 640f)
    assertEquals(2, resolved.size)
    assertFalse(resolved[0].overlaps(resolved[1]))
    resolved.forEach { placement ->
      assertTrue(placement.xDp >= 0f && placement.xDp + placement.widthDp <= 316.01f)
      assertTrue(placement.yDp >= 0f && placement.yDp + placement.heightDp <= 640.01f)
    }
  }

  @Test
  fun sameWidgetCanKeepIndependentPortraitAndLandscapePositions() {
    val portrait = weather.copy(orientation = "portrait")
    val landscape = weather.copy(xDp = 300f, yDp = 24f, orientation = "landscape")
    val placements = listOf(portrait, landscape)
    assertEquals(2, placements.distinctBy { it.widgetId to it.orientation }.size)
    assertEquals(12f, placements.first { it.orientation == "portrait" }.xDp)
    assertEquals(300f, placements.first { it.orientation == "landscape" }.xDp)
  }
}
