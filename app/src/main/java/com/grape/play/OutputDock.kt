package com.grape.play

import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/** Thiết bị đầu ra đang dùng: tên và loại/trạng thái ([detail] rỗng khi tên đã nói đủ). */
internal data class OutLabel(val name: String, val detail: String)

internal object OutputDock {
    /**
     * USB, Bluetooth, HDMI: tên sản phẩm rồi tới loại. Loa/jack của máy: productName là tên máy nên chỉ ghi loại.
     * type = 0 (không biết thiết bị) → null.
     */
    fun device(type: Int, typeLabel: String, product: String, connected: Boolean): OutLabel? {
        if (type == 0) return null
        val external = type == AudioDeviceInfo.TYPE_USB_DEVICE || type == AudioDeviceInfo.TYPE_USB_HEADSET ||
            type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || type == AudioDeviceInfo.TYPE_HDMI || type == AudioDeviceInfo.TYPE_HDMI_ARC
        val named = external && product.isNotBlank()
        return OutLabel(if (named) product else typeLabel, if (!connected) "Chưa kết nối" else if (named) typeLabel else "")
    }

    fun network(name: String, kind: String) = OutLabel(name, if (kind == "cast") "Google Cast" else "UPnP")

    /** "Mặc định hệ thống" trên Android cũ không hỏi được đường đang dùng: theo thứ tự ưu tiên quen thuộc của Android. */
    fun defaultType(connected: List<Int>): Int = listOf(
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_HDMI, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
    ).firstOrNull { it in connected } ?: 0
}

/** Thiết bị Android đang đưa âm thanh media ra khi app để "Mặc định hệ thống". */
private fun systemRoute(am: AudioManager, sinks: List<AudioDeviceInfo>): AudioDeviceInfo? {
    if (Build.VERSION.SDK_INT >= 33) {
        val media = android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA).build()
        runCatching { am.getAudioDevicesForAttributes(media).firstOrNull() }.getOrNull()?.let { a ->
            sinks.firstOrNull { it.type == a.type }?.let { return it }
        }
    }
    val t = OutputDock.defaultType(sinks.map { it.type })
    return sinks.firstOrNull { it.type == t }
}

/** Một dòng chữ nhỏ dưới thanh dưới: âm thanh đang ra thiết bị nào. Chạm để mở trang chọn đầu ra. */
@Composable
internal fun OutputLine(remote: Renderer?, outName: String, onClick: () -> Unit) {
    val ctx = LocalContext.current
    val am = remember { ctx.getSystemService(android.content.Context.AUDIO_SERVICE) as AudioManager }
    var plugged by remember { mutableIntStateOf(0) }   // tăng mỗi khi cắm/rút để đọc lại đường ra
    DisposableEffect(Unit) {
        val cb = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(a: Array<out AudioDeviceInfo>?) { plugged++ }
            override fun onAudioDevicesRemoved(a: Array<out AudioDeviceInfo>?) { plugged++ }
        }
        am.registerAudioDeviceCallback(cb, null)
        onDispose { am.unregisterAudioDeviceCallback(cb) }
    }
    val (label, type) = remember(remote, outName, plugged) {
        if (remote != null) OutputDock.network(remote.name, remote.kind) to 0
        else if (AudioSettings.deviceKey.isEmpty()) {
            val d = systemRoute(am, AudioSettings.sinks(ctx))
            val t = d?.type ?: 0
            OutputDock.device(t, AudioSettings.label(t), d?.productName?.toString().orEmpty(), true) to t
        } else {
            val d = AudioSettings.current(ctx)
            val t = AudioSettings.deviceType
            val product = d?.productName?.toString() ?: AudioSettings.deviceKey.split('|', limit = 3).getOrElse(2) { "" }
            OutputDock.device(t, AudioSettings.label(t), product, d != null) to t
        }
    }
    if (label == null) return
    val tint = if (label.detail != "Chưa kết nối") C.Gold else C.Muted
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
        Icon(if (remote != null) outputIcon(remote.kind) else outputIcon(type), "Đang đưa ra", tint = tint, modifier = Modifier.size(12.dp))
        T(listOf(label.name, label.detail).filter { it.isNotEmpty() }.joinToString(" · ") { Lang.tr(it) }, 15, C.Muted, lines = 1)
    }
}
