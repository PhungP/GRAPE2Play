@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.grape.play.wiim.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.grape.play.*
import com.grape.play.wiim.model.WiiMPlaybackState
import com.grape.play.wiim.monitor.WiiMSnapshot
import com.grape.play.wiim.net.WiiMHub
import kotlinx.coroutines.delay

private fun s(vi: String, en: String) = if (Lang.en.value) en else vi

private fun mmss(ms: Long) = if (ms < 0) "–:––" else fmt(ms)

private fun stateText(p: WiiMPlaybackState?) = when (p?.status) {
    WiiMPlaybackState.Status.PLAY -> s("Đang phát", "Playing")
    WiiMPlaybackState.Status.PAUSE -> s("Tạm dừng", "Paused")
    WiiMPlaybackState.Status.LOADING -> s("Đang tải…", "Loading…")
    WiiMPlaybackState.Status.STOP, WiiMPlaybackState.Status.NONE -> s("Không phát", "Idle")
    else -> "—"
}

private fun connText(c: WiiMSnapshot.Connection) = when (c) {
    WiiMSnapshot.Connection.CONNECTING -> s("Đang kết nối…", "Connecting…")
    WiiMSnapshot.Connection.ONLINE -> s("Trực tuyến", "Online")
    WiiMSnapshot.Connection.DEGRADED -> s("Kết nối chập chờn", "Unstable connection")
    WiiMSnapshot.Connection.OFFLINE -> s("Mất kết nối — đang thử lại", "Offline — retrying")
}

/** "44.1 kHz · 16-bit · 717 kbps" from getMetaInfo; "" when the device reports nothing. */
private fun formatLine(a: com.grape.play.wiim.model.WiiMAudioInfo): String {
    if (!a.isKnown()) return ""
    val parts = ArrayList<String>()
    if (a.sampleRateHz > 0) parts += khz(a.sampleRateHz)
    if (a.bitDepth > 0) parts += "${a.bitDepth}-bit"
    if (a.bitRateKbps > 0) parts += "${a.bitRateKbps} kbps"
    return parts.joinToString(" · ")
}

/**
 * WiiM Mode screen (Phase 3: read-only). Independent of the Audio Engine: it imports nothing from Playback/Renderers.
 * TV: left rail + two columns (devices | now playing). Phone: one scrolling column. Everything is reachable with the D-pad.
 */
@Composable
fun WiiMScreen(onNav: (Screen) -> Unit) {
    val ctx = LocalContext.current.applicationContext
    val owner = LocalLifecycleOwner.current
    val compact = LocalCompact.current
    val ui by WiiMHub.ui.collectAsState()
    val hasDevice = ui.devices.any { it.uuid == ui.selected }
    // Once a device is chosen the screen shows its now-playing view full size; "devices" is a side trip.
    var picking by rememberSaveable { mutableStateOf(false) }
    val showDevices = picking || !hasDevice
    BackHandler { if (picking && hasDevice) picking = false else onNav(if (compact) Screen.LIB else Screen.NOW) }

    // Poll only while this screen is visible and the app is resumed.
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME) WiiMHub.start(ctx) else if (e == Lifecycle.Event.ON_PAUSE) WiiMHub.stop()
        }
        owner.lifecycle.addObserver(obs)
        if (owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) WiiMHub.start(ctx)
        onDispose { owner.lifecycle.removeObserver(obs); WiiMHub.stop() }
    }

    val body: @Composable (Modifier) -> Unit = { m ->
        if (showDevices) DevicesPage(ui, compact, hasDevice, { picking = false }, m)
        else NowFull(ui, compact, { picking = true }, m)
    }
    if (compact) Box(Modifier.fillMaxSize()) { body(Modifier.fillMaxSize()) }
    else Box(Modifier.fillMaxSize().pageBg()) {
        // WiiM mode on TV: no menu rail, just the brand mark in the top-left corner (Back leaves the screen).
        body(Modifier.fillMaxSize())
        Row(Modifier.align(Alignment.TopStart).padding(start = 28.dp, top = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GrapeLogo(Modifier.size(44.dp))
            Wordmark(18)
        }
    }
}

@Composable
private fun DevicesPage(ui: WiiMUi2, compact: Boolean, hasDevice: Boolean, onDone: () -> Unit, modifier: Modifier) {
    Column(modifier.verticalScroll(rememberScrollState()).padding(if (compact) PaddingValues(horizontal = 14.dp) else PaddingValues(start = 40.dp, end = 40.dp, top = 84.dp, bottom = 22.dp)), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        PageHeader("WiiM", s("Theo dõi và điều khiển thiết bị WiiM trên mạng nội bộ", "Monitor and control WiiM devices on your network"))
        if (hasDevice) GhostButton(s("← Quay lại đang phát", "← Back to now playing")) { onDone() }
        DevicesPanel(ui, Modifier.fillMaxWidth(), onDone)
        ScrollTail()
    }
}

@Composable
private fun DevicesPanel(ui: WiiMUi2, modifier: Modifier, onPicked: () -> Unit) = Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
    SectionLabel(s("THIẾT BỊ", "DEVICES"))
    if (ui.devices.isEmpty()) T(s("Chưa có thiết bị. Bấm “Tìm thiết bị” hoặc nhập địa chỉ IP.", "No devices yet. Press “Find devices” or enter an IP address."), 15, C.Muted, lines = 3)
    ui.devices.forEach { d ->
        val sel = d.uuid == ui.selected
        Focusable({ WiiMHub.select(d.uuid); onPicked() }, Modifier.fillMaxWidth(), RoundedCornerShape(12.dp), selected = sel) {
            Row(Modifier.fillMaxWidth().padding(14.dp, 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    T(d.name, 19, if (sel) C.Gold else C.Text, bold = sel, lines = 1)
                    T("${d.project} · ${d.firmware} · ${d.host}", 13, C.Muted, lines = 1)
                }
                if (sel) Tag(s("ĐANG CHỌN", "SELECTED"))
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        GhostButton(if (ui.scanning) s("Đang tìm…", "Searching…") else s("Tìm thiết bị", "Find devices")) { WiiMHub.scan() }
        val sel = ui.devices.firstOrNull { it.uuid == ui.selected }
        if (sel != null) GhostButton(s("Quên thiết bị", "Forget device"), color = C.Muted) { WiiMHub.forget(sel.uuid) }
    }
    var ip by remember { mutableStateOf("") }
    Field(s("Địa chỉ IP (nếu không tự tìm thấy)", "IP address (if not found automatically)"), ip, { ip = it.take(15) })
    GhostButton(s("Kết nối theo IP", "Connect by IP")) { WiiMHub.addByIp(ip) }
    if (ui.message.isNotEmpty()) T(ui.message, 14, C.Gold, lines = 3)
    T(s("GRAPE2Play chỉ điều khiển và theo dõi WiiM; WiiM tự giải mã và phát. Âm thanh không đi qua bộ máy âm thanh của GRAPE2Play.", "GRAPE2Play only controls and monitors WiiM; WiiM decodes and plays by itself. Audio does not go through GRAPE2Play's audio engine."), 12, C.Muted, lines = 4)
}

@Composable
private fun Cover(art: String?, modifier: Modifier) {
    val bmp by produceState<android.graphics.Bitmap?>(null, art) { value = null; value = if (art.isNullOrEmpty()) null else WiiMHub.cover(art) }
    Box(modifier.clip(RoundedCornerShape(12.dp)).background(C.Panel).border(1.dp, C.Line, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
        val b = bmp
        if (b != null) Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else T("♪", 72, C.Dim)
    }
}

@Composable
private fun DeviceBar(ui: WiiMUi2, compact: Boolean, onSwitch: () -> Unit) {
    val sel = ui.devices.firstOrNull { it.uuid == ui.selected }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.Speaker, null, tint = C.Gold, modifier = Modifier.size(22.dp))
        T(sel?.name ?: "WiiM", 18, C.Gold, bold = true, lines = 1, modifier = Modifier.weight(1f, fill = false))
        Tag(connText(ui.snapshot.connection), if (ui.snapshot.connection == WiiMSnapshot.Connection.ONLINE) C.Gold else C.Muted)
        Spacer(Modifier.weight(1f))
        GhostButton(if (compact) s("Đổi", "Switch") else s("Đổi thiết bị", "Switch device"), color = C.Muted) { onSwitch() }
    }
}

@Composable
private fun NowFull(ui: WiiMUi2, compact: Boolean, onSwitch: () -> Unit, modifier: Modifier) {
    val snap = ui.snapshot; val p = snap.playback; val t = snap.track
    val online = snap.connection == WiiMSnapshot.Connection.ONLINE
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(p?.status) { while (p?.isPlaying == true) { now = System.currentTimeMillis(); delay(500) } }
    val queue = ui.queue
    val cur = queue?.highlight(t.title) ?: 0
    val list = rememberLazyListState()
    // TV/tablet: the queue has its own list (item 0 = header): keep the current track in view. Phone: the page scrolls as a whole, leave it alone.
    LaunchedEffect(cur, queue?.tracks?.size) { if (!compact && cur > 0) list.scrollToItem(if (cur <= 2) 0 else cur - 1) }

    val info: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            T(t.title.ifEmpty { if (p?.isPlaying == true || p?.status == WiiMPlaybackState.Status.PAUSE) s("(không rõ tên bài)", "(unknown title)") else stateText(p) }, if (compact) 26 else 32, serif = true, lines = 2)
            if (t.artist.isNotEmpty()) T(t.artist, if (compact) 18 else 24, C.Gold, lines = 1)
            if (t.album.isNotEmpty()) T(t.album, if (compact) 14 else 19, C.Muted, lines = 1)
            val fl = formatLine(snap.audio)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (fl.isNotEmpty()) Tag(fl)
                if (p != null) T(stateText(p) + (if (p.volume >= 0) " · ${s("Âm lượng", "Volume")} ${p.volume}${if (p.mute == 1) " (${s("tắt tiếng", "muted")})" else ""}" else ""), 14, C.Muted)
            }
        }
    }
    val progress: @Composable () -> Unit = {
        if (p != null && p.durationMs > 0) {
            val pos = snap.estimatedPositionMs(now).coerceAtLeast(0)
            val frac = (pos.toFloat() / p.durationMs).coerceIn(0f, 1f)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(C.Dim)) { Box(Modifier.fillMaxWidth(frac).fillMaxHeight().background(C.Gold)) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { T(mmss(pos), 14, C.Muted); T(mmss(p.durationMs), 14, C.Muted) }
            }
        }
    }
    val controls: @Composable () -> Unit = { if (p != null) Controls(p, online, ui.notice) }
    val listItems: androidx.compose.foundation.lazy.LazyListScope.() -> Unit = {
        item(key = "qhead") { QueueHeader(ui) }
        if (queue != null) items(queue.tracks, key = { it.index }) { k -> QueueRow(k, k.index == cur) }
        if (queue != null && queue.total > queue.tracks.size) item(key = "qmore") { T(s("… và ${queue.total - queue.tracks.size} bài nữa", "… and ${queue.total - queue.tracks.size} more"), 13, C.Muted, modifier = Modifier.padding(8.dp)) }
        item(key = "qtail") { ScrollTail() }
    }

    if (compact) {
        // Phone: one scrolling list; the cover fills the width.
        LazyColumn(modifier.padding(horizontal = 14.dp), state = list, verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(vertical = 12.dp)) {
            item { DeviceBar(ui, compact, onSwitch) }
            item { Cover(t.artUrl, Modifier.fillMaxWidth().aspectRatio(1f).widthIn(max = 420.dp)) }
            item { info() }
            item { progress() }
            item { controls() }
            listItems()
        }
    } else {
        // TV / tablet, WiiM-app style: colour wash from the cover behind everything. Left: cover with the track info,
        // progress and controls underneath. Right: the queue only (device bar sits in the top strip next to the logo).
        Box(modifier) {
            Ambient(t.artUrl, Modifier.fillMaxSize())
            Row(Modifier.fillMaxSize().padding(start = 40.dp, end = 40.dp, top = 64.dp, bottom = 18.dp), horizontalArrangement = Arrangement.spacedBy(40.dp)) {
                // Left: one centred column as wide as the cover (cover as big as the height allows), everything below shares that width.
                BoxWithConstraints(Modifier.weight(0.5f).fillMaxHeight()) {
                    val side = minOf(maxWidth, maxHeight - 300.dp)
                    Column(Modifier.width(side).align(Alignment.Center), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Cover(t.artUrl, Modifier.size(side).shadow(28.dp, RoundedCornerShape(16.dp), clip = false))
                        TvInfo(ui)
                        progress()
                        if (p != null) TvControls(p, online, ui.notice)
                    }
                }
                Column(Modifier.weight(0.5f).fillMaxHeight().clip(RoundedCornerShape(18.dp)).background(Color(0x59000000)).padding(horizontal = 10.dp)) {
                    LazyColumn(Modifier.fillMaxSize(), state = list, verticalArrangement = Arrangement.spacedBy(2.dp)) { listItems() }
                }
            }
            Box(Modifier.align(Alignment.TopEnd).width(640.dp).padding(end = 40.dp, top = 14.dp)) { DeviceBar(ui, compact, onSwitch) }
        }
    }
}

/** Soft colour wash taken from the cover (tiny bitmap, smooth-scaled = blur on every API level) under a dark veil. */
@Composable
private fun Ambient(art: String?, modifier: Modifier) {
    val bmp by produceState<android.graphics.Bitmap?>(null, art) {
        value = null
        if (!art.isNullOrEmpty()) value = WiiMHub.cover(art, 96)?.let { b -> runCatching { android.graphics.Bitmap.createScaledBitmap(android.graphics.Bitmap.createScaledBitmap(b, 48, 48, true), 10, 10, true) }.getOrNull() }
    }
    Box(modifier.background(Color(0xFF07050C))) {
        val b = bmp
        if (b != null) Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.Medium, alpha = 0.9f)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x99000000), Color(0xE6050309)))))
    }
}

private fun noticeText(n: com.grape.play.wiim.control.WiiMCommandResult?) = when (n) {
    null, com.grape.play.wiim.control.WiiMCommandResult.OK -> ""
    com.grape.play.wiim.control.WiiMCommandResult.UNSUPPORTED -> s("Thiết bị/nguồn này không hỗ trợ lệnh đó.", "This device/source does not support that command.")
    com.grape.play.wiim.control.WiiMCommandResult.FAILED -> s("Thiết bị từ chối lệnh.", "The device rejected the command.")
    com.grape.play.wiim.control.WiiMCommandResult.UNREACHABLE -> s("Không gửi được lệnh (mất kết nối).", "Could not send the command (offline).")
}

/** Centred title block under the cover: title, "artist · album", then the format badge. */
@Composable
private fun TvInfo(ui: WiiMUi2) {
    val snap = ui.snapshot; val p = snap.playback; val t = snap.track
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { T(t.title.ifEmpty { if (p?.isPlaying == true || p?.status == WiiMPlaybackState.Status.PAUSE) s("(không rõ tên bài)", "(unknown title)") else stateText(p) }, 30, serif = true, lines = 1) }
        val sub = listOf(t.artist, t.album).filter { it.isNotEmpty() }.joinToString("  ·  ")
        if (sub.isNotEmpty()) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { T(sub, 18, C.Gold, lines = 1) }
        val fl = formatLine(snap.audio)
        if (fl.isNotEmpty()) Box(Modifier.padding(top = 4.dp)) { Tag(fl) }
    }
}

/** Round control, WiiM-Ultra style: thin outline ring, light line icon; the gold focus ring comes from Focusable. */
@Composable
private fun RingBtn(icon: ImageVector, desc: String, enabled: Boolean, size: Int = 54, on: Boolean = false, onClick: () -> Unit) {
    Focusable({ if (enabled) onClick() }, Modifier.size(size.dp), RoundedCornerShape((size / 2).dp)) { f ->
        Box(Modifier.fillMaxSize().padding(3.dp).border(1.dp, if (on) C.Gold else Color(0x33FFFFFF), RoundedCornerShape(50)), contentAlignment = Alignment.Center) {
            Icon(icon, desc, tint = if (!enabled) C.Dim else if (on || f) C.Gold else Color(0xFFE9E6F0), modifier = Modifier.size((size * 0.5f).dp))
        }
    }
}

/**
 * TV transport, symmetric around the big play button: [repeat · −10 · prev] PLAY [next · +10 · mute], and under it a volume strip
 * (− bar +). D-pad: arrows move, OK activates.
 */
@Composable
private fun TvControls(p: WiiMPlaybackState, online: Boolean, notice: com.grape.play.wiim.control.WiiMCommandResult?) {
    val step = com.grape.play.wiim.control.WiiMPlaybackController.VOLUME_STEP
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            val one = p.loopRaw == 1 || p.loopRaw == 5
            RingBtn(if (one) Icons.Outlined.RepeatOneOn else Icons.Outlined.RepeatOne, if (one) s("Tắt lặp một bài", "Repeat one: off") else s("Lặp một bài", "Repeat one"), online && p.loopRaw != -99, on = one) { WiiMHub.toggleRepeatOne() }
            RingBtn(Icons.Outlined.Replay10, s("Lùi 10 giây", "Back 10 s"), online && p.durationMs > 0) { WiiMHub.seekBy(-10_000) }
            RingBtn(Icons.Outlined.SkipPrevious, s("Bài trước (hoặc về đầu bài)", "Previous (or restart track)"), online, size = 62) { WiiMHub.previous() }
            Focusable({ if (online) WiiMHub.playPause() }, Modifier.size(88.dp), RoundedCornerShape(44.dp)) { f ->
                Box(Modifier.fillMaxSize().padding(6.dp).clip(RoundedCornerShape(50)).background(if (!online) C.Dim else if (f) Color.White else Color(0xFFF2EEE6)), contentAlignment = Alignment.Center) {
                    Icon(if (p.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (p.isPlaying) s("Tạm dừng", "Pause") else s("Phát", "Play"), tint = Color(0xFF14110A), modifier = Modifier.size(46.dp))
                }
            }
            RingBtn(Icons.Outlined.SkipNext, s("Bài sau", "Next"), online, size = 62) { WiiMHub.next() }
            RingBtn(Icons.Outlined.Forward10, s("Tới 10 giây", "Forward 10 s"), online && p.durationMs > 0) { WiiMHub.seekBy(10_000) }
            RingBtn(if (p.mute == 1) Icons.Outlined.VolumeOff else Icons.Outlined.VolumeMute, s("Tắt/bật tiếng", "Mute"), online, on = p.mute == 1) { WiiMHub.toggleMute() }
        }
        if (p.volume >= 0) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            RingBtn(Icons.Outlined.VolumeDown, s("Giảm âm lượng", "Volume down"), online, size = 44) { WiiMHub.volumeBy(-step) }
            Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x33FFFFFF))) {
                Box(Modifier.fillMaxWidth((p.volume / 100f).coerceIn(0f, 1f)).fillMaxHeight().background(if (p.mute == 1) C.Dim else Color(0xFFE9E6F0)))
            }
            T("${p.volume}", 15, C.Muted, modifier = Modifier.width(34.dp))
            RingBtn(Icons.Outlined.VolumeUp, s("Tăng âm lượng", "Volume up"), online, size = 44) { WiiMHub.volumeBy(step) }
        }
        val msg = noticeText(notice)
        if (msg.isNotEmpty()) T(msg, 14, C.Gold, lines = 2)
    }
}

@Composable
private fun QueueHeader(ui: WiiMUi2) {
    val q = ui.queue
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            SectionLabel(s("DANH SÁCH BÀI TRÊN WIIM", "QUEUE ON WIIM") + (if (q != null && q.total > 0) " · ${q.total}" else ""))
            if (q != null && q.name.isNotEmpty()) T(q.name, 13, C.Muted, lines = 1)
            if (q != null && !q.isEmpty()) T(s("Bấm OK / chạm vào một bài để phát", "Press OK / tap a track to play it"), 12, C.Dim, lines = 1)
        }
        GhostButton(if (ui.queueLoading) s("Đang tải…", "Loading…") else s("Làm mới", "Refresh"), color = C.Muted) { WiiMHub.refreshQueue() }
    }
    if (q == null || q.isEmpty()) T(if (ui.queueLoading) s("Đang đọc danh sách…", "Reading the queue…") else s("WiiM chưa có danh sách bài (nguồn này có thể không cung cấp).", "No queue on the WiiM (this source may not provide one)."), 14, C.Muted, lines = 2)
}

@Composable
private fun QueueRow(k: com.grape.play.wiim.model.WiiMQueueTrack, current: Boolean) {
    // OK / tap plays this entry on the WiiM.
    Focusable({ WiiMHub.playQueueIndex(k.index) }, Modifier.fillMaxWidth(), RoundedCornerShape(10.dp), selected = current) {
        Row(Modifier.fillMaxWidth().padding(12.dp, 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            T(if (current) "▶" else k.index.toString(), 14, if (current) C.Gold else C.Dim, modifier = Modifier.width(34.dp))
            Column(Modifier.weight(1f)) {
                T(k.title.ifEmpty { s("(không tên)", "(untitled)") }, 17, if (current) C.Gold else C.Text, bold = current, lines = 1)
                val sub = listOf(k.artist, k.album).filter { it.isNotEmpty() }.joinToString(" · ")
                if (sub.isNotEmpty()) T(sub, 13, C.Muted, lines = 1)
            }
            if (k.durationMs > 0) T(mmss(k.durationMs), 13, C.Muted)
        }
    }
}

@Composable
private fun CtlBtn(icon: ImageVector, desc: String, enabled: Boolean, onClick: () -> Unit) {
    Focusable({ if (enabled) onClick() }, Modifier.size(56.dp), RoundedCornerShape(28.dp)) { f ->
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Icon(icon, desc, tint = if (!enabled) C.Dim else if (f) C.Gold else C.Text, modifier = Modifier.size(30.dp)) }
    }
}

/** Transport, seek ±10 s and volume ±5. D-pad: move with the arrows, OK activates. Disabled unless the device is online. */
@Composable
private fun Controls(p: WiiMPlaybackState, online: Boolean, notice: com.grape.play.wiim.control.WiiMCommandResult?) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CtlBtn(Icons.Filled.SkipPrevious, s("Bài trước (hoặc về đầu bài)", "Previous (or restart track)"), online) { WiiMHub.previous() }
            CtlBtn(Icons.Filled.Replay10, s("Lùi 10 giây", "Back 10 s"), online && p.durationMs > 0) { WiiMHub.seekBy(-10_000) }
            CtlBtn(if (p.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (p.isPlaying) s("Tạm dừng", "Pause") else s("Phát", "Play"), online) { WiiMHub.playPause() }
            CtlBtn(Icons.Filled.Forward10, s("Tới 10 giây", "Forward 10 s"), online && p.durationMs > 0) { WiiMHub.seekBy(10_000) }
            CtlBtn(Icons.Filled.SkipNext, s("Bài sau", "Next"), online) { WiiMHub.next() }
            val one = p.loopRaw == 1 || p.loopRaw == 5
            CtlBtn(if (one) Icons.Filled.RepeatOneOn else Icons.Filled.RepeatOne, if (one) s("Tắt lặp một bài", "Repeat one: off") else s("Lặp một bài", "Repeat one"), online && p.loopRaw != -99) { WiiMHub.toggleRepeatOne() }
            Spacer(Modifier.width(16.dp))
            CtlBtn(Icons.Filled.VolumeDown, s("Giảm âm lượng", "Volume down"), online && p.volume >= 0) { WiiMHub.volumeBy(-com.grape.play.wiim.control.WiiMPlaybackController.VOLUME_STEP) }
            CtlBtn(if (p.mute == 1) Icons.Filled.VolumeOff else Icons.Filled.VolumeMute, s("Tắt/bật tiếng", "Mute"), online) { WiiMHub.toggleMute() }
            CtlBtn(Icons.Filled.VolumeUp, s("Tăng âm lượng", "Volume up"), online && p.volume >= 0) { WiiMHub.volumeBy(com.grape.play.wiim.control.WiiMPlaybackController.VOLUME_STEP) }
        }
        val msg = noticeText(notice)
        if (msg.isNotEmpty()) T(msg, 14, C.Gold, lines = 2)
    }
}

private typealias WiiMUi2 = com.grape.play.wiim.net.WiiMUi
