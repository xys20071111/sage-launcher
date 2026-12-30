package app.sage.launcher.ui

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.appwidget.AppWidgetHostView
import android.os.Bundle
import android.widget.FrameLayout
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import app.sage.launcher.data.WidgetPlacement
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt
import android.content.Intent
import android.graphics.drawable.Drawable
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.text.input.ImeAction
import app.sage.launcher.data.SearchText
import app.sage.launcher.ui.theme.SearchIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import app.sage.launcher.R
import app.sage.launcher.data.LauncherUiState
import app.sage.launcher.data.WidgetBindRequest
import app.sage.launcher.ui.theme.ChevronLeftIcon
import app.sage.launcher.ui.theme.CloseIcon
import app.sage.launcher.ui.theme.DrawableIcon
import app.sage.launcher.ui.theme.Hairline
import app.sage.launcher.ui.theme.Ink
import app.sage.launcher.ui.theme.InkDialog
import app.sage.launcher.ui.theme.InkPanel
import app.sage.launcher.ui.theme.InkPillButton
import app.sage.launcher.ui.theme.InkTextAction
import app.sage.launcher.ui.theme.SageText
import java.text.Collator
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class WidgetProviderRow(
  val info: AppWidgetProviderInfo,
  val label: String,
  val icon: Drawable?,
  val searchText: String,
)

private data class WidgetAppGroup(
  val packageName: String,
  val appLabel: String,
  val icon: Drawable?,
  val providers: List<WidgetProviderRow>,
  val searchText: String,
)

private fun widgetSearchMatches(searchText: String, query: String): Boolean {
  val needle = query.trim().lowercase(Locale.ROOT)
  if (needle.isEmpty()) return true
  val haystack = searchText.lowercase(Locale.ROOT)
  val compactNeedle = needle.filterNot(Char::isWhitespace)
  val compactHaystack = haystack.filterNot(Char::isWhitespace)
  return haystack.contains(needle) || compactHaystack.contains(compactNeedle)
}

@Composable
fun WidgetsScreen(
  state: LauncherUiState,
  host: AppWidgetHost,
  onRequestBind: (AppWidgetProviderInfo) -> WidgetBindRequest?,
  onCompleteBind: (WidgetBindRequest) -> Boolean,
  onCancelBind: (WidgetBindRequest) -> Unit,
  onRemoveWidget: (Int) -> Unit,
  onUpdateWidgetPlacement: (WidgetPlacement) -> Unit,
  onHome: () -> Unit,
  onSwipePage: (HomeGestureIntent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val colors = Ink.colors
  val density = LocalDensity.current
  val widgetManager = remember { AppWidgetManager.getInstance(context) }
  var pickerOpen by remember { mutableStateOf(false) }
  var pendingRemoval by remember { mutableStateOf<Int?>(null) }
  var pendingBind by remember { mutableStateOf<WidgetBindRequest?>(null) }
  var editingWidgetId by remember { mutableStateOf<Int?>(null) }
  var placements by remember { mutableStateOf<Map<Int, WidgetPlacement>>(emptyMap()) }
  val permissionFailedMessage = stringResource(R.string.widgets_permission_failed)
  val bindFailedMessage = stringResource(R.string.widgets_bind_unavailable)
  val doneLabel = stringResource(R.string.widgets_done)
  val removeLabel = stringResource(R.string.widgets_remove_action)
  val addLabel = stringResource(R.string.widgets_add)
  val homeDescription = stringResource(R.string.apps_home_desc)
  val widgetInteraction = remember { MutableInteractionSource() }

  val bindLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.StartActivityForResult(),
  ) { result ->
    val request = pendingBind
    pendingBind = null
    if (request != null) {
      if (result.resultCode == Activity.RESULT_OK) {
        if (onCompleteBind(request)) {
          pickerOpen = false
        } else {
          Toast.makeText(context, permissionFailedMessage, Toast.LENGTH_SHORT).show()
        }
      } else {
        onCancelBind(request)
      }
    }
  }

  val editing = editingWidgetId != null
  val overlayOpen = pickerOpen || pendingRemoval != null || editing
  BackHandler(enabled = overlayOpen) {
    when {
      pickerOpen -> pickerOpen = false
      pendingRemoval != null -> pendingRemoval = null
      editingWidgetId != null -> editingWidgetId = null
    }
  }
  LaunchedEffect(state.widgetIds) {
    if (editingWidgetId != null && editingWidgetId !in state.widgetIds) editingWidgetId = null
  }
  // Keep the detector in the tree while editing. Removing it mid-gesture can
  // cancel the very drag that selected the widget; enabled() deactivates it instead.
  val pageSwipeModifier = Modifier.pageSwipeDetector(
    enabled = { !overlayOpen },
    onSwipePage = { intent ->
      if (intent == HomeGestureIntent.NextPage) onSwipePage(intent)
    },
  )
  val backDescription = if (editing) doneLabel else homeDescription

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(Color.Black.copy(alpha = 0.22f))
      .then(pageSwipeModifier),
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .statusBarsPadding()
        .navigationBarsPadding()
        .padding(horizontal = 22.dp),
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
          modifier = Modifier
            .size(46.dp)
            .clip(CircleShape)
            .clickable(
              interactionSource = widgetInteraction,
              indication = null,
              role = Role.Button,
              onClickLabel = backDescription,
              onClick = {
                if (editingWidgetId != null) editingWidgetId = null else onHome()
              },
            )
            .semantics { contentDescription = backDescription },
          contentAlignment = Alignment.Center,
        ) {
          ChevronLeftIcon(modifier = Modifier.size(22.dp), tint = colors.ink)
        }
        Spacer(Modifier.width(1.dp))
        SageText(
          text = stringResource(R.string.widgets_title),
          style = Ink.type.title,
          color = colors.ink,
          modifier = Modifier.weight(1f),
        )
        if (editingWidgetId != null) {
          InkTextAction(
            text = doneLabel,
            onClick = { editingWidgetId = null },
            color = colors.accent,
            style = Ink.type.label,
          )
          InkTextAction(
            text = removeLabel,
            onClick = { pendingRemoval = editingWidgetId },
            color = colors.warning,
            style = Ink.type.label,
          )
        } else {
          InkTextAction(
            text = addLabel,
            onClick = { pickerOpen = true },
            color = colors.accent,
            style = Ink.type.label,
          )
        }
      }

      if (state.widgetIds.isEmpty()) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
            .padding(horizontal = 12.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        ) {
          SageText(
            text = stringResource(R.string.widgets_empty_title),
            style = Ink.type.title,
            color = colors.ink,
            textAlign = TextAlign.Center,
          )
          Spacer(Modifier.height(8.dp))
          SageText(
            text = stringResource(R.string.widgets_empty_body),
            style = Ink.type.bodySmall,
            color = colors.inkDim,
            textAlign = TextAlign.Center,
          )
          Spacer(Modifier.height(20.dp))
          InkPillButton(
            text = addLabel,
            onClick = { pickerOpen = true },
          )
        }
      } else {
        BoxWithConstraints(
          modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
            .padding(top = 10.dp, bottom = 14.dp),
        ) {
          val boardWidth = maxWidth.value
          val boardHeight = maxHeight.value
          val orientation = if (boardWidth >= boardHeight) "landscape" else "portrait"
          val overlapAllowed = state.preferences.allowWidgetOverlap

          LaunchedEffect(
            state.widgetIds,
            state.widgetPlacements,
            boardWidth,
            boardHeight,
            orientation,
            overlapAllowed,
          ) {
            if (boardWidth <= 0f || boardHeight <= 0f) return@LaunchedEffect
            val savedById = state.widgetPlacements
              .filter { it.orientation == orientation }
              .associateBy { it.widgetId }
            val next = LinkedHashMap<Int, WidgetPlacement>()
            var missingId: Int? = null

            for (id in state.widgetIds) {
              val info = widgetManager.getAppWidgetInfo(id)
              val saved = savedById[id]
              if (saved != null) {
                val normalized = clampWidgetPlacement(
                  placement = saved.copy(
                    widthDp = if (saved.widthDp > 0f) saved.widthDp else defaultWidgetWidth(boardWidth),
                  ),
                  boardWidthDp = boardWidth,
                  boardHeightDp = boardHeight,
                  allowAutoHeight = saved.heightDp <= 0f && info != null,
                )
                next[id] = normalized
              } else {
                if (missingId == null) missingId = id
              }
            }

            // Add one unplaced widget per pass. Its natural height is measured before the
            // next one is placed, so upgraded installs never get stacked on stale heights.
            val id = missingId
            if (id != null) {
              val info = widgetManager.getAppWidgetInfo(id)
              val autoHeight = info != null
              val maxBottom = next.values
                .filter { it.heightDp > 0f }
                .maxOfOrNull { it.yDp + it.heightDp } ?: 0f
              var y = maxBottom + 12f
              if (y + 96f > boardHeight - 12f) y = 12f
              val normalized = clampWidgetPlacement(
                placement = WidgetPlacement(
                    widgetId = id,
                    xDp = 12f,
                    yDp = y,
                    widthDp = defaultWidgetWidth(boardWidth),
                    heightDp = if (autoHeight) 0f else 96f,
                    orientation = orientation,
                ),
                boardWidthDp = boardWidth,
                boardHeightDp = boardHeight,
                allowAutoHeight = autoHeight,
              )
              next[id] = normalized
            }

            val resolved = if (overlapAllowed) {
              next
            } else {
              val settled = next.values.filter { it.heightDp > 0f }
              val separated = resolveWidgetOverlaps(settled, boardWidth, boardHeight).associateBy { it.widgetId }
              LinkedHashMap<Int, WidgetPlacement>().apply {
                for (widgetId in state.widgetIds) {
                  val placement = next[widgetId] ?: continue
                  put(
                    widgetId,
                    if (placement.heightDp <= 0f) placement else separated[widgetId] ?: placement,
                  )
                }
              }
            }
            placements = resolved

            val updates = ArrayList<WidgetPlacement>()
            for (widgetId in state.widgetIds) {
              val placement = resolved[widgetId] ?: continue
              val sameOrientationSaved = state.widgetPlacements.firstOrNull {
                it.widgetId == widgetId && it.orientation == orientation
              }
              if (placement.heightDp > 0f && sameOrientationSaved != placement) {
                updates += placement
              }
            }
            updates.forEach(onUpdateWidgetPlacement)
          }
          Box(modifier = Modifier.fillMaxSize()) {
            if (editingWidgetId != null) {
              Box(
                modifier = Modifier
                  .matchParentSize()
                  .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { editingWidgetId = null },
                  ),
              )
            }

            for (widgetId in state.widgetIds) {
              val placement = placements[widgetId] ?: continue
              key(widgetId) {
                WidgetOnPage(
                  placement = placement,
                  host = host,
                  widgetManager = widgetManager,
                  editing = editingWidgetId == widgetId,
                  selected = editingWidgetId == widgetId,
                  onSelect = { editingWidgetId = widgetId },
                  onMoveBy = { dxDp, dyDp ->
                    val current = placements[widgetId] ?: return@WidgetOnPage
                    val moved = clampWidgetPlacement(
                      current.copy(
                        xDp = current.xDp + dxDp,
                        yDp = current.yDp + dyDp,
                      ),
                      boardWidthDp = boardWidth,
                      boardHeightDp = boardHeight,
                      allowAutoHeight = false,
                    )
                    if (!overlapAllowed && !overlapStateChanged(current, moved, placements.values, widgetId)) {
                      return@WidgetOnPage
                    }
                    placements = placements + (widgetId to moved)
                  },
                  onResizeBy = { dxDp, dyDp ->
                    val current = placements[widgetId] ?: return@WidgetOnPage
                    val resized = clampWidgetPlacement(
                      current.copy(
                        widthDp = current.widthDp + dxDp,
                        heightDp = current.heightDp + dyDp,
                      ),
                      boardWidthDp = boardWidth,
                      boardHeightDp = boardHeight,
                      allowAutoHeight = false,
                    )
                    if (!overlapAllowed && !overlapStateChanged(current, resized, placements.values, widgetId)) {
                      return@WidgetOnPage
                    }
                    placements = placements + (widgetId to resized)
                  },
                  onGestureEnd = {
                    placements[widgetId]?.let(onUpdateWidgetPlacement)
                  },
                  onAutoHeight = { heightDp ->
                    val current = placements[widgetId] ?: return@WidgetOnPage
                    val measured = clampWidgetPlacement(
                      current.copy(heightDp = heightDp),
                      boardWidthDp = boardWidth,
                      boardHeightDp = boardHeight,
                      allowAutoHeight = false,
                    )
                    placements = placements + (widgetId to measured)
                    onUpdateWidgetPlacement(measured)
                  },
                )
              }
            }
          }
        }
      }
    }

    if (pickerOpen) {
      WidgetPicker(
        host = host,
        onDismiss = { pickerOpen = false },
        onChoose = { provider ->
          val request = onRequestBind(provider)
          if (request == null) {
            pickerOpen = false
          } else {
            pendingBind = request
            val intent = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
              .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, request.widgetId)
              .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, request.provider)
            runCatching { bindLauncher.launch(intent) }
              .onFailure {
                onCancelBind(request)
                pendingBind = null
                Toast.makeText(context, bindFailedMessage, Toast.LENGTH_SHORT).show()
              }
          }
        },
      )
    }

    val toRemove = pendingRemoval
    if (toRemove != null) {
      InkDialog(
        title = stringResource(R.string.widgets_remove_confirm_title),
        body = stringResource(R.string.widgets_remove_confirm_body),
        confirmLabel = stringResource(R.string.widgets_remove_action),
        dismissLabel = stringResource(R.string.dialog_cancel),
        onConfirm = {
          pendingRemoval = null
          editingWidgetId = null
          onRemoveWidget(toRemove)
        },
        onDismiss = { pendingRemoval = null },
      )
    }
  }
}

private const val MIN_WIDGET_SIDE_DP = 56f
private const val OVERLAP_EPSILON_DP = 0.5f
private const val OVERLAP_SEARCH_STEP_DP = 8f

internal fun WidgetPlacement.overlaps(other: WidgetPlacement): Boolean {
  return xDp < other.xDp + other.widthDp - OVERLAP_EPSILON_DP &&
    xDp + widthDp > other.xDp + OVERLAP_EPSILON_DP &&
    yDp < other.yDp + other.heightDp - OVERLAP_EPSILON_DP &&
    yDp + heightDp > other.yDp + OVERLAP_EPSILON_DP
}

private fun overlapsAny(
  candidate: WidgetPlacement,
  placements: Collection<WidgetPlacement>,
  excludeId: Int,
): Boolean = placements.any { it.widgetId != excludeId && candidate.overlaps(it) }

/**
 * While the user is already on top of another widget, allow the gesture to continue
 * so they can pull them apart. Once clear, prevent entering any neighbour again.
 */
internal fun overlapStateChanged(
  current: WidgetPlacement,
  candidate: WidgetPlacement,
  placements: Collection<WidgetPlacement>,
  widgetId: Int,
): Boolean {
  val wasOverlapping = overlapsAny(current, placements, widgetId)
  val isOverlapping = overlapsAny(candidate, placements, widgetId)
  return !isOverlapping || wasOverlapping
}

internal fun resolveWidgetOverlaps(
  placements: List<WidgetPlacement>,
  boardWidthDp: Float,
  boardHeightDp: Float,
): List<WidgetPlacement> {
  if (placements.size < 2) return placements
  val placed = ArrayList<WidgetPlacement>(placements.size)
  for (widget in placements) {
    if (placed.none { widget.overlaps(it) }) {
      placed += widget
      continue
    }
    val xs = ArrayList<Float>()
    val ys = ArrayList<Float>()
    val maxX = (boardWidthDp - widget.widthDp).coerceAtLeast(0f)
    val maxY = (boardHeightDp - widget.heightDp).coerceAtLeast(0f)
    var x = 0f
    while (x <= maxX + OVERLAP_SEARCH_STEP_DP) {
      xs += minOf(x, maxX)
      x += OVERLAP_SEARCH_STEP_DP
    }
    var y = 0f
    while (y <= maxY + OVERLAP_SEARCH_STEP_DP) {
      ys += minOf(y, maxY)
      y += OVERLAP_SEARCH_STEP_DP
    }
    var best: WidgetPlacement? = null
    var bestDistance = Float.MAX_VALUE
    for (candidateY in ys) {
      for (candidateX in xs) {
        val candidate = widget.copy(xDp = candidateX, yDp = candidateY)
        if (placed.any { candidate.overlaps(it) }) continue
        val distance = abs(candidateX - widget.xDp) + abs(candidateY - widget.yDp)
        if (distance < bestDistance) {
          bestDistance = distance
          best = candidate
        }
      }
    }
    placed += best ?: widget
  }
  // The original order is what keeps z-order and the state list stable.
  return placements.map { original ->
    placed.firstOrNull { it.widgetId == original.widgetId } ?: original
  }
}

internal fun defaultWidgetWidth(boardWidthDp: Float): Float {
  val board = boardWidthDp.coerceAtLeast(MIN_WIDGET_SIDE_DP)
  val desired = maxOf(140f, board * 0.58f)
  return minOf(desired, board, 320f)
}

internal fun clampWidgetPlacement(
  placement: WidgetPlacement,
  boardWidthDp: Float,
  boardHeightDp: Float,
  allowAutoHeight: Boolean,
): WidgetPlacement {
  val boardWidth = boardWidthDp.coerceAtLeast(1f)
  val boardHeight = boardHeightDp.coerceAtLeast(1f)
  val minWidth = minOf(MIN_WIDGET_SIDE_DP, boardWidth)
  val minHeight = minOf(MIN_WIDGET_SIDE_DP, boardHeight)
  val width = placement.widthDp
    .takeIf { it.isFinite() && it > 0f }
    ?.coerceIn(minWidth, boardWidth)
    ?: boardWidth
  val autoHeight = allowAutoHeight && placement.heightDp <= 0f
  val height = if (autoHeight) {
    0f
  } else {
    placement.heightDp
      .takeIf { it.isFinite() && it > 0f }
      ?.coerceIn(minHeight, boardHeight)
      ?: minHeight
  }
  val maxX = (boardWidth - width).coerceAtLeast(0f)
  val maxY = if (autoHeight) boardHeight else (boardHeight - height).coerceAtLeast(0f)
  val x = placement.xDp.takeIf { it.isFinite() }?.coerceIn(0f, maxX) ?: 0f
  val y = placement.yDp.takeIf { it.isFinite() }?.coerceIn(0f, maxY) ?: 0f
  return placement.copy(xDp = x, yDp = y, widthDp = width, heightDp = height)
}

@Composable
private fun WidgetOnPage(
  placement: WidgetPlacement,
  host: AppWidgetHost,
  widgetManager: AppWidgetManager,
  editing: Boolean,
  selected: Boolean,
  onSelect: () -> Unit,
  onMoveBy: (Float, Float) -> Unit,
  onResizeBy: (Float, Float) -> Unit,
  onGestureEnd: () -> Unit,
  onAutoHeight: (Float) -> Unit,
) {
  val context = LocalContext.current
  val density = LocalDensity.current
  val pxPerDp = density.density
  val info = remember(placement.widgetId) { widgetManager.getAppWidgetInfo(placement.widgetId) }
  val autoHeight = placement.heightDp <= 0f
  val editingState = rememberUpdatedState(editing)
  val selectedState = rememberUpdatedState(selected)
  val widthDpState = rememberUpdatedState(placement.widthDp)
  val heightDpState = rememberUpdatedState(placement.heightDp)
  val onSelectState = rememberUpdatedState(onSelect)
  val onMoveState = rememberUpdatedState(onMoveBy)
  val onResizeState = rememberUpdatedState(onResizeBy)
  val onGestureEndState = rememberUpdatedState(onGestureEnd)
  val onAutoHeightState = rememberUpdatedState(onAutoHeight)
  val hostViewHolder = remember(placement.widgetId) { arrayOfNulls<AppWidgetHostView>(1) }
  val touchShieldHolder = remember(placement.widgetId) { arrayOfNulls<WidgetTouchShield>(1) }
  var reportedAutoHeight by remember(placement.widgetId) { mutableStateOf(false) }

  LaunchedEffect(placement.widthDp, placement.heightDp, info) {
    if (info == null || placement.heightDp <= 0f) return@LaunchedEffect
    val targetWidth = placement.widthDp.roundToInt()
    val targetHeight = placement.heightDp.roundToInt()
    if (targetWidth <= 0 || targetHeight <= 0) return@LaunchedEffect
    delay(140)
    var view = hostViewHolder[0]
    var tries = 0
    while (view == null && tries < 8) {
      delay(40)
      view = hostViewHolder[0]
      tries++
    }
    if (view != null) {
      @Suppress("DEPRECATION")
      view.updateAppWidgetSize(
        Bundle(),
        targetWidth,
        targetHeight,
        targetWidth,
        targetHeight,
      )
    }
  }

  Box(
    modifier = Modifier
      .offset(x = placement.xDp.dp, y = placement.yDp.dp)
      .width(placement.widthDp.dp)
      .then(
        if (autoHeight) {
          Modifier.wrapContentHeight()
        } else {
          Modifier.height(placement.heightDp.dp)
        },
      )
      .onSizeChanged { size ->
        if (autoHeight && !reportedAutoHeight && size.height > 0) {
          reportedAutoHeight = true
          val heightDp = size.height / density.density
          onAutoHeightState.value(heightDp)
        }
      }
      .pointerInput(placement.widgetId) {
        awaitEachGesture {
          val down = awaitFirstDown(requireUnconsumed = false)
          if (editingState.value) {
            down.consume()
            val widthPx = widthDpState.value * pxPerDp
            val heightPx = heightDpState.value * pxPerDp
            val handleSizePx = 34.dp.toPx()
            val handle = selectedState.value &&
              heightPx > 0f &&
              down.position.x >= widthPx - handleSizePx &&
              down.position.y >= heightPx - handleSizePx
            var dragging = false
            var pendingX = 0f
            var pendingY = 0f
            val slopDp = viewConfiguration.touchSlop / pxPerDp
            while (true) {
              val event = awaitPointerEvent()
              val change = event.changes.firstOrNull { it.id == down.id } ?: break
              if (!change.pressed) {
                change.consume()
                if (!dragging && !selectedState.value) onSelectState.value()
                break
              }
              val delta = change.positionChangeIgnoreConsumed()
              val dxDp = delta.x / pxPerDp
              val dyDp = delta.y / pxPerDp
              if (!dragging) {
                pendingX += dxDp
                pendingY += dyDp
                if (abs(pendingX) > slopDp || abs(pendingY) > slopDp) {
                  dragging = true
                  if (!selectedState.value) onSelectState.value()
                  if (handle) onResizeState.value(pendingX, pendingY) else onMoveState.value(pendingX, pendingY)
                  pendingX = 0f
                  pendingY = 0f
                }
              } else {
                if (handle) onResizeState.value(dxDp, dyDp) else onMoveState.value(dxDp, dyDp)
              }
              change.consume()
            }
            if (dragging) onGestureEndState.value()
          } else {
            val longPress = awaitLongPressOrCancellation(down.id)
            if (longPress != null) {
              // Cancel the widget's own touch stream before the finger lifts, so a long
              // press that selects the widget cannot also click a widget button / launch it.
              touchShieldHolder[0]?.interceptTouches = true
              onSelectState.value()
              longPress.consume()
              var moved = false
              while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == longPress.id } ?: break
                if (!change.pressed) {
                  change.consume()
                  break
                }
                val delta = change.positionChangeIgnoreConsumed()
                if (delta.x != 0f || delta.y != 0f) {
                  onMoveState.value(delta.x / pxPerDp, delta.y / pxPerDp)
                  moved = true
                }
                change.consume()
              }
              if (moved) onGestureEndState.value()
            }
          }
        }
      }
      .then(
        if (selected) {
          Modifier.border(1.dp, Ink.colors.accent, RoundedCornerShape(18.dp))
        } else {
          Modifier
        },
      ),

  ) {
    if (info == null) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .clip(RoundedCornerShape(24.dp))
          .background(Color.Black.copy(alpha = 0.22f))
          .padding(horizontal = 18.dp),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
      ) {
        SageText(
          text = stringResource(R.string.widgets_missing),
          style = Ink.type.bodySmall,
          color = Ink.colors.inkDim,
        )
      }
    } else {
      AndroidView(
        factory = { viewContext ->
          val widgetView = host.createView(viewContext, placement.widgetId, info)
          hostViewHolder[0] = widgetView
          WidgetTouchShield(viewContext).apply {
            interceptTouches = editingState.value
            touchShieldHolder[0] = this
            addView(widgetView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
          }
        },
        update = { view ->
          if (view is WidgetTouchShield) {
            view.interceptTouches = editingState.value
          }
        },
        modifier = if (autoHeight) {
          Modifier
            .fillMaxWidth()
            .wrapContentHeight(align = Alignment.Top)
        } else {
          Modifier.fillMaxSize()
        },
      )
    }

    if (selected) {
      Box(
        modifier = Modifier
          .align(Alignment.BottomEnd)
          .padding(4.dp)
          .size(30.dp)
          .clip(RoundedCornerShape(11.dp))
          .background(Ink.colors.accent.copy(alpha = 0.22f)),
        contentAlignment = Alignment.Center,
      ) {
        ResizeGrip(
          color = Ink.colors.accent,
          modifier = Modifier.size(16.dp),
        )
      }
    }
  }
}

@Composable
private fun ResizeGrip(
  color: Color,
  modifier: Modifier = Modifier,
) {
  Canvas(modifier = modifier) {
    val stroke = 2.dp.toPx()
    val inset = 1.dp.toPx()
    drawLine(
      color = color,
      start = Offset(size.width - inset * 2f, size.height * 0.2f),
      end = Offset(size.width - inset * 2f, size.height - inset),
      strokeWidth = stroke,
      cap = StrokeCap.Round,
    )
    drawLine(
      color = color,
      start = Offset(size.width * 0.2f, size.height - inset * 2f),
      end = Offset(size.width - inset, size.height - inset * 2f),
      strokeWidth = stroke,
      cap = StrokeCap.Round,
    )
  }
}

@Composable
private fun WidgetPicker(
  host: AppWidgetHost,
  onDismiss: () -> Unit,
  onChoose: (AppWidgetProviderInfo) -> Unit,
) {
  val context = LocalContext.current
  val keyboardController = LocalSoftwareKeyboardController.current
  val widgetManager = remember { AppWidgetManager.getInstance(context) }
  var loading by remember { mutableStateOf(true) }
  var groups by remember { mutableStateOf<List<WidgetAppGroup>>(emptyList()) }
  var query by rememberSaveable { mutableStateOf("") }
  val outside = remember { MutableInteractionSource() }
  val inside = remember { MutableInteractionSource() }
  val pickerDescription = stringResource(R.string.widgets_picker_title)
  val searchDescription = stringResource(R.string.widgets_picker_search_desc)
  val clearSearchDescription = stringResource(R.string.widgets_picker_search_clear)
  val closeDescription = stringResource(R.string.settings_close)
  val packageManager = context.packageManager

  LaunchedEffect(Unit) {
    val loaded = withContext(Dispatchers.IO) {
      val collator = Collator.getInstance(Locale.getDefault())
      val appLabels = HashMap<String, String>()
      val appIcons = HashMap<String, Drawable?>()
      val widgetRows = widgetManager.getInstalledProviders().map { info ->
        val packageName = info.provider.packageName
        val appLabel = appLabels.getOrPut(packageName) {
          runCatching {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(packageName, 0))
              .toString().trim()
          }.getOrNull().takeUnless { it.isNullOrEmpty() } ?: packageName
        }
        val label = runCatching {
          info.loadLabel(packageManager).toString().trim()
        }.getOrNull().takeUnless { it.isNullOrEmpty() } ?: appLabel
        val icon = runCatching {
          info.loadIcon(context, context.resources.displayMetrics.densityDpi)
        }.getOrNull()
        val searchText = SearchText.latin(appLabel) + " " + SearchText.latin(label) + " " + packageName
        WidgetProviderRow(
          info = info,
          label = label,
          icon = icon,
          searchText = searchText,
        )
      }
      widgetRows
        .groupBy { it.info.provider.packageName }
        .map { (packageName, rows) ->
          val appLabel = appLabels[packageName] ?: packageName
          val icon = appIcons.getOrPut(packageName) {
            runCatching { packageManager.getApplicationIcon(packageName) }.getOrNull()
          }
          WidgetAppGroup(
            packageName = packageName,
            appLabel = appLabel,
            icon = icon,
            providers = rows.sortedWith { a, b -> collator.compare(a.label, b.label) },
            searchText = (SearchText.latin(appLabel) + " " + rows.joinToString(" ") { it.searchText }),
          )
        }
        .sortedWith { a, b -> collator.compare(a.appLabel, b.appLabel) }
    }
    groups = loaded
    loading = false
  }

  val filteredGroups = remember(groups, query) {
    if (query.isBlank()) groups
    else groups.mapNotNull { group ->
      val matches = group.providers.filter { widgetSearchMatches(it.searchText, query) }
      if (matches.isEmpty() && !widgetSearchMatches(group.searchText, query)) null
      else group.copy(providers = matches)
    }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color.Black.copy(alpha = 0.58f))
      .clickable(
        interactionSource = outside,
        indication = null,
        onClick = onDismiss,
      ),
    contentAlignment = Alignment.BottomCenter,
  ) {
    InkPanel(
      modifier = Modifier
        .fillMaxWidth()
        .fillMaxHeight(0.86f)
        .navigationBarsPadding()
        .clickable(interactionSource = inside, indication = null, onClick = {}),
      shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
      Column(modifier = Modifier.fillMaxSize().padding(start = 20.dp, end = 20.dp, top = 16.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          SageText(
            text = pickerDescription,
            style = Ink.type.title,
            color = Ink.colors.ink,
            modifier = Modifier.weight(1f),
          )
          val closeInteraction = remember { MutableInteractionSource() }
          Box(
            modifier = Modifier
              .size(44.dp)
              .clip(CircleShape)
              .clickable(
                interactionSource = closeInteraction,
                indication = null,
                role = Role.Button,
                onClickLabel = closeDescription,
                onClick = onDismiss,
              )
              .semantics { contentDescription = closeDescription },
            contentAlignment = Alignment.Center,
          ) {
            CloseIcon(modifier = Modifier.size(18.dp), tint = Ink.colors.ink)
          }
        }

        Spacer(Modifier.height(8.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          SearchIcon(modifier = Modifier.size(18.dp), tint = Ink.colors.inkMute)
          Spacer(Modifier.width(10.dp))
          BasicTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier
              .weight(1f)
              .semantics { contentDescription = searchDescription },
            singleLine = true,
            textStyle = Ink.type.body.copy(color = Ink.colors.ink, shadow = null),
            cursorBrush = SolidColor(Ink.colors.accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { keyboardController?.hide() }),
            decorationBox = { innerTextField ->
              Box(
                modifier = Modifier.padding(vertical = 10.dp),
                contentAlignment = Alignment.CenterStart,
              ) {
                if (query.isEmpty()) {
                  SageText(
                    text = stringResource(R.string.widgets_picker_search_hint),
                    style = Ink.type.body,
                    color = Ink.colors.inkMute,
                    maxLines = 1,
                  )
                }
                innerTextField()
              }
            },
          )
          if (query.isNotEmpty()) {
            val clearInteraction = remember { MutableInteractionSource() }
            Box(
              modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .clickable(
                  interactionSource = clearInteraction,
                  indication = null,
                  role = Role.Button,
                  onClickLabel = clearSearchDescription,
                  onClick = { query = "" },
                )
                .semantics { contentDescription = clearSearchDescription },
              contentAlignment = Alignment.Center,
            ) {
              CloseIcon(modifier = Modifier.size(15.dp), tint = Ink.colors.inkDim)
            }
          }
        }
        Hairline(modifier = Modifier.padding(top = 4.dp))

        when {
          loading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
              SageText(
                text = stringResource(R.string.widgets_picker_loading),
                style = Ink.type.body,
                color = Ink.colors.inkDim,
              )
            }
          }

          groups.isEmpty() -> {
            Column(
              modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
            ) {
              SageText(
                text = stringResource(R.string.widgets_empty_picker_title),
                style = Ink.type.title,
                color = Ink.colors.ink,
              )
              Spacer(Modifier.height(6.dp))
              SageText(
                text = stringResource(R.string.widgets_picker_empty),
                style = Ink.type.bodySmall,
                color = Ink.colors.inkDim,
                textAlign = TextAlign.Center,
              )
            }
          }

          filteredGroups.isEmpty() -> {
            Column(
              modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
            ) {
              SageText(
                text = stringResource(R.string.widgets_picker_no_results, query.trim()),
                style = Ink.type.title,
                color = Ink.colors.ink,
                textAlign = TextAlign.Center,
              )
            }
          }

          else -> {
            LazyColumn(
              modifier = Modifier
                .fillMaxSize()
                .padding(top = 2.dp),
              contentPadding = PaddingValues(bottom = 24.dp),
              verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(2.dp),
            ) {
              items(
                items = filteredGroups,
                key = { group -> group.packageName },
              ) { group ->
                Column(modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    DrawableIcon(drawable = group.icon, size = 26.dp)
                    Spacer(Modifier.width(9.dp))
                    SageText(
                      text = group.appLabel,
                      style = Ink.type.caption.copy(letterSpacing = 1.4.sp, shadow = null),
                      color = Ink.colors.accent,
                      maxLines = 1,
                    )
                  }
                  for (row in group.providers) {
                    val interaction = remember(row.info.provider, row.label) {
                      MutableInteractionSource()
                    }
                    Row(
                      modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(
                          interactionSource = interaction,
                          indication = null,
                          role = Role.Button,
                          onClick = { onChoose(row.info) },
                        )
                        .padding(horizontal = 4.dp, vertical = 9.dp),
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      DrawableIcon(drawable = row.icon, size = 38.dp)
                      Spacer(Modifier.width(12.dp))
                      SageText(
                        text = row.label,
                        style = Ink.type.item,
                        color = Ink.colors.ink,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}
