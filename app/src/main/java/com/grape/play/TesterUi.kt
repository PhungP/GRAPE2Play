package com.grape.play

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private fun s(vi: String, en: String) = if (Lang.en.value) en else vi

/** Trạng thái mở khoá chế độ thử nghiệm (ghi nhớ trên máy). Khi khoá: các nút test bị ẩn và P2.2 bị tắt. */
object TesterMode {
    private var sp: android.content.SharedPreferences? = null
    private val state = mutableStateOf(false)
    val unlocked: Boolean get() = state.value

    fun init(ctx: Context) {
        if (sp != null) return
        sp = ctx.applicationContext.getSharedPreferences("tester", Context.MODE_PRIVATE)
        state.value = sp?.getBoolean("unlocked", false) == true
        if (!unlocked && AudioSettings.usbExcl) AudioSettings.usbExcl = false   // máy đã bật P2.2 từ bản trước: tắt khi cập nhật
    }

    fun unlock(code: String): Boolean {
        if (!TesterGate.matches(code)) return false
        state.value = true; sp?.edit()?.putBoolean("unlocked", true)?.apply()
        return true
    }

    fun lock() {
        state.value = false; sp?.edit()?.putBoolean("unlocked", false)?.apply()
        ExclusiveUsb.bitPerfect.value = false; DspParams.locked.value = false
        if (AudioSettings.usbExcl) {
            AudioSettings.usbExcl = false
            ExclusiveUsb.closeAll()
            runCatching { Playback.applySettings() }
        }
    }
}

/** Cuối trang Đầu ra âm thanh: menu "Chế độ nhà phát triển"; nhập đúng mật khẩu mới thấy các nút test. */
@Composable
fun TesterSection() {
    val ctx = LocalContext.current
    var ask by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf(UsbClaimProbe.busy) }
    var msg by remember { mutableStateOf("") }
    SectionLabel(s("NHÀ PHÁT TRIỂN", "DEVELOPER"))
    // Lần chạy USB trước bị ngắt: nút phục hồi là thao tác an toàn nên vẫn hiện cho mọi người.
    if (!TesterMode.unlocked && UsbClaimProbe.s3Interrupted(ctx)) Row { GhostButton(s("PHỤC HỒI USB DAC", "RECOVER USB DAC")) { msg = UsbClaimProbe.recover(ctx) { msg = it } } }
    if (msg.isNotEmpty()) T(msg, 14, C.Gold, lines = 2)
    Row { GhostButton(s("Chế độ nhà phát triển", "Developer mode") + if (!TesterMode.unlocked) " 🔒" else if (open) " ▲" else " ▼") { if (TesterMode.unlocked) open = !open else ask = true } }
    if (TesterMode.unlocked && open) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { GhostButton(s("Khoá chế độ nhà phát triển", "Lock developer mode")) { TesterMode.lock(); open = false } }
        UsbDiagnosticSection()
    }
    if (ask) TesterCodeDialog { ask = false; if (TesterMode.unlocked) open = true }
}

/** Bàn phím số trên màn hình: dùng được cả bằng cảm ứng lẫn điều khiển TV. */
@Composable
private fun TesterCodeDialog(onClose: () -> Unit) {
    var code by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    fun press(d: String) {
        if (code.length >= TesterGate.LENGTH) return
        wrong = false; code += d
        if (code.length == TesterGate.LENGTH) { if (TesterMode.unlock(code)) onClose() else { wrong = true; code = "" } }
    }
    // TV: con trỏ điều khiển đứng sẵn ở phím 1 thay vì nút Đóng.
    val first = remember { FocusRequester() }
    if (Device.tv) LaunchedEffect(Unit) { delay(100); runCatching { first.requestFocus() } }
    DialogFrame(s("Mật khẩu nhà phát triển", "Developer password"), null, {}, onClose, fit = true) {
        Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                repeat(TesterGate.LENGTH) { i ->
                    Box(Modifier.size(14.dp).clip(CircleShape).background(if (i < code.length) C.Gold else Color.Transparent).border(1.5.dp, C.Gold, CircleShape))
                }
            }
            T(if (wrong) s("Sai mật khẩu, hãy nhập lại.", "Wrong password, try again.") else s("Nhập ${TesterGate.LENGTH} chữ số", "Enter ${TesterGate.LENGTH} digits"), 14, if (wrong) C.Gold else C.Muted)
            for (row in listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("C", "0", "⌫"))) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    row.forEach { k ->
                        PadKey(k, if (k == "1") first else null) {
                            when (k) { "C" -> { code = ""; wrong = false }; "⌫" -> code = code.dropLast(1); else -> press(k) }
                        }
                    }
                }
            }
        }
    }
}

/** Một phím của bàn phím số: các phím cùng cỡ, chữ nằm giữa. */
@Composable
private fun PadKey(label: String, requester: FocusRequester?, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Box(Modifier.size(84.dp, 60.dp).clip(shape).background(Color(0x14FFFFFF)).border(1.dp, C.Line, shape)) {
        Focusable(onClick, Modifier.fillMaxSize(), shape, requester = requester) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { T(label, 22, if (label == "C" || label == "⌫") C.Muted else C.Text) }
        }
    }
}
