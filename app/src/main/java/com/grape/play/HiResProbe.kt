package com.grape.play

import android.content.Context
import android.content.Intent
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.os.Build
import androidx.core.content.FileProvider
import androidx.media3.common.C
import java.io.File

/**
 * Spike S4 (CHỈ ĐỌC): thu bằng chứng về định dạng Hi-Res tới DAC, không chạm vào luồng âm thanh/decoder/DSP/đầu ra.
 * Hai lớp bằng chứng:
 *  - App quan sát: định dạng file + PCM vào AudioSink (Playback.sinkFmt) — KHÔNG phải AudioTrack/DAC thật.
 *  - /proc/asound/card*\/pcm*p/sub*\/hw_params: định dạng ALSA thật tại DAC USB. Android 12 có thể chặn app thường đọc: khi đó ghi rõ lỗi, KHÔNG đoán.
 * Kết luận luôn trung tính: không bao giờ tự ghi "bit-perfect".
 */
object HiResProbe {
    private fun encName(e: Int) = when (e) {
        AudioFormat.ENCODING_PCM_16BIT -> "PCM16"; AudioFormat.ENCODING_PCM_24BIT_PACKED -> "PCM24"
        AudioFormat.ENCODING_PCM_32BIT -> "PCM32"; AudioFormat.ENCODING_PCM_FLOAT -> "FLOAT"; else -> "enc$e"
    }
    private fun sinkEncName(e: Int) = when (e) {
        C.ENCODING_PCM_16BIT -> "16bit"; C.ENCODING_PCM_24BIT -> "24bit"; C.ENCODING_PCM_32BIT -> "32bit"; C.ENCODING_PCM_FLOAT -> "float32"; else -> "enc$e"
    }
    private fun readProc(path: String): String? = runCatching { File(path).readText() }.getOrElse { "LỖI ${it.javaClass.simpleName}: ${it.message}" }

    fun dump(ctx: Context): String {
        val sb = StringBuilder()
        fun l(s: String = "") { sb.append(s).append('\n') }
        l("GRAPE2Play – chẩn đoán Hi-Res (S4, chỉ đọc)")
        l("Android ${Build.VERSION.SDK_INT} · ${Build.MANUFACTURER} ${Build.MODEL}")
        l()
        val q = runCatching { Playback.queue.value }.getOrDefault(emptyList()); val idx = runCatching { Playback.index.value }.getOrDefault(0)
        val t = q.getOrNull(idx); val info = runCatching { Playback.info.value }.getOrNull()
        l("== FILE ĐANG PHÁT (app đọc từ thẻ/đầu dò) ==")
        if (t == null) l("Không có bài nào đang chọn.") else l("định dạng=${t.ext} · tần số=${info?.sampleRate ?: t.sr} · bit=${info?.bits ?: t.bits} · kênh=${info?.channels ?: t.ch}")
        l("đang phát=${runCatching { Playback.playing.value }.getOrDefault(false)}")
        val s = runCatching { Playback.sinkFmt.value }.getOrNull()
        l()
        l("== PCM VÀO AUDIOSINK (app quan sát; KHÔNG phải AudioTrack/DAC) ==")
        l(if (s == null) "Chưa có (chưa phát bài nào từ khi mở app)." else "${s.sampleRate} Hz · ${s.channels}ch · ${sinkEncName(s.encoding)}")
        l("cài đặt Hi-Res (yêu cầu đầu ra float)=${AudioSettings.hires} · EQ/DSP phẳng=${runCatching { DspParams.isFlat() }.getOrNull()}")
        l()
        l("== MIXER ANDROID (Android báo) ==")
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        l("PROPERTY_OUTPUT_SAMPLE_RATE=${am.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)} · FRAMES_PER_BUFFER=${am.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER)}")
        l("native output rate (STREAM_MUSIC)=${runCatching { android.media.AudioTrack.getNativeOutputSampleRate(AudioManager.STREAM_MUSIC) }.getOrNull()} · volumeFixed=${am.isVolumeFixed}")
        l()
        l("== THIẾT BỊ ĐẦU RA (khả năng thiết bị công bố, KHÔNG phải định dạng đang chạy) ==")
        val sel = runCatching { AudioSettings.current(ctx) }.getOrNull()
        l("thiết bị người dùng chọn=${sel?.productName ?: "mặc định hệ thống"}")
        for (d in am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
            l("- id ${d.id} loại ${d.type} \"${d.productName}\" rate=${d.sampleRates.sorted().joinToString(",").ifEmpty { "không công bố" }} enc=${d.encodings.joinToString(",") { encName(it) }.ifEmpty { "không công bố" }} kênh=${d.channelCounts.joinToString(",").ifEmpty { "không công bố" }}")
        }
        l()
        l("== ALSA THẬT TẠI DAC USB (/proc/asound) ==")
        l("cards: " + (readProc("/proc/asound/cards")?.trim() ?: "null"))
        var anyHw: HwParams? = null; var anyRead = false
        for (c in 0..7) for (p in 0..1) {
            val path = "/proc/asound/card$c/pcm${p}p/sub0/hw_params"
            if (!File("/proc/asound/card$c").exists()) continue
            val txt = readProc(path)
            val hw = HwParams.parse(txt)
            l("card$c pcm${p}p: " + (if (txt == null) "không có" else if (txt.startsWith("LỖI")) txt else if (hw != null) "ĐANG MỞ → $hw" else "đóng/không rõ (${txt.trim().take(40)})"))
            if (txt != null && !txt.startsWith("LỖI")) anyRead = true
            if (hw != null) anyHw = hw
        }
        l()
        l("== SO SÁNH (chỉ nêu sự kiện đo được) ==")
        if (anyHw == null) l("Không đọc được định dạng ALSA đang mở. " + (if (anyRead) "Đọc được file nhưng luồng đóng — hãy bấm nút này KHI ĐANG PHÁT." else "Có thể Android chặn đọc (thường với app thường) hoặc không có DAC USB.") + " ⇒ KHÔNG xác minh được định dạng tới DAC.")
        else {
            l("ALSA: $anyHw")
            l(anyHw.compareRate(s?.sampleRate ?: 0))
            val srcBits = info?.bits ?: t?.bits ?: 0
            if (srcBits > 0 && anyHw.validBits() in 1 until srcBits) l("bit ALSA ${anyHw.validBits()} < bit file $srcBits: có giảm độ sâu bit.")
        }
        l("Lưu ý: tệp này KHÔNG kết luận bit-perfect. Khớp tần số/bit chưa chứng minh dữ liệu giống từng mẫu (mixer có thể đổi âm lượng/trộn).")
        return sb.toString()
    }

    fun share(ctx: Context): String = try {
        val f = File(File(ctx.cacheDir, "logs").apply { mkdirs() }, "GRAPE2Play-hires-S4.txt")
        f.writeText(dump(ctx))
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", f)
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(send, "Chẩn đoán Hi-Res").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        "Đã xuất chẩn đoán Hi-Res."
    } catch (e: Exception) { "Không xuất được: ${e.message}" }
}
