package com.grape.play

import android.content.Context
import android.view.Gravity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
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
import androidx.compose.foundation.layout.height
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
    if (confirm) EnableDialog({ confirm = false; notice = ExclusiveUsb.enableBitPerfect(ctx) }, { confirm = false })
    (notice ?: failed)?.let { Notice(it) { notice = null; ExclusiveUsb.enableError.value = null } }
}

/**
 * Nút Bit-perfect trên thanh dock (giao diện mặc định). DAC đi đường độc quyền: đang tắt thì hỏi xác nhận để bật,
 * đang bật thì mở cửa sổ chỉnh âm lượng. Không có DAC hoặc DAC không hỗ trợ: báo lý do. DAC dùng mixer của Android: cửa sổ bật/tắt.
 */
@Composable
fun BitPerfectDockButton(anchor: Rect?, usb: Boolean, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val exclusive = usb && ExclusiveUsb.deviceSupported(ctx)
    val bp by ExclusiveUsb.bitPerfect.collectAsState()
    val fmt by Playback.level.exclusiveFmt.collectAsState()
    val info by UsbBitPerfect.info.collectAsState()
    val failed by ExclusiveUsb.enableError.collectAsState()
    var systemOn by remember { mutableStateOf(AudioSettings.usbBp) }
    var confirm by remember { mutableStateOf(false) }
    var panel by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    val devices = usbOutputIds()
    if (usb && !exclusive) LaunchedEffect(devices) { withContext(Dispatchers.Default) { UsbBitPerfect.evaluate(apply = UsbBitPerfect.enabled) } }
    val h = info.headline
    val systemUsable = usb && !exclusive && h != Headline.API_UNAVAILABLE && h != Headline.NO_USB_ROUTE && h != Headline.NOT_SUPPORTED
    val on = if (exclusive) bp else systemUsable && systemOn
    val normal by ExclusiveUsb.normalPath.collectAsState()
    val bypass = on && exclusive && normal != null   // bật nhưng bài này đi đường thường
    val running = if (exclusive) fmt != null else on
    val label = when { !on -> "Bit-perfect"; bypass -> s("Không chạy", "Inactive"); else -> s("Đang bật", "On") }
    val sh = RoundedCornerShape(12.dp)
    val tint = if (on && !bypass) C.Gold else C.Muted
    Column(
        modifier.clip(sh).then(if (on && !bypass) Modifier.border(1.dp, C.Gold, sh) else Modifier).then(if (on && running) Modifier.background(C.Gold.copy(alpha = 0.18f)) else Modifier)
            .clickable {
                when {
                    exclusive && !bp -> confirm = true
                    exclusive -> ExclusiveUsb.setBitPerfect(ctx, false)   // âm lượng đã có thanh trượt ngay trên thanh dưới
                    systemUsable -> panel = true
                    else -> notice = if (!usb) s("Chưa cắm USB DAC.", "No USB DAC is connected.") else ExclusiveUsb.unsupportedReason(ctx)
                }
            }
            .semantics { contentDescription = if (on) "Bit-perfect: bật" else "Bit-perfect: tắt" }
            .padding(horizontal = 1.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Filled.GraphicEq, null, tint = tint, modifier = Modifier.size(22.dp))
        T(label, 12, tint)
    }
    if (confirm) EnableDialog({ confirm = false; notice = ExclusiveUsb.enableBitPerfect(ctx) }, { confirm = false })
    if (panel && systemUsable) AboveDock(anchor, { panel = false }) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Bit-perfect", Modifier.weight(1f), color = C.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Switch(
                checked = on,
                onCheckedChange = { v -> systemOn = v; UsbBitPerfect.setEnabled(v) },
                colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF141006), checkedTrackColor = C.Gold),
            )
        }
        Text(s("DAC này dùng đường bit-perfect của Android.", "This DAC uses Android's bit-perfect path."), Modifier.fillMaxWidth(), color = C.Muted, fontSize = 14.sp, textAlign = TextAlign.Center)
        Text(s("Chạm ra ngoài để đóng", "Tap outside to close"), Modifier.fillMaxWidth(), color = C.Muted, fontSize = 12.sp, textAlign = TextAlign.Center)
    }
    (notice ?: failed)?.let { Notice(it) { notice = null; ExclusiveUsb.enableError.value = null } }
}

/**
 * Chỗ dành cho thanh âm lượng DAC ngay trên thanh dock. Cao cố định kể cả khi trống để bật/tắt Bit-perfect các nút không nhảy.
 * Thanh chỉ hiện khi đường độc quyền đang dùng được cho bài này.
 */
@Composable
fun BitPerfectSlot(usb: Boolean) {
    val bp by ExclusiveUsb.bitPerfect.collectAsState()
    val normal by ExclusiveUsb.normalPath.collectAsState()
    val ctx = LocalContext.current
    Box(Modifier.fillMaxWidth().height(36.dp).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
        if (usb && bp && normal == null && ExclusiveUsb.deviceSupported(ctx)) HardwareVolume()
    }
}

/** Cửa sổ nằm ngay trên thanh dock, canh giữa theo dock, có mũi nhọn chỉ xuống nút ở giữa. */
@Composable
private fun AboveDock(anchor: Rect?, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val host = LocalView.current
    val root = host.rootView
    val navBar = ViewCompat.getRootWindowInsets(host)?.getInsets(WindowInsetsCompat.Type.navigationBars())?.bottom ?: 0
    val gap = with(LocalDensity.current) { 4.dp.roundToPx() }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        DimBehind()
        val view = LocalView.current
        SideEffect {
            val w = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
            if (anchor == null) return@SideEffect
            w.setGravity(Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
            w.attributes = w.attributes.also {
                it.x = (anchor.center.x - root.width / 2f).toInt()
                it.y = (root.height - navBar - anchor.top).toInt().coerceAtLeast(0) + gap
            }
        }
        val card = RoundedCornerShape(20.dp)
        val fill = Color(0xFF15130E)
        Column(Modifier.padding(horizontal = 20.dp).widthIn(max = 420.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(
                Modifier.fillMaxWidth().clip(card).background(fill).border(1.dp, C.Line, card).padding(horizontal = 24.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp), content = content,
            )
            Canvas(Modifier.size(18.dp, 9.dp)) {
                drawPath(Path().apply { moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width / 2, size.height); close() }, fill)
            }
        }
    }
}

@Composable
private fun EnableDialog(onEnable: () -> Unit, onDismiss: () -> Unit) = PromptDialog(
    s("Bật Bit-perfect", "Turn on Bit-perfect"),
    s("Âm lượng chỉnh bằng thanh trượt trên app.\nTháo tai nghe khỏi tai trước khi bật.\nDAC nóng hoặc rè thì rút ra ngay.",
        "Volume is set with the slider in the app.\nTake headphones off your ears first.\nIf the DAC gets hot or distorts, unplug it."),
    s("Đã hiểu, bật", "Understood, turn on"),
    onAction = onEnable, onDismiss = onDismiss,
)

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
    val normal by ExclusiveUsb.normalPath.collectAsState()
    if (normal != null) {
        Text(s("Bài này đang phát đường thường. Chỉnh âm lượng bằng phím của máy.", "This track plays through the normal path. Use the device volume keys."),
            Modifier.fillMaxWidth(), color = C.Muted, fontSize = 14.sp, textAlign = TextAlign.Center)
        return
    }
    fun apply(want: Int) {
        if (ExclusiveUsb.needsLoudConsent(want)) ask = want else ExclusiveUsb.setHardwareDb(ctx, want)
    }
    val shown = "${drag?.let { Math.round(it) } ?: db} dB"
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.VolumeUp, null, tint = C.Muted, modifier = Modifier.size(20.dp))
        Slider(
            value = drag ?: db.toFloat(), onValueChange = { drag = it },
            onValueChangeFinished = { drag?.let { apply(Math.round(it)) }; drag = null },
            valueRange = ExclusiveLevel.HW_MIN_DB.toFloat()..ExclusiveLevel.HW_MAX_DB.toFloat(),
            colors = SliderDefaults.colors(thumbColor = C.Gold, activeTrackColor = C.Gold, inactiveTrackColor = C.Line),
            modifier = Modifier.weight(1f).semantics { contentDescription = "Âm lượng DAC" },
        )
        Text(shown, color = C.Gold, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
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
