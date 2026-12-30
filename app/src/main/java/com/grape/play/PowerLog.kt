package com.grape.play

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbManager
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import java.io.File
import kotlin.concurrent.thread

private fun s(vi: String, en: String) = if (Lang.en.value) en else vi

/**
 * Chế độ thử nghiệm: ghi dòng điện pin 5 giây một lần để SO SÁNH tương đối các trạng thái DAC khi không có đồng hồ đo USB.
 * Số đo là của cả máy (không riêng DAC). Chỉ đọc; không chạm đường âm thanh hay USB. Giữ wakelock để vẫn đo khi tắt màn hình.
 */
object PowerLog {
    val states = listOf("1-khong-DAC", "2-DAC-de-yen", "3-duong-thuong", "4-doc-quyen", "5-tam-dung")
    private const val MAX_MS = 2 * 3600_000L
    private const val SILENT_S = 60

    val running = mutableStateOf<String?>(null)
    val last = mutableStateOf("")

    private val lock = Any()
    private val samples = ArrayList<PowerStats.Sample>()
    private var state = ""
    private var segmentStart = 0L
    private var worker: Thread? = null
    @Volatile private var alive = false

    private fun file(ctx: Context) = File(File(ctx.cacheDir, "logs").apply { mkdirs() }, "GRAPE2Play-power.csv")

    /** Bắt đầu đo hoặc chuyển sang trạng thái [name] (mỗi lần chuyển tính lại 30 giây ổn định). */
    fun mark(ctx: Context, name: String) {
        val app = ctx.applicationContext
        synchronized(lock) {
            state = name; segmentStart = SystemClock.elapsedRealtime()
            running.value = name
            if (alive) return
            alive = true; samples.clear()
            file(app).writeText(
                "# GRAPE2Play ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}\n" +
                    "# current_now: gia tri tho cua may (don vi/dau khac nhau giua cac may)\n" +
                    "t_s,trang_thai,giay_tu_khi_chon,current_now,mV,pin_C,pin_pct,dang_sac,man_hinh,thiet_bi_usb,phien_doc_quyen,dang_phat,khoang_trong_s\n"
            )
            worker = thread(name = "power-log", isDaemon = true) { loop(app) }
        }
    }

    private fun loop(ctx: Context) {
        val bm = ctx.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
        val um = ctx.getSystemService(Context.USB_SERVICE) as UsbManager
        val wl = runCatching { pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "GRAPE2Play:power-log").also { it.acquire(MAX_MS) } }.getOrNull()
        val t0 = SystemClock.elapsedRealtime()
        var prev = t0
        try {
            while (alive && SystemClock.elapsedRealtime() - t0 < MAX_MS) {
                val now = SystemClock.elapsedRealtime()
                val i = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                val cur = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
                val mv = i?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1) ?: -1
                val temp = (i?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1) ?: -1) / 10.0
                val pct = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
                val plugged = (i?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
                val screen = pm.isInteractive
                val usb = runCatching { um.deviceList.size }.getOrDefault(-1)
                synchronized(lock) {
                    if (!alive) return
                    val since = now - segmentStart
                    samples.add(PowerStats.Sample(state, since, cur, screen, plugged))
                    file(ctx).appendText(
                        "${(now - t0) / 1000},$state,${since / 1000},$cur,$mv,$temp,$pct,${if (plugged) 1 else 0},${if (screen) 1 else 0},$usb," +
                            "${if (ExclusiveUsb.isActive()) 1 else 0},${if (Playback.playing.value) 1 else 0},${if (now - prev > PowerStats.GAP_MS) (now - prev) / 1000 else 0}\n"
                    )
                }
                last.value = "current_now=$cur · ${temp}°C" + if (plugged) s(" · ĐANG SẠC (mẫu bị loại)", " · CHARGING (sample ignored)") else ""
                prev = now
                Thread.sleep(PowerStats.INTERVAL_MS)
            }
        } catch (_: InterruptedException) {
        } catch (e: Exception) {
            last.value = e.message.orEmpty()
        } finally {
            runCatching { if (wl?.isHeld == true) wl.release() }
            // Hết giờ hoặc lỗi (không phải do bấm Dừng): ghi tổng kết và trả giao diện về trạng thái nghỉ.
            if (alive) finish(ctx)
        }
    }

    private fun finish(ctx: Context) = synchronized(lock) {
        if (!alive) return@synchronized
        alive = false; running.value = null
        val sum = StringBuilder("# TONG KET (chi mau: man hinh tat, khong sac, sau ${PowerStats.SETTLE_MS / 1000} s)\n")
        for (r in PowerStats.summarize(samples)) sum.append("# ${r.state}: dung ${r.used}, loai ${r.skipped}, trung_vi ${r.median}, trung_binh ${r.mean}, min ${r.min}, max ${r.max}\n")
        file(ctx).appendText(sum.toString())
    }

    /** Dừng đo (nếu đang chạy) và mở hộp chia sẻ tệp. Trả thông báo lỗi hoặc rỗng. */
    fun stopAndShare(ctx: Context): String {
        val app = ctx.applicationContext
        finish(app); worker?.interrupt()
        val f = file(app)
        if (!f.exists()) return s("Chưa có số liệu.", "No data yet.")
        return try {
            val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", f)
            val send = Intent(Intent.ACTION_SEND).setType("text/csv").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            ctx.startActivity(Intent.createChooser(send, s("Gửi số liệu đo", "Send measurements")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            ""
        } catch (e: Exception) { s("Không mở được chia sẻ: ${e.message}", "Could not open sharing: ${e.message}") }
    }

    /** Phát WAV toàn số 0 (lặp) qua đường đang chọn, để đo lúc "đang phát" mà không có tiếng. */
    fun playSilence(ctx: Context): String = try {
        val f = File(ctx.cacheDir, "im-lang-do-dong.wav")
        val bytes = 44L + SILENT_S * 44100L * 4
        if (f.length() != bytes) f.writeBytes(PowerStats.silentWav(SILENT_S))
        Playback.play(listOf(Track(f.absolutePath, s("Im lặng (đo dòng)", "Silence (power test)"), "", "", "", SILENT_S * 1000L, format = "WAV", sr = 44100, bits = 16, ch = 2)), 0)
        s("Đang phát file im lặng.", "Playing the silent file.")
    } catch (e: Exception) { s("Không tạo được file im lặng: ${e.message}", "Could not create the silent file: ${e.message}") }
}

@Composable
fun PowerLogSection() {
    val ctx = LocalContext.current
    var msg by remember { mutableStateOf("") }
    val running by PowerLog.running
    val last by PowerLog.last
    SectionLabel(s("ĐO DÒNG PIN (không cần đồng hồ USB)", "BATTERY CURRENT LOG (no USB meter needed)"))
    NoteBox {
        T(s("Dùng DAC dự phòng, KHÔNG cắm tai nghe. Rút sạc, bật chế độ máy bay. Chọn đúng trạng thái, tắt màn hình, giữ khoảng 10 phút. DAC nóng bỏng tay thì rút ngay. Số đo là của cả máy, chỉ để so sánh giữa các trạng thái.",
            "Use a spare DAC with NO earphones. Unplug the charger, turn on airplane mode. Pick the matching state, turn the screen off, wait about 10 minutes. Unplug at once if the DAC gets hot. Readings cover the whole phone and are only for comparing states."), 14, C.Muted, lines = 6)
        val names = listOf(
            s("1. Không cắm DAC", "1. No DAC"), s("2. Cắm DAC, để yên", "2. DAC idle"), s("3. Phát đường thường", "3. Normal path"),
            s("4. Phát độc quyền", "4. Exclusive path"), s("5. Tạm dừng, sau 30 giây (đã nhả DAC)", "5. Paused over 30 s (DAC released)"),
        )
        for ((i, id) in PowerLog.states.withIndex()) Row { GhostButton((if (running == id) "● " else "") + names[i]) { PowerLog.mark(ctx, id); msg = "" } }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { GhostButton(s("Phát file im lặng", "Play silent file")) { msg = PowerLog.playSilence(ctx) } }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { GhostButton(s("Dừng đo và gửi số liệu", "Stop and send data")) { msg = PowerLog.stopAndShare(ctx) } }
        if (last.isNotEmpty()) T(last, 14, C.Gold, lines = 2)
        if (msg.isNotEmpty()) T(msg, 14, C.Gold, lines = 3)
    }
}
