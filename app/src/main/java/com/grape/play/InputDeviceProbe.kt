package com.grape.play

import android.view.InputDevice
import android.view.KeyEvent

/**
 * Spike S0c (nhánh thử nghiệm): liệt kê thiết bị nhập mà Android thấy, để xác nhận dongle USB có tạo thiết bị phím media không.
 * CHỈ đọc InputDevice.getDevices()/hasKeys. Không đụng USB, không claim, không đổi đường phát.
 * Tên thiết bị chỉ in cho thiết bị trùng VID/PID với USB Audio đang cắm (tránh lộ tên thiết bị Bluetooth khác).
 */
object InputDeviceProbe {
    private val KEYS = intArrayOf(
        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE,
        KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_MEDIA_PREVIOUS, KeyEvent.KEYCODE_HEADSETHOOK,
        KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE,
    )
    private val NAMES = arrayOf("PLAY_PAUSE", "PLAY", "PAUSE", "NEXT", "PREV", "HEADSETHOOK", "VOL_UP", "VOL_DOWN", "MUTE")

    /** [usbIds] = danh sách (vendorId, productId) của USB Audio đang cắm. */
    fun summarize(usbIds: List<Pair<Int, Int>>): String {
        val sb = StringBuilder("\nInputDevice (S0c, chỉ đọc)\n")
        try {
            val ids = InputDevice.getDeviceIds()
            sb.append("Tổng thiết bị nhập: ${ids.size}\n")
            var matched = 0
            for (id in ids) {
                val d = InputDevice.getDevice(id) ?: continue
                val hit = usbIds.contains(d.vendorId to d.productId)
                if (hit) matched++
                sb.append("- id=$id vid=%04x pid=%04x sources=0x%x kbType=%d".format(d.vendorId, d.productId, d.sources, d.keyboardType))
                if (hit) {
                    sb.append(" ← TRÙNG USB Audio, tên=\"${d.name}\"\n")
                    val has = d.hasKeys(*KEYS)
                    sb.append("    phím hỗ trợ: ")
                    sb.append(KEYS.indices.joinToString(", ") { "${NAMES[it]}=${if (has[it]) "có" else "không"}" })
                    sb.append("\n")
                } else sb.append("\n")
            }
            if (matched == 0) sb.append("Không có thiết bị nhập nào trùng VID/PID của USB Audio (cần cắm DAC khi bấm).\n")
        } catch (e: Exception) { sb.append("Không đọc được InputDevice: ${e.message}\n") }
        return sb.toString()
    }
}
