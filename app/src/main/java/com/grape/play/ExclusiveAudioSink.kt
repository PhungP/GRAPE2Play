@file:OptIn(androidx.media3.common.util.UnstableApi::class)
package com.grape.play

import android.media.AudioDeviceInfo
import androidx.media3.common.AudioAttributes
import androidx.media3.common.AuxEffectInfo
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.util.Clock
import androidx.media3.exoplayer.analytics.PlayerId
import androidx.media3.exoplayer.audio.AudioOffloadSupport
import androidx.media3.exoplayer.audio.AudioSink
import java.nio.ByteBuffer

/**
 * P2.2: AudioSink "chọn đường". Mặc định mọi thứ đi qua [fallback] (DefaultAudioSink/AudioTrack) y như trước.
 * Chỉ khi [allowed] cho phép VÀ định dạng là PCM 16-bit stereo 44,1/48 kHz, không đổi tốc độ/skip-silence/tunneling thì PCM đi thẳng
 * tới DAC qua [IsoWriter] (usbfs isochronous). Định dạng khác -> tự dùng AudioTrack cho bài đó (khác thiết kế gốc "dựng lại player": đơn giản hơn, cùng ý nghĩa).
 * Không có resample, không DSP/EQ trên đường độc quyền; gain/fade thực hiện trong lõi native (xem stream_core.h). Chỉ gọi trên luồng phát của ExoPlayer.
 */
class ExclusiveAudioSink(
    private val fallback: AudioSink,
    /** null = cho phép đường độc quyền; khác null = lý do phải dùng AudioTrack (cờ tắt, không có DAC, EQ bật...). Gọi mỗi lần configure. */
    private val allowed: () -> String?,
    /** Mở phiên USB cho tần số và độ sâu bit này (2 = 16-bit, 3 = 24-bit); null = không mở được (đã tự ghi lý do) -> dùng AudioTrack. */
    private val openWriter: (rate: Int, bytesPerSample: Int) -> IsoWriter?,
    private val log: (String) -> Unit = {},
) : AudioSink {
    private class Seg(val startFrame: Long, val startMediaUs: Long)
    private class Target(val rate: Int, val bps: Int, val format: Format, val bufferSize: Int, val outCh: IntArray?)

    private var fb = 4   // byte mỗi khung (stereo: 4 = 16-bit, 6 = 24-bit)
    private var curBps = 0
    private var listener: AudioSink.Listener? = null
    private var writer: IsoWriter? = null
    private var rate = 0
    private var playing = false
    private var written = 0L
    private val segs = ArrayDeque<Seg>()
    private var needSeg = true
    private var inputEnded = false
    private var pending: Target? = null
    private var tunneling = false
    private var lastFormat: Format? = null
    private var lastReason = ""

    private val excl get() = writer != null

    // ---- chọn đường ----
    private fun choose(f: Format): Int {
        val why = when {
            f.pcmEncoding != C.ENCODING_PCM_16BIT && f.pcmEncoding != C.ENCODING_PCM_24BIT -> "mã hoá ${f.pcmEncoding} (P2.3 chỉ 16/24-bit)"
            f.channelCount != 2 -> "${f.channelCount} kênh (chỉ stereo)"
            f.sampleRate != 44100 && f.sampleRate != 48000 && f.sampleRate != 96000 -> "${f.sampleRate} Hz (P2.3 chỉ 44,1/48/96 kHz)"
            tunneling -> "tunneling"
            fallback.playbackParameters.speed != 1f || fallback.playbackParameters.pitch != 1f -> "tốc độ/cao độ khác 1.0"
            fallback.skipSilenceEnabled -> "bỏ qua khoảng lặng đang bật"
            else -> allowed()
        }
        if (why != null) { if (why != lastReason) { lastReason = why; log("AudioTrack: $why") }; return 0 }
        lastReason = ""
        return f.sampleRate
    }

    private fun closeWriter() {
        val w = writer ?: return
        writer = null
        try { log("Đóng phiên USB: " + w.close()) } catch (e: Exception) { log("Đóng phiên USB lỗi: ${e.message}") }
        written = 0; segs.clear(); needSeg = true; inputEnded = false; curBps = 0
    }

    private fun apply(t: Target) {
        lastFormat = t.format
        if (t.rate == 0) {
            val was = excl
            closeWriter()
            fallback.configure(t.format, t.bufferSize, t.outCh)
            if (was && playing) fallback.play()
            return
        }
        closeWriter()
        fallback.reset()   // nhả AudioTrack trước khi lấy DAC
        val w = try { openWriter(t.rate, t.bps) } catch (e: Exception) { log("Mở phiên USB lỗi: ${e.message}"); null }
        if (w == null) { log("Không mở được phiên USB độc quyền -> AudioTrack"); fallback.configure(t.format, t.bufferSize, t.outCh); if (playing) fallback.play(); return }
        writer = w; rate = t.rate; curBps = t.bps; fb = 2 * t.bps; written = 0; segs.clear(); needSeg = true; inputEnded = false
        w.setHold(!playing)
        log("Phát qua USB độc quyền: ${t.rate} Hz ${t.bps * 8}-bit stereo")
    }

    private fun hasPendingActive(): Boolean = if (excl) written > (writer?.positionFrames() ?: 0L) else fallback.hasPendingData()

    // ---- cấu hình ----
    override fun setListener(listener: AudioSink.Listener) { this.listener = listener; fallback.setListener(listener) }
    override fun setPlayerId(playerId: PlayerId?) { fallback.setPlayerId(playerId) }
    override fun setClock(clock: Clock) { fallback.setClock(clock) }
    override fun supportsFormat(format: Format): Boolean = fallback.supportsFormat(format)
    override fun getFormatSupport(format: Format): Int = fallback.getFormatSupport(format)
    override fun getFormatOffloadSupport(format: Format): AudioOffloadSupport = fallback.getFormatOffloadSupport(format)

    @Throws(AudioSink.ConfigurationException::class)
    override fun configure(inputFormat: Format, specifiedBufferSize: Int, outputChannels: IntArray?) {
        val t = Target(choose(inputFormat), if (inputFormat.pcmEncoding == C.ENCODING_PCM_24BIT) 3 else 2, inputFormat, specifiedBufferSize, outputChannels)
        lastFormat = inputFormat
        val cur = if (excl) rate else 0
        if (t.rate == 0 && cur == 0) { pending = null; fallback.configure(inputFormat, specifiedBufferSize, outputChannels); return }   // cùng AudioTrack: để DefaultAudioSink tự lo
        if (t.rate != 0 && t.rate == cur && t.bps == curBps) { pending = null; return }                                                                     // cùng phiên USB: giữ nguyên (liền mạch)
        if (hasPendingActive()) pending = t else { pending = null; apply(t) }   // đổi đường/tần số: đợi phát nốt dữ liệu cũ (xem handleBuffer)
    }

    override fun getCurrentPositionUs(sourceEnded: Boolean): Long {
        val w = writer ?: return fallback.getCurrentPositionUs(sourceEnded)
        if (segs.isEmpty()) return AudioSink.CURRENT_POSITION_NOT_SET
        val played = minOf(w.positionFrames(), written)
        while (segs.size > 1 && played >= segs[1].startFrame) segs.removeFirst()
        val s = segs.first()
        return s.startMediaUs + maxOf(0L, played - s.startFrame) * 1_000_000L / rate
    }

    override fun play() { playing = true; val w = writer; if (w != null) { w.setHold(false); ExclusiveUsb.notePlaying(true) } else fallback.play() }
    override fun pause() { playing = false; val w = writer; if (w != null) { w.setHold(true); ExclusiveUsb.notePlaying(false) } else fallback.pause() }
    override fun handleDiscontinuity() { if (excl) needSeg = true else fallback.handleDiscontinuity() }

    @Throws(AudioSink.InitializationException::class, AudioSink.WriteException::class)
    override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
        pending?.let { p ->
            if (playing && hasPendingActive()) return false   // đang phát nốt dữ liệu cũ
            pending = null; apply(p)
        }
        val w = writer ?: return fallback.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
        val err = w.error()
        if (err.isNotEmpty()) { log("Phiên USB lỗi: $err"); val e = AudioSink.WriteException(-1, lastFormat ?: Format.Builder().build(), false); listener?.onAudioSinkError(e); throw e }
        if (!buffer.hasRemaining()) return true
        if (inputEnded) { inputEnded = false; w.setExpectSilence(false) }
        val n = w.write(buffer, buffer.remaining() / fb)
        if (n < 0) { val e = AudioSink.WriteException(-2, lastFormat ?: Format.Builder().build(), false); listener?.onAudioSinkError(e); throw e }
        if (n > 0) {
            if (needSeg) { segs.addLast(Seg(written, presentationTimeUs)); needSeg = false }
            written += n
            buffer.position(buffer.position() + n * fb)
        }
        if (buffer.remaining() in 1 until fb) buffer.position(buffer.limit())   // lẻ byte (không đủ một khung): bỏ
        return !buffer.hasRemaining()
    }

    @Throws(AudioSink.WriteException::class)
    override fun playToEndOfStream() { val w = writer; if (w != null) { inputEnded = true; w.setExpectSilence(true) } else fallback.playToEndOfStream() }
    override fun isEnded(): Boolean { val w = writer ?: return fallback.isEnded(); return inputEnded && w.positionFrames() >= written }
    override fun hasPendingData(): Boolean = pending != null || hasPendingActive()

    override fun setPlaybackParameters(playbackParameters: PlaybackParameters) { fallback.playbackParameters = playbackParameters }
    override fun getPlaybackParameters(): PlaybackParameters = fallback.playbackParameters
    override fun setSkipSilenceEnabled(skipSilenceEnabled: Boolean) { fallback.skipSilenceEnabled = skipSilenceEnabled }
    override fun getSkipSilenceEnabled(): Boolean = fallback.skipSilenceEnabled
    override fun setAudioAttributes(audioAttributes: AudioAttributes) { fallback.setAudioAttributes(audioAttributes) }
    override fun getAudioAttributes(): AudioAttributes? = fallback.audioAttributes
    override fun setAudioSessionId(audioSessionId: Int) { fallback.setAudioSessionId(audioSessionId) }
    override fun setAuxEffectInfo(auxEffectInfo: AuxEffectInfo) { fallback.setAuxEffectInfo(auxEffectInfo) }
    override fun setPreferredDevice(audioDeviceInfo: AudioDeviceInfo?) { fallback.setPreferredDevice(audioDeviceInfo) }
    override fun setOutputStreamOffsetUs(outputStreamOffsetUs: Long) { fallback.setOutputStreamOffsetUs(outputStreamOffsetUs) }
    override fun enableTunnelingV21() { tunneling = true; fallback.enableTunnelingV21() }
    override fun disableTunneling() { tunneling = false; fallback.disableTunneling() }
    override fun setOffloadMode(offloadMode: Int) { fallback.setOffloadMode(offloadMode) }
    override fun setOffloadDelayPadding(delayInFrames: Int, paddingInFrames: Int) { fallback.setOffloadDelayPadding(delayInFrames, paddingInFrames) }
    override fun setVolume(volume: Float) { fallback.setVolume(volume) }   // đường độc quyền: mức do gain cố định trong native quyết định (P2.4 sẽ làm phím âm lượng)

    override fun flush() {
        val w = writer
        if (w != null) {
            // Seek/flush mượt: làm mờ dần tới im lặng (hold) rồi mới xoá ring, tránh tiếng "tách" khi cắt ngang sóng.
            w.setHold(true)
            val end = System.nanoTime() + 120_000_000L
            while (!w.heldSilent() && System.nanoTime() < end) { try { Thread.sleep(2) } catch (_: InterruptedException) { break } }
            if (!w.requestFlushAndWait(0)) log("Flush USB quá thời gian chờ")
            w.setHold(!playing)
            written = 0; segs.clear(); needSeg = true; inputEnded = false; w.setExpectSilence(false)
        } else fallback.flush()
        pending?.let { pending = null; apply(it) }   // giống DefaultAudioSink: flush áp cấu hình đang chờ
    }

    override fun reset() { closeWriter(); fallback.reset(); playing = false; pending = null }
    override fun release() { closeWriter(); fallback.release(); playing = false; pending = null }
}
