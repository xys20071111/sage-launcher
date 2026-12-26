package app.sage.launcher.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Build
import androidx.core.graphics.drawable.toBitmap
import java.text.Collator
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Reads launcher activities through the narrow package-visibility query declared
 * in the manifest. The repository performs no network or disk access.
 */
class AppRepository(private val context: Context) {

  private val packageManager: PackageManager = context.packageManager
  private val iconPackManager = IconPackManager(context)
  private val iconNormalizer = IconNormalizer(context)

  suspend fun loadIconPacks(): List<InstalledIconPack> = withContext(Dispatchers.IO) {
    iconPackManager.installedPacks()
  }

  suspend fun loadLaunchableApps(iconPackPackage: String = ""): List<LauncherApp> = withContext(Dispatchers.IO) {
    val iconPackResolver = iconPackManager.resolver(iconPackPackage)
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val resolved: List<ResolveInfo> =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        packageManager.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
      } else {
        @Suppress("DEPRECATION")
        packageManager.queryIntentActivities(intent, 0)
      }

    val seenPackages = HashSet<String>()
    val apps = ArrayList<LauncherApp>(resolved.size)
    for (info in resolved) {
      val activity = info.activityInfo ?: continue
      val application = activity.applicationInfo ?: continue
      val packageName = activity.packageName ?: continue
      // Never surface Sage in its own app drawer.
      if (packageName == context.packageName) continue
      // One tile per package keeps tracking, pins and labels unambiguous.
      if (!seenPackages.add(packageName)) continue

      val label = runCatching { info.loadLabel(packageManager).toString().trim() }
        .getOrNull()
        .takeUnless { it.isNullOrEmpty() }
        ?: packageName
      val systemIcon = runCatching { info.loadIcon(packageManager) }.getOrNull()
      val packIcon = iconPackResolver?.loadDrawable(packageName, activity.name)
      val icon = packIcon ?: systemIcon
      val appUpdateTime = runCatching {
        packageManager.getPackageInfo(packageName, 0).lastUpdateTime
      }.getOrDefault(0L)
      val sourceToken = if (packIcon != null && iconPackResolver != null) {
        "pack:${iconPackResolver.packageName}:${iconPackResolver.lastUpdateTime}"
      } else {
        "system:$appUpdateTime"
      }
      val normalizeSystemIcon = packIcon == null
      val cacheKey = "v1|$sourceToken|$normalizeSystemIcon|$packageName|${activity.name}"
      val iconBitmap = if (icon != null) {
        runCatching { iconNormalizer.loadOrRender(cacheKey, icon, normalizeSystemIcon) }.getOrNull()
          ?: runCatching { icon.toBitmap(192, 192) }.getOrNull()
      } else {
        null
      }
      val searchKey = SearchText.latin(label)
      apps += LauncherApp(
        packageName = packageName,
        activityName = activity.name,
        label = label,
        icon = icon,
        category = classify(label, packageName, application),
        iconBitmap = iconBitmap,
        searchKey = searchKey,
        initials = SearchText.initialsOf(searchKey),
      )
    }

    val collator = Collator.getInstance(Locale.getDefault())
    apps.sortWith { left, right -> collator.compare(left.label, right.label) }
    apps
  }

  fun installedVersionName(): String =
    runCatching {
      packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull().orEmpty().ifEmpty { "1.0.0" }

  fun isDefaultLauncher(): Boolean {
    val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
    val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      packageManager.resolveActivity(home, PackageManager.ResolveInfoFlags.of(0L))
    } else {
      @Suppress("DEPRECATION")
      packageManager.resolveActivity(home, 0)
    }
    return resolved?.activityInfo?.packageName == context.packageName
  }

  private fun classify(
    label: String,
    packageName: String,
    application: ApplicationInfo,
  ): AppCategory {
    val platformCategory = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      application.category
    } else {
      ApplicationInfo.CATEGORY_UNDEFINED
    }
    when (platformCategory) {
      ApplicationInfo.CATEGORY_GAME -> return AppCategory.GAMES
      ApplicationInfo.CATEGORY_SOCIAL -> return AppCategory.SOCIAL
      ApplicationInfo.CATEGORY_AUDIO,
      ApplicationInfo.CATEGORY_VIDEO,
      ApplicationInfo.CATEGORY_IMAGE -> return AppCategory.MEDIA
      ApplicationInfo.CATEGORY_PRODUCTIVITY -> return AppCategory.PRODUCTIVITY
      else -> Unit
    }

    val haystack = "$label $packageName".lowercase(Locale.ROOT)
    return when {
      Keywords.GAMES.any(haystack::contains) -> AppCategory.GAMES
      Keywords.SOCIAL.any(haystack::contains) -> AppCategory.SOCIAL
      Keywords.MEDIA.any(haystack::contains) -> AppCategory.MEDIA
      Keywords.PRODUCTIVITY.any(haystack::contains) -> AppCategory.PRODUCTIVITY
      Keywords.UTILITIES.any(haystack::contains) -> AppCategory.UTILITIES
      else -> AppCategory.OTHER
    }
  }

  companion object {
    private object Keywords {
      val GAMES = listOf(
        "game", " gaming", "games.", "play.games", "chess", "sudoku", "puzzle",
        "minecraft", "arcade", "solitaire", "mahjong",
      )
      val SOCIAL = listOf(
        "whatsapp", "telegram", "signal", "instagram", "facebook", "messenger",
        "snapchat", "discord", "slack", "teams", "social", "twitter", "mastodon",
        "reddit", "linkedin", "wechat", "line", "viber", "threads", "bluesky",
      )
      val MEDIA = listOf(
        "spotify", "youtube", "netflix", "music", "podcast", "camera", "gallery",
        "photos", "video", "player", "radio", "tv", "film", "photo", "audio",
      )
      val PRODUCTIVITY = listOf(
        "gmail", "mail", "calendar", "drive", "docs", "notion", "notes", "office",
        "productivity", "word", "excel", "powerpoint", "keep", "todo", "task",
        "files", "dropbox", "onedrive", "obsidian",
      )
      val UTILITIES = listOf(
        "settings", "calculator", "clock", "alarm", "timer", "compass", "weather",
        "maps", "navigation", "browser", "chrome", "firefox", "edge", "opera",
        "phone", "dialer", "contacts", "file manager", "recorder", "scanner",
        "flashlight", "vpn", "wallet",
      )
    }
  }
}

/** Builds the explicit launch intent for one resolved activity. */
fun launchIntentFor(app: LauncherApp): Intent =
  Intent(Intent.ACTION_MAIN)
    .addCategory(Intent.CATEGORY_LAUNCHER)
    .setComponent(ComponentName(app.packageName, app.activityName))
    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
