package com.grape.play

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Quy tắc HI-RES (hàm thuần): chỉ độ sâu bit PCM của NGUỒN >= 24. Đây là test logic, không phải test giao diện. */
class HiResTests {
    private fun tr(ext: String, bits: Int, sr: Int = 44100) = Track("/m/a.$ext", "t", "a", "al", "g", 1000, format = ext, sr = sr, bits = bits)

    @Test fun pcm16No() = assertFalse(HiRes.isHiRes("flac", 16))
    @Test fun pcm24Yes() { assertTrue(HiRes.isHiRes("flac", 24)); assertTrue(HiRes.isHiRes("wav", 24)) }
    @Test fun pcm32IntYes() { assertTrue(HiRes.isHiRes("wav", 32, HiRes.Enc.INT)); assertTrue(HiRes.isHiRes("flac", 32)) }
    @Test fun float32OnlyWhenConfirmed() {
        assertFalse(HiRes.isHiRes("wav", 32, HiRes.Enc.FLOAT, floatConfirmed = false))
        assertTrue(HiRes.isHiRes("wav", 32, HiRes.Enc.FLOAT, floatConfirmed = true))
        assertFalse(HiRes.isHiRes("wav", 32))   // encoding không rõ (có thể là float)
    }
    @Test fun above32OnlyWhenIntConfirmed() {
        assertTrue(HiRes.isHiRes("wav", 64, HiRes.Enc.INT))
        assertFalse(HiRes.isHiRes("wav", 64))
        assertFalse(HiRes.isHiRes("wav", 64, HiRes.Enc.FLOAT, true))
        assertFalse(HiRes.isHiRes("wav", 200, HiRes.Enc.INT))
    }
    @Test fun lossyNo() { for (e in listOf("mp3", "aac", "m4a", "ogg", "opus", "oga")) { assertFalse(e, HiRes.isHiRes(e, 24)); assertFalse(e, HiRes.isHiRes(e, 0)) } }
    @Test fun dsdNotPcmRule() { assertFalse(HiRes.isHiRes("dsf", 1)); assertFalse(HiRes.isHiRes("dff", 24)); assertFalse(HiRes.isHiRes("dsf", 32, HiRes.Enc.INT)) }
    @Test fun missingOrInvalidNo() { assertFalse(HiRes.isHiRes("flac", 0)); assertFalse(HiRes.isHiRes("flac", -24)); assertFalse(HiRes.isHiRes("", 24)) }
    @Test fun noInferenceFromSampleRate() { assertFalse(HiRes.forTrack(tr("flac", 16, 192000))); assertFalse(HiRes.forTrack(tr("flac", 0, 96000))) }
    @Test fun noInferenceFromNames() {
        val t = Track("/m/24bit 96kHz HI-RES.flac", "Hi-Res 24-bit", "Hi-Res Audio", "24bit Masters", "g", 1, format = "flac", sr = 96000, bits = 16)
        assertFalse(HiRes.forTrack(t))
    }
    @Test fun resampledOrUpconvertedPlaybackDoesNotCount() {
        // Nguồn 16-bit; mọi thông tin đầu ra (24-bit DAC/DSP/resample) không nằm trong Track/AudioInfo nguồn → không bao giờ thành HI-RES.
        assertFalse(HiRes.forTrack(tr("flac", 16, 44100), AudioInfo(44100, 16, 2, 800)))
    }
    @Test fun infoSourceBitsPreferredOverTag() {
        assertTrue(HiRes.forTrack(tr("flac", 0), AudioInfo(96000, 24, 2, 3000)))
        assertFalse(HiRes.forTrack(tr("flac", 24), AudioInfo(96000, 16, 2, 3000)))
    }
    @Test fun wavFloatFromHeader() {
        assertTrue(HiRes.forTrack(tr("wav", 32), AudioInfo(48000, 32, 2, 3000, AudioInfo.ENC_FLOAT)))
        assertTrue(HiRes.forTrack(tr("wav", 32), AudioInfo(48000, 32, 2, 3000, AudioInfo.ENC_INT)))
        assertFalse(HiRes.forTrack(tr("wav", 32)))
    }
    @Test fun independentOfBitPerfect() {
        // 24-bit chưa xác minh Bit-perfect: vẫn HI-RES; 16-bit Bit-perfect VERIFIED: không HI-RES. bitPerfectShown giữ nguyên.
        assertTrue(HiRes.forTrack(tr("flac", 24)))
        assertFalse(HiRes.forTrack(tr("flac", 16)))
        assertTrue(bitPerfectShown(BitPerfect.Status.VERIFIED)); assertFalse(bitPerfectShown(BitPerfect.Status.NOT_VERIFIED))
    }
    @Test fun phoneOnlyGate() {
        val t = tr("flac", 24)
        assertTrue(hiResShown(tv = false, t = t))
        assertFalse(hiResShown(tv = true, t = t))
        assertFalse(hiResShown(tv = false, t = tr("flac", 16)))
    }
}
