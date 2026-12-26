package app.sage.launcher.data

/** User-selectable fixed column × row schemes for the Now surface. */
enum class NowLayout(
  val columns: Int,
  val rows: Int,
  val storageValue: String,
) {
  THREE_BY_THREE(3, 3, "3x3"),
  THREE_BY_FOUR(3, 4, "3x4"),
  FOUR_BY_FOUR(4, 4, "4x4"),
  FOUR_BY_FIVE(4, 5, "4x5"),
  FIVE_BY_FIVE(5, 5, "5x5"),
  ;

  val capacity: Int get() = columns * rows

  companion object {
    fun fromStorage(value: String?): NowLayout =
      entries.firstOrNull { it.storageValue == value } ?: FOUR_BY_FIVE
  }
}
