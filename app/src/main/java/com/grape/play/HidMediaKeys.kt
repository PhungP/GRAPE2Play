package com.grape.play

import android.content.Context
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbManager
import android.view.InputDevice
import android.view.KeyEvent

/**
 * Phím media đến từ HID của một USB DAC đang cắm (VD CX31993): chỉ nhận cú bấm ngắn (xem HidKeyGate).
 * Phím từ thiết bị khác (Bluetooth, bàn phím, điều khiển TV…) KHÔNG bị ảnh hưởng.
 */
object HidMediaKeys {
    private val gates = HashMap<Int, HidKeyGate>()
    private val quarantine = HidAttachQuarantine()

    /** Gọi khi có thiết bị âm thanh mới: nếu là USB thì mở khoảng chặn phím "ma" của HID. */
    fun onAudioDevicesAdded(added: Array<out android.media.AudioDeviceInfo>?) {
        if (added?.any { it.type == android.media.AudioDeviceInfo.TYPE_USB_DEVICE || it.type == android.media.AudioDeviceInfo.TYPE_USB_HEADSET || it.type == android.media.AudioDeviceInfo.TYPE_USB_ACCESSORY } == true)
            quarantine.mark(android.os.SystemClock.uptimeMillis())
    }

    private fun media(k: Int) = k == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE || k == KeyEvent.KEYCODE_MEDIA_PLAY || k == KeyEvent.KEYCODE_MEDIA_PAUSE ||
        k == KeyEvent.KEYCODE_MEDIA_NEXT || k == KeyEvent.KEYCODE_MEDIA_PREVIOUS || k == KeyEvent.KEYCODE_HEADSETHOOK

    private fun fromUsbAudio(ctx: Context, ev: KeyEvent): Boolean = try {
        val d = ev.device ?: InputDevice.getDevice(ev.deviceId)
        val vid = d?.vendorId ?: 0; val pid = d?.productId ?: 0
        if (vid == 0 && pid == 0) false
        else (ctx.getSystemService(Context.USB_SERVICE) as UsbManager).deviceList.values.any { dev ->
            dev.vendorId == vid && dev.productId == pid && (0 until dev.interfaceCount).any { dev.getInterface(it).interfaceClass == UsbConstants.USB_CLASS_AUDIO }
        }
    } catch (_: Throwable) { false }

    /** true = sự kiện đã được xử lý ở đây (đừng xử lý tiếp). false = không phải phím media của USB DAC: xử lý như cũ. */
    fun handle(ctx: Context, ev: KeyEvent): Boolean {
        if (!media(ev.keyCode) || !fromUsbAudio(ctx, ev)) return false
        val gate = synchronized(gates) { gates.getOrPut(ev.keyCode) { HidKeyGate() } }
        val now = android.os.SystemClock.uptimeMillis()
        when (ev.action) {
            KeyEvent.ACTION_DOWN -> gate.down(now, ev.repeatCount)
            KeyEvent.ACTION_UP -> {
                val fresh = quarantine.blocked(now)
                val ok = gate.up(now) && !fresh
                KeyEventLog.note(now, "HID-USB ${KeyEvent.keyCodeToString(ev.keyCode).removePrefix("KEYCODE_")} nhả: " + if (ok) "bấm ngắn → thực hiện" else if (fresh) "mới cắm DAC → bỏ" else "giữ/kẹt → bỏ")
                if (ok) perform(ev.keyCode)
            }
        }
        return true
    }

    private fun perform(k: Int) {
        when (k) {
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_HEADSETHOOK -> { Playback.userPauseAt = android.os.SystemClock.elapsedRealtime(); Playback.toggle() }
            KeyEvent.KEYCODE_MEDIA_PLAY -> { if (!Playback.playing.value) Playback.toggle() }
            KeyEvent.KEYCODE_MEDIA_PAUSE -> { Playback.userPauseAt = android.os.SystemClock.elapsedRealtime(); if (Playback.playing.value) Playback.toggle() }
            KeyEvent.KEYCODE_MEDIA_NEXT -> Playback.next()
            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> Playback.prev()
        }
    }
}
