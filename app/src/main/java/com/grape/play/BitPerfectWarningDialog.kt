package com.grape.play

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay

private fun s(vi: String, en: String) = if (Lang.en.value) en else vi

/**
 * P2.11: hộp cảnh báo trước khi bật chế độ 0 dB (bit-perfect phía app) của đường USB độc quyền. Mặc định tiêu điểm ở "Hủy"; nút BẬT chỉ bấm được sau 4 giây.
 */
@Composable
fun BitPerfectWarningDialog(onConfirm: () -> Unit, onCancel: () -> Unit) {
    val cancelFocus = remember { FocusRequester() }
    var wait by remember { mutableStateOf(4) }
    LaunchedEffect(Unit) { runCatching { cancelFocus.requestFocus() }; while (wait > 0) { delay(1000); wait-- } }
    Dialog(onDismissRequest = onCancel, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.dlgW(1000).dlgH(900).clip(RoundedCornerShape(16.dp)).background(C.Dlg).border(1.dp, C.Line, RoundedCornerShape(16.dp)).verticalScroll(rememberScrollState()).dlgPad(48, 36),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            T(s("CẢNH BÁO ÂM LƯỢNG — chế độ 0 dB", "VOLUME WARNING — 0 dB mode"), 34, C.Gold, serif = true, bold = true)
            T(s("Chế độ này gửi âm thanh tới DAC KHÔNG qua gain: mức tín hiệu bằng đúng file gốc (0 dB). Mức nghe bình thường của đường độc quyền là -40 dB; 0 dB lớn hơn 40 dB, tức biên độ gấp 100 lần và nghe to khoảng 16 lần.",
                "This mode sends audio to the DAC with NO gain: the level equals the original file (0 dB). The normal level of the exclusive path is -40 dB; 0 dB is 40 dB higher: 100 times the amplitude and about 16 times as loud."), 17, C.Text, lines = 8)
            T(s("• BỎ TAI NGHE RA KHỎI TAI trước khi bật và khi bấm phát lần đầu. Nhạc hiện đại thường sát mức tối đa; DAC này không có núm âm lượng và âm lượng hệ thống KHÔNG có tác dụng.",
                "• TAKE HEADPHONES OFF YOUR EARS before enabling and before the first play. Modern music is often near full scale; this DAC has no volume knob and the system volume has NO effect."), 17, C.Text, lines = 6)
            T(s("• Nên thử bằng loa nhỏ hoặc ampli có núm chỉnh âm lượng, đặt âm lượng ampli ở mức thấp nhất rồi tăng dần.",
                "• Try it first with a small speaker or an amplifier that has a volume knob: set the amp to its lowest level and raise it slowly."), 17, C.Text, lines = 4)
            T(s("• Không có chỉnh âm lượng trong chế độ này. Bấm phím GIẢM âm lượng (hoặc nút tắt chế độ) để thoát ngay về -40 dB; phím TĂNG không có tác dụng.",
                "• There is no volume control in this mode. Press the volume-DOWN key (or the switch-off button) to leave at once and return to -40 dB; volume-UP does nothing."), 17, C.Text, lines = 5)
            T(s("• Chỉ là bit-perfect PHÍA APP: sau khi fade-in 50 ms, dữ liệu gửi đi giống từng bit với dữ liệu app nhận. Fade vẫn dùng khi bắt đầu, tua, tạm dừng. CHƯA được chứng minh ở phía DAC và phần giải mã/xử lý phía trước chưa được kiểm chứng (Hardware Verified: KHÔNG).",
                "• This is bit-perfect on the APP side only: after the 50 ms fade-in the data sent is bit-identical to what the app received. Fades are still used at start, seek and pause. It is NOT proven at the DAC and upstream decoding/processing is unverified (Hardware Verified: NO)."), 17, C.Muted, lines = 7)
            T(s("• Chế độ tự tắt khi khởi động lại app, khi tắt P2.2, khi rút DAC hoặc khi tự lùi về AudioTrack. Phiên sẽ được mở lại để áp dụng.",
                "• The mode switches off when the app restarts, when P2.2 is turned off, when the DAC is unplugged or when it falls back to AudioTrack. The session is reopened to apply it."), 17, C.Muted, lines = 5)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.End)) {
                Focusable(onCancel, requester = cancelFocus) { T(s("Hủy", "Cancel"), 20, C.Gold, Modifier.padding(26.dp, 12.dp), bold = true) }
                Focusable({ if (wait == 0) onConfirm() }) {
                    T(if (wait > 0) s("Tôi đã hiểu, BẬT ($wait)", "I understand, ENABLE ($wait)") else s("Tôi đã hiểu, BẬT 0 dB", "I understand, ENABLE 0 dB"), 20, if (wait > 0) C.Dim else C.Text, Modifier.padding(26.dp, 12.dp))
                }
            }
        }
    }
}
