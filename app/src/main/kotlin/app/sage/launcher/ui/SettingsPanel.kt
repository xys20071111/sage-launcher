package app.sage.launcher.ui

import android.Manifest
import androidx.activity.compose.BackHandler
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import app.sage.launcher.R
import app.sage.launcher.data.InstalledIconPack
import app.sage.launcher.data.HandwritingModelState
import app.sage.launcher.data.LauncherUiState
import app.sage.launcher.data.NowLayout
import app.sage.launcher.data.SearchEngines
import app.sage.launcher.data.WebSearchEngine
import app.sage.launcher.ui.theme.CloseIcon
import app.sage.launcher.ui.theme.DrawableIcon
import app.sage.launcher.ui.theme.Hairline
import app.sage.launcher.ui.theme.Ink
import app.sage.launcher.ui.theme.InkDialog
import app.sage.launcher.ui.theme.InkPanel
import app.sage.launcher.ui.theme.InkPillButton
import app.sage.launcher.ui.theme.InkTextAction
import app.sage.launcher.ui.theme.InkToggleRow
import app.sage.launcher.ui.theme.SageMark
import app.sage.launcher.ui.theme.SageText
import app.sage.launcher.ui.theme.WebShortcutIcon
import java.net.URI
import java.text.NumberFormat

@Composable
fun SettingsPanel(
  state: LauncherUiState,
  onClose: () -> Unit,
  onSetSmartSuggestions: (Boolean) -> Unit,
  onSetHaptics: (Boolean) -> Unit,
  onSetNowLayout: (NowLayout) -> Unit,
  onSetWidgetOverlap: (Boolean) -> Unit,
  onSetIconPack: (String) -> Unit,
  onSetContactsInSearch: (Boolean) -> Unit,
  onRequestContactsPermission: () -> Unit,
  onSetSearchEngine: (String) -> Unit,
  onAddSearchEngine: (WebSearchEngine) -> Unit,
  onRemoveSearchEngine: (String) -> Unit,
  onAddWebShortcut: (String, String) -> Boolean,
  onRemoveWebShortcut: (String) -> Unit,
  onForgetLearning: () -> Unit,
  onDownloadHandwritingModel: () -> Unit,
) {
  val context = LocalContext.current
  val colors = Ink.colors
  var confirmForget by remember { mutableStateOf(false) }
  var addEngineOpen by remember { mutableStateOf(false) }
  var addSearxngOpen by remember { mutableStateOf(false) }
  var addLinkOpen by remember { mutableStateOf(false) }
  var pendingEngineRemoval by remember { mutableStateOf<WebSearchEngine?>(null) }
  val outside = remember { MutableInteractionSource() }
  val inside = remember { MutableInteractionSource() }

  val totalLaunches = remember(state.usage) { state.usage.values.sumOf { it.count } }
  val topUsage = remember(state.usage, state.apps, state.contacts, state.webShortcuts) {
    state.usage.entries.sortedByDescending { it.value.count }.take(3).mapNotNull { entry ->
      val label = state.apps.firstOrNull {
        it.installKey == entry.key || (!it.isProfileCopy && it.packageName == entry.key)
      }?.label
        ?: state.contacts.firstOrNull { it.key == entry.key }?.label
        ?: state.webShortcuts.firstOrNull { it.key == entry.key }?.label
      label?.let { it to entry.value.count }
    }
  }
  val maxCount = topUsage.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
  val formatter = remember { NumberFormat.getIntegerInstance() }
  val engines = remember(state.preferences.customSearchEngines) {
    SearchEngines.all(state.preferences.customSearchEngines)
  }
  val activeEngine = remember(engines, state.preferences.searchEngineId) {
    engines.firstOrNull { it.id == state.preferences.searchEngineId } ?: engines.first()
  }
  val hasContactsPermission = ContextCompat.checkSelfPermission(
    context,
    Manifest.permission.READ_CONTACTS,
  ) == PackageManager.PERMISSION_GRANTED
  val dialogOpen = confirmForget || addEngineOpen || addSearxngOpen || addLinkOpen ||
    pendingEngineRemoval != null
  BackHandler(enabled = dialogOpen) {
    when {
      addEngineOpen -> addEngineOpen = false
      addSearxngOpen -> addSearxngOpen = false
      addLinkOpen -> addLinkOpen = false
      pendingEngineRemoval != null -> pendingEngineRemoval = null
      confirmForget -> confirmForget = false
    }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color.Black.copy(alpha = 0.56f))
      .clickable(
        interactionSource = outside,
        indication = null,
        onClick = onClose,
      ),
    contentAlignment = Alignment.CenterEnd,
  ) {
    InkPanel(
      modifier = Modifier
        .fillMaxHeight()
        .widthIn(max = 460.dp)
        .fillMaxWidth(0.94f)
        .clickable(interactionSource = inside, indication = null, onClick = {}),
      shape = RoundedCornerShape(topStart = 30.dp, bottomStart = 30.dp),
    ) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .statusBarsPadding()
          .navigationBarsPadding()
          .verticalScroll(rememberScrollState())
          .padding(start = 22.dp, end = 22.dp, top = 16.dp, bottom = 30.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              SageMark(modifier = Modifier.size(18.dp), tint = colors.accent)
              Spacer(Modifier.width(8.dp))
              SageText(
                text = stringResource(R.string.app_name).uppercase(),
                style = Ink.type.micro.copy(letterSpacing = 2.2.sp, shadow = null),
                color = colors.accent,
              )
            }
            Spacer(Modifier.height(4.dp))
            SageText(
              text = stringResource(R.string.settings_title),
              style = Ink.type.title,
              color = colors.ink,
            )
          }
          val closeInteraction = remember { MutableInteractionSource() }
          val closeDescription = stringResource(R.string.settings_close)
          Box(
            modifier = Modifier
              .size(46.dp)
              .clip(RoundedCornerShape(14.dp))
              .clickable(
                interactionSource = closeInteraction,
                indication = null,
                role = Role.Button,
                onClick = onClose,
              )
              .semantics { contentDescription = closeDescription },
            contentAlignment = Alignment.Center,
          ) {
            CloseIcon(modifier = Modifier.size(19.dp), tint = colors.ink)
          }
        }

        SettingsLabel(stringResource(R.string.settings_section_now))
        SageText(
          text = stringResource(R.string.settings_handwriting_title),
          style = Ink.type.item,
          color = colors.ink,
        )
        Spacer(Modifier.height(3.dp))
        SageText(
          text = stringResource(R.string.settings_handwriting_body),
          style = Ink.type.bodySmall,
          color = colors.inkDim,
        )
        Spacer(Modifier.height(7.dp))
        val handwritingStatus = when (state.handwritingModelState) {
          HandwritingModelState.CHECKING -> R.string.settings_handwriting_checking
          HandwritingModelState.NOT_DOWNLOADED -> R.string.settings_handwriting_not_downloaded
          HandwritingModelState.DOWNLOADING -> R.string.settings_handwriting_downloading
          HandwritingModelState.READY -> R.string.settings_handwriting_ready
          HandwritingModelState.FAILED -> R.string.settings_handwriting_failed
        }
        SageText(
          text = stringResource(handwritingStatus),
          style = Ink.type.bodySmall,
          color = if (state.handwritingModelState == HandwritingModelState.FAILED) colors.accent
          else colors.inkMute,
        )
        state.handwritingModelError?.let { error ->
          Spacer(Modifier.height(3.dp))
          SageText(
            text = error,
            style = Ink.type.micro,
            color = colors.inkMute,
          )
        }
        if (state.handwritingModelState == HandwritingModelState.NOT_DOWNLOADED ||
          state.handwritingModelState == HandwritingModelState.FAILED
        ) {
          Spacer(Modifier.height(3.dp))
          InkTextAction(
            text = stringResource(
              if (state.handwritingModelState == HandwritingModelState.FAILED) {
                R.string.settings_handwriting_retry
              } else {
                R.string.settings_handwriting_download
              },
            ),
            onClick = onDownloadHandwritingModel,
            color = colors.accent,
            style = Ink.type.label,
          )
        }
        Spacer(Modifier.height(12.dp))
        InkToggleRow(
          title = stringResource(R.string.control_smart_title),
          subtitle = stringResource(R.string.control_smart_body),
          checked = state.preferences.smartSuggestions,
          onCheckedChange = onSetSmartSuggestions,
        )
        InkToggleRow(
          title = stringResource(R.string.control_haptics_title),
          subtitle = stringResource(R.string.control_haptics_body),
          checked = state.preferences.haptics,
          onCheckedChange = onSetHaptics,
        )

        Spacer(Modifier.height(14.dp))
        SageText(
          text = stringResource(R.string.settings_now_layout_title),
          style = Ink.type.item,
          color = colors.ink,
        )
        Spacer(Modifier.height(3.dp))
        SageText(
          text = stringResource(R.string.settings_now_layout_body),
          style = Ink.type.bodySmall,
          color = colors.inkDim,
        )
        Spacer(Modifier.height(10.dp))
        NowLayoutSelector(
          selected = state.preferences.nowLayout,
          onSelect = onSetNowLayout,
        )

        Hairline()
        SettingsLabel(stringResource(R.string.settings_widgets_title))
        InkToggleRow(
          title = stringResource(R.string.control_widget_overlap_title),
          subtitle = stringResource(R.string.control_widget_overlap_body),
          checked = state.preferences.allowWidgetOverlap,
          onCheckedChange = onSetWidgetOverlap,
        )

        Hairline()
        SettingsLabel(stringResource(R.string.settings_icons_title))
        SageText(
          text = stringResource(R.string.settings_icon_pack_body),
          style = Ink.type.bodySmall,
          color = colors.inkDim,
        )
        Spacer(Modifier.height(8.dp))
        IconPackRow(
          label = stringResource(R.string.icon_pack_system),
          icon = null,
          selected = state.preferences.iconPackPackage.isEmpty(),
          onClick = { onSetIconPack("") },
        )
        state.iconPacks.forEach { pack ->
          IconPackRow(
            label = pack.label,
            icon = pack.icon,
            selected = state.preferences.iconPackPackage == pack.packageName,
            onClick = { onSetIconPack(pack.packageName) },
          )
        }
        if (state.iconPacks.isEmpty()) {
          Spacer(Modifier.height(2.dp))
          SageText(
            text = stringResource(R.string.icon_pack_empty),
            style = Ink.type.bodySmall,
            color = colors.inkMute,
          )
        }

        Hairline()

        SettingsLabel(stringResource(R.string.settings_learning_title))
        SageText(
          text = stringResource(R.string.settings_learning_body),
          style = Ink.type.bodySmall,
          color = colors.inkDim,
        )
        Spacer(Modifier.height(12.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.Bottom,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            SageText(
              text = stringResource(R.string.control_learning_count),
              style = Ink.type.bodySmall,
              color = colors.inkMute,
            )
            SageText(
              text = formatter.format(totalLaunches),
              style = Ink.type.title.copy(fontWeight = FontWeight.Light),
              color = colors.ink,
            )
          }
          if (totalLaunches > 0) {
            InkTextAction(
              text = stringResource(R.string.control_learning_forget),
              onClick = { confirmForget = true },
              color = colors.accent,
              style = Ink.type.label,
            )
          }
        }
        if (topUsage.isEmpty()) {
          Spacer(Modifier.height(6.dp))
          SageText(
            text = stringResource(R.string.control_learning_empty),
            style = Ink.type.bodySmall,
            color = colors.inkMute,
          )
        } else {
          Spacer(Modifier.height(10.dp))
          SageText(
            text = stringResource(R.string.control_learning_top),
            style = Ink.type.bodySmall,
            color = colors.inkMute,
          )
          Spacer(Modifier.height(6.dp))
          for ((label, count) in topUsage) {
            UsageLine(
              label = label,
              count = count,
              fraction = (count.toFloat() / maxCount.toFloat()).coerceIn(0f, 1f),
            )
          }
        }

        Hairline(modifier = Modifier.padding(top = 12.dp))

        SettingsLabel(stringResource(R.string.settings_search_title))
        SageText(
          text = stringResource(R.string.settings_search_body),
          style = Ink.type.bodySmall,
          color = colors.inkDim,
        )

        Spacer(Modifier.height(16.dp))
        SageText(
          text = stringResource(R.string.settings_search_engine_title),
          style = Ink.type.item,
          color = colors.ink,
        )
        Spacer(Modifier.height(3.dp))
        SageText(
          text = stringResource(R.string.settings_search_engine_body),
          style = Ink.type.bodySmall,
          color = colors.inkDim,
        )
        Spacer(Modifier.height(6.dp))
        for (engine in engines) {
          SearchEngineOption(
            engine = engine,
            active = engine.id == activeEngine.id,
            onSelect = { onSetSearchEngine(engine.id) },
            onRemove = { pendingEngineRemoval = engine },
          )
        }
        Spacer(Modifier.height(6.dp))
        InkTextAction(
          text = stringResource(R.string.search_engine_add_searxng),
          onClick = { addSearxngOpen = true },
          color = colors.accent,
          style = Ink.type.label,
        )
        InkTextAction(
          text = stringResource(R.string.search_engine_add),
          onClick = { addEngineOpen = true },
          color = colors.inkDim,
          style = Ink.type.label,
        )

        Spacer(Modifier.height(14.dp))
        Hairline()
        InkToggleRow(
          title = stringResource(R.string.settings_contacts_title),
          subtitle = stringResource(R.string.settings_contacts_body),
          checked = state.preferences.contactsInSearch,
          onCheckedChange = { desired ->
            if (desired && !hasContactsPermission) {
              onRequestContactsPermission()
            } else {
              onSetContactsInSearch(desired)
            }
          },
        )
        SageText(
          text = stringResource(R.string.settings_contacts_permission),
          style = Ink.type.bodySmall,
          color = colors.inkMute,
        )

        Spacer(Modifier.height(14.dp))
        Hairline()
        Spacer(Modifier.height(16.dp))
        SageText(
          text = stringResource(R.string.web_shortcuts_title),
          style = Ink.type.item,
          color = colors.ink,
        )
        Spacer(Modifier.height(3.dp))
        SageText(
          text = stringResource(R.string.web_shortcuts_body),
          style = Ink.type.bodySmall,
          color = colors.inkDim,
        )
        if (state.webShortcuts.isEmpty()) {
          Spacer(Modifier.height(8.dp))
          SageText(
            text = stringResource(R.string.web_shortcuts_empty),
            style = Ink.type.bodySmall,
            color = colors.inkMute,
          )
        } else {
          Spacer(Modifier.height(4.dp))
          for (shortcut in state.webShortcuts) {
            WebShortcutSettingsRow(
              label = shortcut.label,
              url = shortcut.url,
              onRemove = { onRemoveWebShortcut(shortcut.id) },
            )
          }
        }
        Spacer(Modifier.height(4.dp))
        InkTextAction(
          text = stringResource(R.string.web_shortcuts_add),
          onClick = { addLinkOpen = true },
          color = colors.accent,
          style = Ink.type.label,
        )

        Hairline(modifier = Modifier.padding(top = 18.dp))

        SettingsLabel(stringResource(R.string.settings_look_title))
        SageText(
          text = stringResource(R.string.settings_wallpaper_body),
          style = Ink.type.bodySmall,
          color = colors.inkDim,
        )
        Spacer(Modifier.height(4.dp))
        InkTextAction(
          text = stringResource(R.string.settings_wallpaper),
          onClick = {
            runCatching { context.startActivity(Intent(Intent.ACTION_SET_WALLPAPER)) }
          },
          color = colors.accent,
          style = Ink.type.label,
        )

        Hairline(modifier = Modifier.padding(top = 16.dp))

        SettingsLabel(stringResource(R.string.settings_home_title))
        SageText(
          text = stringResource(
            if (state.isDefaultLauncher) R.string.control_home_is_default
            else R.string.control_home_not_default,
          ),
          style = Ink.type.item,
          color = colors.ink,
        )
        Spacer(Modifier.height(4.dp))
        SageText(
          text = stringResource(R.string.control_home_body),
          style = Ink.type.bodySmall,
          color = colors.inkDim,
        )
        Spacer(Modifier.height(10.dp))
        InkPillButton(
          text = stringResource(R.string.control_home_set),
          onClick = {
            runCatching { context.startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) }
          },
        )

        Hairline(modifier = Modifier.padding(top = 24.dp))

        SettingsLabel(stringResource(R.string.settings_privacy_title))
        SageText(
          text = stringResource(R.string.control_privacy_body),
          style = Ink.type.bodySmall,
          color = colors.inkDim,
        )
        Spacer(Modifier.height(10.dp))
        PrivacyLine(stringResource(R.string.control_privacy_network))
        PrivacyLine(stringResource(R.string.control_privacy_tracker))
        PrivacyLine(stringResource(R.string.control_privacy_local))
        PrivacyLine(stringResource(R.string.control_privacy_permission))

        Hairline(modifier = Modifier.padding(top = 20.dp))

        SettingsLabel(stringResource(R.string.settings_about_title))
        SageText(
          text = stringResource(R.string.control_about_version, state.versionName),
          style = Ink.type.bodySmall,
          color = colors.inkMute,
        )
        Spacer(Modifier.height(3.dp))
        SageText(
          text = stringResource(R.string.control_about_body),
          style = Ink.type.bodySmall,
          color = colors.inkDim,
        )
      }
    }
  }

  if (confirmForget) {
    InkDialog(
      title = stringResource(R.string.control_learning_forget_title),
      body = stringResource(R.string.control_learning_forget_body),
      confirmLabel = stringResource(R.string.dialog_forget),
      dismissLabel = stringResource(R.string.dialog_cancel),
      onConfirm = {
        confirmForget = false
        onForgetLearning()
      },
      onDismiss = { confirmForget = false },
    )
  }

  val engineToRemove = pendingEngineRemoval
  if (engineToRemove != null) {
    InkDialog(
      title = stringResource(R.string.search_engine_remove_confirm_title, engineToRemove.name),
      body = stringResource(R.string.search_engine_remove_confirm_body),
      confirmLabel = stringResource(R.string.search_engine_remove_action),
      dismissLabel = stringResource(R.string.dialog_cancel),
      onConfirm = {
        pendingEngineRemoval = null
        onRemoveSearchEngine(engineToRemove.id)
      },
      onDismiss = { pendingEngineRemoval = null },
    )
  }

  if (addEngineOpen) {
    AddSearchEngineDialog(
      onDismiss = { addEngineOpen = false },
      onAdd = { engine ->
        onAddSearchEngine(engine)
        addEngineOpen = false
      },
    )
  }

  if (addSearxngOpen) {
    AddSearxngDialog(
      onDismiss = { addSearxngOpen = false },
      onAdd = { engine ->
        onAddSearchEngine(engine)
        addSearxngOpen = false
      },
    )
  }

  if (addLinkOpen) {
    AddShortcutDialog(
      onDismiss = { addLinkOpen = false },
      onAdd = { label, url ->
        if (onAddWebShortcut(label, url)) {
          addLinkOpen = false
          true
        } else {
          false
        }
      },
    )
  }
}

@Composable
private fun IconPackRow(
  label: String,
  icon: android.graphics.drawable.Drawable?,
  selected: Boolean,
  onClick: () -> Unit,
) {
  val colors = Ink.colors
  val interaction = remember(label) { MutableInteractionSource() }
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .selectable(
        selected = selected,
        role = Role.RadioButton,
        interactionSource = interaction,
        indication = null,
        onClick = onClick,
      )
      .padding(vertical = 7.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (icon != null) {
      DrawableIcon(drawable = icon, size = 34.dp)
    } else {
      Box(
        modifier = Modifier
          .size(34.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(Color.White.copy(alpha = 0.08f)),
        contentAlignment = Alignment.Center,
      ) {
        SageMark(modifier = Modifier.size(20.dp), tint = colors.accent)
      }
    }
    Spacer(Modifier.width(10.dp))
    SageText(
      text = label,
      style = Ink.type.item,
      color = if (selected) colors.ink else colors.inkDim,
      maxLines = 1,
      modifier = Modifier.weight(1f),
    )
    Spacer(Modifier.width(8.dp))
    Box(
      modifier = Modifier
        .size(18.dp)
        .clip(CircleShape)
        .border(
          width = 1.dp,
          color = if (selected) colors.accent else colors.inkMute.copy(alpha = 0.5f),
          shape = CircleShape,
        ),
      contentAlignment = Alignment.Center,
    ) {
      if (selected) {
        Box(
          modifier = Modifier
            .size(9.dp)
            .clip(CircleShape)
            .background(colors.accent),
        )
      }
    }
  }
}

@Composable
private fun NowLayoutSelector(
  selected: NowLayout,
  onSelect: (NowLayout) -> Unit,
) {
  val colors = Ink.colors
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    NowLayout.entries.forEach { layout ->
      val active = layout == selected
      val interaction = remember(layout) { MutableInteractionSource() }
      val label = "${layout.columns}×${layout.rows}"
      val description = stringResource(R.string.settings_now_layout_choice_desc, label)
      Box(
        modifier = Modifier
          .weight(1f)
          .clip(RoundedCornerShape(12.dp))
          .background(
            if (active) colors.accent.copy(alpha = 0.18f)
            else Color.White.copy(alpha = 0.05f),
          )
          .then(
            if (active) Modifier.border(1.dp, colors.accent.copy(alpha = 0.75f), RoundedCornerShape(12.dp))
            else Modifier,
          )
          .selectable(
            selected = active,
            role = Role.RadioButton,
            interactionSource = interaction,
            indication = null,
            onClick = { onSelect(layout) },
          )
          .semantics { contentDescription = description }
          .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center,
      ) {
        SageText(
          text = label,
          style = Ink.type.label,
          color = if (active) colors.accent else colors.inkDim,
          maxLines = 1,
        )
      }
    }
  }
}

@Composable
private fun SettingsLabel(text: String) {
  SageText(
    text = text,
    style = Ink.type.micro.copy(letterSpacing = 1.8.sp, shadow = null),
    color = Ink.colors.accent,
    modifier = Modifier.padding(top = 24.dp, bottom = 8.dp),
  )
}

@Composable
private fun PrivacyLine(text: String) {
  Row(
    modifier = Modifier.padding(vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
      modifier = Modifier
        .size(width = 12.dp, height = 1.dp)
        .background(Ink.colors.accent.copy(alpha = 0.8f)),
    )
    Spacer(Modifier.width(9.dp))
    SageText(text = text, style = Ink.type.bodySmall, color = Ink.colors.inkDim)
  }
}

@Composable
private fun UsageLine(
  label: String,
  count: Int,
  fraction: Float,
) {
  val colors = Ink.colors
  Column(modifier = Modifier.padding(vertical = 4.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      SageText(
        text = label,
        style = Ink.type.bodySmall,
        color = colors.inkDim,
        maxLines = 1,
        modifier = Modifier.weight(1f),
      )
      SageText(text = count.toString(), style = Ink.type.bodySmall, color = colors.inkMute)
    }
    Spacer(Modifier.height(4.dp))
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(2.dp)
        .background(colors.ink.copy(alpha = 0.12f)),
    ) {
      Box(
        modifier = Modifier
          .fillMaxWidth(fraction)
          .fillMaxHeight()
          .background(colors.accent),
      )
    }
  }
}

@Composable
private fun SearchEngineOption(
  engine: WebSearchEngine,
  active: Boolean,
  onSelect: () -> Unit,
  onRemove: () -> Unit,
) {
  val colors = Ink.colors
  val interaction = remember(engine.id) { MutableInteractionSource() }
  val host = remember(engine.template) {
    runCatching { URI(engine.template.replace("%s", "q").replace("{query}", "q")).host }.getOrNull()
      ?.removePrefix("www.")
      .orEmpty()
  }
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(
      modifier = Modifier
        .weight(1f)
        .clip(RoundedCornerShape(12.dp))
        .selectable(
          selected = active,
          interactionSource = interaction,
          indication = null,
          role = Role.RadioButton,
          onClick = onSelect,
        )
        .padding(vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier = Modifier
          .size(18.dp)
          .border(
            1.dp,
            if (active) colors.accent else colors.ink.copy(alpha = 0.36f),
            CircleShape,
          ),
        contentAlignment = Alignment.Center,
      ) {
        if (active) {
          Box(
            modifier = Modifier
              .size(8.dp)
              .clip(CircleShape)
              .background(colors.accent),
          )
        }
      }
      Spacer(Modifier.width(10.dp))
      Column(modifier = Modifier.weight(1f)) {
        SageText(
          text = engine.name,
          style = Ink.type.item,
          color = if (active) colors.ink else colors.inkDim,
          maxLines = 1,
        )
        if (host.isNotEmpty()) {
          SageText(
            text = host,
            style = Ink.type.bodySmall,
            color = colors.inkMute,
            maxLines = 1,
          )
        }
      }
      if (active) {
        Spacer(Modifier.width(8.dp))
        SageText(
          text = stringResource(R.string.search_engine_active),
          style = Ink.type.caption.copy(letterSpacing = 1.0.sp, shadow = null),
          color = colors.accent,
        )
      }
    }
    if (!engine.builtIn) {
      val removeDescription = stringResource(R.string.search_engine_remove_desc, engine.name)
      val removeInteraction = remember(engine.id) { MutableInteractionSource() }
      Spacer(Modifier.width(6.dp))
      Box(
        modifier = Modifier
          .size(36.dp)
          .clip(CircleShape)
          .clickable(
            interactionSource = removeInteraction,
            indication = null,
            role = Role.Button,
            onClickLabel = removeDescription,
            onClick = onRemove,
          )
          .semantics { contentDescription = removeDescription },
        contentAlignment = Alignment.Center,
      ) {
        CloseIcon(modifier = Modifier.size(14.dp), tint = colors.inkMute)
      }
    }
  }
}

@Composable
private fun WebShortcutSettingsRow(
  label: String,
  url: String,
  onRemove: () -> Unit,
) {
  val colors = Ink.colors
  val description = stringResource(R.string.web_shortcut_remove_desc, label)
  val interaction = remember { MutableInteractionSource() }
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 5.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    WebShortcutIcon(size = 34.dp)
    Spacer(Modifier.width(10.dp))
    Column(modifier = Modifier.weight(1f)) {
      SageText(text = label, style = Ink.type.item, color = colors.ink, maxLines = 1)
      SageText(text = url, style = Ink.type.bodySmall, color = colors.inkMute, maxLines = 1)
    }
    Box(
      modifier = Modifier
        .size(36.dp)
        .clip(CircleShape)
        .clickable(
          interactionSource = interaction,
          indication = null,
          role = Role.Button,
          onClickLabel = description,
          onClick = onRemove,
        )
        .semantics { contentDescription = description },
      contentAlignment = Alignment.Center,
    ) {
      CloseIcon(modifier = Modifier.size(14.dp), tint = colors.inkMute)
    }
  }
}

@Composable
private fun InkFormDialog(
  title: String,
  confirmLabel: String,
  dismissLabel: String,
  confirmEnabled: Boolean,
  error: String?,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
  content: @Composable ColumnScope.() -> Unit,
) {
  val colors = Ink.colors
  val outsideInteraction = remember { MutableInteractionSource() }
  val insideInteraction = remember { MutableInteractionSource() }
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color.Black.copy(alpha = 0.62f))
      .clickable(
        interactionSource = outsideInteraction,
        indication = null,
        onClick = onDismiss,
      ),
    contentAlignment = Alignment.Center,
  ) {
    InkPanel(
      modifier = Modifier
        .fillMaxWidth(0.92f)
        .widthIn(max = 460.dp)
        .clickable(interactionSource = insideInteraction, indication = null, onClick = {}),
      shape = RoundedCornerShape(26.dp),
    ) {
      Column(modifier = Modifier.padding(22.dp)) {
        SageText(text = title, style = Ink.type.title, color = colors.ink)
        Spacer(Modifier.height(14.dp))
        content()
        if (!error.isNullOrBlank()) {
          Spacer(Modifier.height(8.dp))
          SageText(text = error, style = Ink.type.bodySmall, color = colors.warning)
        }
        Spacer(Modifier.height(18.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.End,
        ) {
          InkTextAction(text = dismissLabel, onClick = onDismiss, color = colors.inkDim)
          Spacer(Modifier.width(8.dp))
          InkTextAction(
            text = confirmLabel,
            onClick = onConfirm,
            color = if (confirmEnabled) colors.accent else colors.inkMute,
            enabled = confirmEnabled,
          )
        }
      }
    }
  }
}

@Composable
private fun FormField(
  label: String,
  value: String,
  placeholder: String,
  onValueChange: (String) -> Unit,
  keyboardType: KeyboardType = KeyboardType.Text,
) {
  val colors = Ink.colors
  SageText(text = label, style = Ink.type.caption.copy(letterSpacing = 1.2.sp, shadow = null), color = colors.inkMute)
  BasicTextField(
    value = value,
    onValueChange = onValueChange,
    modifier = Modifier.fillMaxWidth(),
    singleLine = true,
    textStyle = Ink.type.body.copy(color = colors.ink, shadow = null),
    cursorBrush = SolidColor(colors.accent),
    keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
    decorationBox = { innerTextField ->
      Box(
        modifier = Modifier.padding(vertical = 10.dp),
        contentAlignment = Alignment.CenterStart,
      ) {
        if (value.isEmpty()) {
          SageText(text = placeholder, style = Ink.type.body, color = colors.inkMute, maxLines = 1)
        }
        innerTextField()
      }
    },
  )
  Hairline(color = colors.ink.copy(alpha = 0.22f))
}

@Composable
private fun AddSearchEngineDialog(
  onDismiss: () -> Unit,
  onAdd: (WebSearchEngine) -> Unit,
) {
  var name by remember { mutableStateOf("") }
  var template by remember { mutableStateOf("") }
  var error by remember { mutableStateOf<String?>(null) }
  val invalid = stringResource(R.string.search_engine_invalid)
  val normalized = remember(template) { SearchEngines.normalizeUserTemplate(template) }
  InkFormDialog(
    title = stringResource(R.string.search_engine_add_title),
    confirmLabel = stringResource(R.string.add_link_save),
    dismissLabel = stringResource(R.string.dialog_cancel),
    confirmEnabled = name.isNotBlank() && normalized != null,
    error = error,
    onConfirm = {
      val normalizedTemplate = normalized
      if (name.isBlank() || normalizedTemplate == null) {
        error = invalid
      } else {
        onAdd(
          WebSearchEngine(
            id = SearchEngines.customId(),
            name = name.trim(),
            template = normalizedTemplate,
          ),
        )
      }
    },
    onDismiss = onDismiss,
  ) {
    FormField(
      label = stringResource(R.string.search_engine_name),
      value = name,
      placeholder = stringResource(R.string.searxng_name),
      onValueChange = {
        name = it
        error = null
      },
    )
    Spacer(Modifier.height(12.dp))
    FormField(
      label = stringResource(R.string.search_engine_template),
      value = template,
      placeholder = stringResource(R.string.search_engine_template_hint),
      onValueChange = {
        template = it
        error = null
      },
      keyboardType = KeyboardType.Uri,
    )
    Spacer(Modifier.height(8.dp))
    SageText(
      text = stringResource(R.string.search_engine_template_hint),
      style = Ink.type.bodySmall,
      color = Ink.colors.inkMute,
    )
  }
}

@Composable
private fun AddSearxngDialog(
  onDismiss: () -> Unit,
  onAdd: (WebSearchEngine) -> Unit,
) {
  var name by remember { mutableStateOf("") }
  var instance by remember { mutableStateOf("") }
  var error by remember { mutableStateOf<String?>(null) }
  val invalid = stringResource(R.string.searxng_invalid)
  val template = remember(instance) { SearchEngines.searxngTemplate(instance) }
  InkFormDialog(
    title = stringResource(R.string.searxng_add_title),
    confirmLabel = stringResource(R.string.add_link_save),
    dismissLabel = stringResource(R.string.dialog_cancel),
    confirmEnabled = template != null,
    error = error,
    onConfirm = {
      val normalizedTemplate = template
      if (normalizedTemplate == null) {
        error = invalid
      } else {
        val host = runCatching {
          URI(normalizedTemplate.replace("%s", "q").replace("{query}", "q")).host?.removePrefix("www.")
        }.getOrNull().orEmpty()
        onAdd(
          WebSearchEngine(
            id = SearchEngines.customId(),
            name = name.trim().ifEmpty {
              if (host.isEmpty()) "SearXNG" else "SearXNG · $host"
            },
            template = normalizedTemplate,
            searxng = true,
          ),
        )
      }
    },
    onDismiss = onDismiss,
  ) {
    FormField(
      label = stringResource(R.string.searxng_add_name),
      value = name,
      placeholder = stringResource(R.string.searxng_name),
      onValueChange = {
        name = it
        error = null
      },
    )
    Spacer(Modifier.height(12.dp))
    FormField(
      label = stringResource(R.string.searxng_instance),
      value = instance,
      placeholder = stringResource(R.string.searxng_instance_hint),
      onValueChange = {
        instance = it
        error = null
      },
      keyboardType = KeyboardType.Uri,
    )
    Spacer(Modifier.height(8.dp))
    SageText(
      text = stringResource(R.string.searxng_body),
      style = Ink.type.bodySmall,
      color = Ink.colors.inkMute,
    )
  }
}

@Composable
private fun AddShortcutDialog(
  onDismiss: () -> Unit,
  onAdd: (String, String) -> Boolean,
) {
  var name by remember { mutableStateOf("") }
  var url by remember { mutableStateOf("") }
  var error by remember { mutableStateOf<String?>(null) }
  val invalid = stringResource(R.string.add_link_invalid)
  InkFormDialog(
    title = stringResource(R.string.add_link_title),
    confirmLabel = stringResource(R.string.add_link_save),
    dismissLabel = stringResource(R.string.dialog_cancel),
    confirmEnabled = name.isNotBlank() && url.isNotBlank(),
    error = error,
    onConfirm = {
      if (!onAdd(name.trim(), url.trim())) {
        error = invalid
      }
    },
    onDismiss = onDismiss,
  ) {
    FormField(
      label = stringResource(R.string.add_link_name),
      value = name,
      placeholder = stringResource(R.string.web_shortcuts_title),
      onValueChange = {
        name = it
        error = null
      },
    )
    Spacer(Modifier.height(12.dp))
    FormField(
      label = stringResource(R.string.add_link_url),
      value = url,
      placeholder = "https://",
      onValueChange = {
        url = it
        error = null
      },
      keyboardType = KeyboardType.Uri,
    )
  }
}
