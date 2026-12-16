package com.grape.play

/**
 * Nhận biết cú "nhấn ra ngoài để đóng menu" (thuần, không phụ thuộc Android → test được).
 *
 * Vì sao có: Dialog của Android tự đóng khi cửa sổ nhận một ACTION_UP nằm NGOÀI khung (Window.shouldCloseOnTouch) hoặc ACTION_OUTSIDE.
 * Menu nhấn-giữ chuột mở ra lúc nút chuột còn đang giữ; khi nhả, UP thuộc về lần nhấn giữ ban đầu chứ không phải "một cú chạm ra ngoài".
 * Hộp thoại menu tắt cơ chế đóng-theo-chạm của nền tảng (dismissOnClickOutside = false) và tự dùng lớp này: chỉ coi là "nhấn ra ngoài"
 * khi cú nhấn có ĐỦ cặp DOWN → UP bên trong cửa sổ menu. UP lạc (không có DOWN trước đó trong cửa sổ này) thì bỏ qua.
 */
class OutsideTap(private val slopPx: Float) {
    private var down = false
    private var x = 0f
    private var y = 0f

    fun onDown(px: Float, py: Float) { down = true; x = px; y = py }

    /** Kéo quá ngưỡng → không còn là cú chạm. */
    fun onMove(px: Float, py: Float) {
        if (!down) return
        val dx = px - x; val dy = py - y
        if (dx * dx + dy * dy > slopPx * slopPx) down = false
    }

    /** true = cú chạm hoàn chỉnh (đã có DOWN trong cửa sổ này) → đóng menu. UP lạc → false. */
    fun onUp(): Boolean { val r = down; down = false; return r }

    /** Sự kiện đã bị phần tử trong menu xử lý (chọn mục…) hoặc bị hủy: không phải cú chạm ra ngoài. */
    fun onCancel() { down = false }
}

/**
 * Bản mô hình của luật đóng theo chạm của nền tảng Android (Window.shouldCloseOnTouch, AOSP) khi hộp thoại có setCanceledOnTouchOutside(true):
 * đóng nếu (ACTION_UP nằm ngoài khung) hoặc ACTION_OUTSIDE. Chỉ dùng trong test để chứng minh thiết kế cũ đóng menu vì UP lạc.
 */
object PlatformTouchRule {
    const val UP = 1
    const val OUTSIDE = 4
    fun closes(action: Int, outsideBounds: Boolean, cancelOnTouchOutside: Boolean) =
        cancelOnTouchOutside && ((action == UP && outsideBounds) || action == OUTSIDE)
}

/**
 * Phím OK/Enter nhấn-giữ trên remote (hoặc chuột bay gửi phím): menu mở ra lúc phím còn đang giữ, nên các KeyDown lặp và KeyUp cuối của CÚ GIỮ ĐÓ
 * được giao cho cửa sổ menu, trong khi KeyDown đầu tiên (repeat = 0) đã thuộc về hàng nguồn. Compose 1.6.8: `clickable` coi KeyUp của Enter/DPAD_CENTER là
 * một cú click KHÔNG cần KeyDown trước (ClickableNode.onKeyEvent: `event.isClick -> onClick()`), nên KeyUp lạc này kích hoạt mục đang có tiêu điểm
 * (mục đầu tiên, tiêu điểm được đặt sau khi mở) → làm việc của mục đó rồi đóng menu: đúng triệu chứng "nhả là menu đóng".
 *
 * Quy tắc (cùng tinh thần [OutsideTap], không timer, không cờ toàn cục): một phím chỉ được coi là của cửa sổ này nếu cửa sổ đã thấy KeyDown ĐẦU TIÊN (repeat = 0)
 * của nó. KeyDown lặp và KeyUp của phím chưa từng bắt đầu ở đây là "dư âm của cú giữ mở menu" → bỏ qua. Phím bắt đầu trong menu thì hoạt động bình thường
 * (D-pad lên/xuống, OK chọn mục, Back…).
 */
class KeyGesture {
    private val started = HashSet<Int>()

    companion object {
        /** Đúng tập phím mà Compose `clickable` coi là "click khi nhả": DPAD_CENTER (23), ENTER (66), NUMPAD_ENTER (160). Phím khác (Back, ▲▼◀▶…) không bị đụng tới. */
        fun isClickKey(code: Int) = code == 23 || code == 66 || code == 160
    }

    /** true = để sự kiện đi tiếp; false = bỏ qua (dư âm của cú giữ đã mở menu). */
    fun onKeyDown(code: Int, repeatCount: Int): Boolean {
        if (repeatCount == 0) { started.add(code); return true }
        return code in started
    }

    fun onKeyUp(code: Int): Boolean = started.remove(code)
}
