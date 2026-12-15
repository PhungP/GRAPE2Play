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
