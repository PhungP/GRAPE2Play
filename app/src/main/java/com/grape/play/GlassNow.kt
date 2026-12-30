@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.grape.play

import androidx.compose.material3.Text
import androidx.compose.ui.unit.sp
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import kotlinx.coroutines.flow.first
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.delay
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearEasing
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.ScrollState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player

/**
 * Màn Đang phát của điện thoại theo Design System Liquid Glass Hi-End.
 * Chỉ là lớp trình bày: đọc trạng thái từ Playback (một player duy nhất), không tạo engine/state âm thanh mới.
 * Vị trí phát chỉ được đọc bên trong GlassProgress nên mỗi nhịp tiến trình không vẽ lại cả màn hình.
 */
@Composable
fun GlassNowPhone(onOut: () -> Unit, onLib: () -> Unit, onQueue: () -> Unit) {
    val queue by Playback.queue.collectAsState()
    val idx by Playback.index.collectAsState()
    val t = queue.getOrNull(idx)
    val cfg = LocalConfiguration.current
    val land = cfg.screenWidthDp > cfg.screenHeightDp
    if (t == null) {
        Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) { T("Chưa có bài nào đang phát. Mở Thư viện để chọn nhạc.", 20, C.Muted, lines = 3) }
        return
    }
    val heart = !GlassTheme.classic.value || Device.tv   // Classic giữ trái tim ở thanh dưới như rc11
    val compact = !GlassTheme.classic.value && !Device.tv   // Mặc định: dồn các khoảng cách để ảnh bìa lớn hơn
    val fit = NowFit(
        short = !Device.tv && cfg.screenHeightDp < 680,   // điện thoại màn thấp hoặc đang xoay ngang
        tall = !Device.tv && !land && cfg.screenHeightDp >= 780,
    )
    val tablet = !Device.tv && cfg.smallestScreenWidthDp >= 600
    val gap = if (fit.short) 4.dp else if (compact) 6.dp else 10.dp
    val toLib = if (!land && !Device.tv && GlassTheme.hideMenu) onLib else null   // menu đang ẩn: đặt lối về Thư viện trên ảnh bìa
    if (land) Row(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
        // Máy tính bảng ngang: chia hai cột để ảnh bìa không lấn át phần điều khiển. Điện thoại và TV giữ bìa cao hết màn.
        if (tablet) Box(Modifier.weight(1.1f).fillMaxHeight(), contentAlignment = Alignment.CenterEnd) { GlassCover(t, Modifier.aspectRatio(1f), heart) }
        else GlassCover(t, Modifier.fillMaxHeight().aspectRatio(1f), heart)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { GlassControls(t, onOut, onQueue, fit) }
    } else Column(
        // Dọc: toàn bộ nội dung vừa một màn hình, không cuộn. Ảnh bìa nhận phần cao còn lại (co lại trên máy thấp), điều khiển giữ nguyên cỡ.
        Modifier.fillMaxSize().padding(start = 8.dp, end = 8.dp, top = if (toLib != null) 8.dp else 2.dp, bottom = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        // Máy tính bảng dọc: cả cụm bìa + điều khiển nằm giữa, không để khoảng trống giữa bìa và tên bài.
        verticalArrangement = Arrangement.spacedBy(gap, if (tablet) Alignment.CenterVertically else Alignment.Top),
    ) {
        // Ảnh bìa sát thanh menu và rộng gần hết màn hình.
        Box(Modifier.fillMaxWidth().weight(1f, fill = !tablet).goldHalo(), contentAlignment = Alignment.TopCenter) {
            GlassCover(t, Modifier.widthIn(max = if (tablet) 720.dp else 640.dp).aspectRatio(1f), heart, toLib)
        }
        // Thanh nút dưới thẳng mép với ảnh bìa; chữ và thanh tiến trình lùi vào thêm một chút.
        Column(Modifier.widthIn(max = if (tablet) 720.dp else 640.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(gap)) {
            GlassControls(t, onOut, onQueue, fit, inset = 8.dp)
        }
    }
}

/** Cỡ màn hình Đang phát: [short] = thiếu chiều cao, thu nhỏ nút và chữ; [tall] = dư chiều cao, giãn thêm quanh thanh tiến trình. */
private class NowFit(val short: Boolean, val tall: Boolean)

/** Ảnh bìa lớn, bo mềm, viền vàng mảnh, một bóng đổ duy nhất. */
@Composable
private fun GlassCover(t: Track, modifier: Modifier, heart: Boolean, toLib: (() -> Unit)? = null) {
    val sh = RoundedCornerShape(12.dp)
    val swipe = if (toLib == null) Modifier else Modifier.pointerInput(toLib) {
        var dy = 0f
        detectVerticalDragGestures(onDragStart = { dy = 0f }, onDragEnd = { if (dy > 64.dp.toPx()) toLib() }) { _, d -> dy += d }
    }
    Box(modifier.then(swipe).goldHalo().then(if (GlassTheme.lite.value) Modifier else Modifier.shadow(22.dp, sh, ambientColor = Color.Black, spotColor = Color.Black)).border(1.dp, Brush.linearGradient(listOf(Color(0x99F4DFA8), Color(0x14FFFFFF), Color(0x66EAC25C))), sh)) {
        CoverImage(t, Modifier.fillMaxSize(), 12, hiRes = true)
        BoxWithConstraints(Modifier.matchParentSize()) {
            val side = if (maxWidth < 300.dp) 30.dp else maxWidth * 0.075f   // nhỏ hơn nhãn Hi-Res; bìa bị co trên máy thấp thì giữ cỡ còn bấm được
            if (toLib != null) Box(Modifier.align(Alignment.TopStart).padding(10.dp).size(side).clip(CircleShape).background(Color(0x99000000)).border(1.dp, Color(0x40FFFFFF), CircleShape).clickable(onClick = toLib), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.KeyboardArrowDown, "Về Thư viện", tint = Color.White, modifier = Modifier.fillMaxSize(0.75f))
            }
            if (heart) CoverHeart(t, Modifier.align(Alignment.TopEnd).padding(10.dp).size(side))
        }
    }
}

/** Nút yêu thích ở góc trên bên phải ảnh bìa, nhỏ hơn nhãn Hi-Res (10% bề rộng bìa). Vùng chạm vẫn đủ 48dp nhờ Compose. */
@Composable
private fun CoverHeart(t: Track, modifier: Modifier) {
    val fav = t.path in Favorites.paths.value
    Box(modifier.clip(CircleShape).background(Color(0x99000000)).border(1.dp, if (fav) C.Gold else Color(0x40FFFFFF), CircleShape).clickable { Favorites.toggle(t) }, contentAlignment = Alignment.Center) {
        Icon(if (fav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, "Yêu thích", tint = if (fav) C.Gold else Color.White, modifier = Modifier.fillMaxSize(0.6f))
    }
}

/** "♫ FLAC · 16-bit / 44.1 kHz": định dạng FILE + thông số đọc được. Không tuyên bố Bit-perfect ở đây. */
internal fun glassMeta(t: Track, i: AudioInfo?): String {
    val dsd = t.ext == "dsf" || t.ext == "dff"
    val e = t.ext.uppercase()
    val sr = i?.sampleRate?.takeIf { it > 0 } ?: t.sr
    val bits = i?.bits?.takeIf { it > 0 } ?: t.bits
    val kbps = i?.bitrateKbps?.takeIf { it > 0 } ?: t.kbps
    val tail = when {
        dsd -> listOfNotNull(dsdLabel(sr).takeIf { sr > 0 }, "1-bit").joinToString(" · ")
        bits > 0 && sr > 0 -> "$bits-bit / ${khz(sr)}"
        kbps > 0 -> "$kbps kbps" + if (sr > 0) " / ${khz(sr)}" else ""
        sr > 0 -> khz(sr)
        else -> ""
    }
    return "♫ " + listOf(if (dsd) "DSD" else e, tail).filter { it.isNotBlank() }.joinToString(" · ")
}

@Composable
private fun GlassControls(t: Track, onOut: () -> Unit, onQueue: () -> Unit, fit: NowFit, inset: androidx.compose.ui.unit.Dp = 0.dp) {
    val info by Playback.info.collectAsState()
    val remote by Playback.remote.collectAsState()
    val outName by Playback.outName.collectAsState()
    val err by Playback.error.collectAsState()
    val pcm by Playback.level.fmt.collectAsState()
    val fav = t.path in Favorites.paths.value
    @Suppress("UNUSED_VARIABLE") val unusedPcm = pcm   // giữ đăng ký theo dõi định dạng PCM như trước (signalGrade cũ nhận pcm nhưng không dùng)
    val res = BitPerfectProbe.evaluate(t, info, remote)
    val (grade, gl) = signalOf(res)
    val showBp = bitPerfectShown(res.status)
    val usbDac = hasUsbOutput()
    val classicPick by GlassTheme.classic
    val classic = classicPick && !Device.tv
    val dockBp = !classic && !Device.tv
    var dock by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    val titleSize = if (fit.short) 20 else 24
    val subSize = if (fit.short) 15 else 17
    Column(Modifier.fillMaxWidth().padding(horizontal = inset), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (fit.short) 2.dp else 4.dp)) {
        if (classic && !GlassTheme.infoScroll.value) {
            TM(t.nowTitle, titleSize, C.Text, Modifier.fillMaxWidth(), serif = true, bold = true)
            T(t.nowSub, subSize, C.Muted, lines = 2)
        } else {
            // Tên bài và thông tin luôn 1 dòng để ảnh bìa cùng cỡ ở mọi bài.
            var titleBusy by remember { mutableStateOf(false) }
            // Classic bật chữ chạy cũng dùng hai dòng này để tên bài chạy xong rồi mới tới dòng ca sỹ.
            TitleLine(t.path, if (classic) t.nowTitle else t.phoneTitle, titleSize) { titleBusy = it }
            InfoLine(if (classic) t.nowSub else t.phoneSub, GlassTheme.infoScroll.value, subSize) { titleBusy }
        }
        // Thông tin file và nhãn Bit-perfect cùng một hàng, căn giữa theo chiều dọc (mặc định các phần tử của FlowRow dính mép TRÊN nên nhãn thấp hơn bị lệch xuống; mỗi phần tử tự align(CenterVertically) vì bản Compose này chưa có itemVerticalAlignment).
        // Nhãn chỉ có khi VERIFIED; khi ẩn, hàng chỉ còn thông tin file và được căn giữa theo chiều ngang.
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.Center) {
            T(glassMeta(t, info), 14, C.Gold, Modifier.align(Alignment.CenterVertically), lines = 1)
            if (usbDac && !dockBp) NowBitPerfectBadge(Modifier.align(Alignment.CenterVertically))
            else if (!usbDac && showBp) Row(Modifier.align(Alignment.CenterVertically).clip(RoundedCornerShape(6.dp)).clickable { BitPerfectUi.open.value = true }.padding(horizontal = 6.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                T("✓ " + gl + "  ⓘ", 12, grade.color, lines = 1)
            }
        }
        if (remote != null && !dockBp) T("Đang phát tới: $outName", 13, C.PlumSoft, lines = 2)
    }
    // Thanh tiến trình và hàng nút phát đi liền nhau thành một khối.
    Column(Modifier.fillMaxWidth().padding(start = inset, end = inset, top = if (fit.tall) 8.dp else 0.dp), verticalArrangement = Arrangement.spacedBy(if (fit.tall) 4.dp else if (dockBp || fit.short) 0.dp else 10.dp)) {
        GlassProgress(if (dockBp || fit.short) 24 else 26)
        GlassTransport(if (dockBp || fit.short) 0 else 6, fit.short)
    }
    if (usbDac && !dockBp) NowBitPerfectVolume()
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        // Giữ chỗ cho thanh âm lượng để nút không nhảy khi cắm DAC; màn thấp không có DAC thì bỏ chỗ này.
        if (dockBp && (usbDac || !fit.short)) BitPerfectSlot(usbDac)
        else if (dockBp) Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth().onGloballyPositioned { dock = it.boundsInWindow() }.glassPanel(24.dp).padding(horizontal = 6.dp, vertical = if (fit.short) 2.dp else 6.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            if (classic) GlassAction(if (fav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, "Yêu thích", if (fav) C.Gold else C.Muted) { Favorites.toggle(t) }
            GlassAction(Icons.Filled.Speaker, "Đầu ra", if (remote != null) C.Gold else C.Muted, if (dockBp) Modifier.weight(1f) else Modifier) { onOut() }
            if (dockBp) BitPerfectDockButton(dock, usbDac, Modifier.weight(1f))
            GlassAction(Icons.Filled.Info, "Thông tin", C.Muted, if (dockBp) Modifier.weight(1f) else Modifier) { Overlay.info.value = true }
            GlassAction(Icons.Filled.QueueMusic, "Danh sách", C.Muted, if (dockBp) Modifier.weight(1f) else Modifier) { onQueue() }
        }
        if (dockBp) OutputLine(remote, outName, onOut)
    }
    PlaybackNotice(err)
}

/**
 * Tên bài, 1 dòng: chữ vừa khung thì đứng yên và căn giữa. Chữ dài thì khi đổi bài đứng 2 giây, chạy một lượt tới hết,
 * dừng, rồi đứng yên ở đầu với "…". Chạm vào để chạy lại.
 */
@Composable
private fun TitleLine(track: String, s: String, size: Int, onBusy: (Boolean) -> Unit) {
    var long by remember(track, s) { mutableStateOf(false) }
    var replay by remember(track, s) { mutableIntStateOf(0) }
    var running by remember(track, s) { mutableStateOf(false) }
    val scroll = remember(track, s, replay) { ScrollState(0) }
    val density = LocalDensity.current.density
    var done by remember(track, s) { mutableStateOf(false) }
    SideEffect { onBusy(running || (long && !done)) }
    LaunchedEffect(scroll, long) {
        running = false
        if (!long) return@LaunchedEffect
        delay(if (replay == 0) 2000L else 200L)
        running = true
        val end = snapshotFlow { scroll.maxValue }.first { it > 0 && it != Int.MAX_VALUE }
        scroll.animateScrollTo(end, tween((end / (density * 30f) * 1000).toInt(), easing = LinearEasing))   // 30 dp mỗi giây
        delay(1500)
        running = false
        done = true
    }
    Box(Modifier.fillMaxWidth().clickable(enabled = long) { replay++ }, contentAlignment = Alignment.Center) {
        if (running) Box(Modifier.fillMaxWidth().horizontalScroll(scroll, enabled = false)) { LineText(s, size, C.Text, TextOverflow.Clip, serif = true, bold = true) }
        else LineText(s, size, C.Text, TextOverflow.Ellipsis, serif = true, bold = true) { if (it) long = true }
    }
}

/**
 * Ca sỹ · Album: mặc định đứng yên, dài quá thì mờ dần ở mép phải. Bật "chữ chạy" thì chạy một lượt khi đổi bài,
 * sau khi tên bài chạy xong để hai dòng không chuyển động cùng lúc. Chạm để mở "Thông tin".
 */
@Composable
private fun InfoLine(s: String, scrolling: Boolean, fs: Int, titleBusy: () -> Boolean) {
    var long by remember(s) { mutableStateOf(false) }
    var running by remember(s, scrolling) { mutableStateOf(false) }
    val scroll = remember(s, scrolling) { ScrollState(0) }
    val density = LocalDensity.current.density
    LaunchedEffect(scroll, long) {
        running = false
        if (!scrolling || !long) return@LaunchedEffect
        delay(2000)
        snapshotFlow { titleBusy() }.first { !it }
        delay(500)
        running = true
        val end = snapshotFlow { scroll.maxValue }.first { it > 0 && it != Int.MAX_VALUE }
        scroll.animateScrollTo(end, tween((end / (density * 30f) * 1000).toInt(), easing = LinearEasing))   // 30 dp mỗi giây
        delay(1500)
        running = false
    }
    val fade = if (!long) Modifier else Modifier
        .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        .drawWithContent {
            drawContent()
            drawRect(Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), startX = size.width - 40.dp.toPx(), endX = size.width), blendMode = BlendMode.DstIn)
        }
    Box(Modifier.fillMaxWidth().clickable { Overlay.info.value = true }, contentAlignment = Alignment.Center) {
        if (running) Box(Modifier.fillMaxWidth().horizontalScroll(scroll, enabled = false)) { LineText(s, fs, C.Muted, TextOverflow.Clip) }
        else LineText(s, fs, C.Muted, TextOverflow.Clip, modifier = fade) { long = it }
    }
}

@Composable
private fun LineText(s: String, size: Int, color: Color, overflow: TextOverflow, modifier: Modifier = Modifier,
                     serif: Boolean = false, bold: Boolean = false, onOverflow: (Boolean) -> Unit = {}) {
    val ts = LocalTextScale.current
    val px = if (ts == 1f) size.toFloat() else (size * ts).coerceAtLeast(10f)
    Text(Lang.tr(s), modifier = modifier, color = color, fontSize = px.sp,
        fontFamily = if (Themes.isMono) FontFamily.Monospace else if (serif || Themes.isSerif) FontFamily.Serif else null,
        fontWeight = if (bold) FontWeight.Bold else null,
        softWrap = false, maxLines = 1, overflow = overflow, onTextLayout = { onOverflow(it.hasVisualOverflow) })
}

/** Thanh tiến trình vàng chuyển sắc: chạm để nhảy tới, kéo để tua. Chỉ phần này đọc vị trí phát. */
@Composable
private fun GlassProgress(barHeight: Int) {
    val pos by Playback.position.collectAsState()
    val dur by Playback.duration.collectAsState()
    var drag by remember { mutableStateOf<Float?>(null) }
    val frac = drag ?: if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f
    Column(Modifier.fillMaxWidth()) {
        Box(
            Modifier.fillMaxWidth().height(barHeight.dp)
                .pointerInput(dur) { detectTapGestures { o -> if (dur > 0) Playback.seekTo((o.x / size.width).coerceIn(0f, 1f).times(dur).toLong()) } }
                .pointerInput(dur) {
                    detectHorizontalDragGestures(
                        onDragStart = { o -> drag = (o.x / size.width).coerceIn(0f, 1f) },
                        onHorizontalDrag = { c, _ -> drag = (c.position.x / size.width).coerceIn(0f, 1f) },
                        onDragEnd = { drag?.let { f -> if (dur > 0) Playback.seekTo((f * dur).toLong()) }; drag = null },
                        onDragCancel = { drag = null },
                    )
                }
                .drawBehind {
                    val h = 5.dp.toPx(); val y = (size.height - h) / 2; val r = CornerRadius(h / 2)
                    drawRoundRect(Color(0x26FFFFFF), Offset(0f, y), Size(size.width, h), r)
                    val w = size.width * frac
                    if (w > 0f) drawRoundRect(Brush.horizontalGradient(listOf(HiEnd.MutedGold, HiEnd.Champagne, HiEnd.WarmGold), 0f, size.width.coerceAtLeast(1f)), Offset(0f, y), Size(w, h), r)
                    val cx = w.coerceIn(8.dp.toPx(), size.width - 8.dp.toPx())
                    if (!GlassTheme.lite.value) drawCircle(Brush.radialGradient(listOf(HiEnd.WarmGold.copy(alpha = 0.45f), Color.Transparent), Offset(cx, size.height / 2), 14.dp.toPx()), 14.dp.toPx(), Offset(cx, size.height / 2))
                    drawCircle(HiEnd.WarmGold, 6.dp.toPx(), Offset(cx, size.height / 2))
                },
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            T(fmt(drag?.let { (it * dur).toLong() } ?: pos), 13, C.Muted)
            T(fmt(dur), 13, C.Muted)
        }
    }
}

@Composable
private fun GlassTransport(padV: Int, small: Boolean) {
    val icon = if (small) 32 else 36
    val playing by Playback.playing.collectAsState()
    val shuffle by Playback.shuffle.collectAsState()
    val repeat by Playback.repeat.collectAsState()
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = padV.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {   // không còn khối kính nổi sau dãy nút điều khiển
        GlassIcon(Icons.Filled.Shuffle, "Ngẫu nhiên", icon, if (shuffle) C.Gold else C.Muted) { Playback.toggleShuffle() }
        GlassIcon(Icons.Filled.SkipPrevious, "Bài trước", icon, C.Text) { Playback.prev() }
        val src = remember { MutableInteractionSource() }
        val pressed by src.collectIsPressedAsState()
        val sc by animateFloatAsState(if (pressed) 0.93f else 1f, label = "playScale")
        Box(
            Modifier.graphicsLayer { scaleX = sc; scaleY = sc }.size(if (small) 60.dp else 72.dp)
                .then(if (GlassTheme.lite.value) Modifier else Modifier.shadow(if (pressed) 26.dp else 16.dp, CircleShape, ambientColor = HiEnd.Champagne, spotColor = HiEnd.Champagne))
                .clip(CircleShape).background(Brush.linearGradient(listOf(HiEnd.WarmGold, HiEnd.Champagne, Color(0xFFC79A3E))))
                .border(1.dp, Color(0x66FFFFFF), CircleShape)
                .clickable(src, null) { Playback.toggle() },
            contentAlignment = Alignment.Center,
        ) { Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, "Phát / Dừng", tint = HiEnd.DeepBlack, modifier = Modifier.size(if (small) 36.dp else 42.dp)) }
        GlassIcon(Icons.Filled.SkipNext, "Bài sau", icon, C.Text) { Playback.next() }
        GlassIcon(if (repeat == Player.REPEAT_MODE_ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat, "Lặp lại", icon, if (repeat == Player.REPEAT_MODE_OFF) C.Muted else C.Gold) { Playback.cycleRepeat() }
    }
}

@Composable
private fun GlassIcon(icon: ImageVector, desc: String, size: Int, tint: Color, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    Box(Modifier.size(48.dp).clip(CircleShape).background(if (pressed) Color(0x33F8D97E) else Color.Transparent).clickable(src, null, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, desc, tint = if (pressed) HiEnd.WarmGold else tint, modifier = Modifier.size(size.dp))
    }
}

@Composable
private fun GlassAction(icon: ImageVector, label: String, tint: Color, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Column(modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(horizontal = if (modifier == Modifier) 12.dp else 1.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, label, tint = tint, modifier = Modifier.size(22.dp))
        T(label, 12, C.Muted)
    }
