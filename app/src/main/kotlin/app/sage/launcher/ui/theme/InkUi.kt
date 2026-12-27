package app.sage.launcher.ui.theme

import android.view.View
import android.widget.ImageView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import app.sage.launcher.R
import app.sage.launcher.data.LauncherApp
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.util.Locale
import kotlin.math.abs

enum class EdgeSide { Start, End }

/**
 * A translucent dark ink wash. The wall-paper remains visible through it; this
 * is deliberately not an opaque launcher background.
 */
@Composable
fun WallpaperWash(
  modifier: Modifier = Modifier,
  extra: Float = 0f,
) {
  Box(
    modifier = modifier
      .fillMaxSize()
      .background(
        Brush.verticalGradient(
          0f to Color.Black.copy(alpha = (0.34f + extra).coerceIn(0f, 0.9f)),
          0.22f to Color.Black.copy(alpha = (0.10f + extra).coerceIn(0f, 0.9f)),
          0.68f to Color.Black.copy(alpha = (0.12f + extra).coerceIn(0f, 0.9f)),
          1f to Color.Black.copy(alpha = (0.46f + extra).coerceIn(0f, 0.9f)),
        ),
      ),
  )
}

/** The project's original four-point mark, tinted for the current surface. */
@Composable
fun SageMark(
  modifier: Modifier = Modifier,
  tint: Color = Ink.colors.ink,
) {
  Image(
    painter = painterResource(R.drawable.ic_sage_mark),
    contentDescription = null,
    colorFilter = ColorFilter.tint(tint),
    modifier = modifier,
  )
}

/** Raw app icon, no tile or container: the wall-paper can show between icons. */
@Composable
fun AppIcon(
  app: LauncherApp,
  modifier: Modifier = Modifier,
  size: Dp = 56.dp,
) {
  Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
    val icon = app.icon
    if (icon != null) {
      AndroidView(
        factory = { context ->
          ImageView(context).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            setBackgroundColor(0x00000000)
          }
        },
        update = { view -> view.setImageDrawable(icon) },
        modifier = Modifier.fillMaxSize(),
      )
    } else {
      Canvas(modifier = Modifier.fillMaxSize()) {
        drawCircle(color = Color.White.copy(alpha = 0.14f))
      }
      InkLabel(
        text = app.initial.toString(),
        style = Ink.type.title.copy(color = Ink.colors.ink),
        color = Ink.colors.ink,
        modifier = Modifier.align(Alignment.Center),
      )
    }
  }
}

/** A minimal, label-only text action without a Material ripple. */
@Composable
fun InkTextAction(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  color: Color = Ink.colors.ink,
  style: TextStyle = Ink.type.button,
  enabled: Boolean = true,
) {
  val interaction = remember { MutableInteractionSource() }
  InkLabel(
    text = text,
    style = style,
    color = if (enabled) color else Ink.colors.inkMute,
    modifier = modifier
      .clip(RoundedCornerShape(10.dp))
      .clickable(
        interactionSource = interaction,
        indication = null,
        enabled = enabled,
        role = Role.Button,
        onClick = onClick,
      )
      .padding(horizontal = 10.dp, vertical = 9.dp),
  )
}

/** Thin outlined action used sparingly for primary onboarding/settings steps. */
@Composable
fun InkPillButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val interaction = remember { MutableInteractionSource() }
  Box(
    modifier = modifier
      .clip(CircleShape)
      .border(1.dp, Ink.colors.ink.copy(alpha = 0.4f), CircleShape)
      .background(Color.White.copy(alpha = 0.07f), CircleShape)
      .clickable(
        interactionSource = interaction,
        indication = null,
        role = Role.Button,
        onClick = onClick,
      )
      .padding(horizontal = 26.dp, vertical = 14.dp),
    contentAlignment = Alignment.Center,
  ) {
    InkLabel(text = text, style = Ink.type.button, color = Ink.colors.ink)
  }
}

/** A touch target with a short six-dot grip for the edge gesture. */
@Composable
fun EdgeHandle(
  side: EdgeSide,
  label: String,
  onOpen: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = Ink.colors
  val description = stringResource(
    if (side == EdgeSide.Start) R.string.edge_open_start else R.string.edge_open_end,
    label,
  )
  val interaction = remember { MutableInteractionSource() }
  var accumulated = 0f
  val threshold = 34.dp
  Box(
    modifier = modifier
      .height(148.dp)
      .width(40.dp)
      .pointerInput(side, onOpen) {
        val thresholdPx = threshold.toPx()
        detectHorizontalDragGestures(
          onDragStart = { accumulated = 0f },
          onDragCancel = { accumulated = 0f },
          onDragEnd = {
            if (abs(accumulated) >= thresholdPx) onOpen()
            accumulated = 0f
          },
          onHorizontalDrag = { change, dragAmount ->
            change.consume()
            val inward = if (side == EdgeSide.Start) dragAmount else -dragAmount
            accumulated = if (inward > 0f) accumulated + inward else 0f
          },
        )
      },
    contentAlignment = Alignment.Center,
  ) {
    Column(
      modifier = Modifier
        .clip(CircleShape)
        .clickable(
          interactionSource = interaction,
          indication = null,
          role = Role.Button,
          onClick = onOpen,
        )
        .semantics { contentDescription = description }
        .padding(vertical = 22.dp, horizontal = 10.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        repeat(3) {
          Box(
            modifier = Modifier
              .size(3.dp)
              .clip(CircleShape)
              .background(colors.ink.copy(alpha = 0.46f)),
          )
        }
      }
      InkLabel(
        text = label.uppercase(Locale.getDefault()),
        style = Ink.type.micro.copy(letterSpacing = 1.1.sp, shadow = InkShadow),
        color = colors.ink.copy(alpha = 0.66f),
        modifier = Modifier.graphicsLayer {
          rotationZ = if (side == EdgeSide.End) 90f else -90f
        },
      )
    }
  }
}

@Composable
fun InkToggleRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = Ink.colors
  Row(
    modifier = modifier
      .fillMaxWidth()
      .toggleable(
        value = checked,
        role = Role.Switch,
        onValueChange = onCheckedChange,
      )
      .padding(vertical = 13.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      InkLabel(text = title, style = Ink.type.item, color = colors.ink)
      if (subtitle.isNotEmpty()) {
        Spacer(Modifier.height(2.dp))
        InkLabel(text = subtitle, style = Ink.type.bodySmall, color = colors.inkDim)
      }
    }
    Spacer(Modifier.width(14.dp))
    Canvas(modifier = Modifier.size(width = 46.dp, height = 28.dp)) {
      val corner = CornerRadius(size.height / 2f, size.height / 2f)
      drawRoundRect(
        color = if (checked) colors.accent else colors.ink.copy(alpha = 0.20f),
        size = size,
        cornerRadius = corner,
      )
      val radius = size.height / 2f - 4.dp.toPx()
      val centerX = if (checked) size.width - size.height / 2f else size.height / 2f
      drawCircle(
        color = if (checked) Color(0xFF12221D) else colors.ink.copy(alpha = 0.9f),
        radius = radius,
        center = Offset(centerX, size.height / 2f),
      )
    }
  }
}

@Composable
fun Hairline(
  modifier: Modifier = Modifier,
  color: Color = Ink.colors.hairline,
) {
  Box(
    modifier = modifier
      .fillMaxWidth()
      .height(1.dp)
      .background(color),
  )
}

@Composable
fun SlidersIcon(
  modifier: Modifier = Modifier,
  tint: Color = Ink.colors.ink,
) {
  Canvas(modifier = modifier) {
    val stroke = 1.6.dp.toPx()
    val xs = floatArrayOf(0.24f, 0.42f, 0.66f, 0.78f)
    val ys = floatArrayOf(0.26f * size.height, 0.50f * size.height, 0.74f * size.height)
    drawLine(tint, Offset(size.width * 0.10f, ys[0]), Offset(size.width * 0.90f, ys[0]), stroke, StrokeCap.Round)
    drawLine(tint, Offset(size.width * 0.10f, ys[1]), Offset(size.width * 0.90f, ys[1]), stroke, StrokeCap.Round)
    drawLine(tint, Offset(size.width * 0.10f, ys[2]), Offset(size.width * 0.90f, ys[2]), stroke, StrokeCap.Round)
    val knobRadius = 2.2.dp.toPx()
    drawCircle(tint, knobRadius, Offset(size.width * xs[1], ys[0]))
    drawCircle(tint, knobRadius, Offset(size.width * xs[2], ys[1]))
    drawCircle(tint, knobRadius, Offset(size.width * xs[0], ys[2]))
  }
}

@Composable
fun SearchIcon(
  modifier: Modifier = Modifier,
  tint: Color = Ink.colors.ink,
) {
  Canvas(modifier = modifier) {
    val stroke = 1.7.dp.toPx()
    val radius = size.minDimension * 0.29f
    val center = Offset(size.width * 0.43f, size.height * 0.43f)
    drawCircle(tint, radius, center, style = Stroke(stroke))
    drawLine(
      tint,
      Offset(center.x + radius * 0.70f, center.y + radius * 0.70f),
      Offset(size.width * 0.88f, size.height * 0.88f),
      stroke,
      StrokeCap.Round,
    )
  }
}

@Composable
fun CloseIcon(
  modifier: Modifier = Modifier,
  tint: Color = Ink.colors.ink,
) {
  Canvas(modifier = modifier) {
    val stroke = 1.7.dp.toPx()
    val inset = size.minDimension * 0.26f
    drawLine(tint, Offset(inset, inset), Offset(size.width - inset, size.height - inset), stroke, StrokeCap.Round)
    drawLine(tint, Offset(size.width - inset, inset), Offset(inset, size.height - inset), stroke, StrokeCap.Round)
  }
}

@Composable
fun ChevronLeftIcon(
  modifier: Modifier = Modifier,
  tint: Color = Ink.colors.ink,
) {
  Canvas(modifier = modifier) {
    val stroke = 1.7.dp.toPx()
    drawLine(
      tint,
      Offset(size.width * 0.62f, size.height * 0.22f),
      Offset(size.width * 0.34f, size.height * 0.5f),
      stroke,
      StrokeCap.Round,
    )
    drawLine(
      tint,
      Offset(size.width * 0.34f, size.height * 0.5f),
      Offset(size.width * 0.62f, size.height * 0.78f),
      stroke,
      StrokeCap.Round,
    )
  }
}

/** A small glass panel used only for contextual actions and settings. */
@Composable
fun InkPanel(
  modifier: Modifier = Modifier,
  shape: RoundedCornerShape = RoundedCornerShape(26.dp),
  content: @Composable BoxScope.() -> Unit,
) {
  Box(
    modifier = modifier
      .clip(shape)
      .background(Ink.colors.glass)
      .border(1.dp, Ink.colors.hairline, shape),
    content = content,
  )
}

@Composable
fun InkDialog(
  title: String,
  body: String,
  confirmLabel: String,
  dismissLabel: String,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
) {
  val colors = Ink.colors
  val outsideInteraction = remember { MutableInteractionSource() }
  val insideInteraction = remember { MutableInteractionSource() }
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color.Black.copy(alpha = 0.58f))
      .clickable(
        interactionSource = outsideInteraction,
        indication = null,
        onClick = onDismiss,
      ),
    contentAlignment = Alignment.Center,
  ) {
    InkPanel(
      modifier = Modifier
        .fillMaxWidth(0.86f)
        .clickable(interactionSource = insideInteraction, indication = null, onClick = {}),
      shape = RoundedCornerShape(26.dp),
    ) {
      Column(modifier = Modifier.padding(24.dp)) {
        InkLabel(text = title, style = Ink.type.title, color = colors.ink)
        Spacer(Modifier.height(10.dp))
        InkLabel(text = body, style = Ink.type.body, color = colors.inkDim)
        Spacer(Modifier.height(18.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.End,
        ) {
          InkTextAction(text = dismissLabel, onClick = onDismiss, color = colors.inkDim)
          Spacer(Modifier.width(8.dp))
          InkTextAction(text = confirmLabel, onClick = onConfirm, color = colors.accent)
        }
      }
    }
  }
}

@Composable
private fun InkLabel(
  text: String,
  style: TextStyle,
  color: Color,
  modifier: Modifier = Modifier,
) {
  androidx.compose.foundation.text.BasicText(
    text = text,
    modifier = modifier,
    style = style.copy(color = color),
  )
}

/** Consistent text on wallpaper and glass: ink colour, optional ellipsis, no Material layer. */
@Composable
fun SageText(
  text: String,
  style: TextStyle = Ink.type.body,
  color: Color = Ink.colors.ink,
  modifier: Modifier = Modifier,
  maxLines: Int = Int.MAX_VALUE,
  textAlign: TextAlign? = null,
) {
  BasicText(
    text = text,
    modifier = modifier,
    style = style.copy(
      color = color,
      textAlign = textAlign ?: style.textAlign,
    ),
    overflow = TextOverflow.Ellipsis,
    softWrap = true,
    maxLines = maxLines,
  )
}

/** A circular contact mark with the person's initial, no downloaded avatar. */
@Composable
fun ContactAvatar(
  label: String,
  size: Dp,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier = modifier
      .size(size)
      .clip(CircleShape)
      .background(Color.White.copy(alpha = 0.16f))
      .border(1.dp, Color.White.copy(alpha = 0.30f), CircleShape),
    contentAlignment = Alignment.Center,
  ) {
    SageText(
      text = label.trim().take(1).uppercase(),
      style = Ink.type.title.copy(fontSize = (size.value * 0.40f).sp, shadow = null),
      color = Ink.colors.ink,
      maxLines = 1,
    )
  }
}

/** A drawn globe for user-curated web shortcuts. */
@Composable
fun WebShortcutIcon(
  size: Dp,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier = modifier
      .size(size)
      .clip(RoundedCornerShape(size * 0.30f))
      .background(Color.White.copy(alpha = 0.12f))
      .border(1.dp, Color.White.copy(alpha = 0.26f), RoundedCornerShape(size * 0.30f)),
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.size(size * 0.56f)) {
      val canvasSize = this.size
      val tint = Color.White.copy(alpha = 0.82f)
      val stroke = 1.3.dp.toPx()
      val radius = minOf(canvasSize.width, canvasSize.height) / 2f
      drawCircle(tint, radius, style = Stroke(width = stroke))
      drawLine(
        tint,
        Offset(0f, canvasSize.height / 2f),
        Offset(canvasSize.width, canvasSize.height / 2f),
        stroke,
      )
      drawOval(
        color = tint,
        topLeft = Offset(canvasSize.width * 0.28f, 0f),
        size = Size(canvasSize.width * 0.44f, canvasSize.height),
        style = Stroke(width = stroke),
      )
      drawLine(
        tint,
        Offset(canvasSize.width / 2f, 0f),
        Offset(canvasSize.width / 2f, canvasSize.height),
        stroke,
      )
    }
  }
}

/** A raw provider/app icon for places (like the widget picker) that are not launcher apps. */
@Composable
fun DrawableIcon(
  drawable: android.graphics.drawable.Drawable?,
  size: Dp,
  modifier: Modifier = Modifier,
) {
  if (drawable == null) {
    Box(
      modifier = modifier
        .size(size)
        .clip(RoundedCornerShape(size * 0.26f))
        .background(Color.White.copy(alpha = 0.14f)),
    )
  } else {
    AndroidView(
      factory = { context ->
        ImageView(context).apply {
          setImageDrawable(drawable)
          scaleType = ImageView.ScaleType.FIT_CENTER
        }
      },
      modifier = modifier.size(size),
    )
  }
}


/** Painter-backed icon cache for dense, scrolling grids. */
@Composable
fun CachedAppIcon(
  app: LauncherApp,
  size: Dp,
  modifier: Modifier = Modifier,
) {
  val profileBadge = when {
    app.isCloneProfile -> stringResource(R.string.apps_clone_profile_short)
    app.isWorkProfile -> stringResource(R.string.apps_work_profile_short)
    else -> null
  }
  val profileDescription = when {
    app.isCloneProfile -> stringResource(R.string.apps_clone_profile)
    app.isWorkProfile -> stringResource(R.string.apps_work_profile)
    else -> null
  }
  val drawable = app.icon
  val bitmap = remember(app.iconBitmap, drawable) {
    app.iconBitmap ?: drawable?.toBitmap(160, 160)
  }
  val imageBitmap = remember(bitmap) { bitmap?.asImageBitmap() }
  key(app.key) {
    Box(modifier = modifier.size(size)) {
      if (imageBitmap != null) {
        Image(
          bitmap = imageBitmap,
          contentDescription = null,
          modifier = Modifier.matchParentSize(),
          contentScale = androidx.compose.ui.layout.ContentScale.Fit,
        )
      } else {
        Box(
          modifier = Modifier
            .matchParentSize()
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.14f)),
          contentAlignment = Alignment.Center,
        ) {
          SageText(
            text = app.initial.toString(),
            style = Ink.type.title.copy(color = Ink.colors.ink),
            color = Ink.colors.ink,
            maxLines = 1,
          )
        }
      }
      if (profileBadge != null && profileDescription != null) {
        Box(
          modifier = Modifier
            .align(Alignment.BottomEnd)
            .size((size.value * 0.36f).dp.coerceAtLeast(15.dp))
            .clip(CircleShape)
            .background(Ink.colors.accent)
            .border(1.dp, Color.Black.copy(alpha = 0.48f), CircleShape)
            .semantics { contentDescription = profileDescription },
          contentAlignment = Alignment.Center,
        ) {
          SageText(
            text = profileBadge,
            style = Ink.type.micro.copy(fontSize = 9.sp, lineHeight = 10.sp, shadow = null),
            color = Color.White,
            maxLines = 1,
          )
        }
      }
    }
  }
}
