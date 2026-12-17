package com.grape.play

import android.graphics.Bitmap
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.layout.layout
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.log10

object C {
    // Màu lấy từ giao diện đang chọn (Themes). Đọc state nên khi đổi giao diện toàn bộ màn hình tự vẽ lại.
    val Bg: Color get() = Themes.eff.bg
    val Panel: Color get() = Themes.eff.panel
    /** Nền hộp thoại: Liquid Glass dùng nền tối đặc hơn để chữ rõ. */
    val Dlg: Color get() = if (GlassTheme.on) Color(0xF2171717) else Themes.eff.panel
    /** Nền ô nhập / khung lõm: Liquid Glass dùng kính trắng rất nhạt thay cho màu đen. */
    val Inset: Color get() = if (GlassTheme.on) Color(0x24FFFFFF) else Themes.eff.bg
    val Side: Color get() = Themes.eff.side
    val Line: Color get() = Themes.eff.line
    val Dim: Color get() = Themes.eff.dim
    val Sel: Color get() = Themes.eff.sel
    val Gold: Color get() = Themes.eff.accent
    val Text: Color get() = Themes.eff.text
    val Muted: Color get() = Themes.eff.muted
    val Plum: Color get() = Themes.eff.plum
    val PlumSoft: Color get() = Themes.eff.plumSoft
}

/** true khi chạy trên điện thoại / máy tính bảng (giao diện cảm ứng gọn), false trên TV. */
val LocalCompact = compositionLocalOf { false }
/** Chiều rộng canvas thiết kế (dp) của TV: 1560 (FHD) hoặc 1760 (4K). Điện thoại: 1560. */
val LocalCanvasW = compositionLocalOf { 1560f }
/** Hệ số co chữ: 1 trên TV và máy tính bảng lớn, nhỏ hơn trên điện thoại. */
val LocalTextScale = compositionLocalOf { 1f }

@Composable
fun T(s: String, size: Int, color: Color = C.Text, modifier: Modifier = Modifier, serif: Boolean = false,
      bold: Boolean = false, lines: Int = 1, spaced: Boolean = false) {
    val ts = LocalTextScale.current
    val px = if (ts == 1f) size.toFloat() else (size * ts).coerceAtLeast(10f)
    Text(Lang.tr(s), modifier = modifier, color = color, fontSize = px.sp,
        fontFamily = if (Themes.isMono) FontFamily.Monospace else if (serif || Themes.isSerif) FontFamily.Serif else null,
        fontWeight = if (bold) FontWeight.Bold else null,
        letterSpacing = if (spaced) 3.sp else TextUnit.Unspecified,
        lineHeight = if (lines > 1) (px * 1.2f).sp else TextUnit.Unspecified,
        maxLines = lines, overflow = TextOverflow.Ellipsis)
}

/** Như T nhưng 1 dòng; khi [run] và chữ dài hơn chỗ chứa thì chạy ngang (chữ chạy), còn lại cắt bằng "…". */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TM(s: String, size: Int, color: Color = C.Text, modifier: Modifier = Modifier, serif: Boolean = false,
       bold: Boolean = false, run: Boolean = true) {
    val ts = LocalTextScale.current
    val px = if (ts == 1f) size.toFloat() else (size * ts).coerceAtLeast(10f)
    Text(Lang.tr(s), modifier = if (run) modifier.basicMarquee(iterations = Int.MAX_VALUE, delayMillis = 1200, initialDelayMillis = 1000) else modifier,
        color = color, fontSize = px.sp,
        fontFamily = if (Themes.isMono) FontFamily.Monospace else if (serif || Themes.isSerif) FontFamily.Serif else null,
        fontWeight = if (bold) FontWeight.Bold else null,
        softWrap = false, maxLines = 1, overflow = if (run) TextOverflow.Clip else TextOverflow.Ellipsis)
}

/** Chiều rộng hộp thoại: tối đa maxW dp, nhưng không quá 94% màn hình (để vừa điện thoại). */
fun Modifier.dlgW(maxW: Int): Modifier = layout { m, c ->
    val w = minOf(maxW.dp.roundToPx(), (c.maxWidth * 0.94f).toInt())
    val p = m.measure(c.copy(minWidth = w, maxWidth = w))
    layout(p.width, p.height) { p.placeRelative(0, 0) }
}

/** Chiều rộng hộp thoại = [f] × chiều rộng màn hình (TV: tỉ lệ cố định, không phụ thuộc kích thước dp). */
fun Modifier.dlgFrac(f: Float): Modifier = layout { m, c ->
    val w = (c.maxWidth * f).toInt()
    val p = m.measure(c.copy(minWidth = w, maxWidth = w))
    layout(p.width, p.height) { p.placeRelative(0, 0) }
}

/** Chiều cao hộp thoại = [f] × chiều cao màn hình. */
fun Modifier.dlgHFrac(f: Float): Modifier = layout { m, c ->
    val h = (c.maxHeight * f).toInt()
    val p = m.measure(c.copy(minHeight = h, maxHeight = h))
    layout(p.width, p.height) { p.placeRelative(0, 0) }
}

/** Dải cuối trang cuộn: nhận tiêu điểm D-pad để trang cuộn hẳn xuống cuối, không bị cắt chữ ở mép dưới. */
@Composable
fun ScrollTail() { Box(Modifier.fillMaxWidth().height(36.dp).focusable()) }

/** Chiều cao tối đa hộp thoại: maxH dp nhưng không quá 92% màn hình. */
fun Modifier.dlgH(maxH: Int): Modifier = layout { m, c ->
    val h = minOf(maxH.dp.roundToPx(), (c.maxHeight * 0.92f).toInt())
    val p = m.measure(c.copy(maxHeight = h))
    layout(p.width, p.height) { p.placeRelative(0, 0) }
}

/** Lề trong hộp thoại: gọn hơn trên điện thoại. */
@Composable
fun Modifier.dlgPad(h: Int, v: Int): Modifier =
    if (LocalCompact.current) padding(horizontal = (h / 3).dp, vertical = (v / 2).dp) else padding(horizontal = h.dp, vertical = v.dp)

/** Hai khối cạnh nhau (TV) hoặc xếp dọc (điện thoại). */
@Composable
fun SplitPane(modifier: Modifier, left: @Composable (Modifier) -> Unit, right: @Composable (Modifier) -> Unit) {
    if (LocalCompact.current) Column(modifier, verticalArrangement = Arrangement.spacedBy(22.dp)) { left(Modifier.fillMaxWidth()); right(Modifier.fillMaxWidth()) }
    else Row(modifier, horizontalArrangement = Arrangement.spacedBy(56.dp)) { left(Modifier.weight(1f)); right(Modifier.weight(1.3f)) }
}

/** Hai ô nhập cạnh nhau (TV) hoặc xếp dọc (điện thoại). */
@Composable
fun FieldPair(a: @Composable (Modifier) -> Unit, b: @Composable (Modifier) -> Unit) {
    if (LocalCompact.current) Column(verticalArrangement = Arrangement.spacedBy(14.dp)) { a(Modifier.fillMaxWidth()); b(Modifier.fillMaxWidth()) }
    else Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { a(Modifier.weight(1f)); b(Modifier.weight(1f)) }
}

/** Ô điều khiển được bằng remote: có viền vàng khi được chọn. `onLong`: giữ nút OK (hoặc bấm Menu) để chạy hành động phụ. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun Focusable(onClick: () -> Unit, modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(8.dp),
              selected: Boolean = false, ring: Color = C.Gold, requester: FocusRequester? = null,
              onLong: (() -> Unit)? = null, onFocus: (() -> Unit)? = null, selColor: Color = C.Sel,
              content: @Composable BoxScope.(Boolean) -> Unit) {
    var f by remember { mutableStateOf(false) }
    val longDone = remember { BooleanArray(1) }
    var m = modifier
    val sh = uiShapeOf(shape)
    // Liquid Glass: nền chọn chuyển mượt 140ms; giảm hiệu ứng hoặc giao diện khác: đổi tức thì như cũ
    val bgTarget = if (f || selected) selColor else Color.Transparent
    val bgNow = if (GlassTheme.on && !GlassTheme.lite.value) androidx.compose.animation.animateColorAsState(bgTarget, androidx.compose.animation.core.tween(140), label = "focusBg").value else bgTarget
    if (requester != null) m = m.focusRequester(requester)
    // Chẩn đoán menu nhấn-giữ (chỉ ghi): hàng có onLong = nguồn của menu bài hát; cài lớp ghi MotionEvent thô lên cửa sổ chứa nó
    // và quan sát sự kiện con trỏ của Compose ở pha Initial (không tiêu thụ).
    if (onLong != null) {
        val hostView = androidx.compose.ui.platform.LocalView.current
        LaunchedEffect(hostView) {
            val w = (hostView.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window ?: (hostView.context as? android.app.Activity)?.window
            TrackMenuDiag.hook(w, if (hostView.parent is androidx.compose.ui.window.DialogWindowProvider) "nguồn:hộp thoại" else "nguồn:chính")
        }
        m = m.pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val e = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                    val c = e.changes.firstOrNull() ?: continue
                    if (e.type != androidx.compose.ui.input.pointer.PointerEventType.Move) TrackMenuDiag.log("[hàng] Compose ${e.type} ${c.type} pressed=${c.pressed} consumed=${c.isConsumed}")
                }
            }
        }
    }
    Box(
        m.onFocusChanged { f = it.isFocused; if (it.isFocused) onFocus?.invoke() }
            .onPreviewKeyEvent { e ->
                val lg = onLong
                if (lg == null) false
                else {
                    val ok = e.key == Key.DirectionCenter || e.key == Key.Enter || e.key == Key.NumPadEnter
                    if (ok && e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount > 0) {
                        if (!longDone[0]) { longDone[0] = true; lg() }
                        true
                    } else if (e.key == Key.Menu && e.type == KeyEventType.KeyDown) { lg(); true }
                    else false
                }
            }
            .clip(sh)
            .background(bgNow)
            .then(if (f) Modifier.border(3.dp, ring, sh) else if (selected && GlassTheme.on) Modifier.border(1.dp, HiEnd.SelStroke, sh) else Modifier)
            // Nhấn giữ bằng cảm ứng (điện thoại) = cùng hành động phụ như giữ OK / phím Menu trên remote
            .combinedClickable(onClick = { if (longDone[0]) longDone[0] = false else onClick() }, onLongClick = onLong),
    ) { content(f) }
}

@Composable
fun Pill(text: String) = Box(Modifier.clip(CircleShape).background(C.Gold.copy(alpha = 0.10f)).border(0.8.dp, C.Gold.copy(alpha = 0.55f), CircleShape).padding(horizontal = 14.dp, vertical = 5.dp)) { T(text, 12, C.Gold, bold = true) }

@Composable
fun CoverImage(t: Track?, modifier: Modifier = Modifier, corner: Int = 6, hiRes: Boolean = false) {
    val bmp by produceState<Bitmap?>(null, t?.src, t?.path, t?.size, t?.mtime, t?.folder, t?.album) {
        value = null   // đổi bài: bỏ ngay ảnh cũ, không giữ ảnh của bài trước trong lúc tải
        value = if (t == null) null else Covers.get(t)
        // Lần tải lỗi tạm thời (nguồn đang bận/đang quét, mạng): thử lại vài lần thay vì để trống mãi
        var n = 0
        while (value == null && t != null && n < 5 && Covers.transient(t)) { kotlinx.coroutines.delay(CoverResolver.RETRY_MS + 500); value = Covers.get(t); n++ }
    }
    Box(modifier.clip(RoundedCornerShape(corner.dp)).background(Brush.linearGradient(listOf(Color(0xFF3A2F1E), Color(0xFF14110C))))) {
        val b = bmp
        if (b != null) Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else if (t == null) Icon(Icons.Filled.MusicNote, null, tint = C.Dim, modifier = Modifier.align(Alignment.Center).fillMaxSize(0.4f))
        else GeneratedCover(t.album.hashCode())
        // Nhãn Hi-Res vuông ở góc dưới phải ảnh bìa — chỉ bật ở màn hình đang phát trên điện thoại/máy tính bảng
        if (hiRes && t != null && !Device.tv) {
            val info by Playback.info.collectAsState()
            if (remember(t, info) { hiResShown(Device.tv, t, info) }) HiResCornerBadge()
        }
    }
}

/** Bìa tạo sẵn (gradient theo tên album + đĩa vàng) khi file không có ảnh bìa. */
@Composable
fun GeneratedCover(seed: Int) {
    val bases = listOf(0xFF4A2F6B, 0xFF2F4A6B, 0xFF6B4A2F, 0xFF2F6B4F, 0xFF6B2F4A, 0xFF3B2F6B, 0xFF1F5B6B, 0xFF6B5A2F)
    val base = Color(bases[Math.floorMod(seed, bases.size)])
    Canvas(Modifier.fillMaxSize()) {
        drawRect(Brush.linearGradient(listOf(base, Color(0xFF120C1A))))
        val r = size.minDimension
        val c = Offset(size.width / 2, size.height / 2)
        drawCircle(Color(0x33D4B36A), r * 0.34f, c, style = Stroke(r * 0.008f))
        drawCircle(Color(0x55D4B36A), r * 0.24f, c, style = Stroke(r * 0.010f))
        drawCircle(Color(0x88D4B36A), r * 0.14f, c, style = Stroke(r * 0.012f))
        drawCircle(Color(0xFFD4B36A), r * 0.04f, c)
    }
}

/** Thanh sóng âm + tiến trình. Hình dạng sóng được tạo từ đường dẫn file (chưa phải sóng âm thật, sẽ làm ở giai đoạn sau). */
@Composable
fun Waveform(seed: Int, progress: Float, modifier: Modifier = Modifier, played: Color? = null, base: Color? = null) {
    val n = 110
    val hs = remember(seed) {
        val r = java.util.Random(seed.toLong()); val raw = FloatArray(n) { 0.2f + 0.8f * r.nextFloat() }
        FloatArray(n) { i -> (raw[maxOf(0, i - 1)] + raw[i] * 2 + raw[minOf(n - 1, i + 1)]) / 4f }
    }
    Canvas(modifier) {
        val w = size.width / n
        hs.forEachIndexed { i, h ->
            val bh = size.height * h
            drawRoundRect(if (i < progress * n) (played ?: C.Gold) else (base ?: C.Dim), Offset(i * w + w * 0.15f, (size.height - bh) / 2), Size(w * 0.7f, bh), CornerRadius(w * 0.3f))
        }
    }
}

@Composable
fun TrackRow(i: Int, t: Track, current: Boolean, compact: Boolean = false, menu: TrackMenu.Ctx = TrackMenu.Ctx.Library, onClick: () -> Unit) =
    Focusable(onClick, Modifier.fillMaxWidth(), selected = current, onLong = { TrackMenu.open(t, menu) }) { f ->
        val hs = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
        val hov by hs.collectIsHoveredAsState()
        Row(Modifier.hoverable(hs).padding(if (compact) 5.dp else 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 14.dp)) {
            T("${i + 1}", if (compact) 13 else 16, C.Muted, Modifier.width(if (compact) 26.dp else 36.dp))
            CoverImage(t, Modifier.size(if (compact) 38.dp else 56.dp), if (GlassTheme.on) 10 else 4)
            Column(Modifier.weight(1f)) {
                TM(t.title, if (compact) 16 else 19, if (current) C.Gold else C.Text, run = f || hov)
                if (!Device.tv && remember(t.bits, t.ext) { HiRes.forTrack(t) }) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    T("${t.artist} · ${t.ext.uppercase()}", if (compact) 12 else 14, C.Muted, Modifier.weight(1f, fill = false))
                    HiResBadge(size = 9)
                } else T("${t.artist} · ${t.ext.uppercase()}", if (compact) 12 else 14, C.Muted)
            }
            if (t.path in Favorites.paths.value) Icon(Icons.Filled.Favorite, null, tint = C.Gold, modifier = Modifier.size(if (compact) 16.dp else 22.dp))
            T(fmt(t.durationMs), if (compact) 12 else 14, C.Muted)
        }
    }


/** Hình dạng nút/ô theo giao diện đang chọn: Robot = góc vát, Nhôm = góc vuông nhẹ, Cổ điển = bo tròn lớn, Mặc định = giữ nguyên. Hình tròn không đổi. */
@Composable
fun uiShapeOf(shape: Shape): Shape {
    if (shape === androidx.compose.foundation.shape.CircleShape || shape !is RoundedCornerShape) return shape
    return when (Themes.style.value) {
        GlassTheme.ID -> RoundedCornerShape(10.dp)
        5 -> ChamferShape(7.dp)
        in 6..15 -> RoundedCornerShape((Brands.cur?.radius ?: 8).dp)
        4 -> RoundedCornerShape(3.dp)
        1 -> RoundedCornerShape(20.dp)
        else -> shape
    }
}

/** Nền một trang: giao diện Robot có nền lưới + vân quét, còn lại là màu nền. */
@Composable
fun Modifier.pageBg(): Modifier = if (Themes.style.value == 5) this.sfBackdrop() else if (GlassTheme.on) this else this.background(C.Bg)

@Composable
fun uiShape(r: androidx.compose.ui.unit.Dp): Shape = uiShapeOf(RoundedCornerShape(r))
