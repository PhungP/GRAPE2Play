package com.grape.play

import android.content.Context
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

/** Cuối trang Đầu ra âm thanh: một nút nhỏ "Dành cho người thử nghiệm"; nhập đúng mã mới hiện các nút test. */
@Composable
fun TesterSection() {
    val ctx = LocalContext.current
    var ask by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    SectionLabel(s("DÀNH CHO NGƯỜI THỬ NGHIỆM", "FOR TESTERS"))
    if (!TesterMode.unlocked) {
        // Lần chạy USB trước bị ngắt: nút phục hồi là thao tác an toàn nên vẫn hiện cho mọi người.
        if (UsbClaimProbe.s3Interrupted(ctx)) Row { GhostButton(s("PHỤC HỒI USB DAC", "RECOVER USB DAC")) { msg = UsbClaimProbe.recover(ctx) { msg = it } } }
        if (msg.isNotEmpty()) T(msg, 14, C.Gold, lines = 2)
        Row { GhostButton(s("Nhập mã thử nghiệm", "Enter tester code")) { ask = true } }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { GhostButton(s("Thoát chế độ thử nghiệm", "Leave tester mode")) { TesterMode.lock() } }
        PowerLogSection()
        UsbDiagnosticSection()
    }
    if (ask) TesterCodeDialog { ask = false }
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
    DialogFrame(s("Mã thử nghiệm", "Tester code"), null, {}, onClose) {
        T("●".repeat(code.length) + "○".repeat(TesterGate.LENGTH - code.length), 24, C.Gold)
        T(if (wrong) s("Sai mã.", "Wrong code.") else " ", 14, C.Gold)   // luôn chừa dòng này để bàn phím không nhảy
        for (row in listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"))) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { row.forEach { d -> GhostButton(d) { press(d) } } }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            GhostButton("⌫") { code = code.dropLast(1) }
            GhostButton("0") { press("0") }
        }
    }
}
