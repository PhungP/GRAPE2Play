package com.grape.play

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Usb
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.grape.play.MixerPlan.Headline

private fun s(vi: String, en: String) = if (Lang.en.value) en else vi

/** Hộp trạng thái/ tuỳ chọn "Android USB Bit-perfect". Chỉ hiện khi Android 14+ VÀ thiết bị USB đích công bố BIT_PERFECT. Không dùng chữ "Verified" cho kết quả của Android. */
@Composable
fun UsbBitPerfectSection(devicesKey: Any) {
    val info by UsbBitPerfect.info.collectAsState()
    var on by remember { mutableStateOf(AudioSettings.usbBp) }
    LaunchedEffect(devicesKey, AudioSettings.hires) { withContext(Dispatchers.Default) { UsbBitPerfect.evaluate(apply = UsbBitPerfect.enabled) } }
    val h = info.headline
    if (h == Headline.API_UNAVAILABLE || h == Headline.NO_USB_ROUTE || h == Headline.NOT_SUPPORTED) return
    SectionLabel("ANDROID USB BIT-PERFECT")
    OptionCard(Icons.Outlined.Usb, s("Android USB Bit-perfect", "Android USB Bit-perfect"),
        s("Yêu cầu Android dùng mixer BIT_PERFECT cho ${info.device}. Đây KHÔNG phải USB Exclusive: âm thanh vẫn đi qua AudioTrack của Android.", "Asks Android to use the BIT_PERFECT mixer for ${info.device}. This is NOT USB Exclusive: audio still goes through Android's AudioTrack."),
        on, tag = if (on) s("ĐANG BẬT", "ON") else "") { on = !on; UsbBitPerfect.setEnabled(on) }
    NoteBox {
        T(s("Trạng thái (do Android báo, chưa kiểm chứng ở DAC)", "Status (reported by Android, not verified at the DAC)"), 14, C.Muted, bold = true)
        T(headlineText(h), 16, if (h == Headline.ACCEPTED_NOT_VERIFIED) C.Gold else C.Text, lines = 4)
        T("USB Connected: ${s("có", "yes")} · ${s("Android định tuyến", "Routed by Android")}: " + if (info.routedByAndroid) s("có", "yes") else s("chưa xác nhận", "not confirmed"), 14, C.Muted, lines = 2)
        T("Bit-perfect Supported: ${info.supported}", 14, C.Muted, lines = 3)
        if (info.wanted.isNotEmpty()) T(s("Định dạng AudioTrack hiện tại: ", "Current AudioTrack format: ") + info.wanted + " · " + info.sourceNote, 14, C.Muted, lines = 3)
        if (info.detail.isNotEmpty()) T(info.detail, 14, C.Muted, lines = 2)
        T("Bit-perfect Verified: " + s("CHƯA KIỂM CHỨNG (Not Verified) — app không đo được dữ liệu tại DAC.", "NOT VERIFIED — the app cannot measure the data at the DAC."), 14, C.Muted, lines = 3)
        if (on) T(s("EQ/preamp/cân bằng đang bị bỏ qua để không sửa mẫu. Bật lại EQ tức là tắt chế độ này; khi đó không còn bảo đảm bit-perfect.", "EQ/preamp/balance are bypassed so samples are not modified. Using EQ means turning this mode off; bit-perfect is then no longer guaranteed."), 14, C.Gold, lines = 4)
    }
}

private fun headlineText(h: Headline): String = when (h) {
    Headline.OFF -> s("Hỗ trợ, đang tắt. Bật để gửi yêu cầu cho Android.", "Supported, currently off. Turn on to send the request to Android.")
    Headline.WAITING_FORMAT -> s("Đã bật. Sẽ gửi yêu cầu khi bắt đầu phát (cần biết định dạng bài).", "On. The request is sent when playback starts (the track format is needed).")
    Headline.FORMAT_INCOMPATIBLE -> s("Định dạng đang phát không khớp mixer BIT_PERFECT nào của thiết bị: không gửi yêu cầu, Android vẫn dùng mixer thường.", "The current format matches none of the device's BIT_PERFECT mixers: no request sent, Android keeps the normal mixer.")
    Headline.REQUEST_REJECTED -> s("Android từ chối/không nhận yêu cầu. Âm thanh vẫn phát qua Android Output; không tự đổi chế độ.", "Android rejected the request. Audio still plays via Android Output; no automatic mode change.")
    Headline.REQUESTED_UNCONFIRMED -> s("Đã gửi yêu cầu, chưa đọc lại được xác nhận từ Android.", "Request sent; Android did not confirm it on read-back.")
    Headline.ACCEPTED_NOT_VERIFIED -> s("Android báo đã áp dụng mixer BIT_PERFECT (Accepted). Chưa phải bằng chứng dữ liệu tới DAC nguyên vẹn.", "Android reports the BIT_PERFECT mixer is applied (Accepted). Not proof that the data reaches the DAC unchanged.")
    else -> ""
}

/** Chẩn đoán USB Audio: hiện luôn (kể cả máy không hỗ trợ BIT_PERFECT) để cộng đồng gửi báo cáo. Hardware Verified luôn là NOT VERIFIED. */
@Composable
fun UsbDiagnosticSection() {
    val ctx = LocalContext.current
    var msg by remember { mutableStateOf("") }
    var advanced by remember { mutableStateOf(UsbClaimProbe.busy) }   // đang chạy S1/S3/S4 thì mở sẵn để còn thấy nút DỪNG
    SectionLabel(s("CHẨN ĐOÁN USB AUDIO", "USB AUDIO DIAGNOSTIC"))
    NoteBox {
        // P2.2: phát nhạc thật 16-bit 44,1/48 kHz thẳng tới DAC (thử nghiệm ẩn). Mặc định TẮT.
        var excl by remember { mutableStateOf(AudioSettings.usbExcl) }
        var exclDb by remember { mutableStateOf(AudioSettings.usbExclDb) }
        val bp by ExclusiveUsb.bitPerfect.collectAsState()
        T(s("P2.2 (THỬ NGHIỆM, chỉ DAC 06cb:1594): phát NHẠC THẬT 16/24-bit 44,1/48/96 kHz và 24-bit 192 kHz thẳng tới DAC, bỏ qua AudioTrack. Âm lượng hệ thống KHÔNG có tác dụng lên đường này: phím âm lượng (cả khi tắt màn hình/chạy nền) chỉnh mức riêng, mỗi bước 2 dB, từ -50 đến -15 dB, mặc định -40 dB; trong lúc chạy, âm lượng nhạc hệ thống được giữ nguyên mức cũ. BỎ TAI NGHE RA KHỎI TAI khi bật/đổi bài đầu tiên. Không dùng EQ (bật EQ sẽ tự về AudioTrack). Không phải bit-perfect (có gain), trừ khi bật BIT-PERFECT bên dưới. Định dạng khác, DAC khác hoặc khi luồng USB khựng/lỗi lặp lại: tự dùng AudioTrack. CẢNH BÁO: đã có báo cáo DAC rất nóng và hỏng thiết bị khi thử tính năng này. Nếu DAC hoặc máy nóng, RÚT DAC NGAY và tắt P2.2; chỉ dùng mức nhỏ, không dùng tai nghe trở kháng thấp. Khi gặp lỗi: bấm GỬI LOG rồi gửi file log kèm giờ và mô tả. Đầu ra ưu tiên phải là USB DAC và cần cấp quyền USB.", "P2.2 (EXPERIMENTAL, only the 06cb:1594 DAC): plays REAL MUSIC 16/24-bit 44.1/48/96 kHz and 24-bit 192 kHz straight to the DAC, bypassing AudioTrack. System volume has NO effect on this path: the volume keys (also with the screen off or in the background) change a separate level in 2 dB steps from -50 to -15 dB, default -40 dB; while it runs, the system music volume is kept at its old level. TAKE HEADPHONES OFF YOUR EARS when enabling/changing the first track. No EQ (turning EQ on falls back to AudioTrack). Not bit-perfect (has gain) unless BIT-PERFECT below is on. Other formats, other DACs or repeated USB stalls/errors: AudioTrack is used automatically. WARNING: a very hot DAC and damaged equipment have been reported with this feature. If the DAC or phone gets hot, UNPLUG THE DAC AT ONCE and turn P2.2 off; use low levels only and avoid low-impedance earphones. On problems: tap SEND LOG and send the log file with the time and a description. The preferred output must be the USB DAC and USB permission is required."), 14, C.Gold, lines = 30)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            GhostButton(if (excl) "P2.2: ĐANG BẬT (bấm để tắt)" else "P2.2: ĐANG TẮT (bấm để bật)") {
                excl = !excl; AudioSettings.usbExcl = excl; ExclusiveUsb.note(ctx, "Cờ P2.2 " + (if (excl) "BẬT" else "TẮT") + "; lý do hiện tại: " + (ExclusiveUsb.whyNot(ctx) ?: "đủ điều kiện"))
                if (excl) { ExclusiveUsb.clearDegraded(); ExclusiveUsb.resetLevel(); exclDb = AudioSettings.usbExclDb; ExclusiveUsb.askPermissionIfNeeded(ctx) }
                if (!excl) { ExclusiveUsb.closeAll(); if (ExclusiveUsb.bitPerfect.value) ExclusiveUsb.setBitPerfect(ctx, false) }
                runCatching { Playback.applySettings() }
                msg = if (excl) "P2.2 BẬT: đang áp dụng; phát một bài 16-bit 44,1/48 kHz (đầu ra ưu tiên phải là USB DAC, cần quyền USB)." else "P2.2 TẮT: quay về AudioTrack."
            }
        }
        // Hàng riêng: màn hình hẹp từng cắt mất nút MỨC +.
        if (!bp) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            GhostButton("MỨC −") {
                exclDb = ExclusiveUsb.stepLevel(ctx, -2); msg = "Mức nghe: ${exclDb} dB (-50..-15)."
            }
            GhostButton("MỨC +") {
                exclDb = ExclusiveUsb.stepLevel(ctx, +2); msg = "Mức nghe: ${exclDb} dB" + (if (exclDb == ExclusiveLevel.MAX_DB) " (tối đa)." else ".") + " Cẩn thận với tai nghe."
            }
            T("${exclDb} dB", 14, C.Gold)
        }
        if (excl) ExclusiveBitPerfectControls()
        // S3c: phục hồi DAC sau khi S3 bị ngắt đột ngột (kill app). Không gửi âm thanh.
        if (UsbClaimProbe.s3Interrupted(ctx)) T(s("Phát hiện lần chạy USB trước bị ngắt đột ngột. App sẽ tự phục hồi DAC khi thấy DAC (có thể hiện hộp thoại quyền USB, hãy cho phép). Nếu nhạc thường vẫn không có tiếng, bấm PHỤC HỒI DAC (S3c).", "The previous USB run was cut off. The app will recover the DAC automatically when it sees it (a USB permission dialog may appear, allow it). If normal playback is still silent, press RECOVER DAC (S3c)."), 14, C.Gold, lines = 3)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            GhostButton("PHỤC HỒI DAC (S3c)") { msg = UsbClaimProbe.recover(ctx) { msg = it } }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            GhostButton(s("GỬI LOG", "SEND LOG")) { msg = UsbClaimProbe.shareLastS3(ctx) }
        }
        // Các bước đã thử xong: thu gọn cho đỡ rối, chỉ cần lại khi gặp DAC/máy mới.
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            GhostButton(if (advanced) s("NÂNG CAO ▲ (bấm để ẩn)", "ADVANCED ▲ (tap to hide)") else s("NÂNG CAO ▼", "ADVANCED ▼")) { advanced = !advanced }
        }
        if (advanced) {
            T(s("Xuất báo cáo (Android, thiết bị USB, định dạng nguồn / yêu cầu / Android báo, DSP, lỗi). Không có số seri hay địa chỉ thiết bị. Mục \"Hardware Verified\" luôn là NOT VERIFIED vì app không đo được dữ liệu tại DAC.", "Export a report (Android, USB device, source / requested / Android-reported formats, DSP, errors). No serial numbers or device addresses. \"Hardware Verified\" is always NOT VERIFIED because the app cannot measure the data at the DAC."), 14, C.Muted, lines = 5)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GhostButton("TXT") { msg = UsbDiagnosticCollect.share(ctx, false).orEmpty() }
                GhostButton("JSON") { msg = UsbDiagnosticCollect.share(ctx, true).orEmpty() }
            }
            // Mỗi nút spike một hàng riêng: màn hình hẹp từng cắt mất nút cuối hàng.
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GhostButton("DESC (S0 + S0.5)") { msg = UsbDescriptorDump.run(ctx) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GhostButton("PHÍM (S0d)") { msg = KeyLogShare.share(ctx) }
            }
            // S1: có thể tạm mất tiếng USB. Bấm 2 lần để xác nhận.
            var armed by remember { mutableStateOf(false) }
            T(s("S1 (thử nghiệm): claim rồi nhả interface của DAC, KHÔNG phát âm thanh. Có thể tạm mất tiếng USB (rút/cắm lại DAC nếu cần). Hãy dừng nhạc trước.", "S1 (experimental): claims then releases the DAC interface, plays NO audio. May briefly drop USB audio (replug the DAC if needed). Stop playback first."), 14, C.Muted, lines = 4)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GhostButton(if (armed) "XÁC NHẬN S1 (bấm lần nữa)" else "CLAIM (S1)") {
                    if (!armed) { armed = true; msg = "" } else { armed = false; msg = UsbClaimProbe.start(ctx) { msg = it } }
                }
            }
            // S2: có phát ra âm thanh thật. Bấm 2 lần.
            var armed2 by remember { mutableStateOf(false) }
            T(s("S2 (thử nghiệm): phát âm 440 Hz trong 3 giây thẳng tới DAC (mức thấp, -20 dBFS). TUYỆT ĐỐI bỏ tai nghe ra khỏi tai, dùng loa/ampli nhỏ hoặc để tai nghe cách xa. Âm lượng hệ thống KHÔNG có tác dụng ở bước này. Dừng nhạc trước.", "S2 (experimental): plays a 440 Hz tone for 3 s straight to the DAC (low level, -20 dBFS). KEEP headphones OFF your ears; use a small speaker/amp or hold them away. System volume has NO effect here. Stop playback first."), 14, C.Gold, lines = 6)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GhostButton(if (armed2) "XÁC NHẬN S2 (bấm lần nữa)" else "ÂM THỬ (S2)") {
                    if (!armed2) { armed2 = true; msg = "" } else { armed2 = false; msg = UsbClaimProbe.start(ctx, true) { msg = it } }
                }
            }
            // S3: chạy lâu (tối đa 5 phút), chuỗi bíp ngắn. Dùng để thử rút/cắm khi đang phát và kill app.
            var armed3 by remember { mutableStateOf(false) }
            T(s("S3 (thử nghiệm): chuỗi bíp 440 Hz (0,3 giây mỗi 3 giây, -20 dBFS) trong tối đa 5 phút, thẳng tới DAC. BỎ TAI NGHE RA KHỎI TAI. Âm lượng hệ thống KHÔNG có tác dụng. Giữ màn hình sáng. Có thể rút/cắm DAC hoặc kill app khi đang chạy để thử độ bền. Dừng nhạc trước.", "S3 (experimental): 440 Hz beep train (0.3 s every 3 s, -20 dBFS) for up to 5 min straight to the DAC. KEEP headphones OFF your ears. System volume has NO effect. Keep the screen on. You may unplug the DAC or kill the app while running to test resilience. Stop playback first."), 14, C.Gold, lines = 7)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GhostButton(if (armed3) "XÁC NHẬN S3 (bấm lần nữa)" else "CHẠY LÂU (S3)") {
                    if (!armed3) { armed3 = true; msg = "" } else { armed3 = false; msg = UsbClaimProbe.start(ctx, true, true) { msg = it } }
                }
                GhostButton("DỪNG S3") { UsbClaimProbe.stop(); msg = "Đã xin dừng (dừng sau bíp hiện tại)." }
            }
            // S4: 24-bit/96 kHz 60 s, có đo trễ/underrun. Bấm 2 lần.
            var armed4 by remember { mutableStateOf(false) }
            T(s("S4 (thử nghiệm): chuỗi bíp 440 Hz 24-bit/96 kHz (0,3 giây mỗi 3 giây, -20 dBFS) trong 60 giây thẳng tới DAC, có đo trễ/underrun. BỎ TAI NGHE RA KHỎI TAI. Âm lượng hệ thống KHÔNG có tác dụng. Thử ba kịch bản: màn hình sáng; tắt màn hình bằng nút nguồn; mở app nặng (video/camera). Dừng nhạc trước.", "S4 (experimental): 440 Hz beep train, 24-bit/96 kHz (0.3 s every 3 s, -20 dBFS) for 60 s straight to the DAC, with latency/underrun measurement. KEEP headphones OFF your ears. System volume has NO effect. Try three scenarios: screen on; screen off with the power button; a heavy app (video/camera). Stop playback first."), 14, C.Gold, lines = 8)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GhostButton(if (armed4) "XÁC NHẬN S4 (bấm lần nữa)" else "24-BIT/96 kHz (S4)") {
                    if (!armed4) { armed4 = true; msg = "" } else { armed4 = false; msg = UsbClaimProbe.start(ctx, true, true, true) { msg = it } }
                }
            }
        }
        if (msg.isNotEmpty()) T(msg, 14, C.Gold, lines = 2)
    }
    if (advanced) PowerLogSection()
}

/** Nút Bit-perfect và thanh âm lượng trong DAC (chỉ hiện khi P2.2 bật). */
@Composable
private fun ExclusiveBitPerfectControls() {
    val ctx = LocalContext.current
    val bp by ExclusiveUsb.bitPerfect.collectAsState()
    val db by ExclusiveUsb.hwDb.collectAsState()
    var drag by remember { mutableStateOf<Float?>(null) }
    val shown = drag?.let { Math.round(it) } ?: db
    T(s("BIT-PERFECT: gửi nguyên mẫu nhạc, chỉnh âm lượng trong DAC (-74 đến -15 dB, mỗi lần bật bắt đầu -40 dB). Phím âm lượng cứng không có tác dụng, EQ bị khoá. Không đặt được âm lượng DAC thì tự phát đường thường. Chưa được kiểm chứng bằng thiết bị đo. BỎ TAI NGHE RA KHỎI TAI khi bật.",
        "BIT-PERFECT: sends the samples unchanged and sets the volume inside the DAC (-74 to -15 dB, starts at -40 dB each time). Hardware volume keys have no effect and EQ is locked. If the DAC volume cannot be set, the normal path is used. Not verified with measurement equipment. KEEP earphones out of your ears when enabling."), 14, C.Gold, lines = 8)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        GhostButton(if (bp) s("BIT-PERFECT: ĐANG BẬT", "BIT-PERFECT: ON") else s("BIT-PERFECT: ĐANG TẮT", "BIT-PERFECT: OFF")) { ExclusiveUsb.setBitPerfect(ctx, !bp) }
        if (bp) {
            GhostButton("−") { ExclusiveUsb.setHardwareDb(ctx, db - 2) }
            GhostButton("+") { ExclusiveUsb.setHardwareDb(ctx, db + 2) }
            T("$shown dB", 14, C.Gold)
        }
    }
    if (bp) Slider(
        value = drag ?: db.toFloat(), onValueChange = { drag = it },
        onValueChangeFinished = { drag?.let { ExclusiveUsb.setHardwareDb(ctx, Math.round(it)) }; drag = null },
        valueRange = ExclusiveLevel.HW_MIN_DB.toFloat()..ExclusiveLevel.HW_MAX_DB.toFloat(),
        colors = SliderDefaults.colors(thumbColor = C.Gold, activeTrackColor = C.Gold, inactiveTrackColor = C.Line),
    )
}
