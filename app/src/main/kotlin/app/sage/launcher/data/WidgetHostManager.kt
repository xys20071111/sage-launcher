package app.sage.launcher.data

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context

/** A bind request that must be confirmed by the system's own dialog. */
data class WidgetBindRequest(
  val widgetId: Int,
  val provider: ComponentName,
)

/**
 * Owns the AppWidgetHost for Sage. Widgets are bound only after the user picks
 * one and confirms the system bind prompt; ids are stored locally.
 */
class WidgetHostManager(context: Context) {
  val host: AppWidgetHost = AppWidgetHost(context.applicationContext, HOST_ID).also {
    it.startListening()
  }
  private val manager = AppWidgetManager.getInstance(context.applicationContext)

  fun allocateId(): Int = host.allocateAppWidgetId()

  fun tryBind(widgetId: Int, provider: ComponentName): Boolean =
    runCatching { manager.bindAppWidgetIdIfAllowed(widgetId, provider) }.getOrDefault(false)

  fun widgetInfo(widgetId: Int): AppWidgetProviderInfo? = manager.getAppWidgetInfo(widgetId)

  fun installedProviders(): List<AppWidgetProviderInfo> =
    runCatching { manager.getInstalledProviders() }.getOrElse { emptyList() }

  fun deleteId(widgetId: Int) {
    runCatching { host.deleteAppWidgetId(widgetId) }
  }

  fun stop() {
    runCatching { host.stopListening() }
  }

  private companion object {
    const val HOST_ID = 0x53414745 // "SAGE"
  }
}
