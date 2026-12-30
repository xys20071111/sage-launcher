package app.sage.launcher.ui

import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sage.launcher.R
import app.sage.launcher.data.NowItem
import app.sage.launcher.data.LauncherApp
import app.sage.launcher.data.appShortcuts
import app.sage.launcher.data.openAppDetails
import app.sage.launcher.data.startAppShortcut
import app.sage.launcher.data.uninstallApp
import app.sage.launcher.data.LauncherUiState
import app.sage.launcher.ui.theme.CachedAppIcon
import app.sage.launcher.ui.theme.ContactAvatar
import app.sage.launcher.ui.theme.WebShortcutIcon
import app.sage.launcher.ui.theme.EdgeHandle
import app.sage.launcher.ui.theme.EdgeSide
import app.sage.launcher.ui.theme.Ink
import app.sage.launcher.ui.theme.InkShadow
import app.sage.launcher.ui.theme.InkTextAction
import app.sage.launcher.ui.theme.SageText
import app.sage.launcher.ui.theme.SlidersIcon
import app.sage.launcher.util.RecognitionResult
import app.sage.launcher.util.StrokePoint
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Wallpaper-first home. A bounded writing pad owns handwriting, while the rest
 * of the page is reserved for full-screen page swipes and normal taps. The Now
 * grid grows and shrinks with the actual width/height left for it.
 */
@Composable
fun HomeScreen(
  state: LauncherUiState,
  onRecognize: suspend (List<List<StrokePoint>>, Float, Float, Float, Float) -> RecognitionResult?,
  onLaunch: (NowItem) -> Unit,
  onOpenApps: () -> Unit,
  onOpenWidgets: () -> Unit,
  onTypeInstead: (query: String, focus: Boolean) -> Unit,
  onOpenSettings: () -> Unit,
  onOpenCalendar: () -> Unit,
  onOpenClock: () -> Unit,
  onWallpaperTap: (Float, Float) -> Unit,
  onToggleFavorite: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val haptic = LocalHapticFeedback.current
  val hapticsEnabled by rememberUpdatedState(state.preferences.haptics)
  val currentOpenApps by rememberUpdatedState(onOpenApps)
  val currentOpenWidgets by rememberUpdatedState(onOpenWidgets)
  var sheetApp by remember { mutableStateOf<LauncherApp?>(null) }

  var nowMillis by remember { mutableStateOf(System.currentTimeMillis()) }
  LaunchedEffect(Unit) {
    while (true) {
      nowMillis = System.currentTimeMillis()
      delay(15_000)
    }
  }

  val zone = remember { ZoneId.systemDefault() }
  val now = remember(nowMillis) { Instant.ofEpochMilli(nowMillis).atZone(zone) }
  val locale = remember { Locale.getDefault() }
  val is24Hour = DateFormat.is24HourFormat(context)
  val timeText = remember(now, is24Hour, locale) {
    val pattern = if (is24Hour) "HH:mm" else "h:mm"
    now.format(DateTimeFormatter.ofPattern(pattern, locale))
  }
  val amPm = remember(now, is24Hour, locale) {
    if (is24Hour) "" else now.format(DateTimeFormatter.ofPattern("a", locale))
  }
  val dateText = remember(nowMillis, locale) {
    DateUtils.formatDateTime(
      context,
      nowMillis,
      DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_ALL,
    ).uppercase(locale)
  }
  val greeting = stringResource(
    when (now.hour) {
      in 0..5 -> R.string.home_greeting_night
      in 6..11 -> R.string.home_greeting_morning
      in 12..17 -> R.string.home_greeting_afternoon
      else -> R.string.home_greeting_evening
    },
  )

  var strokes by remember { mutableStateOf<List<List<Offset>>>(emptyList()) }
  var strokeSamples by remember { mutableStateOf<List<List<StrokePoint>>>(emptyList()) }
  var activeStroke by remember { mutableStateOf<List<Offset>>(emptyList()) }
  var activeStrokeSamples by remember { mutableStateOf<List<StrokePoint>>(emptyList()) }
  var reading by remember { mutableStateOf(false) }
  var recognition by remember { mutableStateOf<RecognitionResult?>(null) }
  var chosenLetter by remember { mutableStateOf<String?>(null) }
  var pendingJob by remember { mutableStateOf<Job?>(null) }
  var recognitionGeneration by remember { mutableIntStateOf(0) }
  var writingZone by remember { mutableStateOf(Rect.Zero) }
  var writingArea by remember { mutableStateOf(Rect.Zero) }
  var gestureOrigin by remember { mutableStateOf(Offset.Zero) }

  val density = androidx.compose.ui.platform.LocalDensity.current
  // Small lowercase letters such as i and t have short total paths.
  val minLengthPx = with(density) { 18.dp.toPx() }
  val inkWidthPx = with(density) { 4.2.dp.toPx() }
  val inkShadowWidthPx = with(density) { 8.5.dp.toPx() }

  fun clearScribble() {
    recognitionGeneration += 1
    pendingJob?.cancel()
    pendingJob = null
    strokes = emptyList()
    strokeSamples = emptyList()
    activeStroke = emptyList()
    activeStrokeSamples = emptyList()
    reading = false
    recognition = null
    chosenLetter = null
  }

  DisposableEffect(Unit) {
    onDispose {
      recognitionGeneration += 1
      pendingJob?.cancel()
      pendingJob = null
    }
  }

  val matches: List<NowItem> = remember(
    state.apps,
    state.contacts,
    state.webShortcuts,
    state.favorites,
    chosenLetter,
  ) {
    val letter = chosenLetter ?: return@remember emptyList()
    buildList {
      addAll(state.apps.map(NowItem::App))
      addAll(state.contacts.map(NowItem::Contact))
      addAll(state.webShortcuts.map(NowItem::Link))
    }
      .filter { item ->
        matchesHandwrittenQuery(item, letter)
      }
      .sortedWith(compareByDescending<NowItem> { it.key in state.favorites })
      .take(200)
  }

  BoxWithConstraints(
    modifier = modifier
      .fillMaxSize()
      .onGloballyPositioned { gestureOrigin = it.positionInRoot() }
      .pointerInput(Unit) {
        awaitEachGesture {
          val down = awaitFirstDown(requireUnconsumed = false)
          val start = down.position
          val startInRoot = start + gestureOrigin
          val startSample = StrokePoint(startInRoot.x, startInRoot.y, down.uptimeMillis)
          val writing = writingZone.contains(startInRoot)
          var last = start
          var dragStarted = false
          var pageCandidate = false
          var tapConsumed = down.isConsumed
          if (writing) {
            // Nothing is cleared until movement passes touch slop, so taps are untouched.
          }
          while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            tapConsumed = tapConsumed || change.isConsumed
            if (!change.pressed) break
            val position = change.position
            val dx = abs(position.x - start.x)
            val dy = abs(position.y - start.y)
            if (chosenLetter != null && change.isConsumed && dy > dx) return@awaitEachGesture
            if (!dragStarted && (dx > viewConfiguration.touchSlop || dy > viewConfiguration.touchSlop)) {
              dragStarted = true
              if (writing) {
                pendingJob?.cancel()
                pendingJob = null
                reading = false
                if (recognition != null || chosenLetter != null) {
                  strokes = emptyList()
                  strokeSamples = emptyList()
                  recognition = null
                  chosenLetter = null
                }
                activeStroke = listOf(start, position)
                activeStrokeSamples = listOf(
                  startSample,
                  StrokePoint(
                    position.x + gestureOrigin.x,
                    position.y + gestureOrigin.y,
                    change.uptimeMillis,
                  ),
                )
              } else {
                pageCandidate = dx >= dy
              }
            }
            if (dragStarted) {
              if (writing) {
                change.consume()
                activeStroke = activeStroke + position
                activeStrokeSamples = activeStrokeSamples +
                  StrokePoint(
                    position.x + gestureOrigin.x,
                    position.y + gestureOrigin.y,
                    change.uptimeMillis,
                  )
              } else if (pageCandidate) {
                change.consume()
              } else {
                break
              }
              last = position
            }
          }
          if (!dragStarted) {
            if (!tapConsumed) onWallpaperTap(startInRoot.x, startInRoot.y)
            return@awaitEachGesture
          }
          if (writing) {
            val finished = activeStroke
            val finishedSamples = activeStrokeSamples
            activeStroke = emptyList()
            activeStrokeSamples = emptyList()
            if (finished.size >= 2) {
              val all: List<List<Offset>> = strokes + listOf(finished)
              val allSamples = strokeSamples + listOf(finishedSamples)
              val boundedStrokes = all.takeLast(MAX_HANDWRITING_STROKES)
              val boundedSamples = allSamples.takeLast(MAX_HANDWRITING_STROKES)
              strokes = boundedStrokes
              strokeSamples = boundedSamples
              if (totalLength(all) >= minLengthPx) {
                recognitionGeneration += 1
                val generation = recognitionGeneration
                reading = true
                pendingJob = scope.launch {
                  try {
                    delay(760)
                    val area = writingArea
                    val result = onRecognize(
                      boundedSamples,
                      area.left,
                      area.top,
                      area.width,
                      area.height,
                    )
                    currentCoroutineContext().ensureActive()
                    if (recognitionGeneration == generation && result != null) {
                      recognition = result
                      chosenLetter = result.bestText.uppercase(Locale.ROOT)
                      strokes = emptyList()
                      strokeSamples = emptyList()
                      if (hapticsEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                      }
                    } else if (recognitionGeneration == generation) {
                      strokes = emptyList()
                      strokeSamples = emptyList()
                    }
                  } finally {
                    if (recognitionGeneration == generation) {
                      reading = false
                      pendingJob = null
                    }
                  }
                }
              } else {
                strokes = emptyList()
                strokeSamples = emptyList()
              }
            } else {
              strokes = emptyList()
              strokeSamples = emptyList()
            }
          } else {
            val intent = HomeGestureClassifier.classifyPageSwipe(
              start = start,
              end = last,
              pageWidthPx = size.width.toFloat(),
            )
            if (intent != null) {
              pendingJob?.cancel()
              pendingJob = null
              reading = false
              strokes = emptyList()
              strokeSamples = emptyList()
              activeStroke = emptyList()
              activeStrokeSamples = emptyList()
              recognition = null
              chosenLetter = null
              if (intent == HomeGestureIntent.NextPage) currentOpenApps() else currentOpenWidgets()
            }
          }
        }
      },
  ) {
    val compact = maxWidth > maxHeight
    val horizontalPadding = if (compact) 18.dp else 18.dp
    var gridCapacity by remember { mutableIntStateOf(6) }

    Column(
      modifier = Modifier
        .fillMaxSize()
        .statusBarsPadding()
        .navigationBarsPadding()
        .padding(horizontal = horizontalPadding, vertical = if (compact) 12.dp else 18.dp),
    ) {
      HomeTopRow(
        date = dateText,
        greeting = greeting,
        onOpenSettings = onOpenSettings,
        onOpenCalendar = onOpenCalendar,
      )

      if (compact) {
        Spacer(Modifier.height(6.dp))
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .weight(1f),
          verticalAlignment = Alignment.Top,
        ) {
          Column(modifier = Modifier.weight(0.34f)) {
            ClockLine(time = timeText, suffix = amPm, compact = true, onClick = onOpenClock)
          }
          Spacer(Modifier.width(12.dp))
          Column(
            modifier = Modifier
              .weight(0.66f)
              .fillMaxHeight(),
          ) {
            NowHeader(
              chosenLetter = chosenLetter,
              candidates = recognition?.candidates?.map { it.letter }.orEmpty(),
              onChooseLetter = { chosenLetter = it.toString() },
              onClear = { clearScribble() },
            )
            Spacer(Modifier.height(4.dp))
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 18.dp),
            ) {
              BoxWithConstraints(
                modifier = Modifier
                  .fillMaxSize()
                  .onGloballyPositioned { coordinates ->
                    val origin = coordinates.positionInRoot()
                    writingZone = Rect(
                      left = origin.x,
                      top = origin.y,
                      right = origin.x + coordinates.size.width,
                      bottom = origin.y + coordinates.size.height,
                    )
                    writingArea = writingZone
                  },
              ) {
                val grid = calculateHomeGridMetrics(
                  widthDp = maxWidth.value,
                  heightDp = maxHeight.value,
                  compact = true,
                  layout = state.preferences.nowLayout,
                )
                LaunchedEffect(grid.capacity) { gridCapacity = grid.capacity }
                NowContent(
                  state = state,
                  matches = matches,
                  chosenLetter = chosenLetter,
                  columns = grid.columns,
                  maxItems = if (chosenLetter == null) grid.capacity else Int.MAX_VALUE,
                  iconSize = grid.iconSizeDp.dp,
                  rowSpacing = grid.rowSpacingDp.dp,
                  tileVerticalPadding = grid.tileVerticalPaddingDp.dp,
                  compact = true,
               onLaunch = onLaunch,
               onLongPressApp = { sheetApp = it },
                )
              }
            }
          }
        }
      } else {
        Spacer(Modifier.height(10.dp))
        ClockLine(time = timeText, suffix = amPm, compact = false, onClick = onOpenClock)
        Spacer(Modifier.height(26.dp))
        NowHeader(
          chosenLetter = chosenLetter,
          candidates = recognition?.candidates?.map { it.letter }.orEmpty(),
          onChooseLetter = { chosenLetter = it.toString() },
          onClear = { clearScribble() },
        )
        Spacer(Modifier.height(4.dp))
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
            .padding(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 18.dp),
        ) {
          BoxWithConstraints(
            modifier = Modifier
              .fillMaxSize()
              .onGloballyPositioned { coordinates ->
                val origin = coordinates.positionInRoot()
                writingZone = Rect(
                  left = origin.x,
                  top = origin.y,
                  right = origin.x + coordinates.size.width,
                  bottom = origin.y + coordinates.size.height,
                )
                writingArea = writingZone
                },
          ) {
            val grid = calculateHomeGridMetrics(
              widthDp = maxWidth.value,
              heightDp = maxHeight.value,
              compact = false,
              layout = state.preferences.nowLayout,
            )
            LaunchedEffect(grid.capacity) { gridCapacity = grid.capacity }
            NowContent(
              state = state,
              matches = matches,
              chosenLetter = chosenLetter,
              columns = grid.columns,
              maxItems = if (chosenLetter == null) grid.capacity else Int.MAX_VALUE,
              iconSize = grid.iconSizeDp.dp,
              rowSpacing = grid.rowSpacingDp.dp,
              tileVerticalPadding = grid.tileVerticalPaddingDp.dp,
              compact = false,
              onLaunch = onLaunch,
              onLongPressApp = { sheetApp = it },
            )
          }
        }
      }

      BottomLine(
        chosenLetter = chosenLetter,
        reading = reading,
        matchCount = matches.size,
        gridCapacity = gridCapacity,
        onTypeInstead = { onTypeInstead(chosenLetter.orEmpty(), true) },
        onSeeAll = { onTypeInstead(chosenLetter.orEmpty(), false) },
      )
      Spacer(Modifier.height(if (compact) 8.dp else 14.dp))
    }

    EdgeHandle(
      side = EdgeSide.Start,
      label = stringResource(R.string.widgets_title),
      onOpen = onOpenWidgets,
      modifier = Modifier.align(Alignment.CenterStart),
    )
    EdgeHandle(
      side = EdgeSide.End,
      label = stringResource(R.string.apps_title),
      onOpen = onOpenApps,
      modifier = Modifier.align(Alignment.CenterEnd),
    )
    InkLayer(
      strokes = if (activeStroke.isEmpty()) strokes else strokes + listOf(activeStroke),
      inkWidthPx = inkWidthPx,
      shadowWidthPx = inkShadowWidthPx,
    )
    val selectedApp = sheetApp
    if (selectedApp != null) {
      val shortcuts = remember(selectedApp) { appShortcuts(context, selectedApp) }
      AppActionSheet(
        app = selectedApp,
        isPinned = selectedApp.installKey in state.favorites,
        shortcuts = shortcuts,
        onDismiss = { sheetApp = null },
        onOpen = { sheetApp = null; onLaunch(NowItem.App(selectedApp)) },
        onTogglePin = { sheetApp = null; onToggleFavorite(selectedApp.installKey) },
        onAppInfo = { sheetApp = null; runCatching { openAppDetails(context, selectedApp) } },
        onShortcut = { shortcut -> sheetApp = null; startAppShortcut(context, selectedApp, shortcut.id) },
        onUninstall = { sheetApp = null; runCatching { uninstallApp(context, selectedApp) } },
      )
    }
  }
}


@Composable
private fun HomeTopRow(
  date: String,
  greeting: String,
  onOpenSettings: () -> Unit,
  onOpenCalendar: () -> Unit,
) {
  val colors = Ink.colors
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.Top,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      SageText(
        text = date,
        style = Ink.type.caption,
        color = colors.inkDim,
        maxLines = 1,
        modifier = Modifier.clickable(onClick = onOpenCalendar),
      )
      Spacer(Modifier.height(4.dp))
      SageText(
        text = greeting,
        style = Ink.type.bodySmall,
        color = colors.ink.copy(alpha = 0.82f),
        maxLines = 1,
      )
    }
    val interaction = remember { MutableInteractionSource() }
    val settingsDescription = stringResource(R.string.home_settings_desc)
    Box(
      modifier = Modifier
        .size(46.dp)
        .clip(CircleShape)
        .clickable(
          interactionSource = interaction,
          indication = null,
          role = Role.Button,
          onClickLabel = settingsDescription,
          onClick = onOpenSettings,
        )
        .semantics { contentDescription = settingsDescription },
      contentAlignment = Alignment.Center,
    ) {
      SlidersIcon(modifier = Modifier.size(22.dp), tint = colors.ink)
    }
  }
}

@Composable
private fun ClockLine(
  time: String,
  suffix: String,
  compact: Boolean,
  onClick: () -> Unit,
) {
  Row(modifier = Modifier.clickable(onClick = onClick), verticalAlignment = Alignment.Bottom) {
    SageText(
      text = time,
      style = if (compact) Ink.type.clockCompact else Ink.type.clock,
      color = Ink.colors.ink,
      maxLines = 1,
    )
    if (suffix.isNotBlank()) {
      Spacer(Modifier.width(8.dp))
      SageText(
        text = suffix,
        style = if (compact) Ink.type.label else Ink.type.item,
        color = Ink.colors.ink.copy(alpha = 0.72f),
        modifier = Modifier.padding(bottom = if (compact) 4.dp else 12.dp),
      )
    }
  }
}

@Composable
private fun NowHeader(
  chosenLetter: String?,
  candidates: List<Char>,
  onChooseLetter: (Char) -> Unit,
  onClear: () -> Unit,
) {
  val colors = Ink.colors
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    SageText(
      text = stringResource(
        if (chosenLetter == null) R.string.home_now else R.string.home_found,
      ),
      style = Ink.type.caption,
      color = colors.inkDim,
      maxLines = 1,
    )
    if (chosenLetter != null && candidates.isNotEmpty()) {
      Spacer(Modifier.width(10.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        for (candidate in candidates.distinct()) {
          val selected = candidate.toString() == chosenLetter
          val c = candidate.toString()
          val description = stringResource(R.string.home_use_letter, c)
          val interaction = remember(c, description) { MutableInteractionSource() }
          Box(
            modifier = Modifier
              .clip(CircleShape)
              .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClickLabel = description,
                onClick = { onChooseLetter(candidate) },
              )
              .semantics { contentDescription = description }
              .padding(horizontal = 7.dp, vertical = 4.dp),
          ) {
            SageText(
              text = c,
              style = Ink.type.item,
              color = if (selected) colors.accent else colors.inkMute,
              maxLines = 1,
            )
          }
        }
      }
    }
    Spacer(Modifier.weight(1f))
    if (chosenLetter == null) {
      SageText(
        text = stringResource(R.string.home_swipe_margins_hint),
        style = Ink.type.micro,
        color = colors.inkMute,
        maxLines = 1,
      )
    } else {
      InkTextAction(
        text = stringResource(R.string.home_clear_scribble),
        onClick = onClear,
        color = colors.inkDim,
        style = Ink.type.label,
      )
    }
  }
}

@Composable
private fun NowContent(
  state: LauncherUiState,
  matches: List<NowItem>,
  chosenLetter: String?,
  columns: Int,
  maxItems: Int,
  iconSize: androidx.compose.ui.unit.Dp,
  rowSpacing: androidx.compose.ui.unit.Dp,
  tileVerticalPadding: androidx.compose.ui.unit.Dp,
  compact: Boolean,
  onLaunch: (NowItem) -> Unit,
  onLongPressApp: (LauncherApp) -> Unit,
) {
  when {
    state.loadingApps && state.apps.isEmpty() -> {
      SageText(
        text = stringResource(R.string.apps_loading),
        style = Ink.type.bodySmall,
        color = Ink.colors.inkDim,
      )
    }

    chosenLetter != null && matches.isEmpty() -> {
      SageText(
        text = stringResource(R.string.home_no_matches, chosenLetter),
        style = Ink.type.body,
        color = Ink.colors.inkDim,
      )
    }

    chosenLetter == null && state.suggestions.isEmpty() -> {
      SageText(
        text = stringResource(R.string.apps_empty),
        style = Ink.type.body,
        color = Ink.colors.inkDim,
      )
    }

    else -> {
      val items = if (chosenLetter == null) {
        state.suggestions.map { it.item }.take(maxItems)
      } else {
        matches.take(maxItems)
      }
      NowGrid(
        items = items,
        favorites = state.favorites,
        columns = columns,
        iconSize = iconSize,
        rowSpacing = rowSpacing,
        tileVerticalPadding = tileVerticalPadding,
        compact = compact,
        onLaunch = onLaunch,
        onLongPressApp = onLongPressApp,
      )
    }
  }
}

@Composable
private fun NowGrid(
  items: List<NowItem>,
  favorites: Set<String>,
  columns: Int,
  iconSize: androidx.compose.ui.unit.Dp,
  rowSpacing: androidx.compose.ui.unit.Dp,
  tileVerticalPadding: androidx.compose.ui.unit.Dp,
  compact: Boolean,
  onLaunch: (NowItem) -> Unit,
  onLongPressApp: (LauncherApp) -> Unit,
) {
  val rows = items.chunked(columns)
  Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(rowSpacing)) {
    for (row in rows) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp),
      ) {
        for (index in 0 until columns) {
          val item = row.getOrNull(index)
          if (item == null) {
            Spacer(Modifier.weight(1f))
          } else {
            NowTile(
              item = item,
              pinned = item.key in favorites,
              iconSize = iconSize,
              tileVerticalPadding = tileVerticalPadding,
              compact = compact,
              onLaunch = onLaunch,
              onLongPressApp = onLongPressApp,
              modifier = Modifier.weight(1f),
            )
          }
        }
      }
    }
  }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun NowTile(
  item: NowItem,
  pinned: Boolean,
  iconSize: androidx.compose.ui.unit.Dp,
  tileVerticalPadding: androidx.compose.ui.unit.Dp,
  compact: Boolean,
  onLaunch: (NowItem) -> Unit,
  onLongPressApp: (LauncherApp) -> Unit,
  modifier: Modifier = Modifier,
) {
  val openDescription = when (item) {
    is NowItem.App -> stringResource(R.string.apps_open_desc, item.label)
    is NowItem.Contact -> stringResource(R.string.contact_call_desc, item.label)
    is NowItem.Link -> stringResource(R.string.web_open_desc, item.label)
  }
  val interaction = remember(item.key) { MutableInteractionSource() }
  Column(
    modifier = modifier
      .clip(androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
      .combinedClickable(
        interactionSource = interaction,
        indication = null,
        role = Role.Button,
        onClickLabel = openDescription,
        onLongClickLabel = if (item is NowItem.App) stringResource(R.string.apps_app_info) else null,
        onLongClick = { (item as? NowItem.App)?.app?.let(onLongPressApp) },
        onClick = { onLaunch(item) },
      )
      .padding(vertical = tileVerticalPadding, horizontal = 2.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Box(contentAlignment = Alignment.Center) {
      when (item) {
        is NowItem.App -> CachedAppIcon(app = item.app, size = iconSize)
        is NowItem.Contact -> ContactAvatar(label = item.label, size = iconSize)
        is NowItem.Link -> WebShortcutIcon(size = iconSize)
      }
      if (pinned) {
        Box(
          modifier = Modifier
            .align(Alignment.TopEnd)
            .size(8.dp)
            .clip(CircleShape)
            .background(Ink.colors.accent)
            .border(1.dp, Color.Black.copy(alpha = 0.35f), CircleShape),
        )
      }
    }
    Spacer(Modifier.height(if (compact) 2.dp else 7.dp))
    SageText(
      text = item.label,
      style = Ink.type.label,
      color = Ink.colors.ink,
      maxLines = 1,
      textAlign = TextAlign.Center,
      modifier = Modifier.fillMaxWidth(),
    )
  }
}

@Composable
private fun BottomLine(
  chosenLetter: String?,
  reading: Boolean,
  matchCount: Int,
  gridCapacity: Int,
  onTypeInstead: () -> Unit,
  onSeeAll: () -> Unit,
) {
  val colors = Ink.colors
  if (reading) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.Center,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      SageText(
        text = stringResource(R.string.home_scribble_reading),
        style = Ink.type.caption,
        color = colors.inkDim,
      )
    }
    return
  }

  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.Center,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (chosenLetter == null) {
      SageText(
        text = stringResource(R.string.home_scribble_hint),
        style = Ink.type.caption,
        color = colors.inkDim,
        maxLines = 1,
      )
      Spacer(Modifier.width(4.dp))
    }
    if (chosenLetter != null && matchCount > gridCapacity) {
      InkTextAction(
        text = stringResource(R.string.home_see_all_matches),
        onClick = onSeeAll,
        color = colors.accent,
        style = Ink.type.label,
      )
      Spacer(Modifier.width(4.dp))
    }
    InkTextAction(
      text = stringResource(R.string.home_type_instead),
      onClick = onTypeInstead,
      color = colors.ink,
      style = Ink.type.label,
    )
  }
}

@Composable
private fun InkLayer(
  strokes: List<List<Offset>>,
  inkWidthPx: Float,
  shadowWidthPx: Float,
) {
  Canvas(modifier = Modifier.fillMaxSize()) {
    for (stroke in strokes) {
      if (stroke.size < 2) continue
      val path = Path().apply {
        moveTo(stroke.first().x, stroke.first().y)
        for (index in 1 until stroke.size) {
          lineTo(stroke[index].x, stroke[index].y)
        }
      }
      drawPath(
        path = path,
        color = Color.Black.copy(alpha = 0.34f),
        style = Stroke(
          width = shadowWidthPx,
          cap = StrokeCap.Round,
          join = StrokeJoin.Round,
        ),
      )
      drawPath(
        path = path,
        color = Color.White.copy(alpha = 0.88f),
        style = Stroke(
          width = inkWidthPx,
          cap = StrokeCap.Round,
          join = StrokeJoin.Round,
        ),
      )
    }
  }
}

private fun totalLength(strokes: List<List<Offset>>): Float {
  var length = 0f
  for (stroke in strokes) {
    for (index in 1 until stroke.size) {
      val dx = stroke[index].x - stroke[index - 1].x
      val dy = stroke[index].y - stroke[index - 1].y
      length += hypot(dx, dy)
    }
  }
  return length
}

private const val MAX_HANDWRITING_STROKES = 64
