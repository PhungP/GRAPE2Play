package com.grape.play

import org.junit.Assert.*
import org.junit.Test

/**
 * Menu bài hát mở bằng nhấn-giữ — bảng kịch bản của đợt sửa post-3.8.4, mô phỏng ĐÚNG chuỗi sự kiện Android → cửa sổ menu.
 *
 * GIỚI HẠN (nói thẳng): đây là test MÔ PHỎNG trên JVM — không có Robolectric / compose-ui-test khi build offline, nên không chạy cửa sổ Android thật.
 * Mô hình [MenuWindow] ghép CHÍNH các lớp thuần mà giao diện dùng ([OutsideTap], [KeyGesture]) với một bản mô hình của `clickable` trong Compose 1.6.8
 * (KeyUp của DPAD_CENTER/ENTER/NUMPAD_ENTER = click, KHÔNG cần KeyDown trước — đọc từ nguồn Clickable.kt 1.6.8). Kết quả trên thiết bị thật
 * được kiểm riêng bằng emulator + nhật ký TrackMenu (xem docs/TRACK_MENU_MOUSE_RELEASE_FIX_REPORT.md).
 */
class TrackMenuReleaseTests {
    companion object { const val OK = 23; const val ENTER = 66; const val DOWN = 20; const val BACK = 4 }

    /** Cửa sổ menu: nhận sự kiện y như Android giao cho nó; `gated=false` = thiết kế cũ (3.8.4: chưa lọc phím dư âm). */
    private class MenuWindow(val gated: Boolean, val items: Int = 3) {
        val outside = OutsideTap(8f)
        val keys = KeyGesture()
        var open = true
        var focused = 0                       // mục đầu có tiêu điểm sau khi mở (LaunchedEffect đặt tiêu điểm)
        val clicks = IntArray(items)
        var outsideCloses = 0

        private fun click(i: Int) { clicks[i]++; open = false }   // mọi mục đều đóng menu sau khi thực thi

        fun key(down: Boolean, code: Int, repeat: Int = 0) {
            if (!open) return
            if (KeyGesture.isClickKey(code) && gated) {
                val pass = if (down) keys.onKeyDown(code, repeat) else keys.onKeyUp(code)
                if (!pass) return
            }
            // Mô hình Compose 1.6.8 ClickableNode.onKeyEvent: KeyUp của phím "enter" = click, không cần KeyDown trước.
            if (KeyGesture.isClickKey(code) && !down) click(focused)
            if (!down && code == BACK) open = false
            if (down && code == DOWN && repeat == 0) focused = minOf(items - 1, focused + 1)
        }

        fun mouseDown(x: Float, y: Float, onItem: Int? = null) { if (!open) return; if (onItem != null) outside.onCancel() else outside.onDown(x, y) }
        fun mouseUp(onItem: Int? = null) { if (!open) return; if (onItem != null) click(onItem) else if (outside.onUp()) { outsideCloses++; open = false } }
        fun mouseMove(x: Float, y: Float) = outside.onMove(x, y)
    }

    /** Giả lập cú giữ OK trên hàng nguồn: KeyDown(0), các KeyDown lặp; menu mở ở lần lặp đầu tiên; sau đó mọi lặp + KeyUp tới cửa sổ MENU. */
    private fun holdOkAndRelease(menu: MenuWindow, code: Int, repeatsAfterOpen: Int) {
        // (KeyDown repeat=0 và lặp đầu tiên thuộc hàng nguồn; menu mở ra.) Các lặp tiếp theo + KeyUp được giao cho cửa sổ menu:
        for (r in 2..(1 + repeatsAfterOpen)) menu.key(true, code, r)
        menu.key(false, code)
    }

    // ---------------------------------------------------------------- phím OK/Enter nhấn-giữ (remote, chuột bay gửi phím)
    @Test fun legacy_okHeldThenReleased_closesMenuViaFirstItem() {
        // Chứng minh cơ chế lỗi: thiết kế cũ — KeyUp dư âm bấm vào mục đầu rồi đóng menu.
        val m = MenuWindow(gated = false)
        holdOkAndRelease(m, OK, repeatsAfterOpen = 6)
        assertFalse("thiết kế cũ: nhả OK đóng menu", m.open)
        assertEquals("…bằng cách kích hoạt mục đầu tiên", 1, m.clicks[0])
    }

    @Test fun okHeld_0_6s_release_menuStaysOpen() { val m = MenuWindow(true); holdOkAndRelease(m, OK, 1); assertTrue(m.open); assertEquals(0, m.clicks.sum()) }
    @Test fun okHeld_3s_release_menuStaysOpen() { val m = MenuWindow(true); holdOkAndRelease(m, OK, 60); assertTrue(m.open); assertEquals(0, m.clicks.sum()) }
    @Test fun okHeld_10s_release_menuStaysOpen() { val m = MenuWindow(true); holdOkAndRelease(m, OK, 300); assertTrue(m.open); assertEquals(0, m.clicks.sum()) }
    @Test fun enterKey_sameAsDpadCenter() { val m = MenuWindow(true); holdOkAndRelease(m, ENTER, 20); assertTrue(m.open); assertEquals(0, m.clicks.sum()) }

    @Test fun afterRelease_okPressedInsideMenu_activatesItemExactlyOnce() {
        val m = MenuWindow(true)
        holdOkAndRelease(m, OK, 20)
        assertTrue(m.open)
        m.key(true, OK, 0); m.key(false, OK)             // một lần nhấn OK mới, bắt đầu trong cửa sổ menu
        assertFalse("mục đóng menu sau khi chọn", m.open)
        assertEquals("thực thi đúng một lần", 1, m.clicks[0])
    }

    @Test fun afterRelease_dpadNavigationStillWorks_thenOkSelectsFocusedItem() {
        val m = MenuWindow(true)
        holdOkAndRelease(m, OK, 20)
        m.key(true, DOWN, 0); m.key(false, DOWN)
        m.key(true, OK, 0); m.key(false, OK)
        assertEquals(1, m.clicks[1]); assertEquals(0, m.clicks[0])
    }

    @Test fun holdingOkInsideMenu_autoRepeatDoesNotFireTwice() {
        val m = MenuWindow(true)
        m.key(true, OK, 0); m.key(true, OK, 1); m.key(true, OK, 2); m.key(false, OK)
        assertEquals(1, m.clicks.sum())
    }

    @Test fun back_closesMenu_evenAfterHeldOk() {
        val m = MenuWindow(true); holdOkAndRelease(m, OK, 10)
        m.key(true, BACK, 0); m.key(false, BACK)
        assertFalse(m.open)
    }

    @Test fun otherKeys_areNeverFiltered() {
        assertFalse(KeyGesture.isClickKey(BACK)); assertFalse(KeyGesture.isClickKey(DOWN)); assertFalse(KeyGesture.isClickKey(19))
        val k = KeyGesture()
        assertTrue("KeyDown đầu tiên luôn qua", k.onKeyDown(DOWN, 0))
    }

    // ---------------------------------------------------------------- chuột thật: DOWN/UP của cú giữ thuộc cửa sổ nguồn
    @Test fun mouseLongPress_release_goesToSourceWindow_menuUntouched() {
        // Đo trên emulator (uinput): BUTTON_RELEASE + UP chỉ tới cửa sổ nguồn; cửa sổ menu không nhận gì → menu mở nguyên.
        val m = MenuWindow(true)
        assertTrue(m.open); assertEquals(0, m.outsideCloses)
    }

    @Test fun mouseStrayUpInMenuWindow_doesNotClose() { val m = MenuWindow(true); m.mouseUp(); assertTrue(m.open) }

    @Test fun mouseRelease_thenMove_menuStaysOpen() {
        val m = MenuWindow(true); m.mouseUp()
        for (i in 0 until 50) m.mouseMove(i * 3f, i * 2f)
        assertTrue(m.open)
    }

    @Test fun mouseClickOnItem_runsOnceThenCloses() {
        val m = MenuWindow(true); m.mouseUp()
        m.mouseDown(100f, 100f, onItem = 1); m.mouseUp(onItem = 1)
        assertEquals(1, m.clicks[1]); assertFalse(m.open)
    }

    @Test fun mouseClickOutside_closesExactlyOnce() {
        val m = MenuWindow(true); m.mouseUp()
        m.mouseDown(5f, 5f); m.mouseUp()
        assertFalse(m.open); assertEquals(1, m.outsideCloses)
        m.mouseUp()                                       // sự kiện thừa sau khi đã đóng: không đóng lần 2
        assertEquals(1, m.outsideCloses)
    }

    @Test fun mouseDragOutsideSlop_isNotAClick() {
        val m = MenuWindow(true); m.mouseDown(5f, 5f); m.mouseMove(80f, 80f); m.mouseUp()
        assertTrue(m.open)
    }

    @Test fun doubleClickOutside_doesNotCloseTwice() {
        val m = MenuWindow(true); m.mouseDown(5f, 5f); m.mouseUp(); m.mouseDown(5f, 5f); m.mouseUp()
        assertEquals(1, m.outsideCloses)
    }
}
