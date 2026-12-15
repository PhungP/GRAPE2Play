package com.grape.play

/** Spike S2: cầu nối JNI tới libgrapeusb (isochronous OUT bằng usbfs). Chỉ dùng trong nhánh thử nghiệm. */
object UsbIsoNative {
    val available: Boolean = try { System.loadLibrary("grapeusb"); true } catch (_: UnsatisfiedLinkError) { false }

    /** Gửi âm sin 440 Hz trên fd của UsbDeviceConnection. Trả về nhật ký nhiều dòng. Biên độ bị kẹp ở -30 dBFS trong mã native. */
    @JvmStatic external fun runTone(fd: Int, endpoint: Int, maxPacket: Int, rate: Int, channels: Int, bytesPerSample: Int, seconds: Float, ampDb: Float): String
}
