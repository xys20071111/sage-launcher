package app.sage.launcher.ui

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.widget.FrameLayout

/**
 * Sits between Compose and an AppWidgetHostView. While a widget is selected, the
 * shield intercepts the touch stream, which sends ACTION_CANCEL to the widget and
 * prevents a long press that enters edit mode from also launching the widget's app
 * when the finger is lifted.
 */
internal class WidgetTouchShield @JvmOverloads constructor(
  context: Context,
  attrs: AttributeSet? = null,
) : FrameLayout(context, attrs) {

  var interceptTouches: Boolean = false

  override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
    return interceptTouches || super.onInterceptTouchEvent(ev)
  }

  override fun onTouchEvent(event: MotionEvent): Boolean {
    return interceptTouches || super.onTouchEvent(event)
  }
}
