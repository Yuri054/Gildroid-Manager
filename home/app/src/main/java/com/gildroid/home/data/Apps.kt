package com.gildroid.home.data

import android.app.ActivityOptions
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.graphics.Rect
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.Collator
import java.util.concurrent.ConcurrentHashMap

/** A shortcut from an app's long-press menu ("New message", "Navigate home", …). */
@Immutable
class AppShortcut(val label: String, val icon: ImageBitmap?, internal val info: ShortcutInfo)

/**
 * Every app you can open, kept up to date as apps are installed, updated and removed.
 *
 * The list from the last run is read from a small file first, so the drawer is full
 * the moment the launcher starts; the live list replaces it a moment later.
 */
class Apps(private val context: Context) {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager = context.getSystemService(UserManager::class.java)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val cacheFile = File(context.filesDir, "apps.tsv")

    /** Activity infos from the last load, so icons don't need another lookup. */
    private val infos = ConcurrentHashMap<String, LauncherActivityInfo>()

    val icons = IconCache(context, ::activityInfo)

    private val _apps = MutableStateFlow<List<LaunchableApp>?>(null)
    /** Sorted by label. Null until the first list (cached or live) is ready. */
    val apps: StateFlow<List<LaunchableApp>?> = _apps.asStateFlow()

    private var reloadJob: Job? = null

    private val callback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String, user: UserHandle) = changed(packageName)
        override fun onPackageAdded(packageName: String, user: UserHandle) = changed(packageName)
        override fun onPackageChanged(packageName: String, user: UserHandle) = changed(packageName)
        override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) =
            packageNames.forEach(::changed)
        override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) =
            packageNames.forEach(::changed)
        override fun onPackagesSuspended(packageNames: Array<out String>, user: UserHandle) = packageNames.forEach(::changed)
        override fun onPackagesUnsuspended(packageNames: Array<out String>, user: UserHandle) = packageNames.forEach(::changed)
    }

    init {
        launcherApps.registerCallback(callback, Handler(Looper.getMainLooper()))
        scope.launch(Dispatchers.IO) {
            val cached = readCache()
            if (cached != null && _apps.value == null) _apps.value = cached
            load()
        }
    }

    private fun changed(packageName: String) {
        icons.evict(packageName)
        reload()
    }

    /** Reloads the list soon. Bursts of changes (an update touches several) load once. */
    fun reload() {
        reloadJob?.cancel()
        reloadJob = scope.launch(Dispatchers.IO) {
            delay(250)
            load()
        }
    }

    private fun load() {
        val me = Process.myUserHandle()
        val list = ArrayList<LaunchableApp>(256)
        val seen = HashSet<String>()
        for (user in userManager.userProfiles) {
            val work = user != me
            val serial = userManager.getSerialNumberForUser(user)
            val activities = try {
                launcherApps.getActivityList(null, user)
            } catch (e: SecurityException) {
                Log.w(TAG, "Can't list apps for $user", e)
                continue
            }
            for (info in activities) {
                val component = info.componentName
                if (component.packageName == context.packageName) continue
                val key = LaunchableApp.key(component, work, serial)
                if (!seen.add(key)) continue
                infos[key] = info
                val label = info.label?.toString()?.trim().orEmpty().ifEmpty { component.packageName }
                list += LaunchableApp(key, label, component.packageName, component.className, serial, work)
            }
        }
        val collator = Collator.getInstance().apply { strength = Collator.PRIMARY }
        list.sortWith { a, b -> collator.compare(a.label, b.label).takeIf { it != 0 } ?: a.key.compareTo(b.key) }
        infos.keys.retainAll(seen)
        if (list != _apps.value) {
            _apps.value = list
            writeCache(list)
        }
    }

    private fun activityInfo(app: LaunchableApp): LauncherActivityInfo? = infos[app.key] ?: run {
        val user = user(app) ?: return null
        launcherApps.resolveActivity(Intent(Intent.ACTION_MAIN).setComponent(app.component), user)
            ?.also { infos[app.key] = it }
    }

    private fun user(app: LaunchableApp): UserHandle? = userManager.getUserForSerialNumber(app.userSerial)

    // ---- Actions ----

    /** Opens the app, growing it out of [bounds] (its icon on screen). Returns false if it couldn't. */
    fun launch(app: LaunchableApp, bounds: Rect?, options: Bundle?): Boolean {
        val user = user(app) ?: return false.also { reload() }
        return try {
            launcherApps.startMainActivity(app.component, user, bounds, options)
            true
        } catch (e: ActivityNotFoundException) {
            reload()
            false
        } catch (e: SecurityException) {
            reload()
            false
        }
    }

    fun openAppInfo(app: LaunchableApp, bounds: Rect?) {
        val user = user(app) ?: return
        runCatching { launcherApps.startAppDetailsActivity(app.component, user, bounds, null) }
    }

    /** True if the app can be uninstalled (not part of the system image). */
    fun canUninstall(app: LaunchableApp): Boolean {
        val user = user(app) ?: return false
        val info = runCatching { launcherApps.getApplicationInfo(app.packageName, 0, user) }.getOrNull() ?: return false
        return info.flags and ApplicationInfo.FLAG_SYSTEM == 0
    }

    fun uninstall(app: LaunchableApp) {
        val intent = Intent(Intent.ACTION_DELETE, Uri.fromParts("package", app.packageName, null))
            .putExtra(Intent.EXTRA_USER, user(app))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
        runCatching { context.startActivity(intent) }
    }

    /** The app's shortcuts, which only the default home app may read. Call off the main thread. */
    fun shortcuts(app: LaunchableApp, iconPx: Int): List<AppShortcut> {
        val user = user(app) ?: return emptyList()
        if (!runCatching { launcherApps.hasShortcutHostPermission() }.getOrDefault(false)) return emptyList()
        val query = LauncherApps.ShortcutQuery()
            .setPackage(app.packageName)
            .setActivity(app.component)
            .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC)
        val found = runCatching { launcherApps.getShortcuts(query, user) }.getOrNull().orEmpty()
        val density = context.resources.displayMetrics.densityDpi
        return found
            .filter { it.isEnabled }
            .sortedWith(compareBy({ if (it.isDeclaredInManifest) 0 else 1 }, { it.rank }))
            .take(MAX_SHORTCUTS)
            .map { info ->
                val icon = runCatching { launcherApps.getShortcutIconDrawable(info, density) }.getOrNull()
                    ?.let { IconCache.render(it, iconPx) }
                AppShortcut((info.shortLabel ?: info.longLabel ?: "").toString(), icon, info)
            }
    }

    fun startShortcut(shortcut: AppShortcut, bounds: Rect?, options: Bundle?) {
        runCatching { launcherApps.startShortcut(shortcut.info, bounds, options) }
    }

    /** Finds the app that handles [intent] by default (the phone app for a dial intent, …). */
    suspend fun defaultFor(intent: Intent, apps: List<LaunchableApp>): LaunchableApp? = withContext(Dispatchers.IO) {
        val pkg = runCatching { context.packageManager.resolveActivity(intent, 0)?.activityInfo?.packageName }.getOrNull()
        if (pkg == null || pkg == "android") return@withContext null
        apps.firstOrNull { it.packageName == pkg && !it.isWork }
    }

    /** The apps that open web pages, for choosing a browser, by name. */
    suspend fun browsers(apps: List<LaunchableApp>): List<LaunchableApp> = withContext(Dispatchers.IO) {
        val pkgs = runCatching {
            context.packageManager.queryIntentActivities(WEB_PAGE, android.content.pm.PackageManager.MATCH_ALL)
                .mapTo(HashSet()) { it.activityInfo.packageName }
        }.getOrDefault(emptySet<String>())
        apps.filter { it.packageName in pkgs && !it.isWork }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }

    /** The phone's default browser, if it has one set (or only one browser). */
    suspend fun defaultBrowser(apps: List<LaunchableApp>): LaunchableApp? =
        defaultFor(WEB_PAGE, apps)
            ?: defaultFor(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_BROWSER), apps)
            ?: browsers(apps).singleOrNull()

    /** The browser the home screen's button opens for [choice] (see [Settings.browser]). */
    suspend fun browserFor(choice: String, apps: List<LaunchableApp>): LaunchableApp? = when (choice) {
        Settings.BROWSER_OFF -> null
        Settings.BROWSER_DEFAULT -> defaultBrowser(apps)
        // Chosen, but uninstalled since: the default instead.
        else -> apps.firstOrNull { it.packageName == choice && !it.isWork } ?: defaultBrowser(apps)
    }

    /** Packages the phone knows as music players: the music app category, or playing audio. */
    suspend fun musicPackages(): Set<String> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        MUSIC_INTENTS.flatMapTo(HashSet()) { intent ->
            runCatching { pm.queryIntentActivities(intent, android.content.pm.PackageManager.MATCH_ALL).map { it.activityInfo.packageName } }
                .getOrDefault(emptyList())
        }
    }

    /** The phone's default music app, if it has one. */
    suspend fun defaultMusic(apps: List<LaunchableApp>): LaunchableApp? =
        defaultFor(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC), apps)
            ?: defaultFor(MUSIC_INTENTS[1], apps)

    /** The app the music button opens for [choice] (see [Settings.music]); null if none can be found. */
    suspend fun musicFor(choice: String, apps: List<LaunchableApp>): LaunchableApp? = when (choice) {
        Settings.MUSIC_OFF -> null
        Settings.MUSIC_DEFAULT -> defaultMusic(apps)
        else -> apps.firstOrNull { it.key == choice } ?: defaultMusic(apps)
    }

    // ---- The list from the last run ----

    private fun readCache(): List<LaunchableApp>? = runCatching {
        if (!cacheFile.isFile) return null
        cacheFile.readLines().mapNotNull { line ->
            val p = line.split('\t')
            if (p.size < 6) null else LaunchableApp(p[0], p[1], p[2], p[3], p[4].toLong(), p[5] == "1")
        }.takeIf { it.isNotEmpty() }
    }.getOrNull()

    private fun writeCache(list: List<LaunchableApp>) {
        runCatching {
            val tmp = File(cacheFile.path + ".tmp")
            tmp.bufferedWriter().use { w ->
                for (a in list) {
                    w.append(a.key).append('\t').append(a.label.replace('\t', ' ').replace('\n', ' ')).append('\t')
                        .append(a.packageName).append('\t').append(a.className).append('\t')
                        .append(a.userSerial.toString()).append('\t').append(if (a.isWork) "1" else "0").append('\n')
                }
            }
            tmp.renameTo(cacheFile)
        }
    }

    companion object {
        private const val TAG = "Apps"
        const val MAX_SHORTCUTS = 4

        /** Options that make the app grow out of its icon. */
        fun revealOptions(view: android.view.View, bounds: Rect?): Bundle? = bounds?.let {
            ActivityOptions.makeClipRevealAnimation(view, it.left, it.top, it.width(), it.height()).toBundle()
        }
    }
}

/** Any web page: what every browser opens. */
private val WEB_PAGE: Intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")).addCategory(Intent.CATEGORY_BROWSABLE)

/** What music players answer to. */
private val MUSIC_INTENTS: List<Intent> = listOf(
    Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MUSIC),
    Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("content://media/external/audio/media/1"), "audio/*"),
    Intent(android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH),
)
