package com.grape.play

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.FileProvider
import java.io.File

/**
 * Spike S1 (nhánh thử nghiệm, KHÔNG vào bản phát hành): claim interface của DAC rồi NHẢ, và quan sát Android có khôi phục đầu ra USB không.
 * KHÔNG gửi dữ liệu âm thanh (không iso, không SET_CUR). KHÔNG claim interface HID. Có thể làm tạm mất tiếng USB; rút/cắm lại DAC là cách dự phòng.
 * Ghi nhật ký ra file sau MỖI bước (phòng khi tiến trình bị hệ thống dừng giữa chừng).
 */
object UsbClaimProbe {
    internal const val ACTION = "com.grape.play.USB_S1_PERMISSION"
    private const val WATCH_MS = 15_000L
    @Volatile private var running = false
    internal val busy: Boolean get() = running
    @Volatile internal var lastRecoverOk = false
    private var autoAttempts = 0
    private var autoAsked = false

    /** Lịch sử các lần bấm (kể cả bị từ chối), ghi nối tiếp, kèm giờ thật. Chỉ để chẩn đoán. */
    private fun attempt(ctx: Context, s3: Boolean, what: String): String {
        if (s3) try {
            val f = File(File(ctx.cacheDir, "logs").apply { mkdirs() }, "GRAPE2Play-usb-s3-attempts.txt")
            val t = java.text.SimpleDateFormat("MM-dd HH:mm:ss", java.util.Locale.US).format(java.util.Date())
            f.appendText("$t $what\n")
            if (f.length() > 20_000) f.writeText(f.readText().takeLast(10_000))
        } catch (_: Exception) {}
        return what
    }

    /** Trả về thông báo ngay; phần còn lại chạy nền, xong thì mở chia sẻ file. */
    fun start(ctx: Context, tone: Boolean = false, s3: Boolean = false, s4: Boolean = false, onMsg: (String) -> Unit): String {
        if (running) return attempt(ctx, s3, "TỪ CHỐI: S1 đang chạy, chờ xong.")
        val um = ctx.getSystemService(Context.USB_SERVICE) as UsbManager
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (am.isMusicActive) return attempt(ctx, s3, "TỪ CHỐI: Đang có nhạc phát. Hãy dừng nhạc rồi bấm lại.")
        val dev = um.deviceList.values.firstOrNull { d -> (0 until d.interfaceCount).any { d.getInterface(it).interfaceClass == UsbConstants.USB_CLASS_AUDIO } }
            ?: return attempt(ctx, s3, "TỪ CHỐI: Không thấy thiết bị USB Audio nào đang cắm.")
        if (!um.hasPermission(dev)) {
            val pi = PendingIntent.getBroadcast(ctx, 0, Intent(ACTION).setPackage(ctx.packageName), PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            um.requestPermission(dev, pi)
            return attempt(ctx, s3, "TỪ CHỐI: Hãy cấp quyền USB trong hộp thoại, rồi bấm lại.")
        }
        running = true
        attempt(ctx, s3, if (s4) "BẮT ĐẦU chạy S4 (24-bit/96 kHz)" else "BẮT ĐẦU chạy S3")
        val app = ctx.applicationContext
        if (s3) try { flagFile(app).writeText("S3 đang chạy; nếu cờ này còn sau khi app mở lại thì S3 đã bị ngắt đột ngột\n") } catch (_: Exception) {}
        Thread({
            val result = try { execute(app, um, am, dev, tone, s3, s4) } catch (e: Throwable) { "S1 lỗi ngoài dự kiến: ${e.javaClass.simpleName}: ${e.message}" }
            if (s3) try { flagFile(app).delete() } catch (_: Exception) {}
            running = false
            attempt(app, s3, "KẾT THÚC: " + result.take(120))
            Handler(Looper.getMainLooper()).post { onMsg(result) }
        }, "usb-s1").start()
        return if (s4) "S4 đang chạy (60 giây, 24-bit/96 kHz, bíp 0,3 s mỗi 3 s). Làm đúng kịch bản bạn định thử (màn hình sáng/tắt/máy bận). Bấm DỪNG S3 nếu cần." else if (s3) "S3 đang chạy (khoảng 5 phút, bíp 0,3 s mỗi 3 s). Giữ màn hình sáng và app ở trước. Bấm DỪNG S3 nếu cần." else "S1 đang chạy (khoảng 20 giây). KHÔNG rút DAC, chờ thông báo xong."
    }

    private class Log(val file: File) {
        val t0 = SystemClock.elapsedRealtime()
        val sb = StringBuilder()
        @Synchronized fun add(s: String) {
            val dt = (SystemClock.elapsedRealtime() - t0) / 1000.0
            sb.append(String.format(java.util.Locale.US, "+%.3fs %s\n", dt, s))
            try { file.writeText(sb.toString()) } catch (_: Exception) {}
        }
    }

    private fun flagFile(ctx: Context) = File(File(ctx.cacheDir, "logs").apply { mkdirs() }, "s3-running.flag")

    /** P2.2: đánh dấu/bỏ đánh dấu "đang chạy USB" để P2.1 tự phục hồi được nếu app bị kill giữa chừng khi phát nhạc. */
    internal fun markRunning(ctx: Context) { try { flagFile(ctx).writeText("p22") } catch (_: Exception) {} }
    internal fun clearRunning(ctx: Context) { try { flagFile(ctx).delete() } catch (_: Exception) {} }

    /** Cờ còn tồn tại khi không có S3 nào đang chạy = lần S3 trước bị ngắt đột ngột (kill app, máy tắt...). */
    fun s3Interrupted(ctx: Context): Boolean = !running && flagFile(ctx).exists()

    /** S3c: phục hồi DAC sau khi S3 bị ngắt (không gửi âm thanh). Chạy nền, trả thông báo ngay. */
    fun recover(ctx: Context, onMsg: (String) -> Unit): String {
        if (running) return attempt(ctx, true, "TỪ CHỐI (phục hồi): đang có S1/S3 chạy.")
        val um = ctx.getSystemService(Context.USB_SERVICE) as UsbManager
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (am.isMusicActive) return attempt(ctx, true, "TỪ CHỐI (phục hồi): đang có nhạc phát. Hãy dừng nhạc rồi bấm lại.")
        val dev = um.deviceList.values.firstOrNull { d -> (0 until d.interfaceCount).any { d.getInterface(it).interfaceClass == UsbConstants.USB_CLASS_AUDIO } }
            ?: return attempt(ctx, true, "TỪ CHỐI (phục hồi): không thấy thiết bị USB Audio nào đang cắm.")
        if (!um.hasPermission(dev)) {
            val pi = PendingIntent.getBroadcast(ctx, 0, Intent(ACTION).setPackage(ctx.packageName), PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            um.requestPermission(dev, pi)
            return attempt(ctx, true, "TỪ CHỐI (phục hồi): hãy cấp quyền USB trong hộp thoại, rồi bấm lại.")
        }
        running = true
        attempt(ctx, true, "BẮT ĐẦU phục hồi S3c")
        val app = ctx.applicationContext
        Thread({
            val result = try { executeRecover(app, um, am, dev) } catch (e: Throwable) { "Phục hồi lỗi ngoài dự kiến: ${e.javaClass.simpleName}: ${e.message}" }
            running = false
            attempt(app, true, "KẾT THÚC phục hồi: " + result.take(120))
            Handler(Looper.getMainLooper()).post { onMsg(result) }
        }, "usb-s3c").start()
        return "Đang phục hồi DAC (vài giây). Đừng rút DAC. Xong thì phát nhạc thường và báo có tiếng không."
    }

    /**
     * P2.1: tự phục hồi lúc khởi động app hoặc khi DAC được cắm lại, nếu lần chạy USB trước bị ngắt (cờ còn). Không đụng gì khi không có cờ
     * (người dùng thường không bao giờ bị ảnh hưởng). Trả mô tả hành động để ghi log; chạy nền.
     */
    fun autoRecover(ctx: Context, why: String): String {
        val app = ctx.applicationContext
        val um = app.getSystemService(Context.USB_SERVICE) as UsbManager
        val am = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val flag = flagFile(app).exists()
        val dev = um.deviceList.values.firstOrNull { d -> (0 until d.interfaceCount).any { d.getInterface(it).interfaceClass == UsbConstants.USB_CLASS_AUDIO } }
        val act = UsbRecoveryPolicy.decide(flag, running || ExclusiveUsb.isActive(), dev != null, dev != null && um.hasPermission(dev), am.isMusicActive, autoAsked, autoAttempts)
        if (act == UsbRecoveryPolicy.Action.NONE && !flag) return "không có gì để phục hồi"
        attempt(app, true, "AUTO ($why): cờ=$flag, DAC=${dev != null}, quyền=${dev != null && um.hasPermission(dev)}, nhạc=${am.isMusicActive}, lần thử=$autoAttempts → $act")
        when (act) {
            UsbRecoveryPolicy.Action.ASK_PERMISSION -> {
                autoAsked = true
                val pi = PendingIntent.getBroadcast(app, 0, Intent(ACTION).setPackage(app.packageName), PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                um.requestPermission(dev!!, pi)
            }
            UsbRecoveryPolicy.Action.RUN -> {
                autoAttempts++
                running = true
                attempt(app, true, "BẮT ĐẦU phục hồi tự động (lần $autoAttempts)")
                Thread({
                    val result = try { executeRecover(app, um, am, dev!!, auto = true) } catch (e: Throwable) { "Phục hồi tự động lỗi: ${e.javaClass.simpleName}: ${e.message}" }
                    running = false
                    attempt(app, true, "KẾT THÚC phục hồi tự động: ok=$lastRecoverOk · " + result.take(100))
                    AppLog.i("UsbRecover", "Phục hồi DAC tự động: ok=$lastRecoverOk")
                }, "usb-auto-recover").start()
            }
            else -> {}
        }
        return act.name
    }

    private fun executeRecover(ctx: Context, um: UsbManager, am: AudioManager, dev: UsbDevice, auto: Boolean = false): String {
        var ok = false; lastRecoverOk = false
        val log = Log(File(File(ctx.cacheDir, "logs").apply { mkdirs() }, "GRAPE2Play-usb-s3c.txt"))
        log.add("GRAPE2Play – ${if (auto) "P2.1 TỰ ĐỘNG" else "S3c"} phục hồi DAC sau khi lần chạy USB trước bị ngắt (KHÔNG gửi âm thanh): claim 0/1, đọc alt hiện tại, về alt 0, đặt clock 48000 nếu khác, nhả")
        log.add("Cờ S3 chạy dở: ${flagFile(ctx).exists()}")
        log.add("Trước: đầu ra USB = ${usbOut(am)}; isMusicActive=${am.isMusicActive}")
        val conn = um.openDevice(dev) ?: run { log.add("openDevice thất bại. Dừng."); return "openDevice thất bại" }
        val claimed = ArrayList<UsbInterface>()
        try {
            val raw = conn.rawDescriptors
            val ifs = (0 until dev.interfaceCount).map { dev.getInterface(it) }
            val ac = ifs.firstOrNull { it.id == 0 && it.interfaceClass == UsbConstants.USB_CLASS_AUDIO }
            val st1 = ifs.firstOrNull { it.interfaceClass == UsbConstants.USB_CLASS_AUDIO && it.interfaceSubclass == 2 && it.id == 1 && it.alternateSetting == 0 }
            if (ac == null || st1 == null) { log.add("Không thấy interface 0/1 như mong đợi. Dừng."); return "layout interface lạ" }
            log.add("Không đụng interface HID (3).")
            if (conn.claimInterface(ac, false)) claimed.add(ac) else if (conn.claimInterface(ac, true)) claimed.add(ac)
            log.add("claim interface 0 = ${claimed.contains(ac)}")
            if (conn.claimInterface(st1, false)) claimed.add(st1) else if (conn.claimInterface(st1, true)) claimed.add(st1)
            log.add("claim interface 1 = ${claimed.contains(st1)}")
            fun altNow(): Int { val b = ByteArray(1); val r = conn.controlTransfer(0x81, 0x0A, 0, 1, b, 1, 1000); return if (r == 1) b[0].toInt() and 255 else -1 }
            log.add("GET_INTERFACE(1) trước = ${altNow()} (alt đang chọn; -1 = không đọc được)")
            val ids = UsbClockProbe.findClocks(raw)
            if (claimed.contains(ac) && ids.size >= 2) {
                val acNum = ids[0]; val clk = ids[1]; val idx = UsbClockProbe.wIndex(clk, acNum)
                fun cur(): Int { val b = ByteArray(4); val r = conn.controlTransfer(UsbClockProbe.REQ_TYPE_IN, UsbClockProbe.REQ_CUR, UsbClockProbe.wValue(), idx, b, 4, 1000)
                    return if (r == 4) (b[0].toInt() and 255) or ((b[1].toInt() and 255) shl 8) or ((b[2].toInt() and 255) shl 16) or ((b[3].toInt() and 255) shl 24) else -1 }
                fun getByte(wValue: Int, wIndex: Int): Int { val b = ByteArray(1); val r = conn.controlTransfer(UsbClockProbe.REQ_TYPE_IN, UsbClockProbe.REQ_CUR, wValue, wIndex, b, 1, 1000); return if (r == 1) b[0].toInt() and 255 else -1 }
                val fu = UsbClockProbe.featureUnits(raw).let { l -> l.firstOrNull { it[1] == 1 } ?: l.firstOrNull() }
                if (fu != null) log.add("Feature unit ${fu[0]} MUTE = ${getByte(UsbClockProbe.wValueMute(), (fu[0] shl 8) or acNum)}")
                log.add("Clock $clk trước: ${cur()} Hz; CLOCK_VALID=${getByte(UsbClockProbe.wValueClockValid(), idx)}")
                if (claimed.contains(st1)) { val sw = conn.setInterface(st1); ok = sw; log.add("setInterface(1, alt 0) = $sw"); log.add("GET_INTERFACE(1) sau = ${altNow()}") }
                val before = cur()
                if (before != 48000) {
                    val b = byteArrayOf(48000.toByte(), (48000 shr 8).toByte(), 0, 0)
                    log.add("SET_CUR clock $clk = 48000 → kết quả ${conn.controlTransfer(0x21, UsbClockProbe.REQ_CUR, UsbClockProbe.wValue(), idx, b, 4, 1000)}; GET_CUR=${cur()}")
                    ok = ok && cur() == 48000
                } else log.add("Clock đã là 48000 Hz → không đặt.")
            } else log.add("Không claim được interface 0 hoặc không có clock → bỏ bước clock.")
        } finally {
            for (i in claimed.reversed()) log.add("releaseInterface(${i.id}) = ${conn.releaseInterface(i)}")
            conn.close()
            log.add("Đã close kết nối.")
        }
        SystemClock.sleep(if (auto) 500 else 2500)
        log.add("Sau: đầu ra USB = ${usbOut(am)}; UsbManager còn thấy thiết bị: ${um.deviceList.values.any { it.deviceName == dev.deviceName }}")
        // P2.1: chỉ xoá cờ khi thật sự đã về alt 0 và clock 48000; nếu không, giữ cờ để lần sau/nút tay thử lại.
        if (ok || !auto) { try { flagFile(ctx).delete() } catch (_: Exception) {} } else log.add("CHƯA xác nhận phục hồi → giữ cờ để thử lại.")
        lastRecoverOk = ok
        log.add("Xong. Hãy phát nhạc thường và báo có tiếng không; nếu vẫn câm thì rút/cắm DAC và báo lại.")
        return "Phục hồi xong. Hãy phát nhạc thường: có tiếng không? Nếu vẫn câm, rút/cắm DAC rồi thử lại, và bấm GỬI LOG."
    }

    private fun logName(tone: Boolean, s3: Boolean, s4: Boolean = false) = if (s4) "GRAPE2Play-usb-s4.txt" else if (s3) "GRAPE2Play-usb-s3.txt" else if (tone) "GRAPE2Play-usb-s2.txt" else "GRAPE2Play-usb-s1.txt"

    /** S3: xin dừng sớm (dừng sau bíp hiện tại). */
    fun stop() { if (UsbIsoNative.available) UsbIsoNative.cancel() }

    /** Chia sẻ nhật ký S3 gần nhất + lịch sử các lần bấm; đầu file ghi giờ sửa cuối của log để biết có phải log mới không. */
    fun shareLastS3(ctx: Context): String {
        val dir = File(ctx.cacheDir, "logs")
        val f = File(dir, logName(true, true))
        val att = File(dir, "GRAPE2Play-usb-s3-attempts.txt")
        if (!f.exists() && !att.exists()) return "Chưa có nhật ký S3 và chưa có lần bấm nào được ghi."
        val fmt = java.text.SimpleDateFormat("MM-dd HH:mm:ss", java.util.Locale.US)
        val now = fmt.format(java.util.Date())
        val head = if (f.exists()) "Log S3 sửa lần cuối: ${fmt.format(java.util.Date(f.lastModified()))}, ${f.length()} byte (bây giờ: $now)" else "Chưa có file log S3 (bây giờ: $now)"
        val out = File(dir, "GRAPE2Play-usb-s3-share.txt")
        out.writeText("== $head ==\n== Lịch sử các lần bấm S3 (giờ thật) ==\n" + (if (att.exists()) att.readText() else "(trống)\n") + "== Nội dung log S3 ==\n" + (if (f.exists()) f.readText() else "(không có)\n") + File(dir, "GRAPE2Play-usb-s4.txt").let { c -> if (c.exists()) "== Log S4 (sửa lần cuối ${fmt.format(java.util.Date(c.lastModified()))}) ==\n" + c.readText() else "" } + File(dir, "GRAPE2Play-usb-s3c.txt").let { c -> if (c.exists()) "== Log phục hồi S3c (sửa lần cuối ${fmt.format(java.util.Date(c.lastModified()))}) ==\n" + c.readText() else "" } + File(dir, "GRAPE2Play-usb-p22.txt").let { c -> if (c.exists()) "== Log P2.2 phát nhạc độc quyền (sửa lần cuối ${fmt.format(java.util.Date(c.lastModified()))}) ==\n" + c.readText() else "" })
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", out)
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(send, "USB S3").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return head
    }

    private fun usbOut(am: AudioManager): String =
        am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .filter { it.type == AudioDeviceInfo.TYPE_USB_DEVICE || it.type == AudioDeviceInfo.TYPE_USB_HEADSET || it.type == AudioDeviceInfo.TYPE_USB_ACCESSORY }
            .joinToString { "loại ${it.type} id ${it.id}" }.ifEmpty { "(không có đầu ra USB)" }

    private fun execute(ctx: Context, um: UsbManager, am: AudioManager, dev: UsbDevice, tone: Boolean, s3: Boolean, s4: Boolean = false): String {
        val file = File(File(ctx.cacheDir, "logs").apply { mkdirs() }, logName(tone, s3, s4))
        val log = Log(file)
        log.add(if (s4) "GRAPE2Play – S4: chuỗi bíp 440 Hz 0,3 s mỗi 3 s trong 60 s, 24-bit/96 kHz (alt 2), -20 dBFS, ưu tiên luồng âm thanh + wakelock một phần; đo trễ/underrun" else if (s3) "GRAPE2Play – S3 chạy lâu: chuỗi bíp 440 Hz 0,3 s mỗi 3 s trong tối đa 300 s (16-bit/44,1 kHz, -20 dBFS); thử rút cắm / kill app" else if (tone) "GRAPE2Play – S2c âm thử 440 Hz qua isochronous (16-bit/44,1 kHz, -20 dBFS, 3 s; đọc mute + clock hợp lệ)" else "GRAPE2Play – S1 claim/nhả (không gửi âm thanh)")
        log.add("Trước khi bắt đầu: đầu ra USB = ${usbOut(am)}; isMusicActive=${am.isMusicActive}")
        val cb = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(d: Array<out AudioDeviceInfo>) { log.add("AudioDeviceCallback THÊM: " + d.joinToString { "loại ${it.type} id ${it.id} out=${it.isSink}" }) }
            override fun onAudioDevicesRemoved(d: Array<out AudioDeviceInfo>) { log.add("AudioDeviceCallback RÚT: " + d.joinToString { "loại ${it.type} id ${it.id} out=${it.isSink}" }) }
        }
        am.registerAudioDeviceCallback(cb, Handler(Looper.getMainLooper()))
        val conn: UsbDeviceConnection? = um.openDevice(dev)
        val claimed = ArrayList<UsbInterface>()
        var raw: ByteArray? = null
        try {
            if (conn == null) { log.add("openDevice thất bại. Dừng."); am.unregisterAudioDeviceCallback(cb); return finish(ctx, file, log, "openDevice thất bại") }
            raw = conn.rawDescriptors
            log.add("openDevice OK, descriptor ${raw.size} byte")
            val ifs = (0 until dev.interfaceCount).map { dev.getInterface(it) }
            val ac = ifs.firstOrNull { it.id == 0 && it.interfaceClass == UsbConstants.USB_CLASS_AUDIO }
            val st1 = ifs.firstOrNull { it.interfaceClass == UsbConstants.USB_CLASS_AUDIO && it.interfaceSubclass == 2 && it.id == 1 && it.alternateSetting == 0 }
            val st1alt1 = ifs.firstOrNull { it.id == 1 && it.alternateSetting == 1 }
            val st1alt2 = ifs.firstOrNull { it.id == 1 && it.alternateSetting == 2 }
            if (ac == null || st1 == null || st1alt1 == null || (s4 && st1alt2 == null)) { log.add("Không tìm thấy interface 0/1 như mong đợi (ac=$ac st1=$st1 alt1=$st1alt1). Dừng."); am.unregisterAudioDeviceCallback(cb); return finish(ctx, file, log, "layout interface lạ") }
            log.add("Không đụng interface HID (3).")

            // A. Audio Control: thử không ép, rồi ép.
            log.add("claimInterface(0, force=false) = ${conn.claimInterface(ac, false).also { if (it) claimed.add(ac) }}")
            if (!claimed.contains(ac)) log.add("claimInterface(0, force=true) = ${conn.claimInterface(ac, true).also { if (it) claimed.add(ac) }}")
            log.add("Đầu ra USB sau claim interface 0: ${usbOut(am)}")

            // B. Đọc clock (chỉ đọc) khi đã claim interface 0 — nội dung S0.5 còn thiếu.
            if (claimed.contains(ac)) {
                val r = UsbDescriptorDump.clockProbe(conn, raw, dev.deviceName, "Đọc clock SAU claim interface 0 (chỉ đọc)")
                r.trim().lines().forEach { log.add(it) }
            } else log.add("Không claim được interface 0 → bỏ đọc clock.")

            // C. Streaming interface 1, chọn alt 1 (16-bit), rồi về alt 0.
            log.add("claimInterface(1, force=false) = ${conn.claimInterface(st1, false).also { if (it) claimed.add(st1) }}")
            if (!claimed.contains(st1)) log.add("claimInterface(1, force=true) = ${conn.claimInterface(st1, true).also { if (it) claimed.add(st1) }}")
            if (claimed.contains(st1)) {
                val useAlt = if (s4) st1alt2!! else st1alt1
                log.add("setInterface(1, alt ${useAlt.alternateSetting} = ${if (s4) "24-bit" else "16-bit"}) = ${conn.setInterface(useAlt)}")
                if (tone) toneStep(ctx, conn, raw, ac, useAlt, claimed.contains(ac), log, s3, s4) else SystemClock.sleep(500)
                log.add("setInterface(1, alt 0) = ${conn.setInterface(st1)}")
            } else log.add("Không claim được interface 1 → bỏ chọn alt.")
            log.add("Đầu ra USB sau claim interface 1: ${usbOut(am)}")
        } finally {
            // D. Nhả mọi thứ đã claim, đóng kết nối.
            if (conn != null) {
                for (i in claimed.reversed()) log.add("releaseInterface(${i.id}) = ${conn.releaseInterface(i)}")
                conn.close()
                log.add("Đã close kết nối. Bắt đầu quan sát khôi phục tối đa ${WATCH_MS / 1000}s…")
            }
        }
        // E. Quan sát: Android có đưa đầu ra USB trở lại không.
        val start = SystemClock.elapsedRealtime()
        var restoredAt = -1L
        var lastSeen = ""
        while (SystemClock.elapsedRealtime() - start < WATCH_MS) {
            val now = usbOut(am)
            if (now != lastSeen) { log.add("Đầu ra USB: $now"); lastSeen = now }
            if (!now.startsWith("(không") && SystemClock.elapsedRealtime() - start >= 2000) { restoredAt = SystemClock.elapsedRealtime() - start; break }
            SystemClock.sleep(250)
        }
        am.unregisterAudioDeviceCallback(cb)
        val still = um.deviceList.values.any { it.vendorId == dev.vendorId && it.productId == dev.productId }
        log.add("UsbManager còn thấy thiết bị: $still")
        val verdict = if (restoredAt >= 0) "Đầu ra USB còn/được khôi phục (còn thấy sau ${restoredAt} ms quan sát; vòng quan sát chờ tối thiểu 2 s)." else "Đầu ra USB KHÔNG trở lại sau ${WATCH_MS / 1000}s: cần rút/cắm DAC."
        return finish(ctx, file, log, verdict)
    }

    /** S2: đặt clock 44100 Hz, gửi âm thử bằng native, rồi trả clock về giá trị cũ. Luôn trả lại clock dù lỗi. */
    private fun toneStep(ctx: Context, conn: UsbDeviceConnection, raw: ByteArray, ac: UsbInterface, alt1: UsbInterface, acClaimed: Boolean, log: Log, s3: Boolean = false, s4: Boolean = false) {
        val rate = if (s4) 96000 else 44100
        log.add("Lưu ý: âm lượng hệ thống KHÔNG ảnh hưởng đường này (đi thẳng tới DAC); mức do biên độ -20 dBFS (mức kẹp cứng) quyết định.")
        if (!UsbIsoNative.available) { log.add("Không nạp được thư viện native (libgrapeusb) → bỏ S2."); return }
        val ids = UsbClockProbe.findClocks(raw)
        if (!acClaimed || ids.size < 2) { log.add("Không claim được interface 0 hoặc không có clock → bỏ S2."); return }
        val acNum = ids[0]; val clk = ids[1]   // giả định: clock đầu tiên là clock phát (clock 9 trên CX31993; S1 cho thấy dải tới 384 kHz)
        val idx = UsbClockProbe.wIndex(clk, acNum)
        val ep = (0 until alt1.endpointCount).map { alt1.getEndpoint(it) }.firstOrNull { it.type == UsbConstants.USB_ENDPOINT_XFER_ISOC && it.direction == UsbConstants.USB_DIR_OUT }
        if (ep == null) { log.add("Không thấy endpoint isochronous OUT ở alt 1 → bỏ S2."); return }
        log.add("Endpoint 0x%02x maxPacket=%d interval=%d".format(ep.address, ep.maxPacketSize, ep.interval))
        fun cur(): Int { val b = ByteArray(4); val r = conn.controlTransfer(UsbClockProbe.REQ_TYPE_IN, UsbClockProbe.REQ_CUR, UsbClockProbe.wValue(), idx, b, 4, 1000)
            return if (r == 4) (b[0].toInt() and 255) or ((b[1].toInt() and 255) shl 8) or ((b[2].toInt() and 255) shl 16) or ((b[3].toInt() and 255) shl 24) else -1 }
        fun setRate(hz: Int): Int { val b = byteArrayOf(hz.toByte(), (hz shr 8).toByte(), (hz shr 16).toByte(), (hz shr 24).toByte())
            return conn.controlTransfer(0x21, UsbClockProbe.REQ_CUR, UsbClockProbe.wValue(), idx, b, 4, 1000) }
        // S2b: chẩn đoán "không có tiếng". Đọc mute của Feature Unit nhánh phát và độ hợp lệ của clock; nếu đang tắt tiếng thì bỏ tắt tiếng và TRẢ LẠI sau.
        fun getByte(wValue: Int, wIndex: Int): Int { val b = ByteArray(1); val r = conn.controlTransfer(UsbClockProbe.REQ_TYPE_IN, UsbClockProbe.REQ_CUR, wValue, wIndex, b, 1, 1000); return if (r == 1) b[0].toInt() and 255 else -1 }
        fun setByte(wValue: Int, wIndex: Int, v: Int): Int = conn.controlTransfer(0x21, UsbClockProbe.REQ_CUR, wValue, wIndex, byteArrayOf(v.toByte()), 1, 1000)
        val fus = UsbClockProbe.featureUnits(raw)
        log.add("Feature unit (id,nguồn): " + fus.joinToString { "(${it[0]},${it[1]})" })
        val fuPlay = fus.firstOrNull { it[1] == 1 } ?: fus.firstOrNull()   // giả định: nhánh phát lấy nguồn từ terminal 1 (USB streaming)
        var muteIdx = -1; var prevMute = -1
        if (fuPlay != null) {
            muteIdx = (fuPlay[0] shl 8) or acNum
            prevMute = getByte(UsbClockProbe.wValueMute(), muteIdx)
            log.add("Feature unit ${fuPlay[0]} MUTE hiện tại = $prevMute (1 = đang tắt tiếng, -1 = không đọc được)")
        }
        log.add("Clock $clk CLOCK_VALID = ${getByte(UsbClockProbe.wValueClockValid(), idx)} (1 = hợp lệ, -1 = không đọc được)")
        val prev = cur()
        log.add("Clock $clk trước khi đặt: $prev Hz")
        if (prev <= 0) { log.add("Không đọc được clock hiện tại → bỏ S2 (không đặt mù)."); return }
        try {
            log.add("SET_CUR clock $clk = $rate → kết quả ${setRate(rate)}")
            val now = cur()
            log.add("GET_CUR sau khi đặt: $now Hz")
            if (now != rate) { log.add("Clock không về $rate → KHÔNG gửi âm thử (tránh lệch cao độ/tần số)."); return }
            log.add("Clock $clk CLOCK_VALID sau khi đặt $rate = ${getByte(UsbClockProbe.wValueClockValid(), idx)}")
            if (prevMute == 1) log.add("Đang tắt tiếng → bỏ tắt tiếng tạm thời (SET_CUR mute=0 → ${setByte(UsbClockProbe.wValueMute(), muteIdx, 0)}; đọc lại=${getByte(UsbClockProbe.wValueMute(), muteIdx)})")
            val fd = conn.fileDescriptor
            log.add("Gửi âm thử (fd hợp lệ=${fd >= 0})…")
            if (s3) {
                // Luồng giám sát: ghi tiến độ vào file mỗi 10 s (còn lại sau khi app bị kill) và ghi lúc rút cáp.
                val watching = java.util.concurrent.atomic.AtomicBoolean(true)
                val mon = Thread({ while (watching.get()) { SystemClock.sleep(10_000); if (watching.get()) log.add("Tiến độ: " + UsbIsoNative.progress()) } }, "usb-s3-mon")
                mon.isDaemon = true; mon.start()
                var wl: android.os.PowerManager.WakeLock? = null
                if (s4) try {
                    wl = (ctx.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager).newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "GRAPE2Play:usb-s4")
                    wl.acquire(120_000L)
                    android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO)
                    log.add("S4: đã giữ wakelock một phần (tối đa 120 s) và đặt ưu tiên luồng = ${android.os.Process.getThreadPriority(android.os.Process.myTid())} (URGENT_AUDIO=-19)")
                } catch (e: Exception) { log.add("S4: không đặt được wakelock/ưu tiên: ${e.javaClass.simpleName}: ${e.message}") }
                try {
                    val r = if (s4) UsbIsoNative.runTone(fd, ep.address, ep.maxPacketSize, 96000, 2, 3, 60.0f, -20.0f, 3000, 300)
                            else UsbIsoNative.runTone(fd, ep.address, ep.maxPacketSize, 44100, 2, 2, 300.0f, -20.0f, 3000, 300)
                    r.trim().lines().forEach { log.add(it) }
                } finally { watching.set(false); log.add("Tiến độ cuối: " + UsbIsoNative.progress()); try { if (wl?.isHeld == true) wl.release() } catch (_: Exception) {} }
            } else UsbIsoNative.runTone(fd, ep.address, ep.maxPacketSize, 44100, 2, 2, 3.0f, -20.0f, 0, 0).trim().lines().forEach { log.add(it) }
        } finally {
            if (prevMute == 1) log.add("Trả mute về 1 → ${setByte(UsbClockProbe.wValueMute(), muteIdx, 1)}; đọc lại=${getByte(UsbClockProbe.wValueMute(), muteIdx)}")
            log.add("Trả clock $clk về $prev Hz → kết quả ${setRate(prev)}; GET_CUR=${cur()}")
        }
    }

    private fun finish(ctx: Context, file: File, log: Log, verdict: String): String {
        log.add("KẾT LUẬN S1: $verdict")
        Handler(Looper.getMainLooper()).post {
            try {
                val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", file)
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                ctx.startActivity(Intent.createChooser(send, "USB S1").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Exception) {}
        }
        return "S1 xong: $verdict"
    }
}
