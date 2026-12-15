package com.grape.play

import org.junit.Assert.*
import org.junit.Test

/**
 * 3.8.4 — hai lỗi giao diện. KHÔNG có test UI/Compose/thiết bị thật (thư viện compose-ui-test không có sẵn khi build offline):
 * chỉ kiểm các khối THUẦN mà mã giao diện thật sự dùng (bitPerfectShown / signalOf / OutsideTap) bằng đúng chuỗi sự kiện của từng kịch bản.
 */
class UiFix384Tests {
    // ---------------------------------------------------------------- Bit-perfect (điện thoại)
    private fun res(st: BitPerfect.Status, lv: BitPerfect.VerLevel = BitPerfect.VerLevel.NONE) =
        BitPerfect.Result().also { it.status = st; it.level = lv }

    @Test fun bitPerfect_shownOnlyWhenVerified() {
        assertTrue(bitPerfectShown(BitPerfect.Status.VERIFIED))
        assertFalse("NOT_VERIFIED phải ẩn", bitPerfectShown(BitPerfect.Status.NOT_VERIFIED))
        assertFalse("UNKNOWN (chưa phát/chưa có dữ liệu) phải ẩn", bitPerfectShown(BitPerfect.Status.UNKNOWN))
        assertFalse("NOT_BIT_PERFECT phải ẩn", bitPerfectShown(BitPerfect.Status.NOT_BIT_PERFECT))
    }

    @Test fun bitPerfect_everyStatusCovered() {
        // Thêm trạng thái mới vào enum mà quên quyết định hiển thị → test này nhắc.
        val shown = BitPerfect.Status.values().filter { bitPerfectShown(it) }
        assertEquals(listOf(BitPerfect.Status.VERIFIED), shown)
    }

    @Test fun signalOf_greenOnlyForVerified_labelsUnchanged() {
        assertEquals(Grade.GREEN to "BIT-PERFECT VERIFIED", signalOf(res(BitPerfect.Status.VERIFIED, BitPerfect.VerLevel.END_TO_END)))
        assertEquals(Grade.GREEN to "VERIFIED – USER", signalOf(res(BitPerfect.Status.VERIFIED, BitPerfect.VerLevel.USER_CONFIGURATION)))
        assertEquals(Grade.GREEN to "VERIFIED – CONFIG", signalOf(res(BitPerfect.Status.VERIFIED, BitPerfect.VerLevel.CONFIGURATION)))
        assertEquals(Grade.YELLOW to "NOT VERIFIED", signalOf(res(BitPerfect.Status.NOT_VERIFIED)))
        assertEquals(Grade.YELLOW to "UNKNOWN", signalOf(res(BitPerfect.Status.UNKNOWN)))
        assertEquals(Grade.RED to "NOT BIT-PERFECT", signalOf(res(BitPerfect.Status.NOT_BIT_PERFECT)))
        for (st in BitPerfect.Status.values()) assertEquals("hiển thị ⇔ màu xanh", bitPerfectShown(st), signalOf(res(st)).first == Grade.GREEN)
    }

    // ---------------------------------------------------------------- Menu bài hát mở bằng nhấn-giữ chuột
    private val slop = 8f

    /** Test A: nhấn giữ → menu mở → nhả. Cửa sổ menu chỉ thấy UP (DOWN thuộc cửa sổ danh sách). Không được đóng. */
    @Test fun testA_releaseAfterLongPress_strayUp_doesNotDismiss() {
        val t = OutsideTap(slop)
        assertFalse(t.onUp())
    }

    /** Test B: giữ rất lâu: không có đầu vào thời gian nào → kết quả không phụ thuộc thời gian giữ; vẫn không đóng, cả khi UP lạc đến nhiều lần/ kèm CANCEL. */
    @Test fun testB_longHold_strayEvents_neverDismiss() {
        val t = OutsideTap(slop)
        t.onCancel(); assertFalse(t.onUp()); assertFalse(t.onUp())
        t.onMove(100f, 100f); assertFalse(t.onUp())   // di chuột khi chưa nhấn
    }

    /** Test C: sau khi nhả (UP lạc), nhấn vào một MỤC menu: mục xử lý và đánh dấu đã dùng → không phải "ra ngoài". */
    @Test fun testC_afterStrayUp_clickOnItem_isNotOutside() {
        val t = OutsideTap(slop)
        assertFalse(t.onUp())                  // nhả của lần nhấn giữ
        t.onMove(300f, 200f)                   // di chuyển con trỏ tới mục
        t.onDown(300f, 200f)                   // nhấn vào mục: mục đã consume → lớp nền thấy isConsumed
        t.onCancel()
        assertFalse(t.onUp())                  // nhả trên mục → không đóng bằng đường "ra ngoài"
    }

    /** Test D: sau khi nhả, nhấn ra ngoài (đủ DOWN+UP) → đóng đúng một lần. */
    @Test fun testD_afterStrayUp_pressOutside_dismissesOnce() {
        val t = OutsideTap(slop)
        assertFalse(t.onUp())
        t.onDown(10f, 10f)
        assertTrue(t.onUp())
        assertFalse("lần nhả tiếp theo không được đóng thêm", t.onUp())
    }

    @Test fun testD2_dragAwayBeforeRelease_isNotATap() {
        val t = OutsideTap(slop)
        t.onDown(10f, 10f); t.onMove(10f + slop * 3, 10f)
        assertFalse(t.onUp())
    }

    @Test fun testD3_smallJitter_isStillATap() {
        val t = OutsideTap(slop)
        t.onDown(10f, 10f); t.onMove(12f, 11f)
        assertTrue(t.onUp())
    }

    // ---------------------------------------------------------------- Thiết kế cũ vs mới theo luật của nền tảng
    /** Thiết kế ≤ 3.8.3: hộp thoại vẫn setCanceledOnTouchOutside(true) → UP/OUTSIDE lạc đóng menu. (Mô hình luật AOSP, không phải chạy trên thiết bị.) */
    @Test fun legacyDesign_platformClosesOnStrayUpOrOutside() {
        assertTrue(PlatformTouchRule.closes(PlatformTouchRule.UP, outsideBounds = true, cancelOnTouchOutside = true))
        assertTrue(PlatformTouchRule.closes(PlatformTouchRule.OUTSIDE, outsideBounds = true, cancelOnTouchOutside = true))
    }

    /** Thiết kế 3.8.4: dismissOnClickOutside = false → nền tảng không bao giờ đóng theo chạm; chỉ OutsideTap (cần DOWN) hoặc Back. */
    @Test fun newDesign_platformNeverClosesOnTouch() {
        assertFalse(PlatformTouchRule.closes(PlatformTouchRule.UP, outsideBounds = true, cancelOnTouchOutside = false))
        assertFalse(PlatformTouchRule.closes(PlatformTouchRule.OUTSIDE, outsideBounds = true, cancelOnTouchOutside = false))
    }
}
