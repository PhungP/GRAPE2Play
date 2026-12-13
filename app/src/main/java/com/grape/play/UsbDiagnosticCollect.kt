package com.grape.play

import android.content.Context
import android.content.Intent
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.os.Build
import androidx.core.content.FileProvider
import java.io.File

/** Thu thập dữ liệu thật từ Android cho UsbDiagnostic. Chỉ ĐỌC; không chạm luồng âm thanh. */
object UsbDiagnosticCollect {
    private fun encs(d: AudioDeviceInfo) = runCatching { d.encodings.joinToString(",") { encLabel(it) } }.getOrDefault("?")
    private fun encLabel(e: Int) = when (e) { AudioFormat.ENCODING_PCM_16BIT -> "PCM16"; AudioFormat.ENCODING_PCM_24BIT_PACKED -> "PCM24"; AudioFormat.ENCODING_PCM_32BIT -> "PCM32"; AudioFormat.ENCODING_PCM_FLOAT -> "FLOAT"; AudioFormat.ENCODING_PCM_8BIT -> "PCM8"; else -> "enc$e" }

    fun build(ctx: Context): UsbDiagnostic {
        val d = UsbDiagnostic()
        val pm = ctx.packageManager
        val ver = runCatching { pm.getPackageInfo(ctx.packageName, 0).versionName }.getOrDefault("?")
        d.put("0_environment", "app_version", ver.orEmpty())
        d.put("0_environment", "android_sdk", Build.VERSION.SDK_INT.toString()).put("0_environment", "android_release", Build.VERSION.RELEASE)
        d.put("0_environment", "device", "${Build.MANUFACTURER} ${Build.MODEL}").put("0_environment", "tv_device", Device.tv.toString())
        d.put("0_environment", "bit_perfect_mixer_api_available", (Build.VERSION.SDK_INT >= 34).toString())
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        d.put("0_environment", "volume_fixed", runCatching { am.isVolumeFixed.toString() }.getOrDefault("?"))
        d.put("0_environment", "mixer_output_sample_rate", am.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE) ?: "?")

        // USB audio devices listed by Android
        val usb = runCatching { AudioSettings.sinks(ctx).filter { BitPerfectProbe.routeOf(it.type) == BitPerfect.Route.USB } }.getOrDefault(emptyList())
        d.put("0_environment", "usb_audio_devices_listed", usb.size.toString())
        usb.forEachIndexed { i, u ->
            val n = u.productName?.toString().orEmpty()
            val ids = BitPerfectProbe.usbIds(ctx, n)
            val k = "usb_device_$i"
            d.put("3_android_reported_output_format", "$k.name", n)
            d.put("3_android_reported_output_format", "$k.vid_pid", ids?.let { "%04x:%04x".format(it.first, it.second) } ?: "unknown")
            d.put("3_android_reported_output_format", "$k.capability_sample_rates", runCatching { u.sampleRates.joinToString(",") }.getOrDefault("?").ifEmpty { "not reported" })
            d.put("3_android_reported_output_format", "$k.capability_encodings", encs(u).ifEmpty { "not reported" })
            d.put("3_android_reported_output_format", "$k.capability_channel_counts", runCatching { u.channelCounts.joinToString(",") }.getOrDefault("?").ifEmpty { "not reported" })
            d.put("3_android_reported_output_format", "$k.capability_note", "Capabilities Android publishes for the device; not the format actually running")
        }

        // 1. Source
        val q = Playback.queue.value; val t = q.getOrNull(Playback.index.value); val ai = Playback.info.value
        if (t != null) {
            d.put(UsbDiagnostic.SEC_SOURCE, "container", t.ext)
            d.put(UsbDiagnostic.SEC_SOURCE, "bits", (ai?.bits ?: t.bits).toString()).put(UsbDiagnostic.SEC_SOURCE, "sample_rate", (ai?.sampleRate ?: t.sr).toString()).put(UsbDiagnostic.SEC_SOURCE, "channels", (ai?.channels ?: t.ch).toString())
        } else d.put(UsbDiagnostic.SEC_SOURCE, "track", "none playing")

        // 2. Requested output (what ExoPlayer's sink gives AudioTrack and what we ask the mixer for)
        val sf = Playback.sinkFmt.value
        val inf = UsbBitPerfect.info.value
        if (sf != null) {
            val out = MixerPlan.sinkOutputEncoding(sf.encoding, AudioSettings.hires)
            d.put(UsbDiagnostic.SEC_REQUESTED, "audiosink_input", "${MixerPlan.encName(sf.encoding)}/${sf.sampleRate} Hz/${sf.channels} ch")
            d.put(UsbDiagnostic.SEC_REQUESTED, "audiotrack_output_by_media3_1_3_1", "${MixerPlan.encName(out)}/${sf.sampleRate} Hz/${sf.channels} ch")
            d.put(UsbDiagnostic.SEC_REQUESTED, "sample_values_preserved_by_app", MixerPlan.sampleValuesPreserved(sf.encoding, out).toString())
        } else d.put(UsbDiagnostic.SEC_REQUESTED, "audiosink_input", "no format seen yet (nothing played since start)")
        d.put(UsbDiagnostic.SEC_REQUESTED, "hires_float_setting", AudioSettings.hires.toString())
        d.put(UsbDiagnostic.SEC_REQUESTED, "usb_bit_perfect_mode_enabled", AudioSettings.usbBp.toString())
        d.put(UsbDiagnostic.SEC_REQUESTED, "mixer_attribute_wanted", inf.wanted.ifEmpty { "none" })

        // 3. Android reported
        d.put(UsbDiagnostic.SEC_ANDROID, "bit_perfect_headline", inf.headline.name)
        d.put(UsbDiagnostic.SEC_ANDROID, "usb_target", inf.device.ifEmpty { "none" })
        d.put(UsbDiagnostic.SEC_ANDROID, "routed_by_android_confirmed", inf.routedByAndroid.toString())
        d.put(UsbDiagnostic.SEC_ANDROID, "supported_bit_perfect_mixer_attributes", inf.supported.ifEmpty { "none / not applicable" })
        d.put(UsbDiagnostic.SEC_ANDROID, "detail", inf.detail.ifEmpty { "-" })
        d.put(UsbDiagnostic.SEC_ANDROID, "audiotrack", "not directly observable: the AudioTrack is owned by ExoPlayer; only the sink input format and player state are visible")
        runCatching {
            d.put(UsbDiagnostic.SEC_ANDROID, "player_state", "${Playback.exo.playbackState} playing=${Playback.exo.isPlaying}")
        }
        d.put(UsbDiagnostic.SEC_ANDROID, "player_last_error", Playback.error.value ?: "none")

        // DSP
        d.put("5_dsp", "eq_enabled", DspParams.on.value.toString()).put("5_dsp", "eq_flat", DspParams.isFlat().toString())
        d.put("5_dsp", "bypassed_by_usb_bit_perfect", DspParams.bypass.toString())
        d.put("5_dsp", "samples_modified_by_dsp", (!DspParams.passThrough()).toString())

        // errors from the in-app log
        runCatching { AppLog.text().lineSequence().filter { it.contains("UsbBP") || it.contains("Thiết bị đầu ra") }.toList().takeLast(30).forEach { d.error(it) } }
        return d
    }

    /** Ghi báo cáo ra cache và mở chia sẻ. Trả về thông báo lỗi hoặc null. */
    fun share(ctx: Context, json: Boolean): String? = try {
        val d = build(ctx)
        val f = File(File(ctx.cacheDir, "logs").apply { mkdirs() }, if (json) "GRAPE2Play-usb-diagnostic.json" else "GRAPE2Play-usb-diagnostic.txt")
        f.writeText(if (json) d.toJson() else d.toText())
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", f)
        val send = Intent(Intent.ACTION_SEND).setType(if (json) "application/json" else "text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, "GRAPE2Play – USB Audio diagnostic")
            .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (send.resolveActivity(ctx.packageManager) == null) "Thiết bị này không có ứng dụng chia sẻ."
        else { ctx.startActivity(Intent.createChooser(send, "USB Audio diagnostic").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); null }
    } catch (e: Exception) { "Không xuất được báo cáo: ${e.message}" }
}
