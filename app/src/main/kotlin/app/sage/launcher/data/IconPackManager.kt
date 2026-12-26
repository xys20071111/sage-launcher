package app.sage.launcher.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.content.res.Resources
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.core.content.res.ResourcesCompat
import java.text.Collator
import java.util.Locale
import org.xmlpull.v1.XmlPullParser

/**
 * Reads ADW / Nova / Apex-compatible icon packs that publish an
 * appfilter.xml mapping. Discovery is limited to the icon-pack intents and
 * launcher activities declared in <queries>; no broad package permission is
 * requested.
 */
class IconPackManager(private val context: Context) {

  private val packageManager = context.packageManager

  fun installedPacks(): List<InstalledIconPack> {
    val packages = LinkedHashSet<String>()
    val intents = buildList {
      ICON_PACK_ACTIONS.forEach { add(Intent(it)) }
      add(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER))
    }
    for (intent in intents) {
      queryActivities(intent).forEach { info ->
        info.activityInfo?.packageName?.let(packages::add)
      }
    }
    val collator = Collator.getInstance(Locale.getDefault())
    return packages.asSequence()
      .filter { it != context.packageName }
      .mapNotNull { packageName ->
        val info = runCatching { packageManager.getApplicationInfo(packageName, 0) }.getOrNull()
          ?: return@mapNotNull null
        val resources = runCatching { packageManager.getResourcesForApplication(info) }.getOrNull()
          ?: return@mapNotNull null
        if (resources.getIdentifier("appfilter", "xml", packageName) == 0) {
          return@mapNotNull null
        }
        InstalledIconPack(
          packageName = packageName,
          label = runCatching { packageManager.getApplicationLabel(info).toString() }
            .getOrNull()
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: packageName,
          icon = runCatching { packageManager.getApplicationIcon(info) }.getOrNull(),
        )
      }
      .sortedWith { left, right -> collator.compare(left.label, right.label) }
      .toList()
  }

  fun resolver(iconPackPackage: String?): IconPackResolver? {
    val packageName = iconPackPackage?.takeIf { it.isNotBlank() } ?: return null
    return runCatching {
      val info = packageManager.getApplicationInfo(packageName, 0)
      val resources = packageManager.getResourcesForApplication(info)
      val appFilterId = resources.getIdentifier("appfilter", "xml", packageName)
      if (appFilterId == 0) return null
      val (byComponent, byPackage) = parseAppFilter(resources, appFilterId)
      IconPackResolver(
        packageName = packageName,
        resources = resources,
        byComponent = byComponent,
        byPackage = byPackage,
        lastUpdateTime = runCatching {
          packageManager.getPackageInfo(packageName, 0).lastUpdateTime
        }.getOrDefault(0L),
      )
    }.getOrNull()
  }

  private fun queryActivities(intent: Intent): List<ResolveInfo> {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      packageManager.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
    } else {
      @Suppress("DEPRECATION")
      packageManager.queryIntentActivities(intent, 0)
    }
  }

  private fun parseAppFilter(
    resources: Resources,
    xmlId: Int,
  ): Pair<Map<String, String>, Map<String, String>> {
    val byComponent = HashMap<String, String>()
    val byPackage = HashMap<String, String>()
    val parser = resources.getXml(xmlId)
    try {
      var event = parser.eventType
      while (event != XmlPullParser.END_DOCUMENT) {
        if (event == XmlPullParser.START_TAG && parser.name.equals("item", ignoreCase = true)) {
          val component = parser.getAttributeValue(null, "component")?.trim().orEmpty()
          val drawableRaw = parser.getAttributeValue(null, "drawable")?.trim().orEmpty()
          if (component.isNotEmpty() && drawableRaw.isNotEmpty()) {
            val drawableName = iconPackResourceName(drawableRaw)
            val parsed = iconPackComponent(component)
            if (parsed != null && drawableName != null) {
              val (packageName, activityName) = parsed
              if (activityName != null) {
                byComponent["$packageName/$activityName"] = drawableName
              }
              byPackage.putIfAbsent(packageName, drawableName)
            }
          }
        }
        event = parser.next()
      }
    } finally {
      parser.close()
    }
    return byComponent to byPackage
  }

  internal companion object {
    val ICON_PACK_ACTIONS = listOf(
      "org.adw.launcher.THEMES",
      "com.novalauncher.THEME",
      "com.teslacoilsw.launcher.THEME",
      "com.anddoes.launcher.THEME",
      "com.gau.go.launcherex.theme",
      "org.adw.launcher.icons.ACTION_PICK_ICON",
    )
  }
}

internal fun iconPackComponent(raw: String): Pair<String, String?>? {
  var value = raw.trim()
  if (value.startsWith("ComponentInfo{") && value.endsWith("}")) {
    value = value.substringAfter('{').substringBeforeLast('}')
  }
  val slash = value.indexOf('/')
  if (slash < 0) {
    return value.trim().takeIf { it.isNotEmpty() }?.let { it to null }
  }
  val packageName = value.substring(0, slash).trim()
  var activityName = value.substring(slash + 1).trim()
  if (packageName.isEmpty() || activityName.isEmpty()) return null
  activityName = when {
    activityName.startsWith(".") -> packageName + activityName
    !activityName.contains('.') -> "$packageName.$activityName"
    else -> activityName
  }
  return packageName to activityName
}

internal fun iconPackResourceName(raw: String?): String? {
  return raw?.trim()?.takeIf { it.isNotEmpty() }
    ?.removePrefix("@drawable/")
    ?.removePrefix("@mipmap/")
    ?.substringAfterLast('/')
    ?.takeIf { it.isNotEmpty() }
}

data class IconPackResolver(
  val packageName: String,
  val resources: Resources,
  val byComponent: Map<String, String>,
  val byPackage: Map<String, String>,
  val lastUpdateTime: Long,
) {

  fun drawableName(appPackage: String, activityName: String): String? {
    return byComponent["$appPackage/$activityName"] ?: byPackage[appPackage]
  }

  fun loadDrawable(appPackage: String, activityName: String): Drawable? {
    val name = drawableName(appPackage, activityName) ?: return null
    val resourceId = listOf("drawable", "mipmap", "xml").firstNotNullOfOrNull { type ->
      resources.getIdentifier(name, type, packageName).takeIf { it != 0 }
    } ?: return null
    return runCatching { ResourcesCompat.getDrawable(resources, resourceId, null) }.getOrNull()
  }
}
