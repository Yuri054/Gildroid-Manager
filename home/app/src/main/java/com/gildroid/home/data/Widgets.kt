package com.gildroid.home.data

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import com.gildroid.home.ui.components.HomeWidgetView

/** How tall the widget on the home screen is. */
enum class WidgetSize(val label: String, val heightDp: Int) { SMALL("Small", 110), MEDIUM("Medium", 200), LARGE("Large", 300) }

/**
 * The widget on the home screen (Termux:Widget's list of scripts, or any app's).
 * Adding one takes up to two screens from the system: permission to show widgets
 * (the first time) and the widget's own setup. Both come back to [onResult].
 */
class Widgets(context: Context, private val settings: Settings) {
    private val app = context.applicationContext
    val manager: AppWidgetManager? = AppWidgetManager.getInstance(app)
    val host: AppWidgetHost = object : AppWidgetHost(app, HOST_ID) {
        override fun onCreateView(context: Context, appWidgetId: Int, appWidget: AppWidgetProviderInfo?): AppWidgetHostView =
            HomeWidgetView(context)
    }

    /** Every widget installed apps offer, Termux's first, then by name. */
    fun available(): List<AppWidgetProviderInfo> = runCatching {
        val pm = app.packageManager
        manager?.installedProviders.orEmpty().sortedWith(
            compareBy(
                { !it.provider.packageName.startsWith("com.termux") },
                { appName(it).lowercase() },
                { it.loadLabel(pm).lowercase() },
            ),
        )
    }.getOrDefault(emptyList())

    fun appName(info: AppWidgetProviderInfo): String = runCatching {
        val pm = app.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(info.provider.packageName, 0)).toString()
    }.getOrDefault(info.provider.packageName)

    fun info(id: Int): AppWidgetProviderInfo? = runCatching { manager?.getAppWidgetInfo(id) }.getOrNull()

    /** Starts putting [info] on the added [screen] (null: home), in place of the widget there now. */
    fun add(activity: Activity, info: AppWidgetProviderInfo, screen: Int? = null) {
        val manager = manager ?: return failed()
        runCatching {
            // One left half-added (the system screen was never answered) goes first.
            settings.pendingWidget?.let(::delete)
            val id = host.allocateAppWidgetId()
            settings.pendingWidget = id
            settings.pendingScreen = screen
            if (manager.bindAppWidgetIdIfAllowed(id, info.profile, info.provider, null)) {
                configure(activity, id)
            } else {
                activity.startActivityForResult(
                    Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.profile),
                    REQUEST_BIND,
                )
            }
        }.onFailure { cancel() }
    }

    fun onResult(activity: Activity, requestCode: Int, resultCode: Int) {
        if (requestCode != REQUEST_BIND && requestCode != REQUEST_CONFIGURE) return
        val id = settings.pendingWidget ?: return
        when {
            resultCode != Activity.RESULT_OK -> {
                settings.pendingWidget = null
                delete(id)
            }
            requestCode == REQUEST_BIND -> runCatching { configure(activity, id) }.onFailure { cancel() }
            else -> place(id)
        }
    }

    fun remove() {
        settings.widgetId.value?.let(::delete)
        settings.setWidgetId(null)
    }

    fun removeFrom(screen: Screen) {
        screen.widget?.let(::delete)
        settings.updateScreen(screen.id) { it.copy(widget = null) }
    }

    fun removeScreen(screen: Screen) {
        screen.widget?.let(::delete)
        settings.removeScreen(screen.id)
    }

    private fun configure(activity: Activity, id: Int) {
        val info = info(id) ?: return cancel()
        val optional = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL != 0
        if (info.configure == null || optional) {
            place(id)
        } else {
            host.startAppWidgetConfigureActivityForResult(activity, id, 0, REQUEST_CONFIGURE, null)
        }
    }

    private fun place(id: Int) {
        settings.pendingWidget = null
        val screen = settings.pendingScreen
        if (screen == null) {
            settings.widgetId.value?.takeIf { it != id }?.let(::delete)
            settings.setWidgetId(id)
        } else {
            val target = settings.screens.value.firstOrNull { it.id == screen } ?: return delete(id)
            target.widget?.takeIf { it != id }?.let(::delete)
            settings.updateScreen(screen) { it.copy(widget = id) }
        }
    }

    private fun cancel() {
        settings.pendingWidget?.let(::delete)
        settings.pendingWidget = null
        failed()
    }

    private fun delete(id: Int) {
        runCatching { host.deleteAppWidgetId(id) }
    }

    private fun failed() = Toast.makeText(app, "Couldn't add that widget", Toast.LENGTH_SHORT).show()

    private companion object {
        const val HOST_ID = 1
        const val REQUEST_BIND = 101
        const val REQUEST_CONFIGURE = 102
    }
}
