package com.grape.play

import android.view.InputDevice
import android.view.KeyEvent

/** Spike S0d: ghi phím media/âm lượng vào KeyEventLog. Chỉ đọc thuộc tính sự kiện; không đổi xử lý phím. */
object KeyEventLogHook {
    private fun interesting(k: Int) = when (k) {
        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE,
        KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_MEDIA_PREVIOUS, KeyEvent.KEYCODE_HEADSETHOOK,
        KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE -> true
        else -> false
    }
    fun log(origin: String, ev: KeyEvent?) {
        if (ev == null || !interesting(ev.keyCode)) return
        try {
            val d = ev.device ?: InputDevice.getDevice(ev.deviceId)
            KeyEventLog.record(android.os.SystemClock.uptimeMillis(), origin, ev.deviceId, d?.vendorId ?: 0, d?.productId ?: 0,
                KeyEvent.keyCodeToString(ev.keyCode).removePrefix("KEYCODE_"), ev.action, ev.repeatCount, Playback.playing.value)
        } catch (_: Throwable) {}
    }
}
