package com.grape.play

import org.junit.Assert.*
import org.junit.Test

/** Nhận xét phổ tần trên dữ liệu tổng hợp: chứng minh logic tìm tần số cắt/độ dốc; KHÔNG chứng minh độ đúng trên nhạc thật. */
class SpectrumInsightTests {
    private val rows = 512; private val cols = 200
    /** Phổ tổng hợp: -40 dB tới hàng [cutRow], rồi tụt [slope] dB/hàng xuống nền -130. */
    private fun synth(cutRow: Int, slope: Float): FloatArray = FloatArray(cols * rows) { i ->
        val r = i % rows
        if (r <= cutRow) -40f - r * 0.05f else (-40f - cutRow * 0.05f - (r - cutRow) * slope).coerceAtLeast(-130f)
    }

    @Test fun sharpCutoffNear16k_isLowBitrateHint() {
        val sr = 44100; val cut = (16f / 22.05f * rows).toInt()
        val r = SpectrumInsight.analyze(synth(cut, 12f), cols, rows, cols, sr)
        assertEquals(16f, r.cutoffKHz, 0.7f); assertTrue(r.sharp); assertFalse(r.silent)
        assertTrue(r.lines.any { "16 kHz" in it })
    }
    @Test fun sharpCutoffNear20k_isHighBitrateHint() {
        val r = SpectrumInsight.analyze(synth((20f / 22.05f * rows).toInt(), 12f), cols, rows, cols, 44100)
        assertEquals(20f, r.cutoffKHz, 0.7f); assertTrue(r.lines.any { "19–20 kHz" in it })
    }
    @Test fun fullBandwidth_noCutoffWarning() {
        val r = SpectrumInsight.analyze(FloatArray(cols * rows) { -60f }, cols, rows, cols, 44100)
        assertTrue(r.cutoffKHz >= 22f * 0.95f); assertFalse(r.sharp); assertTrue(r.lines[1].startsWith("Không thấy dấu hiệu"))
    }
    @Test fun upsampleHint_only_forHighSampleRate() {
        val hi = SpectrumInsight.analyze(synth((22f / 48f * rows).toInt(), 14f), cols, rows, cols, 96000)
        assertTrue(hi.lines.any { "upsample" in it })
        val lo = SpectrumInsight.analyze(synth((20f / 22.05f * rows).toInt(), 14f), cols, rows, cols, 44100)
        assertFalse(lo.lines.any { "upsample" in it })
    }
    @Test fun silence_andEnglish() {
        val s = SpectrumInsight.analyze(FloatArray(cols * rows) { -140f }, cols, rows, cols, 44100, en = true)
        assertTrue(s.silent); assertTrue(s.lines[0].startsWith("Almost silent"))
        val e = SpectrumInsight.analyze(synth((16f / 22.05f * rows).toInt(), 12f), cols, rows, cols, 44100, en = true)
        assertTrue(e.lines[0].startsWith("Signal reaches"))
    }
    @Test fun partialAnalysis_usesOnlyDoneColumns() {
        val r = SpectrumInsight.analyze(synth(300, 12f), cols, rows, 3, 44100)   // chưa đủ cột có tiếng
        assertTrue(r.silent)
    }
}
