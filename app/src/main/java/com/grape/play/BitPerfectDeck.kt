package com.grape.play

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.grape.play.MixerPlan.Headline
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun s(vi: String, en: String) = if (Lang.en.value) en else vi

private fun isUsbOut(d: AudioDeviceInfo) = d.isSink && (d.type == AudioDeviceInfo.TYPE_USB_DEVICE || d.type == AudioDeviceInfo.TYPE_USB_HEADSET)

/** Nút Bit-perfect trên màn Đang phát: chỉ hiện khi đang cắm USB DAC. DAC được hỗ trợ dùng đường độc quyền; DAC khác dùng mixer BIT_PERFECT của Android (nếu có). */
@Composable
fun NowBitPerfect() {
    val ctx = LocalContext.current
    var usb by remember { mutableStateOf(emptyList<Int>()) }
    DisposableEffect(Unit) {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        fun refresh() { usb = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).filter { isUsbOut(it) }.map { it.id } }
        val cb = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(a: Array<out AudioDeviceInfo>) = refresh()
            override fun onAudioDevicesRemoved(a: Array<out AudioDeviceInfo>) = refresh()
        }
        refresh(); am.registerAudioDeviceCallback(cb, null)
        onDispose { am.unregisterAudioDeviceCallback(cb) }
    }
    if (usb.isEmpty()) return
    if (ExclusiveUsb.deviceSupported(ctx)) ExclusiveToggle() else SystemToggle(usb)
}

@Composable
private fun Notice(message: String, onClose: () -> Unit) {
    DialogFrame(s("Chưa bật được Bit-perfect", "Bit-perfect is not available"), null, {}, onClose, fit = true) {
        T(message, 15, C.Gold, lines = 8)
        T(s("Nhạc vẫn phát bình thường qua Android.", "Music still plays normally through Android."), 14, C.Muted, lines = 3)
        Row(Modifier.padding(top = 8.dp, bottom = 10.dp)) { GhostButton(s("Đã hiểu", "OK"), onClick = onClose) }
    }
}

@Composable
private fun ExclusiveToggle() {
    val ctx = LocalContext.current
    val bp by ExclusiveUsb.bitPerfect.collectAsState()
    val fmt by Playback.level.exclusiveFmt.collectAsState()
    var confirm by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        GhostButton(
            if (!bp) s("BIT-PERFECT: TẮT", "BIT-PERFECT: OFF") else if (fmt != null) s("BIT-PERFECT: BẬT · $fmt", "BIT-PERFECT: ON · $fmt") else s("BIT-PERFECT: BẬT (chưa chạy)", "BIT-PERFECT: ON (not running)"),
            color = if (bp) C.Gold else C.Muted,
        ) { if (bp) ExclusiveUsb.setBitPerfect(ctx, false) else confirm = true }
        if (bp) HardwareVolume()
    }
    if (confirm) DialogFrame(s("Bật Bit-perfect", "Turn on Bit-perfect"), null, {}, { confirm = false }, fit = true) {
        T(s("Tính năng thử nghiệm: phát thẳng tới DAC, phím âm lượng không có tác dụng, EQ bị khoá. BỎ TAI NGHE RA KHỎI TAI. Nếu DAC nóng hoặc âm thanh rè, rút DAC ngay. Mới thử với DAC CX31993; DAC khác chưa được thử.",
            "Experimental: plays straight to the DAC; volume keys have no effect and EQ is locked. TAKE HEADPHONES OFF YOUR EARS. If the DAC gets hot or the sound distorts, unplug it at once. Only the CX31993 DAC has been tried; others are untested."), 15, C.Gold, lines = 10)
        Row(Modifier.padding(top = 8.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            GhostButton(s("Bật", "Turn on"), color = C.Gold) {
                confirm = false
                notice = ExclusiveUsb.enableBitPerfect(ctx)
            }
            GhostButton(s("Huỷ", "Cancel")) { confirm = false }
        }
    }
    notice?.let { Notice(it) { notice = null } }
}

/** Âm lượng trong DAC khi Bit-perfect. Vượt [ExclusiveLevel.HW_SAFE_DB] phải đồng ý một lần cho mỗi lần bật. */
@Composable
fun HardwareVolume() {
    val ctx = LocalContext.current
    val db by ExclusiveUsb.hwDb.collectAsState()
    var drag by remember { mutableStateOf<Float?>(null) }
    var ask by remember { mutableStateOf<Int?>(null) }
    fun apply(want: Int) {
        if (ExclusiveUsb.needsLoudConsent(want)) ask = want else ExclusiveUsb.setHardwareDb(ctx, want)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        GhostButton("−") { apply(db - 2) }
        T("${drag?.let { Math.round(it) } ?: db} dB", 15, C.Gold)
        GhostButton("+") { apply(db + 2) }
    }
    Slider(
        value = drag ?: db.toFloat(), onValueChange = { drag = it },
        onValueChangeFinished = { drag?.let { apply(Math.round(it)) }; drag = null },
        valueRange = ExclusiveLevel.HW_MIN_DB.toFloat()..ExclusiveLevel.HW_MAX_DB.toFloat(),
        colors = SliderDefaults.colors(thumbColor = C.Gold, activeTrackColor = C.Gold, inactiveTrackColor = C.Line),
    )
    ask?.let { want ->
        DialogFrame(s("Âm lượng rất lớn", "Very loud level"), null, {}, { ask = null }, fit = true) {
            T(s("Mức trên ${ExclusiveLevel.HW_SAFE_DB} dB có thể làm hại thính lực, hỏng tai nghe hoặc DAC. THÁO TAI NGHE RA KHỎI TAI trước khi đồng ý.",
                "Levels above ${ExclusiveLevel.HW_SAFE_DB} dB can damage your hearing, earphones or DAC. TAKE HEADPHONES OFF YOUR EARS before agreeing."), 15, C.Gold, lines = 6)
            Row(Modifier.padding(top = 8.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GhostButton(s("Giữ mức nhỏ", "Keep it low")) { ask = null }
                GhostButton(s("Đồng ý tăng", "Allow"), color = C.Gold) { ExclusiveUsb.allowLoud(); ExclusiveUsb.setHardwareDb(ctx, want); ask = null }
            }
        }
    }
}

@Composable
private fun SystemToggle(devicesKey: Any) {
    val info by UsbBitPerfect.info.collectAsState()
    var on by remember { mutableStateOf(AudioSettings.usbBp) }
    LaunchedEffect(devicesKey) { withContext(Dispatchers.Default) { UsbBitPerfect.evaluate(apply = UsbBitPerfect.enabled) } }
    val h = info.headline
    if (h == Headline.API_UNAVAILABLE || h == Headline.NO_USB_ROUTE || h == Headline.NOT_SUPPORTED) {
        val ctx = LocalContext.current
        var notice by remember { mutableStateOf<String?>(null) }
        GhostButton(s("BIT-PERFECT: TẮT", "BIT-PERFECT: OFF"), color = C.Muted) { notice = ExclusiveUsb.unsupportedReason(ctx) }
        notice?.let { Notice(it) { notice = null } }
        return
    }
    GhostButton(if (on) s("BIT-PERFECT (ANDROID): BẬT", "BIT-PERFECT (ANDROID): ON") else s("BIT-PERFECT (ANDROID): TẮT", "BIT-PERFECT (ANDROID): OFF"), color = if (on) C.Gold else C.Muted) {
        on = !on; UsbBitPerfect.setEnabled(on)
    }
}
