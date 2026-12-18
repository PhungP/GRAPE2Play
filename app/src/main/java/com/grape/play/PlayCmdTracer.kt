package com.grape.play

import android.media.AudioDeviceInfo
import androidx.media3.common.Player

/**
 * Spike S0f: ghi vào KeyEventLog mỗi lần playWhenReady đổi (kèm lý do Media3 và các hàm của app trong stack),
 * và mỗi lần thiết bị âm thanh được thêm/rút (chỉ loại + id, không tên). CHỈ GHI NHẬN, không đổi hành vi phát.
 */
object PlayCmdTracer : Player.Listener {
    private fun reason(r: Int) = when (r) {
        Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST -> "USER_REQUEST"
        Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS -> "AUDIO_FOCUS_LOSS"
        Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY -> "AUDIO_BECOMING_NOISY"
        Player.PLAY_WHEN_READY_CHANGE_REASON_REMOTE -> "REMOTE"
        Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM -> "END_OF_MEDIA_ITEM"
        Player.PLAY_WHEN_READY_CHANGE_REASON_SUPPRESSED_TOO_LONG -> "SUPPRESSED_TOO_LONG"
        else -> "r$r"
    }
    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        try {
            val frames = Throwable().stackTrace.filter { it.className.startsWith("com.grape.play") && !it.className.contains("PlayCmdTracer") }
                .take(5).joinToString(" < ") { it.className.substringAfterLast('.') + "." + it.methodName }
            KeyEventLog.note(android.os.SystemClock.uptimeMillis(), "PWR=$playWhenReady lý do=${reason(reason)} nơi gọi=[${frames.ifEmpty { "(nội bộ Media3)" }}]")
        } catch (_: Throwable) {}
    }
    fun devices(what: String, d: Array<out AudioDeviceInfo>?) {
        try {
            KeyEventLog.note(android.os.SystemClock.uptimeMillis(), "THIẾT BỊ ÂM THANH $what: " + (d?.joinToString { "loại ${it.type} id ${it.id}" } ?: "?") + " phát=" + (if (Playback.playing.value) "có" else "không"))
        } catch (_: Throwable) {}
    }
}
