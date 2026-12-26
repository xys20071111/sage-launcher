package app.sage.launcher

import app.sage.launcher.data.AppCategory
import app.sage.launcher.data.LauncherApp
import app.sage.launcher.data.LauncherContact
import app.sage.launcher.data.WebShortcut
import app.sage.launcher.data.NowItem
import app.sage.launcher.data.Suggestion
import app.sage.launcher.data.SuggestionEngine
import app.sage.launcher.data.SuggestionReason
import app.sage.launcher.data.UsageRecord
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SuggestionEngineTest {

  private val Suggestion.app: LauncherApp
    get() = (item as NowItem.App).app

  private val utf8 = ZoneOffset.UTC

  private fun nowAt(day: Int, hour: Int): Long =
    LocalDateTime.of(2026, 3, day, hour, 30).toInstant(utf8).toEpochMilli()

  private fun app(label: String, packageName: String = "test.${label.lowercase()}") =
    LauncherApp(
      packageName = packageName,
      activityName = "$packageName.Main",
      label = label,
      icon = null,
      category = AppCategory.OTHER,
    )

  @Test
  fun pinnedAppsComeFirstEvenWithoutHistory() {
    val now = nowAt(10, 9)
    val a = app("Alpha")
    val b = app("Beta")
    val usage = mapOf(
      a.packageName to UsageRecord(count = 20, lastUsed = now - 1_000, slotCounts = listOf(5, 10, 5, 0)),
    )

    val result = SuggestionEngine.rank(
      items = listOf(a, b).map(NowItem::App),
      usage = usage,
      favorites = setOf(b.packageName),
      nowMillis = now,
      zone = utf8,
    )

    assertEquals(b.packageName, result.first().app.packageName)
    assertEquals(SuggestionReason.PINNED, result.first().reason)
  }

  @Test
  fun currentDayPartBoostsTheUsualApp() {
    val now = nowAt(15, 14) // afternoon slot
    val afternoon = app("Afternoon")
    val evening = app("Evening")
    val usage = mapOf(
      afternoon.packageName to UsageRecord(
        count = 6,
        lastUsed = now - 60_000,
        slotCounts = listOf(0, 0, 6, 0),
      ),
      evening.packageName to UsageRecord(
        count = 6,
        lastUsed = now - 60_000,
        slotCounts = listOf(0, 0, 0, 6),
      ),
    )

    val result = SuggestionEngine.rank(
      items = listOf(afternoon, evening).map(NowItem::App),
      usage = usage,
      favorites = emptySet(),
      nowMillis = now,
      zone = utf8,
    )

    assertEquals(afternoon.packageName, result.first().app.packageName)
    assertEquals(SuggestionReason.USUAL_TIME, result.first().reason)
  }

  @Test
  fun recentAppBeatsStaleFrequentApp() {
    val now = nowAt(20, 8)
    val recent = app("Recent")
    val stale = app("Stale")
    val usage = mapOf(
      recent.packageName to UsageRecord(
        count = 1,
        lastUsed = now - 60_000,
        slotCounts = listOf(0, 1, 0, 0),
      ),
      stale.packageName to UsageRecord(
        count = 6,
        lastUsed = now - 30L * 86_400_000,
        slotCounts = listOf(0, 0, 0, 0),
      ),
    )

    val result = SuggestionEngine.rank(
      items = listOf(recent, stale).map(NowItem::App),
      usage = usage,
      favorites = emptySet(),
      nowMillis = now,
      zone = utf8,
    )

    assertEquals(recent.packageName, result.first().app.packageName)
    assertEquals(SuggestionReason.RECENT, result.first().reason)
  }

  @Test
  fun unusedAppsAreNeverSuggestedWithoutAPin() {
    val apps = listOf(app("A"), app("B"), app("C"))
    val result = SuggestionEngine.rank(
      items = apps.map(NowItem::App),
      usage = emptyMap(),
      favorites = emptySet(),
      nowMillis = nowAt(11, 12),
      zone = utf8,
    )
    assertTrue(result.isEmpty())
  }

  @Test
  fun disabledSmartSuggestionsKeepPinsButIgnoreHistory() {
    val now = nowAt(12, 9)
    val pinned = app("Pinned")
    val learned = app("Learned")
    val result = SuggestionEngine.rank(
      items = listOf(pinned, learned).map(NowItem::App),
      usage = mapOf(
        pinned.packageName to UsageRecord(count = 3, lastUsed = now),
        learned.packageName to UsageRecord(count = 10, lastUsed = now),
      ),
      favorites = setOf(pinned.packageName),
      nowMillis = now,
      zone = utf8,
      smartEnabled = false,
    )
    assertEquals(listOf(pinned.packageName), result.map { it.app.packageName })
    assertEquals(SuggestionReason.PINNED, result.first().reason)
  }

  @Test
  fun respectsLimitAndSortsTiesDeterministically() {
    val now = nowAt(12, 9)
    val apps = listOf(app("Charlie"), app("Alpha"), app("Bravo"))
    val result = SuggestionEngine.rank(
      items = apps.map(NowItem::App),
      usage = apps.associate { it.packageName to UsageRecord(count = 1, lastUsed = now) },
      favorites = emptySet(),
      nowMillis = now,
      zone = utf8,
      limit = 2,
    )
    assertEquals(2, result.size)
    assertEquals("Alpha", result[0].app.label)
    assertEquals("Bravo", result[1].app.label)
  }

  @Test
  fun contactsAndWebShortcutsJoinTheSameRanking() {
    val now = nowAt(12, 16)
    val app = app("Alpha")
    val items = listOf(
      NowItem.App(app),
      NowItem.Contact(
        LauncherContact(
          contactId = 7,
          label = "Dana",
          phoneNumber = "10086",
          searchKey = "dana",
          initials = "d",
        ),
      ),
      NowItem.Link(
        WebShortcut(
          id = "news",
          label = "News",
          url = "https://example.org",
          searchKey = "news",
          initials = "n",
        ),
      ),
    )
    val result = SuggestionEngine.rank(
      items = items,
      usage = mapOf(
        app.packageName to UsageRecord(count = 1, lastUsed = now - 1000),
        "contact:7" to UsageRecord(count = 8, lastUsed = now - 500),
        "web:news" to UsageRecord(count = 10, lastUsed = now - 2000),
      ),
      favorites = emptySet(),
      nowMillis = now,
      zone = utf8,
      limit = 3,
    )
    assertEquals("web:news", result[0].item.key)
    assertEquals("contact:7", result[1].item.key)
  }

  @Test
  fun daySlotsCoverAllHours() {
    assertEquals(0, SuggestionEngine.daySlot(nowAt(1, 0), utf8))
    assertEquals(0, SuggestionEngine.daySlot(nowAt(1, 5), utf8))
    assertEquals(1, SuggestionEngine.daySlot(nowAt(1, 6), utf8))
    assertEquals(1, SuggestionEngine.daySlot(nowAt(1, 11), utf8))
    assertEquals(2, SuggestionEngine.daySlot(nowAt(1, 12), utf8))
    assertEquals(2, SuggestionEngine.daySlot(nowAt(1, 17), utf8))
    assertEquals(3, SuggestionEngine.daySlot(nowAt(1, 18), utf8))
    assertEquals(3, SuggestionEngine.daySlot(nowAt(1, 23), utf8))
  }

  @Test
  fun daySlotUsesTheSuppliedTimeZone() {
    val instant = LocalDateTime.of(2026, 3, 1, 23, 0).toInstant(ZoneOffset.UTC)
    assertEquals(3, SuggestionEngine.daySlot(instant.toEpochMilli(), utcZone()))
    assertEquals(1, SuggestionEngine.daySlot(instant.toEpochMilli(), ZoneId.of("Asia/Shanghai")))
  }

  private fun utcZone(): ZoneId = ZoneOffset.UTC
}
