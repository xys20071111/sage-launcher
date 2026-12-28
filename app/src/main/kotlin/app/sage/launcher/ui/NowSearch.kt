package app.sage.launcher.ui

import app.sage.launcher.data.NowItem
import java.util.Locale

/** Matches a handwritten query as a prefix of an app, contact, or shortcut name. */
fun matchesHandwrittenQuery(item: NowItem, query: String): Boolean {
  val normalizedQuery = query.filter(Char::isLetterOrDigit).uppercase(Locale.ROOT)
  if (normalizedQuery.isEmpty()) return false
  val name = item.searchKey.filter(Char::isLetterOrDigit).uppercase(Locale.ROOT)
  val initials = item.initials.filter(Char::isLetterOrDigit).uppercase(Locale.ROOT)
  val first = normalizedQuery.first()
  if (initials.firstOrNull() != first) return false

  // Remaining handwritten characters are unordered constraints. Consume each
  // match from the searchable name so repeated letters require repeated hits.
  val remaining = name.toMutableList()
  for (letter in normalizedQuery.drop(1)) {
    val index = remaining.indexOf(letter)
    if (index < 0) return false
    remaining.removeAt(index)
  }
  return true
}
