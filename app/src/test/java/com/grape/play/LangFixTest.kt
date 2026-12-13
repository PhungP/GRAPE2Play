package com.grape.play

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test

/** Giao diện English không được lẫn tiếng Việt ở các chuỗi/lỗi đã rà soát (3.3.1). Chạy bằng `gradle :app:testDebugUnitTest`. */
class LangFixTest {
    @Before fun en() { Lang.en.value = true }
    @After fun vi() { Lang.en.value = false }

    private fun noViLog(s: String) { val r = LogLang.localize(s); assertFalse("còn tiếng Việt trong nhật ký: «$s» → «$r»", LogLang.hasVi(r)) }
    private fun noVi(s: String) { val r = Lang.tr(s); assertFalse("còn tiếng Việt: «$s» → «$r»", LogLang.hasVi(r)) }

    @Test fun uiStrings() {
        listOf(
            "♥  Bỏ yêu thích", "⏭  Phát tiếp theo", "✕  Xoá các bài phía trên (3 bài)", "✕  Xoá khỏi playlist “Jazz”",
            "Lịch sử nghe · 40 lần (hiện 25 gần nhất còn trong thư viện)", "Đổi tên", "12 bài · cập nhật tự động",
            "Điều khiển TV", "Mã PIN không đúng. Xem lại mã trong Cài đặt trên TV.", "Không kết nối được tới 192.168.1.5.",
            "Đang chờ xác nhận trên điện thoại…", "Đọc cả thư mục được chia sẻ", "ẢNH BÌA & LỜI BÀI HÁT",
            "Phát trên TV hoặc stream tới Network Player", "Không thấy thiết bị nào. Kiểm tra thiết bị và máy cùng mạng Wi-Fi/LAN, rồi quét lại.",
            "Đã quét: 120 bài · giữ 3 bài chưa xác nhận được", "Quét chưa đầy đủ: 120 bài", "Đang xoá nguồn NAS…",
            "Thông tin bài hát", "🔍 Tìm ảnh bìa", "THÔNG TIN FILE", "Đang tải và đo 7 ảnh…", "Lỗi: không rõ",
            "Thiết bị đầu ra đã chọn bị rút — đã tạm dừng. Cắm lại thiết bị hoặc chọn đầu ra khác rồi bấm phát.",
            "📱 Nhập bằng điện thoại (quét mã QR)", "Đổi mã thất bại: timeout. Mã chỉ dùng được một lần — bấm “Đăng nhập Google” làm lại.",
        ).forEach(::noVi)
    }

    @Test fun logAndErrorLines() {
        listOf(
            "quét NAS: COMPLETE · 120 bài (cache 118) · 450 ms · 2 lỗi · quá thời gian",
            "quét NAS lỗi: timeout — giữ nguyên dữ liệu cũ",
            "Đã xoá 3 bài khỏi hàng đợi", "Đã xoá hết hàng đợi", "xoá khỏi hàng đợi lỗi: boom",
            "mở file lỗi (IOException: x) — kết nối lại và thử một lần nữa: /a/b.flac",
            "SSDP: 9 phản hồi, 4 địa chỉ mô tả khác nhau", "quét unicast 10.0.0.2: 3 phản hồi trong 700 ms", "multicast 10.0.0.2 lỗi",
            "FLAC: CRC16 sai ở khung mẫu 4096 (1152 mẫu) — đã thay bằng im lặng", "FLAC: tệp kết thúc sớm — thiếu 100 mẫu so với STREAMINFO",
            "Google Drive lỗi 403", "không mở được thư mục \"Music\" (cấp 2/3); có 4 thư mục con: A, B", "khoá gemini đã lưu nhưng không giải mã được (khoá bảo mật của máy đã mất) — cần nhập lại; dữ liệu đã lưu được giữ nguyên", "không đọc được kho dữ liệu: x — khoá ghi, giữ nguyên dữ liệu thô (chính=thiếu, sao lưu=hỏng)", "không đọc được kho dữ liệu: x — khoá ghi, giữ nguyên dữ liệu",
            "NAS: trạng thái PLAYING → STOPPED · giao diện=hiện", "dừng vì đạt giới hạn (500 thư mục, 3000 bài)",
        ).forEach(::noViLog)
    }

    @Test fun englishUntouched() { assertEquals("Hello world", Lang.tr("Hello world")) }
}
