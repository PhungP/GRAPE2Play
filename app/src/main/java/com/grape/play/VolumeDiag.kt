package com.grape.play

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.Build
import android.os.SystemClock

/**
 * P2.6 chẩn đoán + P2.9 (p29): ở nền/tắt màn hình phím âm lượng cứng chỉ đổi âm lượng HỆ THỐNG (luồng nhạc), không tới VolumeProvider (đo ở p28).
 * Âm lượng hệ thống không tác dụng lên đường USB độc quyền, nên trong phiên: đặt âm lượng nhạc hệ thống về mức giữa, mỗi lần hệ thống báo đổi
 * thì đổi mức nghe ±2 dB (stepLevel) rồi đặt lại mức giữa. Đóng phiên thì trả đúng âm lượng cũ. Mức cũ được lưu để khôi phục nếu app bị giết giữa phiên.
 * Phím khi app đang mở vẫn do MainActivity.onKeyDown xử lý (không đổi âm lượng hệ thống).
 */
object VolumeDiag {
    private const val PREF = "p29_sysvol"
    private const val KEY = "orig"
    private var rcv: BroadcastReceiver? = null
    private var lastLog = 0L
    private var lastSet = 0L
    private var mid = 0
    private var orig = -1

    @Synchronized fun start(ctx: Context) {
        if (rcv != null) return
        val app = ctx.applicationContext
        val am = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val sp = app.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        val stale = sp.getInt(KEY, -1)   // >= 0: lần trước app bị giết giữa phiên, giá trị cũ thật của người dùng
        val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        orig = if (stale >= 0) stale else cur
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        mid = SystemVolumePark.park(orig, max)   // đỗ đúng mức cũ khi được: không cần trả lại (kể cả khi rút DAC)
        if (SystemVolumePark.needsRestore(orig, max)) sp.edit().putInt(KEY, orig).commit() else sp.edit().remove(KEY).commit()
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                if (i.getIntExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", -1) != AudioManager.STREAM_MUSIC) return
                val v = i.getIntExtra("android.media.EXTRA_VOLUME_STREAM_VALUE", -1)
                val pv = i.getIntExtra("android.media.EXTRA_PREV_VOLUME_STREAM_VALUE", -1)
                val now = SystemClock.elapsedRealtime()
                if (v == mid && now - lastSet < 400) return   // tiếng vọng của chính lần đặt về mức giữa
                if (v < 0 || pv < 0 || v == pv) return
                synchronized(this@VolumeDiag) {
                    if (rcv == null) return
                    val n = ExclusiveUsb.stepLevel(app, if (v > pv) 2 else -2, "âm lượng hệ thống $pv->$v")
                    if (now - lastLog > 300) { lastLog = now; ExclusiveUsb.note(app, "Phím âm lượng nền -> mức nghe $n dB · " + ExclusiveUsb.appState(app)) }
                    try { lastSet = now; am.setStreamVolume(AudioManager.STREAM_MUSIC, mid, 0) } catch (_: Throwable) {}
                }
            }
        }
        try {
            val f = IntentFilter("android.media.VOLUME_CHANGED_ACTION")
            if (Build.VERSION.SDK_INT >= 33) app.registerReceiver(r, f, Context.RECEIVER_EXPORTED) else app.registerReceiver(r, f)
            rcv = r
            lastSet = SystemClock.elapsedRealtime()
            try { am.setStreamVolume(AudioManager.STREAM_MUSIC, mid, 0) } catch (_: Throwable) {}
            ExclusiveUsb.note(app, "P2.9: phím âm lượng nền -> mức nghe. Âm lượng hệ thống cũ=$orig, đỗ=$mid (${if (SystemVolumePark.needsRestore(orig, max)) "sẽ trả lại khi đóng phiên" else "không cần trả lại"})")
        } catch (e: Throwable) { ExclusiveUsb.note(app, "P2.9 lỗi đăng ký nhận âm lượng hệ thống: ${e.message}"); sp.edit().remove(KEY).commit() }
    }

    @Synchronized fun stop(ctx: Context) {
        val r = rcv ?: return
        rcv = null
        val app = ctx.applicationContext
        try { app.unregisterReceiver(r) } catch (_: Throwable) {}
        var done = true
        try {
            val am = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            if (orig >= 0 && mid == orig) ExclusiveUsb.note(app, "P2.9: âm lượng hệ thống đã được đỗ đúng mức cũ $orig, không cần trả lại")
            // Âm lượng hệ thống tính theo từng thiết bị ra: chỉ trả lại khi vẫn đang ở mức đỗ do mình đặt (nếu đã đổi sang loa/Bluetooth thì không đụng, giữ lại để trả lần sau).
            else if (orig >= 0 && cur == mid) { am.setStreamVolume(AudioManager.STREAM_MUSIC, orig, 0); ExclusiveUsb.note(app, "P2.9: đã trả âm lượng hệ thống về $orig") }
            else if (orig >= 0) { done = false; ExclusiveUsb.note(app, "P2.9: CHƯA trả âm lượng hệ thống về $orig (đang $cur, khác mức đỗ $mid; có thể đã đổi thiết bị ra), giữ lại để trả lần sau") }
        } catch (_: Throwable) {}
        if (done) app.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().remove(KEY).commit()
        orig = -1
    }
}
