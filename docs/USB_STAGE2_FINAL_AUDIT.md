# USB Audio Stage 2 — Kiểm toán cuối trước commit

Ngày: 2026-12-13 · Nhánh `post-3.6.0-fixes` @ `ade872e` · Chưa commit/push/tag/release. Không dùng khoá ký. Không kết nối TV/Cast/DAC trong lần kiểm toán này.

Kết luận ngắn: **Software Verified: đạt trong phạm vi liệt kê. Hardware Verified: KHÔNG có.** Có đủ điều kiện để commit như một tính năng opt-in, mặc định tắt, miễn là không gọi là "Bit-perfect đã xác minh" (xem mục 8).

## 1. Tổng quan thay đổi

`git diff --stat`: 9 file sửa, +29 / −6 dòng. Không có file bị xoá. 10 file mới (chưa theo dõi). Không có thay đổi ngoài phạm vi USB Stage 2.

Sửa (9):

| File | Thay đổi |
|---|---|
| `AndroidManifest.xml` | +`MODIFY_AUDIO_SETTINGS` (quyền normal) |
| `AudioSettings.kt` | +`usbBp` (mặc định false) |
| `BitPerfectProbe.kt` | `isFlat()`→`passThrough()`; `usbIds` private→internal |
| `Dsp.kt` | +`DspParams.bypass`, `passThrough()`; `DspProcessor` dùng `passThrough()` |
| `NowPlayingScreen.kt`, `SciFi.kt` | `dspOn` dùng `passThrough()` |
| `OutputPage.kt` | +2 dòng gắn mục USB Bit-perfect và Chẩn đoán |
| `Playback.kt` | +3 điểm gọi `UsbBitPerfect` (init, onSink, onDevicesChanged×2) |
| `SoundScreen.kt` | +banner cảnh báo EQ bị bỏ qua |

Mới (10): `MixerPlan.java`, `UsbBitPerfect.kt`, `UsbBitPerfectUi.kt`, `UsbDiagnostic.java`, `UsbDiagnosticCollect.kt`, `MixerPlanTests.java`, `MixerEngineTests.java`, `docs/USB_AUDIT_FEASIBILITY.md`, `docs/USB_STAGE2_REPORT.md`, `docs/USB_HARDWARE_VALIDATION.md` (+ file này).

Không đụng: UPnP, Cast, PlaybackService, OAuth, quét thư viện, DSD/decoder, `build.gradle.kts` (minSdk/targetSdk/Media3 giữ nguyên), khoá ký, applicationId.

## 2. Kết quả kiểm tra kiến trúc

- **Đường phát hiện có không đổi khi tính năng tắt.** Chuỗi vẫn là ExoPlayer → `DefaultAudioSink` → AudioTrack. Không có AudioSink tuỳ chỉnh mới, không đổi `setEnableFloatOutput`, không đổi thiết bị đầu ra ưu tiên.
- **Điểm chạm trong Playback.kt chỉ là quan sát/đánh giá**: `onSink` gọi trong `ForwardingAudioSink.configure` TRƯỚC `super.configure` và chỉ ghi định dạng; `setPreferredMixerAttributes` chỉ được gọi khi `AudioSettings.usbBp == true` và thiết bị USB công bố BIT_PERFECT. Khi tắt: không có lời gọi ghi nào tới Android (chỉ đọc trạng thái).
- **DSP/EQ**: `DspParams.bypass` chỉ true khi chế độ đang hoạt động; không sửa cấu hình EQ của người dùng; tắt chế độ thì EQ trở lại như cũ. Nếu `bypass=false`, `passThrough()` ≡ `isFlat()` cũ, nên hành vi cũ giữ nguyên.
- **Rút/cắm DAC**: `AudioDeviceCallback` gọi `onDevicesChanged` → reset phiên → đánh giá lại và gửi lại yêu cầu; rút hết USB thì headline về `NO_USB_ROUTE`, `bypass=false`. Có test: rút/cắm lại gửi lại yêu cầu, bị từ chối rồi thử lại, `set()` ném ngoại lệ được chứa (→ REQUEST_REJECTED), không bao giờ ra "Verified" (quét mọi tổ hợp).
- **Media3 1.3.1 (đã đọc nguồn)**: AudioTrack chỉ PCM16 hoặc float. 24-bit packed / 32-bit int không thể xuất bằng `DefaultAudioSink`. Do đó thiết bị chỉ công bố BIT_PERFECT 24/32-bit int sẽ báo `FORMAT_INCOMPATIBLE`, không xin sai định dạng. Không sửa Audio Core để giải quyết điều này (chưa chứng minh nhu cầu trên phần cứng thật).
- **Phát hiện có từ trước, KHÔNG sửa**: khi bật Hi-res (float) với nguồn 24/32-bit, `DefaultAudioSink` bỏ qua chuỗi `DspProcessor` (EQ không áp dụng). Ghi vào rủi ro.

## 3. Android API compatibility

- `AudioMixerAttributes`, `MIXER_BEHAVIOR_BIT_PERFECT`, `getSupportedMixerAttributes`, `setPreferredMixerAttributes`, `getPreferredMixerAttributes`, `clearPreferredMixerAttributes`, listener: có trong `android.jar` API 34 (đã `javap`). Chúng nằm trên **AudioManager**, không phải AudioTrack.
- Mọi lời gọi API 34 nằm trong `@RequiresApi(34) UsbBpApi34`; chữ ký dùng kiểu thường; có chặn `SDK_INT >= 34` trước mỗi lần gọi. `lintVitalRelease` không báo NewApi.
- minSdk 26 / targetSdk 34 / compileSdk 34: giữ nguyên.
- **Emulator**: máy ảo duy nhất có sẵn là Android 17 / API 37 (arm64). **Không có system image API 34** nên không chạy được smoke test API 34. Smoke test API 37 (lần trước) không crash, UI đúng khi không có USB, xuất chẩn đoán TXT/JSON đúng. Emulator không có DAC USB nên không kiểm được nhánh "thiết bị hỗ trợ".
- Máy dưới Android 14: mục Bit-perfect ẩn, `evaluate` trả `API_UNAVAILABLE`, không nạp lớp API 34 (chỉ bảo đảm bằng lint + test mô phỏng, chưa chạy trên máy API 26–33 thật).

## 4. Permission audit

- **`MODIFY_AUDIO_SETTINGS`**: tài liệu Android Developers (AudioManager) ghi `setPreferredMixerAttributes` và `clearPreferredMixerAttributes` yêu cầu quyền này; `getPreferredMixerAttributes`/`getSupportedMixerAttributes` thì không ghi. Quyền có protection level **normal** (tự cấp khi cài, không hỏi người dùng). → **Cần thiết cho tính năng đã thêm, giữ lại.** Giới hạn trung thực: nội dung từng phương thức được đọc qua bản tóm tắt tự động, không nguyên văn; chưa kiểm trên máy API 34 thật việc thiếu quyền có gây `SecurityException` hay không. Mã đã bắt ngoại lệ và báo REQUEST_REJECTED nếu xảy ra.
- **USB Host**: không thêm `uses-feature android.hardware.usb.host`, không thêm xin quyền USB/`USB_PERMISSION`, không `requestPermission`, không `UsbManager.openDevice`. Mã mới chỉ dùng `AudioManager`/`AudioDeviceInfo`; `BitPerfectProbe.usbIds` (đã có từ trước) chỉ đọc danh sách `UsbManager.deviceList` (VID/PID), không mở kết nối.
- Không thêm quyền nào khác. Manifest gộp Release có chứa quyền này (đã thấy trong báo cáo merge); diff nguồn chỉ thêm đúng một quyền.

## 5. Kết quả Regression (chạy lại hôm nay)

| Hạng mục | Lần trước | Lần này |
|---|---|---|
| `assembleDebug` | OK | OK |
| `assembleRelease` | OK (unsigned, 17,5 MB) | OK — task `UP-TO-DATE` (không đổi nguồn từ lần trước); vẫn là `app-release-unsigned.apk` |
| `lintVitalRelease` | OK | OK (task thực thi, không NewApi) |
| Unit test | 157 chạy, 0 lỗi | 157 chạy, **0 lỗi, 0 error, 2 skipped** |
| `run_core_tests.sh` | 10418 / 0 | 10418 / 0 |

Hai test skipped là `FtpScanBench.bench` và `benchLazy` (có từ trước, dùng `assumeTrue(FTP_BENCH == "1")`, chỉ chạy khi có biến môi trường và máy chủ FTP). **Không liên quan USB**, nên không được tính là "đã chạy". 155 test thực sự thực thi, trong đó 38 test mới của USB (MixerPlanTests 16, MixerEngineTests 22). Dùng `cleanTestDebugUnitTest` để chắc chắn không lấy kết quả cache.

Chưa làm: ký APK, cài APK Release lên máy, chạy trên API 34.

## 6. Rủi ro còn tồn tại

1. **Chưa có bằng chứng phần cứng**: hành vi thật của `getSupportedMixerAttributes`/`setPreferredMixerAttributes` trên DAC thật chưa từng được quan sát. Cách các hãng/OEM triển khai có thể khác.
2. **24/32-bit int**: nếu DAC chỉ công bố BIT_PERFECT dạng int 24/32, Media3 1.3.1 không xuất được → tính năng vô dụng với DAC đó cho tới khi có AudioSink tuỳ chỉnh hoặc nâng Media3 (ngoài phạm vi Stage 2).
3. **Hi-res float bỏ qua EQ** (có từ trước), và 32-bit→float không chính xác tuyệt đối (24-bit→float thì chính xác).
4. **Chi phí trên luồng phát**: sau `init`, mỗi lần `configure` sink chạy `evaluate(apply=false)` (đọc danh sách thiết bị / thuộc tính). Chưa đo; về logic nhẹ nhưng nằm trên luồng phát nhạc.
5. **Listener mixer attributes** dùng `newSingleThreadExecutor()` không shutdown (một luồng, dùng suốt vòng đời tiến trình). Hạng nhẹ.
6. **Quyền MODIFY_AUDIO_SETTINGS**: xem mục 4 (chưa kiểm trên thiết bị).
7. Service restart, tắt màn hình, pause/seek/đổi tần số chưa kiểm trên thiết bị thật; UPnP/Cast chỉ được bảo đảm bằng "mã không đổi".
8. Giấy phép libusb (cho Stage 4 sau này) chưa kiểm lại.
9. Emulator dùng chung LAN và thấy thiết bị thật; chỉ quan sát, không gửi lệnh. Không có IP nào trong tài liệu hay mã.

## 7. Điều kiện còn thiếu để Hardware Verified

- Thiết bị Android 14+ (API 34+) thật có USB-C/OTG.
- USB DAC công bố `MIXER_BEHAVIOR_BIT_PERFECT` ở 16-bit hoặc float (xem rủi ro 2).
- Quy trình trong `docs/USB_HARDWARE_VALIDATION.md`: file thử 16/44.1, 24/96, 24/192, đổi tần số, pause/resume/seek, rút/cắm, EQ bypass.
- Bằng chứng mức **L3**: bắt tín hiệu số (S/PDIF hoặc loopback số) và so sánh bit-exact với nguồn. L0–L2 (Android chấp nhận API, đèn tần số của DAC...) chỉ là bằng chứng hỗ trợ, không được gọi là Hardware Verified.
- Chẩn đoán xuất từ app đính kèm báo cáo; người kiểm tra tự ghi kết quả, app không tự đánh dấu.

## 8. Kết luận: đủ điều kiện commit chưa?

**Đủ điều kiện về phần mềm.** Lý do: build Debug/Release/lint đạt; 155 test thực thi, 0 lỗi; core test 10418/0; diff nằm trong phạm vi, Audio Core không bị đổi; tính năng mặc định tắt, opt-in, không thay đổi hành vi khi tắt; không có quyền USB Host; không có dữ liệu nhạy cảm; Hardware Verified luôn là NOT VERIFIED (có test chặn ghi đè).

Điều kiện kèm theo khi commit:
- Mô tả commit/release ghi rõ: **Software Verified; Hardware Verified = chưa**, và đây là bit-perfect do Android quản lý, không phải Direct USB Exclusive.
- Không phát hành APK như "tính năng đã kiểm chứng"; nên coi là thử nghiệm cho người có Android 14 + DAC.
- Chưa đổi versionCode/phiên bản trong lần commit này nếu chưa được yêu cầu.

Chờ phê duyệt trước mọi thao tác Git.
