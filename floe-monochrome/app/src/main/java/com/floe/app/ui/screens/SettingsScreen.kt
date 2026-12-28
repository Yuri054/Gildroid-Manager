@file:OptIn(UnstableApi::class)
@file:kotlin.OptIn(coil.annotation.ExperimentalCoilApi::class)

package com.floe.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.Podcasts
import androidx.compose.material.icons.outlined.AllInclusive
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.LinearScale
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.runtime.key
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.floe.app.ui.theme.LocalFloeStyle
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import com.floe.app.ui.components.LocalBottomInset
import android.os.Build
import androidx.annotation.OptIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.automirrored.outlined.ManageSearch
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.SignalCellularAlt
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Lyrics
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.SdStorage
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material.icons.outlined.CodeOff
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import com.floe.app.ui.components.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.media3.common.util.UnstableApi
import coil.imageLoader
import com.floe.app.BuildConfig
import com.floe.app.data.BITRATES
import com.floe.app.data.CACHE_SIZES
import com.floe.app.data.ThemeMode
import com.floe.app.data.bitrateLabel
import com.floe.app.data.cacheLabel
import com.floe.app.data.CACHE_ALL
import com.floe.app.data.sizeLabel
import com.floe.app.ui.components.plural
import com.floe.app.ui.components.BackBar
import com.floe.app.ui.components.LocalFloe
import com.floe.app.ui.components.SettingsGroup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.material.icons.outlined.Download

@Composable
fun SettingsScreen() {
    val app = LocalFloe.current
    val nav = com.floe.app.ui.components.LocalNav.current
    val settings = app.settings
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    // New release notifications: Android 13 and later ask first.
    fun setReleaseAlerts(on: Boolean) {
        settings.setReleaseAlerts(on)
        com.floe.app.data.ReleaseWorker.reschedule(app)
    }
    fun setEpisodeAlerts(on: Boolean) {
        settings.setEpisodeAlerts(on)
        com.floe.app.data.ReleaseWorker.reschedule(app)
    }
    // Which switch asked for permission: true for new episodes, false for new releases.
    var askingForEpisodes by remember { mutableStateOf(false) }
    val askToNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (askingForEpisodes) setEpisodeAlerts(granted) else setReleaseAlerts(granted)
        if (!granted) app.say("Floe needs permission to send notifications for this")
    }
    fun needsAsking(on: Boolean) = on && android.os.Build.VERSION.SDK_INT >= 33 &&
        androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
    fun toggleReleaseAlerts(on: Boolean) {
        if (needsAsking(on)) { askingForEpisodes = false; askToNotify.launch(android.Manifest.permission.POST_NOTIFICATIONS) } else setReleaseAlerts(on)
    }
    fun toggleEpisodeAlerts(on: Boolean) {
        if (needsAsking(on)) { askingForEpisodes = true; askToNotify.launch(android.Manifest.permission.POST_NOTIFICATIONS) } else setEpisodeAlerts(on)
    }
    // Listening history to a file you pick, and back.
    val backup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val plays = app.plays.all()
                    val out = context.contentResolver.openOutputStream(uri, "wt") ?: error("Couldn't write the backup there.")
                    out.use { it.write(com.floe.app.data.PlayBackup.write(plays).toByteArray()) }
                    plays.size
                }
            }
                .onSuccess { app.say("Backed up ${plural(it, "listen")}") }
                .onFailure { app.say(it.message ?: "Couldn't back up your listening history.") }
        }
    }
    // A photo from the phone becomes the round picture at the top of the tabs.
    val pickPicture = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { com.floe.app.data.ProfilePicture.save(context, uri) } }
                .onSuccess { settings.setProfileStamp(System.currentTimeMillis()) }
                .onFailure { app.say(it.message ?: "Couldn't use that picture.") }
        }
    }
    val appTheme by app.themes.current.collectAsState()
    val importTheme = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
                        ?: error("Couldn't open that file.")
                    app.themes.import(text)
                }
            }
                .onSuccess { app.say("Now using ${it.name}") }
                .onFailure { app.say(it.message ?: "Couldn't use that theme.") }
        }
    }
    val exportTheme = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = com.floe.app.ui.theme.ThemeSpec.write(app.themes.current.value)
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val out = context.contentResolver.openOutputStream(uri, "wt") ?: error("Couldn't write the theme there.")
                    out.use { it.write(text.toByteArray()) }
                }
            }
                .onSuccess { app.say("Saved the theme") }
                .onFailure { app.say(it.message ?: "Couldn't save the theme.") }
        }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
                        ?: error("Couldn't open that file.")
                    app.plays.restore(com.floe.app.data.PlayBackup.read(text))
                }
            }
                .onSuccess { added -> app.say(if (added == 0) "Nothing new in that backup" else "Restored ${plural(added, "listen")}") }
                .onFailure { app.say(it.message ?: "Couldn't restore that backup.") }
        }
    }
    // Everything set up here, to one file you pick, and back: in this app or the other Floe app.
    val otherFloe = if (context.packageName == com.floe.app.data.SharedCache.MONOCHROME) "Floe" else "Floe Monochrome"
    val backupAll = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val out = context.contentResolver.openOutputStream(uri, "wt") ?: error("Couldn't write the backup there.")
                    out.use { com.floe.app.data.FloeBackup.export(app, it) }
                }
            }
                .onSuccess { app.say("Backed up your settings, ${plural(it.listens, "listen")} and ${plural(it.files, "file")}") }
                .onFailure { app.say(it.message ?: "Couldn't make the backup.") }
        }
    }
    var restoreFrom by remember { mutableStateOf<android.net.Uri?>(null) }
    val restoreAll = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) restoreFrom = uri
    }
    var restoring by remember { mutableStateOf(false) }
    val server by settings.server.collectAsState()
    val wifi by settings.wifiBitrate.collectAsState()
    val mobile by settings.mobileBitrate.collectAsState()
    val downloadKbps by settings.downloadBitrate.collectAsState()
    val downloadedSongs by app.downloads.songs.collectAsState()
    // Your liked songs, as the phone kept them, tell how big a song of yours is at each quality.
    val sample by androidx.compose.runtime.produceState(emptyList<com.floe.app.api.Song>()) {
        value = runCatching { withContext(com.floe.app.api.FromPhoneOnly) { app.api?.starred()?.songs.orEmpty() } }.getOrDefault(emptyList())
    }
    fun downloadLabel(kbps: Int): String {
        val seconds = sample.map { it.duration }.filter { it > 0 }.takeIf { it.isNotEmpty() }?.average() ?: 210.0
        val mb = if (kbps == 0) sample.map { it.size }.filter { it > 0 }.takeIf { it.isNotEmpty() }?.average()?.div(1_000_000.0)
        else kbps * seconds / 8_000.0
        val size = mb?.let { if (it >= 10) "about ${it.toInt()} MB a song" else "about ${"%.1f".format(it)} MB a song" } ?: "the server's own file size"
        return "${bitrateLabel(kbps)} · $size"
    }
    val cacheMb by settings.cacheMb.collectAsState()
    val scrobble by settings.scrobble.collectAsState()
    val autoplay by settings.autoplay.collectAsState()
    val connectReceive by settings.connectReceive.collectAsState()
    val theme by settings.themeMode.collectAsState()
    val dynamic by settings.dynamicColor.collectAsState()
    val geminiKey by settings.geminiKey.collectAsState()
    val saveCovers by settings.saveCovers.collectAsState()
    val coverProgress by app.covers.progress.collectAsState()
    val geminiModel by settings.geminiModel.collectAsState()
    val lyricsOnline by settings.lyricsOnline.collectAsState()
    val keepStats by settings.keepStats.collectAsState()
    val developer by settings.developer.collectAsState()
    val monochrome by settings.monochrome.collectAsState()
    val monochromeCache by settings.monochromeCache.collectAsState()
    val monochromeAccess by settings.monochromeAccess.collectAsState()
    val monochromeSessionUrl by settings.monochromeSessionUrl.collectAsState()
    var dialog by remember { mutableStateOf<String?>(null) }
    var used by remember { mutableLongStateOf(-1L) }
    var cacheChanged by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { used = withContext(Dispatchers.IO) { runCatching { app.musicCache.cacheSpace }.getOrDefault(0L) } }

    val sections = listOf(
        SettingsSection("Account", Icons.Outlined.AccountCircle, "Profile picture • Name • Sign out") {
            val stamp by settings.profileStamp.collectAsState()
            val pick = { pickPicture.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
            ListItem(
                headlineContent = { Text("Profile picture") },
                supportingContent = { Text(if (stamp > 0L) "Tap to choose another photo" else "Choose a photo for the circle at the top of Home, Search and Your library") },
                leadingContent = { com.floe.app.ui.components.Avatar(size = 48.dp, onClick = pick) },
                trailingContent = {
                    if (stamp > 0L) {
                        TextButton(onClick = {
                            com.floe.app.data.ProfilePicture.remove(context)
                            settings.setProfileStamp(0L)
                        }) { Text("Remove") }
                    }
                },
                modifier = Modifier.clickable(onClick = pick),
            )
            val chosen by settings.displayName.collectAsState()
            ListItem(
                headlineContent = { Text("Name") },
                supportingContent = { Text(chosen.ifEmpty { server?.user.orEmpty() } + if (chosen.isEmpty()) " (your server username)" else "") },
                leadingContent = { Icon(Icons.Outlined.Badge, contentDescription = null) },
                modifier = Modifier.clickable { dialog = "name" },
            )
            ListItem(
                headlineContent = { Text(server?.url.orEmpty()) },
                supportingContent = { Text("Signed in as ${server?.user.orEmpty()}") },
                leadingContent = { Icon(Icons.Outlined.Dns, contentDescription = null) },
            )
            ListItem(
                headlineContent = { Text("Sign out") },
                supportingContent = { Text("Stops the music and forgets the server, to sign in to another") },
                leadingContent = { Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null) },
                modifier = Modifier.clickable { dialog = "signout" },
            )
        },
        SettingsSection("Servers", Icons.Outlined.Dns, "Play from more than one server • Which comes first • Look again") {
            ServersSettings()
            ListItem(
                headlineContent = { Text("Look at the server again") },
                supportingContent = { Text("Checks again which playlists are really albums. Your renames, covers, likes, stats and saved songs stay") },
                modifier = Modifier.clickable {
                    // Only what Floe worked out from the server; nothing you made or chose.
                    app.getSharedPreferences("playlist_albums", android.content.Context.MODE_PRIVATE).edit().clear().apply()
                    app.say("Your library will look again next time it opens")
                },
            )
        },
        SettingsSection("Monochrome", Icons.Outlined.Public, "On or off • Access • Session server • Cache") {
            fun setMonochrome(on: Boolean) {
                settings.setMonochrome(on)
                // Monochrome's songs are kept as guests in playlists; switching it changes how
                // the API is put together, so screens should ask again.
                app.refreshApi()
                // Read the library while it's on, so search has it ready to hide what you own.
                if (on) scope.launch(Dispatchers.IO) { runCatching { app.serverLibrary() } }
                app.say(if (on) "Monochrome is on" else "Monochrome is off")
            }
            ListItem(
                headlineContent = { Text("Monochrome") },
                supportingContent = {
                    Text("Search and play music your server doesn't have, through Monochrome (monochrome.st). Music on your servers and Monochrome both shows and plays once, from whichever comes first under Servers (your servers, until you move Monochrome up). Albums you want, search beyond your server and full discographies are off while this is on. Sends your searches to Monochrome")
                },
                leadingContent = { Icon(Icons.Outlined.Public, contentDescription = null) },
                trailingContent = { com.floe.app.ui.components.FloeSwitch(monochrome, { setMonochrome(it) }) },
                modifier = Modifier.clickable { setMonochrome(!monochrome) },
            )
            if (monochrome) ListItem(
                headlineContent = { Text("Monochrome access") },
                supportingContent = {
                    Text(
                        if (monochromeAccess == "api") {
                            "Monochrome's API, with a session from your session server" +
                                (runCatching { java.net.URL(monochromeSessionUrl).host }.getOrNull()?.let { " ($it)" } ?: ": none set yet")
                        } else "The website's way: the same Cloudflare check as Monochrome's web player",
                    )
                },
                leadingContent = { Icon(Icons.Outlined.Key, contentDescription = null) },
                modifier = Modifier.clickable { dialog = "monochrome-access" },
            )
            if (monochrome && monochromeAccess == "api") ListItem(
                headlineContent = { Text("Session server") },
                supportingContent = {
                    Text(monochromeSessionUrl.ifBlank { "Not set. Your API key stays on your own server, which gives Floe sessions" })
                },
                leadingContent = { Icon(Icons.Outlined.Dns, contentDescription = null) },
                modifier = Modifier.clickable { dialog = "monochrome-server" },
            )
            if (monochrome) ListItem(
                headlineContent = { Text("Music from Monochrome") },
                supportingContent = { Text("Its catalog, streams and similar artists come from Monochrome. Open monochrome.st") },
                leadingContent = { Icon(Icons.Outlined.Info, contentDescription = null) },
                modifier = Modifier.clickable { runCatching { uriHandler.openUri("https://monochrome.st") } },
            )
            if (monochrome) ListItem(
                headlineContent = { Text("Monochrome cache") },
                supportingContent = {
                    Text("Keeps Monochrome albums and artists you've opened on the phone, with their covers, so their names, dates and pictures show again without the network. Save all covers also fetches them ahead")
                },
                leadingContent = { Icon(Icons.Outlined.SdStorage, contentDescription = null) },
                trailingContent = {
                    com.floe.app.ui.components.FloeSwitch(monochromeCache, { settings.setMonochromeCache(it) })
                },
                modifier = Modifier.clickable { settings.setMonochromeCache(!monochromeCache) },
            )
            if (monochrome) ListItem(
                headlineContent = { Text("Clear Monochrome cache") },
                supportingContent = { Text("Forgets the Monochrome albums, artists and song details kept on the phone") },
                leadingContent = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null) },
                modifier = Modifier.clickable {
                    com.floe.app.api.Monochrome.clearCache()
                    app.say("Monochrome cache cleared")
                },
            )
            // Songs, albums and artists you've said you're not interested in.
            val notSongs by com.floe.app.data.NotInterested.songs.collectAsState()
            val notAlbums by com.floe.app.data.NotInterested.albums.collectAsState()
            val notArtists by com.floe.app.data.NotInterested.artists.collectAsState()
            val notCount = notSongs.size / 2 + notAlbums.size / 2 + notArtists.size
            ListItem(
                headlineContent = { Text("Not interested") },
                supportingContent = {
                    Text(
                        if (notCount == 0) "Songs, albums and artists you mark Not interested stay out of radio, mixes and recommendations. None yet"
                        else "$notCount kept out of radio, mixes and recommendations. Tap to let Floe pick them again",
                    )
                },
                leadingContent = { Icon(Icons.Outlined.Block, contentDescription = null) },
                modifier = Modifier.clickable(enabled = notCount > 0) {
                    com.floe.app.data.NotInterested.clear()
                    app.say("Floe can pick everything again")
                },
            )
        },
        SettingsSection("Streaming", Icons.Outlined.Equalizer, "Wi-Fi, mobile and download quality • Report what you play • Play from other devices") {
            ListItem(
                headlineContent = { Text("Quality on Wi-Fi") },
                supportingContent = { Text(bitrateLabel(wifi)) },
                leadingContent = { Icon(Icons.Outlined.Wifi, contentDescription = null) },
                modifier = Modifier.clickable { dialog = "wifi" },
            )
            ListItem(
                headlineContent = { Text("Quality on mobile data") },
                supportingContent = { Text(bitrateLabel(mobile)) },
                leadingContent = { Icon(Icons.Outlined.SignalCellularAlt, contentDescription = null) },
                modifier = Modifier.clickable { dialog = "mobile" },
            )
            ListItem(
                headlineContent = { Text("Download quality") },
                supportingContent = {
                    Text(downloadLabel(downloadKbps) + if (downloadedSongs.isNotEmpty()) " • ${downloadedSongs.size} songs downloaded" else "")
                },
                leadingContent = { Icon(Icons.Outlined.Download, contentDescription = null) },
                modifier = Modifier.clickable { dialog = "download" },
            )
            ListItem(
                headlineContent = { Text("Report what you play") },
                supportingContent = { Text("For the server's play counts and Recently played, and Last.fm if it's set up there") },
                leadingContent = { Icon(Icons.Outlined.History, contentDescription = null) },
                trailingContent = { com.floe.app.ui.components.FloeSwitch(checked = scrobble, onCheckedChange = settings::setScrobble) },
                modifier = Modifier.clickable { settings.setScrobble(!scrobble) },
            )
            ListItem(
                headlineContent = { Text("Let other devices play here") },
                supportingContent = { Text("Floe on your other phones, computers and TVs can find this one on the Wi-Fi and play on it, when they're signed in to your server as you") },
                leadingContent = { Icon(com.floe.app.ui.components.FloeIcons.Devices, contentDescription = null) },
                trailingContent = { com.floe.app.ui.components.FloeSwitch(checked = connectReceive, onCheckedChange = settings::setConnectReceive) },
                modifier = Modifier.clickable { settings.setConnectReceive(!connectReceive) },
            )
        },
        SettingsSection("Playback", Icons.Outlined.PlayCircle, "Gapless playback • Crossfade • Volume levelling • Autoplay • Equalizer") {
            // As Spotify's Playback page: track transitions, then listening controls.
            SubHeading("Track transitions")
            val gapless by settings.gapless.collectAsState()
            ListItem(
                headlineContent = { Text("Gapless playback") },
                supportingContent = {
                    Text(
                        "Removes any gaps or pauses that may occur in between tracks. Songs your server converts come as Opus, " +
                            "and can't be skipped through until they've loaded" +
                            if (android.os.Build.VERSION.SDK_INT >= 29) "" else " (needs Android 10, so this phone still gets MP3)",
                    )
                },
                leadingContent = { Icon(Icons.Outlined.LinearScale, contentDescription = null) },
                trailingContent = { com.floe.app.ui.components.FloeSwitch(checked = gapless, onCheckedChange = settings::setGapless) },
                modifier = Modifier.clickable { settings.setGapless(!gapless) },
            )
            val crossfade by settings.crossfade.collectAsState()
            ListItem(
                headlineContent = { Text("Crossfade") },
                supportingContent = {
                    Column {
                        Text(
                            (if (crossfade == 0) "Off" else "$crossfade seconds") +
                                " • One song fades out as the next fades in. Songs in order on an album still run straight on, and so do ones your server converts to Opus",
                        )
                        androidx.compose.material3.Slider(
                            value = crossfade.toFloat(),
                            onValueChange = { settings.setCrossfade(Math.round(it)) },
                            valueRange = 0f..12f,
                            steps = 11,
                            modifier = Modifier.semantics { contentDescription = "Crossfade seconds" },
                        )
                    }
                },
                leadingContent = { Icon(Icons.Outlined.Tune, contentDescription = null) },
            )
            SubHeading("Listening controls")
            ListItem(
                headlineContent = { Text("Autoplay") },
                supportingContent = { Text("When an album, playlist or Liked songs ends, keep going with similar music") },
                leadingContent = { Icon(Icons.Outlined.AllInclusive, contentDescription = null) },
                trailingContent = { com.floe.app.ui.components.FloeSwitch(checked = autoplay, onCheckedChange = settings::setAutoplay) },
                modifier = Modifier.clickable { settings.setAutoplay(!autoplay) },
            )
            val loudness by settings.loudness.collectAsState()
            ListItem(
                headlineContent = { Text("Volume levelling") },
                supportingContent = { Text(com.floe.app.player.Loudness.of(loudness).label + " • Songs play at about the same loudness, where your files have ReplayGain tags") },
                leadingContent = { Icon(Icons.AutoMirrored.Outlined.VolumeUp, contentDescription = null) },
                modifier = Modifier.clickable { dialog = "loudness" },
            )
            val djVoice by settings.djVoice.collectAsState()
            ListItem(
                headlineContent = { Text("DJ's voice") },
                supportingContent = { Text("The DJ, on Home, says what's coming between sets, in your phone's own voice. With a Gemini key, Gemini writes what it says, and is sent the songs' names") },
                leadingContent = { Icon(Icons.Outlined.RecordVoiceOver, contentDescription = null) },
                trailingContent = { com.floe.app.ui.components.FloeSwitch(checked = djVoice, onCheckedChange = settings::setDjVoice) },
                modifier = Modifier.clickable { settings.setDjVoice(!djVoice) },
            )
            val eqOn by settings.eqOn.collectAsState()
            ListItem(
                headlineContent = { Text("Equalizer") },
                supportingContent = { Text(if (eqOn) "On" else "Off") },
                leadingContent = { Icon(Icons.Outlined.GraphicEq, contentDescription = null) },
                modifier = Modifier.clickable(onClick = nav::equalizer),
            )
        },
        SettingsSection("Look", Icons.Outlined.Style, "Theme • Colours • App icon • What shows • Player • Christmas") {
            SubHeading("Theme")
            ListItem(
                headlineContent = { Text("Theme") },
                supportingContent = { Text(appTheme.name) },
                leadingContent = { Icon(Icons.Outlined.Style, contentDescription = null) },
                modifier = Modifier.clickable { dialog = "app-theme" },
            )
            ListItem(
                headlineContent = { Text("Light or dark") },
                supportingContent = {
                    Text(
                        when {
                            appTheme.hasBothLooks -> theme.label
                            appTheme.dark != null -> "${appTheme.name} is dark only"
                            else -> "${appTheme.name} is light only"
                        },
                    )
                },
                leadingContent = { Icon(Icons.Outlined.DarkMode, contentDescription = null) },
                modifier = if (appTheme.hasBothLooks) Modifier.clickable { dialog = "theme" } else Modifier,
            )
            if (appTheme.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                ListItem(
                    headlineContent = { Text("Colours from your wallpaper") },
                    leadingContent = { Icon(Icons.Outlined.Palette, contentDescription = null) },
                    trailingContent = { com.floe.app.ui.components.FloeSwitch(checked = dynamic, onCheckedChange = settings::setDynamicColor) },
                    modifier = Modifier.clickable { settings.setDynamicColor(!dynamic) },
                )
            }
            // A theme with a green accent (Encore) can wear Floe's ice blue instead, the logo's colour.
            val greenTheme = remember(appTheme) {
                listOf(true, false).any { d -> appTheme.look(d)["primary"]?.let { com.floe.app.ui.theme.isGreen(it) } == true }
            }
            if (greenTheme) {
                val accent by settings.accent.collectAsState()
                ListItem(
                    headlineContent = { Text("Accent colour") },
                    supportingContent = {
                        Column {
                            Text("${appTheme.name}'s green, or the blue of one of Floe's logos")
                            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                listOf(
                                    Triple("theme", "Green", appTheme.look(true)["primary"] ?: 0xFF1ED760),
                                    Triple("snow", "Snow", com.floe.app.ui.theme.FLOE_BLUE),
                                    Triple("polar", "Polar", com.floe.app.ui.theme.POLAR_BLUE),
                                ).forEach { (id, name, colour) ->
                                    ChoiceSwatch(name, accent == id, onClick = { settings.setAccent(id) }) {
                                        Box(Modifier.fillMaxSize().background(Color(colour), androidx.compose.foundation.shape.CircleShape))
                                    }
                                }
                            }
                        }
                    },
                    leadingContent = { Icon(Icons.Outlined.Palette, contentDescription = null) },
                )
            }
            // The launcher icon: Monochrome (the first), Snow or Polar night.
            val appIcon by settings.appIcon.collectAsState()
            ListItem(
                headlineContent = { Text("App icon") },
                supportingContent = {
                    Column {
                        Text("Your home screen may take a moment to show the new one")
                        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            listOf(
                                Triple("mono", "Monochrome", 0xFF6E747B to com.floe.app.R.drawable.ic_launcher_foreground_mono),
                                Triple("snow", "Snow", 0xFF3FA9F5 to com.floe.app.R.drawable.ic_launcher_foreground),
                                Triple("polar", "Polar night", 0xFF111418 to com.floe.app.R.drawable.ic_launcher_foreground_polar),
                            ).forEach { (id, name, look) ->
                                ChoiceSwatch(name, appIcon == id, onClick = { settings.setAppIcon(id) }) {
                                    Box(Modifier.fillMaxSize().background(Color(look.first), androidx.compose.foundation.shape.CircleShape)) {
                                        androidx.compose.foundation.Image(
                                            androidx.compose.ui.res.painterResource(look.second), contentDescription = null,
                                            modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = 1.5f; scaleY = 1.5f },
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
                leadingContent = { Icon(Icons.Outlined.Palette, contentDescription = null) },
            )
            ListItem(
                headlineContent = { Text("Import a theme") },
                supportingContent = { Text("Use a Floe theme file") },
                leadingContent = { Icon(Icons.Outlined.FileOpen, contentDescription = null) },
                modifier = Modifier.clickable { importTheme.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
            )
            ListItem(
                headlineContent = { Text("Export this theme") },
                supportingContent = { Text("Save ${appTheme.name} as a file, to share or to make your own from") },
                leadingContent = { Icon(Icons.Outlined.IosShare, contentDescription = null) },
                modifier = Modifier.clickable { exportTheme.launch("${appTheme.id}.json") },
            )
            SubHeading("What shows")
            val daylistOn by settings.daylist.collectAsState()
            ListItem(
                headlineContent = { Text("Daylist on Home") },
                supportingContent = { Text("A mix for this time of day, and mixes of the artists you play then, from your listening history") },
                leadingContent = { Icon(Icons.Outlined.WbSunny, contentDescription = null) },
                trailingContent = { com.floe.app.ui.components.FloeSwitch(checked = daylistOn, onCheckedChange = settings::setDaylist) },
                modifier = Modifier.clickable { settings.setDaylist(!daylistOn) },
            )
            val homeHighlight by settings.homeHighlight.collectAsState()
            ListItem(
                headlineContent = { Text("Highlight what's playing on Home") },
                supportingContent = { Text("Colour the album, playlist or artist that's playing in the accent on Home. Spotify's Home doesn't; Your Library and song lists always show it") },
                leadingContent = { Icon(Icons.Outlined.Palette, contentDescription = null) },
                trailingContent = { com.floe.app.ui.components.FloeSwitch(checked = homeHighlight, onCheckedChange = settings::setHomeHighlight) },
                modifier = Modifier.clickable { settings.setHomeHighlight(!homeHighlight) },
            )
            val extraDetails by settings.extraDetails.collectAsState()
            ListItem(
                headlineContent = { Text("Extra details") },
                supportingContent = { Text("Song lengths on every theme, the genre on album pages, and a song's format, plays and more in its menu") },
                leadingContent = { Icon(Icons.Outlined.Info, contentDescription = null) },
                trailingContent = { com.floe.app.ui.components.FloeSwitch(checked = extraDetails, onCheckedChange = settings::setExtraDetails) },
                modifier = Modifier.clickable { settings.setExtraDetails(!extraDetails) },
            )
            SubHeading("Player")
            val canvas by settings.canvas.collectAsState()
            ListItem(
                headlineContent = { Text("Background videos") },
                supportingContent = { Text("Loop a song's video behind the player, where you've added one from its menu or its album's") },
                leadingContent = { Icon(Icons.Outlined.Movie, contentDescription = null) },
                trailingContent = { com.floe.app.ui.components.FloeSwitch(checked = canvas, onCheckedChange = settings::setCanvas) },
                modifier = Modifier.clickable { settings.setCanvas(!canvas) },
            )
            SubHeading("Seasonal")
            val christmas by settings.christmas.collectAsState()
            ListItem(
                headlineContent = { Text("Christmas") },
                supportingContent = { Text("Snow drifts down over Floe and fairy lights twinkle along the top") },
                leadingContent = { Icon(Icons.Outlined.AutoAwesome, contentDescription = null) },
                trailingContent = { com.floe.app.ui.components.FloeSwitch(checked = christmas, onCheckedChange = settings::setChristmas) },
                modifier = Modifier.clickable { settings.setChristmas(!christmas) },
            )
        },
        SettingsSection("Lyrics", Icons.Outlined.Lyrics, "Find lyrics online • Search by lyrics") {
            ListItem(
                headlineContent = { Text("Find lyrics online") },
                supportingContent = { Text("When the server has no timed lyrics, look on LRCLIB (and lyrics.ovh for words without times). Sends the song's artist, title, album and length") },
                leadingContent = { Icon(Icons.Outlined.Lyrics, contentDescription = null) },
                trailingContent = { com.floe.app.ui.components.FloeSwitch(checked = lyricsOnline, onCheckedChange = settings::setLyricsOnline) },
                modifier = Modifier.clickable { settings.setLyricsOnline(!lyricsOnline) },
            )
            // Lyrics gathered onto the phone, so Search can find songs by their words.
            val indexed by app.lyricsIndex.count.collectAsState()
            val collecting by app.lyricsIndex.progress.collectAsState()
            ListItem(
                headlineContent = { Text("Search by lyrics") },
                supportingContent = {
                    Text(
                        when {
                            collecting.running && collecting.total == 0 -> "Listing your songs…"
                            collecting.running -> "Collecting lyrics: ${collecting.done} of ${collecting.total} songs looked at. Tap to stop"
                            indexed > 0 -> "${plural(indexed, "song")} searchable by their words. Tap to look for more"
                            else -> "Collect your songs' lyrics onto this phone so Search finds songs by their words. Songs you open the lyrics of are added as you go"
                        },
                    )
                },
                leadingContent = { Icon(Icons.AutoMirrored.Outlined.ManageSearch, contentDescription = null) },
                trailingContent = {
                    if (collecting.running) {
                        androidx.compose.material3.CircularProgressIndicator(
                            progress = { if (collecting.total > 0) collecting.done / collecting.total.toFloat() else 0f },
                            modifier = Modifier.size(24.dp), strokeWidth = 3.dp,
                        )
                    } else if (indexed > 0) {
                        TextButton(onClick = { scope.launch { app.lyricsIndex.clear() } }) { Text("Clear") }
                    }
                },
                modifier = Modifier.clickable { if (collecting.running) app.lyricsIndex.stop() else app.lyricsIndex.collect() },
            )
        },
        SettingsSection("Sharing", Icons.Outlined.Share, "Share as • Public address") {
            val method by settings.shareMethod.collectAsState()
            val public by settings.publicAddress.collectAsState()
            ListItem(
                headlineContent = { Text("Share as") },
                supportingContent = { Text("${method.label}: ${method.about}") },
                leadingContent = { Icon(Icons.Outlined.Share, contentDescription = null) },
                modifier = Modifier.clickable { dialog = "share-method" },
            )
            ListItem(
                headlineContent = { Text("Public address") },
                supportingContent = {
                    Text(
                        if (public.isBlank()) "Not set: links from your server use the address Floe signs in with, which only works for people who can reach it. With Tailscale, run \"tailscale funnel 4533\" on the server and put its https://….ts.net address here"
                        else "$public. Links from your server open here"
                    )
                },
                leadingContent = { Icon(Icons.Outlined.Public, contentDescription = null) },
                modifier = Modifier.clickable { dialog = "public-address" },
            )
            if (public.isNotBlank()) ListItem(
                headlineContent = { Text("Check the public address") },
                supportingContent = { Text("Asks it for your server, as someone else would") },
                leadingContent = { Icon(Icons.Outlined.NetworkCheck, contentDescription = null) },
                modifier = Modifier.clickable {
                    scope.launch { app.say(checkPublicAddress(public)) }
                },
            )
        },
        SettingsSection("Beyond your server", Icons.Outlined.Public, "Search beyond your server • New release notifications • Full discographies • Online play counts • Deezer previews • Free audiobooks • Podcasts") {
            SubHeading("Search")
            val world by settings.searchWorld.collectAsState()
            ListItem(
                headlineContent = { Text("Music beyond your server") },
                supportingContent = {
                    Text(
                        if (monochrome) "Off while Monochrome is on. Turn Monochrome off in Settings › Monochrome to use it again"
                        else "Search also shows popular songs and artists your server doesn't have, from Deezer (MusicBrainz if it's down), to open in Spotify. Sends what you search for to them",
                    )
                },
                leadingContent = { Icon(Icons.Outlined.Public, contentDescription = null) },
                trailingContent = {
                    com.floe.app.ui.components.FloeSwitch(
                        checked = world && !monochrome,
                        onCheckedChange = if (monochrome) null else settings::setSearchWorld,
                        enabled = !monochrome,
                    )
                },
                modifier = Modifier.clickable(enabled = !monochrome) { if (!monochrome) settings.setSearchWorld(!world) },
            )
            SubHeading("What's New")
            val releaseAlerts by settings.releaseAlerts.collectAsState()
            ListItem(
                headlineContent = { Text("New release notifications") },
                supportingContent = {
                    Text(
                        if (monochrome) "Once a day, Floe looks for new releases from the artists you follow and tells you about them. Monochrome is on: only releases already on your server are looked at"
                        else "Once a day, Floe looks for new releases from the artists you follow and tells you about them. Needs Music beyond your server for ones your server doesn't have; sends the artists' names to Deezer",
                    )
                },
                leadingContent = { Icon(Icons.Outlined.NotificationsNone, contentDescription = null) },
                trailingContent = { com.floe.app.ui.components.FloeSwitch(checked = releaseAlerts, onCheckedChange = ::toggleReleaseAlerts) },
                modifier = Modifier.clickable { toggleReleaseAlerts(!releaseAlerts) },
            )
            SubHeading("Audiobooks")
            val audiobooks by settings.audiobooks.collectAsState()
            ListItem(
                headlineContent = { Text("Free audiobooks") },
                supportingContent = { Text("An Audiobooks chip on Home and Audiobooks in Search: public-domain recordings by LibriVox volunteers, streamed from the Internet Archive. Floe remembers where you stopped in each; they stay out of your stats. Sends what you search for to the Internet Archive") },
                leadingContent = { Icon(Icons.AutoMirrored.Outlined.MenuBook, contentDescription = null) },
                trailingContent = { com.floe.app.ui.components.FloeSwitch(checked = audiobooks, onCheckedChange = settings::setAudiobooks) },
                modifier = Modifier.clickable { settings.setAudiobooks(!audiobooks) },
            )
            SubHeading("Podcasts")
            val podcasts by settings.podcasts.collectAsState()
            ListItem(
                headlineContent = { Text("Podcasts") },
                supportingContent = { Text("A Podcasts chip on Home, Podcasts in Search and the shows you follow in Your Library. Shows come from Apple Podcasts' directory and play straight from their own feeds. Sends what you search for to Apple") },
                leadingContent = { Icon(Icons.Outlined.Podcasts, contentDescription = null) },
                trailingContent = { com.floe.app.ui.components.FloeSwitch(checked = podcasts, onCheckedChange = { settings.setPodcasts(it); com.floe.app.data.ReleaseWorker.reschedule(app) }) },
                modifier = Modifier.clickable { settings.setPodcasts(!podcasts); com.floe.app.data.ReleaseWorker.reschedule(app) },
            )
            if (podcasts) {
                val episodeAlerts by settings.episodeAlerts.collectAsState()
                ListItem(
                    headlineContent = { Text("New episode notifications") },
                    supportingContent = { Text("Once a day, Floe checks the shows you follow and tells you about new episodes") },
                    leadingContent = { Icon(Icons.Outlined.NotificationsNone, contentDescription = null) },
                    trailingContent = { com.floe.app.ui.components.FloeSwitch(checked = episodeAlerts, onCheckedChange = ::toggleEpisodeAlerts) },
                    modifier = Modifier.clickable { toggleEpisodeAlerts(!episodeAlerts) },
                )
            }
            SubHeading("Artist pages")
            val discography by settings.worldDiscography.collectAsState()
            ListItem(
                headlineContent = { Text("Full discographies") },
                supportingContent = {
                    Text(
                        if (monochrome) "Off while Monochrome is on. Its releases appear in search and on its own artist pages"
                        else "Artist pages also show, greyed, the releases your server doesn't have, from Deezer. Tap one to preview its songs, find it on Bandcamp, or add it to Albums you want on Home. Sends the artist's name to Deezer",
                    )
                },
                leadingContent = { Icon(Icons.Outlined.LibraryMusic, contentDescription = null) },
                trailingContent = {
                    com.floe.app.ui.components.FloeSwitch(
                        checked = discography && !monochrome,
                        onCheckedChange = if (monochrome) null else settings::setWorldDiscography,
                        enabled = !monochrome,
                    )
                },
                modifier = Modifier.clickable(enabled = !monochrome) { if (!monochrome) settings.setWorldDiscography(!discography) },
            )
            val globalCounts by settings.globalCounts.collectAsState()
            val lastfmKey by settings.lastfmKey.collectAsState()
            ListItem(
                headlineContent = { Text("Use online play counts") },
                supportingContent = {
                    Text(
                        if (globalCounts) "On: artist pages show how often songs are played around the world, most played first. Counts are Spotify's, from kworb.net. Sends the artist's name to MusicBrainz to find them there, and to ListenBrainz, Deezer or Last.fm (with a key) for artists it doesn't have, some with song titles"
                        else "Off: only your own plays are shown, and nothing is sent"
                    )
                },
                leadingContent = { Icon(Icons.Outlined.Public, contentDescription = null) },
                trailingContent = { com.floe.app.ui.components.FloeSwitch(checked = globalCounts, onCheckedChange = settings::setGlobalCounts) },
                modifier = Modifier.clickable { settings.setGlobalCounts(!globalCounts) },
            )
            if (globalCounts) ListItem(
                headlineContent = { Text("Last.fm API key") },
                supportingContent = { Text(if (lastfmKey.isBlank()) "Not set. Optional: play counts for artists too small for Spotify's lists. It needs Last.fm Pro" else "Set (ends ${lastfmKey.takeLast(4)})") },
                modifier = Modifier.clickable { dialog = "lastfm-key" },
            )
            val listenBrainzToken by settings.listenBrainzToken.collectAsState()
            if (globalCounts) ListItem(
                headlineContent = { Text("ListenBrainz token") },
                supportingContent = { Text(if (listenBrainzToken.isBlank()) "Not set. Optional and free: play counts for artists too small for Spotify's lists" else "Set (ends ${listenBrainzToken.takeLast(4)})") },
                modifier = Modifier.clickable { dialog = "listenbrainz-token" },
            )
            SubHeading("Previews")
            val deezerPreviews by settings.deezerPreviews.collectAsState()
            ListItem(
                headlineContent = { Text("Deezer previews") },
                supportingContent = { Text("Previews and Discover something new play Deezer's 30-second clip where it has the same song, which may start faster. Others still come from your server. Sends the songs' artists and titles to Deezer") },
                leadingContent = { Icon(Icons.Outlined.Public, contentDescription = null) },
                trailingContent = { com.floe.app.ui.components.FloeSwitch(deezerPreviews, settings::setDeezerPreviews) },
                modifier = Modifier.clickable { settings.setDeezerPreviews(!deezerPreviews) },
            )
        },
        SettingsSection("Sync", Icons.Outlined.Sync, "Pick up where you left off • The same Floe on all your devices") {
            val handOver by settings.handOver.collectAsState()
            ListItem(
                headlineContent = { Text("Pick up where you left off") },
                supportingContent = { Text("Keeps what's playing on your server, and offers to carry on with what another device was playing") },
                leadingContent = { Icon(com.floe.app.ui.components.FloeIcons.Devices, contentDescription = null) },
                trailingContent = { com.floe.app.ui.components.FloeSwitch(checked = handOver, onCheckedChange = settings::setHandOver) },
                modifier = Modifier.clickable { settings.setHandOver(!handOver) },
            )
            val sync by settings.sync.collectAsState()
            val syncStatus by app.sync.status.collectAsState()
            fun toggleSync(on: Boolean) { settings.setSync(on); if (on) app.sync.start() }
            ListItem(
                headlineContent = { Text("Sync your devices") },
                supportingContent = {
                    Text(
                        "Pins, custom order, hidden albums, themes, likes kept on the phone, playlist folders, podcasts and audiobooks, through your own server. " +
                            "Turn it on in Floe on each device" +
                            when {
                                !sync -> ""
                                syncStatus.running -> ". Syncing…"
                                syncStatus.problem != null -> ". Couldn't sync: ${syncStatus.problem}"
                                syncStatus.at > 0 -> ". Last synced " + android.text.format.DateUtils.getRelativeTimeSpanString(syncStatus.at).toString().lowercase()
                                else -> ""
                            },
                    )
                },
                leadingContent = { Icon(Icons.Outlined.Sync, contentDescription = null) },
                trailingContent = { com.floe.app.ui.components.FloeSwitch(checked = sync, onCheckedChange = ::toggleSync) },
                modifier = Modifier.clickable { toggleSync(!sync) },
            )
            if (sync) {
                val syncHistory by settings.syncHistory.collectAsState()
                ListItem(
                    headlineContent = { Text("Listening history too") },
                    supportingContent = { Text("The last year or so of listens, so Your stats and Floe Rewind count every device. Clearing it on one clears it on all") },
                    leadingContent = { Icon(Icons.Outlined.History, contentDescription = null) },
                    trailingContent = { com.floe.app.ui.components.FloeSwitch(checked = syncHistory, onCheckedChange = settings::setSyncHistory) },
                    modifier = Modifier.clickable { settings.setSyncHistory(!syncHistory) },
                )
                ListItem(
                    headlineContent = { Text("Sync now") },
                    leadingContent = { Icon(Icons.Outlined.Refresh, contentDescription = null) },
                    modifier = Modifier.clickable(enabled = !syncStatus.running) { app.sync.start() },
                )
                ListItem(
                    headlineContent = { Text("Take it off the server") },
                    supportingContent = { Text("Turns syncing off here and removes what's synced from your server. Your devices keep what they have. Turn syncing off on the others too, or they'll put it back") },
                    leadingContent = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null) },
                    modifier = Modifier.clickable {
                        settings.setSync(false)
                        app.scope.launch {
                            runCatching { app.sync.removeFromServer() }
                                .onSuccess { app.say("Removed from your server") }
                                .onFailure { app.say(it.message ?: "Couldn't remove it") }
                        }
                    },
                )
            }
        },
        SettingsSection("Backup", Icons.Outlined.Backup, "Back up everything • Restore here or in $otherFloe") {
            ListItem(
                headlineContent = { Text("Back up everything") },
                supportingContent = { Text("Your sign-in, every setting, your listening history, likes and playlists kept on the phone, themes, covers and background videos you picked, in one file. Restore it on another phone, or in $otherFloe to move to it") },
                leadingContent = { Icon(Icons.Outlined.Backup, contentDescription = null) },
                modifier = Modifier.clickable(enabled = !restoring) { backupAll.launch(com.floe.app.data.FloeBackup.fileName(context)) },
            )
            ListItem(
                headlineContent = { Text(if (restoring) "Restoring…" else "Restore a backup") },
                supportingContent = { Text("From this app or $otherFloe. Replaces the settings here, adds the listens that aren't here yet, and starts again. Downloaded songs are copied from $otherFloe if it has them, or download again") },
                leadingContent = { Icon(Icons.Outlined.Restore, contentDescription = null) },
                modifier = Modifier.clickable(enabled = !restoring) { restoreAll.launch(arrayOf("application/zip", "application/octet-stream", "application/x-zip-compressed")) },
            )
        },
        SettingsSection("Stats", Icons.Outlined.Insights, "Keep stats • Back up and restore • Your collection") {
            SubHeading("Your listening")
            ListItem(
                headlineContent = { Text("Keep listening stats") },
                supportingContent = { Text("A log of what you play, kept only on this phone, for Your stats and Floe Rewind") },
                leadingContent = { Icon(Icons.Outlined.Insights, contentDescription = null) },
                trailingContent = { com.floe.app.ui.components.FloeSwitch(checked = keepStats, onCheckedChange = settings::setKeepStats) },
                modifier = Modifier.clickable { settings.setKeepStats(!keepStats) },
            )
            ListItem(
                headlineContent = { Text("Back up listening history") },
                supportingContent = { Text("Saves every listen to a file you choose, to keep or move to another phone") },
                leadingContent = { Icon(Icons.Outlined.Backup, contentDescription = null) },
                modifier = Modifier.clickable { backup.launch("Floe listening history ${java.time.LocalDate.now()}.json") },
            )
            ListItem(
                headlineContent = { Text("Restore listening history") },
                supportingContent = { Text("Adds the listens from a backup that aren't here yet") },
                leadingContent = { Icon(Icons.Outlined.Restore, contentDescription = null) },
                modifier = Modifier.clickable { restore.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
            )
            ListItem(
                headlineContent = { Text("Clear listening history") },
                supportingContent = { Text("Empties Your stats and every Floe Rewind") },
                leadingContent = { Icon(Icons.Outlined.DeleteSweep, contentDescription = null) },
                modifier = Modifier.clickable { dialog = "clear-stats" },
            )
            SubHeading("Your server")
            ListItem(
                headlineContent = { Text("Your collection") },
                supportingContent = { Text("What's on your server: how much, how it grew over time, when it's from, genres, formats and record holders") },
                leadingContent = { Icon(Icons.Outlined.BarChart, contentDescription = null) },
                modifier = Modifier.clickable { nav.collection() },
            )
        },
        SettingsSection("Vibe mix", Icons.Outlined.AutoAwesome, "Gemini API key • Model") {
            ListItem(
                headlineContent = { Text("Gemini API key") },
                supportingContent = {
                    Text(if (geminiKey.isBlank()) "Not set. Add your own key to make mixes from a described vibe and to translate lyrics" else "Set (ends ${geminiKey.takeLast(4)})")
                },
                leadingContent = { Icon(Icons.Outlined.AutoAwesome, contentDescription = null) },
                modifier = Modifier.clickable { dialog = "gemini-key" },
            )
            if (geminiKey.isNotBlank()) {
                ListItem(
                    headlineContent = { Text("Gemini model") },
                    supportingContent = { Text(geminiModel) },
                    modifier = Modifier.clickable { dialog = "gemini-model" },
                )
            }
            Text(
                "To make a mix, your song titles, artists, albums and genres, and the vibe you describe, are sent to Google's Gemini API under your key. The key stays on this phone.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        },
        SettingsSection("Genres", Icons.Outlined.Sell, "Floe genres") {
            // Floe's own genres: kept only on the phone, shown in place of the tags' while on.
            val floeGenres by settings.floeGenres.collectAsState()
            val genreVersion by com.floe.app.api.FloeGenres.version.collectAsState()
            val tagging by app.genreTagger.progress.collectAsState()
            val geminiSet = settings.geminiKey.collectAsState().value.isNotBlank()
            val (known, tagged) = remember(genreVersion) { com.floe.app.api.FloeGenres.count to com.floe.app.api.FloeGenres.tagged }
            ListItem(
                headlineContent = { Text("Floe genres") },
                supportingContent = {
                    Text(
                        "Genres for your albums from what Last.fm and Deezer say, sorted by Gemini onto one list, shown in place of your tags. " +
                            "Only on this phone: your server and files are never changed, and turning this off puts every genre back as tagged"
                    )
                },
                leadingContent = { Icon(Icons.Outlined.Sell, contentDescription = null) },
                trailingContent = {
                    com.floe.app.ui.components.FloeSwitch(floeGenres, { on ->
                        settings.setFloeGenres(on)
                        app.refreshApi()
                        app.say(if (on) "Floe genres on" else "Genres are as your tags give them again")
                    })
                },
                modifier = Modifier.clickable {
                    val on = !floeGenres
                    settings.setFloeGenres(on)
                    app.refreshApi()
                    app.say(if (on) "Floe genres on" else "Genres are as your tags give them again")
                },
            )
            if (floeGenres) {
                val step = tagging
                ListItem(
                    headlineContent = { Text(if (step != null) "Stop" else if (known == 0) "Set genres for my albums" else "Set genres for new albums") },
                    supportingContent = {
                        Text(
                            when {
                                step != null -> "${step.step}" + (if (step.total > 0) ": ${step.done} of ${step.total}" else if (step.done > 0) ": ${step.done}" else "")
                                !geminiSet -> "Needs your Gemini API key (under Vibe mix). Only artists' and albums' names are sent"
                                known == 0 -> "Looks up every album. Only artists' and albums' names are sent, to Last.fm, Deezer and Gemini"
                                else -> "$tagged of $known albums have a Floe genre"
                            },
                        )
                    },
                    leadingContent = {
                        if (step != null) androidx.compose.material3.CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Outlined.AutoAwesome, contentDescription = null)
                    },
                    modifier = Modifier.clickable(enabled = step != null || geminiSet) {
                        if (step != null) app.genreTagger.stop() else app.genreTagger.start()
                    },
                )
                if (known > 0 && step == null) ListItem(
                    headlineContent = { Text("Set every album's genre again") },
                    supportingContent = { Text("Looks them all up afresh. Genres you set by hand are redone too") },
                    leadingContent = { Icon(Icons.Outlined.Refresh, contentDescription = null) },
                    modifier = Modifier.clickable(enabled = geminiSet) { app.genreTagger.start(again = true) },
                )
            }
            if (known > 0) ListItem(
                headlineContent = { Text("Remove Floe genres") },
                supportingContent = { Text("Deletes every genre Floe set, from this phone. Your tags were never changed") },
                leadingContent = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null) },
                modifier = Modifier.clickable {
                    app.genreTagger.stop()
                    com.floe.app.api.FloeGenres.removeAll()
                    app.refreshApi()
                    app.say("Floe genres removed")
                },
            )
        },
        SettingsSection("Storage", Icons.Outlined.SdStorage, "Space used • Downloads • Automatic downloads • Cache limit • Save all covers") {
            StorageManager()
            val autoDownload by settings.autoDownload.collectAsState()
            fun toggleAutoDownload(on: Boolean) {
                settings.setAutoDownload(on)
                com.floe.app.data.ReleaseWorker.reschedule(app)
                if (on) app.scope.launch { runCatching { app.autoDownloads.run() } }
            }
            ListItem(
                headlineContent = { Text("Automatic downloads") },
                supportingContent = { Text("Fetches what's new in the playlists and Liked songs you've downloaded, and the newest episodes of the podcasts you choose on their pages, when Floe opens and once a day") },
                leadingContent = { Icon(Icons.Outlined.Download, contentDescription = null) },
                trailingContent = { com.floe.app.ui.components.FloeSwitch(checked = autoDownload, onCheckedChange = ::toggleAutoDownload) },
                modifier = Modifier.clickable { toggleAutoDownload(!autoDownload) },
            )
            if (autoDownload) {
                val autoMobile by settings.autoDownloadMobile.collectAsState()
                ListItem(
                    headlineContent = { Text("On mobile data too") },
                    leadingContent = { Icon(Icons.Outlined.SignalCellularAlt, contentDescription = null) },
                    trailingContent = { com.floe.app.ui.components.FloeSwitch(checked = autoMobile, onCheckedChange = settings::setAutoDownloadMobile) },
                    modifier = Modifier.clickable { settings.setAutoDownloadMobile(!autoMobile) },
                )
            }
            ListItem(
                headlineContent = { Text("Save all covers") },
                supportingContent = {
                    val p = coverProgress
                    Text(
                        when {
                            p?.problem != null -> p.problem
                            p != null && p.running && p.total == 0 -> "Listing your albums…"
                            p != null && p.running -> "Saving covers… ${p.done} of ${p.total}"
                            p != null && p.total > 0 -> "All ${p.total - p.failed} saved" +
                                (if (p.fetched > 0) ", ${p.fetched} new" else "") +
                                (if (p.failed > 0) ". ${p.failed} couldn't be fetched" else "")
                            else -> "Fetches every album and artist cover ahead, including Monochrome's when its cache is on, so they show at once and offline. Checks for new ones when Floe starts on Wi-Fi"
                        },
                    )
                },
                leadingContent = { Icon(Icons.Outlined.Image, contentDescription = null) },
                trailingContent = {
                    com.floe.app.ui.components.FloeSwitch(checked = saveCovers, onCheckedChange = { on ->
                        settings.setSaveCovers(on)
                        if (on) app.covers.start() else app.covers.stop()
                    })
                },
                modifier = Modifier.clickable {
                    settings.setSaveCovers(!saveCovers)
                    if (!saveCovers) app.covers.start() else app.covers.stop()
                },
            )
            if (coverProgress?.running == true && (coverProgress?.total ?: 0) > 0) {
                val p = coverProgress!!
                LinearProgressIndicator(
                    progress = { p.done.toFloat() / p.total },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            val shown by com.floe.app.data.CoverSources.counts.collectAsState()
            if (shown.memory + shown.phone + shown.downloaded > 0) {
                Text(
                    "Since Floe opened: ${shown.phone} covers from the phone, ${shown.downloaded} downloaded" +
                        (if (shown.memory > 0) ", ${shown.memory} already showing" else ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 72.dp, end = 16.dp, bottom = 8.dp),
                )
            }
        },
        SettingsSection("About", Icons.Outlined.Info, "Floe ${BuildConfig.VERSION_NAME} • Build ${BuildConfig.COMMIT}") {
            // Seven taps on the version open Developer options, as on Android itself.
            var taps by remember { mutableStateOf(0) }
            ListItem(
                headlineContent = { Text("Floe ${BuildConfig.VERSION_NAME}") },
                supportingContent = { Text("A music player for Navidrome and Subsonic servers. Part of the Gildroid family. Build ${BuildConfig.COMMIT}") },
                leadingContent = { Icon(Icons.Outlined.Info, contentDescription = null) },
                modifier = Modifier.clickable(interactionSource = null, indication = null) {
                    if (developer) { app.say("Developer options are already on"); return@clickable }
                    taps++
                    when {
                        taps >= 7 -> { settings.setDeveloper(true); app.say("Developer options are on") }
                        taps >= 4 -> app.say("${7 - taps} more to go")
                    }
                },
            )
        },
    ) + listOfNotNull(
        if (!developer) null else SettingsSection("Developer options", Icons.Outlined.Code, "Premium tab") {
            val premiumTab by settings.premiumTab.collectAsState()
            ListItem(
                headlineContent = { Text("Premium tab") },
                supportingContent = { Text("A joke: a Premium tab of absurdly priced plans and deals. Nothing is sold and nothing is sent") },
                leadingContent = { Icon(Icons.Outlined.Style, contentDescription = null) },
                trailingContent = { com.floe.app.ui.components.FloeSwitch(premiumTab, settings::setPremiumTab) },
                modifier = Modifier.clickable { settings.setPremiumTab(!premiumTab) },
            )
            ListItem(
                headlineContent = { Text("Turn off developer options") },
                supportingContent = { Text("Hides this section and the Premium tab") },
                leadingContent = { Icon(Icons.Outlined.CodeOff, contentDescription = null) },
                modifier = Modifier.clickable {
                    settings.setPremiumTab(false)
                    settings.setDeveloper(false)
                },
            )
        },
    )
    // Encore gathers the settings under a short index, as on Spotify; the others keep one long page.
    if (LocalFloeStyle.current.layout.listHeader == "find") {
        SettingsIndex(
            sections,
            tiles = listOf(
                QualityTile(Icons.Outlined.SignalCellularAlt, "Mobile data quality", bitrateLabel(mobile)) { dialog = "mobile" },
                QualityTile(Icons.Outlined.Wifi, "Wi-Fi quality", bitrateLabel(wifi)) { dialog = "wifi" },
                QualityTile(Icons.Outlined.Download, "Download quality", bitrateLabel(downloadKbps)) { dialog = "download" },
            ),
        )
    } else {
        Column(Modifier.fillMaxSize()) {
            BackBar("Settings")
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                sections.forEach { SettingsGroup(it.title, it.content) }
                Spacer(Modifier.height(LocalBottomInset.current))
            }
        }
    }

    restoreFrom?.let { uri ->
        Confirm(
            "Restore this backup?",
            "Your sign-in and settings here are replaced by the backup's, its listens are added to yours, and the app starts again.",
            "Restore",
            onDismiss = { restoreFrom = null },
        ) {
            restoring = true
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        val input = context.contentResolver.openInputStream(uri) ?: error("Couldn't open that file.")
                        input.use { com.floe.app.data.FloeBackup.import(app, it) }
                    }
                }
                    .onSuccess { com.floe.app.data.FloeBackup.restart(context) }
                    .onFailure { restoring = false; app.say(it.message ?: "Couldn't restore that backup.") }
            }
        }
    }
    when (dialog) {
        "app-theme" -> ThemePicker(app.themes, onDismiss = { dialog = null })
        "wifi" -> Choice("Quality on Wi-Fi", BITRATES, wifi, ::bitrateLabel, note = BITRATE_NOTE) { if (it != null) settings.setWifiBitrate(it); dialog = null }
        "download" -> Choice("Download quality", com.floe.app.data.DOWNLOAD_BITRATES, downloadKbps, ::downloadLabel, note = DOWNLOAD_NOTE) { if (it != null) settings.setDownloadBitrate(it); dialog = null }
        "mobile" -> Choice("Quality on mobile data", BITRATES, mobile, ::bitrateLabel, note = BITRATE_NOTE) { if (it != null) settings.setMobileBitrate(it); dialog = null }
        "cache" -> Choice("Keep up to", CACHE_SIZES, cacheMb, ::cacheLabel) {
            if (it != null && it != cacheMb) {
                cacheChanged = true
                settings.setCacheMb(it)
            }
            dialog = null
        }
        "theme" -> Choice("Light or dark", ThemeMode.entries, theme, { it.label }) { if (it != null) settings.setThemeMode(it); dialog = null }
        "loudness" -> Choice(
            "Volume levelling", com.floe.app.player.Loudness.entries, com.floe.app.player.Loudness.of(settings.loudness.value), { it.label },
            note = "Quiet evens songs out the most; Loud keeps quieter ones closer to how they are. Floe only ever turns songs down, so nothing distorts, and an album played in order keeps its songs' balance. Songs without ReplayGain tags play as they are.",
        ) { if (it != null) settings.setLoudness(it.name.lowercase()); dialog = null }
        "clear-stats" -> Confirm("Clear listening history?", "Your stats and every Floe Rewind start again from nothing, here and in Floe if you have it. Your server's play counts stay.", "Clear", onDismiss = { dialog = null }) {
            scope.launch { withContext(Dispatchers.IO) { runCatching { app.plays.clear() } } }
            dialog = null
        }
        "clear" -> Confirm("Clear what's kept?", "Songs you've played, and saved covers, will come from the server again.", "Clear", onDismiss = { dialog = null }) {
            app.covers.forget()
            app.clearResponses()
            scope.launch {
                withContext(Dispatchers.IO) {
                    runCatching { app.musicCache.keys.toList().forEach { app.musicCache.removeResource(it) } }
                    runCatching { context.imageLoader.diskCache?.clear() }
                }
                used = runCatching { app.musicCache.cacheSpace }.getOrDefault(0L)
                app.say("Cleared")
            }
        }
        "share-method" -> Choice(
            "Share as", com.floe.app.data.ShareMethod.entries, settings.shareMethod.value, { it.label },
            note = "Your server's links need EnableSharing = true in Navidrome's settings, and a public address for anyone outside your network.",
        ) { if (it != null) settings.setShareMethod(it); dialog = null }
        "public-address" -> {
            var text by remember { mutableStateOf(settings.publicAddress.value) }
            AlertDialog(
                onDismissRequest = { dialog = null },
                title = { Text("Public address") },
                text = {
                    Column {
                        Text("Where the internet reaches your server, such as https://box.tail1234.ts.net from Tailscale Funnel. Leave empty to use the address Floe signs in with.")
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(text, { text = it }, singleLine = true, placeholder = { Text("https://…") }, modifier = Modifier.fillMaxWidth())
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        val t = text.trim()
                        settings.setPublicAddress(if (t.isEmpty()) "" else com.floe.app.api.Server.normalizeUrl(t))
                        dialog = null
                    }) { Text("Save") }
                },
                dismissButton = { TextButton(onClick = { dialog = null }) { Text("Cancel") } },
            )
        }
        "monochrome-access" -> MonochromeAccessDialog(monochromeAccess, onDone = { dialog = null }) { id ->
            settings.setMonochromeAccess(id)
            // What was kept came the other way; screens ask again.
            app.refreshApi()
            dialog = if (id == "api" && settings.monochromeSessionUrl.value.isBlank()) "monochrome-server" else null
        }
        "monochrome-server" -> MonochromeServerDialog(
            settings.monochromeSessionUrl.value, settings.monochromeSessionToken.value,
            onDone = { dialog = null },
        ) { url, token -> settings.setMonochromeSessionServer(url, token) }
        "lastfm-key" -> LastfmKeyDialog(settings.lastfmKey.value, onDone = { dialog = null }) { settings.setLastfmKey(it); app.globalCounts.forget() }
        "listenbrainz-token" -> ListenBrainzTokenDialog(settings.listenBrainzToken.value, onDone = { dialog = null }) { settings.setListenBrainzToken(it); app.globalCounts.forget() }
        "gemini-key" -> GeminiKeyDialog(geminiKey, onDone = { dialog = null }) { settings.setGeminiKey(it) }
        "gemini-model" -> GeminiModelDialog(geminiKey, geminiModel, onDone = { dialog = null }) { settings.setGeminiModel(it) }
        "name" -> {
            var name by remember { mutableStateOf(settings.displayName.value.ifEmpty { server?.user.orEmpty() }) }
            AlertDialog(
                onDismissRequest = { dialog = null },
                title = { Text("Your name") },
                text = {
                    Column {
                        Text(
                            "Shown in Floe on this phone only; your server account keeps its username.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("Name") }, modifier = Modifier.fillMaxWidth())
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        // The server username itself, or nothing, means no name of your own.
                        settings.setDisplayName(if (name.trim() == server?.user) "" else name)
                        dialog = null
                    }) { Text("Save") }
                },
                dismissButton = {
                    TextButton(onClick = { settings.setDisplayName(""); dialog = null }) { Text("Use username") }
                },
            )
        }
        "signout" -> Confirm("Sign out?", "Floe stops playing and forgets ${server?.url.orEmpty()}.", "Sign out", onDismiss = { dialog = null }) {
            app.signOut()
        }
    }
}

private const val DOWNLOAD_NOTE = "Sizes are for a song of average length in your Liked songs. Songs already downloaded stay as they are."
private const val BITRATE_NOTE = "Below Original, the server converts songs to MP3 as they stream, which uses less data."

@Composable
private fun <T> Choice(title: String, options: List<T>, selected: T, label: (T) -> String, note: String? = null, onChoose: (T?) -> Unit) {
    AlertDialog(
        onDismissRequest = { onChoose(null) },
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                options.forEach { option ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .selectable(selected = option == selected, role = Role.RadioButton, onClick = { onChoose(option) })
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = option == selected, onClick = null)
                        Text(label(option), modifier = Modifier.padding(start = 16.dp))
                    }
                }
                if (note != null) {
                    Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                }
            }
        },
        confirmButton = { TextButton(onClick = { onChoose(null) }) { Text("Cancel") } },
    )
}

@Composable
private fun Confirm(title: String, body: String, action: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = { TextButton(onClick = { onDismiss(); onConfirm() }) { Text(action) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun GeminiKeyDialog(current: String, onDone: () -> Unit, onSave: (String) -> Unit) {
    var key by remember { mutableStateOf(current) }
    var shown by remember { mutableStateOf(false) }
    val uri = LocalUriHandler.current
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("Gemini API key") },
        text = {
            Column {
                Text(
                    "Vibe mixes use your own key from Google AI Studio. Google's free tier is usually plenty for a few mixes a day.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedTextField(
                    key, { key = it },
                    label = { Text("API key") },
                    singleLine = true,
                    visualTransformation = if (shown) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { shown = !shown }) {
                            Icon(if (shown) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, contentDescription = if (shown) "Hide the key" else "Show the key")
                        }
                    },
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                )
                TextButton(onClick = { uri.openUri("https://aistudio.google.com/apikey") }, modifier = Modifier.padding(top = 4.dp)) {
                    Text("Get a key from Google AI Studio")
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(key); onDone() }) { Text("Save") } },
        dismissButton = {
            if (current.isNotBlank()) TextButton(onClick = { onSave(""); onDone() }) { Text("Remove") }
            else TextButton(onClick = onDone) { Text("Cancel") }
        },
    )
}

/** Your own Last.fm API key, for play counts. */
@Composable
private fun LastfmKeyDialog(current: String, onDone: () -> Unit, onSave: (String) -> Unit) {
    var key by remember { mutableStateOf(current) }
    val uri = LocalUriHandler.current
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("Last.fm API key") },
        text = {
            Column {
                Text(
                    "Make an API account on Last.fm (any name and description will do) and paste its API key here. Since December 2026 a key only works while its account has Last.fm Pro. Only the key is needed, not the shared secret.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedTextField(
                    key, { key = it },
                    label = { Text("API key") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                )
                TextButton(onClick = { uri.openUri("https://www.last.fm/api/account/create") }, modifier = Modifier.padding(top = 4.dp)) {
                    Text("Get a key from Last.fm")
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(key); onDone() }) { Text("Save") } },
        dismissButton = {
            if (current.isNotBlank()) TextButton(onClick = { onSave(""); onDone() }) { Text("Remove") }
            else TextButton(onClick = onDone) { Text("Cancel") }
        },
    )
}

/** How Floe gets in to Monochrome: the website's check, or its official API. */
@Composable
private fun MonochromeAccessDialog(current: String, onDone: () -> Unit, onChoose: (String) -> Unit) {
    val uri = LocalUriHandler.current
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("Monochrome access") },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                listOf(
                    Triple("website", "Website check", "As Monochrome's web player does: a Cloudflare check (usually unseen) gets a playback session, and the catalog comes from tracks.monochrome.st. Nothing to set up."),
                    Triple("api", "API key", "Monochrome's official API, with your own API key. Monochrome asks that a key never goes in an app, so it stays on a small server of your own that hands Floe sessions (floe-monochrome/session-server in Floe's repository). Steadier: no check, and Monochrome picks another source when one fails."),
                ).forEach { (id, label, about) ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .selectable(selected = id == current, role = Role.RadioButton, onClick = { onChoose(id) })
                            .padding(vertical = 8.dp),
                    ) {
                        RadioButton(selected = id == current, onClick = null)
                        Column(Modifier.padding(start = 12.dp)) {
                            Text(label, style = MaterialTheme.typography.bodyLarge)
                            Text(about, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                TextButton(onClick = { uri.openUri("https://docs.monochrome.st") }, modifier = Modifier.padding(top = 4.dp)) {
                    Text("Monochrome's API and how to get a key")
                }
            }
        },
        confirmButton = { TextButton(onClick = onDone) { Text("Done") } },
    )
}

/**
 * The user's session server for Monochrome's API: its address and the password it asks for.
 * "Test" asks it for a session there and then.
 */
@Composable
private fun MonochromeServerDialog(url: String, token: String, onDone: () -> Unit, onSave: (String, String) -> Unit) {
    var address by remember { mutableStateOf(url) }
    var password by remember { mutableStateOf(token) }
    var shown by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("Session server") },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                Text(
                    "The address Floe asks for a Monochrome session, on a server of yours that holds your API key. Floe sends it a POST, with the password as \"Authorization: Bearer\", and expects Monochrome's own {\"session\", \"expires\"} back. The key itself never comes to the phone.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedTextField(
                    address, { address = it; result = null },
                    label = { Text("Address") },
                    placeholder = { Text("https://example.com/monochrome/session") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                )
                OutlinedTextField(
                    password, { password = it; result = null },
                    label = { Text("Password") },
                    singleLine = true,
                    visualTransformation = if (shown) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { shown = !shown }) {
                            Icon(if (shown) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, contentDescription = if (shown) "Hide" else "Show")
                        }
                    },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                    TextButton(
                        enabled = !testing && address.isNotBlank(),
                        onClick = {
                            onSave(address, password)
                            testing = true
                            result = null
                            scope.launch {
                                // Settings reaches the player's copy on the main thread first.
                                kotlinx.coroutines.yield()
                                val sessions = com.floe.app.api.Monochrome.keySession
                                val problem = if (sessions == null) "Monochrome isn't ready" else sessions.test()
                                result = problem ?: "It works: Monochrome gave a session"
                                testing = false
                            }
                        },
                    ) { Text(if (testing) "Testing…" else "Test") }
                    result?.let { Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 8.dp)) }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(address, password); onDone() }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDone) { Text("Cancel") } },
    )
}

/** Your own ListenBrainz token, checked with ListenBrainz before it's kept. */
@Composable
private fun ListenBrainzTokenDialog(current: String, onDone: () -> Unit, onSave: (String) -> Unit) {
    var token by remember { mutableStateOf(current) }
    var problem by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }
    val uri = LocalUriHandler.current
    // Checking starts when this is set, and stops if the dialog's closed.
    LaunchedEffect(checking) {
        if (!checking) return@LaunchedEffect
        val works = com.floe.app.data.PopularSongs.quietly { com.floe.app.api.PlayCounts.tokenWorks(token.trim()) }
        checking = false
        when (works) {
            true -> { onSave(token); onDone() }
            false -> problem = "ListenBrainz doesn't know this token."
            null -> problem = "Couldn't reach ListenBrainz to check it. Try again in a moment."
        }
    }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("ListenBrainz token") },
        text = {
            Column {
                Text(
                    "Make a free ListenBrainz account, then copy the user token from its settings and paste it here. Floe only uses it to look up play counts.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedTextField(
                    token, { token = it; problem = null },
                    label = { Text("User token") },
                    singleLine = true,
                    enabled = !checking,
                    isError = problem != null,
                    supportingText = problem?.let { p -> { Text(p) } },
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                )
                TextButton(onClick = { uri.openUri("https://listenbrainz.org/settings/") }, modifier = Modifier.padding(top = 4.dp)) {
                    Text("Find it on ListenBrainz")
                }
            }
        },
        confirmButton = { TextButton(enabled = !checking && token.isNotBlank(), onClick = { problem = null; checking = true }) { Text(if (checking) "Checking…" else "Save") } },
        dismissButton = {
            if (current.isNotBlank()) TextButton(onClick = { onSave(""); onDone() }) { Text("Remove") }
            else TextButton(onClick = onDone) { Text("Cancel") }
        },
    )
}

/** The models the key can use, fetched from Google, so a retired default is easy to replace. */
@Composable
private fun GeminiModelDialog(key: String, current: String, onDone: () -> Unit, onChoose: (String) -> Unit) {
    var models by remember { mutableStateOf<List<String>?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(key) {
        runCatching { com.floe.app.api.Gemini.models(key) }
            .onSuccess { models = it }
            .onFailure { problem = it.message ?: "Couldn't list the models." }
    }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("Gemini model") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                Text(
                    "A Flash model is quick and cheap, and a good fit for mixes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                val list = models
                when {
                    problem != null -> Text(problem!!, color = MaterialTheme.colorScheme.error)
                    list == null -> CircularProgressIndicator(Modifier.padding(16.dp))
                    else -> (listOf(current) + list).distinct().forEach { m ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .selectable(selected = m == current, role = Role.RadioButton, onClick = { onChoose(m); onDone() })
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = m == current, onClick = null)
                            Text(m, modifier = Modifier.padding(start = 16.dp))
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDone) { Text("Cancel") } },
    )
}

/** A small heading inside a group of settings, to split a long one into parts. */
@Composable
private fun SubHeading(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
    )
}

/** One group of settings: a row on Encore's index, a headed group elsewhere. */
class SettingsSection(
    val title: String,
    val icon: ImageVector,
    val summary: String,
    val content: @Composable ColumnScope.() -> Unit,
)

/** A shortcut box at the top of Encore's settings. */
class QualityTile(val icon: ImageVector, val title: String, val value: String, val onClick: () -> Unit)

/**
 * Encore's settings: a lighter bar, two shortcut boxes, then one row per group with a short
 * line of what's inside. A row opens its group as a page of its own.
 */
@Composable
private fun SettingsIndex(sections: List<SettingsSection>, tiles: List<QualityTile>) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val section = sections.firstOrNull { it.title == open }
    BackHandler(enabled = section != null) { open = null }
    val colors = MaterialTheme.colorScheme
    val bar = colors.surfaceContainerHigh
    val indexScroll = rememberScrollState()
    val bottom = LocalBottomInset.current
    Column(Modifier.fillMaxSize()) {
        if (section == null) {
            BackBar("Settings", centred = true, container = bar)
            Column(Modifier.fillMaxSize().verticalScroll(indexScroll)) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    tiles.forEach { tile ->
                        Column(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(bar)
                                .clickable(onClick = tile.onClick)
                                .padding(horizontal = 8.dp, vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(tile.icon, contentDescription = null, modifier = Modifier.size(24.dp), tint = colors.onSurface)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                tile.title, style = MaterialTheme.typography.bodyMedium, color = colors.onSurface,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                            )
                            Text(
                                tile.value, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
                sections.forEach { s ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { open = s.title }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(s.icon, contentDescription = null, modifier = Modifier.size(26.dp), tint = colors.onSurface)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                s.title, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp), color = colors.onSurface,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                s.summary, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(bottom + 8.dp))
            }
        } else {
            BackBar(section.title, centred = true, container = bar, onBack = { open = null })
            key(section.title) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 8.dp)) {
                    section.content(this)
                    Spacer(Modifier.height(bottom))
                }
            }
        }
    }
}

/** Whether [address] answers as a Subsonic server would, from outside: what a friend's phone would see. */
private suspend fun checkPublicAddress(address: String): String = withContext(Dispatchers.IO) {
    runCatching {
        val conn = java.net.URL(address.trimEnd('/') + "/rest/ping.view?f=json&v=1.16.1&c=Floe").openConnection() as java.net.HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 10_000
        try {
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            when {
                "subsonic-response" in body -> "It answers: your server is reachable there"
                code in 200..299 -> "Something answers there, but not your server"
                else -> "It answered $code"
            }
        } finally {
            conn.disconnect()
        }
    }.getOrElse { "It didn't answer (${it.message ?: it.javaClass.simpleName})" }
}

/** One of a few looks to pick from: a round swatch, ringed when chosen, with its name under it. */
@Composable
private fun ChoiceSwatch(name: String, chosen: Boolean, onClick: () -> Unit, swatch: @Composable () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clip(MaterialTheme.shapes.small).clickable(onClick = onClick).padding(4.dp)) {
        Box(
            Modifier
                .size(48.dp)
                .border(2.dp, if (chosen) MaterialTheme.colorScheme.primary else Color.Transparent, androidx.compose.foundation.shape.CircleShape)
                .padding(4.dp)
                .clip(androidx.compose.foundation.shape.CircleShape),
        ) { swatch() }
        Text(name, style = MaterialTheme.typography.labelSmall, color = if (chosen) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
    }
}
