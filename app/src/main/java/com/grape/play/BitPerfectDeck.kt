package com.grape.play

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.material3.Icon
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.background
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

@Composable
fun hasUsbOutput(): Boolean = usbOutputIds().isNotEmpty()

@Composable
private fun usbOutputIds(): List<Int> {
    val ctx = LocalContext.current
    fun read(am: AudioManager) = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).filter { isUsbOut(it) }.map { it.id }
    val am = remember { ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    var usb by remember { mutableStateOf(read(am)) }
    DisposableEffect(Unit) {
        val cb = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(a: Array<out AudioDeviceInfo>) { usb = read(am) }
            override fun onAudioDevicesRemoved(a: Array<out AudioDeviceInfo>) { usb = read(am) }
        }
        am.registerAudioDeviceCallback(cb, null)
        onDispose { am.unregisterAudioDeviceCallback(cb) }
    }
    return usb
}

/** Huy hiệu kiêm nút Bit-perfect, cùng hàng với thông tin file. DAC được hỗ trợ dùng đường độc quyền; DAC khác dùng mixer BIT_PERFECT của Android (nếu có). */
@Composable
fun NowBitPerfectBadge(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    if (ExclusiveUsb.deviceSupported(ctx)) ExclusiveBadge(modifier) else SystemBadge(usbOutputIds(), modifier)
}

/** Thanh âm lượng DAC, chỉ hiện khi Bit-perfect độc quyền đang bật. */
@Composable
fun NowBitPerfectVolume() {
    val bp by ExclusiveUsb.bitPerfect.collectAsState()
    if (bp && ExclusiveUsb.deviceSupported(LocalContext.current)) HardwareVolume()
}

/** Cùng kích thước ở mọi trạng thái: viền xám = tắt, nền vàng = đang chạy, viền vàng = đã bật nhưng bài này chưa đi đường bit-perfect. */
@Composable
private fun Badge(modifier: Modifier, on: Boolean, running: Boolean, onClick: () -> Unit) {
    val sh = RoundedCornerShape(5.dp)
    val edge = if (on) C.Gold else C.Muted
    Box(
        modifier.clip(sh).clickable(onClick = onClick).semantics { contentDescription = if (on) "Bit-perfect: bật" else "Bit-perfect: tắt" }
            .then(if (on && running) Modifier.background(C.Gold) else Modifier.border(1.dp, edge, sh))
            .padding(horizontal = 8.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) { T("BIT-PERFECT", 10, if (on && running) Color(0xFF141006) else edge, lines = 1) }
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
private fun ExclusiveBadge(modifier: Modifier) {
    val ctx = LocalContext.current
    val bp by ExclusiveUsb.bitPerfect.collectAsState()
    val fmt by Playback.level.exclusiveFmt.collectAsState()
    var confirm by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    Badge(modifier, bp, fmt != null) { if (bp) ExclusiveUsb.setBitPerfect(ctx, false) else confirm = true }
    if (confirm) DialogFrame(s("Bật Bit-perfect", "Turn on Bit-perfect"), null, {}, { confirm = false }, fit = true) {
        T(s("Âm lượng chỉnh bằng thanh trượt trên app.\nTháo tai nghe khỏi tai trước khi bật.\nDAC nóng hoặc rè thì rút ra ngay.",
            "Volume is set with the slider in the app.\nTake headphones off your ears first.\nIf the DAC gets hot or distorts, unplug it."), 15, C.Gold, lines = 8)
        Row(Modifier.padding(top = 8.dp, bottom = 10.dp)) {
            GhostButton(s("Đã hiểu, bật", "Understood, turn on"), color = C.Gold) {
                confirm = false
                notice = ExclusiveUsb.enableBitPerfect(ctx)
            }
        }
    }
    notice?.let { Notice(it) { notice = null } }
}

private var dismissedNotice by mutableStateOf<String?>(null)

/** Lỗi phát nhạc hiện thành cửa sổ để bố cục màn Đang phát không xê dịch; đóng rồi thì không bật lại cho tới khi có lỗi mới. */
@Composable
fun PlaybackNotice(message: String?) {
    LaunchedEffect(message) { if (message == null) dismissedNotice = null }
    if (message == null || message == dismissedNotice) return
    val unplugged = message.startsWith("Thiết bị đầu ra đã chọn bị rút")
    DialogFrame(if (unplugged) s("Đã tạm dừng", "Playback paused") else s("Thông báo", "Notice"), null, {}, { dismissedNotice = message }, fit = true) {
        Icon(Icons.Filled.Warning, null, tint = C.Gold, modifier = Modifier.size(40.dp))
        T(message, 15, C.Gold, lines = 8)
        Row(Modifier.padding(top = 8.dp, bottom = 10.dp)) { GhostButton(s("Đã hiểu", "OK")) { dismissedNotice = message } }
    }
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
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Slider(
            value = drag ?: db.toFloat(), onValueChange = { drag = it },
            onValueChangeFinished = { drag?.let { apply(Math.round(it)) }; drag = null },
            valueRange = ExclusiveLevel.HW_MIN_DB.toFloat()..ExclusiveLevel.HW_MAX_DB.toFloat(),
            colors = SliderDefaults.colors(thumbColor = C.Gold, activeTrackColor = C.Gold, inactiveTrackColor = C.Line),
            modifier = Modifier.weight(1f).semantics { contentDescription = "Âm lượng DAC" },
        )
        T("${drag?.let { Math.round(it) } ?: db} dB", 15, C.Gold)
    }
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
private fun SystemBadge(devicesKey: Any, modifier: Modifier) {
    val info by UsbBitPerfect.info.collectAsState()
    var on by remember { mutableStateOf(AudioSettings.usbBp) }
    LaunchedEffect(devicesKey) { withContext(Dispatchers.Default) { UsbBitPerfect.evaluate(apply = UsbBitPerfect.enabled) } }
    val h = info.headline
    if (h == Headline.API_UNAVAILABLE || h == Headline.NO_USB_ROUTE || h == Headline.NOT_SUPPORTED) {
        val ctx = LocalContext.current
        var notice by remember { mutableStateOf<String?>(null) }
        Badge(modifier, on = false, running = false) { notice = ExclusiveUsb.unsupportedReason(ctx) }
        notice?.let { Notice(it) { notice = null } }
        return
    }
    Badge(modifier, on, running = true) { on = !on; UsbBitPerfect.setEnabled(on) }
}
