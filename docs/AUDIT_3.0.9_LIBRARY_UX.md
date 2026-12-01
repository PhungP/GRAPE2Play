# Kiểm toán 3.0.9 — Thư viện, Playlist, Smart list, hộp chọn bài

Trạng thái: **đợt 1** (sửa lỗi dữ liệu/logic đã xác nhận). Chưa commit. Phần giao diện lớn còn lại ghi ở mục "Chưa làm".

## Lỗi đã xác nhận trong mã 3.0.9
| # | Lỗi | Bằng chứng | Xử lý đợt 1 |
|---|-----|------------|-------------|
| 1 | Hộp chọn bài cắt kết quả: 300 bài khi không tìm, 500 khi tìm; "Chọn hết kết quả" chỉ chọn phần đang hiện | `PlaylistsPage.kt` cũ: `base.take(300)`, `.take(500)`, `shown.forEach` | Viết lại: cuộn lười qua MỌI bài khớp, `SongSearch.searchAll`, chọn hết = mọi bài khớp, giữ lựa chọn khi đổi từ khoá, tab "Đã chọn" để xem/bỏ từng bài, xác nhận khi thêm ≥ 200 bài |
| 2 | "Nghe nhiều/Chưa nghe" tính lượt nghe ngay khi bài bắt đầu (bấm Phát rồi bỏ cũng +1; bài lỗi cũng +1) | `Playback.startProbe → UsageStats.played` | Chỉ tính khi đã phát thật ≥ 30 s (hoặc nửa bài ngắn, tối thiểu 5 s); đếm bằng ticker chỉ chạy khi `playing`; mỗi lần bắt đầu tối đa 1 lượt (`PlayCount`) |
| 3 | "Mới thêm" dựa hoàn toàn vào ngày sửa file; bài NAS/DLNA/đám mây bị loại âm thầm; bài sửa thẻ nhạc trông như mới | `SmartLists.added` lọc `mtime > 0` | Lưu ngày lần đầu thấy (`FirstSeen`, file riêng, tương thích ngược). Bài có sẵn lúc nâng cấp = 0 (không bịa ngày) và dùng mtime nếu là nguồn nội bộ; bài mới (mọi nguồn) có ngày thật. Bài chưa có ngày được đếm và báo trên màn hình, không loại âm thầm |
| 4 | Định nghĩa Hi-res không nhất quán: `AiExtras` dùng `bits > 16`, nơi khác `bits ≥ 24` | grep `bits > 16` | Dùng chung `PlaylistFilter.isHiRes` |

## Quyết định
- **Hi-res** = ≥ 24-bit, > 48 kHz, hoặc DSD (giữ theo Kutit). 20-bit **không** đủ điều kiện (chuẩn Hi-Res Audio chỉ tính 24-bit trở lên); ghi ở đây để đổi một chỗ duy nhất (`PlaylistFilter.isHiRes`) nếu muốn khác.
- **Random**: seed cố định trong một lần mở, chỉ đổi khi bấm "Bốc lại"; không trùng bài (đã có test SL6). Có thể lưu thành playlist qua "＋ Danh sách".
- "Chưa có số liệu" vs "0 lượt": playlist/Smart list dùng `plays == 0` = chưa nghe đủ ngưỡng; chưa tách "không có bản ghi" khỏi 0 vì cùng ý nghĩa với người dùng.

## Rủi ro di cư dữ liệu
- `first_seen.json` mới (không đụng cache thư viện, playlist, lịch sử). Lần chạy đầu sau nâng cấp: mọi bài hiện có ghi 0. Xoá file này chỉ làm "Mới thêm" quay về dùng mtime.
- Lượt nghe cũ giữ nguyên (đã tính theo luật cũ); chỉ lượt mới theo luật mới.

## Test (đợt 1)
`PickerTests`: PK1–PK12 (chọn, trùng, đã có, chọn hết kết quả 12.000 bài, đổi từ khoá, hiệu năng tìm), PC1–PC6 (lượt nghe), AD1–AD6 (ngày thêm), Smart list ở 100/1.000/10.000 bài. Lõi: 10.334 đạt. `:app:testDebugUnitTest :app:assembleDebug` đạt.

## Đợt 2 (đã làm, build đạt, chưa kiểm trên màn hình thật)
- Trang Playlist tách hai khu: "Danh sách thông minh · tự động, không chỉnh sửa" (thẻ có tên, mục đích, số bài, "cập nhật tự động") và "Playlist của bạn · N".
- Bộ lọc gọn: nút "✕ Xoá tất cả lọc" chỉ hiện khi đang lọc; dòng tóm tắt bộ lọc đang bật; nói rõ lọc chỉ để xem, tự tắt khi rời trang; chi tiết playlist hiện "đang xem X/Y bài".
- Playlist: "Nhân đôi" (tên "… (bản sao)", `PlaylistOps.copyName`, có test PO1–PO3) và "Xoá sạch bài" (bấm hai lần). Sắp xếp lại bài đã có sẵn ở menu bài (⬆/⬇), xoá playlist đã có xác nhận hai lần.
- Hộp chọn bài: lọc phạm vi theo Thể loại / Nghệ sĩ (kết hợp với tìm kiếm).
- Lõi 10.337 đạt; `:app:testDebugUnitTest :app:assembleDebug` đạt.

## Chưa làm
- Duyệt hộp chọn bài theo Album/Thư mục/Nguồn; kéo-thả sắp xếp.
- Rà soát D-pad đầy đủ (khôi phục focus sau xoá/đổi tên/lọc/quay lại từ Đang phát); giao diện điện thoại ngang/dọc.
- Ảnh chụp emulator: lần này không có emulator chạy nên **không có ảnh**; không kiểm trên TV thật.

## Ảnh emulator (đợt 2) — docs/screens_emulator/
Emulator Medium_Phone_API_37.0, ngang, ép bố cục TV tạm thời (đã hoàn tác, không nằm trong mã). **Đây không phải kiểm thử TV thật** (không D-pad, không remote, hộp thoại emulator hiển thị chữ lớn hơn TV).
01 Thư viện › Thư mục · 02 Trang Playlist (Smart list + Playlist của bạn) · 03 Chi tiết playlist (Nhân đôi / Xoá sạch bài) · 04 Hộp chọn bài · 05 Hộp chọn bài sau "Chọn hết" (24 bài = 35 trừ 11 đã có).
Phát hiện khi chụp: hộp chọn bài chỉ hiện ~4 dòng vì hai hàng điều khiển → đã gộp thành một hàng (~5,5 dòng); ảnh 04 là sau khi sửa. Playlist thử trên emulator tăng 11 → 13 bài (Alpha Song A/B) trong lúc tôi bấm toạ độ mù. Đã thử tái hiện: chọn 1 bài rồi bấm ngoài hộp/Huỷ thì số bài giữ nguyên (13), đóng/mở hộp nhiều lần cũng không đổi; thêm bài chỉ xảy ra qua nút "＋ Thêm N bài". Không tái hiện được ngoài việc một cú bấm mù trúng nút đó; không thấy lỗi trong mã (`UserPlaylists.addTracks` chỉ được gọi từ nút đó và menu 'Thêm vào playlist…').

## Đợt 3 — tiêu điểm D-pad (emulator, phím DPAD thật qua adb; KHÔNG phải remote TV)
- Lỗi xác nhận: mở một playlist/Smart list bằng OK thì mục vừa bấm biến mất khỏi màn hình và tiêu điểm rơi về cột menu trái (phím kế tiếp trượt trong menu).
- Đã sửa trong `ManageUi.kt`: vào playlist → tiêu điểm ở "▶ Phát" (hoặc "＋ Thêm bài" nếu trống); vào Smart list → "▶ Phát tất cả"; Back → quay về đúng playlist/thẻ vừa mở.
- Kiểm trên emulator: Rail → phải → xuống → OK mở playlist, tiêu điểm vào "Phát"; Back quay lại, tiêu điểm đúng "Playlist cu". Smart list và các màn khác chưa kiểm bằng D-pad.
- Quan sát chưa kết luận: sau khi vào trang bằng chạm rồi bấm D-pad, tiêu điểm nằm ở menu trái (do chạm không đặt tiêu điểm); cần thử trên TV thật với điều khiển thật.

## Đợt 3b — tiêu điểm hộp chọn bài (emulator, DPAD thật)
- Lỗi xác nhận: mở hộp chọn bài không có tiêu điểm nhìn thấy; phím xuống đầu tiên nhảy vào ô tìm kiếm, OK mở bàn phím.
- Đã sửa: mở hộp → tiêu điểm vào dòng kết quả chọn được đầu tiên. Kiểm bằng phím DPAD: OK trên Playlist → trái → OK mở hộp, tiêu điểm ở "Beta Tune A"; OK tích chọn ("Đã chọn (1)", "Thêm 1 bài").
- Lưu ý khi thử: nếu mở bằng chạm chuột (chế độ cảm ứng) thì yêu cầu tiêu điểm không có hiệu lực; trên TV thật không có chế độ cảm ứng nên không ảnh hưởng, nhưng chưa kiểm trên TV thật.
