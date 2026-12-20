package com.grape.play

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack

/**
 * P2.7: đường USB độc quyền ghi thẳng vào DAC nên hệ thống không thấy app đang phát âm thanh -> phím âm lượng cứng khi tắt màn hình/ở app khác
 * không tới MediaSession của app (p26 đo: chỉ chạy khi app sáng). Giữ MỘT AudioTrack toàn số 0 (im lặng tuyệt đối), mono 8 kHz, hướng ra LOA TRONG
 * (không chạm DAC USB) suốt phiên để hệ thống coi app đang phát. Giả thuyết [SUY LUẬN], cần kiểm chứng trên máy thật.
 */
object SilentKeepTrack {
    @Volatile private var track: AudioTrack? = null
    @Volatile private var run = false

    @Synchronized fun start(ctx: Context) {
        if (track != null) return
        try {
            val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val speaker = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
            if (speaker == null) { ExclusiveUsb.note(ctx, "Track im lặng: KHÔNG có loa trong -> bỏ qua"); return }
            val fmt = AudioFormat.Builder().setSampleRate(8000).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()
            val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
            val buf = AudioTrack.getMinBufferSize(8000, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT).coerceAtLeast(4096)
            val t = AudioTrack.Builder().setAudioAttributes(attrs).setAudioFormat(fmt).setBufferSizeInBytes(buf).setTransferMode(AudioTrack.MODE_STREAM).build()
            t.setPreferredDevice(speaker)
            t.play()
            track = t; run = true
            Thread({
                val z = ByteArray(1600)   // 100 ms im lặng
                while (run) { try { if (t.write(z, 0, z.size) < 0) break } catch (_: Throwable) { break } }
            }, "p27-silent").also { it.isDaemon = true }.start()
            ExclusiveUsb.note(ctx, "Track im lặng đang chạy (loa trong, 8 kHz mono, toàn số 0) để hệ thống chuyển phím âm lượng cho app")
        } catch (e: Throwable) {
            ExclusiveUsb.note(ctx, "Track im lặng lỗi: ${e.message}")
            stop(ctx)
        }
    }

    @Synchronized fun stop(ctx: Context) {
        run = false
        val t = track ?: return
        track = null
        try { t.stop() } catch (_: Throwable) {}
        try { t.release() } catch (_: Throwable) {}
        ExclusiveUsb.note(ctx, "Track im lặng đã dừng")
    }
}
