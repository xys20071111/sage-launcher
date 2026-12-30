package app.sage.launcher.data

import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.os.UserHandle

enum class AppCategory {
  SOCIAL,
  MEDIA,
  PRODUCTIVITY,
  GAMES,
  UTILITIES,
  OTHER,
}

/** One launchable installation, resolved from Android's launcher APIs. */
data class LauncherApp(
  val packageName: String,
  val activityName: String,
  val label: String,
  val icon: Drawable?,
  val category: AppCategory,
  /** Android user that owns this app install; null keeps JVM-only models lightweight. */
  val user: UserHandle? = null,
  /** Stable user serial/id used to distinguish otherwise identical installs. */
  val userId: Long = user?.hashCode()?.toLong() ?: 0L,
  /** True when this app is installed outside the launcher process's own profile. */
  val isProfileCopy: Boolean = false,
  val isWorkProfile: Boolean = false,
  val isCloneProfile: Boolean = false,
  /** Predecoded icon for dense Compose grids; null in unit tests. */
  val iconBitmap: Bitmap? = null,
  /** Latin search form, e.g. pinyin for Chinese labels. */
  val searchKey: String = label.lowercase(),
  /** Initials of searchKey words, e.g. "wx" for "wei xin". */
  val initials: String = SearchText.initialsFor(label),
) {
  /** Stable per-install identity so personal and profile copies stay independent. */
  val key: String = if (isProfileCopy) {
    "$userId:$packageName/$activityName"
  } else {
    "$packageName/$activityName"
  }
  val installKey: String = if (isProfileCopy) "$userId:$packageName" else packageName
  val initial: Char
    get() = initials.firstOrNull()?.uppercaseChar() ?: '#'
}

/** A phone contact, read only after an explicit permission grant. */
data class LauncherContact(
  val contactId: Long,
  val label: String,
  val phoneNumber: String,
  val searchKey: String,
  val initials: String,
) {
  val key: String = "contact:$contactId"
  val initial: Char
    get() = initials.firstOrNull()?.uppercaseChar() ?: '#'
}

/** A user-curated web shortcut. It is just a URL; Sage never crawls it. */
data class WebShortcut(
  val id: String,
  val label: String,
  val url: String,
  val searchKey: String = label.lowercase(),
  val initials: String = SearchText.initialsFor(label),
) {
  val key: String = "web:$id"
  val initial: Char
    get() = initials.firstOrNull()?.uppercaseChar() ?: '#'
}

/** A unified home/search item: an app, a person, or a web shortcut. */
sealed interface NowItem {
  val key: String
  val label: String
  val searchKey: String
  val initials: String
  val initial: Char
    get() = initials.firstOrNull()?.uppercaseChar() ?: '#'

  data class App(val app: LauncherApp) : NowItem {
    override val key: String get() = app.installKey
    override val label: String get() = app.label
    override val searchKey: String get() = app.searchKey
    override val initials: String get() = app.initials
  }

  data class Contact(val contact: LauncherContact) : NowItem {
    override val key: String get() = contact.key
    override val label: String get() = contact.label
    override val searchKey: String get() = contact.searchKey
    override val initials: String get() = contact.initials
  }

  data class Link(val shortcut: WebShortcut) : NowItem {
    override val key: String get() = shortcut.key
    override val label: String get() = shortcut.label
    override val searchKey: String get() = shortcut.searchKey
    override val initials: String get() = shortcut.initials
  }
}

/** Local-only launch history. */
data class UsageRecord(
  val count: Int = 0,
  val lastUsed: Long = 0L,
  val slotCounts: List<Int> = List(4) { 0 },
)

enum class SuggestionReason {
  PINNED,
  USUAL_TIME,
  RECENT,
  FREQUENT,
}

data class Suggestion(
  val item: NowItem,
  val reason: SuggestionReason,
  val score: Double,
)

data class LauncherPreferences(
  val smartSuggestions: Boolean = true,
  val haptics: Boolean = true,
  val contactsInSearch: Boolean = false,
  val searchEngineId: String = SearchEngines.DEFAULT_ID,
  val customSearchEngines: List<WebSearchEngine> = emptyList(),
  val allowWidgetOverlap: Boolean = true,
  val nowLayout: NowLayout = NowLayout.FOUR_BY_FIVE,
  /** Package name of the selected icon pack, or empty for the system icons. */
  val iconPackPackage: String = "",
)

enum class HandwritingModelState {
  CHECKING,
  NOT_DOWNLOADED,
  DOWNLOADING,
  READY,
  FAILED,
}

/** An icon pack that exposes an appfilter.xml mapping. */
data class InstalledIconPack(
  val packageName: String,
  val label: String,
  val icon: Drawable?,
)

/** Freeform placement of a widget on the widgets page, in board-local dp. */
data class WidgetPlacement(
  val widgetId: Int,
  val xDp: Float,
  val yDp: Float,
  val widthDp: Float,
  val heightDp: Float,
  val orientation: String = "portrait",
)

/** A complete, immutable snapshot of the launcher UI state. */
data class LauncherUiState(
  val loadingApps: Boolean = true,
  val apps: List<LauncherApp> = emptyList(),
  val favorites: Set<String> = emptySet(),
  val usage: Map<String, UsageRecord> = emptyMap(),
  val suggestions: List<Suggestion> = emptyList(),
  val contacts: List<LauncherContact> = emptyList(),
  val webShortcuts: List<WebShortcut> = emptyList(),
  val widgetIds: List<Int> = emptyList(),
  val widgetPlacements: List<WidgetPlacement> = emptyList(),
  val iconPacks: List<InstalledIconPack> = emptyList(),
  val preferences: LauncherPreferences = LauncherPreferences(),
  val onboarded: Boolean = false,
  val isDefaultLauncher: Boolean = false,
  val handwritingModelState: HandwritingModelState = HandwritingModelState.CHECKING,
  val handwritingModelError: String? = null,
  val versionName: String = "2.4.0",
)
