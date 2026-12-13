package com.grape.play

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import kotlinx.coroutines.delay

/**
 * Màn Đang phát (TV). Ở chế độ 4K (canvas rộng 1760 dp) cả màn được phóng đúng tỷ lệ so với canvas FHD 1560 dp.
 * [alu] = giao diện "Nhôm phay xước": cùng bố cục nhưng tấm nhôm sáng có vân xước, ô đen, đồng hồ VU nền vàng, kim đen.
 *
 * Bố cục: mọi thứ chia đôi theo đường giữa của cột chính — ảnh bìa | hộp thông số; hai đồng hồ VU (hoặc Thiết bị nhận | Kết nối);
 * nút Phát/Dừng nằm đúng trên đường giữa đó, hai bên mỗi bên hai nút.
 */
@Composable
fun NowPlaying(onNav: (Screen) -> Unit, onAdd: () -> Unit, onOut: () -> Unit, alu: Boolean = false, sf: Boolean = false) {
    // Khung thiết kế 1560×878: co/giãn đều để luôn vừa trọn màn hình (kể cả khi TV cắt viền hoặc độ phân giải khác)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val k = minOf(maxWidth.value / 1560f, maxHeight.value / 878f).coerceIn(0.5f, 2.2f)
        val d = LocalDensity.current
        if (kotlin.math.abs(k - 1f) > 0.02f) CompositionLocalProvider(LocalDensity provides Density(d.density * k, d.fontScale)) { if (sf) SciFiNow(onNav, onOut) else NowPlayingBody(onNav, onAdd, onOut, alu) }
        else if (sf) SciFiNow(onNav, onOut) else NowPlayingBody(onNav, onAdd, onOut, alu)
    }
}

private const val COVER = 420
/** Bảng màu theo giao diện: mặc định đọc từ theme đang chọn, "Nhôm" dùng màu cố định (đen / vàng / nhôm). */
internal class Skin(val alu: Boolean, val sf: Boolean = false) {
    val panel: Color get() = if (alu) Color.Transparent else C.Panel
    val line: Color get() = if (alu) Color(0x59241A05) else C.Line
    val acc: Color get() = if (alu) AluTheme.g.accent else C.Gold
    val text: Color get() = if (alu) AluAmberInk else C.Text
    val muted: Color get() = if (alu) AluTheme.g.muted else C.Muted
    /** Chữ/biểu tượng nằm trực tiếp trên nền (nhôm sáng → mực đen). */
    val ink: Color get() = if (alu) Color(0xFF111111) else C.Text
    val inkMuted: Color get() = if (alu) Color(0x99111111) else C.Muted
    val inkAcc: Color get() = if (alu) Color(0xFF111111) else C.Gold
}

/** Màu đánh giá tín hiệu: trên nền hổ phách dùng sắc đậm để đọc được. */
private fun Grade.on(sk: Skin): Color = if (!sk.alu) color else if (AluTheme.g.light) when (this) { Grade.GREEN -> Color(0xFF9BFFB5); Grade.YELLOW -> Color(0xFFFFE08A); else -> Color(0xFFFFB4AE) } else when (this) { Grade.GREEN -> Color(0xFF0F5A22); Grade.YELLOW -> Color(0xFF7A4A00); else -> AluTheme.g.warn }

@Composable
private fun PillX(sk: Skin, text: String) = if (!sk.alu) Pill(text)
    else Box(Modifier.border(1.dp, AluAmberInk, RoundedCornerShape(4.dp)).padding(horizontal = 10.dp, vertical = 4.dp)) { T(text, 13, AluAmberInk, bold = true) }

@Composable
private fun NowPlayingBody(onNav: (Screen) -> Unit, onAdd: () -> Unit, onOut: () -> Unit, alu: Boolean) {
    val sk = remember(alu) { Skin(alu) }
    val queue by Playback.queue.collectAsState()
    val idx by Playback.index.collectAsState()
    val playing by Playback.playing.collectAsState()
    val pos by Playback.position.collectAsState()
    val dur by Playback.duration.collectAsState()
    val info by Playback.info.collectAsState()
    val shuffle by Playback.shuffle.collectAsState()
    val repeat by Playback.repeat.collectAsState()
    val error by Playback.error.collectAsState()
    val lv by Playback.level.levels.collectAsState()
    val pcm by Playback.level.fmt.collectAsState()
    val outName by Playback.outName.collectAsState()
    val remote by Playback.remote.collectAsState()
    val t = queue.getOrNull(idx)
    val isFav = t != null && t.path in Favorites.paths.value
    val isDsd = t != null && (t.ext == "dsf" || t.ext == "dff")
    val playReq = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { playReq.requestFocus() } }

    val center: @Composable () -> Unit = {
          Column(Modifier.fillMaxSize().padding(horizontal = if (alu) 0.dp else 40.dp, vertical = if (alu) 0.dp else 20.dp)) {
            if (!alu) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                T("ĐANG PHÁT", 14, sk.inkMuted, spaced = true)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                // Phổ tần và ảnh bìa nằm cùng nhóm với thông tin bài hát
                Focusable({ Overlay.spectrum.value = true }, shape = RoundedCornerShape(6.dp), ring = C.Gold, selColor = C.Sel) { T("📊 Phổ tần", 16, sk.inkAcc, Modifier.padding(14.dp, 6.dp), bold = true) }
                Focusable({ Overlay.mediaStart = "now"; Overlay.media.value = true }, shape = RoundedCornerShape(6.dp), ring = C.Gold, selColor = C.Sel) { T("🔍 Tìm ảnh bìa", 16, sk.inkAcc, Modifier.padding(14.dp, 6.dp), bold = true) }
                Focusable({ Overlay.info.value = true }, shape = RoundedCornerShape(6.dp), ring = C.Gold, selColor = C.Sel) { T("ⓘ Thông tin", 16, sk.inkAcc, Modifier.padding(14.dp, 6.dp), bold = true) }
                Focusable(onOut, shape = RoundedCornerShape(6.dp), ring = if (alu) AluAmberInk else C.Gold, selColor = if (alu) AluAmberInk.copy(alpha = 0.25f) else C.Sel) { T("Đầu ra · $outName  ▾", 16, sk.inkAcc, Modifier.padding(14.dp, 6.dp), bold = true) }
                }
            }
            if (!alu) Spacer(Modifier.height(8.dp))
            // Ảnh bìa và hộp thông số chia đôi bằng nhau, đường giữa trùng với đường giữa của hàng hộp bên dưới và với nút Phát/Dừng
            Column(if (alu) Modifier.fillMaxWidth().height(AluMergedH).aluScreen() else Modifier) {   // Nhôm: ảnh bìa + thông số + VU/thiết bị nhận gộp một màn hình, ngăn bằng vạch mực đen
            Row(horizontalArrangement = Arrangement.spacedBy(if (alu) 0.dp else 14.dp)) {
                CoverImage(t, Modifier.weight(1f).height(COVER.dp), if (alu) 0 else 10)
                if (alu) AluDivV(Modifier.height(COVER.dp))
                Column(Modifier.weight(1f).height(COVER.dp).then(if (alu) Modifier.padding(12.dp, 10.dp) else Modifier)) {
                    if (t == null) {
                        T("Chưa có bài nào đang phát", 38, sk.text, serif = true, lines = 2)
                        T("Vào Thư viện để chọn nhạc", 20, sk.muted)
                    } else {
                        val i = info
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                PillX(sk, quality(t, i))
                                if (i != null && i.sampleRate > 0 && i.bits > 0) PillX(sk, if (isDsd) "${dsdLabel(i.sampleRate)} · 1-BIT" else "${i.bits}-BIT / ${khz(i.sampleRate)}")
                            }
                            Focusable({ Favorites.toggle(t) }, Modifier.size(38.dp), CircleShape, ring = if (alu) AluAmberInk else C.Gold, selColor = if (alu) AluAmberInk.copy(alpha = 0.25f) else C.Sel) {
                                Icon(if (isFav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, "Yêu thích", tint = if (isFav) sk.acc else sk.text, modifier = Modifier.align(Alignment.Center).size(24.dp))
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        TM(t.title, 34, sk.text, Modifier.fillMaxWidth(), serif = true)
                        T(t.artist, 22, sk.acc)
                        T("Album: ${t.album}", 16, sk.muted, lines = 1)
                        Spacer(Modifier.height(8.dp))
                        Box(Modifier.fillMaxWidth().height(1.dp).background(sk.line))
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Spec(sk, "Định dạng", if (isDsd) dsdLabel(i?.sampleRate ?: t.sr) else t.ext.uppercase(), Modifier.weight(1f))
                            Spec(sk, "Độ sâu bit", ((i?.bits ?: 0).takeIf { it > 0 } ?: t.bits).let { if (it > 0) "$it-bit" else "—" }, Modifier.weight(1f))
                            Spec(sk, "Tần số", if (isDsd) mhz(i?.sampleRate ?: t.sr) else khz(i?.sampleRate ?: 0), Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Spec(sk, "Bitrate", if (i != null && i.bitrateKbps > 0) "%,d kbps".format(i.bitrateKbps) else "—", Modifier.weight(1f))
                            Spec(sk, "Kênh", channelName(i?.channels ?: 0), Modifier.weight(1f))
                            Spec(sk, "Nguồn", t.sourceName.substringBefore(" · "), Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(8.dp))
                        Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(8.dp)).then(if (alu) Modifier.background(AluTheme.g.fill) else Modifier).border(1.dp, sk.line, RoundedCornerShape(8.dp)).padding(12.dp, 6.dp)) {
                            val src = if (isDsd) "${dsdLabel(i?.sampleRate ?: t.sr)} ${mhz(i?.sampleRate ?: t.sr)}"
                                else if (i != null && i.sampleRate > 0) "${t.ext.uppercase()} ${i.bits.takeIf { it > 0 } ?: ""}/${khz(i.sampleRate)}" else t.ext.uppercase()
                            val dspOn = !DspParams.isFlat() && remote == null   // EQ chỉ áp dụng khi phát trên TV, không áp dụng khi gửi file tới thiết bị khác
                            val (grade, gl) = signalGrade(t, i, pcm, remote)
                            Column {
                                T("ĐƯỜNG TÍN HIỆU", 11, sk.muted)
                                Focusable({ BitPerfectUi.open.value = true }) { T((if (grade == Grade.GREEN) "✓ " else "") + gl + "  ⓘ", 16, grade.on(sk), Modifier.padding(4.dp, 2.dp), bold = true, lines = 2) }
                                val err = error
                                if (err != null) T(err.lines().first().take(160), 14, sk.acc, lines = 3)   // lỗi hiện ngay trong hộp này, không chiếm thêm chỗ
                                else {
                                    T(if (remote != null) (if (dopActive(t, i, remote)) "Tín hiệu: $src → DoP 24-bit/176,4 kHz → $outName" else "Tín hiệu: $src → $outName (file gốc, thiết bị tự giải mã)") else "Tín hiệu: $src → ${pcm.ifEmpty { "PCM" }}${if (dspOn) " → EQ" else ""} → $outName", 14, grade.on(sk), lines = 3)
                                    if (dspOn) T("⚠ EQ đang chỉnh — có thể méo nếu tăng cao", 13, Grade.YELLOW.on(sk), lines = 1)
                                }
                            }
                        }
                    }
                }
            }
            if (alu) AluDivH() else Spacer(Modifier.height(8.dp))
            // Hàng hộp phía dưới (hai hộp bằng nhau, đường giữa thẳng với đường giữa ảnh bìa/thông số):
            // phát trên TV → hai đồng hồ VU kim; phát tới UPnP/Cast (không đo được mức) → thiết bị nhận + kết nối
            Row(Modifier.fillMaxWidth().height(if (alu) AluBoxesH else 150.dp), horizontalArrangement = Arrangement.spacedBy(if (alu) 0.dp else 14.dp)) {
                val r = remote
                if (r == null && alu) {
                    AluVuWindow(if (playing) lv.first else 0f, if (playing) lv.second else 0f, Modifier.fillMaxSize(), framed = false)
                } else if (r == null) {
                    VuDial(sk, "L", if (playing) lv.first else 0f, Modifier.weight(1f).fillMaxHeight())
                    VuDial(sk, "R", if (playing) lv.second else 0f, Modifier.weight(1f).fillMaxHeight())
                } else if (alu) {
                    // Một cửa sổ kính liền khối chứa hai nửa: Thiết bị nhận | Kết nối & phát liên tục (đồng bộ với cửa sổ VU)
                    Box(Modifier.fillMaxSize()) {
                        Row(Modifier.fillMaxSize().padding(horizontal = 6.dp), horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                            ReceiverBox(sk, r!!, t, info, Modifier.weight(1f).fillMaxHeight())
                            AluDivV(Modifier.padding(vertical = 10.dp).fillMaxHeight())
                            LinkBox(sk, r, t, playing, Modifier.weight(1f).fillMaxHeight())
                        }
                    }
                } else {
                    ReceiverBox(sk, r!!, t, info, Modifier.weight(1f).fillMaxHeight())
                    LinkBox(sk, r, t, playing, Modifier.weight(1f).fillMaxHeight())
                }
            }
            }   // hết khối gộp
            if (alu) Spacer(Modifier.height(AluGap)) else Spacer(Modifier.weight(1f))

            var wf by remember { mutableStateOf(false) }
            var armed by remember { mutableStateOf(false) }   // tua chỉ hoạt động sau khi bấm OK/chuột vào dải sóng
            Column(Modifier.fillMaxWidth().then(if (alu) Modifier.height(AluWaveH).aluScreen().padding(10.dp, 6.dp) else Modifier)) {
                Box(
                    Modifier.fillMaxWidth().height(46.dp)
                        .onFocusChanged { wf = it.isFocused; if (!it.isFocused) armed = false }
                        .then(if (armed) Modifier.border(3.dp, sk.acc, RoundedCornerShape(6.dp)).background(sk.acc.copy(alpha = 0.12f)) else if (wf) Modifier.border(2.dp, sk.acc.copy(alpha = 0.6f), RoundedCornerShape(6.dp)) else Modifier)
                        .onKeyEvent { e ->
                            if (!armed || e.type != KeyEventType.KeyDown) false
                            else if (e.key == Key.DirectionLeft) { Playback.seekBy(-10_000); true }
                            else if (e.key == Key.DirectionRight) { Playback.seekBy(10_000); true }
                            else if (e.key == Key.Back || e.key == Key.Escape) { armed = false; true }
                            else false
                        }
                        .clickable { armed = !armed }
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) { if (armed) T("◀ ▶ tua 10 giây · bấm OK để khóa", 11, sk.acc, Modifier.align(Alignment.TopEnd)); Waveform(t?.path.hashCode(), if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f, Modifier.fillMaxSize(), if (alu) AluAmberInk else null, if (alu) AluTheme.g.waveBase else null) }
                Row(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 2.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    val tm = if (alu) sk.muted else sk.muted
                    T(fmt(pos), 15, tm)
                    T((if (shuffle) "Ngẫu nhiên" else "Tuần tự") + " · " + when (repeat) { Player.REPEAT_MODE_ONE -> "Lặp một bài"; Player.REPEAT_MODE_ALL -> "Lặp toàn bộ danh sách"; else -> "Không lặp" }, 15, sk.acc)
                    T(fmt(dur), 15, tm)
                }
            }
            // Nút điều khiển: Phát/Dừng đúng giữa hàng (= đường giữa các hộp phía trên), mỗi bên hai nút cách đều
            Row(Modifier.fillMaxWidth().then(if (alu) Modifier.weight(1f) else Modifier.height(108.dp)), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(36.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                    IconBtn(sk, Icons.Filled.Shuffle, "Ngẫu nhiên", shuffle) { Playback.toggleShuffle() }
                    IconBtn(sk, Icons.Filled.SkipPrevious, "Bài trước", false) { Playback.prev() }
                }
                Spacer(Modifier.width(36.dp))
                if (alu) AluButton(80.dp, playing, if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (playing) "Tạm dừng" else "Phát", playReq) { Playback.toggle() }
                else Focusable({ Playback.toggle() }, Modifier.size(112.dp), CircleShape, ring = if (alu) AluBlack else C.Text, requester = playReq) {
                    Box(
                        Modifier.align(Alignment.Center).size(100.dp).clip(CircleShape).background(if (alu) AluBlack else C.Gold)
                            .then(if (alu) Modifier.border(3.dp, AluYellow, CircleShape) else Modifier),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (playing) "Tạm dừng" else "Phát", tint = if (alu) AluYellow else C.Bg, modifier = Modifier.size(58.dp))
                    }
                }
                Spacer(Modifier.width(36.dp))
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(36.dp, Alignment.Start), verticalAlignment = Alignment.CenterVertically) {
                    IconBtn(sk, Icons.Filled.SkipNext, "Bài sau", false) { Playback.next() }
                    IconBtn(sk, if (repeat == Player.REPEAT_MODE_ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat, "Lặp lại", repeat != Player.REPEAT_MODE_OFF) { Playback.cycleRepeat() }
                }
            }
          }
    }
    if (alu) {
        Box(Modifier.fillMaxSize().brushedAluminum()) {
            Column(Modifier.fillMaxSize().padding(start = 32.dp, end = 32.dp, top = 24.dp)) {
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(AluGap)) {
                    AluRail(Screen.NOW, onNav, remote != null)
                    Box(Modifier.weight(1f).fillMaxHeight()) { center() }
                    AluQueue(queue, idx, remote != null, onOut)
                }
            }
            AluScrew(Modifier.align(Alignment.TopStart).padding(7.dp)); AluScrew(Modifier.align(Alignment.TopEnd).padding(7.dp))
            AluScrew(Modifier.align(Alignment.BottomStart).padding(7.dp)); AluScrew(Modifier.align(Alignment.BottomEnd).padding(7.dp))
        }
    } else Row(Modifier.fillMaxSize().pageBg()) {
        Rail(Screen.NOW, onNav, onAdd, onOut)
        Box(Modifier.weight(1f).fillMaxHeight()) { center() }
        QueuePanel(queue, idx, false)
    }
}

@Composable
private fun Box1(sk: Skin, title: String, modifier: Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column((if (sk.alu || sk.sf) modifier else modifier.clip(RoundedCornerShape(10.dp)).border(1.dp, sk.line, RoundedCornerShape(10.dp)).background(sk.panel)).padding(12.dp, 8.dp)) {
        T(title, 11, sk.muted, spaced = true)
        content()
    }

/** Đồng hồ VU kim: thang -40…+3 dB, vùng đỏ từ 0 dB trở lên; kim chạy mượt theo mức đỉnh thật của luồng PCM đang phát trên TV. */
@Composable
private fun VuDial(sk: Skin, label: String, level: Float, modifier: Modifier) {
    val db = if (level <= 0.0005f) -60f else (20f * kotlin.math.log10(level)).coerceAtMost(6f)
    val frac by animateFloatAsState(((db + 40f) / 43f).coerceIn(0f, 1f), tween(140), label = "vu")
    val red = Color(0xFFE5575A)
    Box(modifier.clip(RoundedCornerShape(10.dp)).border(1.dp, sk.line, RoundedCornerShape(10.dp)).background(sk.panel)) {
        Box(Modifier.fillMaxSize()) {
            Canvas(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 8.dp)) {
                val cx = size.width / 2f
                val cy = size.height * 1.02f
                val r = minOf(size.width * 0.42f, size.height * 0.92f)
                val sw = 3.dp.toPx()
                val half = 55f   // nửa góc quét (độ) so với phương thẳng đứng
                fun ang(f: Float) = Math.toRadians((-half + 2 * half * f).toDouble())
                drawArc(C.Dim, -90f - half, 2 * half, false, Offset(cx - r, cy - r), Size(2 * r, 2 * r), style = Stroke(sw))
                val redF = 40f / 43f
                drawArc(red, -90f - half + 2 * half * redF, 2 * half * (1f - redF), false, Offset(cx - r, cy - r), Size(2 * r, 2 * r), style = Stroke(sw))
                for (d in listOf(-40f, -30f, -20f, -10f, -5f, 0f, 3f)) {
                    val a = ang((d + 40f) / 43f); val sn = Math.sin(a).toFloat(); val cs = Math.cos(a).toFloat()
                    drawLine(if (d > 0f) red else C.Muted, Offset(cx + sn * r * 0.86f, cy - cs * r * 0.86f), Offset(cx + sn * r * 0.98f, cy - cs * r * 0.98f), 2.dp.toPx())
                }
                val a = ang(frac); val sn = Math.sin(a).toFloat(); val cs = Math.cos(a).toFloat()
                drawLine(C.Gold, Offset(cx, cy), Offset(cx + sn * r * 0.94f, cy - cs * r * 0.94f), 3.dp.toPx(), StrokeCap.Round)
                drawCircle(C.Gold, 6.dp.toPx(), Offset(cx, cy))
            }
            T(label, 16, C.Gold, Modifier.align(Alignment.TopStart).padding(12.dp, 6.dp), bold = true)
            T(if (db <= -60f) "-∞ dB" else "%.1f dB".format(db), 13, C.Muted, Modifier.align(Alignment.BottomEnd).padding(12.dp, 6.dp))
            T("VU", 11, C.Muted, Modifier.align(Alignment.TopEnd).padding(12.dp, 8.dp), spaced = true)
        }
    }
}

/** Thanh ngang nhỏ: [frac] 0..1. */
@Composable
private fun MiniBar(sk: Skin, frac: Float, modifier: Modifier = Modifier) = Canvas(modifier.fillMaxWidth().height(9.dp)) {
    val cr = androidx.compose.ui.geometry.CornerRadius(size.height / 2)
    drawRoundRect(sk.line, cornerRadius = cr)
    if (frac > 0f) drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFF8A7340), sk.acc)), size = Size(size.width * frac.coerceIn(0f, 1f), size.height), cornerRadius = cr)
}

/** Hộp "Thiết bị nhận": tên, giao thức, IP và thanh âm lượng loa (cập nhật khi chỉnh trên loa hoặc app hãng). */
@Composable
internal fun ReceiverBox(sk: Skin, r: Renderer, t: Track?, i: AudioInfo?, modifier: Modifier) {
    val h by RemoteStats.health.collectAsState()
    val fs = if (sk.sf) 12 else 13
    Box1(sk, "THIẾT BỊ NHẬN", modifier) {
        Column(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.SpaceEvenly) {
            T(r.name, if (sk.alu) 16 else 18, sk.text, bold = true, lines = if (sk.alu) 2 else 1)
            val dsd = t != null && StreamServer.isDsdFile(t)
            T((if (r.kind == "cast") "Google Cast" else "UPnP / OpenHome") + (if (dsd) " · " + (if (dopActive(t!!, i, r)) "DSD: DoP" else "DSD: file gốc") else ""), fs, sk.acc, lines = 1)
            T("IP ${r.host}" + (if (r.port > 0) ":${r.port}" else ""), fs, sk.muted, lines = 1)
            if (h.volume >= 0) Column {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    T("Âm lượng loa", fs, sk.muted); T("${h.volume}%", fs, sk.text, bold = true)
                }
                MiniBar(sk, h.volume / 100f, Modifier.padding(top = 3.dp))
            } else T(if (r.kind == "cast") "Thiết bị tự giải mã luồng nhận được" else "Thiết bị tự kéo nhạc về và giải mã", fs, sk.muted, lines = 2)
        }
    }
}

/**
 * Hộp "Kết nối & phát liên tục". Cột trái: thanh đệm của loa (giây nhạc đã tải trước), phản hồi, mất kết nối, trạng thái, bài kế.
 * Cột phải: đồ thị tốc độ TV gửi nhạc cho loa (kbit/s), nhảy theo từng đợt loa kéo dữ liệu.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun LinkBox(sk: Skin, r: Renderer, t: Track?, playing: Boolean, modifier: Modifier) {
    val h by RemoteStats.health.collectAsState()
    val viaTv = t != null && !t.path.startsWith("http")
    val fs = if (sk.sf) 12 else 13
    val mq = Modifier
    Box1(sk, "KẾT NỐI & PHÁT LIÊN TỤC", modifier) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(Modifier.weight(1f)) {
                if (viaTv && h.bufferSec >= 0) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        T("Đệm của loa", fs, sk.muted); T("≈ ${h.bufferSec} s", fs, if (h.bufferSec < 8) sk.acc else Grade.GREEN.on(sk), bold = true)
                    }
                    MiniBar(sk, (h.bufferSec / 60f), Modifier.padding(top = 3.dp, bottom = 3.dp))
                }
                T("Phản hồi: " + (if (h.latencyMs > 0) "${h.latencyMs} ms" else "—"), fs, if (h.latencyMs > 600) sk.acc else sk.text, mq, lines = 1)
                T("Mất kết nối: ${h.drops}", fs, if (h.drops > 0) sk.acc else sk.text, mq, lines = 1)
                T("Trạng thái: " + stateText(h.state, playing), fs, if (h.state == "MẤT KẾT NỐI") sk.acc else sk.text, mq, lines = 1)
                T("Bài kế tiếp: " + (if (r.kind != "upnp") "do thiết bị" else if (!h.nextSupported) "app nạp khi hết bài" else if (h.nextArmed) "đã nạp sẵn ✓" else "chưa nạp"), fs, sk.muted, mq, lines = 1)
                if (h.otherController) T("⚠ Máy khác đang điều khiển loa", fs - 1, sk.acc, lines = 2)
            }
            Column(Modifier.weight(1f)) {
                val last = h.kbps.lastOrNull()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    T("Tốc độ kéo nhạc", fs, sk.muted)
                    if (viaTv && last != null) T(if (last >= 1000) "%.1f Mbps".format(last / 1000f) else "$last kbps", fs, sk.text, bold = true)
                }
                if (viaTv) Spark(sk, h.kbps, Modifier.fillMaxWidth().weight(1f).padding(top = 4.dp))
                else T("Loa kéo nhạc thẳng từ nguồn, không qua TV", fs - 1, sk.muted, Modifier.padding(top = 4.dp).then(mq), lines = if (sk.sf) 2 else 3)
            }
        }
    }
}

private fun stateText(s: String, playing: Boolean) = when (s) {
    "PLAYING" -> "Đang phát"; "PAUSED_PLAYBACK", "PAUSED_RECORDING" -> "Tạm dừng"; "TRANSITIONING" -> "Đang chuyển"
    "STOPPED", "NO_MEDIA_PRESENT" -> "Dừng"; "MẤT KẾT NỐI" -> "Mất kết nối"
    else -> if (playing) "Đang phát" else "Chờ"
}

/** Đồ thị cột tốc độ gửi nhạc, 60 lần đo gần nhất (cột mới nhất ở bên phải). */
@Composable
private fun Spark(sk: Skin, v: List<Int>, modifier: Modifier) = Canvas(modifier) {
    val n = 40
    val data = v.takeLast(n)
    if (data.isEmpty()) return@Canvas
    val mx = maxOf(400, data.max()).toFloat()
    val w = size.width / n
    data.forEachIndexed { k, kb ->
        val x = (n - data.size + k) * w
        val hgt = (size.height * (kb / mx)).coerceIn(2.dp.toPx(), size.height)
        drawRect(if (kb > 0) sk.acc else sk.line, Offset(x + w * 0.15f, size.height - hgt), Size(w * 0.7f, hgt))
    }
}

@Composable
private fun Spec(sk: Skin, label: String, value: String, modifier: Modifier, size: Int = 17) = Column(modifier.height(56.dp).clip(RoundedCornerShape(8.dp)).then(if (sk.alu) Modifier.background(AluTheme.g.fill) else Modifier).border(1.dp, sk.line, RoundedCornerShape(8.dp)).padding(9.dp, 6.dp)) {
    T(Lang.tr(label).uppercase(), 10, sk.muted)
    T(value, size, sk.text)
}

@Composable
private fun IconBtn(sk: Skin, icon: ImageVector, desc: String, active: Boolean, onClick: () -> Unit) {
    if (sk.alu) { AluButton(56.dp, active, icon, desc, onClick = onClick); return }
    Focusable(onClick, Modifier.size(96.dp), CircleShape) {
        Icon(icon, desc, tint = if (active) C.Gold else C.Text, modifier = Modifier.align(Alignment.Center).size(46.dp))
    }
}

@Composable
private fun QueuePanel(queue: List<Track>, idx: Int, alu: Boolean) {
    val st = rememberLazyListState()
    LaunchedEffect(idx, queue.size) { if (queue.isNotEmpty()) st.animateScrollToItem(idx.coerceIn(0, queue.lastIndex)) }
    val total = remember(queue) { queue.sumOf { it.durationMs } }
    Column(Modifier.width(460.dp).fillMaxHeight().background(if (alu) Color(0xFF0C0C0D) else C.Side).padding(horizontal = 24.dp, vertical = 26.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            T("Danh sách phát", 30, if (alu) Color.White else C.Text, serif = true)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Focusable({ Playback.shuffleQueue() }) { T("⤮ Trộn", 13, if (alu) Color.White else C.Gold, Modifier.padding(10.dp, 4.dp)) }
                T("${queue.size} bài · ${fmt(total)}", 13, if (alu) Color(0xA6FFFFFF) else C.Muted)
            }
        }
        Spacer(Modifier.height(10.dp))
        if (queue.isEmpty()) T("Danh sách đang trống", 18, C.Muted)
        LazyColumn(state = st, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            itemsIndexed(queue) { i, t -> TrackRow(i, t, i == idx, compact = true, menu = TrackMenu.Ctx.Queue(i)) { Playback.jump(i) } }
        }
    }
}

fun dsdLabel(rate: Int) = if (rate >= 44100) "DSD" + (rate / 44100) else "DSD"
fun mhz(rate: Int) = if (rate <= 0) "—" else "%.4f MHz".format(rate / 1_000_000.0)
