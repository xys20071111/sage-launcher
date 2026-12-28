package app.sage.launcher.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sage.launcher.R
import app.sage.launcher.data.LauncherApp
import app.sage.launcher.data.LauncherContact
import app.sage.launcher.data.LauncherUiState
import app.sage.launcher.data.NowItem
import app.sage.launcher.data.WebShortcut
import app.sage.launcher.data.openAppDetails
import app.sage.launcher.data.appShortcuts
import app.sage.launcher.data.startAppShortcut
import app.sage.launcher.data.uninstallApp
import app.sage.launcher.ui.theme.AppIcon
import app.sage.launcher.ui.theme.CachedAppIcon
import app.sage.launcher.ui.theme.ContactAvatar
import app.sage.launcher.ui.theme.WebShortcutIcon
import app.sage.launcher.ui.theme.ChevronLeftIcon
import app.sage.launcher.ui.theme.CloseIcon
import app.sage.launcher.ui.theme.EdgeHandle
import app.sage.launcher.ui.theme.EdgeSide
import app.sage.launcher.ui.theme.Hairline
import app.sage.launcher.ui.theme.Ink
import app.sage.launcher.ui.theme.InkPanel
import app.sage.launcher.ui.theme.InkShadow
import app.sage.launcher.ui.theme.InkTextAction
import app.sage.launcher.ui.theme.SageText
import app.sage.launcher.ui.theme.SearchIcon
import java.util.Locale
import kotlinx.coroutines.delay
import kotlin.math.abs

/** A navigation request carried from Home into the app list/search screen. */
data class AppsOpenRequest(
  val sequence: Int = 0,
  val query: String = "",
  val focus: Boolean = false,
)

@Composable
fun AppsScreen(
  state: LauncherUiState,
  request: AppsOpenRequest,
  onLaunch: (LauncherApp) -> Unit,
  onContact: (LauncherContact) -> Unit,
  onLink: (WebShortcut) -> Unit,
  onSearchWeb: (String) -> Unit,
  onToggleFavorite: (String) -> Unit,
  onHome: () -> Unit,
  onSwipePage: (HomeGestureIntent) -> Unit,
  activeEngineName: String,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val keyboardController = LocalSoftwareKeyboardController.current
  val focusRequester = remember { FocusRequester() }
  val colors = Ink.colors

  var query by rememberSaveable { mutableStateOf("") }
  var sheetApp by remember { mutableStateOf<LauncherApp?>(null) }
  val sheetShortcuts = remember(sheetApp) { sheetApp?.let { appShortcuts(context, it) }.orEmpty() }
  var searchTop by remember { mutableStateOf(0f) }
  var searchBottom by remember { mutableStateOf(0f) }
  val currentOnSwipePage by rememberUpdatedState(onSwipePage)

  BackHandler(enabled = sheetApp != null) { sheetApp = null }

  LaunchedEffect(request.sequence) {
    query = request.query
    if (request.focus) {
      delay(320)
      runCatching { focusRequester.requestFocus() }
      keyboardController?.show()
    }
  }

  val normalizedQuery = remember(query) { query.trim().lowercase(Locale.ROOT) }
  val compactQuery = remember(normalizedQuery) { normalizedQuery.filterNot(Char::isWhitespace) }
  val visibleApps = remember(state.apps, normalizedQuery, compactQuery) {
    if (normalizedQuery.isEmpty()) {
      state.apps
    } else {
      state.apps.filter { app ->
        val bareSearchKey = app.searchKey.replace(" ", "")
        app.label.lowercase(Locale.ROOT).contains(normalizedQuery) ||
          app.searchKey.contains(normalizedQuery) ||
          bareSearchKey.contains(compactQuery) ||
          app.initials.startsWith(normalizedQuery) ||
          app.initials.startsWith(compactQuery)
      }
    }
  }

  val contactMatches = remember(state.contacts, normalizedQuery, compactQuery) {
    if (normalizedQuery.isEmpty()) emptyList()
    else state.contacts
      .filter { contact -> NowItem.Contact(contact).matchesQuery(normalizedQuery, compactQuery) }
      .take(MAX_PEOPLE_RESULTS)
  }
  val linkMatches = remember(state.webShortcuts, normalizedQuery, compactQuery) {
    if (normalizedQuery.isEmpty()) emptyList()
    else state.webShortcuts
      .filter { shortcut -> NowItem.Link(shortcut).matchesQuery(normalizedQuery, compactQuery) }
      .take(MAX_LINK_RESULTS)
  }
  val trimmedQuery = query.trim()
  val pageSwipeModifier = if (sheetApp == null) {
    Modifier.pageSwipeDetector(
      searchTop = searchTop,
      searchBottom = searchBottom,
      onSwipePage = { currentOnSwipePage(it) },
    )
  } else {
    Modifier
  }

  val homeDescription = stringResource(R.string.apps_home_desc)
  val searchDescription = stringResource(R.string.apps_search_desc)
  val clearSearchDescription = stringResource(R.string.apps_search_clear)
  val homeInteraction = remember { MutableInteractionSource() }

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(Color.Black.copy(alpha = 0.20f))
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
              interactionSource = homeInteraction,
              indication = null,
              role = Role.Button,
              onClickLabel = homeDescription,
              onClick = onHome,
            )
            .semantics { contentDescription = homeDescription },
          contentAlignment = Alignment.Center,
        ) {
          ChevronLeftIcon(modifier = Modifier.size(22.dp), tint = colors.ink)
        }
        Spacer(Modifier.width(1.dp))
        Column(modifier = Modifier.weight(1f)) {
          SageText(
            text = stringResource(R.string.apps_title),
            style = Ink.type.title,
            color = colors.ink,
          )
          SageText(
            text = if (state.loadingApps && state.apps.isEmpty()) {
              stringResource(R.string.apps_loading)
            } else {
              stringResource(R.string.apps_subtitle, state.apps.size)
            },
            style = Ink.type.caption.copy(letterSpacing = 1.2.sp, shadow = null),
            color = colors.inkMute,
            maxLines = 1,
          )
        }
      }

      if (state.apps.isEmpty()) {
        LaunchedEffect(Unit) {
          searchTop = 0f
          searchBottom = 0f
        }
      }
      if (state.apps.isNotEmpty()) {
        Spacer(Modifier.height(12.dp))
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { coordinates ->
              searchTop = coordinates.positionInRoot().y
              searchBottom = searchTop + coordinates.size.height
            },
          verticalAlignment = Alignment.CenterVertically,
        ) {
          SearchIcon(modifier = Modifier.size(18.dp), tint = colors.inkMute)
          Spacer(Modifier.width(11.dp))
          BasicTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier
              .weight(1f)
              .focusRequester(focusRequester)
              .semantics { contentDescription = searchDescription },
            singleLine = true,
            textStyle = Ink.type.body.copy(
              color = colors.ink,
              fontSize = 17.sp,
              shadow = InkShadow,
            ),
            cursorBrush = SolidColor(colors.accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { keyboardController?.hide() }),
            decorationBox = { innerTextField ->
              Box(
                modifier = Modifier.padding(vertical = 11.dp),
                contentAlignment = Alignment.CenterStart,
              ) {
                if (query.isEmpty()) {
                  SageText(
                    text = stringResource(R.string.apps_search_hint),
                    style = Ink.type.body.copy(shadow = InkShadow),
                    color = colors.inkMute,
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
                .size(42.dp)
                .clip(CircleShape)
                .clickable(
                  interactionSource = clearInteraction,
                  indication = null,
                  role = Role.Button,
                  onClick = { query = "" },
                )
                .semantics { contentDescription = clearSearchDescription },
              contentAlignment = Alignment.Center,
            ) {
              CloseIcon(modifier = Modifier.size(17.dp), tint = colors.inkDim)
            }
          }
        }
        Hairline(color = colors.ink.copy(alpha = 0.22f))
        Spacer(Modifier.height(4.dp))
      }

      Box(
        modifier = Modifier
          .fillMaxWidth()
          .weight(1f),
        contentAlignment = Alignment.Center,
      ) {
        when {
          state.loadingApps && state.apps.isEmpty() -> {
            SageText(
              text = stringResource(R.string.apps_loading),
              style = Ink.type.body,
              color = colors.inkDim,
            )
          }

          state.apps.isEmpty() -> {
            Column(
              modifier = Modifier.padding(horizontal = 18.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              SageText(
                text = stringResource(R.string.apps_empty),
                style = Ink.type.title,
                color = colors.ink,
                textAlign = TextAlign.Center,
              )
              Spacer(Modifier.height(8.dp))
              SageText(
                text = stringResource(R.string.apps_empty_body),
                style = Ink.type.bodySmall,
                color = colors.inkDim,
                textAlign = TextAlign.Center,
              )
            }
          }

          visibleApps.isEmpty() && contactMatches.isEmpty() && linkMatches.isEmpty() -> {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              SageText(
                text = stringResource(R.string.apps_no_results, query.trim()),
                style = Ink.type.title,
                color = colors.ink,
                textAlign = TextAlign.Center,
              )
              Spacer(Modifier.height(8.dp))
              SageText(
                text = stringResource(R.string.apps_no_results_body),
                style = Ink.type.bodySmall,
                color = colors.inkDim,
                textAlign = TextAlign.Center,
              )
              if (trimmedQuery.isNotEmpty()) {
                Spacer(Modifier.height(18.dp))
                WebSearchAction(
                  engineName = activeEngineName,
                  query = trimmedQuery,
                  onClick = { onSearchWeb(trimmedQuery) },
                )
              }
            }
          }

          else -> {
            AppsGrid(
              apps = visibleApps,
              favorites = state.favorites,
              showSections = normalizedQuery.isEmpty(),
              contactMatches = contactMatches,
              linkMatches = linkMatches,
              queryText = trimmedQuery,
              engineName = activeEngineName,
              onLaunch = onLaunch,
              onLongPress = { sheetApp = it },
              onContact = onContact,
              onLink = onLink,
              onSearchWeb = { onSearchWeb(trimmedQuery) },
              modifier = Modifier.fillMaxSize(),
            )
          }
        }
      }
    }

    EdgeHandle(
      side = EdgeSide.Start,
      label = stringResource(R.string.home_edge_label),
      onOpen = onHome,
      modifier = Modifier.align(Alignment.CenterStart),
    )

    val appForSheet = sheetApp
    if (appForSheet != null) {
      AppActionSheet(
        app = appForSheet,
        isPinned = appForSheet.installKey in state.favorites ||
          (!appForSheet.isProfileCopy && appForSheet.packageName in state.favorites),
        onDismiss = { sheetApp = null },
        onOpen = {
          sheetApp = null
          onLaunch(appForSheet)
        },
        onTogglePin = {
          sheetApp = null
          onToggleFavorite(appForSheet.installKey)
        },
        onAppInfo = {
          sheetApp = null
          runCatching { openAppDetails(context, appForSheet) }
        },
        shortcuts = sheetShortcuts,
        onShortcut = { shortcut ->
          sheetApp = null
          startAppShortcut(context, appForSheet, shortcut.id)
        },
        onUninstall = {
          sheetApp = null
          runCatching { uninstallApp(context, appForSheet) }
        },
      )
    }
  }
}

@Composable
private fun AppsGrid(
  apps: List<LauncherApp>,
  favorites: Set<String>,
  showSections: Boolean,
  contactMatches: List<LauncherContact> = emptyList(),
  linkMatches: List<WebShortcut> = emptyList(),
  queryText: String = "",
  engineName: String = "",
  onLaunch: (LauncherApp) -> Unit,
  onLongPress: (LauncherApp) -> Unit,
  onContact: (LauncherContact) -> Unit = {},
  onLink: (WebShortcut) -> Unit = {},
  onSearchWeb: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val pinnedApps = apps.filter {
    it.installKey in favorites || (!it.isProfileCopy && it.packageName in favorites)
  }
  val rest = apps.filterNot {
    it.installKey in favorites || (!it.isProfileCopy && it.packageName in favorites)
  }
  val groups = remember(rest) {
    rest.groupBy { app ->
      if (app.initial in 'A'..'Z') app.initial.toString() else "#"
    }.toList().sortedBy { (section, _) -> if (section == "#") "ZZZ" else section }
  }

  LazyVerticalGrid(
    columns = GridCells.Adaptive(minSize = 74.dp),
    modifier = modifier,
    contentPadding = PaddingValues(start = 2.dp, end = 2.dp, top = 6.dp, bottom = 28.dp),
    horizontalArrangement = Arrangement.spacedBy(4.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    if (!showSections) {
      if (contactMatches.isNotEmpty()) {
        item(key = "section-people", span = { GridItemSpan(maxLineSpan) }) {
          SectionLabel(stringResource(R.string.apps_people_section))
        }
        for (contact in contactMatches) {
          item(key = "result-${contact.key}", span = { GridItemSpan(maxLineSpan) }) {
            ContactResultRow(contact = contact, onClick = onContact)
          }
        }
      }

      if (linkMatches.isNotEmpty()) {
        item(key = "section-web", span = { GridItemSpan(maxLineSpan) }) {
          SectionLabel(stringResource(R.string.apps_web_section))
        }
        for (shortcut in linkMatches) {
          item(key = "result-${shortcut.key}", span = { GridItemSpan(maxLineSpan) }) {
            LinkResultRow(shortcut = shortcut, onClick = onLink)
          }
        }
      }

      if (apps.isNotEmpty()) {
        item(key = "section-apps", span = { GridItemSpan(maxLineSpan) }) {
          SectionLabel(stringResource(R.string.apps_apps_section))
        }
        items(items = apps, key = { app -> app.key }) { app ->
          AppsGridTile(
            app = app,
            pinned = app.installKey in favorites ||
              (!app.isProfileCopy && app.packageName in favorites),
            onLaunch = onLaunch,
            onLongPress = onLongPress,
          )
        }
      }

      if (queryText.isNotBlank()) {
        item(key = "search-web", span = { GridItemSpan(maxLineSpan) }) {
          WebSearchAction(
            engineName = engineName,
            query = queryText,
            onClick = onSearchWeb,
          )
        }
      }
      return@LazyVerticalGrid
    }

    if (pinnedApps.isNotEmpty()) {
      item(
        key = "section-pinned",
        span = { GridItemSpan(maxLineSpan) },
      ) {
        SectionLabel(stringResource(R.string.apps_pinned_section))
      }
      items(items = pinnedApps, key = { app -> "pinned-${app.key}" }) { app ->
        AppsGridTile(
          app = app,
          pinned = true,
          onLaunch = onLaunch,
          onLongPress = onLongPress,
        )
      }
    }

    for ((section, sectionApps) in groups) {
      item(
        key = "section-$section",
        span = { GridItemSpan(maxLineSpan) },
      ) {
        SectionLabel(if (section == "#") stringResource(R.string.apps_section_other) else section)
      }
      items(items = sectionApps, key = { app -> app.key }) { app ->
        AppsGridTile(
          app = app,
          pinned = app.installKey in favorites ||
            (!app.isProfileCopy && app.packageName in favorites),
          onLaunch = onLaunch,
          onLongPress = onLongPress,
        )
      }
    }
  }
}

@Composable
private fun ContactResultRow(
  contact: LauncherContact,
  onClick: (LauncherContact) -> Unit,
) {
  val callDescription = stringResource(R.string.contact_call_desc, contact.label)
  val interaction = remember(contact.key) { MutableInteractionSource() }
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(18.dp))
      .clickable(
        interactionSource = interaction,
        indication = null,
        role = Role.Button,
        onClickLabel = callDescription,
        onClick = { onClick(contact) },
      )
      .padding(horizontal = 4.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    ContactAvatar(label = contact.label, size = 44.dp)
    Spacer(Modifier.width(12.dp))
    Column(modifier = Modifier.weight(1f)) {
      SageText(
        text = contact.label,
        style = Ink.type.item,
        color = Ink.colors.ink,
        maxLines = 1,
      )
      Spacer(Modifier.height(2.dp))
      SageText(
        text = contact.phoneNumber,
        style = Ink.type.bodySmall,
        color = Ink.colors.inkDim,
        maxLines = 1,
      )
    }
  }
}

@Composable
private fun LinkResultRow(
  shortcut: WebShortcut,
  onClick: (WebShortcut) -> Unit,
) {
  val openDescription = stringResource(R.string.web_open_desc, shortcut.label)
  val interaction = remember(shortcut.key) { MutableInteractionSource() }
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(18.dp))
      .clickable(
        interactionSource = interaction,
        indication = null,
        role = Role.Button,
        onClickLabel = openDescription,
        onClick = { onClick(shortcut) },
      )
      .padding(horizontal = 4.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    WebShortcutIcon(size = 40.dp)
    Spacer(Modifier.width(12.dp))
    Column(modifier = Modifier.weight(1f)) {
      SageText(
        text = shortcut.label,
        style = Ink.type.item,
        color = Ink.colors.ink,
        maxLines = 1,
      )
      Spacer(Modifier.height(2.dp))
      SageText(
        text = shortcut.url,
        style = Ink.type.bodySmall,
        color = Ink.colors.inkDim,
        maxLines = 1,
      )
    }
  }
}

@Composable
private fun WebSearchAction(
  engineName: String,
  query: String,
  onClick: () -> Unit,
) {
  val label = stringResource(R.string.apps_search_web, engineName, query)
  val interaction = remember { MutableInteractionSource() }
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(top = 16.dp, bottom = 8.dp)
      .clip(RoundedCornerShape(18.dp))
      .background(Color.White.copy(alpha = 0.11f))
      .clickable(
        interactionSource = interaction,
        indication = null,
        role = Role.Button,
        onClickLabel = label,
        onClick = onClick,
      )
      .padding(horizontal = 14.dp, vertical = 13.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    SearchIcon(modifier = Modifier.size(18.dp), tint = Ink.colors.inkDim)
    Spacer(Modifier.width(11.dp))
    Column(modifier = Modifier.weight(1f)) {
      SageText(text = label, style = Ink.type.bodySmall, color = Ink.colors.ink, maxLines = 2)
      SageText(
        text = stringResource(R.string.apps_search_web_short),
        style = Ink.type.micro,
        color = Ink.colors.inkMute,
        maxLines = 1,
      )
    }
  }
}

private const val MAX_PEOPLE_RESULTS = 24
private const val MAX_LINK_RESULTS = 24

private fun NowItem.matchesQuery(normalizedQuery: String, compactQuery: String): Boolean {
  val lowerLabel = label.lowercase(Locale.ROOT)
  val bareSearchKey = searchKey.replace(" ", "")
  return lowerLabel.contains(normalizedQuery) ||
    searchKey.contains(normalizedQuery) ||
    bareSearchKey.contains(compactQuery) ||
    initials.startsWith(normalizedQuery) ||
    initials.startsWith(compactQuery)
}

@Composable
private fun SectionLabel(text: String) {
  SageText(
    text = text,
    style = Ink.type.caption.copy(letterSpacing = 1.6.sp, shadow = null),
    color = Ink.colors.inkMute,
    modifier = Modifier.padding(start = 2.dp, top = 14.dp, bottom = 1.dp),
  )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppsGridTile(
  app: LauncherApp,
  pinned: Boolean,
  onLaunch: (LauncherApp) -> Unit,
  onLongPress: (LauncherApp) -> Unit,
) {
  val openDescription = stringResource(R.string.apps_open_desc, app.label)
  val pinDescription = stringResource(R.string.apps_pinned_indicator)
  val interaction = remember(app.key) { MutableInteractionSource() }
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(18.dp))
      .combinedClickable(
        interactionSource = interaction,
        indication = null,
        role = Role.Button,
        onClickLabel = openDescription,
        onLongClickLabel = stringResource(R.string.apps_app_info),
        onLongClick = { onLongPress(app) },
        onClick = { onLaunch(app) },
      )
      .padding(vertical = 8.dp, horizontal = 2.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Box {
      CachedAppIcon(app = app, size = 52.dp)
      if (pinned) {
        Box(
          modifier = Modifier
            .align(Alignment.TopEnd)
            .size(8.dp)
            .clip(CircleShape)
            .background(Ink.colors.accent)
            .semantics { contentDescription = pinDescription },
        )
      }
    }
    Spacer(Modifier.height(6.dp))
    SageText(
      text = app.label,
      style = Ink.type.label,
      color = Ink.colors.ink,
      maxLines = 2,
      textAlign = TextAlign.Center,
      modifier = Modifier.fillMaxWidth(),
    )
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppActionSheet(
  app: LauncherApp,
  isPinned: Boolean,
  onDismiss: () -> Unit,
  onOpen: () -> Unit,
  onTogglePin: () -> Unit,
  onAppInfo: () -> Unit,
  shortcuts: List<android.content.pm.ShortcutInfo> = emptyList(),
  onShortcut: (android.content.pm.ShortcutInfo) -> Unit = {},
  onUninstall: () -> Unit = {},
) {
  val colors = Ink.colors
  val outside = remember { MutableInteractionSource() }
  val inside = remember { MutableInteractionSource() }
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color.Black.copy(alpha = 0.56f))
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
        .padding(horizontal = 10.dp, vertical = 10.dp)
        .navigationBarsPadding()
        .clickable(interactionSource = inside, indication = null, onClick = {}),
      shape = RoundedCornerShape(28.dp),
    ) {
      Column(modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          CachedAppIcon(app = app, size = 56.dp)
          Spacer(Modifier.width(14.dp))
          Column(modifier = Modifier.weight(1f)) {
            SageText(text = app.label, style = Ink.type.title, color = colors.ink, maxLines = 2)
            Spacer(Modifier.height(2.dp))
            SageText(
              text = app.packageName,
              style = Ink.type.bodySmall,
              color = colors.inkMute,
              maxLines = 1,
            )
          }
        }
        Spacer(Modifier.height(12.dp))
        Hairline()
        Spacer(Modifier.height(4.dp))
        SheetAction(
          text = stringResource(R.string.apps_open),
          onClick = onOpen,
          color = colors.ink,
        )
        SheetAction(
          text = stringResource(if (isPinned) R.string.apps_unpin else R.string.apps_pin),
          onClick = onTogglePin,
          color = colors.accent,
        )
        SheetAction(
          text = stringResource(R.string.apps_app_info),
          onClick = onAppInfo,
          color = colors.inkDim,
        )
        shortcuts.forEach { shortcut ->
          val label = shortcut.shortLabel?.toString()?.takeIf(String::isNotBlank) ?: shortcut.id
          SheetAction(text = label, onClick = { onShortcut(shortcut) }, color = colors.inkDim)
        }
        if (!app.isProfileCopy) {
          SheetAction(
            text = stringResource(R.string.apps_uninstall),
            onClick = onUninstall,
            color = colors.inkDim,
          )
        }
      }
    }
  }
}

@Composable
private fun SheetAction(
  text: String,
  onClick: () -> Unit,
  color: Color,
) {
  val interaction = remember { MutableInteractionSource() }
  Box(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(12.dp))
      .clickable(
        interactionSource = interaction,
        indication = null,
        role = Role.Button,
        onClick = onClick,
      )
      .padding(horizontal = 4.dp, vertical = 14.dp),
  ) {
    SageText(text = text, style = Ink.type.item, color = color)
  }
}
