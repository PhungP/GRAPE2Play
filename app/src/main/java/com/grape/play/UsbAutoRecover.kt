package com.grape.play

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.Handler
import android.os.Looper

/**
 * P2.1: nối việc tự phục hồi DAC vào vòng đời app. Chỉ làm việc khi còn cờ "lần chạy USB trước bị ngắt" (xem UsbClaimProbe.autoRecover);
 * không có cờ thì mọi lần gọi trả về ngay, không chạm vào USB.
 * Kích hoạt: khi app khởi động (sau 2 giây), khi DAC được cắm (sau 1,5 giây cho thiết bị ổn định), khi người dùng cấp quyền USB.
 */
object UsbAutoRecover {
    private var started = false
    private val h = Handler(Looper.getMainLooper())

    fun init(app: Context) {
        if (started) return
        started = true
        val ctx = app.applicationContext
        val rx = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                val why = if (i.action == UsbClaimProbe.ACTION) "cấp quyền USB" else "cắm DAC"
                h.postDelayed({ run(ctx, why) }, 1500)
            }
        }
        val f = IntentFilter().apply { addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED); addAction(UsbClaimProbe.ACTION) }
        if (Build.VERSION.SDK_INT >= 33) ctx.registerReceiver(rx, f, Context.RECEIVER_NOT_EXPORTED) else ctx.registerReceiver(rx, f)
        h.postDelayed({ run(ctx, "khởi động app") }, 2000)
    }

    private fun run(ctx: Context, why: String) { runCatching { UsbClaimProbe.autoRecover(ctx, why) }.onFailure { AppLog.w("UsbRecover", "autoRecover lỗi: ${it.message}") } }
}
