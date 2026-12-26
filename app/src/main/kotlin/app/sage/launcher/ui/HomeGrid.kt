package app.sage.launcher.ui

import app.sage.launcher.data.NowLayout

/** Fixed Now columns/rows with icon metrics that fit the available surface. */
data class HomeGridMetrics(
  val columns: Int,
  val rows: Int,
  val iconSizeDp: Float,
  val rowSpacingDp: Float,
  val tileVerticalPaddingDp: Float,
) {
  val capacity: Int get() = columns * rows
}

fun calculateHomeGridMetrics(
  widthDp: Float,
  heightDp: Float,
  compact: Boolean,
  layout: NowLayout,
): HomeGridMetrics {
  val columns = layout.columns
  val rows = layout.rows
  val rowSpacing = if (compact) 3f else 5f
  val tilePad = if (compact) 1f else 4f
  val horizontalSpacing = if (compact) 4f else 6f
  if (widthDp <= 0f || heightDp <= 0f) {
    return HomeGridMetrics(columns, rows, 18f, rowSpacing, tilePad)
  }
  val preferredIcon = when {
    compact -> 40f
    widthDp >= 600f -> 48f
    widthDp >= 500f -> 46f
    else -> 44f
  }
  val columnWidth = (widthDp - horizontalSpacing * (columns - 1)) / columns
  val labelLine = if (compact) 14f else 16f
  val innerSpacer = if (compact) 1f else 4f
  val nonIconRowHeight = tilePad * 2f + innerSpacer + labelLine
  val iconByWidth = columnWidth - 4f
  val iconByHeight = (heightDp - rowSpacing * (rows - 1)) / rows - nonIconRowHeight
  val icon = minOf(preferredIcon, iconByWidth, iconByHeight).coerceAtLeast(8f)
  return HomeGridMetrics(
    columns = columns,
    rows = rows,
    iconSizeDp = icon,
    rowSpacingDp = rowSpacing,
    tileVerticalPaddingDp = tilePad,
  )
}
