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
    val DeepBlack = Color(0xFF080808)
    val Graphite = Color(0xFF171717)
    val Champagne = Color(0xFFD9B96C)
    val WarmGold = Color(0xFFEACB82)
    val MutedGold = Color(0xFF806B40)
    val Silver = Color(0xFFA9A7A2)
    val TextMain = Color(0xFFF3F0E8)
    /** Vàng chuyển sắc dùng cho thanh tiến trình, nút Phát/Dừng. */
    val GoldBrush: Brush get() = Brush.horizontalGradient(listOf(MutedGold, Champagne, WarmGold))
}

object GlassTheme {
    const val ID = 20
    private val pal = Palette("hiend", "Liquid Glass Hi-End",
        HiEnd.DeepBlack, Color(0x1AFFFFFF), Color(0x12FFFFFF), Color(0x33EACB82), Color(0x4DFFFFFF), Color(0x29D9B96C),
        HiEnd.Champagne, HiEnd.TextMain, HiEnd.Silver, HiEnd.MutedGold, HiEnd.WarmGold)
    /** Chế độ giảm hiệu ứng: bỏ các quầng sáng, chỉ còn nền chuyển sắc đơn giản. Tự bật trên máy RAM thấp. */
    val lite = androidx.compose.runtime.mutableStateOf(false)
    private var sp: android.content.SharedPreferences? = null
    fun init(ctx: android.content.Context) {
        if (sp != null) return
        val p = ctx.getSharedPreferences("glass", android.content.Context.MODE_PRIVATE)
        sp = p
        lite.value = if (p.contains("lite")) p.getBoolean("lite", false)
            else (ctx.getSystemService(android.content.Context.ACTIVITY_SERVICE) as? android.app.ActivityManager)?.isLowRamDevice == true
    }
    fun setLite(v: Boolean) { lite.value = v; sp?.edit()?.putBoolean("lite", v)?.apply() }
    val palette: Palette get() = pal
    val base: Color get() = HiEnd.DeepBlack
    val on: Boolean get() = Themes.style.value == ID
}

/**
 * Nền tĩnh (không chuyển động: tiết kiệm CPU/GPU, không in bóng OLED): đen → than chì → vàng đậm ở đáy,
 * cộng hai quầng sáng champagne dịu. Chế độ giảm hiệu ứng chỉ vẽ phần chuyển sắc tuyến tính.
 */
fun Modifier.glassBackdrop(): Modifier = this.drawBehind {
    val w = size.width; val h = size.height; val r = maxOf(w, h)
    drawRect(Brush.verticalGradient(listOf(HiEnd.DeepBlack, Color(0xFF110F0C), Color(0xFF2A2112)), 0f, h))
    if (GlassTheme.lite.value) return@drawBehind
    fun glow(cx: Float, cy: Float, rad: Float, a: Float) =
        drawCircle(Brush.radialGradient(listOf(HiEnd.Champagne.copy(alpha = a), Color.Transparent), Offset(cx * w, cy * h), rad * r), rad * r, Offset(cx * w, cy * h))
    glow(.85f, .08f, .55f, .16f)
    glow(.10f, .95f, .6f, .20f)
}

/** Quầng sáng vàng nằm sau ảnh bìa (vẽ phía sau nội dung). Giảm hiệu ứng: tắt. */
fun Modifier.goldHalo(strength: Float = 0.28f): Modifier = if (GlassTheme.lite.value) this else this.drawBehind {
    val r = maxOf(size.width, size.height) * 0.75f
    drawCircle(Brush.radialGradient(listOf(HiEnd.WarmGold.copy(alpha = strength), Color.Transparent), center, r), r, center)
}

/** Khối kính: nền trắng mờ chuyển sắc, viền mảnh có vệt phản chiếu sáng ở góc trên trái. */
fun Modifier.glassPanel(r: Dp = 24.dp): Modifier {
    val sh = RoundedCornerShape(r)
    return this.clip(sh)
        .background(Brush.linearGradient(listOf(Color(0x24FFFFFF), Color(0x0AFFFFFF))))
        .border(1.dp, Brush.linearGradient(listOf(Color(0x80F4DFA8), Color(0x14FFFFFF), Color(0x40D9B96C))), sh)
}
