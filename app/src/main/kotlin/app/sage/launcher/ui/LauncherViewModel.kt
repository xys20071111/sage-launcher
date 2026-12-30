package app.sage.launcher.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.sage.launcher.data.AppRepository
import app.sage.launcher.data.ContactRepository
import app.sage.launcher.data.InstalledIconPack
import app.sage.launcher.data.LauncherApp
import app.sage.launcher.data.LauncherContact
import app.sage.launcher.data.LauncherPreferences
import app.sage.launcher.data.LauncherUiState
import app.sage.launcher.data.HandwritingModelState
import app.sage.launcher.data.NowItem
import app.sage.launcher.data.NowLayout
import app.sage.launcher.data.SearchEngines
import app.sage.launcher.data.SearchText
import app.sage.launcher.data.StarterApps
import app.sage.launcher.data.Suggestion
import app.sage.launcher.data.SuggestionEngine
import app.sage.launcher.data.SuggestionReason
import app.sage.launcher.data.UsageStore
import app.sage.launcher.data.WebSearchEngine
import app.sage.launcher.data.WebShortcut
import app.sage.launcher.data.WidgetBindRequest
import app.sage.launcher.data.WidgetHostManager
import app.sage.launcher.data.WidgetPlacement
import app.sage.launcher.util.DigitalInkLetterRecognizer
import app.sage.launcher.util.LetterRecognizer
import app.sage.launcher.util.RecognitionResult
import app.sage.launcher.util.StrokePoint
import android.appwidget.AppWidgetProviderInfo
import java.net.URI
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class LauncherViewModel(application: Application) : AndroidViewModel(application) {

  private val repository = AppRepository(application)
  private val contactsRepository = ContactRepository(application)
  private val store = UsageStore(application)
  private val widgetHost = WidgetHostManager(application)
  private val handwritingRecognizer = DigitalInkLetterRecognizer()
  private var refreshJob: Job? = null
  private var contactsJob: Job? = null

  private val _state = MutableStateFlow(
    LauncherUiState(
      favorites = store.loadFavorites(),
      usage = store.loadUsage(),
      preferences = store.loadPreferences(),
      webShortcuts = store.loadWebShortcuts(),
      widgetIds = store.loadWidgetIds(),
      widgetPlacements = store.loadWidgetPlacements(),
      onboarded = store.loadOnboarded(),
      versionName = repository.installedVersionName(),
      isDefaultLauncher = repository.isDefaultLauncher(),
    ),
  )
  val state: StateFlow<LauncherUiState> = _state.asStateFlow()
  val appWidgetHost get() = widgetHost.host

  override fun onCleared() {
    handwritingRecognizer.close()
    widgetHost.stop()
    super.onCleared()
  }

  init {
    refreshApps()
    refreshHandwritingModelState()
  }

  fun refreshHandwritingModelState() {
    viewModelScope.launch {
      val downloaded = handwritingRecognizer.isModelDownloaded()
      _state.update {
        if (it.handwritingModelState == HandwritingModelState.DOWNLOADING) {
          it
        } else {
          it.copy(
            handwritingModelState = when {
              downloaded -> HandwritingModelState.READY
              it.handwritingModelState == HandwritingModelState.FAILED -> HandwritingModelState.FAILED
              else -> HandwritingModelState.NOT_DOWNLOADED
            },
          )
        }
      }
    }
  }

  fun downloadHandwritingModel() {
    if (_state.value.handwritingModelState == HandwritingModelState.DOWNLOADING) return
    _state.update {
      it.copy(
        handwritingModelState = HandwritingModelState.DOWNLOADING,
        handwritingModelError = null,
      )
    }
    viewModelScope.launch {
      val error = runCatching { handwritingRecognizer.downloadModel() }.exceptionOrNull()
      if (error != null) Log.e(TAG, "Digital Ink model download failed", error)
      _state.update {
        it.copy(
          handwritingModelState = if (error == null) HandwritingModelState.READY
          else HandwritingModelState.FAILED,
          handwritingModelError = error?.let(::describeHandwritingError),
        )
      }
    }
  }

  private fun describeHandwritingError(error: Throwable): String {
    val chain = generateSequence(error) { it.cause }.take(5).toList()
    return chain.asReversed().joinToString(" → ") { cause ->
      val detail = cause.message?.takeIf(String::isNotBlank)
      if (detail == null) cause.javaClass.simpleName else "${cause.javaClass.simpleName}: $detail"
    }
  }

  suspend fun recognizeHandwriting(
    strokes: List<List<StrokePoint>>,
    areaLeft: Float,
    areaTop: Float,
    areaWidth: Float,
    areaHeight: Float,
  ): RecognitionResult? {
    if (_state.value.handwritingModelState == HandwritingModelState.READY) {
      val attempt = runCatching {
        handwritingRecognizer.recognize(strokes, areaLeft, areaTop, areaWidth, areaHeight)
      }
      attempt.exceptionOrNull()?.let { if (it is CancellationException) throw it }
      val result = attempt.getOrNull()
      if (result != null) {
        return result
      }
      Log.w(
        TAG,
        "ML Kit failed or returned no mapped letter; falling back to templates",
        attempt.exceptionOrNull(),
      )
    }
    return withContext(Dispatchers.Default) { LetterRecognizer.recognizeText(strokes) }
  }

  /** Reloads the app drawer without a flashing spinner when a list is already present. */
  fun refreshApps() {
    refreshJob?.cancel()
    refreshJob = viewModelScope.launch {
      _state.update {
        it.copy(
          loadingApps = it.apps.isEmpty(),
          versionName = repository.installedVersionName(),
          isDefaultLauncher = repository.isDefaultLauncher(),
        )
      }
      val preferences = _state.value.preferences
      val iconPacks = repository.loadIconPacks()
      val apps = repository.loadLaunchableApps(preferences.iconPackPackage)
      val contacts = if (preferences.contactsInSearch) {
        contactsRepository.loadContacts()
      } else {
        emptyList()
      }
      val now = System.currentTimeMillis()
      _state.update { current ->
        current.copy(loadingApps = false, apps = apps, contacts = contacts, iconPacks = iconPacks)
          .withFreshSuggestions(now)
      }
    }
  }

  /** Called when the launcher becomes visible again. */
  fun onHostResume() {
    refreshHandwritingModelState()
    val current = _state.value
    if (current.preferences.contactsInSearch && !contactsRepository.hasPermission()) {
      val preferences = savePreferences { it.copy(contactsInSearch = false) }
      _state.update {
        it.copy(preferences = preferences, contacts = emptyList()).withFreshSuggestions(
          System.currentTimeMillis(),
        )
      }
    }
    _state.update {
      it.copy(
        isDefaultLauncher = repository.isDefaultLauncher(),
        versionName = repository.installedVersionName(),
      )
    }
    refreshApps()
  }

  /** Records a local launch and immediately updates the contextual ranking. */
  fun recordLaunch(item: NowItem) {
    val now = System.currentTimeMillis()
    _state.update { current ->
      val usage = store.recordLaunch(
        usage = current.usage,
        key = item.key,
        nowMillis = now,
        zone = ZoneId.systemDefault(),
      )
      current.copy(usage = usage).withFreshSuggestions(now)
    }
  }

  fun recordLaunch(app: LauncherApp) = recordLaunch(NowItem.App(app))

  fun toggleFavorite(key: String) {
    val favorites = store.toggleFavorite(key)
    val now = System.currentTimeMillis()
    _state.update { current ->
      current.copy(favorites = favorites).withFreshSuggestions(now)
    }
  }

  fun forgetLearning() {
    val usage = store.clearUsage()
    val now = System.currentTimeMillis()
    _state.update { current ->
      current.copy(usage = usage).withFreshSuggestions(now)
    }
  }

  fun setSmartSuggestions(enabled: Boolean) {
    val preferences = savePreferences { it.copy(smartSuggestions = enabled) }
    val now = System.currentTimeMillis()
    _state.update { current ->
      current.copy(preferences = preferences).withFreshSuggestions(now)
    }
  }

  fun setHaptics(enabled: Boolean) {
    val preferences = savePreferences { it.copy(haptics = enabled) }
    _state.update { it.copy(preferences = preferences) }
  }

  fun setWidgetOverlap(enabled: Boolean) {
    val preferences = savePreferences { it.copy(allowWidgetOverlap = enabled) }
    _state.update { it.copy(preferences = preferences) }
  }

  fun setNowLayout(layout: NowLayout) {
    val preferences = savePreferences { it.copy(nowLayout = layout) }
    _state.update { it.copy(preferences = preferences) }
  }

  fun setIconPack(packageName: String) {
    val preferences = savePreferences { it.copy(iconPackPackage = packageName) }
    _state.update { it.copy(preferences = preferences) }
    refreshApps()
  }

  fun setContactsInSearch(enabled: Boolean) {
    if (enabled && !contactsRepository.hasPermission()) return
    val preferences = savePreferences { it.copy(contactsInSearch = enabled) }
    _state.update {
      it.copy(
        preferences = preferences,
        contacts = if (enabled) it.contacts else emptyList(),
      ).withFreshSuggestions(System.currentTimeMillis())
    }
    if (enabled) {
      loadContacts()
    } else {
      contactsJob?.cancel()
    }
  }

  fun refreshContactsAfterPermission() {
    val preferences = savePreferences { it.copy(contactsInSearch = true) }
    _state.update { it.copy(preferences = preferences) }
    loadContacts()
  }

  private fun loadContacts() {
    contactsJob?.cancel()
    contactsJob = viewModelScope.launch {
      val contacts = contactsRepository.loadContacts()
      val now = System.currentTimeMillis()
      _state.update { current ->
        current.copy(contacts = contacts).withFreshSuggestions(now)
      }
    }
  }

  fun setSearchEngine(engineId: String) {
    val available = SearchEngines.all(_state.value.preferences.customSearchEngines)
    if (available.none { it.id == engineId }) return
    val preferences = savePreferences { it.copy(searchEngineId = engineId) }
    _state.update { it.copy(preferences = preferences) }
  }

  fun addSearchEngine(engine: WebSearchEngine) {
    val preferences = savePreferences {
      it.copy(
        customSearchEngines = it.customSearchEngines + engine,
        searchEngineId = engine.id,
      )
    }
    _state.update { it.copy(preferences = preferences) }
  }

  fun removeSearchEngine(engineId: String) {
    val preferences = savePreferences { current ->
      val remaining = current.customSearchEngines.filterNot { it.id == engineId }
      val active = if (current.searchEngineId == engineId) SearchEngines.DEFAULT_ID
      else current.searchEngineId
      current.copy(customSearchEngines = remaining, searchEngineId = active)
    }
    _state.update { it.copy(preferences = preferences) }
  }

  fun addWebShortcut(label: String, url: String): Boolean {
    val safeLabel = label.trim()
    val safeUrl = normalizeWebUrl(url) ?: return false
    if (safeLabel.isEmpty()) return false
    val searchKey = SearchText.latin(safeLabel)
    val shortcut = WebShortcut(
      id = UUID.randomUUID().toString(),
      label = safeLabel,
      url = safeUrl,
      searchKey = searchKey,
      initials = SearchText.initialsOf(searchKey),
    )
    val shortcuts = _state.value.webShortcuts + shortcut
    store.saveWebShortcuts(shortcuts)
    _state.update { it.copy(webShortcuts = shortcuts).withFreshSuggestions(System.currentTimeMillis()) }
    return true
  }

  fun removeWebShortcut(id: String) {
    val shortcuts = _state.value.webShortcuts.filterNot { it.id == id }
    store.saveWebShortcuts(shortcuts)
    _state.update { it.copy(webShortcuts = shortcuts).withFreshSuggestions(System.currentTimeMillis()) }
  }

  /** Returns null when the widget was bound directly and is already on the page. */
  fun requestWidgetBind(provider: AppWidgetProviderInfo): WidgetBindRequest? {
    val widgetId = widgetHost.allocateId()
    if (widgetHost.tryBind(widgetId, provider.provider)) {
      addWidgetId(widgetId)
      return null
    }
    return WidgetBindRequest(widgetId = widgetId, provider = provider.provider)
  }

  fun completeWidgetBind(request: WidgetBindRequest): Boolean {
    val bound = widgetHost.tryBind(request.widgetId, request.provider) ||
      widgetHost.widgetInfo(request.widgetId) != null
    if (bound) {
      addWidgetId(request.widgetId)
    } else {
      widgetHost.deleteId(request.widgetId)
    }
    return bound
  }

  fun cancelWidgetBind(request: WidgetBindRequest) {
    widgetHost.deleteId(request.widgetId)
  }

  fun removeWidget(widgetId: Int) {
    widgetHost.deleteId(widgetId)
    val ids = _state.value.widgetIds.filterNot { it == widgetId }
    val placements = _state.value.widgetPlacements.filterNot { it.widgetId == widgetId }
    store.saveWidgetIds(ids)
    store.saveWidgetPlacements(placements)
    _state.update { it.copy(widgetIds = ids, widgetPlacements = placements) }
  }

  fun updateWidgetPlacement(placement: WidgetPlacement) {
    val current = _state.value.widgetPlacements
    if (current.any { it == placement }) return
    val next = current.filterNot {
      it.widgetId == placement.widgetId && it.orientation == placement.orientation
    } + placement
    store.saveWidgetPlacements(next)
    _state.update { it.copy(widgetPlacements = next) }
  }

  private fun addWidgetId(widgetId: Int) {
    val current = _state.value.widgetIds
    if (widgetId in current) return
    val ids = current + widgetId
    store.saveWidgetIds(ids)
    _state.update { it.copy(widgetIds = ids) }
  }

  fun completeOnboarding() {
    store.setOnboarded(true)
    _state.update { it.copy(onboarded = true) }
  }

  private fun LauncherUiState.withFreshSuggestions(nowMillis: Long): LauncherUiState {
    val candidates = buildList {
      addAll(apps.map(NowItem::App))
      addAll(contacts.map(NowItem::Contact))
      addAll(webShortcuts.map(NowItem::Link))
    }
    val ranked = SuggestionEngine.rank(
      items = candidates,
      usage = usage,
      favorites = favorites,
      nowMillis = nowMillis,
      zone = ZoneId.systemDefault(),
      smartEnabled = preferences.smartSuggestions,
      limit = SUGGESTION_LIMIT,
    )
    val chosen = ranked.map { it.item.key }.toSet()
    val starters = StarterApps.select(
      apps = apps,
      excludedPackages = chosen,
      limit = SUGGESTION_LIMIT - ranked.size,
    )
    return copy(
      suggestions = ranked + starters.map {
        Suggestion(item = NowItem.App(it), reason = SuggestionReason.FREQUENT, score = 0.0)
      },
    )
  }

  private fun savePreferences(
    transform: (LauncherPreferences) -> LauncherPreferences,
  ): LauncherPreferences {
    val current = store.loadPreferences()
    val updated = transform(current)
    store.savePreferences(updated)
    return updated
  }

  private fun normalizeWebUrl(raw: String): String? {
    var value = raw.trim()
    if (value.isEmpty()) return null
    if (!value.startsWith("http://", ignoreCase = true) &&
      !value.startsWith("https://", ignoreCase = true)
    ) {
      value = "https://$value"
    }
    val uri = runCatching { URI(value) }.getOrNull() ?: return null
    if (uri.host.isNullOrBlank()) return null
    return value
  }

  private companion object {
    const val SUGGESTION_LIMIT = 48
    const val TAG = "SageHandwriting"
  }
}
