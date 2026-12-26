package app.sage.launcher.data

import java.time.Instant
import java.time.ZoneId
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max

/**
 * Deterministic, fully local ranking over apps, contacts and web shortcuts.
 * No signals besides the user's own launch history and explicit pins.
 *
 * Slots: 0 = 00:00-05:59, 1 = 06:00-11:59, 2 = 12:00-17:59, 3 = 18:00-23:59.
 */
object SuggestionEngine {

  const val DEFAULT_LIMIT = 6

  fun daySlot(nowMillis: Long, zone: ZoneId = ZoneId.systemDefault()): Int {
    val hour = Instant.ofEpochMilli(nowMillis).atZone(zone).hour
    return when (hour) {
      in 0..5 -> 0
      in 6..11 -> 1
      in 12..17 -> 2
      else -> 3
    }
  }

  fun rank(
    items: List<NowItem>,
    usage: Map<String, UsageRecord>,
    favorites: Set<String>,
    nowMillis: Long,
    zone: ZoneId = ZoneId.systemDefault(),
    smartEnabled: Boolean = true,
    limit: Int = DEFAULT_LIMIT,
  ): List<Suggestion> {
    if (limit <= 0) return emptyList()
    val slot = daySlot(nowMillis, zone)
    val scored = items.distinctBy { it.key }.mapNotNull { item ->
      val record = usage[item.key]
      val pinned = item.key in favorites
      val count = record?.count ?: 0
      if (!pinned && count <= 0) return@mapNotNull null
      // Turning learning off must not hide an explicit pin.
      if (!smartEnabled && !pinned) return@mapNotNull null

      val slotCount = record?.slotCounts?.getOrNull(slot) ?: 0
      val lastUsed = record?.lastUsed ?: 0L
      val ageDays = if (lastUsed > 0L) {
        max(0.0, (nowMillis - lastUsed).toDouble()) / DAY_MS
      } else {
        Double.POSITIVE_INFINITY
      }
      val recency = if (ageDays.isFinite()) exp(-ageDays / 7.0) else 0.0
      val frequency = ln(1.0 + count) * 0.55
      val timeOfDay = ln(1.0 + slotCount) * 0.85
      val pinBoost = if (pinned) 4.0 else 0.0
      val score = pinBoost + recency * 1.25 + frequency + timeOfDay

      val reason = when {
        pinned -> SuggestionReason.PINNED
        slotCount >= 2 && slotCount * 2 >= count -> SuggestionReason.USUAL_TIME
        ageDays <= 2.0 -> SuggestionReason.RECENT
        else -> SuggestionReason.FREQUENT
      }
      Suggestion(item = item, reason = reason, score = score)
    }

    return scored
      .sortedWith(
        compareByDescending<Suggestion> { it.reason == SuggestionReason.PINNED }
          .thenByDescending { it.score }
          .thenBy { it.item.label.lowercase() }
          .thenBy { it.item.key },
      )
      .take(limit)
  }

  private const val DAY_MS = 86_400_000.0
}
