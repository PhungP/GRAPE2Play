# Giai đoạn 5 – Checklist hồi quy USB DAC trên Android 12

Bản kiểm: `v3.8.2-s5` (APK `GRAPE2Play-3.8.2-s5.apk`; commit ghi ở trang release). Gồm bộ lọc phím HID của USB DAC, sửa khôi phục đầu ra (Giai đoạn 3), bộ lọc phím media tự lặp (`MediaKeyPolicy`) và nút chẩn đoán S4. Tác dụng phụ đã biết: giữ phím Next/Previous không còn tự lặp (chỉ nhận lần nhấn đầu).
Mọi kết quả dưới đây chỉ có giá trị khi ghi rõ: APK/commit, thiết bị, phiên bản Android, DAC, hành động, kết quả. Bản này KHÔNG có nút nhật ký phím (S0d): kết quả là quan sát của người test.

## Thông tin người test điền một lần
| Mục | Giá trị |
|---|---|
| APK / commit | v3.8.2-s5 / (xem trang release) |
| Thiết bị | Samsung Galaxy Note 10 Plus |
| Android | 12 |
| DAC | CX31993 (dongle) |
| Có tai nghe 3.5 mm gắn vào DAC? | Có: Castor Pro 2, không có nút trên dây |
| Nguồn nhạc dùng để test (bộ nhớ trong / USB / NAS) | Bộ nhớ trong |

## 14 kịch bản
Ký hiệu kết quả: ĐẠT / KHÔNG ĐẠT / KHÔNG THỬ. Ghi chú ngắn gọn điều quan sát được (có tự phát không, có ngắt quãng không, có báo lỗi không).

| # | Hành động | Kết quả mong đợi | Kết quả | Ghi chú |
|---|---|---|---|---|
| 1 | Cắm DAC trước, rồi mở app | App mở bình thường; không tự phát; nhận ra DAC | ĐẠT | Người test ghi “bình thường” |
| 2 | Cắm DAC khi app đang ở trước (foreground), trạng thái Dừng | Không tự phát | ĐẠT | Người test ghi “bình thường” |
| 3 | Cắm DAC khi app ở nền (background) | Không tự phát; nút điều khiển trên thông báo còn dùng được | ĐẠT | Người test ghi “bình thường” |
| 4 | Cắm DAC khi đang Phát | Không tự dừng/tự phát lại bất thường; không ngắt tiếng kéo dài | ĐẠT | Người test ghi “bình thường” |
| 5 | Cắm DAC khi đang Tạm dừng (Paused) | Vẫn Tạm dừng | ĐẠT | Người test ghi “bình thường” |
| 6 | Cắm DAC khi đang Dừng (Stopped) | Vẫn Dừng | ĐẠT | Người test ghi “bình thường” |
| 7 | Rút DAC khi đang phát | Tự tạm dừng (không phát ra loa); không sập app; cắm lại rồi bấm Phát được | ĐẠT | Người test ghi “bình thường” |
| 8 | Cắm/rút liên tục ~10 lần (cách nhau vài giây) | Không tự phát; không sập; điều khiển còn hoạt động; không báo lỗi lặp | ĐẠT | Người test ghi “bình thường” |
| 9 | Sau hotplug: Phát / Tạm dừng / Dừng | Cả ba lệnh hoạt động đúng | ĐẠT | Người test ghi “bình thường” |
| 10 | Next / Previous | Chuyển bài đúng | ĐẠT | Người test ghi “bình thường” |
| 11 | Nhấn giữ phím media (nút tai nghe/Bluetooth/bàn phím) | Không đảo Phát/Dừng liên tục (chỉ nhận lần nhấn đầu). Ghi rõ nguồn phím (tai nghe/Bluetooth/bàn phím/DAC). | KHÔNG THỬ | Tai nghe không có nút; chưa thử nguồn phím khác (Bluetooth/bàn phím) |
| 12 | Phát liên tục ≥ 30 phút (ghi giờ bắt đầu/kết thúc) | Không dừng, không lỗi | ĐẠT | Người test báo “OK” (30 phút liên tục); không có log |
| 13 | Nghe kiểm tra ngắt quãng/giật trong lúc 12 | Không ngắt quãng. Nếu có: ghi thời điểm | ĐẠT | Người test báo “OK”; không nghe ngắt quãng |
| 14 | Sau recovery (kịch bản 7 rồi cắm lại, bấm Phát): vị trí phát | Tiếp tục gần vị trí cũ, không về đầu bài | ĐẠT | Người test báo “OK”; không ghi vị trí cụ thể |

## Kiểm tra thêm (không phải USB)
Bản này chỉ chạm HID và `Playback` (khôi phục đầu ra). Kiểm nhanh không hồi quy: phát bộ nhớ trong, UPnP, Cast, EQ bật/tắt. Android TV: chỉ đọc log, không thao tác.

## Điều kiện đóng v3.8.x (theo roadmap)
Không còn autoplay ngoài ý muốn; không mất điều khiển sau hotplug; Playing/Paused/Stopped được bảo toàn; AudioTrack ổn định; không có vòng lặp recovery; không regression local/UPnP/Cast/EQ/TV; có kết quả thực tế trên Android 12. Chưa có kết quả nào trong bảng trên cho đến khi người test điền.


## Trạng thái hiện tại (2026-12-14)
13/14 kịch bản ĐẠT theo người test (1–10, 12–14) trên một thiết bị, một DAC, nguồn bộ nhớ trong; không có log đi kèm, không ghi số liệu đo. Kịch bản 11 KHÔNG THỬ (tai nghe không có nút; chưa thử nguồn phím khác).
Chưa có: kết quả UPnP, Cast, EQ, Android TV (chỉ phần kiểm nhanh không hồi quy); không tái hiện được lỗi mà sửa Giai đoạn 3 nhắm tới nên sửa đó chưa được kiểm chứng trực tiếp; Hi-Res chỉ xác minh tới AudioSink (xem HIRES_STAGE4_ANDROID12.md). Đây KHÔNG phải Hardware Verified.
