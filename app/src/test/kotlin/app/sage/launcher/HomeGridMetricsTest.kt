package app.sage.launcher

import app.sage.launcher.data.NowLayout
import app.sage.launcher.ui.calculateHomeGridMetrics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeGridMetricsTest {

  @Test
  fun everySchemeReportsItsRequestedColumnsAndRows() {
    NowLayout.entries.forEach { layout ->
      val grid = calculateHomeGridMetrics(296f, 400f, compact = false, layout = layout)
      assertEquals(layout.columns, grid.columns)
      assertEquals(layout.rows, grid.rows)
      assertEquals(layout.capacity, grid.capacity)
    }
  }

  @Test
  fun fiveByFiveStillFitsThePhoneWidth() {
    val grid = calculateHomeGridMetrics(296f, 420f, compact = false, layout = NowLayout.FIVE_BY_FIVE)
    assertTrue(grid.iconSizeDp >= 8f)
    assertTrue(grid.iconSizeDp <= 44f)
    assertEquals(25, grid.capacity)
  }

  @Test
  fun compactLandscapeShrinksIconsForTallSchemes() {
    val three = calculateHomeGridMetrics(480f, 260f, compact = true, layout = NowLayout.THREE_BY_THREE)
    val five = calculateHomeGridMetrics(480f, 260f, compact = true, layout = NowLayout.FIVE_BY_FIVE)
    assertTrue(five.iconSizeDp <= three.iconSizeDp)
    assertTrue(five.iconSizeDp >= 8f)
    assertEquals(25, five.capacity)
  }

  @Test
  fun unavailableDimensionsDoNotCrash() {
    val grid = calculateHomeGridMetrics(0f, 0f, compact = false, layout = NowLayout.THREE_BY_THREE)
    assertEquals(NowLayout.THREE_BY_THREE.capacity, grid.capacity)
  }
}
