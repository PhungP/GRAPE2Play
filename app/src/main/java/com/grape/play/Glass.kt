package com.grape.play

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Design System "Liquid Glass Hi-End" (kiểu giao diện 20): đen sang trọng + vàng champagne, kính bán trong suốt.
 *  - Điện thoại: đây là giao diện DUY NHẤT (xem Themes.init / Themes.setStyle).
 *  - TV: một lựa chọn bên cạnh giao diện Classic, không thay thế Classic.
 * Mọi khung dùng C.Panel / C.Side / C.Line tự thành kính vì màu bảng bên dưới là màu bán trong suốt.
 * Kính được mô phỏng bằng độ trong suốt + viền sáng (không làm mờ nền thật) để nhẹ GPU trên TV yếu.
 */
object HiEnd {
    /** Đen thuần chỉ cho nền gốc (AMOLED tắt điểm ảnh); DeepBlack giữ cho chữ/biểu tượng trên nền vàng. */
    val PureBlack = Color(0xFF000000)
    val DeepBlack = Color(0xFF080808)
    val Graphite = tune(Color(0xFF191919))
    // Bảng v3.8.5: bão hòa vàng +~10% (giữ nguyên sắc độ), chữ/bạc sáng hơn ~10% so với nền để tăng tương phản.
    val Champagne = tune(Color(0xFFEAC25C))   // trước: D9B96C (sáng hơn theo ảnh mẫu)
    val WarmGold = tune(Color(0xFFF8D97E))    // trước: EACB82
    val MutedGold = tune(Color(0xFF9C8040))   // trước: 806B40
    val Silver = tune(Color(0xFFB7B5AF))      // trước: A9A7A2
    val TextMain = tune(Color(0xFFFAF7EF))    // trước: F3F0E8
    /** Vàng chuyển sắc dùng cho thanh tiến trình, nút Phát/Dừng. */
    val GoldBrush: Brush get() = Brush.horizontalGradient(listOf(tune(Color(0xFFC79A3E)), Champagne, WarmGold))   // v3.8.7: đầu thanh vàng đậm ấm (không còn nâu xám) như ảnh mẫu
    /** Viền + nền nút/phân đoạn đang chọn (viên thuốc vàng như ảnh mẫu). */
    val SelFill: Brush get() = Brush.verticalGradient(listOf(Color(0x66E2B04A), Color(0x33B98425)))
    val SelStroke: Brush get() = Brush.linearGradient(listOf(Color(0xFFF8D97E), Color(0x99C79A3E), Color(0xFFEAC25C)))
}

object GlassTheme {
    const val ID = 20
    private val pal = Palette("hiend", "Liquid Glass Hi-End",
        HiEnd.PureBlack, Color(0x14FFFFFF), Color(0x0FFFFFFF), Color(0x40F8D97E), Color(0x4DFFFFFF), Color(0x3DE2B04A),
        HiEnd.Champagne, HiEnd.TextMain, HiEnd.Silver, HiEnd.MutedGold, HiEnd.WarmGold)
    /** Chế độ giảm hiệu ứng: bỏ các quầng sáng, chỉ còn nền chuyển sắc đơn giản. Tự bật trên máy RAM thấp. */
    val lite = androidx.compose.runtime.mutableStateOf(false)
    private var sp: android.content.SharedPreferences? = null
    fun init(ctx: android.content.Context) {
        if (sp != null) return
        val p = ctx.getSharedPreferences("glass", android.content.Context.MODE_PRIVATE)
        sp = p
        classic.value = p.getBoolean("nowClassic", false)
        infoScroll.value = p.getBoolean("infoScroll", false)
        hideMenuDefault.value = p.getBoolean("hideMenuDefault", true)
        hideMenuClassic.value = p.getBoolean("hideMenuClassic", false)
        lite.value = if (p.contains("lite")) p.getBoolean("lite", false)
            else (ctx.getSystemService(android.content.Context.ACTIVITY_SERVICE) as? android.app.ActivityManager)?.isLowRamDevice == true
    }
    fun setLite(v: Boolean) { lite.value = v; sp?.edit()?.putBoolean("lite", v)?.apply() }
    /** Điện thoại, máy tính bảng: màn Đang phát Classic (bố cục bản 3.9.3-rc11) thay cho mặc định (nút Bit-perfect trên thanh dock). */
    val classic = androidx.compose.runtime.mutableStateOf(false)
    fun setClassic(v: Boolean) { classic.value = v; sp?.edit()?.putBoolean("nowClassic", v)?.apply() }
    /** Màn Đang phát mặc định: cho dòng ca sỹ · album chạy chữ khi quá dài (mặc định tắt). */
    /** Thanh menu ở màn Đang phát: true = ẩn (phương án B), false = thu gọn còn biểu tượng (phương án A). Mỗi bố cục nhớ riêng. */
    val hideMenuDefault = androidx.compose.runtime.mutableStateOf(true)
    val hideMenuClassic = androidx.compose.runtime.mutableStateOf(false)
    val hideMenu: Boolean get() = if (classic.value) hideMenuClassic.value else hideMenuDefault.value
    fun setHideMenu(v: Boolean) {
        if (classic.value) { hideMenuClassic.value = v; sp?.edit()?.putBoolean("hideMenuClassic", v)?.apply() }
        else { hideMenuDefault.value = v; sp?.edit()?.putBoolean("hideMenuDefault", v)?.apply() }
    }
    val infoScroll = androidx.compose.runtime.mutableStateOf(false)
    fun setInfoScroll(v: Boolean) { infoScroll.value = v; sp?.edit()?.putBoolean("infoScroll", v)?.apply() }
    val palette: Palette get() = pal
    val base: Color get() = HiEnd.PureBlack
    val on: Boolean get() = Themes.style.value == ID
}

/**
 * Nền tĩnh (không chuyển động: tiết kiệm CPU/GPU, không in bóng OLED): đen → than chì → vàng đậm ở đáy,
 * cộng hai quầng sáng champagne dịu. Chế độ giảm hiệu ứng chỉ vẽ phần chuyển sắc tuyến tính.
 */
fun Modifier.glassBackdrop(): Modifier = this.drawBehind {
    val w = size.width; val h = size.height; val r = maxOf(w, h)
    // Nền: đen ấm (hơi nâu ở đáy) như ảnh mẫu — vẫn đen thuần ở nửa trên để tiết kiệm OLED.
    drawRect(Brush.verticalGradient(0f to HiEnd.PureBlack, 0.55f to Color(0xFF050403), 0.82f to Color(0xFF0C0904), 1f to Color(0xFF1A1208), startY = 0f, endY = h))
    if (GlassTheme.lite.value) return@drawBehind
    fun glow(cx: Float, cy: Float, rad: Float, a: Float, c: Color = HiEnd.Champagne) =
        drawCircle(Brush.radialGradient(listOf(c.copy(alpha = a), Color.Transparent), Offset(cx * w, cy * h), rad * r), rad * r, Offset(cx * w, cy * h))
    // Quầng vàng ấm: mạnh nhất ở góc dưới trái, nhẹ ở góc trên phải (theo ảnh mẫu)
    glow(.06f, .94f, .62f, .30f, Color(0xFFE2A93C))
    glow(.55f, 1.02f, .55f, .14f, Color(0xFFC98A22))
    glow(.98f, .04f, .50f, .16f, Color(0xFFE8B64A))
    // Hai dải lụa vàng bóng mờ (chỉ 2 đường, không dày đặc): dải dưới và dải phải-trên.
    fun silk(x0: Float, y0: Float, x1: Float, y1: Float, c1x: Float, c1y: Float, c2x: Float, c2y: Float, glowA: Float, lineA: Float) {
        val path = androidx.compose.ui.graphics.Path().apply { moveTo(x0 * w, y0 * h); cubicTo(c1x * w, c1y * h, c2x * w, c2y * h, x1 * w, y1 * h) }
        val gold = Brush.linearGradient(listOf(Color(0xFFFFE08A), Color(0xFFE2A93C), Color(0x00E2A93C)), Offset(x0 * w, y0 * h), Offset(x1 * w, y1 * h))
        drawPath(path, gold, alpha = glowA * .5f, style = androidx.compose.ui.graphics.drawscope.Stroke(r * .060f))   // quầng rộng, rất mờ
        drawPath(path, gold, alpha = glowA, style = androidx.compose.ui.graphics.drawscope.Stroke(r * .020f))
        drawPath(path, gold, alpha = lineA, style = androidx.compose.ui.graphics.drawscope.Stroke(1.6f))               // một đường sáng mảnh
    }
    silk(-.05f, .88f, 1.05f, .97f, .30f, .70f, .62f, 1.02f, .20f, .55f)
    silk(.70f, -.04f, 1.05f, .34f, .90f, .02f, 1.0f, .16f, .12f, .38f)
}

/** Quầng sáng vàng nằm sau ảnh bìa (vẽ phía sau nội dung). Giảm hiệu ứng: tắt. */
fun Modifier.goldHalo(strength: Float = 0.15f): Modifier = if (GlassTheme.lite.value) this else this.drawBehind {
    val r = maxOf(size.width, size.height) * 0.75f
    drawCircle(Brush.radialGradient(listOf(HiEnd.WarmGold.copy(alpha = strength), Color.Transparent), center, r), r, center)
}

/** Khối kính: nền trắng mờ chuyển sắc, viền mảnh có vệt phản chiếu sáng ở góc trên trái. */
fun Modifier.glassPanel(r: Dp = 24.dp): Modifier {
    val sh = RoundedCornerShape(r * 0.5f)   // v3.8.8: giảm độ bo một nửa cho mọi khối kính
    return this.clip(sh)
        .background(Brush.verticalGradient(listOf(Color(0x1FFFFFFF), Color(0x0A000000), Color(0x14000000))))   // highlight mép trên → chìm nhẹ ở đáy
        .border(1.dp, Brush.linearGradient(listOf(Color(0x66F4DFA8), Color(0x14FFFFFF), Color(0x40EAC25C))), sh)
}
