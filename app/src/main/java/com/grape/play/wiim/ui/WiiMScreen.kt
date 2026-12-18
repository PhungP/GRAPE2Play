@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.grape.play.wiim.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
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
    BackHandler { onNav(if (compact) Screen.LIB else Screen.NOW) }

    // Poll only while this screen is visible and the app is resumed.
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME) WiiMHub.start(ctx) else if (e == Lifecycle.Event.ON_PAUSE) WiiMHub.stop()
        }
        owner.lifecycle.addObserver(obs)
        if (owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) WiiMHub.start(ctx)
        onDispose { owner.lifecycle.removeObserver(obs); WiiMHub.stop() }
    }

    val left: @Composable (Modifier) -> Unit = { m -> DevicesPanel(ui, m) }
    val right: @Composable (Modifier) -> Unit = { m -> NowPanel(ui, compact, m) }

    if (compact) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        PageHeader("WiiM", s("Theo dõi thiết bị WiiM trên mạng nội bộ", "Monitor WiiM devices on your network"))
        right(Modifier.fillMaxWidth())
        left(Modifier.fillMaxWidth())
    } else Row(Modifier.fillMaxSize().pageBg()) {
        Rail(Screen.WIIM, onNav)
        Row(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 36.dp, vertical = 28.dp), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
            Column(Modifier.weight(0.8f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                PageHeader("WiiM", s("Theo dõi thiết bị WiiM trên mạng nội bộ", "Monitor WiiM devices on your network"))
                left(Modifier.fillMaxWidth())
                ScrollTail()
            }
            right(Modifier.weight(1.2f).fillMaxHeight())
        }
    }
}

@Composable
private fun DevicesPanel(ui: WiiMUi2, modifier: Modifier) = Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
    SectionLabel(s("THIẾT BỊ", "DEVICES"))
    if (ui.devices.isEmpty()) T(s("Chưa có thiết bị. Bấm “Tìm thiết bị” hoặc nhập địa chỉ IP.", "No devices yet. Press “Find devices” or enter an IP address."), 15, C.Muted, lines = 3)
    ui.devices.forEach { d ->
        val sel = d.uuid == ui.selected
        Focusable({ WiiMHub.select(d.uuid) }, Modifier.fillMaxWidth(), RoundedCornerShape(12.dp), selected = sel) {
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
private fun NowPanel(ui: WiiMUi2, compact: Boolean, modifier: Modifier) {
    val sel = ui.devices.firstOrNull { it.uuid == ui.selected }
    val snap = ui.snapshot
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionLabel(s("ĐANG PHÁT TRÊN WIIM", "NOW PLAYING ON WIIM"))
        if (sel == null) { T(s("Chọn một thiết bị WiiM để xem.", "Select a WiiM device to see it."), 16, C.Muted); return@Column }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            T(sel.name, 18, C.Gold, bold = true)
            Tag(connText(snap.connection), if (snap.connection == WiiMSnapshot.Connection.ONLINE) C.Gold else C.Muted)
        }
        val p = snap.playback
        // Tick the progress bar locally between polls (only while the screen is composed and playing).
        var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
        LaunchedEffect(p?.status) { while (p?.isPlaying == true) { now = System.currentTimeMillis(); delay(500) } }
        val art = snap.track.artUrl
        val bmp by produceState<android.graphics.Bitmap?>(null, art) { value = null; value = WiiMHub.cover(art) }
        val coverSize = if (compact) 200.dp else 340.dp
        val body: @Composable () -> Unit = {
            Box(Modifier.size(coverSize).clip(RoundedCornerShape(10.dp)).background(C.Panel).border(1.dp, C.Line, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
                val b = bmp
                if (b != null) Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else T("♪", 64, C.Dim)
            }
            Column(Modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val t = snap.track
                T(t.title.ifEmpty { if (p?.isPlaying == true || p?.status == WiiMPlaybackState.Status.PAUSE) s("(không rõ tên bài)", "(unknown title)") else stateText(p) }, if (compact) 24 else 34, serif = true, lines = 2)
                if (t.artist.isNotEmpty()) T(t.artist, if (compact) 17 else 22, C.Gold, lines = 1)
                if (t.album.isNotEmpty()) T(t.album, if (compact) 14 else 18, C.Muted, lines = 1)
                val fl = formatLine(snap.audio)
                if (fl.isNotEmpty()) Tag(fl)
                if (p != null) T(stateText(p) + (if (p.volume >= 0) " · ${s("Âm lượng", "Volume")} ${p.volume}${if (p.mute == 1) " (${s("tắt tiếng", "muted")})" else ""}" else ""), 14, C.Muted)
            }
        }
        val narrow = compact && androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 600
        if (narrow) Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) { body() }
        else Row(horizontalArrangement = Arrangement.spacedBy(if (compact) 18.dp else 28.dp), verticalAlignment = Alignment.CenterVertically) { body() }
        if (p != null && p.durationMs > 0) {
            val pos = snap.estimatedPositionMs(now).coerceAtLeast(0)
            val frac = (pos.toFloat() / p.durationMs).coerceIn(0f, 1f)
            Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(C.Dim)) { Box(Modifier.fillMaxWidth(frac).fillMaxHeight().background(C.Gold)) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { T(mmss(pos), 14, C.Muted); T(mmss(p.durationMs), 14, C.Muted) }
        }
        if (p != null) Controls(p, snap.connection == WiiMSnapshot.Connection.ONLINE, ui.notice)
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
        val msg = when (notice) {
            null, com.grape.play.wiim.control.WiiMCommandResult.OK -> ""
            com.grape.play.wiim.control.WiiMCommandResult.UNSUPPORTED -> s("Thiết bị/nguồn này không hỗ trợ lệnh đó.", "This device/source does not support that command.")
            com.grape.play.wiim.control.WiiMCommandResult.FAILED -> s("Thiết bị từ chối lệnh.", "The device rejected the command.")
            com.grape.play.wiim.control.WiiMCommandResult.UNREACHABLE -> s("Không gửi được lệnh (mất kết nối).", "Could not send the command (offline).")
        }
        if (msg.isNotEmpty()) T(msg, 14, C.Gold, lines = 2)
    }
}

private typealias WiiMUi2 = com.grape.play.wiim.net.WiiMUi
