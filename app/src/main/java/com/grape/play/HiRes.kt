package com.grape.play

/**
 * Phân loại nhãn HI-RES — hàm thuần, KHÔNG đọc thiết bị/DAC/DSP/decoder, không phân tích file.
 * Quy tắc sản phẩm: độ sâu bit PCM CỦA NGUỒN >= 24.
 *  - PCM 16-bit: không. 24-bit: có. 32-bit số nguyên: có.
 *  - 32-bit float: chỉ khi metadata nguồn xác nhận là float ([Enc.FLOAT] + [floatConfirmed]); encoding không rõ ở định dạng có thể là float (WAV): không.
 *  - Trên 32-bit: chỉ khi [Enc.INT] được xác nhận.
 *  - Lossy (MP3/AAC/OGG/Opus/…): không. DSD: không áp dụng quy tắc PCM. Thiếu/không hợp lệ: không.
 *  - Không suy từ sample rate, tên file, album/nghệ sĩ; không dùng bit-depth đầu ra (DAC, DSP, resample, decoder).
 * Nhãn chỉ là phân loại thông số nguồn, không chứng minh chất lượng bản thu gốc.
 */
object HiRes {
    enum class Enc { UNKNOWN, INT, FLOAT }

    private val LOSSLESS_PCM = setOf("flac", "wav", "alac", "aif", "aiff")
    /** Định dạng mà encoding luôn là số nguyên theo đặc tả (FLAC/AIFF/ALAC không có float). */
    private val ALWAYS_INT = setOf("flac", "alac", "aif", "aiff")

    /**
     * [ext] đuôi/định dạng file; [sourceBits] độ sâu bit ghi trong file nguồn (0 = chưa biết);
     * [enc] encoding nguồn nếu biết; [floatConfirmed] metadata nguồn xác nhận rõ ràng là float 32-bit thật.
     */
    fun isHiRes(ext: String, sourceBits: Int, enc: Enc = Enc.UNKNOWN, floatConfirmed: Boolean = false): Boolean {
        val e = ext.lowercase()
        if (e !in LOSSLESS_PCM) return false          // lossy, DSD, không rõ: không
        if (sourceBits < 24 || sourceBits > 64) return false  // thiếu / 16-bit / 1-bit / vô lý
        val encoding = if (enc == Enc.UNKNOWN && e in ALWAYS_INT) Enc.INT else enc
        return when (encoding) {
            Enc.INT -> true
            Enc.FLOAT -> sourceBits == 32 && floatConfirmed   // float chỉ 32-bit/64-bit; ở đây chỉ chấp nhận 32 khi nguồn xác nhận
            Enc.UNKNOWN -> sourceBits == 24                  // 24-bit chỉ có thể là số nguyên; 32+ không rõ int/float → không
        }
    }

    /** Dùng độ sâu bit NGUỒN: [AudioInfo] (đọc từ header file bởi Probe) ưu tiên, rồi [Track.bits] (thẻ file). */
    fun forTrack(t: Track, info: AudioInfo? = null): Boolean {
        val b = info?.bits?.takeIf { it > 0 } ?: t.bits
        val enc = when (info?.enc) { AudioInfo.ENC_INT -> Enc.INT; AudioInfo.ENC_FLOAT -> Enc.FLOAT; else -> Enc.UNKNOWN }
        return isHiRes(t.ext, b, enc, floatConfirmed = info?.enc == AudioInfo.ENC_FLOAT)
    }
}
