package com.grape.play

/** Spike S2: cầu nối JNI tới libgrapeusb (isochronous OUT bằng usbfs). Chỉ dùng trong nhánh thử nghiệm. */
object UsbIsoNative {
    val available: Boolean = try { System.loadLibrary("grapeusb"); true } catch (_: UnsatisfiedLinkError) { false }

    /** Gửi âm sin 440 Hz trên fd của UsbDeviceConnection. Trả về nhật ký nhiều dòng. Biên độ bị kẹp ở -20 dBFS trong mã native; periodMs>0 = chuỗi bíp (tối đa 330 s). */
    @JvmStatic external fun runTone(fd: Int, endpoint: Int, maxPacket: Int, rate: Int, channels: Int, bytesPerSample: Int, seconds: Float, ampDb: Float, periodMs: Int, beepMs: Int): String

    /** S3: xin dừng sớm (chuỗi bíp dừng sau bíp hiện tại). */
    @JvmStatic external fun cancel()

    /** S3: số liệu tiến độ từ luồng đang chạy (đọc được từ luồng khác). */
    @JvmStatic external fun progress(): String

    // ---- P2.2: phiên phát liên tục (nhạc thật). Xem usb_stream.cpp. ----
    /** "OK" hoặc lý do lỗi. Bắt đầu ở trạng thái GIỮ (im lặng). gainDb bị kẹp <= -20 trong mã native. */
    @JvmStatic external fun streamSetGain(db: Float)
    @JvmStatic external fun streamSetBitPerfect(on: Boolean, db: Float)
    @JvmStatic external fun streamBitPerfect(): Boolean
    @JvmStatic external fun streamStallCount(): Int
    @JvmStatic external fun streamLastStallMs(): Int
    @JvmStatic external fun streamUnderrunEvents(): Int
    @JvmStatic external fun streamOpen(fd: Int, endpoint: Int, maxPacket: Int, rate: Int, channels: Int, bytesPerSample: Int, ringFrames: Int, gainDb: Float): String
    @JvmStatic external fun streamTid(): Int
    /** Ghi tối đa [frames] khung từ buffer TRỰC TIẾP tại [byteOffset]; trả số khung được nhận, -1 nếu không có phiên/đã lỗi. Không chặn. */
    @JvmStatic external fun streamWrite(buf: java.nio.ByteBuffer, byteOffset: Int, frames: Int): Int
    @JvmStatic external fun streamRequestFlush(baseFrames: Long)
    @JvmStatic external fun streamFlushPending(): Boolean
    @JvmStatic external fun streamPositionFrames(): Long
    @JvmStatic external fun streamFreeFrames(): Int
    @JvmStatic external fun streamHold(hold: Boolean)
    @JvmStatic external fun streamHeldSilent(): Boolean
    @JvmStatic external fun streamExpectSilence(v: Boolean)
    @JvmStatic external fun streamError(): String
    @JvmStatic external fun streamStats(): String
    /** Dừng luồng, thu hồi URB, trả số liệu cuối. Gọi TRƯỚC khi nhả interface/đóng kết nối. */
    @JvmStatic external fun streamClose(): String
}
