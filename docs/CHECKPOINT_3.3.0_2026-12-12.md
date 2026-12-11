# GRAPE2Play — Checkpoint sau bản 3.3.0 (2026-12-12)

Tài liệu để tiếp tục dự án trong ngữ cảnh mới. Chỉ ghi sự thật đã kiểm chứng; mục chưa kiểm chứng được đánh dấu. Không chứa mật khẩu/khoá/IP/đường dẫn khoá ký. Bổ sung cho `CHECKPOINT_3.0.5_2026-11-27.md` (ràng buộc kiến trúc, quy trình, audit vẫn còn hiệu lực).

## 1. Trạng thái
- Repo `PhungP/GRAPE2Play`, nhánh `main`, HEAD `4edde49` = `origin/main`, cây sạch. Tag `v3.3.0`; Release công khai (Latest), 1 asset `GRAPE2Play-3.3.0.apk`, SHA-256 `9d581993812a28ede7b3f07b4390ac586b44508771e1501c28c555dbe36b3f8e` (đã tải lại và đối chiếu khớp). Chứng chỉ khớp `853ecf48…06f4` (người dùng xác nhận `CERT MATCH: OK`). `versionCode 126 / 3.3.0`.
- Test: `./run_core_tests.sh` → passed=10416 failed=0; Gradle release build + unit test OK. Chưa có kiểm thử trên thiết bị thật cho các mục 3.2.0–3.3.0.

## 2. Các bản gần đây
- **3.2.0** (123): menu AI gọn khi đã có khoá AI (`Ai.hasKey`).
- **3.2.1** (124): đăng nhập Drive/OneDrive trực tiếp trên điện thoại (không bắt buộc QR), chừa vùng thanh hệ thống (`WindowInsets.systemBars ∪ displayCutout`), SMB đọc lại khi rớt.
- **3.2.2** (125): sửa phát SMB "DiskShare has already been closed" (`Smb.reset(id, bad)` chỉ reset khi share còn là bản hiện tại; soTimeout 0).
- **3.3.0** (126):
  - Ảnh bìa tách khỏi AI: `CoverSearch.kt` (Deezer, iTunes, MusicBrainz→Cover Art Archive), `MediaTools.kt` (UI: Cài đặt ▸ "Ảnh bìa & lời bài hát", bài đang phát, album thiếu bìa, lưu bằng `Covers.setUser`). `AiCover.kt` đã xoá; menu AI không còn mục bìa.
  - Truy vấn có dấu/không dấu: `TextFold`, `MediaQuery` (thuần Java, có test `MediaToolsTests` MT-1..23).
  - Lời bài hát không AI: LRCLIB trong `MediaTools.kt` (`LyricsSearch`), lưu `UserLyrics`, `Lyrics.load` ưu tiên lời người dùng đã xác nhận; làm sạch bằng `LyricsText`.
  - Nguồn "Link Google Drive công khai" (type `gdlink`, đường dẫn `gl://`): `DriveLink` (nhận link), `PublicDriveHtml` (đọc trang `embeddedfolderview`), `PublicDrive.kt` (list + URL tải `drive.usercontent.google.com/download?...confirm=t`), `HttpReader(rejectHtml)` từ chối trang HTML thay vì phát rác; `Cloud.isLink`, nhánh quét ở `Library.kt`, form ở `SourcesPage.kt`.

## 3. Chưa kiểm chứng / rủi ro đã biết
- Giao diện mới (công cụ bìa/lời, form link Drive, thanh hệ thống, đăng nhập trực tiếp) chưa xem trên điện thoại/tablet/TV thật.
- Drive công khai: định dạng trang Google đoán theo cấu trúc thường gặp, chưa thử với thư mục thật; Google có thể giới hạn lượt tải/đổi định dạng.
- Quét thư viện lớn để tìm album thiếu bìa có thể chậm (chưa đo). Không khẳng định cải thiện hiệu năng nào.
- Đã gọi thử bằng curl: Deezer, iTunes, LRCLIB, MusicBrainz trả dữ liệu đúng cấu trúc app đọc (ngày 2026-12-11). Nguồn ảnh qua mzstatic chưa thử tải độ phân giải cao.
- Lỗi SMB 3.2.1/3.2.2 chưa xác nhận trên NAS thật của người dùng báo lỗi.

## 4. Quy trình phát hành (nhắc lại)
`build/release_local.sh` (git-ignored; người dùng tự gõ mật khẩu ở tab Terminal; không bao giờ hỏi/ghi mật khẩu) → xác minh `CERT MATCH` → commit (kết thúc bằng dòng `Co-Authored-By`) → push `main` → `git tag -a vX` + push tag → `gh release create --draft --verify-tag --notes-file` (ghi chú = mục đầu `RELEASE_NOTES.md` tới dòng `---` đầu tiên) → `gh release upload --clobber` (thử lại) → `gh release edit --draft=false --latest` → tải lại và so SHA-256. Chỉ commit/push/tag/release khi người dùng yêu cầu rõ. Cập nhật: `app/build.gradle.kts`, `RELEASE_NOTES.md` (mới ở trên), `CHANGELOG.md` (mới ở dưới), `docs/RELEASE_READINESS.md`, `TEST_REPORT.md`.

## 5. Ràng buộc (giữ nguyên)
Không đổi audio engine/decoder/DSP/bit-perfect/UPnP/Cast/USB DAC/định tuyến đầu ra; Sleep Timer & Fade Out đã gỡ có chủ ý; không đổi applicationId/khoá ký; không commit .apk/keystore/IP LAN; không cài/gỡ/chạm TV hoặc thiết bị mạng nếu chưa được phép; báo cáo trung thực (unit vs thiết bị thật), không đánh dấu Passed cho mục phần cứng.

## 6. Việc có thể làm tiếp (chưa ai yêu cầu)
- Thử thật: Drive công khai, quét bìa trên thư viện lớn, giao diện mới trên điện thoại/TV, SMB trên NAS.
- Các mục audit còn mở ở checkpoint 3.0.5 (lưu hàng đợi, tìm kiếm thư viện, publish tiến độ quét…) — chỉ làm khi người dùng chọn.
