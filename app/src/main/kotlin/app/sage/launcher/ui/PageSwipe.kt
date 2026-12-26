package app.sage.launcher.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.abs

/**
 * Full-width page switching that lets vertical scrolling and text selection
 * win: it claims a gesture only after a horizontal slop, and ignores a narrow
 * band (such as the app search row) supplied by the screen.
 */
@Composable
fun Modifier.pageSwipeDetector(
  searchTop: Float = 0f,
  searchBottom: Float = 0f,
  ignoreStart: (Offset) -> Boolean = { false },
  enabled: () -> Boolean = { true },
  onSwipePage: (HomeGestureIntent) -> Unit,
): Modifier {
  val top by rememberUpdatedState(searchTop)
  val bottom by rememberUpdatedState(searchBottom)
  val ignore by rememberUpdatedState(ignoreStart)
  val active by rememberUpdatedState(enabled)
  val callback by rememberUpdatedState(onSwipePage)
  return pointerInput(Unit) {
    awaitEachGesture {
      val down = awaitFirstDown(requireUnconsumed = false)
      val start = down.position
      if (!active() || (bottom > top && start.y in top..bottom) || ignore(start)) {
        return@awaitEachGesture
      }
      var end = start
      var horizontal = false
      while (true) {
        if (!active()) break
        val event = awaitPointerEvent()
        val change = event.changes.firstOrNull { it.id == down.id } ?: break
        if (!change.pressed) break
        end = change.position
        val dx = abs(end.x - start.x)
        val dy = abs(end.y - start.y)
        if (!horizontal && dx > viewConfiguration.touchSlop && dx > dy) {
          horizontal = true
        }
        if (horizontal) {
          change.consume()
        } else if (dy > viewConfiguration.touchSlop) {
          break
        }
      }
      if (horizontal && active()) {
        val intent = HomeGestureClassifier.classifyPageSwipe(start, end, size.width.toFloat())
        if (intent != null) callback(intent)
      }
    }
  }
}
