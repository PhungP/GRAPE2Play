package com.grape.play

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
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
        modifier.widthIn(min = 82.dp).heightIn(min = 18.dp).clip(sh).clickable(onClick = onClick).semantics { contentDescription = if (on) "Bit-perfect: bật" else "Bit-perfect: tắt" }
            .then(if (on && running) Modifier.background(C.Gold) else Modifier.border(1.dp, edge, sh))
            .padding(horizontal = 7.dp),
        contentAlignment = Alignment.Center,
    ) { Text("BIT-PERFECT", color = if (on && running) Color(0xFF141006) else edge, fontSize = 9.5.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
}

@Composable
private fun Notice(message: String, onClose: () -> Unit) = PromptDialog(
    s("Chưa bật được Bit-perfect", "Bit-perfect is not available"),
    message + "\n" + s("Nhạc vẫn phát bình thường qua Android.", "Music still plays normally through Android."),
    s("Đã hiểu", "OK"), onClose, onClose, warning = true,
)

@Composable
private fun ExclusiveBadge(modifier: Modifier) {
    val ctx = LocalContext.current
    val bp by ExclusiveUsb.bitPerfect.collectAsState()
    val fmt by Playback.level.exclusiveFmt.collectAsState()
    var confirm by remember { mutableStateOf(false) }
    val failed by ExclusiveUsb.enableError.collectAsState()
    var notice by remember { mutableStateOf<String?>(null) }
    Badge(modifier, bp, fmt != null) { if (bp) ExclusiveUsb.setBitPerfect(ctx, false) else confirm = true }
    if (confirm) PromptDialog(
        s("Bật Bit-perfect", "Turn on Bit-perfect"),
        s("Âm lượng chỉnh bằng thanh trượt trên app.\nTháo tai nghe khỏi tai trước khi bật.\nDAC nóng hoặc rè thì rút ra ngay.",
            "Volume is set with the slider in the app.\nTake headphones off your ears first.\nIf the DAC gets hot or distorts, unplug it."),
        s("Đã hiểu, bật", "Understood, turn on"),
        onAction = { confirm = false; notice = ExclusiveUsb.enableBitPerfect(ctx) },
        onDismiss = { confirm = false },
    )
    (notice ?: failed)?.let { Notice(it) { notice = null; ExclusiveUsb.enableError.value = null } }
}

private var dismissedNotice by mutableStateOf<String?>(null)

/** Lỗi phát nhạc hiện thành cửa sổ để bố cục màn Đang phát không xê dịch; đóng rồi thì không bật lại cho tới khi có lỗi mới. */
@Composable
fun PlaybackNotice(message: String?) {
    LaunchedEffect(message) { if (message == null) dismissedNotice = null }
    if (message == null || message == dismissedNotice) return
    if ("đang thử lại" in message || "đang sao chép" in message) return   // app tự xử lý, không chặn màn hình
    val unplugged = message.startsWith("Thiết bị đầu ra đã chọn bị rút")
    PromptDialog(
        if (unplugged) s("Đã tạm dừng", "Playback paused") else s("Thông báo", "Notice"),
        if (unplugged) s("Thiết bị đầu ra đã bị rút.\nCắm lại hoặc chọn đầu ra khác rồi bấm phát.", "The output device was unplugged.\nReconnect it or choose another output, then press play.") else message,
        s("Đã hiểu", "OK"), { dismissedNotice = message }, { dismissedNotice = message }, warning = true,
    )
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
        T("♪", 16, C.Muted)
        Slider(
            value = drag ?: db.toFloat(), onValueChange = { drag = it },
            onValueChangeFinished = { drag?.let { apply(Math.round(it)) }; drag = null },
            valueRange = ExclusiveLevel.HW_MIN_DB.toFloat()..ExclusiveLevel.HW_MAX_DB.toFloat(),
            colors = SliderDefaults.colors(thumbColor = C.Gold, activeTrackColor = C.Gold, inactiveTrackColor = C.Line),
            modifier = Modifier.weight(1f).semantics { contentDescription = "Âm lượng DAC" },
        )
        Text("${drag?.let { Math.round(it) } ?: db} dB", color = C.Gold, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
    ask?.let { want ->
        PromptDialog(
            s("Âm lượng rất lớn", "Very loud level"),
            s("Mức trên ${ExclusiveLevel.HW_SAFE_DB} dB có thể làm hại thính lực, hỏng tai nghe hoặc DAC.\nTHÁO TAI NGHE RA KHỎI TAI trước khi đồng ý.",
                "Levels above ${ExclusiveLevel.HW_SAFE_DB} dB can damage your hearing, earphones or DAC.\nTAKE HEADPHONES OFF YOUR EARS before agreeing."),
            s("Đồng ý tăng", "Allow"),
            onAction = { ExclusiveUsb.allowLoud(); ExclusiveUsb.setHardwareDb(ctx, want); ask = null },
            onDismiss = { ask = null }, warning = true, secondary = s("Giữ mức nhỏ", "Keep it low"),
        )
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
