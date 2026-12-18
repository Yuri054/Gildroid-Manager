package com.floe.app.connect

import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import com.floe.app.FloeApp
import com.floe.app.api.Server
import com.floe.app.api.Subsonic
import com.floe.app.player.PlaySource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread

/** This device, as Floe Connect names it. */
object ThisDevice {
    fun id(context: Context): String {
        val prefs = context.getSharedPreferences("connect", Context.MODE_PRIVATE)
        return prefs.getString("id", null) ?: UUID.randomUUID().toString().also { prefs.edit().putString("id", it).apply() }
    }

    fun name(context: Context): String =
        runCatching { android.provider.Settings.Global.getString(context.contentResolver, "device_name") }.getOrNull()?.ifBlank { null }
            ?: Build.MODEL

    fun kind(context: Context): String {
        val ui = context.getSystemService(UiModeManager::class.java)
        if (ui?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION) return "tv"
        return if (context.resources.configuration.smallestScreenWidthDp >= 600) "tablet" else "phone"
    }
}

/** Your servers on this device, by key ("" for the one signed in to). */
private fun FloeApp.myServers(): Map<String, Server> {
    val home = settings.server.value ?: return emptyMap()
    return mapOf("" to home) + settings.otherServers.value.associate { it.key to it.server }
}

/**
 * Lets other Floe devices on the Wi-Fi find this one and play on it (Settings, "Let other
 * devices play here"): a small HTTP server, shown on the network over mDNS.
 */
class ConnectReceiver(private val app: FloeApp) {
    @Volatile private var socket: ServerSocket? = null
    private var registered: NsdManager.RegistrationListener? = null
    private val verified = ConcurrentHashMap.newKeySet<String>()

    /** The port it listens on while it's on. */
    val port: Int? get() = socket?.localPort

    @Synchronized
    fun start() {
        if (socket != null) return
        val s = runCatching { ServerSocket().apply { reuseAddress = true; bind(InetSocketAddress(ConnectProtocol.DEFAULT_PORT)) } }
            .getOrElse { runCatching { ServerSocket(0) }.getOrNull() } ?: return
        socket = s
        thread(name = "floe-connect", isDaemon = true) {
            while (!s.isClosed) {
                val client = runCatching { s.accept() }.getOrNull() ?: break
                thread(isDaemon = true) { runCatching { client.use(::handle) } }
            }
        }
        register(s.localPort)
    }

    @Synchronized
    fun stop() {
        registered?.let { l -> runCatching { app.getSystemService(NsdManager::class.java).unregisterService(l) } }
        registered = null
        runCatching { socket?.close() }
        socket = null
    }

    private fun register(port: Int) {
        val nsd = app.getSystemService(NsdManager::class.java) ?: return
        val info = NsdServiceInfo().apply {
            serviceName = ThisDevice.name(app)
            serviceType = ConnectProtocol.SERVICE_TYPE
            setPort(port)
            setAttribute("id", ThisDevice.id(app))
            setAttribute("kind", ThisDevice.kind(app))
            setAttribute("v", ConnectProtocol.VERSION.toString())
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) {}
            override fun onRegistrationFailed(info: NsdServiceInfo, code: Int) {}
            override fun onServiceUnregistered(info: NsdServiceInfo) {}
            override fun onUnregistrationFailed(info: NsdServiceInfo, code: Int) {}
        }
        if (runCatching { nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener) }.isSuccess) registered = listener
    }

    // ---- HTTP ----

    private class Request(val method: String, val path: String, val body: JSONObject?)

    private fun readLine(input: InputStream): String? {
        val out = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b < 0) return if (out.size() == 0) null else out.toString("ISO-8859-1")
            if (b == '\n'.code) return out.toString("ISO-8859-1").trimEnd('\r')
            if (out.size() > 8192) return null
            out.write(b)
        }
    }

    private fun read(socket: Socket): Request? {
        socket.soTimeout = 10_000
        val input = socket.getInputStream().buffered()
        val first = readLine(input)?.split(' ') ?: return null
        if (first.size < 2) return null
        var length = 0
        while (true) {
            val line = readLine(input) ?: return null
            if (line.isEmpty()) break
            if (line.startsWith("Content-Length:", ignoreCase = true)) length = line.substringAfter(':').trim().toIntOrNull() ?: 0
        }
        if (length > 4_000_000) return null
        val bytes = ByteArray(length)
        var got = 0
        while (got < length) {
            val n = input.read(bytes, got, length - got)
            if (n < 0) break
            got += n
        }
        val body = if (length > 0) runCatching { JSONObject(String(bytes, 0, got, Charsets.UTF_8)) }.getOrNull() else null
        return Request(first[0].uppercase(), first[1].substringBefore('?'), body)
    }

    private fun respond(socket: Socket, status: Int, body: JSONObject) {
        val text = body.toString().toByteArray(Charsets.UTF_8)
        val reason = when (status) { 200 -> "OK"; 400 -> "Bad Request"; 401 -> "Unauthorized"; 404 -> "Not Found"; 409 -> "Conflict"; else -> "Error" }
        val head = "HTTP/1.1 $status $reason\r\nContent-Type: application/json; charset=utf-8\r\nContent-Length: ${text.size}\r\nConnection: close\r\n\r\n"
        socket.getOutputStream().apply { write(head.toByteArray(Charsets.ISO_8859_1)); write(text); flush() }
    }

    private fun error(message: String) = JSONObject().put("ok", false).put("error", message)

    private fun <T> onMain(block: () -> T): T = runBlocking(Dispatchers.Main) { block() }

    /** Whether [auth] signs in as you to one of your servers, asking that server the first time. */
    private fun allowed(auth: JSONObject?): Boolean {
        val claimed = ConnectProtocol.authFrom(auth) ?: return false
        ConnectProtocol.accountKey(claimed, app.myServers()) ?: return false
        val key = "${claimed.url}|${claimed.user}|${claimed.salt}|${claimed.token}|${claimed.hexPassword}"
        if (key in verified) return true
        val ok = runBlocking { runCatching { withContext(Dispatchers.IO) { Subsonic(claimed).ping() } }.isSuccess }
        if (ok) verified += key
        return ok
    }

    private fun handle(socket: Socket) {
        val r = read(socket) ?: return respond(socket, 400, error("Couldn't read that"))
        when {
            r.method == "GET" && r.path == "/v1/info" -> respond(
                socket, 200,
                JSONObject().put("protocol", ConnectProtocol.VERSION).put("app", "Floe")
                    .put("id", ThisDevice.id(app)).put("name", ThisDevice.name(app)).put("kind", ThisDevice.kind(app)),
            )
            r.method != "POST" || r.path !in setOf("/v1/play", "/v1/control", "/v1/state") -> respond(socket, 404, error("No such thing"))
            !allowed(r.body?.optJSONObject("auth")) -> respond(socket, 401, error("Sign in to the same server as the same person first"))
            r.path == "/v1/state" -> respond(socket, 200, state())
            r.path == "/v1/control" -> {
                val action = r.body?.optString("action").orEmpty()
                if (action !in ConnectProtocol.actions) return respond(socket, 400, error("No such action"))
                onMain {
                    val p = app.player
                    when (action) {
                        "play" -> if (!p.state.value.playing) p.toggle()
                        "pause" -> if (p.state.value.playing) p.toggle()
                        "next" -> p.next()
                        "previous" -> p.previous()
                        "seek" -> p.seekTo(r.body?.optLong("positionMs") ?: 0)
                    }
                }
                respond(socket, 200, JSONObject().put("ok", true))
            }
            else -> {
                val body = r.body!!
                val (songs, index) = ConnectProtocol.songsFromJson(
                    body.optJSONArray("songs") ?: org.json.JSONArray(), body.optInt("index"), app.myServers(),
                )
                if (songs.isEmpty()) return respond(socket, 409, error("None of those songs are on this device's servers"))
                val from = body.optJSONObject("from")?.optString("name").orEmpty().ifBlank { "another device" }
                onMain {
                    app.player.play(
                        songs, index, source = PlaySource("Floe Connect", from),
                        startMs = body.optLong("positionMs"), playWhenReady = body.optBoolean("playing", true),
                    )
                    app.say("Playing here from $from")
                }
                respond(socket, 200, JSONObject().put("ok", true).put("songs", songs.size))
            }
        }
    }

    private fun state(): JSONObject = onMain {
        val s = app.player.state.value
        val home = app.settings.server.value
        JSONObject().put("ok", true).put("playing", s.playing).put("index", s.index).put("queueLength", s.queue.size)
            .put("positionMs", app.player.positionMs())
            .apply {
                val song = s.current
                if (song != null && home != null) {
                    val others = app.settings.otherServers.value.associate { it.key to it.server }
                    put("song", ConnectProtocol.songsToJson(listOf(song), home, others).getJSONObject(0))
                }
            }
    }
}

/** Looks for other Floe devices on the Wi-Fi while the Connect sheet is open. */
class ConnectBrowser(private val context: Context, private val ownId: String) {
    private val nsd = context.getSystemService(NsdManager::class.java)
    private val _devices = MutableStateFlow<List<ConnectProtocol.Device>>(emptyList())
    val devices: StateFlow<List<ConnectProtocol.Device>> = _devices.asStateFlow()
    private var listener: NsdManager.DiscoveryListener? = null
    // Older Androids resolve one service at a time.
    private val toResolve = ArrayDeque<NsdServiceInfo>()
    private var resolving = false

    fun start() {
        if (listener != null || nsd == null) return
        val l = object : NsdManager.DiscoveryListener {
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {}
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
            override fun onDiscoveryStarted(serviceType: String) {}
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onServiceFound(info: NsdServiceInfo) = synchronized(toResolve) { toResolve.addLast(info); next() }
            override fun onServiceLost(info: NsdServiceInfo) = _devices.update { list -> list.filter { it.name != info.serviceName } }
        }
        listener = l
        runCatching { nsd.discoverServices(ConnectProtocol.SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, l) }
    }

    fun stop() {
        listener?.let { l -> runCatching { nsd?.stopServiceDiscovery(l) } }
        listener = null
        synchronized(toResolve) { toResolve.clear() }
    }

    private fun next() {
        if (resolving) return
        val info = toResolve.removeFirstOrNull() ?: return
        resolving = true
        @Suppress("DEPRECATION")
        val done = runCatching {
            nsd!!.resolveService(info, object : NsdManager.ResolveListener {
                override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) = finished()
                override fun onServiceResolved(info: NsdServiceInfo) {
                    val attrs = info.attributes.mapValues { (_, v) -> v?.toString(Charsets.UTF_8).orEmpty() }
                    val id = attrs["id"].orEmpty()
                    @Suppress("DEPRECATION")
                    val host = info.host?.hostAddress
                    if (id.isNotEmpty() && id != ownId && host != null) {
                        val device = ConnectProtocol.Device(id, info.serviceName, attrs["kind"].orEmpty().ifEmpty { "phone" }, host, info.port)
                        _devices.update { list -> (list.filter { it.id != id } + device).sortedBy { it.name.lowercase() } }
                    }
                    finished()
                }
            })
        }.isSuccess
        if (!done) finished()
    }

    private fun finished() = synchronized(toResolve) { resolving = false; next() }
}

/**
 * Sends what's playing to [device], and pauses it here once it's taken it. Returns null when
 * it's playing there, else what went wrong.
 */
suspend fun FloeApp.playOn(device: ConnectProtocol.Device): String? = withContext(Dispatchers.IO) {
    val home = settings.server.value ?: return@withContext "Sign in first"
    val state = player.state.value
    if (state.queue.isEmpty()) return@withContext "Play something first"
    val position = withContext(Dispatchers.Main) { player.positionMs() }
    val others = settings.otherServers.value.associate { it.key to it.server }
    val request = ConnectProtocol.playRequest(
        ConnectProtocol.auth(home), ThisDevice.id(this@playOn) to ThisDevice.name(this@playOn),
        ConnectProtocol.songsToJson(state.queue, home, others), state.index.coerceAtLeast(0), position, true,
    )
    val result = runCatching {
        val c = URL("http://${hostForUrl(device.host)}:${device.port}/v1/play").openConnection() as HttpURLConnection
        c.connectTimeout = 5000; c.readTimeout = 15000
        c.requestMethod = "POST"; c.doOutput = true
        c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        c.outputStream.use { it.write(request.toString().toByteArray(Charsets.UTF_8)) }
        val code = c.responseCode
        val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
        code to (runCatching { JSONObject(text).optString("error") }.getOrNull().orEmpty())
    }.getOrElse { return@withContext "Couldn't reach ${device.name}" }
    when (result.first) {
        200 -> { withContext(Dispatchers.Main) { if (player.state.value.playing) player.toggle() }; null }
        401 -> "${device.name} isn't signed in to your server as you"
        else -> result.second.ifBlank { "${device.name} couldn't play it" }
    }
}

/** An IPv6 address goes in brackets in a URL. */
private fun hostForUrl(host: String) = if (':' in host && !host.startsWith("[")) "[${host.substringBefore('%')}]" else host
