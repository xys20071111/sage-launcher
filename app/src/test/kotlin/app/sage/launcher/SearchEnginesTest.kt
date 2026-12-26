package app.sage.launcher

import app.sage.launcher.data.LauncherPreferences
import app.sage.launcher.data.SearchEngines
import app.sage.launcher.data.WebSearchEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchEnginesTest {

  @Test
  fun searxngIsTheDefaultEngine() {
    val engine = SearchEngines.selected(LauncherPreferences())
    assertEquals("SearXNG", engine.name)
    assertTrue(engine.searxng)
  }

  @Test
  fun buildsASearxngSearchUrl() {
    val engine = SearchEngines.builtIns.first()
    val url = SearchEngines.buildUrl(engine, "privacy search")
    assertEquals("https://searx.be/search?q=privacy+search", url)
  }

  @Test
  fun bareSearxngBecameAnInstanceSearchTemplate() {
    assertEquals(
      "https://searx.example/search?q=%s",
      SearchEngines.searxngTemplate("searx.example"),
    )
    assertEquals(
      "https://my.host/searx/search?q=%s",
      SearchEngines.searxngTemplate("https://my.host/searx/"),
    )
    assertEquals(
      "https://searx.example/search?q=%s",
      SearchEngines.searxngTemplate("searx.example/search"),
    )
  }

  @Test
  fun customTemplateNeedsAQueryPlaceholder() {
    assertEquals(
      "https://example.org/find?q={query}",
      SearchEngines.normalizeUserTemplate("https://example.org/find?q={query}"),
    )
    assertEquals(
      "https://example.org/find?q=%s",
      SearchEngines.normalizeUserTemplate("https://example.org/find?q=%s"),
    )
    assertNull(SearchEngines.normalizeUserTemplate("https://example.org/find"))
    assertNull(SearchEngines.normalizeUserTemplate("ftp://example.org/?q=%s"))
  }

  @Test
  fun customEnginesJoinTheSelectionAndCanBecomeActive() {
    val custom = WebSearchEngine(
      id = "custom:one",
      name = "SearXNG · mine",
      template = "https://search.example/search?q=%s",
      searxng = true,
    )
    val prefs = LauncherPreferences(
      searchEngineId = custom.id,
      customSearchEngines = listOf(custom),
    )
    val selected = SearchEngines.selected(prefs)
    assertEquals(custom.id, selected.id)
    assertEquals(6, SearchEngines.all(prefs.customSearchEngines).size)
  }

  @Test
  fun unknownActiveIdFallsBackToSearxng() {
    val selected = SearchEngines.selected(
      LauncherPreferences(searchEngineId = "missing", customSearchEngines = emptyList()),
    )
    assertEquals(SearchEngines.DEFAULT_ID, selected.id)
  }

  @Test
  fun queryTemplateCanBeEmptyOnlyWhenBuildingUrlFails() {
    val engine = WebSearchEngine(id = "broken", name = "Broken", template = "https://example.org/")
    assertNull(SearchEngines.buildUrl(engine, "test"))
    assertNotNull(SearchEngines.normalizeUserTemplate("https://example.org/?q=%s"))
  }
}
