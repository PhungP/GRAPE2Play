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
import androidx.compose.foundation.lazy.itemsIndexed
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
    val Gold = Color(0xFFD4B27A); val GoldDeep = Color(0xFF3A2F1E); val Card = Color(0xFF14110F); val CardHi = Color(0xFF221C15)
    val Bg1 = Color(0xFF0C0B0A); val Bg2 = Color(0xFF110F0D); val Text = Color(0xFFEFE8DA); val Muted = Color(0xFF8F877A); val Green = Color(0xFF9DBF8A)
    val Hair = Color(0x38D4B27A); val HairSoft = Color(0x24D4B27A)
}

@Composable
private fun HairButton(text: String, color: Color = W.Text, onClick: () -> Unit) =
    Focusable(onClick, Modifier, RoundedCornerShape(50), ring = W.Gold, selColor = W.CardHi) {
        Box(Modifier.clip(RoundedCornerShape(50)).border(0.5.dp, W.Hair, RoundedCornerShape(50)).padding(horizontal = 22.dp, vertical = 9.dp)) { WT(text, 17, color, spacing = 1) }
    }

private fun Modifier.panel(r: Dp = 14.dp): Modifier = this.clip(RoundedCornerShape(r)).background(W.Card).border(0.5.dp, W.Hair, RoundedCornerShape(r))

private enum class WPage { HOME, NOW, QUEUE, DEVICE, LIBRARY }

/** WiiM-mode text is shown at 150 % of the original design sizes (TV, read from the sofa). */
private const val FONT_SCALE = 1.5f

/** The queue page exists for WiiM/LinkPlay devices (their own queue) and whenever the app holds a queue from the Library (also generic UPnP devices). */
private fun hasQueuePage(ui: WiiMUi2) = ui.devices.firstOrNull { it.uuid == ui.selected }?.isUpnp != true || ui.appQueue.isNotEmpty()

@Composable
private fun WT(text: String, size: Int, color: Color = W.Text, bold: Boolean = false, lines: Int = 1, modifier: Modifier = Modifier, spacing: Int = 0, italic: Boolean = false, serif: Boolean = size >= 22) =
    Text(text, modifier = modifier, color = color, fontSize = (size * FONT_SCALE).sp, lineHeight = (size * FONT_SCALE * 1.2f).sp, fontWeight = if (bold) FontWeight.Medium else FontWeight.Normal, maxLines = lines, overflow = TextOverflow.Ellipsis,
        fontFamily = if (serif) androidx.compose.ui.text.font.FontFamily.Serif else null, letterSpacing = (spacing * FONT_SCALE).sp,
        fontStyle = if (italic) androidx.compose.ui.text.font.FontStyle.Italic else null)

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
    Row(Modifier.fillMaxWidth().padding(start = 40.dp, end = 40.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        GrapeLogo(Modifier.size(46.dp))
        WT("GRAPE2Play", 20, spacing = 3)
        Box(Modifier.clip(RoundedCornerShape(50)).border(0.5.dp, W.Hair, RoundedCornerShape(50)).padding(horizontal = 14.dp, vertical = 4.dp)) { WT("UPnP Audio", 14, W.Gold, spacing = 1) }
        Spacer(Modifier.weight(1f))
        if (hasDevice) Focusable(onSettings, Modifier.size(56.dp), CircleShape, ring = W.Gold, selColor = W.CardHi) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Icon(Icons.Filled.Settings, s("Thiết bị", "Device"), tint = W.Text, modifier = Modifier.size(32.dp)) } }
        Icon(Icons.Filled.Wifi, null, tint = if (ui.snapshot.connection == WiiMSnapshot.Connection.ONLINE) W.Text else W.Muted, modifier = Modifier.size(34.dp))
        WT(clock, 24, bold = true)
    }
}

private fun clockNow(): String = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date())

// ---------------------------------------------------------------- HOME
@Composable
private fun HomePage(ui: WiiMUi2, hasDevice: Boolean, onPicked: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(start = 48.dp, end = 48.dp, top = 92.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(Modifier.fillMaxWidth().height(170.dp).panel(16.dp).padding(horizontal = 36.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Icon(Icons.Filled.Speaker, null, tint = W.Gold, modifier = Modifier.size(72.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                WT("GRAPE2Play", 32, spacing = 2)
                WT(s("Điều khiển loa/streamer UPnP và WiiM trong mạng nội bộ", "Control UPnP and WiiM speakers and streamers on your local network"), 19, W.Muted, lines = 2)
            }
        }
        WT(s("Thiết bị khả dụng", "Available devices"), 22, bold = true)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp), contentPadding = PaddingValues(vertical = 4.dp)) {
            items(ui.devices, key = { it.uuid }) { d ->
                val sel = d.uuid == ui.selected
                Focusable({ WiiMHub.select(d.uuid); onPicked() }, Modifier.width(330.dp).height(170.dp), RoundedCornerShape(16.dp), selected = sel, ring = W.Gold, selColor = W.CardHi) {
                    Column(Modifier.fillMaxSize().background(if (sel) W.CardHi else W.Card).border(0.5.dp, if (sel) W.Gold else W.Hair, RoundedCornerShape(16.dp)).padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Icon(Icons.Filled.Speaker, null, tint = W.Gold, modifier = Modifier.size(48.dp))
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
                Focusable({ WiiMHub.scan() }, Modifier.width(330.dp).height(170.dp), RoundedCornerShape(16.dp), ring = W.Gold, selColor = W.CardHi) {
                    Column(Modifier.fillMaxSize().background(W.Card).border(0.5.dp, W.Hair, RoundedCornerShape(16.dp)), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Icon(Icons.Filled.Refresh, null, tint = W.Text, modifier = Modifier.size(48.dp))
                        Spacer(Modifier.height(8.dp))
                        WT(if (ui.scanning) s("Đang tìm…", "Searching…") else s("Quét lại", "Scan again"), 20, bold = true)
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Filled.Info, null, tint = W.Gold, modifier = Modifier.size(20.dp))
            WT(if (ui.message.isNotEmpty()) ui.message else s("Chọn một thiết bị để kết nối", "Select a device to connect"), 16, if (ui.message.isNotEmpty()) Color(0xFFE6B86A) else W.Muted, lines = 2)
        }
        var ip by remember { mutableStateOf("") }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom) {
            Field(s("Địa chỉ IP (nếu không tự tìm thấy)", "IP address (if not found automatically)"), ip, { ip = it.take(15) }, Modifier.width(380.dp))
            HairButton(s("Kết nối theo IP", "Connect by IP")) { WiiMHub.addByIp(ip) }
            val sel = ui.devices.firstOrNull { it.uuid == ui.selected }
            if (sel != null) HairButton(s("Quên thiết bị", "Forget device"), color = W.Muted) { WiiMHub.forget(sel.uuid) }
        }
        WT(s("GRAPE2Play chỉ điều khiển và theo dõi thiết bị; thiết bị tự giải mã và phát. Âm thanh không đi qua bộ máy âm thanh của GRAPE2Play.", "GRAPE2Play only controls and monitors the device; the device decodes and plays by itself. Audio does not go through GRAPE2Play's audio engine."), 13, W.Muted, lines = 2)
    }
}

// ---------------------------------------------------------------- NOW
private val NowDefault = Color(0xFF2B2420)

/** Background colour taken from the cover (WiiM-app style): a vivid, mid-dark version of the cover's dominant colour. Greyscale covers stay neutral. */
private fun coverTint(b: android.graphics.Bitmap): Color {
    val n = 24
    val sm = android.graphics.Bitmap.createScaledBitmap(b, n, n, true)
    val hsv = FloatArray(3)
    var r = 0.0; var g = 0.0; var bl = 0.0; var w = 0.0
    for (y in 0 until n) for (x in 0 until n) {
        val c = sm.getPixel(x, y)
        android.graphics.Color.colorToHSV(c, hsv)
        val wt = (hsv[1] * hsv[2]).toDouble() + 0.02   // favour vivid, bright pixels over washed-out or black ones
        r += android.graphics.Color.red(c) * wt; g += android.graphics.Color.green(c) * wt; bl += android.graphics.Color.blue(c) * wt; w += wt
    }
    android.graphics.Color.colorToHSV(android.graphics.Color.rgb((r / w).toInt(), (g / w).toInt(), (bl / w).toInt()), hsv)
    if (hsv[1] >= 0.12f) hsv[1] = hsv[1].coerceIn(0.5f, 0.9f)
    hsv[2] = hsv[2].coerceIn(0.40f, 0.70f)
    return Color(android.graphics.Color.HSVToColor(hsv))
}

@Composable
private fun NowPage(ui: WiiMUi2, go: (WPage) -> Unit) {
    val snap = ui.snapshot; val p = snap.playback; val t = snap.track
    val online = snap.connection == WiiMSnapshot.Connection.ONLINE
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(p?.status) { while (p?.isPlaying == true) { now = System.currentTimeMillis(); delay(500) } }
    val a = snap.audio
    val rate = listOfNotNull(if (a.bitDepth > 0) "${a.bitDepth}-bit" else null, if (a.sampleRateHz > 0) khz(a.sampleRateHz) else null).joinToString("/")
    val chip = listOfNotNull(if (a.bitRateKbps > 0) "${a.bitRateKbps} kbps" else null, rate.ifEmpty { null }).joinToString(" | ")
    val tint by produceState(NowDefault, t.artUrl) {
        val art = t.artUrl
        value = if (art.isNullOrEmpty()) NowDefault else WiiMHub.cover(art, 96)?.let { runCatching { coverTint(it) }.getOrNull() } ?: NowDefault
    }
    val bg by androidx.compose.animation.animateColorAsState(tint, androidx.compose.animation.core.tween(900), label = "nowBg")
    val ink = Color.White; val dim = Color(0xB8FFFFFF)
    BoxWithConstraints(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(bg, androidx.compose.ui.graphics.lerp(bg, Color.Black, 0.5f))))) {
        val side = minOf(maxWidth * 0.55f, maxHeight - 64.dp - 64.dp)   // the cover takes all the height the page leaves
        Row(Modifier.fillMaxSize().padding(start = 32.dp, end = 32.dp, top = 64.dp, bottom = 64.dp), horizontalArrangement = Arrangement.spacedBy(28.dp), verticalAlignment = Alignment.CenterVertically) {
            NowCover(t.artUrl, Modifier.size(side))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)) {
                val dev = ui.devices.firstOrNull { it.uuid == ui.selected }
                if (dev != null) WT(dev.name + " · " + connText(snap.connection), 13, dim)
                if (chip.isNotEmpty()) Box(Modifier.clip(RoundedCornerShape(50)).background(Color(0xFFFFE1B8)).padding(horizontal = 14.dp, vertical = 3.dp)) { WT(chip, 13, Color(0xFF3A2A18), bold = true) }
                WT(t.title.ifEmpty { if (p?.isPlaying == true || p?.status == WiiMPlaybackState.Status.PAUSE) s("(không rõ tên bài)", "(unknown title)") else stateText(p) }, 24, ink, bold = true, lines = 2, serif = false)
                val sub = listOf(t.artist, t.album).filter { it.isNotEmpty() }.joinToString(" · ")
                if (sub.isNotEmpty()) WT(sub, 14, dim, lines = 1, serif = false)
                if (p != null && p.durationMs > 0) {
                    val pos = snap.estimatedPositionMs(now).coerceAtLeast(0)
                    val frac = (pos.toFloat() / p.durationMs).coerceIn(0f, 1f)
                    BoxWithConstraints(Modifier.fillMaxWidth().height(14.dp)) {
                        Box(Modifier.align(Alignment.CenterStart).fillMaxWidth().height(3.dp).clip(CircleShape).background(Color(0x40FFFFFF)))
                        Box(Modifier.align(Alignment.CenterStart).fillMaxWidth(frac).height(3.dp).clip(CircleShape).background(ink))
                        Box(Modifier.align(Alignment.CenterStart).offset(x = (maxWidth - 12.dp) * frac).size(12.dp).clip(CircleShape).background(ink))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { WT(mmss(pos), 12, dim, serif = false); WT("-" + mmss((p.durationMs - pos).coerceAtLeast(0)), 12, dim, serif = false) }
                }
                if (p != null) {
                    NowControls(p, online, bg)
                    NowVolume(p, online)
                    val msg = noticeText(ui.notice)
                    if (msg.isNotEmpty()) WT(msg, 13, Color(0xFFFFE1B8), lines = 2, serif = false)
                }
            }
        }
        Row(Modifier.align(Alignment.BottomStart).padding(start = 24.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            NavPill(Icons.Filled.MusicNote, s("Đang phát", "Now Playing"), true, ink, dim, ink) {}
            if (hasQueuePage(ui))
                NavPill(Icons.Filled.QueueMusic, s("Danh sách phát", "Play Queue") + ((ui.queue?.total?.takeIf { it > 0 } ?: ui.appQueue.size.takeIf { it > 0 })?.let { " ($it)" } ?: ""), false, ink, dim, ink) { go(WPage.QUEUE) }
            NavPill(Icons.Filled.LibraryMusic, s("Thư viện", "Library"), false, ink, dim, ink) { go(WPage.LIBRARY) }
            NavPill(Icons.Filled.Speaker, s("Thiết bị", "Device"), false, ink, dim, ink) { go(WPage.DEVICE) }
        }
    }
}

@Composable
private fun NavPill(icon: ImageVector, label: String, selected: Boolean, on: Color = W.Text, off: Color = W.Muted, bar: Color = W.Gold, onClick: () -> Unit) =
    Focusable(onClick, Modifier, RoundedCornerShape(6.dp), selected = false, ring = bar, selColor = W.CardHi) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            WT(label, 17, if (selected) on else off, spacing = 1)
            Spacer(Modifier.height(4.dp))
            Box(Modifier.height(1.dp).width(28.dp).background(if (selected) bar else Color.Transparent))
        }
    }

/** Rounded cover, no frame (WiiM-app look). */
@Composable
private fun NowCover(art: String?, modifier: Modifier) {
    val bmp by produceState<android.graphics.Bitmap?>(null, art) { value = null; value = if (art.isNullOrEmpty()) null else WiiMHub.cover(art) }
    Box(modifier.shadow(18.dp, RoundedCornerShape(20.dp)).clip(RoundedCornerShape(20.dp)).background(Color(0x33000000)), contentAlignment = Alignment.Center) {
        val b = bmp
        if (b != null) Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else Icon(Icons.Filled.MusicNote, null, tint = Color(0x99FFFFFF), modifier = Modifier.size(120.dp))
    }
}

/** Flat white glyph button (focus = soft white halo). [on] = highlighted state (shuffle/repeat active). */
@Composable
private fun NowBtn(icon: ImageVector, desc: String, enabled: Boolean, size: Dp, on: Boolean = false, onClick: () -> Unit) =
    Focusable({ if (enabled) onClick() }, Modifier.size(size), CircleShape, ring = Color.White, selColor = Color(0x33FFFFFF)) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(icon, desc, tint = if (!enabled) Color(0x55FFFFFF) else if (on) Color.White else Color(0xB3FFFFFF), modifier = Modifier.size(size * 0.58f))
        }
    }

/**
 * WiiM-app transport row: shuffle · previous · PLAY/PAUSE (white disc) · next · repeat. Previous/next/play are 150 % of the old sizes (64/88 → 96/132 dp).
 * Shuffle and repeat use the device's loopmode (off → all → one for repeat); they are dimmed where the device has none (generic UPnP).
 */
@Composable
private fun NowControls(p: WiiMPlaybackState, online: Boolean, bg: Color) {
    val m = com.grape.play.wiim.api.WiiMLoopMode.decode(com.grape.play.wiim.api.WiiMLoopMode.Scheme.WIIM2MQTT, p.loopRaw)
    val canLoop = online && m != null
    val shuffleOn = m?.shuffle == true
    val rep = m?.repeat ?: com.grape.play.wiim.api.WiiMLoopMode.Repeat.OFF
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        NowBtn(Icons.Filled.Shuffle, if (shuffleOn) s("Tắt phát ngẫu nhiên", "Shuffle: off") else s("Phát ngẫu nhiên", "Shuffle"), canLoop, 60.dp, on = shuffleOn) { WiiMHub.toggleShuffle() }
        NowBtn(Icons.Filled.SkipPrevious, s("Bài trước (hoặc về đầu bài)", "Previous (or restart track)"), online, 96.dp) { WiiMHub.previous() }
        Focusable({ if (online) WiiMHub.playPause() }, Modifier.size(132.dp), CircleShape, ring = Color.White, selColor = Color.Transparent) { f ->
            Box(Modifier.fillMaxSize().padding(if (f) 4.dp else 10.dp).clip(CircleShape).background(if (online) Color.White else Color(0x66FFFFFF)), contentAlignment = Alignment.Center) {
                Icon(if (p.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (p.isPlaying) s("Tạm dừng", "Pause") else s("Phát", "Play"), tint = androidx.compose.ui.graphics.lerp(bg, Color.Black, 0.35f), modifier = Modifier.size(70.dp))
            }
        }
        NowBtn(Icons.Filled.SkipNext, s("Bài sau", "Next"), online, 96.dp) { WiiMHub.next() }
        NowBtn(if (rep == com.grape.play.wiim.api.WiiMLoopMode.Repeat.ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
            when (rep) { com.grape.play.wiim.api.WiiMLoopMode.Repeat.OFF -> s("Lặp: tắt", "Repeat: off"); com.grape.play.wiim.api.WiiMLoopMode.Repeat.ALL -> s("Lặp tất cả", "Repeat all"); else -> s("Lặp một bài", "Repeat one") },
            canLoop, 60.dp, on = rep != com.grape.play.wiim.api.WiiMLoopMode.Repeat.OFF) { WiiMHub.cycleRepeat() }
    }
}

/** volume − bar % + · mute. */
@Composable
private fun NowVolume(p: WiiMPlaybackState, online: Boolean) {
    val step = com.grape.play.wiim.control.WiiMPlaybackController.VOLUME_STEP
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (p.volume >= 0) {
            NowBtn(Icons.Filled.VolumeDown, s("Giảm âm lượng", "Volume down"), online, 48.dp) { WiiMHub.volumeBy(-step) }
            Box(Modifier.weight(1f).height(3.dp).clip(CircleShape).background(Color(0x40FFFFFF))) {
                Box(Modifier.fillMaxWidth((p.volume / 100f).coerceIn(0f, 1f)).fillMaxHeight().background(if (p.mute == 1) Color(0x80FFFFFF) else Color.White))
            }
            WT("${p.volume}", 13, Color(0xB8FFFFFF), modifier = Modifier.width(56.dp), serif = false)
            NowBtn(Icons.Filled.VolumeUp, s("Tăng âm lượng", "Volume up"), online, 48.dp) { WiiMHub.volumeBy(step) }
        } else Spacer(Modifier.weight(1f))
        NowBtn(if (p.mute == 1) Icons.Filled.VolumeOff else Icons.Filled.VolumeMute, s("Tắt/bật tiếng", "Mute"), online, 48.dp, on = p.mute == 1) { WiiMHub.toggleMute() }
    }
}

// ---------------------------------------------------------------- QUEUE
@Composable
private fun SideItem(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) =
    Focusable(onClick, Modifier.fillMaxWidth(), RoundedCornerShape(8.dp), selected = false, ring = W.Gold, selColor = W.CardHi) {
        Row(Modifier.fillMaxWidth().padding(end = 16.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.width(2.dp).height(34.dp).background(if (selected) W.Gold else Color.Transparent))
            Icon(icon, null, tint = if (selected) W.Gold else W.Muted, modifier = Modifier.size(32.dp)); WT(label, 19, if (selected) W.Text else W.Muted)
        }
    }

@Composable
private fun Thumb(url: String, size: Dp, track: WiiMQueueTrack? = null) {
    val bmp by produceState<android.graphics.Bitmap?>(null, url, track) { value = null; value = if (track != null) WiiMHub.queueCover(track, 160) else if (url.isEmpty()) null else WiiMHub.cover(url, 160) }
    Box(Modifier.size(size).clip(RoundedCornerShape(3.dp)).background(W.Card).border(0.5.dp, W.Hair, RoundedCornerShape(3.dp)), contentAlignment = Alignment.Center) {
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
    Row(Modifier.fillMaxSize().padding(start = 48.dp, end = 48.dp, top = 92.dp, bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
        Column(Modifier.width(370.dp).fillMaxHeight().panel().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                HairButton(if (ui.queueLoading) s("Đang tải…", "Loading…") else s("Làm mới", "Refresh"), color = W.Muted) { WiiMHub.refreshQueue() }
            }
            if ((q == null || q.isEmpty()) && ui.appQueue.isNotEmpty()) {
                WT(s("Danh sách từ Thư viện (thiết bị không có hàng đợi riêng). Bấm OK để phát; hết bài sẽ tự sang bài kế tiếp.", "Queue from the Library (the device has no queue of its own). Press OK to play; the next track starts automatically."), 15, W.Muted, lines = 2)
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    itemsIndexed(ui.appQueue, key = { _, e -> e.id }) { i, e -> AppQueueItem(i, e, i == ui.appIndex) }
                    item(key = "tail") { Spacer(Modifier.height(12.dp)) }
                }
            }
            else if (q == null || q.isEmpty()) WT(if (ui.queueLoading) s("Đang đọc danh sách…", "Reading the queue…") else s("Thiết bị không có hàng đợi: nó đang phát bài do ứng dụng khác đẩy tới (DLNA). Hãy chọn Preset hoặc bài trong Thư viện để có danh sách.", "The device has no queue: it is playing a track pushed by another app (DLNA). Pick a Preset or a track in the Library to get a list."), 18, W.Muted, lines = 4)
            else LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                items(q.tracks, key = { it.index }) { k -> QueueItem(k, k.index == cur) }
                if (q.total > q.tracks.size) item(key = "more") { WT(s("… và ${q.total - q.tracks.size} bài nữa", "… and ${q.total - q.tracks.size} more"), 15, W.Muted, modifier = Modifier.padding(10.dp)) }
                item(key = "tail") { Spacer(Modifier.height(12.dp)) }
            }
            val next = q?.tracks?.getOrNull(cur)
            if (next != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Filled.PlayArrow, null, tint = W.Gold, modifier = Modifier.size(22.dp))
                WT(s("Tiếp theo: ", "Up Next: ") + next.title + (if (next.artist.isNotEmpty()) " – ${next.artist}" else ""), 17, W.Muted)
            }
        }
    }
}

@Composable
private fun AppQueueItem(i: Int, e: com.grape.play.wiim.api.UpnpContentClient.Entry, current: Boolean) =
    Focusable({ WiiMHub.playAppQueue(i) }, Modifier.fillMaxWidth(), RoundedCornerShape(12.dp), selected = current, ring = W.Gold, selColor = if (current) Color(0xFF2A2218) else W.CardHi) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            WT((i + 1).toString(), 18, if (current) W.Gold else W.Muted, modifier = Modifier.width(52.dp))
            Thumb(e.artUrl, 72.dp)
            Column(Modifier.weight(1f)) {
                WT(e.title, 19, if (current) Color.White else W.Text, bold = current)
                val sub = listOf(e.artist, e.album).filter { it.isNotEmpty() }.joinToString(" · ")
                if (sub.isNotEmpty()) WT(sub, 14, W.Muted)
            }
            if (e.durationMs > 0) WT(mmss(e.durationMs), 15, W.Muted)
            if (current) Icon(Icons.Filled.Equalizer, null, tint = W.Gold, modifier = Modifier.size(28.dp))
        }
    }

@Composable
private fun QueueItem(k: WiiMQueueTrack, current: Boolean) =
    Focusable({ WiiMHub.playQueueIndex(k.index) }, Modifier.fillMaxWidth(), RoundedCornerShape(12.dp), selected = current, ring = W.Gold, selColor = if (current) Color(0xFF2A2218) else W.CardHi) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            WT(k.index.toString(), 18, if (current) W.Gold else W.Muted, modifier = Modifier.width(52.dp))
            Thumb(k.artUrl, 72.dp, k)
            Column(Modifier.weight(1f)) {
                WT(k.title.ifEmpty { s("(không tên)", "(untitled)") }, 19, if (current) Color.White else W.Text, bold = current)
                val sub = listOf(k.artist, k.album).filter { it.isNotEmpty() }.joinToString(" · ")
                if (sub.isNotEmpty()) WT(sub, 14, W.Muted)
            }
            if (k.durationMs > 0) WT(mmss(k.durationMs), 15, W.Muted)
            if (current) Icon(Icons.Filled.Equalizer, null, tint = W.Gold, modifier = Modifier.size(24.dp))
        }
    }

// ---------------------------------------------------------------- LIBRARY
@Composable
private fun LibraryPage(ui: WiiMUi2, go: (WPage) -> Unit) {
    val l = ui.lib
    LaunchedEffect(ui.selected) { WiiMHub.libraryLoad() }
    val list = rememberLazyListState()
    Row(Modifier.fillMaxSize().padding(start = 48.dp, end = 48.dp, top = 92.dp, bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
        Column(Modifier.width(370.dp).fillMaxHeight().panel().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SideItem(Icons.Filled.LibraryMusic, s("Thư viện", "Library"), true) {}
            SideItem(Icons.Filled.MusicNote, s("Đang phát", "Now Playing"), false) { go(WPage.NOW) }
            if (hasQueuePage(ui)) SideItem(Icons.Filled.QueueMusic, s("Danh sách phát", "Queue"), false) { go(WPage.QUEUE) }
            SideItem(Icons.Filled.Speaker, s("Thiết bị", "Device"), false) { go(WPage.DEVICE) }
        }
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val dev = ui.devices.firstOrNull { it.uuid == ui.selected }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    WT(s("Thư viện", "Library") + (dev?.let { " · ${it.name}" } ?: ""), 26, bold = true)
                    WT((listOf(s("Gốc", "Root")) + l.path.map { it.second }).joinToString("  ›  "), 14, W.Muted)
                }
                if (l.path.isNotEmpty()) HairButton(s("Lên", "Up"), color = W.Muted) { WiiMHub.libraryUp() }
            }
            if (l.message.isNotEmpty()) WT(l.message, 17, W.Muted, lines = 2)
            else if (l.loading && l.entries.isEmpty()) WT(s("Đang đọc thư viện của thiết bị…", "Reading the device library…"), 17, W.Muted)
            if (l.available == true || l.presets.isNotEmpty()) LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (l.path.isEmpty() && l.presets.isNotEmpty()) {
                    item(key = "preset-h") { WT(s("Preset · danh sách đã lưu trên WiiM", "Presets · saved on the WiiM"), 15, W.Gold, spacing = 2, modifier = Modifier.padding(start = 6.dp, top = 4.dp)) }
                    items(l.presets, key = { "p" + it.number }) { p -> PresetRow(p) }
                    if (l.entries.isNotEmpty()) item(key = "lib-h") { WT(s("Thư viện thiết bị", "Device library"), 15, W.Gold, spacing = 2, modifier = Modifier.padding(start = 6.dp, top = 12.dp)) }
                }
                items(l.entries, key = { it.id }) { e -> LibraryRow(e, e.url.isNotEmpty() && e.url == l.playingUrl) }
                if (l.entries.size < l.total) item(key = "more") {
                    HairButton(if (l.loading) s("Đang tải…", "Loading…") else s("Tải thêm (${l.total - l.entries.size})", "Load more (${l.total - l.entries.size})"), color = W.Gold) { WiiMHub.libraryMore() }
                }
                item(key = "tail") { Spacer(Modifier.height(12.dp)) }
            }
            if (ui.notice != null) WT(s("Không phát được bài này trên thiết bị đang chọn.", "Could not play this track on the selected device."), 15, Color(0xFFFF8A80))
        }
    }
}

@Composable
private fun PresetRow(p: com.grape.play.wiim.model.WiiMPreset) =
    Focusable({ WiiMHub.libraryPlayPreset(p) }, Modifier.fillMaxWidth(), RoundedCornerShape(12.dp), ring = W.Gold, selColor = W.CardHi) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            WT(p.number.toString(), 18, W.Gold, bold = true, modifier = Modifier.width(52.dp))
            Thumb(p.picUrl, 72.dp)
            Column(Modifier.weight(1f)) { WT(p.name, 19); if (p.source.isNotEmpty()) WT(p.source, 14, W.Muted) }
            Icon(Icons.Filled.PlayArrow, null, tint = W.Gold, modifier = Modifier.size(26.dp))
        }
    }

@Composable
private fun LibraryRow(e: com.grape.play.wiim.api.UpnpContentClient.Entry, current: Boolean) =
    Focusable({ if (e.container) WiiMHub.libraryOpen(e) else WiiMHub.libraryPlay(e) }, Modifier.fillMaxWidth(), RoundedCornerShape(12.dp), selected = current, ring = W.Gold, selColor = if (current) Color(0xFF2A2218) else W.CardHi) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            if (e.container) Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) { Icon(Icons.Filled.Folder, null, tint = W.Gold, modifier = Modifier.size(44.dp)) }
            else Thumb(e.artUrl, 72.dp)
            Column(Modifier.weight(1f)) {
                WT(e.title, 19, if (current) Color.White else W.Text, bold = current)
                val sub = if (e.container) (if (e.childCount > 0) "${e.childCount}" else "") else listOf(e.artist, e.album).filter { it.isNotEmpty() }.joinToString(" · ")
                if (sub.isNotEmpty()) WT(sub, 14, W.Muted)
            }
            if (!e.container && e.durationMs > 0) WT(mmss(e.durationMs), 15, W.Muted)
            if (e.container) Icon(Icons.Filled.ChevronRight, null, tint = W.Muted, modifier = Modifier.size(24.dp))
            else if (current) Icon(Icons.Filled.Equalizer, null, tint = W.Gold, modifier = Modifier.size(24.dp))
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
    Row(Modifier.fillMaxSize().padding(start = 48.dp, end = 48.dp, top = 92.dp, bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
        Column(Modifier.width(370.dp).fillMaxHeight().panel().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                Box(Modifier.size(220.dp).panel(4.dp), contentAlignment = Alignment.Center) { Icon(Icons.Filled.Speaker, null, tint = W.Gold, modifier = Modifier.size(96.dp)) }
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    rows.forEach { (k, v) -> Row { WT(k, 20, W.Muted, modifier = Modifier.width(280.dp)); WT(v, 20, bold = true, lines = 2, modifier = Modifier.widthIn(max = 500.dp)) } }
                    if (tab == 3) WT(s("GRAPE2Play chỉ điều khiển và theo dõi thiết bị; thiết bị tự giải mã và phát. Âm thanh không đi qua bộ máy âm thanh của GRAPE2Play.", "GRAPE2Play only controls and monitors the device; the device decodes and plays by itself. Audio does not go through GRAPE2Play's audio engine."), 15, W.Muted, lines = 4, modifier = Modifier.widthIn(max = 560.dp))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                HairButton(s("Đổi thiết bị", "Switch device")) { WiiMHub.deselect() }
                HairButton(s("Quên thiết bị", "Forget device"), color = W.Muted) { WiiMHub.forget(d.uuid) }
            }
        }
    }
}

// ---------------------------------------------------------------- shared
