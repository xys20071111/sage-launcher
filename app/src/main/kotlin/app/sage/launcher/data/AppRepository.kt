package app.sage.launcher.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.content.pm.LauncherActivityInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import androidx.core.graphics.drawable.toBitmap
import java.text.Collator
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Reads launchable activities from profiles surfaced to Android's launcher APIs.
 * The repository performs no network or disk access.
 */
class AppRepository(private val context: Context) {

  private val packageManager: PackageManager = context.packageManager
  private val launcherApps: LauncherApps? = context.getSystemService(LauncherApps::class.java)
  private val userManager: UserManager? = context.getSystemService(UserManager::class.java)
  private val iconPackManager = IconPackManager(context)
  private val iconNormalizer = IconNormalizer(context)

  suspend fun loadIconPacks(): List<InstalledIconPack> = withContext(Dispatchers.IO) {
    iconPackManager.installedPacks()
  }

  suspend fun loadLaunchableApps(iconPackPackage: String = ""): List<LauncherApp> = withContext(Dispatchers.IO) {
    val launcherApps = launcherApps ?: return@withContext emptyList()
    val iconPackResolver = iconPackManager.resolver(iconPackPackage)
    val currentUser = Process.myUserHandle()
    val profiles = runCatching { launcherApps.profiles }
      .getOrDefault(listOf(currentUser))
      .let { found -> listOf(currentUser) + found.filterNot { it == currentUser } }
    val seenApps = HashSet<String>()
    val apps = ArrayList<LauncherApp>()
    for (user in profiles) {
      val (isWorkProfile, isCloneProfile) = profileKind(launcherApps, user, currentUser)
      val isProfileCopy = user != currentUser
      if (isProfileCopy && !isWorkProfile && !isCloneProfile) continue
      val activities = runCatching { launcherApps.getActivityList(null, user) }.getOrDefault(emptyList())
      for (info in activities) {
        val application = info.applicationInfo
        val packageName = info.componentName.packageName
        // Never surface Sage in its own app drawer.
        if (packageName == context.packageName) continue
        // One tile per package and user keeps pins and launch history unambiguous.
        val userId = runCatching { userManager?.getSerialNumberForUser(user) }
          .getOrNull()
          ?.takeIf { it >= 0L }
          ?: user.hashCode().toLong()
        if (!seenApps.add("$userId:$packageName")) continue

        val label = runCatching { info.label?.toString()?.trim() }
          .getOrNull()
          .takeUnless { it.isNullOrEmpty() }
          ?: packageName
        val systemIcon = runCatching { info.getIcon(0) }.getOrNull()
        val packIcon = iconPackResolver?.loadDrawable(packageName, info.name)
        val icon = packIcon ?: systemIcon
        val appUpdateTime = if (isProfileCopy) {
          info.firstInstallTime
        } else {
          runCatching { packageManager.getPackageInfo(packageName, 0).lastUpdateTime }
            .getOrDefault(info.firstInstallTime)
        }
        val sourceToken = iconPackResolver
          ?.takeIf { packIcon != null }
          ?.let { "pack:${it.packageName}:${it.lastUpdateTime}" }
          ?: "system:$appUpdateTime"
        val normalizeSystemIcon = packIcon == null
        val cacheKey = "v2|$userId|$sourceToken|$normalizeSystemIcon|$packageName|${info.name}"
        val iconBitmap = if (icon != null) {
          if (isProfileCopy) {
            runCatching { icon.toBitmap(192, 192) }.getOrNull()
          } else {
            runCatching { iconNormalizer.loadOrRender(cacheKey, icon, normalizeSystemIcon) }.getOrNull()
              ?: runCatching { icon.toBitmap(192, 192) }.getOrNull()
          }
        } else {
          null
        }
        val searchKey = SearchText.latin(label)
        apps += LauncherApp(
          packageName = packageName,
          activityName = info.name,
          label = label,
          icon = icon,
          category = classify(label, packageName, application),
          user = user,
          userId = userId,
          isProfileCopy = isProfileCopy,
          isWorkProfile = isProfileCopy && isWorkProfile,
          isCloneProfile = isProfileCopy && isCloneProfile,
          iconBitmap = iconBitmap,
          searchKey = searchKey,
          initials = SearchText.initialsOf(searchKey),
        )
      }
    }

    val collator = Collator.getInstance(Locale.getDefault())
    apps.sortWith { left, right ->
      val labelOrder = collator.compare(left.label, right.label)
      if (labelOrder != 0) labelOrder else left.userId.compareTo(right.userId)
    }
    apps
  }

  private fun profileKind(
    launcherApps: LauncherApps,
    user: UserHandle,
    currentUser: UserHandle,
  ): Pair<Boolean, Boolean> {
    if (user == currentUser) return false to false
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
      // Managed profiles are the only secondary launcher profile on older releases.
      return true to false
    }
    val type = runCatching { launcherApps.getLauncherUserInfo(user)?.userType }.getOrNull()
    return (type == UserManager.USER_TYPE_PROFILE_MANAGED) to
      (type == UserManager.USER_TYPE_PROFILE_CLONE)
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

/** Starts an app in the Android profile that owns its installation. */
fun launchApp(context: Context, app: LauncherApp): Boolean = runCatching {
  val user = app.user
  val launcherApps = context.getSystemService(LauncherApps::class.java)
  if (user != null && launcherApps != null) {
    launcherApps.startMainActivity(ComponentName(app.packageName, app.activityName), user, null, null)
  } else {
    context.startActivity(launchIntentFor(app))
  }
  true
}.getOrDefault(false)

/** Opens application details in the owning profile when Android exposes a profile copy. */
fun openAppDetails(context: Context, app: LauncherApp) {
  val user = app.user
  val launcherApps = context.getSystemService(LauncherApps::class.java)
  if (user != null && launcherApps != null) {
    launcherApps.startAppDetailsActivity(ComponentName(app.packageName, app.activityName), user, null, null)
  } else {
    context.startActivity(
      Intent(
        android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        android.net.Uri.fromParts("package", app.packageName, null),
      ),
    )
  }
}

fun appShortcuts(context: Context, app: LauncherApp): List<android.content.pm.ShortcutInfo> = runCatching {
  val launcherApps = context.getSystemService(LauncherApps::class.java) ?: return emptyList()
  launcherApps.getShortcuts(
    LauncherApps.ShortcutQuery().setPackage(app.packageName).setActivity(ComponentName(app.packageName, app.activityName))
      .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED),
    app.user ?: Process.myUserHandle(),
  ).orEmpty()
}.getOrDefault(emptyList())

fun startAppShortcut(context: Context, app: LauncherApp, shortcutId: String): Boolean = runCatching {
  val launcherApps = context.getSystemService(LauncherApps::class.java) ?: return false
  launcherApps.startShortcut(app.packageName, shortcutId, null, null, app.user ?: Process.myUserHandle())
  true
}.getOrDefault(false)

fun uninstallApp(context: Context, app: LauncherApp) {
  context.startActivity(
    Intent(Intent.ACTION_DELETE, android.net.Uri.fromParts("package", app.packageName, null))
      .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
  )
}

/** Builds the explicit launch intent for one resolved activity. */
fun launchIntentFor(app: LauncherApp): Intent =
  Intent(Intent.ACTION_MAIN)
    .addCategory(Intent.CATEGORY_LAUNCHER)
    .setComponent(ComponentName(app.packageName, app.activityName))
    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
