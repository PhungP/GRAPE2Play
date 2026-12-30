package com.grape.play

import kotlinx.coroutines.flow.MutableStateFlow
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
 * P2.2 (thử nghiệm ẩn, mặc định TẮT): phiên USB độc quyền cho nhạc thật. Chế độ có gain (P2.2) chỉ cho DAC đã đo (VID/PID); Bit-perfect nhận cả DAC UAC2 khác theo [UsbAudioConfig], 16/24-bit stereo.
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

    private fun eqFlat(): Boolean = DspParams.locked.value || !DspParams.on.value || (DspParams.bands.value.all { it == 0f } && DspParams.preamp.value == 0f && DspParams.balance.value == 0f)

    /** Ghi một dòng vào log P2.2 (dùng cho lý do chọn AudioTrack, bật/tắt cờ). */
    fun note(ctx: Context, s: String) = P22Log.add(ctx.applicationContext, s)

    /** null = có thể dùng đường độc quyền ngay; khác null = lý do phải dùng AudioTrack. Không có tác dụng phụ. */
    fun whyNot(ctx: Context): String? {
        if (!bitPerfect.value && !(AudioSettings.usbExcl && TesterMode.unlocked)) return "chế độ thử nghiệm P2.2 đang tắt"
        degraded?.let { return "đã tự lùi về AudioTrack: $it" }
        if (Build.SUPPORTED_64_BIT_ABIS.isEmpty()) return "máy không phải 64-bit"
        if (!UsbIsoNative.available) return "không nạp được libgrapeusb"
        if ((ctx.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager)?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION) return "Android TV (không bao giờ bật)"
        if (AudioSettings.usbBp) return "Android USB Bit-perfect đang bật (tránh chồng chéo)"
        if (UsbClaimProbe.busy) return "đang chạy thử S1/S3/S4"
        if (!eqFlat()) return "EQ/preamp/cân bằng đang bật (đường độc quyền không có DSP)"
        if (!usbOutputChosen(ctx)) return "đầu ra ưu tiên không phải USB DAC"
        val um = ctx.getSystemService(Context.USB_SERVICE) as UsbManager
        val dev = pickDevice(um) ?: return "không thấy USB DAC dùng được (cần USB Audio Class 2)"
        if (!isTestedDac(dev) && !bitPerfect.value) return "DAC này chỉ dùng được ở chế độ Bit-perfect"
        if (!um.hasPermission(dev)) return "chưa có quyền USB cho DAC"
        return null
    }

    /** Người dùng chọn USB DAC, hoặc để "Mặc định hệ thống" (Android tự đưa âm thanh ra DAC đang cắm). Chọn đầu ra khác thì không. */
    private fun usbOutputChosen(ctx: Context): Boolean {
        fun usb(d: AudioDeviceInfo) = d.type == AudioDeviceInfo.TYPE_USB_DEVICE || d.type == AudioDeviceInfo.TYPE_USB_HEADSET
        return if (AudioSettings.deviceKey.isEmpty()) AudioSettings.sinks(ctx).any { usb(it) } else AudioSettings.current(ctx)?.let { usb(it) } == true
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
        degraded = why
        P22Log.add(ctx, "TỰ LÙI về AudioTrack: $why")
        notifyFallback(ctx, why)
        android.os.Handler(android.os.Looper.getMainLooper()).post { runCatching { Playback.applySettings() } }
    }
    /** Gọi khi người dùng bật cờ P2.2: xoá trạng thái tự lùi và bộ đếm. */
    fun clearDegraded() { degraded = null; health.reset() }

    /** Bit-perfect của đường độc quyền (chỉ trong bộ nhớ: khởi động lại app là Tắt). */
    val bitPerfect = MutableStateFlow(false)
    /** Mức âm lượng phần cứng DAC khi Bit-perfect; mỗi lần bật lại bắt đầu ở -40 dB. */
    val hwDb = MutableStateFlow(ExclusiveLevel.HW_DEFAULT_DB)

    /** Khác null = bài đang phát đi đường thường (vd DSD chuyển sang PCM 176,4 kHz): âm lượng DAC không tác dụng nên giao diện ẩn thanh trượt. */
    val normalPath = MutableStateFlow<String?>(null)

    /** Người dùng đã đồng ý mức trên [ExclusiveLevel.HW_SAFE_DB] cho lần bật này. */
    @Volatile private var loudAllowed = false
    fun allowLoud() { loudAllowed = true }
    fun needsLoudConsent(db: Int): Boolean = db > ExclusiveLevel.HW_SAFE_DB && !loudAllowed

    /** DAC đang cắm có dùng được đường độc quyền trên máy này không (không xét quyền, đầu ra đang chọn). */
    fun deviceSupported(ctx: Context): Boolean {
        if (Build.SUPPORTED_64_BIT_ABIS.isEmpty() || !UsbIsoNative.available) return false
        val dev = pickDevice(ctx.getSystemService(Context.USB_SERVICE) as UsbManager) ?: return false
        // Android 14+: DAC khác CX31993 dùng mixer BIT_PERFECT của Android, không dùng đường độc quyền.
        return isTestedDac(dev) || Build.VERSION.SDK_INT < 34
    }

    /** Lời giải thích khi người dùng bấm Bit-perfect mà máy/DAC không dùng được cả hai đường. */
    fun unsupportedReason(ctx: Context): String {
        val en = Lang.en.value
        val dev = pickDevice(ctx.getSystemService(Context.USB_SERVICE) as UsbManager)
        return when {
            Build.VERSION.SDK_INT >= 34 && dev != null -> if (en) "Android reports no BIT_PERFECT support for this DAC on this phone." else "Android không báo hỗ trợ BIT_PERFECT cho DAC này trên máy này."
            Build.SUPPORTED_64_BIT_ABIS.isEmpty() || !UsbIsoNative.available -> if (en) "This device is not 64-bit, so direct USB output is not available." else "Máy này không phải 64-bit nên không dùng được đường USB trực tiếp."
            dev == null -> if (en) "This DAC is not supported yet (only USB Audio Class 2 devices are)." else "DAC này chưa được hỗ trợ (hiện chỉ hỗ trợ thiết bị USB Audio Class 2)."
            else -> if (en) "This DAC is not supported yet." else "DAC này chưa được hỗ trợ."
        }
    }

    private var lastNotice = ""
    /** Đang bật Bit-perfect mà phải dùng đường thường: báo người dùng (mỗi lý do một lần cho mỗi lần bật). */
    fun notifyFallback(ctx: Context, why: String) {
        if (!bitPerfect.value || why == lastNotice) return
        lastNotice = why
        val app = ctx.applicationContext
        val text = if (Lang.en.value) "Bit-perfect is not running; playing through Android instead." else "Bit-perfect không chạy, đang phát đường thường: $why"
        android.os.Handler(android.os.Looper.getMainLooper()).post { android.widget.Toast.makeText(app, text, android.widget.Toast.LENGTH_LONG).show() }
    }
    /** Lỗi gần nhất khi mở phiên, để [notifyFallback] nói rõ hơn "không mở được". */
    @Volatile private var openError: String? = null
    fun openFailure(): String? = openError

    private fun isTestedDac(d: UsbDevice) = d.vendorId == VID && d.productId == PID
    /** Thiết bị có interface phát USB Audio Class 2 (xét được cả khi chưa có quyền). */
    private fun isUac2Output(d: UsbDevice) = (0 until d.interfaceCount).map { d.getInterface(it) }.any { i ->
        i.interfaceClass == UsbConstants.USB_CLASS_AUDIO && i.interfaceSubclass == 2 && i.interfaceProtocol == 0x20 &&
            (0 until i.endpointCount).map { i.getEndpoint(it) }.any { it.type == UsbConstants.USB_ENDPOINT_XFER_ISOC && it.direction == UsbConstants.USB_DIR_OUT }
    }
    /** DAC đã thử (CX31993) được ưu tiên; không có thì thiết bị UAC2 đầu tiên. */
    private fun pickDevice(um: UsbManager): UsbDevice? = um.deviceList.values.let { l -> l.firstOrNull { isTestedDac(it) } ?: l.firstOrNull { isUac2Output(it) } }

    /** Đã có quyền: kiểm tra DAC có nhánh phát và âm lượng phần cứng mà đường này cần. null = dùng được. */
    private fun unusable(ctx: Context): String? {
        val um = ctx.getSystemService(Context.USB_SERVICE) as UsbManager
        val dev = pickDevice(um) ?: return if (Lang.en.value) "No usable USB DAC." else "Không thấy USB DAC dùng được."
        val c = um.openDevice(dev) ?: return if (Lang.en.value) "Cannot open the DAC." else "Không mở được DAC."
        val raw = try { c.rawDescriptors } finally { c.close() }
        val cfg = UsbAudioConfig.parse(raw)
        val alt = cfg?.let { it.alt(2) ?: it.alt(3) } ?: return if (Lang.en.value) "This DAC's USB format is not supported yet." else "Định dạng USB của DAC này chưa được hỗ trợ."
        val fu = cfg.featureOf(alt)
        val chs = if (fu < 0) IntArray(0) else UsbClockProbe.volumeChannels(raw, fu)
        if (!(chs.contains(0) || (chs.contains(1) && chs.contains(2)))) return if (Lang.en.value) "This DAC has no hardware volume, so Bit-perfect is not offered." else "DAC này không chỉnh được âm lượng phần cứng nên không bật Bit-perfect."
        return null
    }

    /** Bật Bit-perfect từ màn Đang phát. null = đã bật; khác null = lý do chưa bật được (hiện cho người dùng). */
    fun enableBitPerfect(ctx: Context): String? {
        val en = Lang.en.value
        if (!usbOutputChosen(ctx)) return if (en) "Choose the USB DAC as the preferred output first." else "Hãy chọn USB DAC làm đầu ra ưu tiên trước."
        if (UsbClaimProbe.busy) return if (en) "A USB test is running." else "Đang chạy thử USB."
        if (askPermissionIfNeeded(ctx)) { enableAfterPermission(ctx.applicationContext); return null }
        unusable(ctx)?.let { return it }
        if (AudioSettings.usbBp) UsbBitPerfect.setEnabled(false)
        clearDegraded()
        setBitPerfect(ctx, true)
        return null
    }

    /** Lý do không bật được sau khi đã cấp quyền USB (màn Đang phát hiện ra). */
    val enableError = MutableStateFlow<String?>(null)
    private var permissionWait: android.content.BroadcastReceiver? = null

    /** Người dùng bấm "cho phép" ở hộp của Android thì bật luôn; từ chối thì giữ tắt, không hỏi thêm. */
    private fun enableAfterPermission(app: Context) {
        permissionWait?.let { runCatching { app.unregisterReceiver(it) } }
        val rx = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: Context, i: android.content.Intent) {
                runCatching { app.unregisterReceiver(this) }
                permissionWait = null
                val um = app.getSystemService(Context.USB_SERVICE) as UsbManager
                if (pickDevice(um)?.let { um.hasPermission(it) } == true) enableError.value = enableBitPerfect(app)
            }
        }
        val f = android.content.IntentFilter(UsbClaimProbe.ACTION)
        if (android.os.Build.VERSION.SDK_INT >= 33) app.registerReceiver(rx, f, Context.RECEIVER_NOT_EXPORTED) else app.registerReceiver(rx, f)
        permissionWait = rx
    }

    private var unplugWatch = false
    /** Rút hết USB DAC thì tắt Bit-perfect: EQ không bị khoá tiếp và đồng ý mức lớn không chuyển sang lần cắm sau. */
    private fun watchUnplug(app: Context) {
        if (unplugWatch) return
        unplugWatch = true
        val am = app.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
        am.registerAudioDeviceCallback(object : android.media.AudioDeviceCallback() {
            override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) {
                val left = am.getDevices(android.media.AudioManager.GET_DEVICES_OUTPUTS).any { it.type == AudioDeviceInfo.TYPE_USB_DEVICE || it.type == AudioDeviceInfo.TYPE_USB_HEADSET }
                if (!left && bitPerfect.value) setBitPerfect(app, false)
            }
        }, android.os.Handler(android.os.Looper.getMainLooper()))
    }

    fun setBitPerfect(ctx: Context, on: Boolean) {
        synchronized(lock) { session?.close(); session = null }
        hwDb.value = ExclusiveLevel.HW_DEFAULT_DB
        loudAllowed = false
        lastNotice = ""
        normalPath.value = null   // player dựng lại bên dưới sẽ báo lại đường của bài hiện tại
        if (on) watchUnplug(ctx.applicationContext)
        bitPerfect.value = on; DspParams.locked.value = on
        note(ctx, "Bit-perfect " + if (on) "BẬT (âm lượng phần cứng ${hwDb.value} dB)" else "TẮT")
        runCatching { Playback.applySettings() }
    }

    /** Thanh trượt khi Bit-perfect: kẹp -74..-15 dB. Đang có phiên thì đặt vào DAC và đọc lại; không khớp thì đóng phiên, lùi về AudioTrack. */
    fun setHardwareDb(ctx: Context, db: Int) {
        val n = ExclusiveLevel.clampHw(db).let { if (needsLoudConsent(it)) ExclusiveLevel.HW_SAFE_DB else it }
        synchronized(lock) {
            hwDb.value = n
            val s = session ?: return
            if (!s.bp) return
            if (s.setHardwareVolume(n)) note(ctx, "Âm lượng phần cứng $n dB (đã đọc lại)")
            else degrade(ctx.applicationContext, "không đặt được âm lượng phần cứng $n dB")
        }
    }

    private var volumeNotice: android.widget.Toast? = null
    /** Bit-perfect đang phát: phím âm lượng cứng không có tác dụng, chỉ báo cho người dùng. */
    fun keysIgnored(ctx: Context): Boolean {
        if (!bitPerfect.value || !isActive()) return false
        val app = ctx.applicationContext
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            volumeNotice?.cancel()
            volumeNotice = android.widget.Toast.makeText(app, if (Lang.en.value) "Volume keys have no effect (Bit-perfect)" else "Không hiệu lực (Bit-perfect đang bật)", android.widget.Toast.LENGTH_SHORT).also { it.show() }
        }
        return true
    }

    private var levelReset = false
    /** Mức khởi điểm mỗi lần dùng đường độc quyền = -40 dB (đổi định dạng giữa chừng KHÔNG reset). Gọi khi bật cờ và ở lần mở đầu tiên của tiến trình. */
    fun resetLevel() { AudioSettings.usbExclDb = START_DB; levelReset = true }
    private const val START_DB = ExclusiveLevel.DEFAULT_DB

    /** P2.4: đổi mức nghe theo bước dB (phím âm lượng/nút UI), kẹp -50..-15 dB. Có phiên đang mở thì áp dụng ngay (lõi làm mượt). Trả mức mới. */
    fun stepLevel(ctx: Context, deltaDb: Int, src: String = "?"): Int = synchronized(lock) {
        if (keysIgnored(ctx)) return@synchronized AudioSettings.usbExclDb
        val old = AudioSettings.usbExclDb
        val n = ExclusiveLevel.step(old, deltaDb)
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
        val dev = pickDevice(um) ?: return false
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
            openError = null
            val s = try { Session(app, rate, bps) } catch (e: Exception) { openError = e.message; P22Log.add(app, "Mở phiên thất bại: ${e.javaClass.simpleName}: ${e.message}"); return null }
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

    fun closeAll() = synchronized(lock) { session?.close(); session = null }

    /** Gọi từ ExclusiveAudioSink.play()/pause(): ghi nhận giai đoạn STREAMING (đang phát) / READY (giữ im lặng, luồng URB vẫn chạy). Không có tác dụng phụ lên phần cứng. */
    fun notePlaying(playing: Boolean) = synchronized(lock) {
        val s = session
        s?.phase(if (playing) UsbSessionState.S.STREAMING else UsbSessionState.S.READY)
        if (s == null) return@synchronized
        idleHandler.removeCallbacks(idleRelease)
        if (!playing) { idleCtx = s.ctx; idleHandler.postDelayed(idleRelease, IDLE_RELEASE_MS) }
    }

    /** Tạm dừng quá [IDLE_RELEASE_MS] thì NHẢ DAC (alt 0, trả clock, nhả interface): dựng lại player ở trạng thái tạm dừng, đúng vị trí; phiên USB chỉ mở lại khi bấm phát (mở chậm trong sink). */
    internal const val IDLE_RELEASE_MS = 30_000L
    private val idleHandler by lazy { android.os.Handler(android.os.Looper.getMainLooper()) }   // lazy: test JVM không có Looper; chỉ tạo khi có phiên thật
    @Volatile private var idleCtx: Context? = null
    private val idleRelease = Runnable {
        val c = idleCtx ?: return@Runnable
        val still = synchronized(lock) { session != null }
        if (still) { P22Log.add(c, "Tạm dừng > ${IDLE_RELEASE_MS / 1000} s: nhả DAC (phiên USB đóng, mở lại khi bấm phát)"); runCatching { Playback.applySettings() } }
    }

    private class Session(val ctx: Context, val rate: Int, val bps: Int) {
        val bp = bitPerfect.value
        private var fuIdx = 0
        private var fuId = -1
        private val savedVolume = LinkedHashMap<Int, ByteArray>()   // kênh -> mức DAC đang giữ trước khi mình đổi

        private fun getVolume(c: UsbDeviceConnection, ch: Int): ByteArray? { val b = ByteArray(2); return if (c.controlTransfer(UsbClockProbe.REQ_TYPE_IN, UsbClockProbe.REQ_CUR, UsbClockProbe.wValueVolume(ch), fuIdx, b, 2, 1000) == 2) b else null }
        private fun setVolume(c: UsbDeviceConnection, ch: Int, v: ByteArray) = c.controlTransfer(0x21, UsbClockProbe.REQ_CUR, UsbClockProbe.wValueVolume(ch), fuIdx, v, 2, 1000) == 2

        /** Đặt mọi kênh có volume rồi đọc lại; true chỉ khi tất cả khớp đúng từng byte. */
        fun setHardwareVolume(db: Int): Boolean {
            val c = conn ?: return false
            val want = ExclusiveLevel.hwBytes(db)
            return savedVolume.isNotEmpty() && savedVolume.keys.all { setVolume(c, it, want) && getVolume(c, it)?.contentEquals(want) == true }
        }

        private fun prepareHardwareVolume(c: UsbDeviceConnection, raw: ByteArray) {
            if (fuId < 0) error("Bit-perfect: DAC không có Feature Unit ở nhánh phát")
            val chs = UsbClockProbe.volumeChannels(raw, fuId)
            if (!(chs.contains(0) || (chs.contains(1) && chs.contains(2)))) error("Bit-perfect: DAC không chỉnh được âm lượng phần cứng cho cả hai kênh")
            fuIdx = (fuId shl 8) or acNum
            for (ch in chs) savedVolume[ch] = getVolume(c, ch) ?: error("Bit-perfect: không đọc được âm lượng kênh $ch")
            if (!setHardwareVolume(hwDb.value)) error("Bit-perfect: không đặt/đọc lại được ${hwDb.value} dB")
            P22Log.add(ctx, "Bit-perfect: âm lượng phần cứng ${hwDb.value} dB (đã đọc lại), mẫu gửi nguyên (gain 1,0)")
        }
        private val state = UsbSessionState(SystemClock.elapsedRealtime())
        /** Chuyển giai đoạn + ghi log (kèm tổng thời gian im lặng/đang phát). Chuyển bất hợp lệ được ghi lại nhưng không chặn. */
        fun phase(to: UsbSessionState.S) {
            val now = SystemClock.elapsedRealtime(); val from = state.current()
            if (from == to) return
            if (state.to(to, now)) P22Log.add(ctx, "[GIAI ĐOẠN] $from -> $to · im lặng(DAC vẫn nhận gói)=${state.silentMs(now) / 1000} s, đang phát=${state.streamingMs(now) / 1000} s")
            else P22Log.add(ctx, "[GIAI ĐOẠN] BẤT HỢP LỆ $from -> $to (bỏ qua)")
        }
        private val um = ctx.getSystemService(Context.USB_SERVICE) as UsbManager
        private val dev: UsbDevice = pickDevice(um) ?: error("không thấy USB DAC")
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

        /** Chỉ đọc (GET_CUR/GET_RANGE): ghi mức âm lượng phần cứng DAC đang giữ. Không đặt gì. */
        private fun logHardwareVolume(c: UsbDeviceConnection, raw: ByteArray) {
            runCatching {
                if (fuId < 0) return
                val chs = UsbClockProbe.volumeChannels(raw, fuId)
                if (chs.isEmpty()) { P22Log.add(ctx, "Âm lượng phần cứng: Feature Unit $fuId không khai điều khiển volume ở kênh nào"); return }
                val index = (fuId shl 8) or acNum
                for (ch in chs) {
                    val now = ByteArray(2); val n = c.controlTransfer(UsbClockProbe.REQ_TYPE_IN, UsbClockProbe.REQ_CUR, UsbClockProbe.wValueVolume(ch), index, now, 2, 1000)
                    val range = ByteArray(32); val m = c.controlTransfer(UsbClockProbe.REQ_TYPE_IN, 0x02, UsbClockProbe.wValueVolume(ch), index, range, range.size, 1000)
                    P22Log.add(ctx, "Âm lượng phần cứng (chỉ đọc) FU $fuId kênh $ch: hiện tại=${if (n == 2) UsbClockProbe.volumeDb(now, 0) else "không đọc được"} · dải=${UsbClockProbe.volumeRange(range, m)}")
                }
            }
        }

        init {
            P22Log.add(ctx, "=== P2.3 mở phiên: $rate Hz ${bps * 8}-bit stereo, " + (if (bp) "BIT-PERFECT, DAC ${hwDb.value} dB" else "gain ${AudioSettings.usbExclDb} dB (native kẹp <= -15 dB; KHÔNG phải bit-perfect)") + " ===")
            UsbClaimProbe.markRunning(ctx)   // trước khi claim: nếu app bị kill giữa chừng, P2.1 sẽ tự phục hồi
            try {
                phase(UsbSessionState.S.DEVICE_DETECTED)
                val c = um.openDevice(dev) ?: error("openDevice thất bại")
                conn = c
                phase(UsbSessionState.S.USB_PERMISSION_GRANTED)
                val raw = c.rawDescriptors
                val ifs = (0 until dev.interfaceCount).map { dev.getInterface(it) }
                val cfg = UsbAudioConfig.parse(raw) ?: error("không phải USB Audio Class 2")
                val fmt = cfg.alt(bps) ?: error("DAC không có nhánh phát stereo ${bps * 8}-bit dùng được")
                P22Log.add(ctx, "DAC %04x:%04x · interface %d alt %d · endpoint 0x%02x · %s".format(dev.vendorId, dev.productId, fmt.asIf, fmt.alt, fmt.endpoint, if (fmt.fbEndpoint != 0) "bất đồng bộ, phản hồi 0x%02x".format(fmt.fbEndpoint) else "không phản hồi"))
                val ac = ifs.firstOrNull { it.id == cfg.acIf && it.interfaceClass == UsbConstants.USB_CLASS_AUDIO } ?: error("không thấy interface Audio Control")
                val s1 = ifs.firstOrNull { it.id == fmt.asIf && it.alternateSetting == 0 } ?: error("không thấy interface ${fmt.asIf} alt 0")
                val altNum = fmt.alt
                val alt1 = ifs.firstOrNull { it.id == fmt.asIf && it.alternateSetting == altNum } ?: error("không thấy interface ${fmt.asIf} alt $altNum")
                st1 = s1
                phase(UsbSessionState.S.DESCRIPTORS_PARSED)
                val ep = (0 until alt1.endpointCount).map { alt1.getEndpoint(it) }.firstOrNull { it.type == UsbConstants.USB_ENDPOINT_XFER_ISOC && it.direction == UsbConstants.USB_DIR_OUT } ?: error("không thấy endpoint iso OUT ở alt $altNum")
                if (!c.claimInterface(ac, true)) error("claim interface 0 thất bại") else claimed.add(ac)
                if (!c.claimInterface(s1, true)) error("claim interface 1 thất bại") else claimed.add(s1)
                if (!c.setInterface(alt1)) error("setInterface alt $altNum thất bại")
                phase(UsbSessionState.S.INTERFACE_CLAIMED)
                acNum = cfg.acIf
                clk = cfg.clockOf(fmt)
                cfg.selectorPins(clk)?.let { pins ->
                    val pin = getByte(c, 0x0100, UsbClockProbe.wIndex(clk, acNum))   // CUR của clock selector: chân đang chọn, tính từ 1
                    clk = pins.getOrNull(pin - 1) ?: error("không đọc được clock selector")
                }
                if (!cfg.isClockSource(clk)) error("không tìm thấy clock")
                fuId = cfg.featureOf(fmt)
                if (fuId >= 0) { muteIdx = (fuId shl 8) or acNum; prevMute = getByte(c, UsbClockProbe.wValueMute(), muteIdx) }
                prevRate = cur(c)
                P22Log.add(ctx, "Endpoint 0x%02x maxPacket=%d; clock trước=%d Hz; mute trước=%d".format(ep.address, ep.maxPacketSize, prevRate, prevMute))
                logHardwareVolume(c, raw)
                if (prevRate <= 0) error("không đọc được clock hiện tại (không đặt mù)")
                P22Log.add(ctx, "SET_CUR clock $clk=$rate -> ${setRate(c, rate)}")
                val now = cur(c)
                if (now != rate) error("clock không về $rate (đọc lại $now)")
                phase(UsbSessionState.S.CLOCK_CONFIGURED)
                if (prevMute == 1) P22Log.add(ctx, "Đang tắt tiếng -> bỏ tắt tiếng tạm: ${setByte(c, UsbClockProbe.wValueMute(), muteIdx, 0)}")
                if (bp) prepareHardwareVolume(c, raw)   // trước khi mở luồng: không đặt được thì không phát ở chế độ này
                val ringFrames = rate   // 1 s (P2.6: hàng đợi URB 320 ms rút từ ring)
                val r = UsbIsoNative.streamOpen(c.fileDescriptor, ep.address, ep.maxPacketSize, rate, 2, bps, ringFrames, AudioSettings.usbExclDb.toFloat(), bp, fmt.fbEndpoint)
                if (r != "OK") error("streamOpen: $r")
                nativeOpen = true
                try { wl = (ctx.getSystemService(Context.POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "GRAPE2Play:usb-p22").also { it.acquire(6 * 3600_000L) } } catch (e: Exception) { P22Log.add(ctx, "Không giữ được wakelock: ${e.message}") }
                try { val tid = UsbIsoNative.streamTid(); if (tid > 0) { Process.setThreadPriority(tid, Process.THREAD_PRIORITY_URGENT_AUDIO); P22Log.add(ctx, "Luồng USB tid=$tid ưu tiên=${Process.getThreadPriority(tid)}") } } catch (e: Exception) { P22Log.add(ctx, "Không đặt được ưu tiên luồng: ${e.message}") }
                P22Log.add(ctx, "Phiên sẵn sàng (đang GIỮ im lặng tới khi bấm phát)")
                phase(UsbSessionState.S.READY)
                statsRun = true
                Playback.level.exclusiveSession(rate, bps * 8)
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
                            if (++n % (if (n < 600) 30 else 120) == 0) P22Log.add(ctx, "Số liệu giữa phiên: " + UsbIsoNative.streamStats() + " · " + appState(ctx) + " · " + batteryState(ctx))
                        } catch (_: Throwable) {}
                    }
                }, "p22-stats").also { it.isDaemon = true }.start()
            } catch (e: Exception) {
                P22Log.add(ctx, "Mở thất bại: ${e.message} -> dọn dẹp")
                phase(UsbSessionState.S.ERROR)
                close(); throw e
            }
        }

        fun close() {
            statsRun = false
            Playback.level.exclusiveEnded()
            idleHandler.removeCallbacks(idleRelease)
            phase(UsbSessionState.S.STOPPING)
            MediaSessionBridge.setExclusiveVolume(false)
            SilentKeepTrack.stop(ctx)
            VolumeDiag.stop(ctx)
            if (nativeOpen) { P22Log.add(ctx, "Số liệu cuối: " + UsbIsoNative.streamClose()); nativeOpen = false }
            val c = conn
            if (c != null) {
                try { st1?.let { if (claimed.contains(it)) P22Log.add(ctx, "setInterface alt 0 = ${c.setInterface(it)}") } } catch (_: Exception) {}
                try { if (prevRate > 0) P22Log.add(ctx, "Trả clock $prevRate Hz -> ${setRate(c, prevRate)}; đọc lại=${cur(c)}") } catch (_: Exception) {}
                for ((ch, v) in savedVolume) try { P22Log.add(ctx, "Trả âm lượng phần cứng kênh $ch = ${UsbClockProbe.volumeDb(v, 0)}: ${setVolume(c, ch, v)}") } catch (_: Exception) {}
                savedVolume.clear()
                try { if (prevMute == 1) P22Log.add(ctx, "Trả mute=1 -> ${setByte(c, UsbClockProbe.wValueMute(), muteIdx, 1)}") } catch (_: Exception) {}
                for (i in claimed.reversed()) try { c.releaseInterface(i) } catch (_: Exception) {}
                try { c.close() } catch (_: Exception) {}
            }
            conn = null; claimed.clear()
            try { if (wl?.isHeld == true) wl?.release() } catch (_: Exception) {}
            UsbClaimProbe.clearRunning(ctx)
            phase(UsbSessionState.S.RELEASED)
            P22Log.add(ctx, "Đã đóng phiên USB, nhả DAC cho hệ thống")
        }
    }
}
