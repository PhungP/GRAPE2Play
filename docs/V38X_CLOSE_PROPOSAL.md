# Đề xuất đóng giai đoạn v3.8.x (Android 12 USB Audio – Stability)

Trạng thái: ĐÃ DUYỆT ĐÓNG có điều kiện (2026-12-14) với các giới hạn ở mục 7. Việc đưa lên Stable, gộp `main` hoặc đẩy nhánh khác CHƯA được duyệt. Nhánh `fix-3.8.2-media-key-repeat`, pre-release `v3.8.2-s5` (versionCode 158 chỉ khi build; mã nguồn giữ 144 / 3.8.1). Dòng code: kế thừa tag `v3.8.1`.
Phạm vi: Android 12. Không có công việc Android 14+ BIT_PERFECT. KHÔNG phải Hardware Verified.

## 1. Nguyên nhân gốc
Autoplay khi cắm tai nghe/DAC: HID của dongle CX31993 báo `MEDIA_PLAY_PAUSE` kẹt/nhấp nháy sau khi cắm lại (~2–7 s). Cú nhấn đầu (`repeatCount == 0`) đi vào `Playback.toggle` thành lệnh Phát. Bằng chứng: nhật ký phím + `PWR=true … handleMediaKey` (S0d/S0f). Nguyên nhân phần cứng của việc kẹt phím CHƯA được chứng minh.
Lỗ hổng thứ hai (đọc code, chưa tái hiện): `retryAfterFailure()` gọi `exo.play()` khi có sự kiện thiết bị sau một lỗi phát.

## 2. Thay đổi (so với v3.8.1)
- `HidKeyGate`, `HidAttachQuarantine`, `HidMediaKeys`: phím media từ HID của USB DAC chỉ nhận cú bấm ngắn, bỏ 10 s sau khi cắm. Phím nguồn khác không đổi.
- `MediaKeyPolicy`: phím media tự lặp chỉ nhận lần đầu (tác dụng phụ: giữ Next/Previous không tự lặp).
- `DeviceRecovery` + sửa `retryAfterFailure()`: không còn ép `play()`; tối đa 3 lần tự khôi phục theo sự kiện thiết bị.
- `HiResProbe`, `HwParams`: nút chẩn đoán Hi-Res chỉ đọc (không đổi hành vi).
Không đụng: audio engine, decoder, DSP, bit-perfect, UPnP, Cast, định tuyến USB, PlaybackService, OAuth, Media3, quét thư viện.
Diff: 18 file, +459/−6 (`git diff v3.8.1..HEAD`).

## 3. Build và test
- `:app:testDebugUnitTest :app:assembleDebug`: BUILD SUCCESSFUL; 142 test, 2 bỏ qua, 0 lỗi (đo lúc đề xuất).
- Pre-release đã ký (cert khớp): `v3.8.2-test`, `v3.8.2-s4`, `v3.8.2-s5`.

## 4. Thiết bị thật (Note 10 Plus, Android 12, CX31993, Castor Pro 2, bộ nhớ trong)
- Checklist 14 kịch bản (`REGRESSION_ANDROID12_STAGE5.md`): 13/14 ĐẠT theo người test; mục 11 KHÔNG THỬ. Không có log đi kèm.
- `v3.8.2-test` (chỉ bộ lọc HID): người test báo không tự phát khi cắm/rút.
- Nhật ký S0g/S0h (nhiều lần cắm/rút): không có `PWR=true` do HID. Một nhấp nháy ngắn lọt bộ lọc ở S0g đã dẫn tới khoảng chặn 10 s; khoảng chặn chưa bắt được nhấp nháy ngắn nào nữa để chứng minh.

## 5. Hi-Res (Giai đoạn 4)
PCM vào AudioSink khớp file gốc (16/44.1, 24/44.1, 24/96, 24/192). Không xác minh được tới DAC (`/proc/asound` EACCES). Nhãn giữ NOT VERIFIED. Xem `HIRES_STAGE4_ANDROID12.md`.

## 6. Đối chiếu điều kiện hoàn thành v3.8.x
| Điều kiện | Trạng thái |
|---|---|
| Không còn autoplay ngoài ý muốn | Đạt trên thiết bị đã thử |
| Không mất điều khiển sau hotplug | Đạt (mục 9, 10) |
| Playing/Paused/Stopped được bảo toàn | Đạt (mục 4–6) |
| AudioTrack ổn định | Đạt theo 12–13; không có số đo |
| Không có vòng lặp recovery | Đạt ở mục 8; sửa Giai đoạn 3 chưa kiểm chứng trực tiếp |
| Không regression local, UPnP, Cast, EQ, Android TV | CHƯA có kết quả UPnP, Cast, EQ, TV |
| Có kết quả thực tế trên Android 12 | Có, một thiết bị, một DAC |

## 7. Giới hạn và vấn đề còn lại
- Một thiết bị, một DAC; không log đi kèm checklist.
- UPnP, Cast, EQ, Android TV chưa kiểm.
- Mục 11 chỉ kiểm phía HID của DAC, chưa kiểm phím Bluetooth/bàn phím.
- Sửa Giai đoạn 3 chưa được tái hiện/kiểm chứng.
- Chưa có bằng chứng bit-exact tới DAC.
- Chưa tìm được nguyên nhân phần cứng của phím kẹt.
- Dòng 3.8.x và `post-3.6.0-fixes` / `diag-usb-plug` còn tách; chưa gộp về `main`.

## 8. Đề xuất
Đóng v3.8.x CÓ ĐIỀU KIỆN, ghi rõ các giới hạn trên. Việc đưa lên Stable (3.8.2), gộp `main` hoặc đẩy các nhánh khác cần người dùng duyệt riêng. Bước tiếp theo trong roadmap: v3.9.x Stage 1 (feasibility Exclusive USB; spike S0 đã đọc descriptor, S1 claim/restore chưa làm).
