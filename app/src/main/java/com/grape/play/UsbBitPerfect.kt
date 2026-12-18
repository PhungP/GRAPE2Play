package com.grape.play

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioMixerAttributes
import android.os.Build
import androidx.annotation.RequiresApi
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Android USB Bit-perfect (Stage 2): chỉ dùng cơ chế AudioManager mixer attributes của Android 14+ (API 34). KHÔNG phải Direct USB Exclusive:
 * âm thanh vẫn đi ExoPlayer → DefaultAudioSink → AudioTrack → mixer/HAL của Android. App chỉ XIN Android dùng hành vi BIT_PERFECT cho thiết bị USB.
 *
 * Trung thực: "Android báo đã áp dụng" ≠ "bit-perfect đã xác minh". Không có đường nào ở đây đặt trạng thái Verified.
 * Không tự đổi chế độ khác khi yêu cầu thất bại; không đổi Hi-res/16-bit của người dùng (chỉ báo vì sao định dạng không khớp).
 * Chế độ mặc định (Android Output) không bị chạm: mọi thứ chỉ chạy khi người dùng bật VÀ thiết bị USB công bố BIT_PERFECT.
 */
object UsbBitPerfect {
    data class Info(
        val headline: MixerPlan.Headline = MixerPlan.Headline.API_UNAVAILABLE,
        val usbConnected: Boolean = false,          // có thiết bị USB audio được Android liệt kê
        val device: String = "",                    // thiết bị USB đích (đã chọn hoặc Android đang định tuyến)
        val routedByAndroid: Boolean = false,       // Android xác nhận đang định tuyến nhạc tới thiết bị này (API 33+, đúng 1 thiết bị)
        val supported: String = "",                 // các định dạng BIT_PERFECT thiết bị công bố
        val wanted: String = "",                    // định dạng AudioTrack sắp/đang dùng (do DefaultAudioSink quyết định)
        val sourceNote: String = "",                // mẫu có đi nguyên vẹn qua bước của app/ExoPlayer không
        val detail: String = "",
    )

    val info = MutableStateFlow(Info())
    private val lock = Any()
    private lateinit var app: Context
    @Volatile private var sink: Triple<Int, Int, Int>? = null       // sampleRate, channels, input encoding (Media3 C.ENCODING_*)
    private val session = MixerPlan.Session()
    private var listenerOn = false

    val enabled: Boolean get() = ::app.isInitialized && AudioSettings.usbBp
    val supportedSdk: Boolean get() = Build.VERSION.SDK_INT >= 34

    fun init(ctx: Context) {
        app = ctx.applicationContext
        registerListener()
        evaluate(apply = false)
    }

    fun setEnabled(on: Boolean) {
        if (!::app.isInitialized) return
        AudioSettings.usbBp = on
        if (!on) clearAll()
        evaluate(apply = on)
    }

    /** Gọi từ ForwardingAudioSink.configure — TRƯỚC khi AudioTrack của bài/định dạng này được tạo. */
    fun onSink(rate: Int, channels: Int, inputEncoding: Int) {
        sink = Triple(rate, channels, inputEncoding)
        if (::app.isInitialized && (enabled || info.value.headline != MixerPlan.Headline.API_UNAVAILABLE)) evaluate(apply = enabled)
    }

    /** DAC cắm/rút hoặc đổi thiết bị: đánh giá lại và áp lại yêu cầu (Android tự bỏ yêu cầu của thiết bị đã rút). */
    fun onDevicesChanged() { if (::app.isInitialized) { session.reset(); evaluate(apply = enabled) } }

    private val AA: AudioAttributes by lazy { AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build() }


    private fun usbSinks(): List<AudioDeviceInfo> = runCatching { AudioSettings.sinks(app).filter { BitPerfectProbe.routeOf(it.type) == BitPerfect.Route.USB } }.getOrDefault(emptyList())

    /** Thiết bị USB đích: thiết bị người dùng đã chọn nếu là USB; nếu để mặc định hệ thống thì thiết bị Android thực sự đang định tuyến nếu là USB. */
    private fun target(): Pair<AudioDeviceInfo, Boolean>? {
        val active = BitPerfectProbe.activeDevice(app)
        val sel = AudioSettings.current(app)
        val dev = if (sel != null) sel.takeIf { BitPerfectProbe.routeOf(it.type) == BitPerfect.Route.USB }
                  else active?.takeIf { BitPerfectProbe.routeOf(it.type) == BitPerfect.Route.USB }
        return dev?.let { it to (active?.id == it.id) }
    }

    private fun clearAll() {
        if (Build.VERSION.SDK_INT >= 34) UsbBpApi34.clear(am(), AA, usbSinks())
        session.reset()
    }
    private fun am() = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private fun registerListener() {
        if (listenerOn || Build.VERSION.SDK_INT < 34) return
        listenerOn = true
        runCatching { UsbBpApi34.listen(am()) { evaluate(apply = false) } }.onFailure { listenerOn = false }
    }

    /** Tính lại toàn bộ trạng thái; [apply] = có được gọi setPreferredMixerAttributes không (chỉ khi người dùng đã bật). Quyết định nằm ở MixerPlan.evaluate (có test). */
    fun evaluate(apply: Boolean) = synchronized(lock) {
        val e = MixerPlan.Env()
        e.sdk = Build.VERSION.SDK_INT; e.enabled = enabled; e.apply = apply
        val usb = usbSinks()
        e.usbConnected = usb.isNotEmpty()
        val t = if (e.sdk >= MixerPlan.SDK_MIN) target() else null
        e.targetPresent = t != null
        var pairs: List<Pair<MixerPlan.Attr, Any>> = emptyList()
        var name = ""
        var dev: AudioDeviceInfo? = null
        if (t != null) {
            dev = t.first; e.routed = t.second; e.deviceId = dev.id.toString()
            name = dev.productName?.toString().orEmpty().ifEmpty { "USB audio" }
            if (Build.VERSION.SDK_INT >= 34) pairs = UsbBpApi34.supported(am(), dev)
            e.attrs = pairs.map { it.first }
        }
        val sk = sink
        e.hasSink = sk != null; e.hires = AudioSettings.hires
        if (sk != null) { e.rate = sk.first; e.channels = sk.second; e.inputEnc = sk.third }
        val plat = object : MixerPlan.Platform {
            override fun set(a: MixerPlan.Attr): BooleanArray {
                val d = dev ?: return booleanArrayOf(false, false)
                val raw = pairs.firstOrNull { it.first === a }?.second ?: return booleanArrayOf(false, false)
                val r = if (Build.VERSION.SDK_INT >= 34) UsbBpApi34.set(am(), AA, d, raw) else (false to false)
                return booleanArrayOf(r.first, r.second)
            }
            override fun current(): MixerPlan.Attr? = if (Build.VERSION.SDK_INT >= 34 && dev != null) UsbBpApi34.current(am(), AA, dev) else null
        }
        val o = MixerPlan.evaluate(e, session, plat)
        DspParams.bypass = o.dspBypass
        info.value = Info(o.headline, e.usbConnected, name, o.routed, o.supported, o.wanted, o.sourceNote, o.detail)
    }
}

/** Mọi chỗ chạm lớp API 34 (AudioMixerAttributes) nằm ở đây, chữ ký chỉ dùng kiểu thường: máy dưới Android 14 không nạp/kiểm lớp này. */
@RequiresApi(34)
internal object UsbBpApi34 {
    fun supported(am: AudioManager, dev: AudioDeviceInfo): List<Pair<MixerPlan.Attr, Any>> =
        runCatching { am.getSupportedMixerAttributes(dev).map { toAttr(it) to (it as Any) } }.getOrDefault(emptyList())

    private fun toAttr(a: AudioMixerAttributes) =
        MixerPlan.Attr(a.format.sampleRate, a.format.channelMask, a.format.encoding, a.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT)

    fun current(am: AudioManager, aa: AudioAttributes, dev: AudioDeviceInfo): MixerPlan.Attr? =
        runCatching { am.getPreferredMixerAttributes(aa, dev)?.let { toAttr(it) } }.getOrNull()

    fun clear(am: AudioManager, aa: AudioAttributes, devs: List<AudioDeviceInfo>) {
        runCatching { for (d in devs) if (am.getPreferredMixerAttributes(aa, d) != null) am.clearPreferredMixerAttributes(aa, d) }
    }

    fun listen(am: AudioManager, onChange: () -> Unit) {
        am.addOnPreferredMixerAttributesChangedListener(java.util.concurrent.Executors.newSingleThreadExecutor()) { _, _, _ -> onChange() }
    }

    /** (setPreferredMixerAttributes trả true, đọc lại getPreferredMixerAttributes thấy đúng BIT_PERFECT + định dạng đã xin). */
    fun set(am: AudioManager, aa: AudioAttributes, dev: AudioDeviceInfo, rawAttr: Any): Pair<Boolean, Boolean> {
        val a = rawAttr as AudioMixerAttributes
        return try {
            val ok = am.setPreferredMixerAttributes(aa, dev, a)
            val back = am.getPreferredMixerAttributes(aa, dev)
            val confirmed = ok && back != null && back.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT &&
                back.format.sampleRate == a.format.sampleRate && back.format.encoding == a.format.encoding && back.format.channelMask == a.format.channelMask
            AppLog.i("UsbBP", "setPreferredMixerAttributes(${dev.productName}) ok=$ok confirmed=$confirmed")
            ok to confirmed
        } catch (e: Exception) {
            AppLog.w("UsbBP", "setPreferredMixerAttributes lỗi: ${e.javaClass.simpleName}: ${e.message}")
            false to false
        }
    }
}
