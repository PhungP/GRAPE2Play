package com.grape.play

import java.nio.ByteBuffer

/**
 * P2.2: cổng ghi PCM tới đường USB độc quyền. Tách khỏi JNI để test hợp đồng của [ExclusiveAudioSink] bằng writer giả trên JVM.
 * Khung = frameBytes byte (16-bit stereo = 4). Mọi hàm chạy trên luồng phát của ExoPlayer; không hàm nào được chặn lâu (trừ [requestFlushAndWait], tối đa ~200 ms).
 */
interface IsoWriter {
    /** Ghi tối đa [frames] khung bắt đầu từ vị trí hiện tại của [src] (KHÔNG đổi position của src). Trả số khung được nhận (0 = ring đầy), -1 = lỗi. */
    fun write(src: ByteBuffer, frames: Int): Int
    /** Xả hết dữ liệu chưa phát, đặt vị trí về [baseFrames], chờ luồng phát xác nhận. Trả false nếu quá thời gian. */
    fun requestFlushAndWait(baseFrames: Long): Boolean
    /** Số khung THẬT đã hoàn thành URB (không tính khoảng lặng) kể từ lần flush gần nhất. */
    fun positionFrames(): Long
    /** true = fade-out rồi giữ im lặng (pause); false = fade-in rồi phát tiếp. */
    fun setHold(hold: Boolean)
    /** true khi đang giữ và đã mờ hẳn về im lặng (dùng để flush không gây tiếng tách). */
    fun heldSilent(): Boolean
    /** true = im lặng là chủ ý (hết bài), không tính underrun. */
    fun setExpectSilence(v: Boolean)
    /** "" nếu ổn; khác rỗng = lý do lỗi (rút thiết bị, URB lỗi...). */
    fun error(): String
    fun stats(): String
    /** Dừng luồng và trả số liệu cuối. Không nhả interface USB (việc của phiên chứa nó). */
    fun close(): String
}

/** Writer thật, nói chuyện với libgrapeusb qua [UsbIsoNative]. Chỉ có một phiên toàn cục. */
class NativeIsoWriter(private val frameBytes: Int) : IsoWriter {
    private var scratch: ByteBuffer = ByteBuffer.allocateDirect(64 * 1024)
    override fun write(src: ByteBuffer, frames: Int): Int {
        if (frames <= 0) return 0
        if (src.isDirect) return UsbIsoNative.streamWrite(src, src.position(), frames)
        val bytes = frames * frameBytes
        if (scratch.capacity() < bytes) scratch = ByteBuffer.allocateDirect(bytes)
        scratch.clear()
        val dup = src.duplicate(); dup.limit(dup.position() + bytes); scratch.put(dup); scratch.flip()
        return UsbIsoNative.streamWrite(scratch, 0, frames)
    }
    override fun requestFlushAndWait(baseFrames: Long): Boolean {
        UsbIsoNative.streamRequestFlush(baseFrames)
        val end = System.nanoTime() + 200_000_000L
        while (UsbIsoNative.streamFlushPending()) { if (System.nanoTime() > end) return false; Thread.sleep(1) }
        return true
    }
    override fun positionFrames(): Long = UsbIsoNative.streamPositionFrames()
    override fun setHold(hold: Boolean) = UsbIsoNative.streamHold(hold)
    override fun heldSilent(): Boolean = UsbIsoNative.streamHeldSilent()
    override fun setExpectSilence(v: Boolean) = UsbIsoNative.streamExpectSilence(v)
    override fun error(): String = UsbIsoNative.streamError()
    override fun stats(): String = UsbIsoNative.streamStats()
    override fun close(): String = UsbIsoNative.streamClose()
}
