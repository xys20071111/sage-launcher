package app.sage.launcher.data

import android.icu.text.Transliterator
import java.text.Normalizer
import java.util.Locale

/**
 * Locale-aware Latin search keys. Chinese labels are transliterated with the
 * platform ICU service so scribbled or typed initials work without network.
 */
object SearchText {
  private val DIACRITIC_MARKS = Regex("\\p{M}+")
  private val WHITESPACE = Regex("\\s+")

  fun latin(label: String): String {
    val normalized = stripDiacritics(label)
    if (normalized.firstOrNull()?.isLetter() == true &&
      normalized.first().uppercaseChar() in 'A'..'Z'
    ) {
      return normalized
    }
    val transliterated = runCatching {
      val toLatin = Transliterator.getInstance("Any-Latin")
      val toAscii = Transliterator.getInstance("Latin-ASCII")
      toAscii.transliterate(toLatin.transliterate(label))
    }.getOrNull()
    return transliterated
      ?.let(::stripDiacritics)
      ?.takeIf { text -> text.any { it.isLetter() } }
      ?: normalized
  }

  fun initialsFor(label: String): String = initialsOf(latin(label))

  fun initialsOf(searchKey: String): String {
    val words = searchKey.split(WHITESPACE).filter { it.isNotBlank() }
    if (words.size > 1) {
      return words.mapNotNull { word ->
        word.firstOrNull { it.isLetterOrDigit() }?.lowercaseChar()
      }.joinToString("")
    }
    return searchKey.firstOrNull { it.isLetterOrDigit() }?.lowercase()?.toString().orEmpty()
  }

  private fun stripDiacritics(value: String): String =
    Normalizer.normalize(value, Normalizer.Form.NFD)
      .replace(DIACRITIC_MARKS, "")
      .trim()
      .lowercase(Locale.ROOT)
}
