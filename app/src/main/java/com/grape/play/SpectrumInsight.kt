package com.grape.play

import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Nhận xét về phổ tần sau khi phân tích xong (thuần Kotlin, kiểm thử trên JVM): tìm TẦN SỐ CẮT (nơi tín hiệu tụt xuống dưới ngưỡng) và độ dốc,
 * rồi gợi ý nguồn gốc (MP3/AAC bitrate thấp, bitrate cao, upsample…). Chỉ là gợi ý từ hình dạng phổ — KHÔNG phải kết luận chắc chắn và không đo chất lượng nghe.
 */
object SpectrumInsight {
    /** Mức dBFS (phân vị cao theo thời gian) coi là "còn tín hiệu"; dưới đó là nền nhiễu/lượng tử hoá. */
    const val THRESHOLD_DB = -95f
    class Result(val cutoffKHz: Float, val nyquistKHz: Float, val sharp: Boolean, val silent: Boolean, val lines: List<String>)

    /** [db] = db[cột * rows + hàng] (hàng 0 = thấp nhất), [done] = số cột đã tính xong. */
    fun analyze(db: FloatArray, cols: Int, rows: Int, done: Int, sr: Int, en: Boolean = false): Result {
        val nyq = sr / 2000f
        val n = done.coerceIn(0, cols)
        // Cột "có tiếng": trung bình các hàng thấp (≤ 20% Nyquist) đủ lớn — bỏ đoạn im lặng đầu/cuối bài
        val lowRows = max(1, rows / 5)
        val active = ArrayList<Int>()
        for (c in 0 until n) { var s = 0f; for (r in 0 until lowRows) s += db[c * rows + r]; if (s / lowRows > -80f) active += c }
        if (active.size < 8) return Result(0f, nyq, false, true, listOf(if (en) "Almost silent: not enough signal to judge the spectrum." else "Gần như im lặng: chưa đủ tín hiệu để nhận xét phổ."))
        val step = max(1, active.size / 200)
        val sample = ArrayList<Int>(); var i = 0; while (i < active.size) { sample += active[i]; i += step }
        // Mức phân vị 90 theo thời gian của từng hàng, làm mượt 5 hàng
        val lvl = FloatArray(rows) { r -> val v = FloatArray(sample.size) { k -> db[sample[k] * rows + r] }; v.sort(); v[(v.size * 0.9f).toInt().coerceAtMost(v.size - 1)] }
        val sm = FloatArray(rows) { r -> var s = 0f; var k = 0; for (j in r - 2..r + 2) if (j in 0 until rows) { s += lvl[j]; k++ }; s / k }
        var cut = 0; for (r in rows - 1 downTo 0) if (sm[r] >= THRESHOLD_DB) { cut = r; break }
        val cutK = (cut + 1) * nyq / rows
        // Độ dốc: tụt bao nhiêu dB trong ~1 kHz quanh điểm cắt
        val span = max(2, (rows / nyq).roundToInt())
        val before = sm[(cut - span).coerceAtLeast(0)]; val after = sm[(cut + span).coerceAtMost(rows - 1)]
        val drop = before - after
        val sharp = cut < rows - span - 1 && drop >= 25f
        val lines = ArrayList<String>()
        val kk = "%.1f".format(cutK).replace('.', if (en) '.' else ',')
        val nn = "%.1f".format(nyq).replace('.', if (en) '.' else ',')
        lines += if (en) "Signal reaches about $kk kHz (Nyquist $nn kHz)." else "Tín hiệu kéo dài tới khoảng $kk kHz (Nyquist $nn kHz)."
        val full = cutK >= nyq * 0.95f
        lines += when {
            full -> if (en) "No sign of a lossy low-pass cutoff: the spectrum extends close to the top." else "Không thấy dấu hiệu cắt tần của nén lossy: phổ kéo dài gần tới đỉnh."
            sharp && cutK in 15f..16.9f -> if (en) "A steep cutoff near 16 kHz — typical of low-bitrate MP3/AAC (about 128 kbps) converted to a lossless container." else "Đường cắt dốc gần 16 kHz — thường gặp ở MP3/AAC bitrate thấp (khoảng 128 kbps) rồi chuyển sang định dạng lossless."
            sharp && cutK in 17f..20.9f -> if (en) "A steep cutoff near 19–20 kHz — typical of higher-bitrate MP3/AAC (192–320 kbps), or a band-limited master." else "Đường cắt dốc gần 19–20 kHz — thường gặp ở MP3/AAC bitrate cao (192–320 kbps) hoặc bản master bị lọc dải."
            sharp && sr >= 88200 && cutK in 21f..24.9f -> if (en) "The spectrum stops near 22–24 kHz despite the high sample rate — possibly upsampled from 44.1/48 kHz." else "Phổ dừng gần 22–24 kHz dù tần số lấy mẫu cao — có thể được nâng (upsample) từ 44,1/48 kHz."
            sharp -> if (en) "A steep cutoff at about $kk kHz — the signal was probably low-pass filtered." else "Đường cắt dốc ở khoảng $kk kHz — tín hiệu có thể đã bị lọc thông thấp."
            else -> if (en) "The spectrum fades gradually towards the top, which is common for natural music or recording/mastering limits." else "Phổ giảm dần về phía trên — thường gặp ở nhạc tự nhiên hoặc giới hạn của thu âm/master."
        }
        lines += if (en) "A hint from the spectrum shape only, not proof; it does not measure how the track sounds." else "Chỉ là gợi ý từ hình dạng phổ, không phải kết luận chắc chắn và không đo chất lượng nghe."
        return Result(cutK, nyq, sharp, false, lines)
    }
}
