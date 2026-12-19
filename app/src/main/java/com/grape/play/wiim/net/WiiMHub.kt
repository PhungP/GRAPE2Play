package com.grape.play.wiim.net

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.Network
import android.net.wifi.WifiManager
import android.util.LruCache
import com.grape.play.AppLog
import com.grape.play.wiim.api.JdkWiiMTransport
import com.grape.play.wiim.api.WiiMEndpointResolver
import com.grape.play.wiim.api.WiiMQueueClient
import com.grape.play.wiim.model.WiiMQueue
import com.grape.play.wiim.model.WiiMPlaybackState
import com.grape.play.wiim.control.WiiMCommandResult
import com.grape.play.wiim.events.WiiMEventClient
import com.grape.play.wiim.control.WiiMPlaybackController
import com.grape.play.wiim.control.PlaybackControl
import com.grape.play.wiim.control.UpnpPlaybackController
import com.grape.play.wiim.api.UpnpAvClient
import com.grape.play.wiim.api.JdkPlainHttp
import com.grape.play.wiim.api.UpnpContentClient
import kotlinx.coroutines.sync.withPermit
import com.grape.play.wiim.api.WiiMPresetClient
import com.grape.play.wiim.model.WiiMPreset
import com.grape.play.wiim.discovery.DeviceDescriptionParser
import com.grape.play.wiim.monitor.UpnpPollEngine
import com.grape.play.wiim.device.WiiMDevice
import com.grape.play.wiim.device.WiiMDeviceRegistry
import com.grape.play.wiim.discovery.SsdpScanner
import com.grape.play.wiim.discovery.WiiMDiscovery
import com.grape.play.wiim.monitor.WiiMSnapshot
import com.grape.play.wiim.monitor.WiiMStatusMonitor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the WiiM screen shows. Immutable. */
data class WiiMUi(
    val devices: List<WiiMDevice> = emptyList(),
    val selected: String = "",
    val snapshot: WiiMSnapshot = WiiMSnapshot.INITIAL,
    val scanning: Boolean = false,
    /** Short Vietnamese status line (empty = none). */
    val message: String = "",
    /** Result of the last control command (null = none yet / last one succeeded). */
    val notice: WiiMCommandResult? = null,
    /** The device's play queue (read-only), null until fetched or when the device has none. */
    val queue: WiiMQueue? = null,
    val queueLoading: Boolean = false,
    /** Music library (UPnP media servers) browsing state. */
    val lib: LibraryUi = LibraryUi(),
    /** App-side play queue: the playable tracks of the Library folder the user last played from (the device has no queue of its own for pushed tracks). */
    val appQueue: List<UpnpContentClient.Entry> = emptyList(),
    /** 0-based position in [appQueue] of the track started from it, -1 = none. */
    val appIndex: Int = -1,
)

/** Library page state: the library is the one the SELECTED DEVICE publishes itself (its UPnP ContentDirectory). [path] = (id, title) below its root. */
data class LibraryUi(
    /** null = not asked yet, true = the device publishes a library, false = it does not. */
    val available: Boolean? = null,
    val path: List<Pair<String, String>> = emptyList(),
    val entries: List<UpnpContentClient.Entry> = emptyList(),
    val total: Int = 0,
    val loading: Boolean = false,
    /** Short status/error line (empty = none). */
    val message: String = "",
    /** URL of the library track last started on the device (highlight). */
    val playingUrl: String = "",
    /** WiiM/LinkPlay presets (saved radio / playlists / streams); empty for generic UPnP devices. */
    val presets: List<WiiMPreset> = emptyList(),
)

/**
 * Android glue for WiiM Mode. Independent of the Audio Engine: owns its own prefs file `wiim_mode`, never touches `Playback`, `Renderers` or their prefs.
 * Lifecycle: the screen calls [start] on resume and [stop] on pause; polling only runs in between. Read-only in this phase (no control commands are sent).
 */
object WiiMHub {
    private const val TAG = "WiiM"
    private lateinit var app: Context
    private val registry = WiiMDeviceRegistry()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _ui = MutableStateFlow(WiiMUi())
    val ui: StateFlow<WiiMUi> = _ui

    private var monitor: WiiMStatusMonitor? = null
    @Volatile private var controller: PlaybackControl? = null
    @Volatile private var upnpActive = false
    private var events: WiiMEventClient? = null
    private val queueBusy = java.util.concurrent.atomic.AtomicBoolean(false)
    @Volatile private var queueTitle = ""
    private val ctl = java.util.concurrent.ScheduledThreadPoolExecutor(1) { r -> Thread(r, "wiim-ctl").also { it.isDaemon = true } }
    @Volatile private var volTarget = -1
    private val volQueued = java.util.concurrent.atomic.AtomicBoolean(false)
    private var transport: JdkWiiMTransport? = null
    private var monitorUuid = ""
    private var started = false
    private var lastRescanAt = 0L
    private var netCb: ConnectivityManager.NetworkCallback? = null
    @Volatile private var loaded = false

    private fun prefs() = app.getSharedPreferences("wiim_mode", Context.MODE_PRIVATE)

    @Synchronized fun init(ctx: Context) {
        if (loaded) return
        app = ctx.applicationContext
        val r = WiiMDeviceRegistry.fromJson(prefs().getString("registry", "") ?: "")
        for (d in r.all()) registry.upsert(d)
        _ui.value = _ui.value.copy(devices = registry.all(), selected = prefs().getString("selected", "") ?: "")
        loaded = true
    }

    private fun persist() { runCatching { prefs().edit().putString("registry", registry.toJson()).putString("selected", _ui.value.selected).apply() } }
    private fun publishDevices(msg: String? = null) { _ui.value = _ui.value.copy(devices = registry.all(), message = msg ?: _ui.value.message) }

    // ---------- lifecycle ----------
    @Synchronized fun start(ctx: Context) {
        init(ctx)
        if (started) return
        started = true
        registerNetwork()
        val sel = _ui.value.selected.ifEmpty { registry.all().firstOrNull()?.uuid ?: "" }
        if (sel.isNotEmpty()) select(sel) else scan()
    }

    @Synchronized fun stop() {
        if (!started) return
        started = false
        stopMonitor()
        netCb?.let { cb -> runCatching { (app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager).unregisterNetworkCallback(cb) } }
        netCb = null
    }

    private fun registerNetwork() {
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { onNetworkBack() }
        }
        netCb = cb
        runCatching { cm.registerDefaultNetworkCallback(cb) }
    }

    /** Network (re)appeared: if the selected device is not online, re-resolve it (IP may have changed). */
    private fun onNetworkBack() {
        if (!started) return
        val c = _ui.value.snapshot.connection
        if (c == WiiMSnapshot.Connection.OFFLINE || c == WiiMSnapshot.Connection.DEGRADED) rescanSelected()
    }

    // ---------- actions ----------
    /** Multicast discovery (4 s) with a MulticastLock; adds LinkPlay devices to the registry. */
    fun scan() {
        if (_ui.value.scanning) return
        _ui.value = _ui.value.copy(scanning = true, message = "Đang tìm thiết bị UPnP / WiiM…")
        scope.launch {
            val found = runCatching { discovery().discover(SsdpScanner.localIpv4(), 4000) }.getOrDefault(emptyList())
            found.forEach { registry.upsert(it) }
            persist()
            AppLog.i(TAG, "quét: ${found.size} thiết bị (LinkPlay + UPnP)")
            val cur = _ui.value
            _ui.value = cur.copy(scanning = false, devices = registry.all(),
                message = if (found.isEmpty() && registry.size() == 0) "Không thấy thiết bị UPnP/WiiM. Kiểm tra cùng mạng, hoặc nhập địa chỉ IP." else "")
            if (found.isNotEmpty() && cur.selected.isEmpty()) select(found[0].uuid)
        }
    }

    /** Typed or cached IP: identify through HTTPS getStatusEx (no multicast needed). Private LAN addresses only. */
    fun addByIp(ip: String) {
        val host = ip.trim()
        if (!WiiMEndpointResolver.isPrivateLanHost(host)) { _ui.value = _ui.value.copy(message = "Địa chỉ IP không hợp lệ (cần IP mạng nội bộ, ví dụ 192.168.x.x)."); return }
        _ui.value = _ui.value.copy(scanning = true, message = "Đang kết nối $host…")
        scope.launch {
            val d = runCatching { discovery().identify(host) }.getOrNull()
            if (d == null) { _ui.value = _ui.value.copy(scanning = false, message = "Không kết nối được $host (không phải thiết bị UPnP/WiiM?)."); return@launch }
            registry.upsert(d); persist()
            _ui.value = _ui.value.copy(scanning = false, devices = registry.all(), message = "")
            select(d.uuid)
        }
    }

    fun forget(uuid: String) {
        registry.remove(uuid)
        if (_ui.value.selected == uuid) { stopMonitor(); _ui.value = _ui.value.copy(selected = "", snapshot = WiiMSnapshot.INITIAL) }
        publishDevices(); persist()
    }

    /** Leaves the current device (it stays saved) so the device list is shown again. */
    @Synchronized fun deselect() {
        stopMonitor(); libraryReset()
        _ui.value = _ui.value.copy(selected = "", snapshot = WiiMSnapshot.INITIAL, queue = null, queueLoading = false)
        persist()
    }

    @Synchronized fun select(uuid: String) {
        val d = registry.get(uuid) ?: return
        stopMonitor(); libraryReset()
        queueTitle = ""
        _ui.value = _ui.value.copy(selected = uuid, snapshot = WiiMSnapshot.INITIAL, message = "", queue = null, queueLoading = false)
        persist()
        if (!started) return
        if (d.isUpnp) { selectUpnp(uuid, d); return }
        upnpActive = false
        val t = runCatching { JdkWiiMTransport(d.host, d.certSha256) }.getOrNull() ?: run { _ui.value = _ui.value.copy(message = "Địa chỉ thiết bị không hợp lệ."); return }
        transport = t; monitorUuid = uuid
        val m = WiiMStatusMonitor(t) { snap -> onSnapshot(uuid, t, snap) }
        controller = WiiMPlaybackController(t)
        monitor = m; m.start()
        // optional UPnP events: only a hint to poll right now; polling stays the source of truth
        events = WiiMEventClient(d.host) { m.pollNow() }.also { it.start() }
    }

    /** Generic UPnP AV renderer: read its description (control URLs), then poll AVTransport/RenderingControl. No events, no WiiM queue. */
    private fun selectUpnp(uuid: String, d: WiiMDevice) {
        upnpActive = true; monitorUuid = uuid
        scope.launch {
            val client = runCatching { UpnpAvClient.create(d.location, DeviceDescriptionParser.parse(JdkPlainHttp.get(d.location, 3000))!!) }.getOrNull()
            synchronized(this@WiiMHub) {
                if (!started || monitorUuid != uuid) return@launch
                if (client == null) { _ui.value = _ui.value.copy(snapshot = WiiMSnapshot(WiiMSnapshot.Connection.OFFLINE, null, com.grape.play.wiim.model.WiiMTrackMetadata.EMPTY, com.grape.play.wiim.model.WiiMAudioInfo.UNKNOWN, 3, System.currentTimeMillis(), 0)); rescanSelected(); return@launch }
                controller = UpnpPlaybackController(client)
                val m = WiiMStatusMonitor(UpnpPollEngine(client) { System.currentTimeMillis() }) { snap -> onSnapshot(uuid, null, snap) }
                monitor = m; m.start()
            }
        }
    }

    private fun onSnapshot(uuid: String, t: JdkWiiMTransport?, snap: WiiMSnapshot) {
        if (uuid != monitorUuid) return
        _ui.value = _ui.value.copy(snapshot = snap)
        autoAdvance(snap)
        // Remember the pinned certificate after the first successful contact.
        val d = registry.get(uuid)
        val pin = t?.pinnedSha256()
        if (d != null && pin != null && d.certSha256 == null && snap.connection == WiiMSnapshot.Connection.ONLINE) { registry.upsert(d.withCert(pin)); persist(); publishDevices() }
        if (snap.connection == WiiMSnapshot.Connection.OFFLINE) rescanSelected()
        // The queue changes rarely: re-read it when the playing title changes (and once after connecting).
        if (t != null && snap.connection == WiiMSnapshot.Connection.ONLINE && snap.track.title != queueTitle) { queueTitle = snap.track.title; refreshQueue() }
    }

    /** Re-reads the device's play queue in the background (read-only). No-op while a read is running. */
    fun refreshQueue() {
        val d = registry.get(monitorUuid) ?: return
        if (d.isUpnp) return
        if (!queueBusy.compareAndSet(false, true)) return
        _ui.value = _ui.value.copy(queueLoading = true)
        scope.launch {
            try {
                val q = WiiMQueueClient(d.host).fetch()
                // A device that says it has no playlist (plicount 0: it plays a DLNA-pushed track) has no queue: drop the stale one instead of keeping it.
                if (monitorUuid == d.uuid) _ui.update { it.copy(queue = q ?: (if (it.snapshot.playback?.queueCount == 0) null else it.queue), queueLoading = false) }
            } finally { queueBusy.set(false); if (monitorUuid != d.uuid) _ui.value = _ui.value.copy(queueLoading = false) }
        }
    }

    /** Re-resolve the selected device by uuid (DHCP change). Rate-limited to once per 60 s. */
    private fun rescanSelected() {
        val now = System.currentTimeMillis()
        if (now - lastRescanAt < 60_000L || !started) return
        lastRescanAt = now
        val uuid = _ui.value.selected
        scope.launch {
            val found = runCatching { discovery().discover(SsdpScanner.localIpv4(), 4000) }.getOrDefault(emptyList())
            val me = found.firstOrNull { it.uuid == uuid } ?: return@launch
            val old = registry.get(uuid)
            if (old != null && old.host != me.host) {
                AppLog.i(TAG, "thiết bị đổi địa chỉ")
                registry.upsert(me.withCert(old.certSha256)); persist()
                withContext(Dispatchers.Main) { if (started && _ui.value.selected == uuid) select(uuid) }
            }
        }
    }

    private fun stopMonitor() { events?.stop(); events = null; monitor?.stop(); monitor = null; transport = null; controller = null; upnpActive = false; monitorUuid = ""; volTarget = -1; queueTitle = "" }

    private fun discovery(): WiiMDiscovery = WiiMDiscovery(scanner())

    private fun scanner(): SsdpScanner {
        val wifi = app.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val guard = object : SsdpScanner.MulticastGuard {
            private var lock: WifiManager.MulticastLock? = null
            override fun acquire() { lock = runCatching { wifi?.createMulticastLock("grapeplay-wiim")?.also { it.setReferenceCounted(false); it.acquire() } }.getOrNull() }
            override fun release() { runCatching { lock?.release() }; lock = null }
        }
        return SsdpScanner(guard)
    }

    // ---------- control (Phase 4) ----------
    private fun exec(f: (PlaybackControl) -> WiiMCommandResult) {
        val c = controller
        if (c == null || _ui.value.snapshot.connection != WiiMSnapshot.Connection.ONLINE) { _ui.value = _ui.value.copy(notice = WiiMCommandResult.UNREACHABLE); return }
        ctl.execute {
            val r = f(c)
            _ui.value = _ui.value.copy(notice = if (r == WiiMCommandResult.OK) null else r)
            if (r != WiiMCommandResult.OK) AppLog.w(TAG, "lệnh điều khiển: $r")
            monitor?.pollNow()
        }
    }
    /** Starts the 1-based queue entry [index] on the device (queue list: OK on a row). */
    fun playQueueIndex(index: Int) {
        val d = registry.get(monitorUuid)
        if (d == null || d.isUpnp || _ui.value.snapshot.connection != WiiMSnapshot.Connection.ONLINE) { _ui.value = _ui.value.copy(notice = WiiMCommandResult.UNREACHABLE); return }
        ctl.execute {
            val r = WiiMQueueClient(d.host).play(index)
            _ui.value = _ui.value.copy(notice = if (r == WiiMCommandResult.OK) null else r)
            if (r != WiiMCommandResult.OK) AppLog.w(TAG, "phát bài $index: $r")
            monitor?.pollNow()
            // the highlighted row follows LastPlayIndex: re-read the queue shortly after the device switched track
            if (r == WiiMCommandResult.OK) scope.launch { kotlinx.coroutines.delay(1500); refreshQueue() }
        }
    }
    fun playPause() { val playing = _ui.value.snapshot.playback?.isPlaying == true; exec { if (playing) it.pause() else it.resume() } }
    fun next() { if (!appQueueStep(+1)) exec { it.next() } }
    fun previous() { if (!appQueueStep(-1)) exec { it.previous() } }

    /** True when the app queue drives the device (the device has no queue of its own) and the step was started. */
    private fun appQueueStep(delta: Int): Boolean {
        val u = _ui.value
        val dq = u.queue
        if (u.appQueue.isEmpty() || u.appIndex < 0 || (dq != null && !dq.isEmpty())) return false
        if (u.lib.playingUrl != u.appQueue.getOrNull(u.appIndex)?.url) return false   // something else is playing now
        val to = u.appIndex + delta
        if (to !in u.appQueue.indices) return delta < 0   // previous at the first track: restart it
        playAppQueue(to)
        return true
    }

    private var lastPlayAt = 0L; private var lastPlayPos = 0L; private var lastPlayDur = 0L; private var advancing = false
    /** The device went from playing near the end of an app-queue track to stopped: start the next queued track. */
    private fun autoAdvance(snap: WiiMSnapshot) {
        val p = snap.playback ?: return
        val u = _ui.value
        if (p.isPlaying) { lastPlayAt = System.currentTimeMillis(); lastPlayPos = snap.estimatedPositionMs(lastPlayAt); lastPlayDur = p.durationMs; advancing = false; return }
        if ((p.status != WiiMPlaybackState.Status.STOP && p.status != WiiMPlaybackState.Status.NONE) || advancing) return
        if (lastPlayDur <= 0 || lastPlayPos < lastPlayDur - 5000 || System.currentTimeMillis() - lastPlayAt > 8000) return
        val dq = u.queue
        if (u.appIndex < 0 || u.appIndex + 1 >= u.appQueue.size || (dq != null && !dq.isEmpty())) return
        if (u.lib.playingUrl != u.appQueue[u.appIndex].url) return
        advancing = true
        playAppQueue(u.appIndex + 1)
    }
    fun seekBy(deltaMs: Long) {
        val s = _ui.value.snapshot; val p = s.playback ?: return
        val pos = s.estimatedPositionMs(System.currentTimeMillis()).coerceAtLeast(0)
        exec { it.seekToMs(pos + deltaMs, p.durationMs) }
    }
    private var loopBeforeOne = 0
    /** Repeat-one on = loopmode 1 (confirmed on hardware); off = back to the value it had before (default 0). */
    fun toggleRepeatOne() {
        val cur = _ui.value.snapshot.playback?.loopRaw ?: return
        val on = cur == 1 || cur == 5
        val target = if (on) loopBeforeOne else { loopBeforeOne = if (cur in -1..5) cur else 0; 1 }
        exec { it.setLoopRaw(target) }
    }
    private fun loopNow(): com.grape.play.wiim.api.WiiMLoopMode.Mode? {
        val raw = _ui.value.snapshot.playback?.loopRaw ?: return null
        return com.grape.play.wiim.api.WiiMLoopMode.decode(com.grape.play.wiim.api.WiiMLoopMode.Scheme.WIIM2MQTT, raw)
    }
    /** Shuffle button: flips shuffle, keeps the repeat state (loopmode 0..5 as the WiiM Ultra echoes it back). */
    fun toggleShuffle() { val m = loopNow() ?: return; exec { it.setLoopRaw(com.grape.play.wiim.api.WiiMLoopMode.raw(m.repeat, !m.shuffle)) } }
    /** Repeat button: off → all → one → off, keeps shuffle. */
    fun cycleRepeat() { val m = loopNow() ?: return; exec { it.setLoopRaw(com.grape.play.wiim.api.WiiMLoopMode.raw(com.grape.play.wiim.api.WiiMLoopMode.nextRepeat(m.repeat), m.shuffle)) } }
    fun toggleMute() { val muted = _ui.value.snapshot.playback?.mute == 1; exec { it.setMute(!muted) } }
    /** +/- [delta] percent from the latest known (or already queued) volume; presses within 150 ms are coalesced into one command. */
    fun volumeBy(delta: Int) {
        val base = if (volTarget >= 0) volTarget else (_ui.value.snapshot.playback?.volume ?: -1)
        if (base < 0) return
        volTarget = (base + delta).coerceIn(0, 100)
        if (volQueued.compareAndSet(false, true)) ctl.schedule({
            val v = volTarget; volQueued.set(false); volTarget = -1
            if (v >= 0) exec { it.setVolume(v) }
        }, 150, java.util.concurrent.TimeUnit.MILLISECONDS)
    }

    // ---------- artwork ----------
    private val art = object : LruCache<String, Bitmap>(24 * 1024 * 1024) { override fun sizeOf(k: String, v: Bitmap) = v.byteCount }

    /** Cover from the selected device (https on the device itself, same pinned certificate). Cached by URL; downsampled to ~[maxPx]. Null on any failure. */
    private fun rebaseArt(raw: String): String = registry.get(monitorUuid)?.host?.let { WiiMEndpointResolver.rebaseLoopbackArt(raw, it) } ?: raw

    // Queue art whose URL is dead (the device's USB media server was re-indexed since the playlist was saved): look the track up in that server's own
    // ContentDirectory (read-only Search) and use its current cover. Resolved results are remembered; at most two lookups run at once.
    private val artFix = java.util.concurrent.ConcurrentHashMap<String, List<String>>()
    private val dirByOrigin = HashMap<String, UpnpContentClient>()
    private val artSlots = kotlinx.coroutines.sync.Semaphore(2)

    /** Cover of a device-queue track: its own art URL, else the one found by title in the media server that hosts it. */
    suspend fun queueCover(t: com.grape.play.wiim.model.WiiMQueueTrack, maxPx: Int = 160): Bitmap? {
        cover(t.artUrl, maxPx)?.let { return it }
        if (t.title.isEmpty()) return null
        val key = monitorUuid + "|" + t.title + "|" + t.artist + "|" + t.album
        val fixed = artFix[key] ?: artSlots.withPermit { artFix[key] ?: resolveArt(t)?.also { artFix[key] = it } } ?: return null
        for (u in fixed) cover(u, maxPx)?.let { return it }
        return null
    }

    /** Empty = the server answered and has no usable cover; null = could not ask (offline, no ContentDirectory): not remembered. */
    private suspend fun resolveArt(t: com.grape.play.wiim.model.WiiMQueueTrack): List<String>? = withContext(Dispatchers.IO) {
        // The server that hosts the art, or - when the track's art lives in the device's own https cache - a media server already found, else the device's DLNA port.
        val u = runCatching { java.net.URL(rebaseArt(t.artUrl)) }.getOrNull()
        val devHost = registry.get(monitorUuid)?.host
        val origin = if (u != null && u.protocol == "http" && u.port > 0) "http://" + u.host + ":" + u.port
            else synchronized(dirByOrigin) { dirByOrigin.keys.firstOrNull() } ?: devHost?.let { "http://$it:8200" } ?: return@withContext null
        val client = synchronized(dirByOrigin) {
            dirByOrigin[origin] ?: runCatching { val loc = "$origin/rootDesc.xml"; UpnpContentClient.create(loc, DeviceDescriptionParser.parse(JdkPlainHttp.get(loc, 3000))!!) }.getOrNull()?.also { dirByOrigin[origin] = it }
        } ?: return@withContext null
        val page = client.searchTitle(t.title, 20) ?: return@withContext null
        UpnpContentClient.pickArts(page.entries, t.title, t.artist, t.album)
    }

    suspend fun cover(rawUrl: String, maxPx: Int = 1024): Bitmap? = withContext(Dispatchers.IO) {
        if (rawUrl.isEmpty()) return@withContext null
        // tracks from the device's own media server carry loopback art URLs (127.0.0.1:8200): point them at the device
        val url = rebaseArt(rawUrl)
        val key = "$url#$maxPx"
        art.get(key)?.let { return@withContext it }
        val t = transport
        val host = runCatching { java.net.URL(url).host }.getOrDefault("")
        val onDevice = t != null && host == t.host() && url.startsWith("https://")
        // Art hosted by the device itself (https) goes through its pinned transport. Other art (the device's media server on :8200, a NAS) is plain http on the private LAN only
        // (JdkPlainHttp refuses anything else), no redirects, size-capped.
        if (!onDevice && !url.startsWith("http://")) return@withContext null
        runCatching {
            val bytes = if (onDevice) t!!.getBytes(url, (16 * 1024 * 1024)) else JdkPlainHttp.getBytes(url, 8000, (16 * 1024 * 1024))
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
            var s = 1; while (o.outWidth / (s * 2) >= maxPx && o.outHeight / (s * 2) >= maxPx) s *= 2
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = s })?.also { art.put(key, it) }
        }.getOrNull()
    }

    // ---------- music library (UPnP media servers) ----------
    private var libClient: UpnpContentClient? = null
    private val libGen = java.util.concurrent.atomic.AtomicInteger()
    private val playClients = java.util.concurrent.ConcurrentHashMap<String, UpnpAvClient>()
    private fun lib(f: (LibraryUi) -> LibraryUi) { _ui.update { it.copy(lib = f(it.lib)) } }

    /** Opens the library the selected device publishes (its own ContentDirectory). Called when the Library page opens; no network scan. */
    fun libraryLoad() {
        val d = registry.get(_ui.value.selected) ?: return
        val l = _ui.value.lib
        if (l.loading || l.available == true && l.entries.isNotEmpty()) return
        val gen = libGen.incrementAndGet()
        lib { LibraryUi(loading = true) }
        scope.launch {
            // WiiM/LinkPlay presets first (one quick HTTPS call); generic UPnP devices have none
            val presets = if (d.isUpnp) emptyList() else transport?.let { WiiMPresetClient(it).fetch() } ?: emptyList()
            if (gen != libGen.get()) return@launch
            lib { it.copy(presets = presets) }
            val loc = if (d.isUpnp) d.location else "http://${d.host}:49152/description.xml"
            val c = runCatching { UpnpContentClient.create(loc, DeviceDescriptionParser.parse(JdkPlainHttp.get(loc, 3000))!!) }.getOrNull()
            if (gen != libGen.get()) return@launch
            libClient = c
            if (c == null) { lib { it.copy(available = false, loading = false, message = if (it.presets.isEmpty()) "Thiết bị này không công bố thư viện nhạc qua UPnP (không có ContentDirectory)." else "WiiM không công bố thư viện qua UPnP: đây là các Preset đã lưu trên thiết bị. Bấm OK để phát, danh sách bài sẽ hiện ở “Danh sách phát”.") }; return@launch }
            lib { it.copy(available = true) }
            loadFolder(gen, "0", 0, append = false)
        }
    }

    /** Starts WiiM preset [p] on the selected device (OK on a preset row). */
    fun libraryPlayPreset(p: WiiMPreset) {
        val t = transport
        if (t == null || _ui.value.snapshot.connection != WiiMSnapshot.Connection.ONLINE) { _ui.value = _ui.value.copy(notice = WiiMCommandResult.UNREACHABLE); return }
        ctl.execute {
            val r = WiiMPresetClient(t).play(p.number)
            _ui.value = _ui.value.copy(notice = if (r == WiiMCommandResult.OK) null else r)
            if (r != WiiMCommandResult.OK) AppLog.w(TAG, "preset ${p.number}: $r")
            monitor?.pollNow()
            if (r == WiiMCommandResult.OK) scope.launch { kotlinx.coroutines.delay(1500); refreshQueue() }
        }
    }

    private fun libraryReset() { libGen.incrementAndGet(); libClient = null; _ui.update { it.copy(lib = LibraryUi(), appQueue = emptyList(), appIndex = -1) } }

    private fun loadFolder(gen: Int, id: String, start: Int, append: Boolean) {
        val c = libClient ?: return
        lib { it.copy(loading = true, message = "") }
        val page = c.browse(id, start, 100)
        if (gen != libGen.get()) return
        if (page == null) { lib { it.copy(loading = false, message = "Không đọc được thư mục (máy chủ không phản hồi).") }; return }
        lib { it.copy(loading = false, entries = if (append) it.entries + page.entries else page.entries, total = page.total, message = if (page.entries.isEmpty() && !append) "Thư mục trống." else "") }
    }

    /** Opens the sub-folder [e] (OK on a folder row). */
    fun libraryOpen(e: UpnpContentClient.Entry) {
        if (!e.container) return
        val gen = libGen.incrementAndGet()
        lib { it.copy(path = it.path + (e.id to e.title), entries = emptyList(), total = 0) }
        scope.launch { loadFolder(gen, e.id, 0, append = false) }
    }

    /** One level up inside the device's library. False at its root (nothing to go back to: the caller leaves the page). */
    fun libraryUp(): Boolean {
        val l = _ui.value.lib
        if (l.path.isEmpty()) return false
        val gen = libGen.incrementAndGet()
        val np = l.path.dropLast(1)
        lib { it.copy(path = np, entries = emptyList(), total = 0) }
        scope.launch { loadFolder(gen, np.lastOrNull()?.first ?: "0", 0, append = false) }
        return true
    }

    fun libraryMore() {
        val l = _ui.value.lib
        if (l.loading || l.available != true || l.entries.size >= l.total) return
        val gen = libGen.get()
        scope.launch { loadFolder(gen, l.path.lastOrNull()?.first ?: "0", l.entries.size, append = true) }
    }

    /** Plays the library track [e] on the selected device (OK on a track row) and makes the folder's playable tracks the app queue. */
    fun libraryPlay(e: UpnpContentClient.Entry) {
        val tracks = _ui.value.lib.entries.filter { it.playable() }
        val i = tracks.indexOfFirst { it.id == e.id }
        if (i >= 0) { _ui.update { it.copy(appQueue = tracks, appIndex = i) }; playAppQueue(i) }
        else { _ui.update { it.copy(appQueue = listOf(e), appIndex = 0) }; playAppQueue(0) }
    }

    /** Starts app-queue entry [i] (0-based): SetAVTransportURI + Play with the server's DIDL metadata. */
    fun playAppQueue(i: Int) {
        val e = _ui.value.appQueue.getOrNull(i) ?: return
        val d = registry.get(monitorUuid)
        if (!e.playable() || d == null || _ui.value.snapshot.connection != WiiMSnapshot.Connection.ONLINE) { _ui.value = _ui.value.copy(notice = WiiMCommandResult.UNREACHABLE); return }
        _ui.update { it.copy(appIndex = i, lib = it.lib.copy(playingUrl = e.url)) }
        ctl.execute {
            val r = avClient(d)?.playUri(e.url, e.itemXml) ?: WiiMCommandResult.FAILED
            _ui.value = _ui.value.copy(notice = if (r == WiiMCommandResult.OK) null else r)
            if (r != WiiMCommandResult.OK) AppLog.w(TAG, "phát từ thư viện: $r")
            monitor?.pollNow()
        }
    }

    /** AVTransport client of a device: its description URL for generic UPnP, the standard :49152 description for LinkPlay/WiiM. Cached per uuid@host. */
    private fun avClient(d: WiiMDevice): UpnpAvClient? {
        val key = d.uuid + "@" + d.host
        playClients[key]?.let { return it }
        val loc = if (d.isUpnp) d.location else "http://${d.host}:49152/description.xml"
        val c = runCatching { UpnpAvClient.create(loc, DeviceDescriptionParser.parse(JdkPlainHttp.get(loc, 3000))!!) }.getOrNull() ?: return null
        playClients[key] = c
        return c
    }
}
