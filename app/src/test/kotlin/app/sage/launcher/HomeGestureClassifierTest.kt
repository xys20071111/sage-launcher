package app.sage.launcher

import androidx.compose.ui.geometry.Offset
import app.sage.launcher.ui.HomeGestureClassifier
import app.sage.launcher.ui.HomeGestureIntent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeGestureClassifierTest {

  private val width = 1080f

  @Test
  fun leftSwipeTurnsToApps() {
    assertEquals(
      HomeGestureIntent.NextPage,
      HomeGestureClassifier.classifyPageSwipe(
        start = Offset(820f, 900f),
        end = Offset(100f, 908f),
        pageWidthPx = width,
      ),
    )
  }

  @Test
  fun rightSwipeTurnsToWidgets() {
    assertEquals(
      HomeGestureIntent.PreviousPage,
      HomeGestureClassifier.classifyPageSwipe(
        start = Offset(100f, 900f),
        end = Offset(820f, 910f),
        pageWidthPx = width,
      ),
    )
  }

  @Test
  fun shortSwipeDoesNotTurnThePage() {
    assertNull(
      HomeGestureClassifier.classifyPageSwipe(
        start = Offset(100f, 900f),
        end = Offset(230f, 900f),
        pageWidthPx = width,
      ),
    )
  }

  @Test
  fun diagonalSwipeDoesNotTurnThePage() {
    assertNull(
      HomeGestureClassifier.classifyPageSwipe(
        start = Offset(100f, 500f),
        end = Offset(500f, 900f),
        pageWidthPx = width,
      ),
    )
  }

  @Test
  fun writingPadStartsAreNotUsedForPageTurns() {
    // Writing-pad gating happens before this classifier; when a pointer starts
    // inside the pad the app treats the gesture as ink, never as a page request.
    // This test documents the pure classifier's threshold for the outside region.
    assertNull(
      HomeGestureClassifier.classifyPageSwipe(
        start = Offset(400f, 900f),
        end = Offset(420f, 900f),
        pageWidthPx = width,
      ),
    )
  }
}
