package app.sage.launcher.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Small SharedPreferences store for on-device preferences, learning data,
 * user web shortcuts, search engines and widget ids. Android backup is
 * disabled, so none of this leaves the device.
 */
class UsageStore(context: Context) {

  private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  fun loadUsage(): Map<String, UsageRecord> {
    val raw = prefs.getString(KEY_USAGE, null) ?: return emptyMap()
    return runCatching {
      val root = JSONObject(raw)
      buildMap {
        for (key in root.keys()) {
          val item = root.optJSONObject(key) ?: continue
          val slots = item.optJSONArray(KEY_SLOTS)
          val counts = List(4) { index -> slots?.optInt(index, 0) ?: 0 }
          put(
            key,
            UsageRecord(
              count = item.optInt(KEY_COUNT, 0),
              lastUsed = item.optLong(KEY_LAST_USED, 0L),
              slotCounts = counts,
            ),
          )
        }
      }
    }.getOrElse { emptyMap() }
  }

  fun recordLaunch(
    usage: Map<String, UsageRecord>,
    key: String,
    nowMillis: Long,
    zone: java.time.ZoneId = java.time.ZoneId.systemDefault(),
  ): Map<String, UsageRecord> {
    val slot = SuggestionEngine.daySlot(nowMillis, zone)
    val previous = usage[key] ?: UsageRecord()
    val updated = previous.copy(
      count = previous.count + 1,
      lastUsed = nowMillis,
      slotCounts = previous.slotCounts.mapIndexed { index, value ->
        if (index == slot) value + 1 else value
      },
    )
    val next = usage + (key to updated)
    save(KEY_USAGE, encodeUsage(next))
    return next
  }

  fun clearUsage(): Map<String, UsageRecord> {
    prefs.edit().remove(KEY_USAGE).apply()
    return emptyMap()
  }

  fun loadFavorites(): Set<String> =
    prefs.getStringSet(KEY_FAVORITES, emptySet())?.toSet() ?: emptySet()

  fun toggleFavorite(key: String): Set<String> {
    val current = loadFavorites().toMutableSet()
    if (!current.add(key)) current.remove(key)
    prefs.edit().putStringSet(KEY_FAVORITES, current).apply()
    return current
  }

  fun loadPreferences(): LauncherPreferences {
    return LauncherPreferences(
      smartSuggestions = prefs.getBoolean(KEY_SMART, true),
      haptics = prefs.getBoolean(KEY_HAPTICS, true),
      contactsInSearch = prefs.getBoolean(KEY_CONTACTS, false),
      searchEngineId = prefs.getString(KEY_SEARCH_ENGINE, null)
        ?.takeIf { it.isNotBlank() }
        ?: SearchEngines.DEFAULT_ID,
      customSearchEngines = loadCustomEngines(),
      allowWidgetOverlap = prefs.getBoolean(KEY_WIDGET_OVERLAP, true),
      nowLayout = NowLayout.fromStorage(prefs.getString(KEY_NOW_LAYOUT, null)),
      iconPackPackage = prefs.getString(KEY_ICON_PACK, "") ?: "",
    )
  }

  fun savePreferences(preferences: LauncherPreferences) {
    prefs.edit()
      .putBoolean(KEY_SMART, preferences.smartSuggestions)
      .putBoolean(KEY_HAPTICS, preferences.haptics)
      .putBoolean(KEY_CONTACTS, preferences.contactsInSearch)
      .putString(KEY_SEARCH_ENGINE, preferences.searchEngineId)
      .putString(KEY_CUSTOM_ENGINES, encodeCustomEngines(preferences.customSearchEngines))
      .putBoolean(KEY_WIDGET_OVERLAP, preferences.allowWidgetOverlap)
      .putString(KEY_NOW_LAYOUT, preferences.nowLayout.storageValue)
      .putString(KEY_ICON_PACK, preferences.iconPackPackage)
      .apply()
  }

  fun loadOnboarded(): Boolean = prefs.getBoolean(KEY_ONBOARDED, false)

  fun setOnboarded(onboarded: Boolean) {
    prefs.edit().putBoolean(KEY_ONBOARDED, onboarded).apply()
  }

  fun loadWebShortcuts(): List<WebShortcut> {
    val raw = prefs.getString(KEY_WEB_SHORTCUTS, null) ?: return emptyList()
    return runCatching {
      val array = JSONArray(raw)
      buildList {
        for (index in 0 until array.length()) {
          val item = array.optJSONObject(index) ?: continue
          val id = item.optString(KEY_ID).takeIf { it.isNotBlank() } ?: continue
          val label = item.optString(KEY_LABEL).trim().takeIf { it.isNotBlank() } ?: continue
          val url = item.optString(KEY_URL).trim().takeIf { it.isNotBlank() } ?: continue
          val searchKey = item.optString(KEY_SEARCH_KEY).ifBlank { SearchText.latin(label) }
          val initials = item.optString(KEY_INITIALS).ifBlank { SearchText.initialsOf(searchKey) }
          add(WebShortcut(id = id, label = label, url = url, searchKey = searchKey, initials = initials))
        }
      }
    }.getOrElse { emptyList() }
  }

  fun saveWebShortcuts(shortcuts: List<WebShortcut>) {
    val array = JSONArray()
    for (shortcut in shortcuts) {
      array.put(
        JSONObject()
          .put(KEY_ID, shortcut.id)
          .put(KEY_LABEL, shortcut.label)
          .put(KEY_URL, shortcut.url)
          .put(KEY_SEARCH_KEY, shortcut.searchKey)
          .put(KEY_INITIALS, shortcut.initials),
      )
    }
    save(KEY_WEB_SHORTCUTS, array.toString())
  }

  fun loadWidgetIds(): List<Int> {
    val raw = prefs.getString(KEY_WIDGET_IDS, null) ?: return emptyList()
    return runCatching {
      val array = JSONArray(raw)
      buildList {
        for (index in 0 until array.length()) {
          val id = array.optInt(index, -1)
          if (id >= 0) add(id)
        }
      }
    }.getOrElse { emptyList() }
  }

  fun saveWidgetIds(ids: List<Int>) {
    val array = JSONArray()
    ids.forEach(array::put)
    save(KEY_WIDGET_IDS, array.toString())
  }

  fun loadWidgetPlacements(): List<WidgetPlacement> {
    val raw = prefs.getString(KEY_WIDGET_PLACEMENTS, null) ?: return emptyList()
    return runCatching {
      val array = JSONArray(raw)
      buildList {
        for (index in 0 until array.length()) {
          val item = array.optJSONObject(index) ?: continue
          val id = item.optInt(KEY_ID, -1)
          val x = item.optDouble(KEY_X, Double.NaN)
          val y = item.optDouble(KEY_Y, Double.NaN)
          val w = item.optDouble(KEY_WIDTH, Double.NaN)
          val h = item.optDouble(KEY_HEIGHT, Double.NaN)
          if (id < 0 || !x.isFinite() || !y.isFinite() || !w.isFinite() || !h.isFinite()) continue
          if (w <= 0.0 || h <= 0.0) continue
          add(
            WidgetPlacement(
              id,
              x.toFloat(),
              y.toFloat(),
              w.toFloat(),
              h.toFloat(),
              item.optString(KEY_ORIENTATION, "portrait"),
            ),
          )
        }
      }
    }.getOrElse { emptyList() }
  }

  fun saveWidgetPlacements(placements: List<WidgetPlacement>) {
    val array = JSONArray()
    for (placement in placements) {
      array.put(
        JSONObject()
          .put(KEY_ID, placement.widgetId)
          .put(KEY_X, placement.xDp.toDouble())
          .put(KEY_Y, placement.yDp.toDouble())
          .put(KEY_WIDTH, placement.widthDp.toDouble())
          .put(KEY_HEIGHT, placement.heightDp.toDouble())
          .put(KEY_ORIENTATION, placement.orientation),
      )
    }
    save(KEY_WIDGET_PLACEMENTS, array.toString())
  }

  private fun loadCustomEngines(): List<WebSearchEngine> {
    val raw = prefs.getString(KEY_CUSTOM_ENGINES, null) ?: return emptyList()
    return runCatching {
      val array = JSONArray(raw)
      buildList {
        for (index in 0 until array.length()) {
          val item = array.optJSONObject(index) ?: continue
          val id = item.optString(KEY_ID).takeIf { it.isNotBlank() } ?: continue
          val name = item.optString(KEY_NAME).trim().takeIf { it.isNotBlank() } ?: continue
          val template = item.optString(KEY_TEMPLATE).trim().takeIf { it.isNotBlank() } ?: continue
          val searxng = item.optBoolean(KEY_SEARXNG, false)
          add(
            WebSearchEngine(
              id = id,
              name = name,
              template = template,
              builtIn = false,
              searxng = searxng,
            ),
          )
        }
      }
    }.getOrElse { emptyList() }
  }

  private fun encodeCustomEngines(engines: List<WebSearchEngine>): String {
    val array = JSONArray()
    for (engine in engines) {
      if (engine.builtIn) continue
      array.put(
        JSONObject()
          .put(KEY_ID, engine.id)
          .put(KEY_NAME, engine.name)
          .put(KEY_TEMPLATE, engine.template)
          .put(KEY_SEARXNG, engine.searxng),
      )
    }
    return array.toString()
  }

  private fun encodeUsage(usage: Map<String, UsageRecord>): String {
    val root = JSONObject()
    for ((key, record) in usage) {
      val slots = JSONArray()
      record.slotCounts.forEach { slots.put(it) }
      val item = JSONObject()
        .put(KEY_COUNT, record.count)
        .put(KEY_LAST_USED, record.lastUsed)
        .put(KEY_SLOTS, slots)
      root.put(key, item)
    }
    return root.toString()
  }

  private fun save(key: String, value: String) {
    prefs.edit().putString(key, value).apply()
  }

  private companion object {
    const val PREFS_NAME = "sage_local"
    const val KEY_USAGE = "usage_v1"
    const val KEY_FAVORITES = "favorites_v1"
    const val KEY_SMART = "smart_suggestions"
    const val KEY_HAPTICS = "haptics"
    const val KEY_ONBOARDED = "onboarded"
    const val KEY_CONTACTS = "contacts_in_search"
    const val KEY_SEARCH_ENGINE = "search_engine_id"
    const val KEY_CUSTOM_ENGINES = "custom_search_engines_v1"
    const val KEY_WEB_SHORTCUTS = "web_shortcuts_v1"
    const val KEY_WIDGET_IDS = "widget_ids_v1"
    const val KEY_WIDGET_PLACEMENTS = "widget_placements_v1"
    const val KEY_WIDGET_OVERLAP = "widget_overlap_v1"
    const val KEY_NOW_LAYOUT = "now_layout_v1"
    const val KEY_ICON_PACK = "icon_pack_v1"
    const val KEY_COUNT = "count"
    const val KEY_LAST_USED = "last"
    const val KEY_SLOTS = "slots"
    const val KEY_ID = "id"
    const val KEY_NAME = "name"
    const val KEY_TEMPLATE = "template"
    const val KEY_SEARXNG = "searxng"
    const val KEY_LABEL = "label"
    const val KEY_URL = "url"
    const val KEY_X = "x"
    const val KEY_Y = "y"
    const val KEY_WIDTH = "w"
    const val KEY_HEIGHT = "h"
    const val KEY_ORIENTATION = "orientation"
    const val KEY_SEARCH_KEY = "searchKey"
    const val KEY_INITIALS = "initials"
  }
}
