@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.grape.play.wiim.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.grape.play.*
import com.grape.play.wiim.model.WiiMPlaybackState
import com.grape.play.wiim.model.WiiMQueueTrack
import com.grape.play.wiim.monitor.WiiMSnapshot
import com.grape.play.wiim.net.WiiMHub
import kotlinx.coroutines.delay

/**
 * UPnP Audio (ex "WiiM Mode") on TV, in the look of the WiiM app: dark violet background, header (logo · "WiiM Mode" · settings · wifi · clock) and four pages:
 * HOME (pick a device), NOW (now playing), QUEUE (play queue, OK plays an entry), DEVICE (device / audio / network / about).
 * Independent of the Audio Engine. Back: sub-page -> Now playing -> leaves WiiM Mode.
 */
private object W {
    val Violet = Color(0xFF6C4CF5); val VioletDeep = Color(0xFF4B2BC4); val Card = Color(0xFF1B1735); val CardHi = Color(0xFF2B2358)
    val Bg1 = Color(0xFF090816); val Bg2 = Color(0xFF18102F); val Text = Color(0xFFF4F2FF); val Muted = Color(0xFFA9A5C4); val Green = Color(0xFF3DDC84)
}

private enum class WPage { HOME, NOW, QUEUE, DEVICE, LIBRARY }

@Composable
private fun WT(text: String, size: Int, color: Color = W.Text, bold: Boolean = false, lines: Int = 1, modifier: Modifier = Modifier) =
    Text(text, modifier = modifier, color = color, fontSize = size.sp, fontWeight = if (bold) FontWeight.SemiBold else null, maxLines = lines, overflow = TextOverflow.Ellipsis)

@Composable
internal fun WiiMTvScreen(onNav: (Screen) -> Unit) {
    val ui by WiiMHub.ui.collectAsState()
    val hasDevice = ui.devices.any { it.uuid == ui.selected }
    var pageI by rememberSaveable { mutableIntStateOf(WPage.NOW.ordinal) }
    val page = if (!hasDevice) WPage.HOME else WPage.values()[pageI.coerceIn(0, WPage.values().size - 1)]
    fun go(p: WPage) { pageI = p.ordinal }
    BackHandler { if (page == WPage.LIBRARY && WiiMHub.libraryUp()) Unit else if (hasDevice && page != WPage.NOW) go(WPage.NOW) else onNav(Screen.NOW) }
    WiiMLifecycle()
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(W.Bg1, W.Bg2)))) {
        when (page) {
            WPage.HOME -> HomePage(ui, hasDevice) { go(WPage.NOW) }
            WPage.NOW -> NowPage(ui, ::go)
            WPage.QUEUE -> QueuePage(ui, ::go)
            WPage.DEVICE -> DevicePage(ui, ::go)
            WPage.LIBRARY -> LibraryPage(ui, ::go)
        }
        Header(ui, hasDevice) { go(WPage.DEVICE) }
    }
}

// ---------------------------------------------------------------- header
@Composable
private fun Header(ui: WiiMUi2, hasDevice: Boolean, onSettings: () -> Unit) {
    var clock by remember { mutableStateOf(clockNow()) }
    LaunchedEffect(Unit) { while (true) { clock = clockNow(); delay(15_000) } }
    Row(Modifier.fillMaxWidth().padding(start = 40.dp, end = 40.dp, top = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        GrapeLogo(Modifier.size(42.dp))
        WT("GRAPE2Play", 26, bold = true)
        Box(Modifier.clip(RoundedCornerShape(50)).background(W.VioletDeep).padding(horizontal = 14.dp, vertical = 5.dp)) { WT("UPnP Audio", 16, bold = true) }
        Spacer(Modifier.weight(1f))
        if (hasDevice) Focusable(onSettings, Modifier.size(46.dp), CircleShape, ring = W.Violet, selColor = W.CardHi) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Icon(Icons.Filled.Settings, s("Thiết bị", "Device"), tint = W.Text, modifier = Modifier.size(26.dp)) } }
        Icon(Icons.Filled.Wifi, null, tint = if (ui.snapshot.connection == WiiMSnapshot.Connection.ONLINE) W.Text else W.Muted, modifier = Modifier.size(28.dp))
        WT(clock, 24, bold = true)
    }
}

private fun clockNow(): String = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date())

// ---------------------------------------------------------------- HOME
@Composable
private fun HomePage(ui: WiiMUi2, hasDevice: Boolean, onPicked: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(start = 48.dp, end = 48.dp, top = 84.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(20.dp)).background(Brush.horizontalGradient(listOf(Color(0xFF241A82), Color(0xFF5B35D5), Color(0xFF1E2A78)))).padding(horizontal = 36.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Icon(Icons.Filled.Speaker, null, tint = Color.White, modifier = Modifier.size(84.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                WT("GRAPE2Play", 32, bold = true)
                WT(s("Điều khiển loa/streamer UPnP và WiiM trong mạng nội bộ", "Control UPnP and WiiM speakers and streamers on your local network"), 20, Color(0xFFE6E1FF), lines = 2)
            }
        }
        WT(s("Thiết bị khả dụng", "Available devices"), 22, bold = true)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp), contentPadding = PaddingValues(vertical = 4.dp)) {
            items(ui.devices, key = { it.uuid }) { d ->
                val sel = d.uuid == ui.selected
                Focusable({ WiiMHub.select(d.uuid); onPicked() }, Modifier.width(240.dp).height(150.dp), RoundedCornerShape(16.dp), selected = sel, ring = W.Violet, selColor = W.CardHi) {
                    Column(Modifier.fillMaxSize().background(if (sel) W.CardHi else W.Card).padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Icon(Icons.Filled.Speaker, null, tint = W.Text, modifier = Modifier.size(52.dp))
                        Spacer(Modifier.height(8.dp))
                        WT(d.name, 20, bold = true)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val on = sel && ui.snapshot.connection == WiiMSnapshot.Connection.ONLINE
                            Box(Modifier.size(9.dp).clip(CircleShape).background(if (on) W.Green else W.Muted))
                            WT(if (sel) connText(ui.snapshot.connection) else s("Đã lưu", "Saved"), 15, if (on) W.Green else W.Muted)
                        }
                    }
                }
            }
            item(key = "scan") {
                Focusable({ WiiMHub.scan() }, Modifier.width(240.dp).height(150.dp), RoundedCornerShape(16.dp), ring = W.Violet, selColor = W.CardHi) {
                    Column(Modifier.fillMaxSize().background(W.Card), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Icon(Icons.Filled.Refresh, null, tint = W.Text, modifier = Modifier.size(48.dp))
                        Spacer(Modifier.height(8.dp))
                        WT(if (ui.scanning) s("Đang tìm…", "Searching…") else s("Quét lại", "Scan again"), 20, bold = true)
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Filled.Info, null, tint = W.Violet, modifier = Modifier.size(20.dp))
            WT(if (ui.message.isNotEmpty()) ui.message else s("Chọn một thiết bị để kết nối", "Select a device to connect"), 16, if (ui.message.isNotEmpty()) Color(0xFFFFD27A) else W.Muted, lines = 2)
        }
        var ip by remember { mutableStateOf("") }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom) {
            Field(s("Địa chỉ IP (nếu không tự tìm thấy)", "IP address (if not found automatically)"), ip, { ip = it.take(15) }, Modifier.width(380.dp))
            GhostButton(s("Kết nối theo IP", "Connect by IP")) { WiiMHub.addByIp(ip) }
            val sel = ui.devices.firstOrNull { it.uuid == ui.selected }
            if (sel != null) GhostButton(s("Quên thiết bị", "Forget device"), color = W.Muted) { WiiMHub.forget(sel.uuid) }
        }
        WT(s("GRAPE2Play chỉ điều khiển và theo dõi thiết bị; thiết bị tự giải mã và phát. Âm thanh không đi qua bộ máy âm thanh của GRAPE2Play.", "GRAPE2Play only controls and monitors the device; the device decodes and plays by itself. Audio does not go through GRAPE2Play's audio engine."), 13, W.Muted, lines = 2)
    }
}

// ---------------------------------------------------------------- NOW
@Composable
private fun NowPage(ui: WiiMUi2, go: (WPage) -> Unit) {
    val snap = ui.snapshot; val p = snap.playback; val t = snap.track
    val online = snap.connection == WiiMSnapshot.Connection.ONLINE
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(p?.status) { while (p?.isPlaying == true) { now = System.currentTimeMillis(); delay(500) } }
    val fl = formatLine(snap.audio)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        Ambient(t.artUrl, Modifier.fillMaxSize())
        val side = minOf(maxWidth * 0.54f, maxHeight - 168.dp)   // square, as big as the height allows
        Row(Modifier.fillMaxSize().padding(start = 48.dp, end = 48.dp, top = 76.dp, bottom = 74.dp), horizontalArrangement = Arrangement.spacedBy(40.dp), verticalAlignment = Alignment.CenterVertically) {
            Cover(t.artUrl, Modifier.size(side).shadow(30.dp, RoundedCornerShape(18.dp), clip = false))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                WT(t.title.ifEmpty { if (p?.isPlaying == true || p?.status == WiiMPlaybackState.Status.PAUSE) s("(không rõ tên bài)", "(unknown title)") else stateText(p) }, 30, bold = true, lines = 2)
                if (t.artist.isNotEmpty()) WT(t.artist, 20, Color(0xFFD9D4F2), lines = 1)
                if (t.album.isNotEmpty()) WT(t.album, 16, W.Muted, lines = 1)
                Spacer(Modifier.height(6.dp))
                if (p != null && p.durationMs > 0) {
                    val pos = snap.estimatedPositionMs(now).coerceAtLeast(0)
                    val frac = (pos.toFloat() / p.durationMs).coerceIn(0f, 1f)
                    BoxWithConstraints(Modifier.fillMaxWidth().height(16.dp)) {
                        Box(Modifier.align(Alignment.CenterStart).fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x40FFFFFF)))
                        Box(Modifier.align(Alignment.CenterStart).fillMaxWidth(frac).height(4.dp).clip(RoundedCornerShape(2.dp)).background(W.Violet))
                        Box(Modifier.align(Alignment.CenterStart).offset(x = (maxWidth - 16.dp) * frac).size(16.dp).clip(CircleShape).background(Color.White))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { WT(mmss(pos), 15, W.Muted); WT(mmss(p.durationMs), 15, W.Muted) }
                }
                if (p != null) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Controls5(p, online) }
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { VolumeRow(p, online) }
                    if (fl.isNotEmpty()) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Row(Modifier.clip(RoundedCornerShape(50)).background(Color(0x33FFFFFF)).padding(horizontal = 18.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.GraphicEq, null, tint = W.Text, modifier = Modifier.size(20.dp)); WT(fl, 17)
                        }
                    }
                    val msg = noticeText(ui.notice)
                    if (msg.isNotEmpty()) WT(msg, 15, Color(0xFFFFD27A), lines = 2)
                }
            }
        }
        Row(Modifier.align(Alignment.BottomStart).padding(start = 56.dp, bottom = 22.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            NavPill(Icons.Filled.MusicNote, s("Đang phát", "Now Playing"), true) {}
            if (ui.devices.firstOrNull { it.uuid == ui.selected }?.isUpnp != true)
                NavPill(Icons.Filled.QueueMusic, s("Danh sách phát", "Play Queue") + (ui.queue?.total?.takeIf { it > 0 }?.let { " ($it)" } ?: ""), false) { go(WPage.QUEUE) }
            NavPill(Icons.Filled.LibraryMusic, s("Thư viện", "Library"), false) { go(WPage.LIBRARY) }
            NavPill(Icons.Filled.Speaker, s("Thiết bị", "Device"), false) { go(WPage.DEVICE) }
        }
    }
}

@Composable
private fun NavPill(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) =
    Focusable(onClick, Modifier, RoundedCornerShape(50), selected = selected, ring = W.Violet, selColor = W.CardHi) {
        Row(Modifier.padding(horizontal = 18.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(26.dp).clip(RoundedCornerShape(7.dp)).background(if (selected) W.Violet else Color(0x33FFFFFF)), contentAlignment = Alignment.Center) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(17.dp)) }
            WT(label, 18, if (selected) W.Text else Color(0xFFD9D4F2), bold = selected)
        }
    }

@Composable
private fun IconBtn(icon: ImageVector, desc: String, enabled: Boolean, size: Dp = 56.dp, on: Boolean = false, onClick: () -> Unit) =
    Focusable({ if (enabled) onClick() }, Modifier.size(size), CircleShape, ring = W.Violet, selColor = W.CardHi) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Icon(icon, desc, tint = if (!enabled) Color(0x55FFFFFF) else if (on) W.Violet else W.Text, modifier = Modifier.size(size * 0.5f)) }
    }

/**
 * Two balanced rows centred under the progress bar. Transport: −10 s · previous · PLAY · next · +10 s (play in the exact middle).
 * Utility: repeat-one · volume − bar + · mute (repeat and mute mirror each other).
 */
@Composable
private fun Controls5(p: WiiMPlaybackState, online: Boolean) {
    Row(Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        IconBtn(Icons.Filled.Replay10, s("Lùi 10 giây", "Back 10 s"), online && p.durationMs > 0, 60.dp) { WiiMHub.seekBy(-10_000) }
        IconBtn(Icons.Filled.SkipPrevious, s("Bài trước (hoặc về đầu bài)", "Previous (or restart track)"), online, 72.dp) { WiiMHub.previous() }
        Focusable({ if (online) WiiMHub.playPause() }, Modifier.size(100.dp), CircleShape, ring = Color.White, selColor = Color.Transparent) { f ->
            Box(Modifier.fillMaxSize().padding(5.dp).shadow(14.dp, CircleShape, clip = false).clip(CircleShape).background(if (!online) Color(0x55FFFFFF) else if (f) Color(0xFF8468FF) else W.Violet), contentAlignment = Alignment.Center) {
                Icon(if (p.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (p.isPlaying) s("Tạm dừng", "Pause") else s("Phát", "Play"), tint = Color.White, modifier = Modifier.size(54.dp))
            }
        }
        IconBtn(Icons.Filled.SkipNext, s("Bài sau", "Next"), online, 72.dp) { WiiMHub.next() }
        IconBtn(Icons.Filled.Forward10, s("Tới 10 giây", "Forward 10 s"), online && p.durationMs > 0, 60.dp) { WiiMHub.seekBy(10_000) }
    }
}

/** repeat-one · volume − bar % + · mute. */
@Composable
private fun VolumeRow(p: WiiMPlaybackState, online: Boolean) {
    val step = com.grape.play.wiim.control.WiiMPlaybackController.VOLUME_STEP
    val one = p.loopRaw == 1 || p.loopRaw == 5
    Row(Modifier.widthIn(max = 560.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBtn(if (one) Icons.Filled.RepeatOneOn else Icons.Filled.RepeatOne, if (one) s("Tắt lặp một bài", "Repeat one: off") else s("Lặp một bài", "Repeat one"), online && p.loopRaw != -99, 48.dp, on = one) { WiiMHub.toggleRepeatOne() }
        if (p.volume >= 0) {
            IconBtn(Icons.Filled.VolumeDown, s("Giảm âm lượng", "Volume down"), online, 48.dp) { WiiMHub.volumeBy(-step) }
            Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x40FFFFFF))) {
                Box(Modifier.fillMaxWidth((p.volume / 100f).coerceIn(0f, 1f)).fillMaxHeight().background(if (p.mute == 1) Color(0x66FFFFFF) else W.Violet))
            }
            WT("${p.volume}", 15, W.Muted, modifier = Modifier.width(32.dp))
            IconBtn(Icons.Filled.VolumeUp, s("Tăng âm lượng", "Volume up"), online, 48.dp) { WiiMHub.volumeBy(step) }
        } else Spacer(Modifier.weight(1f))
        IconBtn(if (p.mute == 1) Icons.Filled.VolumeOff else Icons.Filled.VolumeMute, s("Tắt/bật tiếng", "Mute"), online, 48.dp, on = p.mute == 1) { WiiMHub.toggleMute() }
    }
}

// ---------------------------------------------------------------- QUEUE
@Composable
private fun SideItem(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) =
    Focusable(onClick, Modifier.fillMaxWidth(), RoundedCornerShape(14.dp), selected = selected, ring = W.Violet, selColor = if (selected) W.Violet else W.CardHi) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Icon(icon, null, tint = W.Text, modifier = Modifier.size(26.dp)); WT(label, 20, bold = selected)
        }
    }

@Composable
private fun Thumb(url: String, size: Dp) {
    val bmp by produceState<android.graphics.Bitmap?>(null, url) { value = null; value = if (url.isEmpty()) null else WiiMHub.cover(url, 160) }
    Box(Modifier.size(size).clip(RoundedCornerShape(8.dp)).background(Color(0x22FFFFFF)), contentAlignment = Alignment.Center) {
        val b = bmp
        if (b != null) Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else Icon(Icons.Filled.MusicNote, null, tint = W.Muted, modifier = Modifier.size(size * 0.5f))
    }
}

@Composable
private fun QueuePage(ui: WiiMUi2, go: (WPage) -> Unit) {
    val q = ui.queue; val t = ui.snapshot.track
    val cur = q?.highlight(t.title) ?: 0
    val list = rememberLazyListState()
    LaunchedEffect(cur, q?.tracks?.size) { if (cur > 0) list.scrollToItem((cur - 2).coerceAtLeast(0)) }
    Row(Modifier.fillMaxSize().padding(start = 48.dp, end = 48.dp, top = 84.dp, bottom = 20.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
        Column(Modifier.width(290.dp).fillMaxHeight().clip(RoundedCornerShape(20.dp)).background(W.Card).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SideItem(Icons.Filled.QueueMusic, s("Danh sách phát", "Queue"), true) {}
            SideItem(Icons.Filled.MusicNote, s("Đang phát", "Now Playing"), false) { go(WPage.NOW) }
            SideItem(Icons.Filled.LibraryMusic, s("Thư viện", "Library"), false) { go(WPage.LIBRARY) }
            SideItem(Icons.Filled.Speaker, s("Thiết bị", "Device"), false) { go(WPage.DEVICE) }
        }
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    WT(s("Danh sách phát", "Play Queue") + (if (q != null && q.total > 0) " (${q.total})" else ""), 26, bold = true)
                    WT(s("Bấm OK để phát bài đã chọn", "Press OK to play the selected track"), 14, W.Muted)
                }
                GhostButton(if (ui.queueLoading) s("Đang tải…", "Loading…") else s("Làm mới", "Refresh"), color = W.Muted) { WiiMHub.refreshQueue() }
            }
            if (q == null || q.isEmpty()) WT(if (ui.queueLoading) s("Đang đọc danh sách…", "Reading the queue…") else s("Thiết bị chưa có danh sách bài (nguồn này có thể không cung cấp, hoặc thiết bị UPnP chung không hỗ trợ).", "No queue on the device (this source may not provide one, or a generic UPnP device does not support it)."), 18, W.Muted, lines = 2)
            else LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                items(q.tracks, key = { it.index }) { k -> QueueItem(k, k.index == cur) }
                if (q.total > q.tracks.size) item(key = "more") { WT(s("… và ${q.total - q.tracks.size} bài nữa", "… and ${q.total - q.tracks.size} more"), 15, W.Muted, modifier = Modifier.padding(10.dp)) }
                item(key = "tail") { Spacer(Modifier.height(12.dp)) }
            }
            val next = q?.tracks?.getOrNull(cur)
            if (next != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Filled.PlayArrow, null, tint = W.Violet, modifier = Modifier.size(22.dp))
                WT(s("Tiếp theo: ", "Up Next: ") + next.title + (if (next.artist.isNotEmpty()) " – ${next.artist}" else ""), 17, W.Muted)
            }
        }
    }
}

@Composable
private fun QueueItem(k: WiiMQueueTrack, current: Boolean) =
    Focusable({ WiiMHub.playQueueIndex(k.index) }, Modifier.fillMaxWidth(), RoundedCornerShape(12.dp), selected = current, ring = W.Violet, selColor = if (current) Color(0xFF2E2468) else W.CardHi) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            WT(k.index.toString(), 18, if (current) W.Violet else W.Muted, modifier = Modifier.width(34.dp))
            Thumb(k.artUrl, 52.dp)
            Column(Modifier.weight(1f)) {
                WT(k.title.ifEmpty { s("(không tên)", "(untitled)") }, 19, if (current) Color.White else W.Text, bold = current)
                val sub = listOf(k.artist, k.album).filter { it.isNotEmpty() }.joinToString(" · ")
                if (sub.isNotEmpty()) WT(sub, 14, W.Muted)
            }
            if (k.durationMs > 0) WT(mmss(k.durationMs), 15, W.Muted)
            if (current) Icon(Icons.Filled.Equalizer, null, tint = W.Violet, modifier = Modifier.size(24.dp))
        }
    }

// ---------------------------------------------------------------- LIBRARY
@Composable
private fun LibraryPage(ui: WiiMUi2, go: (WPage) -> Unit) {
    val l = ui.lib
    LaunchedEffect(ui.selected) { WiiMHub.libraryLoad() }
    val list = rememberLazyListState()
    Row(Modifier.fillMaxSize().padding(start = 48.dp, end = 48.dp, top = 84.dp, bottom = 20.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
        Column(Modifier.width(290.dp).fillMaxHeight().clip(RoundedCornerShape(20.dp)).background(W.Card).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SideItem(Icons.Filled.LibraryMusic, s("Thư viện", "Library"), true) {}
            SideItem(Icons.Filled.MusicNote, s("Đang phát", "Now Playing"), false) { go(WPage.NOW) }
            if (ui.devices.firstOrNull { it.uuid == ui.selected }?.isUpnp != true) SideItem(Icons.Filled.QueueMusic, s("Danh sách phát", "Queue"), false) { go(WPage.QUEUE) }
            SideItem(Icons.Filled.Speaker, s("Thiết bị", "Device"), false) { go(WPage.DEVICE) }
        }
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val dev = ui.devices.firstOrNull { it.uuid == ui.selected }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    WT(s("Thư viện", "Library") + (dev?.let { " · ${it.name}" } ?: ""), 26, bold = true)
                    WT((listOf(s("Gốc", "Root")) + l.path.map { it.second }).joinToString("  ›  "), 14, W.Muted)
                }
                if (l.path.isNotEmpty()) GhostButton(s("Lên", "Up"), color = W.Muted) { WiiMHub.libraryUp() }
            }
            if (l.message.isNotEmpty()) WT(l.message, 17, W.Muted, lines = 2)
            else if (l.loading && l.entries.isEmpty()) WT(s("Đang đọc thư viện của thiết bị…", "Reading the device library…"), 17, W.Muted)
            if (l.available == true || l.presets.isNotEmpty()) LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (l.path.isEmpty() && l.presets.isNotEmpty()) {
                    item(key = "preset-h") { WT(s("Preset", "Presets"), 18, W.Muted, bold = true, modifier = Modifier.padding(start = 6.dp, top = 4.dp)) }
                    items(l.presets, key = { "p" + it.number }) { p -> PresetRow(p) }
                    if (l.entries.isNotEmpty()) item(key = "lib-h") { WT(s("Thư viện thiết bị", "Device library"), 18, W.Muted, bold = true, modifier = Modifier.padding(start = 6.dp, top = 12.dp)) }
                }
                items(l.entries, key = { it.id }) { e -> LibraryRow(e, e.url.isNotEmpty() && e.url == l.playingUrl) }
                if (l.entries.size < l.total) item(key = "more") {
                    GhostButton(if (l.loading) s("Đang tải…", "Loading…") else s("Tải thêm (${l.total - l.entries.size})", "Load more (${l.total - l.entries.size})"), color = W.Violet) { WiiMHub.libraryMore() }
                }
                item(key = "tail") { Spacer(Modifier.height(12.dp)) }
            }
            if (ui.notice != null) WT(s("Không phát được bài này trên thiết bị đang chọn.", "Could not play this track on the selected device."), 15, Color(0xFFFF8A80))
        }
    }
}

@Composable
private fun PresetRow(p: com.grape.play.wiim.model.WiiMPreset) =
    Focusable({ WiiMHub.libraryPlayPreset(p) }, Modifier.fillMaxWidth(), RoundedCornerShape(12.dp), ring = W.Violet, selColor = W.CardHi) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            WT(p.number.toString(), 18, W.Violet, bold = true, modifier = Modifier.width(34.dp))
            Thumb(p.picUrl, 52.dp)
            Column(Modifier.weight(1f)) { WT(p.name, 19); if (p.source.isNotEmpty()) WT(p.source, 14, W.Muted) }
            Icon(Icons.Filled.PlayArrow, null, tint = W.Violet, modifier = Modifier.size(26.dp))
        }
    }

@Composable
private fun LibraryRow(e: com.grape.play.wiim.api.UpnpContentClient.Entry, current: Boolean) =
    Focusable({ if (e.container) WiiMHub.libraryOpen(e) else WiiMHub.libraryPlay(e) }, Modifier.fillMaxWidth(), RoundedCornerShape(12.dp), selected = current, ring = W.Violet, selColor = if (current) Color(0xFF2E2468) else W.CardHi) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            if (e.container) Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) { Icon(Icons.Filled.Folder, null, tint = W.Violet, modifier = Modifier.size(34.dp)) }
            else Thumb(e.artUrl, 52.dp)
            Column(Modifier.weight(1f)) {
                WT(e.title, 19, if (current) Color.White else W.Text, bold = current)
                val sub = if (e.container) (if (e.childCount > 0) "${e.childCount}" else "") else listOf(e.artist, e.album).filter { it.isNotEmpty() }.joinToString(" · ")
                if (sub.isNotEmpty()) WT(sub, 14, W.Muted)
            }
            if (!e.container && e.durationMs > 0) WT(mmss(e.durationMs), 15, W.Muted)
            if (e.container) Icon(Icons.Filled.ChevronRight, null, tint = W.Muted, modifier = Modifier.size(24.dp))
            else if (current) Icon(Icons.Filled.Equalizer, null, tint = W.Violet, modifier = Modifier.size(24.dp))
        }
    }

// ---------------------------------------------------------------- DEVICE
@Composable
private fun DevicePage(ui: WiiMUi2, go: (WPage) -> Unit) {
    val d = ui.devices.firstOrNull { it.uuid == ui.selected } ?: return
    val snap = ui.snapshot; val p = snap.playback
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val on = snap.connection == WiiMSnapshot.Connection.ONLINE
    val dash = "—"
    val rows: List<Pair<String, String>> = when (tab) {
        0 -> listOf(s("Kiểu máy", "Model") to d.project, (if (d.isUpnp) s("Hãng", "Manufacturer") else s("Phần mềm", "Firmware")) to d.firmware, s("Địa chỉ IP", "IP address") to d.host,
            s("Đầu ra âm thanh", "Audio output") to formatLine(snap.audio).ifEmpty { dash }, s("Trạng thái", "Status") to stateText(p))
        1 -> listOf(s("Tần số lấy mẫu", "Sample rate") to (if (snap.audio.sampleRateHz > 0) khz(snap.audio.sampleRateHz) else dash),
            s("Độ sâu bit", "Bit depth") to (if (snap.audio.bitDepth > 0) "${snap.audio.bitDepth}-bit" else dash),
            s("Tốc độ bit", "Bitrate") to (if (snap.audio.bitRateKbps > 0) "${snap.audio.bitRateKbps} kbps" else dash),
            s("Âm lượng", "Volume") to (if (p != null && p.volume >= 0) "${p.volume}" + (if (p.mute == 1) " (${s("tắt tiếng", "muted")})" else "") else dash))
        2 -> listOf(s("Địa chỉ IP", "IP address") to d.host, s("Kết nối", "Connection") to connText(snap.connection),
            s("Lần lỗi liên tiếp", "Consecutive failures") to snap.consecutiveFailures.toString(),
            s("Phản hồi gần nhất", "Last reply") to (if (snap.lastOkAtMs > 0) "${((System.currentTimeMillis() - snap.lastOkAtMs) / 1000).coerceAtLeast(0)} s ${s("trước", "ago")}" else dash))
        else -> listOf("UUID" to d.uuid, s("Dòng sản phẩm", "Project") to d.project, (if (d.isUpnp) s("Hãng", "Manufacturer") else s("Phần mềm", "Firmware")) to d.firmware,
            s("Giao thức", "Protocol") to (if (d.isUpnp) "UPnP AV (AVTransport)" else "WiiM / LinkPlay HTTP API"))
    }
    Row(Modifier.fillMaxSize().padding(start = 48.dp, end = 48.dp, top = 84.dp, bottom = 20.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
        Column(Modifier.width(290.dp).fillMaxHeight().clip(RoundedCornerShape(20.dp)).background(W.Card).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SideItem(Icons.Filled.Speaker, s("Thiết bị", "Device"), tab == 0) { tab = 0 }
            SideItem(Icons.Filled.GraphicEq, s("Thông tin âm thanh", "Audio Info"), tab == 1) { tab = 1 }
            SideItem(Icons.Filled.Language, s("Mạng", "Network"), tab == 2) { tab = 2 }
            SideItem(Icons.Filled.Info, s("Giới thiệu", "About"), tab == 3) { tab = 3 }
            Spacer(Modifier.weight(1f))
            SideItem(Icons.Filled.MusicNote, s("Đang phát", "Now Playing"), false) { go(WPage.NOW) }
            SideItem(Icons.Filled.QueueMusic, s("Danh sách phát", "Queue"), false) { go(WPage.QUEUE) }
            SideItem(Icons.Filled.LibraryMusic, s("Thư viện", "Library"), false) { go(WPage.LIBRARY) }
        }
        Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(20.dp)).background(Color(0x33000000)).padding(28.dp), verticalArrangement = Arrangement.spacedBy(22.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                WT(d.name, 32, bold = true, modifier = Modifier.weight(1f, fill = false))
                Box(Modifier.size(11.dp).clip(CircleShape).background(if (on) W.Green else W.Muted)); WT(connText(snap.connection), 18, if (on) W.Green else W.Muted)
            }
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(40.dp)) {
                Box(Modifier.size(220.dp).clip(RoundedCornerShape(20.dp)).background(Color(0x22FFFFFF)), contentAlignment = Alignment.Center) { Icon(Icons.Filled.Speaker, null, tint = W.Text, modifier = Modifier.size(110.dp)) }
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    rows.forEach { (k, v) -> Row { WT(k, 20, W.Muted, modifier = Modifier.width(230.dp)); WT(v, 20, bold = true, lines = 2, modifier = Modifier.widthIn(max = 460.dp)) } }
                    if (tab == 3) WT(s("GRAPE2Play chỉ điều khiển và theo dõi thiết bị; thiết bị tự giải mã và phát. Âm thanh không đi qua bộ máy âm thanh của GRAPE2Play.", "GRAPE2Play only controls and monitors the device; the device decodes and plays by itself. Audio does not go through GRAPE2Play's audio engine."), 15, W.Muted, lines = 4, modifier = Modifier.widthIn(max = 560.dp))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                GhostButton(s("Đổi thiết bị", "Switch device")) { WiiMHub.deselect() }
                GhostButton(s("Quên thiết bị", "Forget device"), color = W.Muted) { WiiMHub.forget(d.uuid) }
            }
        }
    }
}

// ---------------------------------------------------------------- shared
@Composable
private fun Cover(art: String?, modifier: Modifier) {
    val bmp by produceState<android.graphics.Bitmap?>(null, art) { value = null; value = if (art.isNullOrEmpty()) null else WiiMHub.cover(art) }
    Box(modifier.clip(RoundedCornerShape(18.dp)).background(W.Card), contentAlignment = Alignment.Center) {
        val b = bmp
        if (b != null) Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else Icon(Icons.Filled.MusicNote, null, tint = W.Muted, modifier = Modifier.size(96.dp))
    }
}

/** Soft colour wash from the cover (tiny bitmap, smooth-scaled = blur on every API level) under a violet-black veil. */
@Composable
private fun Ambient(art: String?, modifier: Modifier) {
    val bmp by produceState<android.graphics.Bitmap?>(null, art) {
        value = null
        if (!art.isNullOrEmpty()) value = WiiMHub.cover(art, 96)?.let { b -> runCatching { android.graphics.Bitmap.createScaledBitmap(android.graphics.Bitmap.createScaledBitmap(b, 48, 48, true), 10, 10, true) }.getOrNull() }
    }
    Box(modifier) {
        val b = bmp
        if (b != null) Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.Medium, alpha = 0.85f)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xAA090816), Color(0xEE0B0818)))))
    }
}
