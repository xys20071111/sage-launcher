package app.sage.launcher.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sage.launcher.R
import app.sage.launcher.ui.theme.Hairline
import app.sage.launcher.ui.theme.Ink
import app.sage.launcher.ui.theme.InkPillButton
import app.sage.launcher.ui.theme.InkShadow
import app.sage.launcher.ui.theme.SageMark
import app.sage.launcher.ui.theme.SageText
import app.sage.launcher.ui.theme.WallpaperWash

@Composable
fun OnboardingScreen(onStart: () -> Unit) {
  val colors = Ink.colors
  Box(modifier = Modifier.fillMaxSize()) {
    WallpaperWash(modifier = Modifier.fillMaxSize(), extra = 0.10f)
    Column(
      modifier = Modifier
        .fillMaxSize()
        .statusBarsPadding()
        .navigationBarsPadding()
        .padding(horizontal = 28.dp, vertical = 20.dp),
    ) {
      Column(
        modifier = Modifier
          .weight(1f)
          .verticalScroll(rememberScrollState()),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          SageMark(
            modifier = Modifier.size(26.dp),
            tint = colors.accent,
          )
          Spacer(Modifier.width(10.dp))
          SageText(
            text = stringResource(R.string.app_name).uppercase(),
            style = Ink.type.caption.copy(letterSpacing = 3.sp, shadow = null),
            color = colors.accent,
          )
        }
        Spacer(Modifier.height(34.dp))
        SageText(
          text = stringResource(R.string.onboarding_title),
          style = Ink.type.display.copy(shadow = InkShadow),
          maxLines = 3,
        )
        Spacer(Modifier.height(12.dp))
        SageText(
          text = stringResource(R.string.onboarding_subtitle),
          style = Ink.type.body,
          color = colors.inkDim,
        )
        Spacer(Modifier.height(28.dp))

        InstructionLine(
          number = "01",
          title = stringResource(R.string.onboarding_scribble_title),
          body = stringResource(R.string.onboarding_scribble_body),
          showScribble = true,
        )
        InstructionLine(
          number = "02",
          title = stringResource(R.string.onboarding_swipe_title),
          body = stringResource(R.string.onboarding_swipe_body),
        )
        InstructionLine(
          number = "03",
          title = stringResource(R.string.onboarding_private_title),
          body = stringResource(R.string.onboarding_private_body),
          showTail = false,
        )
      }

      Spacer(Modifier.height(16.dp))
      SageText(
        text = stringResource(R.string.onboarding_footer),
        style = Ink.type.bodySmall,
        color = colors.inkMute,
      )
      Spacer(Modifier.height(12.dp))
      InkPillButton(
        text = stringResource(R.string.onboarding_start),
        onClick = onStart,
        modifier = Modifier.fillMaxWidth(),
      )
    }
  }
}

@Composable
private fun InstructionLine(
  number: String,
  title: String,
  body: String,
  showScribble: Boolean = false,
  showTail: Boolean = true,
) {
  val colors = Ink.colors
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(top = 8.dp, bottom = 4.dp),
    verticalAlignment = Alignment.Top,
  ) {
    SageText(
      text = number,
      style = Ink.type.caption.copy(letterSpacing = 1.2.sp, shadow = null),
      color = colors.accent,
      modifier = Modifier.width(36.dp),
    )
    Column(modifier = Modifier.weight(1f)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        SageText(text = title, style = Ink.type.item)
        if (showScribble) {
          Spacer(Modifier.width(12.dp))
          ScribbleGlyph()
        }
      }
      Spacer(Modifier.height(4.dp))
      SageText(text = body, style = Ink.type.bodySmall, color = colors.inkDim)
    }
  }
  if (showTail) {
    Hairline(Modifier.padding(start = 36.dp, top = 10.dp, bottom = 10.dp))
  }
}

/** A tiny hand-drawn S, used as the scribble hint on onboarding. */
@Composable
private fun ScribbleGlyph() {
  Canvas(modifier = Modifier.size(width = 42.dp, height = 28.dp)) {
    val path = Path().apply {
      moveTo(size.width * 0.23f, size.height * 0.76f)
      cubicTo(
        size.width * 0.05f, size.height * 0.58f,
        size.width * 0.22f, size.height * 0.25f,
        size.width * 0.52f, size.height * 0.28f,
      )
      cubicTo(
        size.width * 0.86f, size.height * 0.31f,
        size.width * 0.82f, size.height * 0.66f,
        size.width * 0.52f, size.height * 0.66f,
      )
      cubicTo(
        size.width * 0.28f, size.height * 0.66f,
        size.width * 0.13f, size.height * 0.84f,
        size.width * 0.32f, size.height * 0.88f,
      )
      cubicTo(
        size.width * 0.52f, size.height * 0.92f,
        size.width * 0.74f, size.height * 0.84f,
        size.width * 0.84f, size.height * 0.66f,
      )
    }
    drawPath(
      path = path,
      color = Color.White.copy(alpha = 0.82f),
      style = Stroke(
        width = 2.2.dp.toPx(),
        cap = StrokeCap.Round,
        join = StrokeJoin.Round,
      ),
    )
  }
}
