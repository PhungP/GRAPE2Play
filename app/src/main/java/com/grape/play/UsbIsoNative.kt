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
}
