package com.grape.play

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.SystemClock

/**
 * P2.6 (chẩn đoán, KHÔNG đổi hành vi): trong phiên USB độc quyền, ghi log mỗi lần âm lượng HỆ THỐNG đổi (broadcast VOLUME_CHANGED_ACTION) kèm trạng thái
 * app/màn hình. Mục đích: phân biệt "phím cứng tới app qua VolumeProvider" với "phím chỉ đổi âm lượng hệ thống" khi app ở nền/tắt màn hình.
 */
object VolumeDiag {
    private var rcv: BroadcastReceiver? = null
    private var last = 0L

    @Synchronized fun start(ctx: Context) {
        if (rcv != null) return
        val app = ctx.applicationContext
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                val now = SystemClock.elapsedRealtime()
                if (now - last < 300) return
                last = now
                val type = i.getIntExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", -1)
                val v = i.getIntExtra("android.media.EXTRA_VOLUME_STREAM_VALUE", -1)
                val pv = i.getIntExtra("android.media.EXTRA_PREV_VOLUME_STREAM_VALUE", -1)
                ExclusiveUsb.note(app, "Âm lượng HỆ THỐNG đổi: luồng=$type $pv->$v · " + ExclusiveUsb.appState(app))
            }
        }
        try {
            val f = IntentFilter("android.media.VOLUME_CHANGED_ACTION")
            if (Build.VERSION.SDK_INT >= 33) app.registerReceiver(r, f, Context.RECEIVER_EXPORTED) else app.registerReceiver(r, f)
            rcv = r
            ExclusiveUsb.note(app, "Chẩn đoán: đang ghi sự kiện đổi âm lượng hệ thống")
        } catch (e: Throwable) { ExclusiveUsb.note(app, "Chẩn đoán âm lượng hệ thống lỗi: ${e.message}") }
    }

    @Synchronized fun stop(ctx: Context) {
        val r = rcv ?: return
        rcv = null
        try { ctx.applicationContext.unregisterReceiver(r) } catch (_: Throwable) {}
    }
}
