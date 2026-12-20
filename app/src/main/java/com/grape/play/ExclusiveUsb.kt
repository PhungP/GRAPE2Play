package com.grape.play

import android.app.UiModeManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.media.AudioDeviceInfo
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import java.io.File

/**
 * P2.2 (thử nghiệm ẩn, mặc định TẮT): phiên USB độc quyền cho nhạc thật. Một thiết bị duy nhất trong danh sách cho phép (VID/PID đã đo), 16-bit stereo alt 1.
 * Thứ tự giống S4 đã chạy được: claim ép interface 0/1 -> alt 1 -> đọc mute/clock -> SET_CUR clock -> mở luồng native. Đóng: dừng native -> alt 0 -> trả clock/mute -> nhả -> xoá cờ.
 * Cờ "chạy dở" được ghi trước khi claim để P2.1 tự phục hồi nếu app bị kill giữa chừng. AudioTrack luôn là đường dự phòng.
 */
object ExclusiveUsb {
    private const val VID = 0x06cb
    private const val PID = 0x1594
    private const val TAG = "UsbExcl"
    private val lock = Any()
    private var session: Session? = null

    private object P22Log {
        private val fmt = java.text.SimpleDateFormat("MM-dd HH:mm:ss.SSS", java.util.Locale.US)
        @Synchronized fun add(ctx: Context?, s: String) {
            AppLog.i(TAG, s)
            val c = ctx ?: return
            try {
                val f = File(File(c.cacheDir, "logs").apply { mkdirs() }, "GRAPE2Play-usb-p22.txt")
                if (f.exists() && f.length() > 96 * 1024) f.writeText(f.readText().takeLast(48 * 1024))
                f.appendText(fmt.format(java.util.Date()) + " " + s + "\n")
            } catch (_: Exception) {}
        }
    }

    private fun eqFlat(): Boolean = !DspParams.on.value || (DspParams.bands.value.all { it == 0f } && DspParams.preamp.value == 0f && DspParams.balance.value == 0f)

    /** Ghi một dòng vào log P2.2 (dùng cho lý do chọn AudioTrack, bật/tắt cờ). */
    fun note(ctx: Context, s: String) = P22Log.add(ctx.applicationContext, s)

    /** null = có thể dùng đường độc quyền ngay; khác null = lý do phải dùng AudioTrack. Không có tác dụng phụ. */
    fun whyNot(ctx: Context): String? {
        if (!AudioSettings.usbExcl) return "chế độ thử nghiệm P2.2 đang tắt"
        degraded?.let { return "đã tự lùi về AudioTrack: $it" }
        if (Build.VERSION.SDK_INT < 31) return "Android < 12"
        if (Build.SUPPORTED_64_BIT_ABIS.isEmpty()) return "máy không phải 64-bit"
        if (!UsbIsoNative.available) return "không nạp được libgrapeusb"
        if ((ctx.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager)?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION) return "Android TV (không bao giờ bật)"
        if (AudioSettings.usbBp) return "Android USB Bit-perfect đang bật (tránh chồng chéo)"
        if (UsbClaimProbe.busy) return "đang chạy thử S1/S3/S4"
        if (!eqFlat()) return "EQ/preamp/cân bằng đang bật (đường độc quyền không có DSP)"
        val sel = AudioSettings.current(ctx)
        if (sel == null || (sel.type != AudioDeviceInfo.TYPE_USB_DEVICE && sel.type != AudioDeviceInfo.TYPE_USB_HEADSET)) return "đầu ra ưu tiên không phải USB DAC"
        val um = ctx.getSystemService(Context.USB_SERVICE) as UsbManager
        val dev = um.deviceList.values.firstOrNull { it.vendorId == VID && it.productId == PID } ?: return "không thấy DAC trong danh sách cho phép"
        if (!um.hasPermission(dev)) return "chưa có quyền USB cho DAC"
        return null
    }

    private val health = ExclusiveHealthPolicy()
    @Volatile private var degraded: String? = null

    /** Trạng thái app/hệ thống để đối chiếu mỗi lần khựng: tiến trình nền hay không, màn hình, dịch vụ nền, RAM. */
    /** Nhiệt độ pin và trạng thái sạc (để báo cáo nóng máy có số đo). Không tốn tải đáng kể: đọc broadcast dính, 1 lần mỗi 2 phút. */
    fun batteryState(ctx: Context): String = try {
        val i = ctx.registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val t = (i?.getIntExtra(android.os.BatteryManager.EXTRA_TEMPERATURE, -1) ?: -1) / 10.0
        val lv = i?.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val pl = i?.getIntExtra(android.os.BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        "pin=${lv}%, nhiệt pin=${"%.1f".format(t)}°C, ${if (pl != 0) "đang sạc" else "không sạc"}"
    } catch (e: Throwable) { "(không đọc được pin: ${e.message})" }

    fun appState(ctx: Context): String = try {
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
        val pi = android.app.ActivityManager.RunningAppProcessInfo(); android.app.ActivityManager.getMyMemoryState(pi)
        val mi = android.app.ActivityManager.MemoryInfo(); am.getMemoryInfo(mi)
        val screen = (ctx.getSystemService(Context.POWER_SERVICE) as PowerManager).isInteractive
        "tiến trình=${if (pi.importance <= android.app.ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND) "foreground" else if (pi.importance <= android.app.ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND_SERVICE) "dịch vụ nền" else "nền(${pi.importance})"}, màn hình sáng=$screen, dịch vụ phát=${PlaybackService.running}, RAM trống=${mi.availMem / 1048576} MB, thiếu RAM=${mi.lowMemory}"
    } catch (e: Throwable) { "(không đọc được trạng thái: ${e.message})" }

    /** Lùi về AudioTrack: ghi lý do, chặn đường độc quyền cho tới khi người dùng bật lại cờ, dựng lại player (giống nút tắt P2.2). */
    private fun degrade(ctx: Context, why: String) {
        exitBitPerfect(ctx, "tự lùi về AudioTrack")
        degraded = why
        P22Log.add(ctx, "TỰ LÙI về AudioTrack: $why")
        android.os.Handler(android.os.Looper.getMainLooper()).post { runCatching { Playback.applySettings() } }
    }
    /** Gọi khi người dùng bật cờ P2.2: xoá trạng thái tự lùi và bộ đếm. */
    fun clearDegraded() { degraded = null; health.reset() }

    private var levelReset = false
    /** Mức khởi điểm mỗi lần dùng đường độc quyền = -40 dB (đổi định dạng giữa chừng KHÔNG reset). Gọi khi bật cờ và ở lần mở đầu tiên của tiến trình. */
    fun resetLevel() { AudioSettings.usbExclDb = START_DB; levelReset = true }
    private const val START_DB = -40

    /** P2.4: đổi mức nghe theo bước dB (phím âm lượng/nút UI), kẹp -50..-20 dB. Có phiên đang mở thì áp dụng ngay (lõi làm mượt). Trả mức mới. */
    fun stepLevel(ctx: Context, deltaDb: Int, src: String = "?"): Int = synchronized(lock) {
        if (AudioSettings.usbExclBp) {   // P2.11: trong chế độ 0 dB không có chỉnh mức: phím giảm = thoát về -40 dB, phím tăng không làm gì
            if (deltaDb < 0) { exitBitPerfect(ctx, "bấm giảm âm lượng (nguồn=$src)"); return@synchronized START_DB }
            return@synchronized 0
        }
        val old = AudioSettings.usbExclDb
        val n = (old + deltaDb).coerceIn(-50, -20)
        if (n == old) return@synchronized n   // đã chạm trần/sàn: không ghi log, không gọi native (giữ phím không làm đầy log)
        AudioSettings.usbExclDb = n
        if (session != null) try { UsbIsoNative.streamSetGain(n.toFloat()) } catch (_: Throwable) {}
        note(ctx, "Mức nghe $n dB" + (if (session != null) " (áp dụng ngay)" else " (áp dụng từ phiên sau)") + " · nguồn=$src · " + appState(ctx))
        n
    }

    /** Hỏi quyền USB cho DAC cho phép nếu chưa có (không phát âm thanh). true = đã hỏi. */
    fun askPermissionIfNeeded(ctx: Context): Boolean {
        val app = ctx.applicationContext
        val um = app.getSystemService(Context.USB_SERVICE) as UsbManager
        val dev = um.deviceList.values.firstOrNull { it.vendorId == VID && it.productId == PID } ?: return false
        if (um.hasPermission(dev)) return false
        val pi = android.app.PendingIntent.getBroadcast(app, 0, android.content.Intent(UsbClaimProbe.ACTION).setPackage(app.packageName), android.app.PendingIntent.FLAG_MUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT)
        um.requestPermission(dev, pi)
        note(app, "Đã hỏi quyền USB cho DAC")
        return true
    }

    /** Mở phiên cho [rate] (44100/48000). Trả null nếu không mở được (đã ghi lý do) -> người gọi dùng AudioTrack. */
    fun open(ctx: Context, rate: Int, bps: Int = 2): IsoWriter? {
        synchronized(lock) {
            if (!levelReset) resetLevel()   // lần mở đầu tiên của tiến trình: luôn bắt đầu -40 dB (không nhớ mức cũ)
            val app = ctx.applicationContext
            session?.let { P22Log.add(app, "Còn phiên cũ -> đóng trước"); it.close(); session = null }
            whyNot(app)?.let { P22Log.add(app, "Không mở: $it"); return null }
            val s = try { Session(app, rate, bps) } catch (e: Exception) { P22Log.add(app, "Mở phiên thất bại: ${e.javaClass.simpleName}: ${e.message}"); return null }
            session = s
            val nw = NativeIsoWriter(2 * bps)
            // close() của writer đóng TOÀN BỘ phiên (native + alt 0 + clock + nhả interface), không chỉ luồng native.
            return object : IsoWriter by nw {
                override fun close(): String { synchronized(lock) { if (session === s) { s.close(); session = null } }; return "đã đóng phiên" }
            }
        }
    }

    /** true khi đang có phiên USB độc quyền (P2.1 không được phục hồi đè lên phiên đang chạy). */
    fun isActive(): Boolean = synchronized(lock) { session != null }

    fun closeAll() = synchronized(lock) { AudioSettings.usbExclBp = false; session?.close(); session = null }

    /** P2.11: thoát chế độ 0 dB, về mức khởi điểm -40 dB (native tự làm mượt, <= ~0,3 s). An toàn khi gọi lúc không bật. */
    fun exitBitPerfect(ctx: Context, why: String) {
        if (!AudioSettings.usbExclBp) return
        AudioSettings.usbExclBp = false
        AudioSettings.usbExclDb = START_DB
        if (session != null) try { UsbIsoNative.streamSetBitPerfect(false, START_DB.toFloat()) } catch (_: Throwable) {}
        note(ctx, "Thoát chế độ 0 dB (BIT-PERFECT) -> $START_DB dB: $why")
    }

    private class Session(val ctx: Context, val rate: Int, val bps: Int) {
        private val um = ctx.getSystemService(Context.USB_SERVICE) as UsbManager
        private val dev: UsbDevice = um.deviceList.values.first { it.vendorId == VID && it.productId == PID }
        private var conn: UsbDeviceConnection? = null
        private val claimed = ArrayList<UsbInterface>()
        private var st1: UsbInterface? = null
        private var acNum = 0; private var clk = 0; private var prevRate = -1; private var prevMute = -1; private var muteIdx = -1
        private var wl: PowerManager.WakeLock? = null
        private var nativeOpen = false
        @Volatile private var statsRun = false

        private fun cur(c: UsbDeviceConnection): Int { val b = ByteArray(4); val r = c.controlTransfer(UsbClockProbe.REQ_TYPE_IN, UsbClockProbe.REQ_CUR, UsbClockProbe.wValue(), UsbClockProbe.wIndex(clk, acNum), b, 4, 1000)
            return if (r == 4) (b[0].toInt() and 255) or ((b[1].toInt() and 255) shl 8) or ((b[2].toInt() and 255) shl 16) or ((b[3].toInt() and 255) shl 24) else -1 }
        private fun setRate(c: UsbDeviceConnection, hz: Int): Int = c.controlTransfer(0x21, UsbClockProbe.REQ_CUR, UsbClockProbe.wValue(), UsbClockProbe.wIndex(clk, acNum), byteArrayOf(hz.toByte(), (hz shr 8).toByte(), (hz shr 16).toByte(), (hz shr 24).toByte()), 4, 1000)
        private fun getByte(c: UsbDeviceConnection, wValue: Int, wIndex: Int): Int { val b = ByteArray(1); val r = c.controlTransfer(UsbClockProbe.REQ_TYPE_IN, UsbClockProbe.REQ_CUR, wValue, wIndex, b, 1, 1000); return if (r == 1) b[0].toInt() and 255 else -1 }
        private fun setByte(c: UsbDeviceConnection, wValue: Int, wIndex: Int, v: Int): Int = c.controlTransfer(0x21, UsbClockProbe.REQ_CUR, wValue, wIndex, byteArrayOf(v.toByte()), 1, 1000)

        init {
            if (AudioSettings.usbExclBp) P22Log.add(ctx, "=== P2.11 mở phiên: $rate Hz ${bps * 8}-bit stereo, MỨC 0 dB (BIT-PERFECT phía app; CHƯA kiểm chứng ở DAC; KHÔNG có chỉnh âm lượng) ===")
            else P22Log.add(ctx, "=== P2.3 mở phiên: $rate Hz ${bps * 8}-bit stereo, gain ${AudioSettings.usbExclDb} dB (native kẹp <= -20 dB; KHÔNG phải bit-perfect) ===")
            UsbClaimProbe.markRunning(ctx)   // trước khi claim: nếu app bị kill giữa chừng, P2.1 sẽ tự phục hồi
            try {
                val c = um.openDevice(dev) ?: error("openDevice thất bại")
                conn = c
                val raw = c.rawDescriptors
                val ifs = (0 until dev.interfaceCount).map { dev.getInterface(it) }
                val ac = ifs.firstOrNull { it.id == 0 && it.interfaceClass == UsbConstants.USB_CLASS_AUDIO } ?: error("không thấy interface 0")
                val s1 = ifs.firstOrNull { it.interfaceClass == UsbConstants.USB_CLASS_AUDIO && it.interfaceSubclass == 2 && it.id == 1 && it.alternateSetting == 0 } ?: error("không thấy interface 1 alt 0")
                val altNum = if (bps == 3) 2 else 1
                val alt1 = ifs.firstOrNull { it.id == 1 && it.alternateSetting == altNum } ?: error("không thấy interface 1 alt $altNum")
                st1 = s1
                val ep = (0 until alt1.endpointCount).map { alt1.getEndpoint(it) }.firstOrNull { it.type == UsbConstants.USB_ENDPOINT_XFER_ISOC && it.direction == UsbConstants.USB_DIR_OUT } ?: error("không thấy endpoint iso OUT ở alt $altNum")
                if (!c.claimInterface(ac, true)) error("claim interface 0 thất bại") else claimed.add(ac)
                if (!c.claimInterface(s1, true)) error("claim interface 1 thất bại") else claimed.add(s1)
                if (!c.setInterface(alt1)) error("setInterface alt $altNum thất bại")
                val ids = UsbClockProbe.findClocks(raw)
                if (ids.size < 2) error("không tìm thấy clock")
                acNum = ids[0]; clk = ids[1]
                val fu = UsbClockProbe.featureUnits(raw).let { l -> l.firstOrNull { it[1] == 1 } ?: l.firstOrNull() }
                if (fu != null) { muteIdx = (fu[0] shl 8) or acNum; prevMute = getByte(c, UsbClockProbe.wValueMute(), muteIdx) }
                prevRate = cur(c)
                P22Log.add(ctx, "Endpoint 0x%02x maxPacket=%d; clock trước=%d Hz; mute trước=%d".format(ep.address, ep.maxPacketSize, prevRate, prevMute))
                if (prevRate <= 0) error("không đọc được clock hiện tại (không đặt mù)")
                P22Log.add(ctx, "SET_CUR clock $clk=$rate -> ${setRate(c, rate)}")
                val now = cur(c)
                if (now != rate) error("clock không về $rate (đọc lại $now)")
                if (prevMute == 1) P22Log.add(ctx, "Đang tắt tiếng -> bỏ tắt tiếng tạm: ${setByte(c, UsbClockProbe.wValueMute(), muteIdx, 0)}")
                val ringFrames = rate   // 1 s (P2.6: hàng đợi URB 320 ms rút từ ring)
                val r = UsbIsoNative.streamOpen(c.fileDescriptor, ep.address, ep.maxPacketSize, rate, 2, bps, ringFrames, AudioSettings.usbExclDb.toFloat())
                if (r != "OK") error("streamOpen: $r")
                nativeOpen = true
                if (AudioSettings.usbExclBp) { UsbIsoNative.streamSetBitPerfect(true, 0f); P22Log.add(ctx, "Chế độ 0 dB đã bật cho phiên này (gain = 1,0; phiên đang GIỮ im lặng tới khi bấm phát)") }
                try { wl = (ctx.getSystemService(Context.POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "GRAPE2Play:usb-p22").also { it.acquire(6 * 3600_000L) } } catch (e: Exception) { P22Log.add(ctx, "Không giữ được wakelock: ${e.message}") }
                try { val tid = UsbIsoNative.streamTid(); if (tid > 0) { Process.setThreadPriority(tid, Process.THREAD_PRIORITY_URGENT_AUDIO); P22Log.add(ctx, "Luồng USB tid=$tid ưu tiên=${Process.getThreadPriority(tid)}") } } catch (e: Exception) { P22Log.add(ctx, "Không đặt được ưu tiên luồng: ${e.message}") }
                P22Log.add(ctx, "Phiên sẵn sàng (đang GIỮ im lặng tới khi bấm phát)")
                statsRun = true
                MediaSessionBridge.setExclusiveVolume(true)   // P2.5: phím âm lượng cứng chỉnh mức khi ở nền/tắt màn hình
                SilentKeepTrack.start(ctx)   // P2.7
                VolumeDiag.start(ctx)   // P2.6 chẩn đoán
                Thread({
                    var n = 0; var lastStalls = 0; var lastUnder = 0
                    while (statsRun) {
                        try { Thread.sleep(1000) } catch (_: InterruptedException) {}
                        if (!statsRun) break
                        try {
                            val st = UsbIsoNative.streamStallCount(); val un = UsbIsoNative.streamUnderrunEvents(); val now = SystemClock.elapsedRealtime()
                            var bad = false
                            if (st > lastStalls) { P22Log.add(ctx, "KHỰNG luồng USB ~${UsbIsoNative.streamLastStallMs()} ms (lần ${st}) · " + appState(ctx)); repeat(st - lastStalls) { if (health.onStall(now)) bad = true }; lastStalls = st }
                            if (un > lastUnder) { P22Log.add(ctx, "Underrun mới: ${un - lastUnder} đợt · " + appState(ctx)); if (health.onUnderrun(now, un - lastUnder)) bad = true; lastUnder = un }
                            if (bad) { degrade(ctx, "luồng USB khựng/underrun lặp lại (>= ${ExclusiveHealthPolicy.STALLS} khựng hoặc ${ExclusiveHealthPolicy.UNDERRUNS} underrun trong 10 phút)"); break }
                            if (++n % 120 == 0) P22Log.add(ctx, "Số liệu giữa phiên: " + UsbIsoNative.streamStats() + " · " + appState(ctx) + " · " + batteryState(ctx))
                        } catch (_: Throwable) {}
                    }
                }, "p22-stats").also { it.isDaemon = true }.start()
            } catch (e: Exception) {
                P22Log.add(ctx, "Mở thất bại: ${e.message} -> dọn dẹp")
                close(); throw e
            }
        }

        fun close() {
            statsRun = false
            MediaSessionBridge.setExclusiveVolume(false)
            SilentKeepTrack.stop(ctx)
            VolumeDiag.stop(ctx)
            if (nativeOpen && AudioSettings.usbExclBp) { try { if (UsbIsoNative.streamError().isNotEmpty()) { AudioSettings.usbExclBp = false; AudioSettings.usbExclDb = START_DB; P22Log.add(ctx, "Phiên lỗi/rút DAC: TẮT chế độ 0 dB, về -40 dB") } } catch (_: Throwable) {} }
            if (nativeOpen) { P22Log.add(ctx, "Số liệu cuối: " + UsbIsoNative.streamClose()); nativeOpen = false }
            val c = conn
            if (c != null) {
                try { st1?.let { if (claimed.contains(it)) P22Log.add(ctx, "setInterface alt 0 = ${c.setInterface(it)}") } } catch (_: Exception) {}
                try { if (prevRate > 0) P22Log.add(ctx, "Trả clock $prevRate Hz -> ${setRate(c, prevRate)}; đọc lại=${cur(c)}") } catch (_: Exception) {}
                try { if (prevMute == 1) P22Log.add(ctx, "Trả mute=1 -> ${setByte(c, UsbClockProbe.wValueMute(), muteIdx, 1)}") } catch (_: Exception) {}
                for (i in claimed.reversed()) try { c.releaseInterface(i) } catch (_: Exception) {}
                try { c.close() } catch (_: Exception) {}
            }
            conn = null; claimed.clear()
            try { if (wl?.isHeld == true) wl?.release() } catch (_: Exception) {}
            UsbClaimProbe.clearRunning(ctx)
            P22Log.add(ctx, "Đã đóng phiên USB, nhả DAC cho hệ thống")
        }
    }
}
