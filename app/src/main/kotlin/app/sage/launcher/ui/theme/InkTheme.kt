package app.sage.launcher.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Sage's launcher surface is ink on top of the user's wallpaper. There are no
 * opaque page backgrounds, no cards and no Material color roles in this theme.
 */
@Immutable
data class InkColors(
  val ink: Color = Color.White,
  val inkDim: Color = Color.White.copy(alpha = 0.72f),
  val inkMute: Color = Color.White.copy(alpha = 0.46f),
  val inkGhost: Color = Color.White.copy(alpha = 0.18f),
  val hairline: Color = Color.White.copy(alpha = 0.18f),
  val accent: Color = Color(0xFFB9E7D7),
  val warning: Color = Color(0xFFFFB4A9),
  val glass: Color = Color(0xF20A1211),
  val glassSoft: Color = Color(0xB308100F),
  val glassCard: Color = Color(0x660A100F),
)

@Immutable
data class InkType(
  val clock: TextStyle,
  val clockCompact: TextStyle,
  val display: TextStyle,
  val title: TextStyle,
  val item: TextStyle,
  val label: TextStyle,
  val body: TextStyle,
  val bodySmall: TextStyle,
  val caption: TextStyle,
  val micro: TextStyle,
  val button: TextStyle,
)

val InkShadow = Shadow(
  color = Color.Black.copy(alpha = 0.62f),
  offset = Offset(0f, 1.5f),
  blurRadius = 9f,
)

private val Sans = FontFamily.SansSerif

private val LauncherType = InkType(
  clock = TextStyle(
    fontFamily = Sans,
    fontWeight = FontWeight.Thin,
    fontSize = 88.sp,
    lineHeight = 92.sp,
    letterSpacing = (-3.0).sp,
    color = Color.White,
    shadow = InkShadow,
  ),
  clockCompact = TextStyle(
    fontFamily = Sans,
    fontWeight = FontWeight.Thin,
    fontSize = 54.sp,
    lineHeight = 58.sp,
    letterSpacing = (-1.8).sp,
    color = Color.White,
    shadow = InkShadow,
  ),
  display = TextStyle(
    fontFamily = Sans,
    fontWeight = FontWeight.Light,
    fontSize = 34.sp,
    lineHeight = 40.sp,
    letterSpacing = (-0.4).sp,
    color = Color.White,
  ),
  title = TextStyle(
    fontFamily = Sans,
    fontWeight = FontWeight.Light,
    fontSize = 26.sp,
    lineHeight = 32.sp,
    letterSpacing = (-0.2).sp,
    color = Color.White,
  ),
  item = TextStyle(
    fontFamily = Sans,
    fontWeight = FontWeight.Medium,
    fontSize = 14.sp,
    lineHeight = 19.sp,
    color = Color.White,
    shadow = InkShadow,
  ),
  label = TextStyle(
    fontFamily = Sans,
    fontWeight = FontWeight.Medium,
    fontSize = 12.sp,
    lineHeight = 16.sp,
    color = Color.White,
    shadow = InkShadow,
  ),
  body = TextStyle(
    fontFamily = Sans,
    fontWeight = FontWeight.Normal,
    fontSize = 14.sp,
    lineHeight = 21.sp,
    color = Color.White,
  ),
  bodySmall = TextStyle(
    fontFamily = Sans,
    fontWeight = FontWeight.Normal,
    fontSize = 12.sp,
    lineHeight = 18.sp,
    color = Color.White.copy(alpha = 0.72f),
  ),
  caption = TextStyle(
    fontFamily = Sans,
    fontWeight = FontWeight.Medium,
    fontSize = 11.sp,
    lineHeight = 15.sp,
    letterSpacing = 1.8.sp,
    color = Color.White.copy(alpha = 0.72f),
    shadow = InkShadow,
  ),
  micro = TextStyle(
    fontFamily = Sans,
    fontWeight = FontWeight.Medium,
    fontSize = 10.sp,
    lineHeight = 13.sp,
    letterSpacing = 1.4.sp,
    color = Color.White.copy(alpha = 0.62f),
    shadow = InkShadow,
  ),
  button = TextStyle(
    fontFamily = Sans,
    fontWeight = FontWeight.SemiBold,
    fontSize = 14.sp,
    lineHeight = 19.sp,
    letterSpacing = 0.2.sp,
    color = Color.White,
  ),
)

private val LocalInkColors = staticCompositionLocalOf { InkColors() }
private val LocalInkType = staticCompositionLocalOf { LauncherType }

object Ink {
  val colors: InkColors
    @Composable @ReadOnlyComposable get() = LocalInkColors.current

  val type: InkType
    @Composable @ReadOnlyComposable get() = LocalInkType.current
}

@Composable
fun LauncherTheme(content: @Composable () -> Unit) {
  CompositionLocalProvider(
    LocalInkColors provides InkColors(),
    LocalInkType provides LauncherType,
    content = content,
  )
}
