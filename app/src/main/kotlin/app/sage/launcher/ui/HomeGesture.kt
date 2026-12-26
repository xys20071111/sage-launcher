package app.sage.launcher.ui

import androidx.compose.ui.geometry.Offset
import kotlin.math.abs

enum class HomeGestureIntent {
  Scribble,
  PreviousPage,
  NextPage,
}

/**
 * Handwriting is confined to the visible writing pad, so page turns happen only
 * when a gesture starts outside it. Apps and Widgets use the same simple
 * horizontal test; vertical scrolling wins when the finger moves vertically first.
 * Swiping right goes towards Widgets, swiping left towards Apps.
 */
object HomeGestureClassifier {

  const val PAGE_SWIPE_FRACTION = 0.16f

  fun classifyPageSwipe(
    start: Offset,
    end: Offset,
    pageWidthPx: Float,
  ): HomeGestureIntent? {
    val dx = end.x - start.x
    val dy = end.y - start.y
    if (abs(dx) < pageWidthPx * PAGE_SWIPE_FRACTION) return null
    if (abs(dy) > abs(dx) * 0.75f) return null
    return if (dx < 0f) HomeGestureIntent.NextPage else HomeGestureIntent.PreviousPage
  }
}
