package com.grape.play

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbManager
import androidx.core.content.FileProvider
import java.io.File

/**
 * Spike S0 (nhánh thử nghiệm, KHÔNG vào bản phát hành): đọc descriptor USB của thiết bị USB Audio đang cắm.
 * CHỈ openDevice + getRawDescriptors + close. KHÔNG claimInterface, KHÔNG gửi dữ liệu, không đổi đường phát.
 */
object UsbDescriptorDump {
    private const val ACTION = "com.grape.play.USB_DESC_PERMISSION"

    /** Trả về thông báo cho người dùng. Lần đầu có thể hiện hộp thoại cấp quyền USB: cấp rồi bấm lại. */
    fun run(ctx: Context): String = try {
        val um = ctx.getSystemService(Context.USB_SERVICE) as UsbManager
        val audio = um.deviceList.values.filter { dev -> (0 until dev.interfaceCount).any { dev.getInterface(it).interfaceClass == UsbConstants.USB_CLASS_AUDIO } }
        if (audio.isEmpty()) "Không thấy thiết bị USB Audio nào đang cắm."
        else {
            val sb = StringBuilder("GRAPE2Play – USB descriptor dump (S0 + S0c InputDevice, chỉ đọc)\n")
            var asked = false
            for (dev in audio) {
                if (!um.hasPermission(dev)) {
                    val pi = PendingIntent.getBroadcast(ctx, 0, Intent(ACTION).setPackage(ctx.packageName), PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                    um.requestPermission(dev, pi); asked = true; continue
                }
                val c = um.openDevice(dev)
                if (c == null) { sb.append("openDevice thất bại.\n"); continue }
                try { val raw = c.rawDescriptors; sb.append("\n").append(UsbDescParser.summarize(raw)); sb.append(clockProbe(c, raw, dev.deviceName)) } finally { c.close() }
            }
            if (asked && sb.length < 60) "Hãy cấp quyền USB trong hộp thoại, rồi bấm lại."
            else {
                sb.append(InputDeviceProbe.summarize(audio.map { it.vendorId to it.productId }))
                val f = File(File(ctx.cacheDir, "logs").apply { mkdirs() }, "GRAPE2Play-usb-descriptor.txt")
                f.writeText(sb.toString())
                val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", f)
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                ctx.startActivity(Intent.createChooser(send, "USB descriptor").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                "Đã xuất descriptor (${audio.size} thiết bị)."
            }
        }
    } catch (e: Exception) { "Không đọc được descriptor: ${e.message}" }

    /** S0.5: CHỈ ĐỌC. Không claimInterface. Có thể bị từ chối (EBUSY) khi driver hệ thống đang giữ interface: đó cũng là kết quả cần ghi. */
    internal fun clockProbe(c: android.hardware.usb.UsbDeviceConnection, raw: ByteArray, devName: String, title: String = "S0.5 (chỉ đọc, không claim)"): String {
        val sb = StringBuilder("\n").append(title).append("\n")
        sb.append("Tốc độ bus (sysfs): ").append(busSpeed(devName)).append("\n")
        val ids = UsbClockProbe.findClocks(raw)
        if (ids.isEmpty()) return sb.append("Không có clock UAC2 để đọc.\n").toString()
        val ac = ids[0]
        for (i in 1 until ids.size) {
            val id = ids[i]
            val idx = UsbClockProbe.wIndex(id, ac)
            val head = ByteArray(2)
            val r0 = c.controlTransfer(UsbClockProbe.REQ_TYPE_IN, UsbClockProbe.REQ_RANGE, UsbClockProbe.wValue(), idx, head, 2, 1000)
            sb.append("Clock ").append(id).append(": GET_RANGE(2 byte) kết quả=").append(r0)
            if (r0 == 2) {
                val n = UsbClockProbe.rangeCount(head)
                if (n in 1..64) {
                    val full = ByteArray(2 + 12 * n)
                    val r1 = c.controlTransfer(UsbClockProbe.REQ_TYPE_IN, UsbClockProbe.REQ_RANGE, UsbClockProbe.wValue(), idx, full, full.size, 1000)
                    sb.append(", GET_RANGE(đủ)=").append(r1).append(" -> ").append(if (r1 == full.size) UsbClockProbe.summarizeRange(full) else "không đọc đủ")
                } else sb.append(" -> số subrange bất thường: ").append(n)
            } else sb.append(" (âm = bị từ chối/lỗi, thường do interface đang bị driver hệ thống giữ)")
            sb.append("\n")
            val cur = ByteArray(4)
            val r2 = c.controlTransfer(UsbClockProbe.REQ_TYPE_IN, UsbClockProbe.REQ_CUR, UsbClockProbe.wValue(), idx, cur, 4, 1000)
            sb.append("Clock ").append(id).append(": GET_CUR kết quả=").append(r2).append(if (r2 == 4) " -> " + UsbClockProbe.summarizeCur(cur) else "").append("\n")
        }
        return sb.toString()
    }

    private fun busSpeed(devName: String): String = try {
        val m = Regex("/dev/bus/usb/(\\d+)/(\\d+)").find(devName) 
        if (m == null) "không rõ tên thiết bị" else {
        val bus = m.groupValues[1].toInt(); val dev = m.groupValues[2].toInt()
        val root = File("/sys/bus/usb/devices")
        val hit = root.listFiles()?.firstOrNull { d -> File(d, "busnum").readTextOrNull()?.trim()?.toIntOrNull() == bus && File(d, "devnum").readTextOrNull()?.trim()?.toIntOrNull() == dev }
        val sp = hit?.let { File(it, "speed").readTextOrNull()?.trim() }
        if (sp != null) "$sp Mbit/s" else "không đọc được (sysfs không cho phép hoặc không khớp)"
        }
    } catch (e: Exception) { "không đọc được (${e.javaClass.simpleName})" }

    private fun File.readTextOrNull(): String? = try { readText() } catch (e: Exception) { null }
}
