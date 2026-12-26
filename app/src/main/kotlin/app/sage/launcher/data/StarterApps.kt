package app.sage.launcher.data

import java.util.Locale

/**
 * A cold-start set for a fresh launcher: everyday apps that are normally useful
 * before there is any local launch history. The list is authored for Sage from
 * common app purposes (not copied from another launcher's asset catalogue).
 */
object StarterApps {
  private data class StarterGroup(
    val labelWords: List<String>,
    val packageWords: List<String>,
    val excludeWords: List<String> = emptyList(),
  )

  private val groups: List<StarterGroup> = listOf(
    StarterGroup(
      labelWords = listOf("phone", "dialer", "电话", "拨号", "通话"),
      packageWords = listOf("dialer"),
      excludeWords = listOf("find"),
    ),
    StarterGroup(
      labelWords = listOf("messaging", "messages", "sms", "mms", "短信", "信息"),
      packageWords = listOf("messaging", "mms", "sms"),
      excludeWords = listOf("backup"),
    ),
    StarterGroup(
      labelWords = listOf("camera", "相机", "拍照"),
      packageWords = listOf("camera"),
    ),
    StarterGroup(
      labelWords = listOf("browser", "chrome", "浏览器"),
      packageWords = listOf("browser", "chrome"),
    ),
    StarterGroup(
      labelWords = listOf("gallery", "photos", "图库", "相册"),
      packageWords = listOf("photos", "gallery"),
    ),
    StarterGroup(
      labelWords = listOf("settings", "设置"),
      packageWords = listOf("settings"),
    ),
    StarterGroup(
      labelWords = listOf("clock", "时钟", "闹钟"),
      packageWords = listOf("clock", "deskclock"),
    ),
    StarterGroup(
      labelWords = listOf("calendar", "日历"),
      packageWords = listOf("calendar"),
    ),
    StarterGroup(
      labelWords = listOf("calculator", "计算器"),
      packageWords = listOf("calculator"),
    ),
    StarterGroup(
      labelWords = listOf("files", "文件", "文件管理"),
      packageWords = listOf("documentsui", "filemanager", "files"),
    ),
    StarterGroup(
      labelWords = listOf("maps", "地图", "导航"),
      packageWords = listOf("maps"),
    ),
    StarterGroup(
      labelWords = listOf("music", "音乐"),
      packageWords = listOf("music"),
    ),
  )

  fun select(
    apps: List<LauncherApp>,
    excludedPackages: Set<String>,
    limit: Int,
  ): List<LauncherApp> {
    if (limit <= 0) return emptyList()
    val chosen = LinkedHashSet<String>()
    val result = ArrayList<LauncherApp>(limit)

    for (group in groups) {
      if (result.size >= limit) break
      val candidates = apps.filter { candidate ->
        candidate.packageName !in excludedPackages && candidate.packageName !in chosen
      }
      // A visible label is always a better signal than an internal package name.
      val match = candidates.firstOrNull { matchesLabel(it, group) }
        ?: candidates.firstOrNull { matchesPackage(it, group) }
        ?: continue
      chosen += match.packageName
      result += match
    }

    if (result.size < limit) {
      for (app in apps) {
        if (result.size >= limit) break
        if (app.packageName in excludedPackages || app.packageName in chosen) continue
        chosen += app.packageName
        result += app
      }
    }
    return result
  }

  private fun matchesLabel(app: LauncherApp, group: StarterGroup): Boolean {
    val label = app.label.lowercase(Locale.ROOT)
    return group.labelWords.any(label::contains)
  }

  private fun matchesPackage(app: LauncherApp, group: StarterGroup): Boolean {
    val packageName = app.packageName.lowercase(Locale.ROOT)
    if (group.excludeWords.any(packageName::contains)) return false
    return group.packageWords.any(packageName::contains)
  }
}
