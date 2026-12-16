# Báo cáo — menu bài hát tự đóng khi nhả (hậu 3.8.4)

Nền: v3.8.4 (`5b3852c`). Trạng thái: **thay đổi chưa commit, chưa tag, chưa tăng versionCode, chưa phát hành APK** (đúng yêu cầu).

> **Kết luận ngắn, nói thẳng:** chưa có bằng chứng trên TV/chuột thật rằng lỗi đã hết. Tôi (1) tìm ra và chứng minh bằng mã nguồn Compose 1.6.8 một đường đóng menu mà ba bản trước chưa chạm tới (KeyUp lạc của OK/Enter), (2) sửa đúng đường đó, (3) thêm nhật ký chẩn đoán để lần thử tiếp theo trên TV cho biết chắc sự kiện nào đóng menu nếu menu vẫn đóng. Không được coi là "hoàn thành" cho tới khi bạn thử trên TV và nhật ký `TrackMenu` xác nhận.

## 1. Đường đi thực tế (audit mã nguồn)

`Focusable` (`Components.kt`) → `combinedClickable(onLongClick)` hoặc phím OK giữ (KeyDown lặp, `repeatCount>0`) → `TrackMenu.open()` → `TrackMenu.target` → `TrackMenuHost` → `TrackMenuDialog` → `Frame` → Compose `Dialog` (cửa sổ Android riêng).

Người duy nhất ghi `TrackMenu.target = null` là `close()`, được gọi từ: `onDismiss` (Back / yêu cầu hệ thống), `onOutside` (nhấn ra ngoài trong cửa sổ menu), hoặc `onClick` của một mục menu. Không có đường nào khác (đã grep toàn bộ mã) → giả thuyết E (callback khác) bị loại.

Các đường dẫn tới `close()`, đối chiếu mã nguồn Compose 1.6.8 (`AndroidDialog.android.kt`, `Clickable.kt`):

| Đường | Điều kiện | Kết quả kiểm tra |
|---|---|---|
| `onDismissRequest` do chạm ngoài | chỉ gọi khi `dismissOnClickOutside = true` (`DialogWrapper.onTouchEvent`, dòng 434–441) | đã tắt từ 3.8.4 |
| `onDismissRequest` do Back | `onBackPressedDispatcher` (dòng 368) | chỉ khi nhận KEYCODE_BACK |
| `onOutside` (lớp nền tự viết) | cần Press + Release **trong cửa sổ menu** (`OutsideTap`) | chuột thật: không xảy ra (mục 2) |
| click mục menu bằng chuột | cần DOWN + UP trong cửa sổ menu | không xảy ra do nhả chuột |
| **click mục menu bằng phím** | **KeyUp của DPAD_CENTER/ENTER/NUMPAD_ENTER** | **xem mục 3 — đây là đường chưa ai chặn** |

## 2. Chuột thật: nhả chuột đi đâu? (đo bằng emulator + chuột uinput)

Tạo chuột evdev thật bằng `uinput` trên emulator (Android 17, API 37), nhấn giữ nút trái trên một hàng thư viện rồi nhả. Nhật ký (rút gọn, đầy đủ trong notes) của bản 3.8.4 + nhật ký chẩn đoán:

```
#1 [nguồn:chính] DOWN  src=0x2002 tool=3(MOUSE)  btn=0 state=1
#1 [nguồn:chính] BUTTON_PRESS btn=1
#1 mở menu bài hát (Library)
#1 [menu] hộp thoại được tạo (composition)
#1 [nguồn:chính] BUTTON_RELEASE btn=1 state=0   → xử lý=false
#1 [nguồn:chính] UP                                → xử lý=true
#1 [hàng] Compose Release Mouse pressed=false consumed=false
#1 [menu] cửa sổ NHẬN tiêu điểm
(không có dòng "onDismissRequest" / "onOutside" / "target = null")
```

Phát hiện: **BUTTON_RELEASE và UP của cú nhấn giữ chỉ tới cửa sổ nguồn**, cửa sổ menu không nhận bất kỳ sự kiện con trỏ nào, và menu **không đóng**. Tức đường chuột (B, F) trên emulator không gây lỗi — nhất quán với việc 3.8.4 đã loại đường `onDismissRequest` do chạm.

Giới hạn: emulator điện thoại Android 17, rất chậm trong lần chạy này (menu hiện sau vài giây). Không phải TV Android 12, không phải chuột/chuột bay của bạn. Không dùng làm bằng chứng cho TV.

## 3. Nguyên nhân tìm được (chứng minh bằng mã nguồn, chưa chứng minh trên TV)

Compose Foundation 1.6.8, `ClickableNode.onKeyEvent`:

```kotlin
enabled && event.isClick -> {          // isClick = KeyUp của DPAD_CENTER / ENTER / NUMPAD_ENTER
    ...remove(event.key)?.let { emit Release }   // chỉ để phát tương tác, KHÔNG là điều kiện
    onClick()                                      // luôn click
    true
}
```

**KeyUp của OK/Enter tự nó là một cú click, không cần KeyDown trước đó trong cùng cửa sổ.**

Chuỗi sự kiện khi người dùng *giữ* OK/Enter (remote, hoặc chuột bay/hộp TV gửi phím thay vì sự kiện chuột):

1. KeyDown(repeat=0) → hàng nguồn; các KeyDown lặp → `Focusable.onPreviewKeyEvent` gọi `onLong` → `TrackMenu.open()` **khi phím còn đang giữ**.
2. Menu hiện; sau 150 ms `LaunchedEffect` đặt tiêu điểm vào **mục đầu tiên** ("Yêu thích").
3. Các KeyDown lặp còn lại + **KeyUp cuối** được Android giao cho cửa sổ đang có tiêu điểm = cửa sổ menu.
4. KeyUp tới mục đầu tiên đang focus → `onClick()` → `Favorites.toggle(t); close()` → **menu đóng ngay khi nhả**, người dùng không kịp di chuyển.

Triệu chứng khớp mô tả: "menu hiện, nhả là đóng". Cũng giải thích vì sao 3.8.2–3.8.4 không hiệu nghiệm: cả ba chỉ xử lý đường **con trỏ** (`ACTION_UP` / `onDismissRequest` do chạm ngoài). Nếu thiết bị của bạn gửi phím OK/Enter cho thao tác "nhấn giữ chuột", đường con trỏ không bao giờ là thủ phạm.

**Vẫn là suy luận chưa kiểm chứng trên thiết bị**, vì:
- Tôi chưa chạy được đường phím trên emulator: thư viện không nạp được (quét bộ nhớ treo, xem mục 7).
- Tôi không biết chắc chuột của bạn gửi sự kiện chuột hay phím. Nhật ký chẩn đoán mới sẽ cho biết (dòng `KEY DOWN/UP` hay `DOWN/BUTTON_RELEASE`).

## 4. Sửa

`KeyGesture` (`OutsideTap.kt`, thuần, test được), cùng tinh thần `OutsideTap`: một phím click (DPAD_CENTER/ENTER/NUMPAD_ENTER) chỉ được coi là của cửa sổ menu nếu cửa sổ **đã thấy KeyDown đầu tiên (repeat=0)** của nó.

- KeyDown lặp và KeyUp của phím chưa bắt đầu trong cửa sổ menu = "dư âm của cú giữ đã mở menu" → bỏ qua.
- Phím bắt đầu trong menu (nhấn OK mới, D-pad ▲▼, Back…) hoạt động bình thường; KeyUp có KeyDown trước đó đi qua đúng một lần.
- Chỉ lọc 3 phím click; Back, ▲▼◀▶ không bị đụng tới.
- Không timer, không debounce, không điều kiện theo thời lượng giữ, không nuốt mọi `UP`/`BUTTON_RELEASE`, không tắt cơ chế đóng nào.

Gắn vào `Frame(ownOutside = true)` bằng `onPreviewKeyEvent` ở khung menu (chỉ menu bài hát).

## 5. Nhật ký chẩn đoán (để lần thử trên TV kết luận chắc chắn)

`TrackMenuDiag.kt`, thuần ghi, không bao giờ nuốt hay đổi sự kiện, không ghi tên bài. Mỗi lần mở có mã phiên `#n`, thời gian tương đối (ms). Bao gồm:

- **MotionEvent thô** ở cửa sổ nguồn và cửa sổ menu: `actionMasked`, `actionButton`, `buttonState`, `source`, `deviceId`, `pointerId`, `toolType`, `eventTime`, tọa độ, và kết quả xử lý. Phân biệt DOWN/UP/MOVE/BUTTON_PRESS/BUTTON_RELEASE/OUTSIDE/CANCEL/HOVER_*.
- **KeyEvent thô**: DOWN/UP, keyCode, `repeatCount`, flags, source, deviceId.
- **Compose PointerEvent**: loại, kiểu con trỏ (Mouse/Touch/Stylus), `pressed`, `isConsumed`; tại hàng nguồn và tại lớp nền menu (pha Initial, không tiêu thụ).
- **Vòng đời**: hộp thoại tạo, gắn vào cửa sổ, hủy; mất/nhận tiêu điểm cửa sổ; `onDismissRequest`; `onOutside`; `TrackMenu.target = null`; "bỏ qua phím dư âm".
- Vòng đệm 48 sự kiện **ngay trước khi mở** (để thấy DOWN của chính cú nhấn giữ).

Cách dùng: giữ chuột trên một bài trên TV → Cài đặt → Nhật ký → gửi các dòng `TrackMenu`. Đọc dòng cuối cùng trước khi menu biến mất sẽ cho biết đúng sự kiện nào đóng menu (A–G ở yêu cầu).

## 6. Test

`TrackMenuReleaseTests` (17 test) + `UiFix384Tests` (11, đã có). Toàn bộ: **149 test, 0 lỗi** (`:app:testDebugUnitTest :app:assembleDebug` BUILD SUCCESSFUL).

| Kịch bản (bảng yêu cầu) | Test | Loại |
|---|---|---|
| Long-press → mở → release; 0,6 s / 3 s / 10 s | `okHeld_0_6s…`, `okHeld_3s…`, `okHeld_10s…`, `enterKey_sameAsDpadCenter` | mô phỏng JVM |
| Release → di chuyển chuột | `mouseRelease_thenMove_menuStaysOpen` | mô phỏng |
| Release → click mục: một lần rồi đóng | `afterRelease_okPressedInsideMenu…`, `mouseClickOnItem_runsOnceThenCloses` | mô phỏng |
| Click ngoài: đóng đúng một lần | `mouseClickOutside_closesExactlyOnce`, `doubleClickOutside_doesNotCloseTwice` | mô phỏng |
| Back đóng | `back_closesMenu_evenAfterHeldOk` | mô phỏng |
| D-pad không bị ảnh hưởng | `afterRelease_dpadNavigationStillWorks…`, `otherKeys_areNeverFiltered` | mô phỏng |
| Giữ OK trong menu: tự lặp không click hai lần | `holdingOkInsideMenu_autoRepeat…` | mô phỏng |
| Thiết kế cũ gây lỗi | `legacy_okHeldThenReleased_closesMenuViaFirstItem` (không lọc → nhả OK kích hoạt mục đầu rồi đóng) | mô phỏng |

Kiểm tra đột biến: đổi `KeyGesture.onKeyUp` thành luôn `true` (hành vi cũ) → **6 test đỏ**; khôi phục → xanh. Tức test thật sự bắt được lỗi.

**Mô phỏng, không phải thiết bị thật:** mô hình `MenuWindow` ghép `OutsideTap` + `KeyGesture` với bản mô hình của `clickable` Compose 1.6.8 (đọc từ mã nguồn), không chạy cửa sổ Android thật. Không có compose-ui-test/Robolectric khi build offline. Các dòng bảng yêu cầu "Click thường bài hát", "Double-click", "Touch điện thoại" **không có test tự động mới** (không thay đổi đường mã đó; hành vi `combinedClickable` giữ nguyên).

## 7. Chưa kiểm chứng (nói rõ)

- **Chưa chạy trên TV / chuột / chuột bay thật.** Chưa có bằng chứng thực tế rằng menu hết đóng.
- **Đường phím chưa chạy trên emulator.** Lần chạy cuối, quét thư viện treo ở bước duyệt thư mục (0 bài sau >10 phút) trên AVD này nên không có hàng để nhấn giữ. Cơ chế dựa trên đọc mã nguồn Compose 1.6.8 + mô hình.
- Chưa thử nguồn là cửa sổ hộp thoại hàng đợi (`QueueDialog`), chưa thử giao diện TV (SciFi/Alu).
- Chưa xác định chuột của bạn gửi sự kiện chuột hay phím; nhật ký mới sẽ chỉ ra.
- Nếu menu vẫn đóng sau bản này: dòng cuối trước khi đóng trong nhật ký cho biết nguyên nhân; không cần đoán thêm.

## 8. File thay đổi (chưa commit)

- `OutsideTap.kt` — thêm `KeyGesture`.
- `DeviceRegistryUi.kt` — `Frame`: bộ lọc phím (`onPreviewKeyEvent`), nhật ký vòng đời + con trỏ.
- `ManageUi.kt` — `TrackMenu.open`/`close`/`onDismiss`/`onOutside` ghi nhật ký có mã phiên.
- `Components.kt` — `Focusable` (hàng có `onLong`): cài lớp ghi chỉ-đọc lên cửa sổ và quan sát con trỏ Compose.
- `TrackMenuDiag.kt` — mới, nhật ký chẩn đoán.
- `app/src/test/.../TrackMenuReleaseTests.kt` — mới, 17 test.

Không đổi: audio engine/Media3, USB DAC, xác minh Bit-perfect, DSP/EQ, UPnP/DLNA, Cast, NAS/FTP/SMB, quét thư viện, CSDL/playlist, Now Playing điện thoại, `versionCode`/`versionName`, ký APK.

## 9. Vì sao 3.8.2–3.8.4 thất bại

- 3.8.2/3.8.3: xử lý sự kiện con trỏ (3.8.3 chặn ở cấp cửa sổ) — nhắm vào đường con trỏ, không chạm tới đường phím; 3.8.3 chưa tắt đường `onDismissRequest` do chạm ngoài.
- 3.8.4: tắt đóng-theo-chạm của nền tảng và tự nhận "nhấn ra ngoài" bằng DOWN+UP — đúng cho đường con trỏ (và emulator xác nhận menu không đóng bằng chuột thật), nhưng **không chạm tới đường phím**. Test của 3.8.4 chỉ kiểm lớp thuần `OutsideTap` nên không thể phát hiện đường phím.
