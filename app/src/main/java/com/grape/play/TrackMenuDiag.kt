package com.grape.play

import android.view.MotionEvent
import android.view.Window
import java.util.WeakHashMap

/**
 * Nhật ký chẩn đoán cho menu bài hát mở bằng nhấn-giữ chuột (post-3.8.4): ghi ĐÚNG chuỗi sự kiện thật để xác định sự kiện nào đóng menu.
 * Chỉ ghi, không bao giờ nuốt hay đổi sự kiện. Không ghi tên bài hay dữ liệu cá nhân.
 *
 * Mỗi lần mở menu có một mã phiên (#n); mọi dòng của phiên mang mã đó + thời gian tương đối (ms) tính từ lúc mở.
 * Các sự kiện ngay TRƯỚC khi mở (DOWN của chính cú nhấn giữ) được giữ trong vòng đệm nhỏ và in ra khi mở menu.
 */
object TrackMenuDiag {
    const val TAG = "TrackMenu"
    private const val RING = 48
    private const val MAX_PER_SESSION = 260

    private val ring = ArrayDeque<String>()
    private val hooked = WeakHashMap<Window, Boolean>()
    private var seq = 0
    private var t0 = 0L
    private var lines = 0
    @Volatile private var live = false

    fun now() = android.os.SystemClock.uptimeMillis()

    /** Gọi khi mở menu: tăng mã phiên, in lại lịch sử sự kiện ngay trước đó. */
    fun begin(ctx: String) {
        seq++; t0 = now(); lines = 0; live = true
        AppLog.i(TAG, "#$seq mở menu bài hát ($ctx) — lịch sử ngay trước đó:")
        for (l in ring) AppLog.i(TAG, "#$seq   trước: $l")
        ring.clear()
    }

    fun end(why: String) { if (live) { log("kết thúc phiên: $why"); live = false } }

    fun log(msg: String) {
        if (!live) return
        if (++lines > MAX_PER_SESSION) { if (lines == MAX_PER_SESSION + 1) AppLog.i(TAG, "#$seq … (cắt bớt)"); return }
        AppLog.i(TAG, "#$seq +${now() - t0}ms $msg")
    }

    fun actionName(a: Int) = when (a) {
        MotionEvent.ACTION_DOWN -> "DOWN"; MotionEvent.ACTION_UP -> "UP"; MotionEvent.ACTION_MOVE -> "MOVE"
        MotionEvent.ACTION_CANCEL -> "CANCEL"; MotionEvent.ACTION_OUTSIDE -> "OUTSIDE"
        MotionEvent.ACTION_POINTER_DOWN -> "PTR_DOWN"; MotionEvent.ACTION_POINTER_UP -> "PTR_UP"
        MotionEvent.ACTION_HOVER_MOVE -> "HOVER_MOVE"; MotionEvent.ACTION_HOVER_ENTER -> "HOVER_ENTER"; MotionEvent.ACTION_HOVER_EXIT -> "HOVER_EXIT"
        MotionEvent.ACTION_SCROLL -> "SCROLL"
        MotionEvent.ACTION_BUTTON_PRESS -> "BUTTON_PRESS"; MotionEvent.ACTION_BUTTON_RELEASE -> "BUTTON_RELEASE"
        else -> "ACTION_$a"
    }

    private fun describe(win: String, e: MotionEvent): String =
        "[$win] ${actionName(e.actionMasked)} btn=${e.actionButton} state=${e.buttonState} src=0x${Integer.toHexString(e.source)} " +
            "dev=${e.deviceId} ptr=${if (e.pointerCount > 0) e.getPointerId(0) else -1} tool=${if (e.pointerCount > 0) e.getToolType(0) else -1} " +
            "t=${e.eventTime} xy=${e.x.toInt()},${e.y.toInt()}"

    private var lastMove = 0L

    /** MotionEvent thô tại cửa sổ [win]. MOVE/HOVER_MOVE chỉ ghi thưa (mỗi 250 ms) để không tràn nhật ký. */
    fun motion(win: String, e: MotionEvent) {
        val a = e.actionMasked
        val move = a == MotionEvent.ACTION_MOVE || a == MotionEvent.ACTION_HOVER_MOVE
        if (move) { val n = now(); if (n - lastMove < 250) return; lastMove = n }
        val d = describe(win, e)
        if (live) log(d)
        else if (!move) { ring.addLast("+${now()} $d"); while (ring.size > RING) ring.removeFirst() }
    }

    /** Cài một lớp bọc chỉ-ghi lên Window.Callback của cửa sổ (mỗi cửa sổ một lần). Mọi lời gọi vẫn chuyển nguyên cho callback cũ. */
    fun hook(w: Window?, name: String) {
        if (w == null || hooked.containsKey(w)) return
        val orig = w.callback ?: return
        hooked[w] = true
        w.callback = object : Window.Callback by orig {
            override fun dispatchTouchEvent(e: MotionEvent): Boolean {
                motion(name, e)
                val r = orig.dispatchTouchEvent(e)
                if (live && e.actionMasked != MotionEvent.ACTION_MOVE) log("[$name] → ${actionName(e.actionMasked)} xử lý=$r")
                return r
            }
            override fun dispatchGenericMotionEvent(e: MotionEvent): Boolean {
                motion(name, e)
                val r = orig.dispatchGenericMotionEvent(e)
                if (live && e.actionMasked != MotionEvent.ACTION_HOVER_MOVE) log("[$name] → ${actionName(e.actionMasked)} xử lý=$r")
                return r
            }
            override fun dispatchKeyEvent(e: android.view.KeyEvent): Boolean {
                if (e.action != android.view.KeyEvent.ACTION_MULTIPLE) {
                    val d = "[$name] KEY ${if (e.action == android.view.KeyEvent.ACTION_DOWN) "DOWN" else "UP"} ${android.view.KeyEvent.keyCodeToString(e.keyCode)} " +
                        "repeat=${e.repeatCount} flags=0x${Integer.toHexString(e.flags)} src=0x${Integer.toHexString(e.source)} dev=${e.deviceId} t=${e.eventTime}"
                    if (live) log(d) else { ring.addLast("+${now()} $d"); while (ring.size > RING) ring.removeFirst() }
                }
                val r = orig.dispatchKeyEvent(e)
                if (live) log("[$name] → KEY ${android.view.KeyEvent.keyCodeToString(e.keyCode)} xử lý=$r")
                return r
            }
            override fun onWindowFocusChanged(hasFocus: Boolean) {
                log("[$name] cửa sổ ${if (hasFocus) "NHẬN" else "MẤT"} tiêu điểm")
                orig.onWindowFocusChanged(hasFocus)
            }
        }
    }
}
