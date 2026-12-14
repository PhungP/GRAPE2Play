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
                try { sb.append("\n").append(UsbDescParser.summarize(c.rawDescriptors)) } finally { c.close() }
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
}
