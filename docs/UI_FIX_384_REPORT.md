# GRAPE2Play 3.8.4 — báo cáo sửa 2 lỗi giao diện (CHƯA commit/push/tag/phát hành)

Baseline: v3.8.3, commit `25aa24d`. Thay đổi nằm trong worktree chưa commit (`git diff v3.8.3`), không đổi versionCode/versionName, không đụng signing.

## 0. Tóm tắt trung thực
| Mục | Mức xác nhận |
|---|---|
| Bit-perfect chỉ hiện khi VERIFIED (Glass + Sym trên điện thoại) | Logic: **đã test** (11 test mới). Giao diện trạng thái ẩn: **đã thấy trên emulator** (ảnh chụp, thông tin file căn giữa). Trạng thái VERIFIED hiển thị: **chưa thấy trên máy** (emulator không tạo được trạng thái VERIFIED) |
| Căn giữa dọc nhãn Bit-perfect với dòng thông tin file | Lỗi lệch **đã thấy trên emulator** ở v3.8.3; sửa bằng `align(CenterVertically)`. Kết quả sau sửa khi nhãn hiện: **chưa thấy** (không có VERIFIED để hiện) |
| Menu nhấn-giữ chuột không tự đóng khi nhả | Logic mới: **đã test**. Trên **chuột thật / TV thật: CHƯA kiểm chứng**. Trên emulator **không tái hiện được ổn định** (xem §4) |

## 1. Nguyên nhân gốc — Bit-perfect (điện thoại)
Màn điện thoại có nhãn Bit-perfect cùng hàng với thông tin file là bố cục **Glass** (`GlassNow.kt`, `GlassControls`), một `FlowRow`.
1. Nhãn được vẽ cho MỌI trạng thái (NOT VERIFIED / UNKNOWN… tô xám) thay vì chỉ VERIFIED.
2. Các phần tử của `FlowRow` mặc định dính mép TRÊN của dòng. Thông tin file (14 sp) và nhãn (12 sp + padding dọc 2 dp, trong một `Row`) có chiều cao khác nhau nên nhãn lệch xuống. Ảnh chụp v3.8.3 trên emulator: chữ "WAV" ở y≈399, "NOT VERIFIED" ở y≈401 và nhỏ hơn.
3. `verticalArrangement = Center` của FlowRow chỉ căn GIỮA CÁC DÒNG, không căn trong từng dòng (hiểu nhầm thuộc tính).

## 2. Giải pháp — Bit-perfect
- `Signal.kt`: tách `signalOf(Result)` (thuần, giữ nguyên nhãn/màu cũ) và `bitPerfectShown(status) = (status == VERIFIED)`. **Không đổi** `BitPerfect.java`, probe, cách xác minh.
- `GlassNow.kt`: nhãn chỉ có khi `bitPerfectShown`; thông tin file và nhãn mỗi phần tử `Modifier.align(Alignment.CenterVertically)` (bản Compose BOM 2024.06 chưa có `itemVerticalAlignment`). Khi nhãn ẩn, dòng chỉ còn thông tin file, FlowRow đã căn giữa ngang, không chừa chỗ.
- `NowSym.kt` (kiểu 1–3): trên điện thoại ẩn nhãn khi không VERIFIED; **TV giữ nguyên**.
- Nhãn hiện tại: "✓ …" luôn màu xanh (vì chỉ còn trạng thái VERIFIED).
- Không đổi: Classic (`NowControls`, không có nhãn), Alu (không có nhãn), SciFi (`SfInfo` dùng chung TV/điện thoại, có hộp "SIGNAL PATH" nên để nguyên), `NowPlayingScreen` (TV/máy tính bảng), dialog chi tiết Bit-perfect.
- Ghi chú về yêu cầu "Verified + không đạt Bit-perfect": mô hình hiện tại **không có** tổ hợp này; NOT_BIT_PERFECT là một trạng thái riêng, đã ẩn.
- Quan sát ngoài phạm vi (không sửa): tiêu đề bài ở Glass bị căn trái trong khi nghệ sĩ/thông tin căn giữa.

## 3. Nguyên nhân gốc — menu chuột (điều tra theo yêu cầu §2.3)
Trả lời các câu hỏi:
1. **Nhận nhấn giữ chuột:** `Focusable` (`Components.kt`) → `combinedClickable(onLongClick = onLong)`; hàng bài là `TrackRow` (trong `QueueDialog`, `SciFi.kt`, `AluUi.kt`).
2. **Quản lý vòng đời menu:** `TrackMenu.target` (state) → `TrackMenuHost` → `TrackMenuDialog` → `Frame` → Compose `Dialog` = một **cửa sổ Android riêng** hiện lên trên cửa sổ danh sách (khi mở từ danh sách phát, danh sách cũng là một cửa sổ `Dialog` khác).
3. **Sự kiện:** menu mở ở thời điểm long-press (≈500 ms) khi nút chuột còn đang giữ; sau đó là BUTTON_RELEASE/UP.
4. **Ai gọi dismiss:** `Dialog` Compose mặc định `dismissOnClickOutside = true` ⇒ `setCanceledOnTouchOutside(true)`. Theo mã AOSP: `Window.shouldCloseOnTouch` đóng khi nhận **ACTION_UP nằm ngoài khung** hoặc **ACTION_OUTSIDE**, và `DialogWrapper.onTouchEvent` gọi `onDismissRequest` cho mọi chạm không ai xử lý.
5. Không có xung đột listener click/long-click/touch: `onClick` không chạy sau long-click.
6/7. Cơ chế đóng-theo-chạm của nền tảng là con đường duy nhất dẫn từ "một sự kiện chạm" tới `onDismissRequest` của menu này.

**Vì sao các lần sửa trước thất bại / không chắc chắn:**
- 3.8.2: chờ 900 ms rồi mới cho đóng. Đây là kiểu "hẹn giờ": giữ chuột lâu hơn 900 ms thì hỏng. (Người dùng đã báo vẫn tự đóng.)
- 3.8.3: bọc `Window.Callback` để nuốt một UP/CANCEL lạc đến trước mọi DOWN. Chỉ chặn đúng một dạng sự kiện qua `dispatchTouchEvent`; **ACTION_OUTSIDE** và các sự kiện khác vẫn đi tiếp xuống `Dialog.onTouchEvent`. Giả định "UP lạc đến cửa sổ menu" chưa từng được đo trên chuột thật. Vì vậy 3.8.3 là cách chữa triệu chứng dựa trên giả định.

**Điều KHÔNG chứng minh được:** tôi không tái hiện được lỗi trên chuột thật và không có nhật ký sự kiện từ TV. Kết luận trên là từ đọc mã nguồn Compose/AOSP. Emulator có sẵn trong máy này chứa thư viện thử 10.038 file giả (độ dài 0), nên player chạy lướt liên tục và app bị ANR; lệnh `input mouse` chỉ tạo DOWN/UP, không có BUTTON_PRESS/RELEASE/hover như chuột thật. Các lần thử không cho kết luận đáng tin nên **không dùng làm bằng chứng**.

## 4. Giải pháp — menu chuột
Nguyên tắc: không hẹn giờ, không nuốt sự kiện, không cờ `isLongPressed`.
- `Frame(ownOutside = true)` cho menu bài hát: `DialogProperties(dismissOnClickOutside = false)` ⇒ **nền tảng không bao giờ đóng menu theo chạm** (cả UP ngoài khung lẫn ACTION_OUTSIDE).
- "Nhấn ra ngoài" tự xử lý trong Compose bằng lớp thuần `OutsideTap` (`OutsideTap.kt`): chỉ đóng khi có **đủ DOWN → UP trong cửa sổ menu**, không bị kéo quá ngưỡng, và không bị thân menu/mục menu đánh dấu "đã xử lý". Một UP lạc (DOWN thuộc cửa sổ danh sách) bị bỏ qua, bất kể giữ bao lâu.
- Chọn mục: mỗi mục tự xử lý như cũ (không đổi). Back: `onDismissRequest` như cũ. D-pad/remote: vẫn là cửa sổ riêng với xử lý ▲/▼ cũ (không đổi). Cảm ứng: DOWN→UP bình thường nên "chạm ngoài" vẫn đóng như trước.
- Xóa cơ chế nuốt UP/`Window.Callback` của 3.8.3.
- Thêm dòng nhật ký (không chứa tên bài) trong Nhật ký ứng dụng: `TrackMenu: mở menu bài hát (…)`, `nhấn ra ngoài (Mouse)`, `đóng: nhấn ra ngoài`, `đóng: Back/yêu cầu hệ thống`. Nếu lỗi vẫn còn trên TV, chia sẻ nhật ký sẽ cho thấy menu đóng vì lý do nào (hoặc không có dòng "đóng" nào ⇒ menu đóng do đường khác).

Rủi ro còn lại: nếu menu thật ra đóng vì nguyên nhân KHÁC cơ chế đóng-theo-chạm (ví dụ remote/chuột bay phát phím DPAD_CENTER, mất focus cửa sổ), bản sửa này chưa chắc đủ; nhật ký ở trên là cách xác định.

## 5. File thay đổi
`Signal.kt`, `GlassNow.kt`, `NowSym.kt`, `DeviceRegistryUi.kt` (Frame), `ManageUi.kt` (dùng Frame mới + nhật ký), mới: `OutsideTap.kt`, `UiFix384Tests.kt`. Không đổi: audio engine, Media3, USB DAC, DSP, UPnP/Cast, NAS, quét thư viện, DB/playlist, `BitPerfect.java`.

## 6. Test trước/sau
`UiFix384Tests` (11 test): `bitPerfectShown` cho mọi trạng thái; ánh xạ `signalOf`; Test A–D (UP lạc, giữ lâu/ nhiều sự kiện lạc, chọn mục sau khi nhả, nhấn ra ngoài đúng một lần, kéo đi không phải chạm, rung nhẹ vẫn là chạm); mô hình luật nền tảng (`PlatformTouchRule`) cho thiết kế cũ (đóng) và mới (không đóng).
- **Trước sửa:** thay `OutsideTap.onUp()` bằng "mọi UP đều đóng" (mô phỏng logic cũ) ⇒ **5/11 test thất bại** (A, B, C, D, D2); khôi phục lại ⇒ 11/11 đạt. `PlatformTouchRule` là mô hình luật AOSP, không phải chạy thật trên thiết bị.
- **Giới hạn:** không có `compose-ui-test`/Robolectric trong gradle offline ⇒ không có UI test tự động, không có test Test E (click thường, double-click, D-pad, Back, cảm ứng) ở mức sự kiện; các hành vi này **không đổi mã** nên chỉ suy luận là không ảnh hưởng, chưa được kiểm chứng tự động.

## 7. Kết quả build
- `:app:testDebugUnitTest` toàn bộ: 132 test, 0 lỗi.
- `:app:assembleDebug`: thành công.
- `:app:assembleRelease`: thành công ở dạng chưa ký (không có keystore trong worktree; không build bản ký vì cần mật khẩu bạn nhập).
- `git diff v3.8.3`: 5 file sửa + 2 file mới, đúng phạm vi.

## 8. Việc chưa kiểm chứng được và cách thử thật
**Điện thoại (đổi sang giao diện Kính/Glass trong Cài đặt):** (a) Đang phát một file chưa VERIFIED: dòng thông tin file nằm chính giữa, KHÔNG có chữ NOT VERIFIED/UNKNOWN, không chừa chỗ trống. (b) Phát qua đường được xác minh (ví dụ DAC USB có trong danh mục, hoặc thiết bị bạn đã xác nhận): nhãn "✓ …ⓘ" cùng hàng, tâm dọc ngang với thông tin file; chạm nhãn mở chi tiết. (c) Xoay ngang/dọc, chữ lớn: nhãn xuống dòng nhưng vẫn căn giữa.
**TV + chuột thật:** (1) Mở Đang phát → Danh sách → nhấn giữ chuột vào một bài, giữ 0,6 s / 3 s / 10 s, nhả: menu phải còn. (2) Di chuột tới một mục, nhấn trái: mục chạy đúng một lần, menu đóng. (3) Mở lại, nhấn ra ngoài menu: đóng. (4) Mở lại, Back: đóng. (5) Click thường lên bài vẫn phát; remote D-pad giữ OK mở menu, ▲/▼ chọn, OK chạy mục. (6) Nếu vẫn lỗi: Cài đặt → Nhật ký → chia sẻ, gửi các dòng `TrackMenu` kèm cách bạn nhả chuột.
