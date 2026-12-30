# Kiểm tra giao diện GRAPE2Play v3.9.3-rc18

Mốc: commit `6f499a0`. Ngày kiểm tra: 30/12/2026. Phần kiểm tra được viết trước khi sửa; kết quả đợt 1 và 2 ở cuối tài liệu. Ảnh chụp chỉ lưu trên máy người phát triển, không đưa lên repo.

## Cách kiểm tra và giới hạn

- Rà mã toàn bộ hộp thoại, Thư viện, TV, Cài đặt, Đang phát.
- Chụp ảnh trên **máy ảo** (bản debug), ảnh ở `docs/ui-audit/before/`. Cỡ đã chụp: điện thoại 360×760 dp (dọc, ngang), màn thấp 360×640 dp, máy tính bảng 800×1280 dp (dọc, ngang).
- Unit test: 324 chạy, 0 lỗi, 2 bỏ qua. Build debug: được. Chưa build release trong đợt này.
- **Chưa thử trên máy thật.**
- **Chưa dựng ảnh:** giao diện TV, tiếng Anh, có DAC (thanh âm lượng, Bit-perfect bật), Hi-Res, DSD, Bluetooth, đám mây/FTP, hộp Cập nhật, Nhật ký, hộp thiết bị. Các mục liên quan ghi "Mã".

Cột "Bằng chứng": **Ảnh** = thấy trên máy ảo (kèm số ảnh). **Mã** = suy từ mã, cần xác nhận.
Cột "Loại": H = hình ảnh, R = co giãn theo màn hình, C = chức năng.

## A. Đang phát (ưu tiên 1)

Mã: `GlassNow.kt` (GlassNowPhone, GlassControls), `BitPerfectDeck.kt`, `MobileApp.kt`.

| ID | Vấn đề | Mức | Loại | Bằng chứng | Đề xuất |
|---|---|---|---|---|---|
| N1 | Điện thoại xoay ngang: thanh nút dưới bị cắt ngang, dòng thiết bị đầu ra nằm ngoài màn (phải cuộn); tên bài sát mép trên | High | R | Ảnh 16 | Bố cục ngang riêng theo chiều cao: giảm cỡ và khoảng cách, ghim thanh nút ở đáy cột phải |
| N2 | Máy tính bảng dọc: khoảng trống lớn (hơn 200 dp) giữa ảnh bìa và tên bài; bìa bị giới hạn 640 dp, điều khiển dồn xuống đáy | High | R | Ảnh 18 | Canh cả cụm bìa + điều khiển theo chiều cao, giới hạn bề rộng cụm điều khiển bằng bề rộng bìa |
| N3 | Máy tính bảng ngang: bìa chiếm khoảng 60% bề ngang, cột điều khiển nhỏ, dải nút kéo lệch trọng tâm | Medium | R | Ảnh 19 | Chia tỉ lệ hai cột, giới hạn bìa |
| N4 | Lề ngang không thống nhất: bìa 8 dp, chữ và thanh tiến trình 20 dp, thanh menu 14 dp | Medium | H | Ảnh 03, 14 | Một token lề; bìa và thanh nút thẳng mép nhau |
| N5 | Khoảng trống giữa hàng nút phát và thanh nút dưới: chỗ 36 dp giữ cho thanh âm lượng DAC, trống khi không có DAC | Medium | H | Ảnh 03, 17 | Giữ nguyên vị trí nút (không nhảy khi cắm DAC), chia lại khoảng cách trên và dưới chỗ giữ |
| N6 | Màn thấp: bìa còn khoảng 63% bề ngang; nút ⌄ và trái tim co theo bìa nên rất nhỏ | Medium | R | Ảnh 17 | Đặt sàn cỡ hiển thị 32 dp cho hai nút; giảm cỡ chữ và nút phát ở màn thấp |
| N7 | Dòng "Đang đưa ra" chữ rất nhỏ, vùng bấm thấp | Low | H | Ảnh 17 | Chữ tối thiểu 12 sp, tăng đệm dọc |
| N8 | Classic: tên bài hiện tên file (`long_title`), tên thật bị dồn xuống dòng phụ 2 dòng | Medium | C | Ảnh 14 | Dùng tên trong thẻ như giao diện Mặc định. **Đổi hành vi cũ, cần bạn duyệt** |

## B. Hộp thoại, menu, popup

| ID | Thành phần, vị trí | Vấn đề | Mức | Loại | Bằng chứng | Đề xuất |
|---|---|---|---|---|---|---|
| D1 | Thêm bài vào playlist, `PlaylistsPage.kt:124` | Hàng chip không xuống dòng: "Đã chọn (0)" bị cắt còn "Đã…", "Chọn hết" và "Bỏ chọn" **mất hẳn** | **Critical** | R, C | Ảnh 24 | `FlowRow`; hộp gần toàn màn trên điện thoại |
| D2 | `DialogFrame`, `DialogUi.kt:55` | Nền gần như không bị làm tối, chữ phía sau lẫn với hộp Thông tin | High | H | Ảnh 04 | Làm tối nền như các hộp khác |
| D3 | Mọi hộp thoại | Nhiều kiểu khung: bo góc, tiêu đề (hoa giãn chữ / serif), nút đóng (chữ góc phải / ✕ / chữ giữa dưới) | High | H | Ảnh 04, 05, 24 | Một khung chung (bo 20 dp, nền, lớp tối, tiêu đề, hàng nút); TV giữ nguyên |
| D4 | Lọc thể loại/nghệ sĩ, `PlaylistsPage.kt:55` | `dlgFrac(0.4)` trên điện thoại chỉ rộng khoảng 150 dp | High | R | Mã | Dùng cỡ hộp điện thoại |
| D5 | Cập nhật app, `Updater.kt:262` | Không cuộn, không giới hạn cao; xoay ngang có thể mất nút | High | R | Mã | Cuộn nội dung, ghim hàng nút |
| D6 | Trạng thái Bit-perfect và hộp thiết bị (`BitPerfectUi.kt`, `Device*Ui.kt`) | Điện thoại dùng khung kiểu TV, hành động là chữ rời, chữ 11–12 sp | Medium | H | Mã | Khung và nút kiểu điện thoại |
| D7 | Hàng chờ, `MobileApp.kt:440` | Nút "Trộn" to hơn mức cần, ép hàng tiêu đề | Low | H | Ảnh 05 | Tiêu đề 1 dòng co giãn, nút nhỏ |
| D8 | Nguồn hiển thị, `LibraryExtras.kt:30` | Danh sách cố định 220 dp; nút ▲▼ nhỏ | Medium | R | Mã | Cao theo màn; vùng bấm 48 dp |
| D9 | Menu bài hát, Nhật ký | Nút "Đóng" vàng đặc nổi hơn hành động; khung log cố định 220 dp | Low | H | Mã | Nút phụ; cao theo màn |

## C. Thư viện và duyệt nhạc (điện thoại, máy tính bảng)

| ID | Màn, vị trí | Vấn đề | Mức | Loại | Bằng chứng | Đề xuất |
|---|---|---|---|---|---|---|
| L1 | `MobileApp.kt:264` | "Trộn & phát / Ngẫu nhiên" của toàn thư viện hiện cả ở tab Thư mục, Playlist, chi tiết album; dễ tưởng là phát mục đang xem | High | C | Ảnh 01 (tab Thư mục), Mã | Chỉ hiện ở các tab toàn thư viện |
| L2 | `Library.kt:166` (`rootLabel`) | Điện thoại hiện "Đã quét: **TV**: 10037" (bộ nhớ máy bị gọi là TV) | High | C | Ảnh 01 | Gọi "Bộ nhớ máy" trên điện thoại |
| L3 | `FolderBrowser.kt:324` | Tên thư mục và 4 nút chung một hàng | High | R | Mã | Tên một hàng, nút xuống hàng |
| L4 | `SourcesPage.kt:~150` | Tên nguồn và tới 4 nút một hàng | High | R | Mã | Nút xuống hàng riêng |
| L5 | `SourcesPage.kt:159` | "Xoá" nguồn không hỏi lại, sát "Quét lại" | High | C | Mã | Hộp xác nhận. **Đổi hành vi, cần duyệt** |
| L6 | Đầu trang Thư viện | Nhiều tầng (menu, hàng biểu tượng nửa trống, chip, tab, đếm, 2 nút lớn): nội dung bắt đầu ở khoảng nửa màn | Medium | H | Ảnh 01 | Gộp hàng đếm với biểu tượng, nút thấp hơn |
| L7 | 12 tab, `MobileApp.kt:249` | Không tự cuộn tới tab đang chọn; chữ bị cắt ở mép | Medium | C | Ảnh 01, Mã | Cuộn tới tab chọn, mờ dần ở mép |
| L8 | Chi tiết album, playlist | Không có nút quay lại (album); tới 8 nút chữ (playlist) | Medium | C, H | Mã, ảnh 23 | Nút ‹; giữ 3 nút chính, còn lại vào ⋯ |
| L9 | Chip, nút chữ, ▲▼ | Vùng bấm khoảng 26–32 dp | Medium | C | Mã | Tối thiểu 44–48 dp, không đổi TV |
| L10 | Ô tìm, ô tên playlist | Không viền, giống chữ thường ("(trống) — bấm để nhập") | Medium | H | Ảnh 24 | Ô có viền, biểu tượng |
| L11 | Máy tính bảng | Hai nút Trộn kéo dài hết chiều ngang; Đầu ra/Nguồn một cột không giới hạn rộng | Medium | R | Mã | Giới hạn 720 dp hoặc hai cột |

## D. Cài đặt, Đầu ra

| ID | Màn, vị trí | Vấn đề | Mức | Loại | Bằng chứng | Đề xuất |
|---|---|---|---|---|---|---|
| S1 | `OptionCard`, `Ui.kt:54` | Mô tả bị cắt "…" ở mọi thẻ dài (Mặc định hệ thống, Bluetooth, Verified Devices) | High | H | Ảnh 20 | Mô tả 3 dòng, tiêu đề 2 dòng |
| S2 | Thẻ DSD, `SoundScreen.kt` | Chú thích S/PDIF, DoP (cả cảnh báo tiếng to) và nhãn DoP bị cắt | High | H | Ảnh 11 | Bỏ giới hạn dòng, lời riêng cho điện thoại |
| S3 | `GhostButton`, `PrimaryButton`, `Ui.kt:75` | Nhãn dài bị cắt | Medium | R | Mã | Cho 2 dòng |
| S4 | Nút chữ trơn (Nhật ký, Cập nhật, Mở công cụ) | Trên cảm ứng nhìn như chữ thường | Medium | H | Mã | Một kiểu nút phụ chung |
| S5 | Trang Cài đặt | Danh sách dài không chia nhóm, EQ chiếm giữa trang | Medium | H | Ảnh 09, 11 | Nhãn nhóm; EQ thu gọn được |
| S6 | Nút Quay lại ở Đầu ra | Luôn về Thư viện dù mở từ Cài đặt/Đang phát | Medium | C | Mã | Nhớ màn gọi. **Đổi điều hướng, cần duyệt** |
| S7 | Chữ phụ trên điện thoại | Hệ số chữ 0,8 làm chú thích còn 10–11 sp | Medium | H | Mã, ảnh 09 | Sàn 12 sp |
| S8 | Điện thoại không có thẻ "Phát liên tục" (chỉ TV có) | Chưa rõ có chủ ý | Low | C | Mã | Bạn quyết định |

## E. TV (chỉ rà mã, chưa dựng ảnh)

| ID | Vấn đề | Mức | Loại | Đề xuất |
|---|---|---|---|---|
| T1 | Lề 40×28 trên khung 1560×877 (khoảng 3%), dưới vùng an toàn 5%; có thể bị cắt trên TV overscan | Medium | R | Lề khoảng 56×40 |
| T2 | Chữ 10–13 trong hộp chọn bài, chọn nguồn, thông số | Medium | H | Sàn 14 |
| T3 | Chi tiết album: bìa 180 + tiêu đề 44 làm danh sách còn ít dòng | Low | H | Bìa nhỏ hơn |
| T4 | Nút tim 38 dp nhỏ; thanh bên 9 mục khá chật | Low | H/R | Tim 48 dp; kiểm tra bằng ảnh |

Focus D-pad đọc trong mã thấy ổn; chưa thử bằng điều khiển thật.

## Danh mục màn hình

- **Điện thoại/máy tính bảng:** Đang phát (Mặc định, Classic), Thư viện (Thư mục, Album, Nghệ sĩ, Nghệ sĩ album, Năm, Thể loại, Bài hát, Mới thêm, Lịch sử, Playlist, Yêu thích, Thói quen, Tìm nhanh), chi tiết nhóm, Thêm nguồn, đăng nhập đám mây, chọn thư mục, Đầu ra, Cài đặt, thanh menu trên/bên, thanh phát mini.
- **Hộp thoại:** Thoát, chạy ngầm, chọn đầu ra, bật Bit-perfect, âm lượng lớn, lỗi phát, nguồn hiển thị, Nhật ký, menu bài hát, thêm vào playlist, chọn bài, lọc, Thông tin, Ảnh bìa, Tìm nhanh, mật khẩu, trạng thái Bit-perfect, quản lý/danh mục/xác minh thiết bị, Cập nhật, Hàng chờ, Phổ tần, About, âm lượng DAC.
- **TV:** Thư viện, chi tiết, Yêu thích, Playlist, Nguồn, Đầu ra, Đang phát, thanh bên, kênh trang chủ.

## Token đề xuất (dùng dần khi sửa, không thay hàng loạt)

- Khoảng cách: 4 / 8 / 12 / 16 / 24 dp. Lề trang điện thoại 16 dp; TV 56×40.
- Bo góc: 8 (chip), 12 (thẻ), 20 (hộp thoại, thanh nổi).
- Chữ điện thoại: sàn 12 sp. Vùng bấm: sàn 48 dp.

## Đợt sửa đề xuất

1. **Lỗi rõ:** D1, N1, L2, S1, S2, D2.
2. **Đang phát:** N2–N7.
3. **Hộp thoại đồng bộ:** D3–D9.
4. **Thư viện, Cài đặt:** L1, L3, L4, L6–L11, S3–S5, S7.
5. **TV:** T1–T4, sau khi có ảnh TV.

**Cần bạn quyết định:** N8 (tên bài ở Classic), L5 (hỏi lại khi xoá nguồn), S6 (nút Quay lại), S8 (Phát liên tục trên điện thoại).

## Đã sửa: đợt 1 và 2 (30/12/2026, commit `6c1a9eb`, phát hành trong 3.9.3)

Ảnh sau sửa: `docs/ui-audit/after/`.

| Mục | Kết quả | Bằng chứng trên máy ảo |
|---|---|---|
| D1 | Hàng chip xuống dòng, đủ "Chọn hết" và "Bỏ chọn"; hộp rộng hơn trên điện thoại | Ảnh 24 |
| D2 | Nền sau hộp Thông tin tối đi, hộp đục | Ảnh 04 |
| L2 | "Đã quét: Bộ nhớ máy" (TV vẫn ghi "TV") | Ảnh 01 |
| S1 | Mô tả thẻ tối đa 3 dòng (TV giữ 1 dòng) | Ảnh 20 |
| S2 | Chú thích DSD, DoP hiện đủ | Ảnh 11 |
| N1 | Điện thoại xoay ngang: đủ thanh nút và dòng đầu ra | Ảnh 16 |
| N2 | Máy tính bảng dọc: cụm bìa và điều khiển canh giữa, thẳng mép | Ảnh 18 |
| N3 | Máy tính bảng ngang: hai cột cân đối hơn | Ảnh 19 |
| N4 | Thanh nút thẳng mép ảnh bìa ở 360×760 dp; chữ và thanh tiến trình lùi 8 dp | Ảnh 03, 14 |
| N5 | Chỉ giãn thêm quanh thanh tiến trình khi màn cao từ 780 dp; **chưa có ảnh ở cỡ này** | Mã |
| N6 | Màn thấp: chữ và nút phát nhỏ lại, bìa lớn hơn; nút trên bìa tối thiểu 30 dp | Ảnh 17 |
| N7 | Dòng đầu ra chữ 12 sp, vùng bấm cao hơn | Ảnh 03 |

Unit test 324 chạy, 0 lỗi, 2 bỏ qua; build debug được. Chưa build release, chưa thử máy thật, chưa thử có DAC (thanh âm lượng) và TV.
