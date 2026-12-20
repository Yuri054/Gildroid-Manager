package com.gildroid.manager.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import androidx.core.content.pm.PackageInfoCompat
import com.gildroid.manager.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.text.DateFormat
import java.util.Date
import javax.net.ssl.SSLException

/** What the manager is currently doing with an app. */
@Immutable
sealed interface Task {
    data object Queued : Task
    /** [progress] is 0..1, or null while the size is unknown. */
    data class Downloading(val progress: Float?) : Task
    /** Handed to Android as session [sessionId]; waiting for it to say how it went. */
    data class Installing(val sessionId: Int) : Task
    /** Android needs the user to confirm. [launched] once the prompt was shown. */
    data class AwaitingConfirmation(val sessionId: Int, val intent: Intent, val launched: Boolean) : Task
    data class Failed(val message: String) : Task
}

@Immutable
data class InstalledApp(val versionName: String, val versionCode: Long)

/** Everything the UI needs to show one app. */
@Immutable
data class AppEntry(
    val app: CatalogApp,
    val installed: InstalledApp?,
    val release: Release?,
    val task: Task?,
    /** Every release found, newest first ([release] is the first). */
    val history: List<Release> = listOfNotNull(release),
) {
    /** The releases after the installed version, newest first: what an update brings. */
    val newer: List<Release>
        get() = if (installed == null) emptyList() else history.filter { Releases.isNewer(it.version, installed.versionName) }

    val isSelf: Boolean get() = app.id == Catalog.SELF_ID
    val installable: Boolean = release?.apkUrl != null
    val hasUpdate: Boolean = installed != null && release != null && installable &&
        Releases.isNewer(release.version, installed.versionName)
    val busy: Boolean get() = task != null && task !is Task.Failed
}

/**
 * Single source of truth for the catalog, the latest releases, which apps are
 * installed and what is being installed. Lives as long as the process.
 */
class AppRepository(private val context: Context, val settings: Settings) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val userAgent = "GildroidManager/${BuildConfig.VERSION_NAME} (Android)"
    private val http = HttpCache(File(context.cacheDir, "http"), userAgent)
    val installer = Installer(context, userAgent)

    private val catalog = MutableStateFlow(Catalog.builtIn)
    private val releases = MutableStateFlow<Map<String, List<Release>>>(emptyMap()) // by app id, newest first
    private val installed = MutableStateFlow<Map<String, InstalledApp>>(emptyMap()) // by package
    private val tasks = MutableStateFlow<Map<String, Task>>(emptyMap()) // by app id
    private val jobs = HashMap<String, Job>()
    private val downloads = Semaphore(MAX_PARALLEL_DOWNLOADS)

    /** Emits whenever an install changes state; the activity watches it for prompts to show. */
    val pendingTasks: StateFlow<Map<String, Task>> = tasks.asStateFlow()

    private val _loaded = MutableStateFlow(false)
    /** False until cached releases and installed versions have been read at startup. */
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    private val _problem = MutableStateFlow<String?>(null)
    /** Why the last check for updates failed, if it did. */
    val problem: StateFlow<String?> = _problem.asStateFlow()

    val entries: StateFlow<List<AppEntry>> =
        combine(catalog, releases, installed, tasks) { c, r, i, t -> buildEntries(c, r, i, t) }
            .stateIn(scope, SharingStarted.Eagerly, emptyList())

    private var refreshJob: Job? = null
    private val initialLoad: Job

    init {
        initialLoad = scope.launch {
            withContext(Dispatchers.IO) {
                installer.abandonStaleSessions()
                http.cached(Catalog.REMOTE_URL)
                    ?.let { runCatching { Catalog.parse(it) }.getOrNull() }
                    ?.takeIf { it.size > 1 }
                    ?.let { catalog.value = it }
                val apps = catalog.value
                releases.value = apps.mapNotNull { app ->
                    runCatching { releasesOf(app) { http.cached(it) } }.getOrNull()
                        ?.takeIf { it.isNotEmpty() }
                        ?.let { app.id to it }
                }.toMap()
                installed.value = readInstalled(apps)
            }
            _loaded.value = true
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(
            context,
            object : BroadcastReceiver() {
                override fun onReceive(c: Context, intent: Intent) {
                    val pkg = intent.data?.schemeSpecificPart ?: return
                    if (intent.action == Intent.ACTION_PACKAGE_REMOVED) {
                        if (catalog.value.any { it.packageName == pkg }) refreshInstalled()
                    } else {
                        onPackageChanged(pkg)
                    }
                }
            },
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        installer.watchSessions { id, success -> onSessionFinished(id, success) }
    }

    private fun buildEntries(
        apps: List<CatalogApp>,
        rel: Map<String, List<Release>>,
        inst: Map<String, InstalledApp>,
        running: Map<String, Task>,
    ): List<AppEntry> = apps.mapNotNull { app ->
        val installedApp = inst[app.packageName]
        val history = rel[app.id].orEmpty()
        val release = history.firstOrNull()
        // Apps that haven't been released yet stay hidden until they are.
        if (release == null && installedApp == null && app.id != Catalog.SELF_ID) return@mapNotNull null
        AppEntry(app, installedApp, release, running[app.id], history)
    }

    // ---- Installed apps ----

    fun refreshInstalled() {
        scope.launch { installed.value = withContext(Dispatchers.IO) { readInstalled(catalog.value) } }
    }

    @Suppress("DEPRECATION")
    private fun readInstalled(apps: List<CatalogApp>): Map<String, InstalledApp> {
        val pm = context.packageManager
        val result = HashMap<String, InstalledApp>(apps.size)
        for (app in apps) {
            try {
                val info = pm.getPackageInfo(app.packageName, 0)
                result[app.packageName] = InstalledApp(
                    versionName = info.versionName.orEmpty(),
                    versionCode = PackageInfoCompat.getLongVersionCode(info),
                )
            } catch (_: PackageManager.NameNotFoundException) {
                // not installed
            }
        }
        return result
    }

    // ---- Releases ----

    /**
     * [app]'s releases, newest first. GitHub lists a repository's releases newest first, 100 to a
     * page; in a repository several apps share, one busy app can push another's releases past the
     * first page, so older pages are read, one at a time, until the app's own turn up. (Its
     * newest is then the first found, as the pages go from new to old.) Null on a 404.
     */
    private suspend fun releasesOf(app: CatalogApp, get: suspend (String) -> String?): List<Release>? {
        var json = get(app.releasesApi) ?: return null
        var found = Releases.pickAll(json, app.tagPrefix)
        var page = 1
        while (found.isEmpty() && app.tagPrefix.isNotEmpty() && page < MAX_RELEASE_PAGES &&
            org.json.JSONArray(json).length() >= RELEASES_PER_PAGE
        ) {
            page++
            json = get("${app.releasesApi}&page=$page") ?: break
            found = Releases.pickAll(json, app.tagPrefix)
        }
        return found
    }

    /** Checks GitHub for new releases, unless that happened in the last few minutes. */
    fun refresh(force: Boolean) {
        if (refreshJob?.isActive == true) return
        if (!force && System.currentTimeMillis() - settings.lastRefresh < MIN_REFRESH_INTERVAL_MS) return
        refreshJob = scope.launch { fetchAll() }
    }

    private suspend fun fetchAll() {
        _refreshing.value = true
        try {
            initialLoad.join() // so cached data read at startup can't overwrite fresh data
            val remoteCatalog = runCatching {
                http.get(Catalog.REMOTE_URL, accept = "application/json")
            }.getOrNull()
            if (remoteCatalog != null) {
                val parsed = withContext(Dispatchers.Default) { runCatching { Catalog.parse(remoteCatalog) }.getOrNull() }
                if (parsed != null && parsed.size > 1 && parsed != catalog.value) {
                    catalog.value = parsed
                    installed.value = withContext(Dispatchers.IO) { readInstalled(parsed) }
                }
            }
            val apps = catalog.value
            val results = coroutineScope {
                // Most apps share one repository, so its release list is asked for once and
                // shared, rather than once per app: GitHub allows a network only 60 requests an
                // hour without signing in, and every one counts, even an unchanged answer.
                // (A failure is kept in the result, so it fails each app that asked, not the lot.)
                val pages = java.util.concurrent.ConcurrentHashMap<String, kotlinx.coroutines.Deferred<Result<String?>>>()
                val shared: suspend (String) -> String? = { url ->
                    pages.computeIfAbsent(url) { async(Dispatchers.IO) { runCatching { http.get(it) } } }.await().getOrThrow()
                }
                apps.map { app ->
                    async(Dispatchers.IO) {
                        app.id to runCatching { releasesOf(app, shared) }
                    }
                }.awaitAll()
            }
            val updated = HashMap<String, List<Release>>(apps.size)
            var failure: Throwable? = null
            for ((id, result) in results) {
                result.fold(
                    onSuccess = { if (!it.isNullOrEmpty()) updated[id] = it },
                    onFailure = {
                        releases.value[id]?.let { old -> updated[id] = old }
                        if (failure == null || it is RateLimitedException) failure = it
                    },
                )
            }
            releases.value = updated
            _problem.value = failure?.let(::describeNetworkError)
            if (failure == null) settings.lastRefresh = System.currentTimeMillis()
        } finally {
            _refreshing.value = false
        }
    }

    /** Fetches releases now and returns the apps that have an update. For background checks. */
    suspend fun checkForUpdates(): List<AppEntry> {
        refreshJob?.join()
        fetchAll()
        installed.value = withContext(Dispatchers.IO) { readInstalled(catalog.value) }
        return buildEntries(catalog.value, releases.value, installed.value, tasks.value).filter { it.hasUpdate }
    }

    // ---- Installing ----

    /** Downloads and installs the latest release of [appId]. */
    fun install(appId: String) {
        if (jobs[appId]?.isActive == true) return
        val entry = entries.value.firstOrNull { it.app.id == appId } ?: return
        val release = entry.release?.takeIf { it.apkUrl != null } ?: return
        setTask(appId, Task.Queued)
        jobs[appId] = scope.launch {
            try {
                val sessionId = downloads.withPermit {
                    setTask(appId, Task.Downloading(null))
                    installer.downloadAndCommit(entry.app, release) { progress ->
                        tasks.update { m -> if (m[appId] is Task.Downloading) m + (appId to Task.Downloading(progress)) else m }
                    }
                }
                // The result may already have arrived; only move on from "downloading".
                tasks.update { m -> if (m[appId] is Task.Downloading) m + (appId to Task.Installing(sessionId)) else m }
            } catch (e: CancellationException) {
                tasks.update { it - appId }
                throw e
            } catch (e: Exception) {
                setTask(appId, Task.Failed(describeNetworkError(e)))
            } finally {
                jobs.remove(appId)
            }
        }
    }

    /** Updates every app with a newer release. The manager updates itself last. */
    fun updateAll() {
        val pending = entries.value.filter { it.hasUpdate && !it.busy }
        pending.filterNot { it.isSelf }.forEach { install(it.app.id) }
        if (pending.any { it.isSelf }) {
            val others = jobs.values.toList()
            scope.launch {
                others.joinAll()
                install(Catalog.SELF_ID)
            }
        }
    }

    /** Stops a download, or gives up on an install that's waiting for confirmation or stuck. */
    fun cancel(appId: String) {
        jobs[appId]?.cancel()
        when (val t = tasks.value[appId]) {
            is Task.AwaitingConfirmation -> installer.abandon(t.sessionId)
            is Task.Installing -> installer.abandon(t.sessionId)
            else -> Unit
        }
        tasks.update { it - appId }
        refreshInstalled()
    }

    /**
     * Android says session [sessionId] is over. Its result normally arrives at
     * [InstallResultReceiver] first; if it never does (a Play Protect check can get in the
     * way), this moves the app on, so it isn't left on "Installing…" for ever.
     */
    private fun onSessionFinished(sessionId: Int, success: Boolean) {
        scope.launch {
            delay(SESSION_RESULT_GRACE_MS)
            val appId = tasks.value.entries.firstOrNull { (_, t) ->
                (t as? Task.Installing)?.sessionId == sessionId || (t as? Task.AwaitingConfirmation)?.sessionId == sessionId
            }?.key ?: return@launch
            if (success) tasks.update { it - appId }
            else setTask(appId, Task.Failed("The install didn't finish. Try again."))
            refreshInstalled()
        }
    }

    /** An app was installed or updated: whatever was waiting on it is done. */
    private fun onPackageChanged(pkg: String) {
        val appId = catalog.value.firstOrNull { it.packageName == pkg }?.id ?: return
        tasks.update { m -> if (m[appId] is Task.Installing) m - appId else m }
        refreshInstalled()
    }

    fun dismissFailure(appId: String) {
        tasks.update { m -> if (m[appId] is Task.Failed) m - appId else m }
    }

    /** The next confirmation prompt that hasn't been shown yet. */
    fun nextConfirmation(): Pair<String, Intent>? = tasks.value.entries
        .firstOrNull { (_, t) -> t is Task.AwaitingConfirmation && !t.launched }
        ?.let { (id, t) -> id to (t as Task.AwaitingConfirmation).intent }

    fun markConfirmationShown(appId: String) {
        tasks.update { m ->
            val t = m[appId] as? Task.AwaitingConfirmation ?: return@update m
            m + (appId to t.copy(launched = true))
        }
    }

    /** Shows the confirmation prompt again, e.g. after the user dismissed it. */
    fun retryConfirmation(appId: String) {
        tasks.update { m ->
            val t = m[appId] as? Task.AwaitingConfirmation ?: return@update m
            m + (appId to t.copy(launched = false))
        }
    }

    internal fun onConfirmationNeeded(appId: String, sessionId: Int, intent: Intent) {
        setTask(appId, Task.AwaitingConfirmation(sessionId, intent, launched = false))
    }

    internal fun onInstallResult(appId: String, status: Int, message: String?) {
        if (status == PackageInstaller.STATUS_SUCCESS || status == PackageInstaller.STATUS_FAILURE_ABORTED) {
            tasks.update { it - appId }
        } else {
            setTask(appId, Task.Failed(Installer.describeFailure(status, message)))
        }
        refreshInstalled()
    }

    private fun setTask(appId: String, task: Task) = tasks.update { it + (appId to task) }

    private fun describeNetworkError(e: Throwable): String = when (e) {
        is RateLimitedException -> "GitHub's hourly limit for your network has been reached. Try again after " +
            DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(e.resetAtMillis)) + "."
        is UnknownHostException, is ConnectException, is SocketTimeoutException, is SSLException ->
            "Couldn't reach GitHub. Check your connection."
        is IOException -> e.message ?: "Something went wrong. Please try again."
        else -> "Something went wrong. Please try again."
    }

    private companion object {
        const val MIN_REFRESH_INTERVAL_MS = 10 * 60 * 1000L
        /** GitHub's largest page of releases, as [CatalogApp.releasesApi] asks for. */
        const val RELEASES_PER_PAGE = 100
        /** How many pages of releases to read at most for one app. */
        const val MAX_RELEASE_PAGES = 10
        /** How long to wait for a finished session's own result before going without it. */
        const val SESSION_RESULT_GRACE_MS = 3_000L
        const val MAX_PARALLEL_DOWNLOADS = 2
    }
}
