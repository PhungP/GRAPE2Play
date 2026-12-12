# Checkpoint 3.3.1 — 2026-12-12

Bản Latest: **v3.3.1 (versionCode 127)**, commit `78353f3`, tag `v3.3.1`. Một asset `GRAPE2Play-3.3.1.apk`, SHA-256 `fc15658a103998413dd2d3092d59140fc998d89aa04f94c823aef11aeb43dc7e` (đã tải lại và đối chiếu). Ký bằng khoá cũ (CERT MATCH OK). Kiến trúc và ràng buộc: xem `CHECKPOINT_3.0.5_2026-11-27.md` và `CHECKPOINT_3.3.0_2026-12-12.md`.

## 3.3.1 thêm gì
- Giao diện English đầy đủ: `LangFix.kt` (UI), `LogLangMore.kt` (log/lỗi, dịch khi hiển thị), `Lang.tr` có bước dự phòng qua `LogLang`.
- Ghi chú phát hành song ngữ: dòng `<!-- EN -->` trong release notes, chọn bằng `ReleaseNotes.java`. Notes 3.3.0 chỉ có tiếng Việt.
- TV: nhập link Google Drive bằng QR (`PhoneInput.kt`, tái dùng `PairServer`); cửa sổ lời bài hát rộng, 2 cột (`LyricsPaged`).
- Nút "Thông tin & lời" ở màn Đang phát, không dùng AI (`TrackInfo.kt`, `Overlay.info`).
- `CoverCache.kt`: lưu kết quả tìm ảnh bìa, trang "Đã tìm, chưa cập nhật", nút tìm trước hàng loạt.
- Test: core 10423 pass; `LangFixTest` (JUnit) có trong gradle.

## Chưa làm / chưa kiểm
- Chưa chạy thử trên TV, điện thoại hay emulator thật: QR, lời rộng, nút Thông tin, CoverCache, tìm hàng loạt.
- `docs/RELEASE_READINESS.md` dòng 3 vẫn ghi v3.3.0 là Latest ("chuẩn bị phát hành"): cần sửa thành v3.3.1 + SHA-256 trên.
- Ứng viên tiếp theo: thử thiết bị thật; bản dịch còn sót ở các mảnh chuỗi; R8 đang tắt; 149 cảnh báo lint.
