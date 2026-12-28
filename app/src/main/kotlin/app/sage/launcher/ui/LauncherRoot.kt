package app.sage.launcher.ui

import android.Manifest
import android.content.Intent
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.app.WallpaperManager
import android.provider.AlarmClock
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.sage.launcher.R
import app.sage.launcher.data.LauncherApp
import app.sage.launcher.data.LauncherUiState
import app.sage.launcher.data.NowItem
import app.sage.launcher.data.SearchEngines
import app.sage.launcher.data.launchApp
import app.sage.launcher.ui.theme.WallpaperWash
import kotlinx.coroutines.launch

private const val WIDGETS_PAGE = 0
private const val HOME_PAGE = 1
private const val APPS_PAGE = 2
private const val PAGE_COUNT = 3

@Composable
fun SageApp(
  state: LauncherUiState,
  viewModel: LauncherViewModel,
) {
  if (!state.onboarded) {
    OnboardingScreen(onStart = viewModel::completeOnboarding)
    return
  }

  val context = LocalContext.current
  val view = LocalView.current
  val focusManager = LocalFocusManager.current
  val keyboardController = LocalSoftwareKeyboardController.current
  val density = LocalDensity.current
  val haptic = LocalHapticFeedback.current
  val scope = rememberCoroutineScope()
  val pagerState = rememberPagerState(initialPage = HOME_PAGE, pageCount = { PAGE_COUNT })
  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
    viewModel.onHostResume()
    if (pagerState.currentPage == HOME_PAGE) {
      focusManager.clearFocus(force = true)
      keyboardController?.hide()
    }
  }
  var settingsOpen by rememberSaveable { mutableStateOf(false) }
  var appsRequest by remember { mutableStateOf(AppsOpenRequest()) }
  var requestSequence by remember { mutableIntStateOf(0) }
  val contactsDeniedMessage = stringResource(R.string.contacts_permission_denied)

  val contactsPermissionLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.RequestPermission(),
  ) { granted ->
    if (granted) {
      viewModel.refreshContactsAfterPermission()
    } else {
      Toast.makeText(context, contactsDeniedMessage, Toast.LENGTH_SHORT).show()
    }
  }

  BackHandler(enabled = settingsOpen) {
    settingsOpen = false
  }
  BackHandler(enabled = !settingsOpen && pagerState.currentPage != HOME_PAGE) {
    scope.launch { pagerState.animateScrollToPage(HOME_PAGE) }
  }

  fun hapticClick() {
    if (state.preferences.haptics) {
      haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }
  }

  fun launchItem(item: NowItem) {
    focusManager.clearFocus(force = true)
    keyboardController?.hide()
    val started = when (item) {
      is NowItem.App -> launchApp(context, item.app)
      is NowItem.Contact -> runCatching {
        context.startActivity(
          Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", item.contact.phoneNumber, null)),
        )
      }.isSuccess
      is NowItem.Link -> runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.shortcut.url)))
      }.isSuccess
    }
    if (started) {
      hapticClick()
      viewModel.recordLaunch(item)
    }
  }

  fun searchWeb(query: String) {
    val engine = SearchEngines.selected(state.preferences)
    val url = SearchEngines.buildUrl(engine, query) ?: return
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
  }

  fun interactWithWallpaper(x: Float, y: Float) {
    runCatching {
      WallpaperManager.getInstance(context).sendWallpaperCommand(
        view.windowToken,
        WallpaperManager.COMMAND_TAP,
        x.toInt(),
        y.toInt(),
        0,
        null,
      )
    }
  }

  fun openCalendar() {
    runCatching {
      context.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR))
    }
  }

  fun openClock() {
    val intent = Intent(AlarmClock.ACTION_SHOW_ALARMS)
    runCatching { context.startActivity(intent) }
  }

  fun showApps(query: String = "", focus: Boolean = false) {
    requestSequence += 1
    appsRequest = AppsOpenRequest(sequence = requestSequence, query = query, focus = focus)
    scope.launch { pagerState.animateScrollToPage(APPS_PAGE) }
  }

  fun showWidgets() {
    scope.launch { pagerState.animateScrollToPage(WIDGETS_PAGE) }
  }

  fun showHome() {
    focusManager.clearFocus(force = true)
    keyboardController?.hide()
    scope.launch { pagerState.animateScrollToPage(HOME_PAGE) }
  }

  fun handlePageSwipe(intent: HomeGestureIntent) {
    val target = when (intent) {
      HomeGestureIntent.PreviousPage -> pagerState.currentPage - 1
      HomeGestureIntent.NextPage -> pagerState.currentPage + 1
      HomeGestureIntent.Scribble -> return
    }
    if (target in 0 until PAGE_COUNT) {
      scope.launch { pagerState.animateScrollToPage(target) }
    }
  }

  val launchApp: (LauncherApp) -> Unit = { app -> launchItem(NowItem.App(app)) }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .onSizeChanged { size ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && size.width > 0) {
          val strip = with(density) { 52.dp.toPx() }.toInt().coerceAtMost(size.width / 3)
          val band = with(density) { 200.dp.toPx() }.toInt()
          val centerY = size.height / 2
          view.systemGestureExclusionRects = listOf(
            Rect(0, (centerY - band).coerceAtLeast(0), strip, (centerY + band).coerceAtMost(size.height)),
            Rect(
              size.width - strip,
              (centerY - band).coerceAtLeast(0),
              size.width,
              (centerY + band).coerceAtMost(size.height),
            ),
          )
        }
      },
  ) {
    WallpaperWash(modifier = Modifier.fillMaxSize())

    HorizontalPager(
      state = pagerState,
      modifier = Modifier.fillMaxSize(),
      userScrollEnabled = false,
      beyondViewportPageCount = 1,
      key = { page -> page },
    ) { page ->
      when (page) {
        WIDGETS_PAGE -> WidgetsScreen(
          state = state,
          host = viewModel.appWidgetHost,
          onRequestBind = viewModel::requestWidgetBind,
          onCompleteBind = viewModel::completeWidgetBind,
          onCancelBind = viewModel::cancelWidgetBind,
          onRemoveWidget = viewModel::removeWidget,
          onUpdateWidgetPlacement = viewModel::updateWidgetPlacement,
          onHome = { showHome() },
          onSwipePage = { handlePageSwipe(it) },
          modifier = Modifier.fillMaxSize(),
        )

        HOME_PAGE -> HomeScreen(
          state = state,
          onRecognize = viewModel::recognizeHandwriting,
          onLaunch = { item -> launchItem(item) },
          onOpenApps = { showApps() },
          onOpenWidgets = { showWidgets() },
          onTypeInstead = { query, focus -> showApps(query, focus) },
          onOpenSettings = { settingsOpen = true },
          onOpenCalendar = { openCalendar() },
          onOpenClock = { openClock() },
          onWallpaperTap = { x, y -> interactWithWallpaper(x, y) },
          onToggleFavorite = viewModel::toggleFavorite,
          modifier = Modifier.fillMaxSize(),
        )

        APPS_PAGE -> AppsScreen(
          state = state,
          request = appsRequest,
          onLaunch = launchApp,
          onContact = { contact -> launchItem(NowItem.Contact(contact)) },
          onLink = { shortcut -> launchItem(NowItem.Link(shortcut)) },
          onSearchWeb = { query -> searchWeb(query) },
          onToggleFavorite = viewModel::toggleFavorite,
          onHome = { showHome() },
          onSwipePage = { intent -> handlePageSwipe(intent) },
          activeEngineName = SearchEngines.selected(state.preferences).name,
          modifier = Modifier.fillMaxSize(),
        )
      }
    }

    if (settingsOpen) {
      SettingsPanel(
        state = state,
        onClose = { settingsOpen = false },
        onSetSmartSuggestions = viewModel::setSmartSuggestions,
        onSetHaptics = viewModel::setHaptics,
        onSetNowLayout = viewModel::setNowLayout,
        onSetWidgetOverlap = viewModel::setWidgetOverlap,
        onSetIconPack = viewModel::setIconPack,
        onSetContactsInSearch = viewModel::setContactsInSearch,
        onRequestContactsPermission = {
          contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
        },
        onSetSearchEngine = viewModel::setSearchEngine,
        onAddSearchEngine = viewModel::addSearchEngine,
        onRemoveSearchEngine = viewModel::removeSearchEngine,
        onAddWebShortcut = viewModel::addWebShortcut,
        onRemoveWebShortcut = viewModel::removeWebShortcut,
        onForgetLearning = viewModel::forgetLearning,
        onDownloadHandwritingModel = viewModel::downloadHandwritingModel,
      )
    }
  }
}
