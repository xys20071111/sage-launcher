package app.sage.launcher.data

import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale

data class WebSearchEngine(
  val id: String,
  val name: String,
  /** URL template containing %s, or a SearXNG-style base URL. */
  val template: String,
  val builtIn: Boolean = false,
  /** Marks a SearXNG endpoint so settings can present it specially. */
  val searxng: Boolean = false,
)

/**
 * Web search is a browser hand-off: Sage itself never fetches suggestions.
 * Users can choose any template, which makes a personal SearXNG instance a
 * first-class option. Network is only used by the separately opted-in handwriting
 * model download.
 */
object SearchEngines {
  const val DEFAULT_ID = "builtin:searxng"
  const val QUERY_PLACEHOLDER = "%s"

  val builtIns: List<WebSearchEngine> = listOf(
    WebSearchEngine("builtin:searxng", "SearXNG", "https://searx.be/search?q=%s", true, true),
    WebSearchEngine("builtin:duckduckgo", "DuckDuckGo", "https://duckduckgo.com/?q=%s", true),
    WebSearchEngine("builtin:bing", "Bing", "https://www.bing.com/search?q=%s", true),
    WebSearchEngine("builtin:google", "Google", "https://www.google.com/search?q=%s", true),
    WebSearchEngine("builtin:baidu", "百度", "https://www.baidu.com/s?wd=%s", true),
  )

  fun all(custom: List<WebSearchEngine>): List<WebSearchEngine> = builtIns + custom

  fun selected(preferences: LauncherPreferences): WebSearchEngine {
    val all = all(preferences.customSearchEngines)
    return all.firstOrNull { it.id == preferences.searchEngineId } ?: all.first()
  }

  fun buildUrl(engine: WebSearchEngine, query: String): String? {
    val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
    val template = engine.template.trim()
    if (template.isEmpty()) return null
    return when {
      template.contains(QUERY_PLACEHOLDER) -> template.replace(QUERY_PLACEHOLDER, encoded)
      template.contains("{query}") -> template.replace("{query}", encoded)
      else -> null
    }
  }

  /**
   * Accepts a full URL template or a SearXNG instance address. A bare address
   * is expanded to <instance>/search?q=%s, which is the common SearXNG shape.
   */
  fun normalizeUserTemplate(raw: String): String? {
    var value = raw.trim()
    if (value.isEmpty()) return null
    val lower = value.lowercase(Locale.ROOT)
    if (!value.contains("://")) {
      value = "https://$value"
    } else if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
      return null
    }
    if (!value.contains(QUERY_PLACEHOLDER) && !value.contains("{query}")) return null
    val probe = value.replace(QUERY_PLACEHOLDER, "query").replace("{query}", "query")
    val uri = runCatching { java.net.URI(probe) }.getOrNull() ?: return null
    if (uri.host.isNullOrBlank()) return null
    return value
  }

  /** Turns a SearXNG instance URL into a search template. */
  fun searxngTemplate(instance: String): String? {
    var value = instance.trim()
    if (value.isEmpty()) return null
    val lower = value.lowercase(Locale.ROOT)
    if (!value.contains("://")) {
      value = "https://$value"
    } else if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
      return null
    }
    if (!value.contains(QUERY_PLACEHOLDER) && !value.contains("{query}")) {
      value = value.trimEnd('/')
      value = if (value.endsWith("/search", ignoreCase = true)) {
        "$value?q=%s"
      } else {
        "$value/search?q=%s"
      }
    }
    return normalizeUserTemplate(value)
  }

  fun customId(): String = "custom:" + java.util.UUID.randomUUID().toString()
}
