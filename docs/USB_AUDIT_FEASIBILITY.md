# GRAPE2Play — Kiểm toán đường xuất USB và báo cáo khả thi (USB Bit-perfect / Direct USB Exclusive)

Ngày: 2026-12-13 · Nhánh `post-3.6.0-fixes` @ `ade872e` · v3.8.0 (versionCode 143) · minSdk 26 · targetSdk/compileSdk 34
Phạm vi: Giai đoạn 0 (kiểm toán) + đánh giá khả thi Giai đoạn 2/3. **Chưa sửa mã, chưa commit.** Mọi dẫn chứng là mã nguồn hiện tại hoặc `android.jar` API 34 trên máy build; không có DAC thật hay thiết bị API 34 nào được dùng.

## 1. Kiến trúc âm thanh hiện tại

```
File/NAS/FTP/SMB/Cloud ─► (FLAC→WAV ảo `FlacPcm`, DSF/DFF→PCM `DsdPcm`)  Decoders.kt:36-37
        └► ExoPlayer (media3 1.3.1, build.gradle.kts:58) Playback.kt:347
              └► DefaultAudioSink  Playback.kt:327  ──► [DspProcessor: EQ/preamp/balance] ──► android.media.AudioTrack ──► Android mixer/HAL ──► DAC
Thiết bị ngoài (UPnP/Cast): gửi file gốc hoặc DoP (chỉ UPnP, DSD64)  Signal.kt:13
```
- Toàn bộ phát cục bộ đi qua **một** đường: ExoPlayer → `DefaultAudioSink` → `AudioTrack`. Không có lớp trừu tượng "output backend"; điểm nối hiện có là `buildAudioSink` (Playback.kt:326-345) và `setPreferredAudioDevice` (Playback.kt:359, 380).
- `PlaybackService` (BackgroundAccess.kt:84) chỉ là Service nền (`foregroundServiceType=mediaPlayback`); ExoPlayer nằm trong object `Playback`, không trong Service.
- Không có mã NDK (`app/src/main/cpp`, `jniLibs` không tồn tại). Không có thư viện USB.

## 2. Trả lời 10 câu hỏi (có dẫn chứng)

| # | Câu hỏi | Trả lời | Dẫn chứng |
|---|---|---|---|
| 1 | AudioTrack có được định tuyến tới USB DAC không? | **Có, qua Android**: người dùng chọn thiết bị trong trang Đầu ra, app gọi `ExoPlayer.setPreferredAudioDevice(AudioDeviceInfo)`; Android tự định tuyến AudioTrack. | Playback.kt:359, 380; AudioSettings.kt:105-109 (`sinks`, `current`) |
| 2 | Android chọn USB DAC thế nào? | Theo chính sách định tuyến + thiết bị ưu tiên của app. Khoá thiết bị = loại\|địa chỉ\|tên (không dùng `id`). App chỉ biết thiết bị *đang* định tuyến khi API ≥ 33 qua `getAudioDevicesForAttributes` và Android trả đúng 1 thiết bị; nếu không → "Route Unknown". | AudioSettings.kt:53-74; BitPerfectProbe.kt:66-76; BitPerfect.java:101-105 |
| 3 | App yêu cầu AudioTrack định dạng nào? | Không tự đặt: `DefaultAudioSink` lấy tần số/kênh từ nguồn. Mã hoá: mặc định 16-bit; nếu bật "Hi-res" thì **PCM float 32-bit** (`setEnableFloatOutput`). Không có đường xuất PCM 24-bit/32-bit nguyên (int) do app điều khiển. App tự ghi nhận trong `BitPerfect.java:125`: ExoPlayer hạ >16-bit xuống 16-bit khi không bật float. | Playback.kt:327-330, 351 (`rf.setEnableAudioFloatOutput`); OutputPage.kt:151; BitPerfect.java:125 |
| 4 | App có biết định dạng thực sự tới DAC không? | **Không.** Chỉ biết định dạng *vào* AudioSink (`ForwardingAudioSink.configure` → `sinkFmt`), cộng khả năng thiết bị công bố (`AudioDeviceInfo.sampleRates/encodings`) và `PROPERTY_OUTPUT_SAMPLE_RATE`. Không đọc được định dạng mixer/HAL/USB. | Playback.kt:333-337; BitPerfectProbe.kt:5-17 (chú thích), 112-130 |
| 5 | Có resample không? | **App không resample** (DsdPcm tạo PCM ở 44.1/88.2/176.4 kHz theo cài đặt; FLAC giữ nguyên tần số). **Android mixer có thể resample** nếu tần số AudioTrack ≠ tần số mixer của route; app không đo được, chỉ gợi ý `MIXER_RATE_HINT`. | BitPerfect.java:129,139-140; Decoders.kt:37 |
| 6 | Có áp dụng âm lượng phần mềm / DSP không? | **DSP có**: `DspProcessor` (EQ 10 băng, preamp, balance) nằm trong chuỗi AudioSink; khi phẳng thì chép nguyên byte. **ReplayGain: không có** (grep không thấy). **Fade/âm lượng player: không thấy** (không gọi `setVolume`). Âm lượng hệ thống (STREAM_MUSIC) vẫn do Android áp, app chỉ ghi `VOLUME_BELOW_MAX`/`VOLUME_NOT_VERIFIED`. | Dsp.kt:56-99; Playback.kt:330; BitPerfect.java:155-156 |
| 7 | Có triển khai `AudioMixerAttributes` BIT_PERFECT không? | **Không.** Grep `AudioMixerAttributes|BIT_PERFECT|MixerAttributes` chỉ khớp enum `Status.NOT_BIT_PERFECT` của logic đánh giá riêng của app, không phải API Android. | grep toàn `app/src/main` |
| 8 | Có truyền tải USB Audio trực tiếp không? | **Không.** `UsbManager` chỉ được dùng để (a) đọc VID/PID khớp theo tên sản phẩm, (b) đếm ổ lưu trữ USB. Không có `UsbDeviceConnection`, claimInterface, endpoint, transfer; manifest không khai báo `android.hardware.usb.host` hay intent filter USB. | BitPerfectProbe.kt:75; StorageVolumes.kt:24; AndroidManifest.xml |
| 9 | Có DoP / Native DSD qua USB không? | **Không qua USB.** DSD cục bộ luôn → PCM bằng FIR (`DsdPcm`, mất tính nguyên bit DSD, app tự gắn nhãn `DSD_TO_PCM` = NOT_BIT_PERFECT). **DoP có**, nhưng **chỉ khi gửi tới renderer UPnP** (DSD64 → PCM 24-bit/176,4 kHz, `DopPcm`); không dùng cho phát cục bộ. Native DSD: không có. | Decoders.kt:37; DopPcm.java:5-15; Signal.kt:12-13; BitPerfect.java:107-111 |
| 10 | Tính năng nào bị ảnh hưởng nếu thêm backend mới? | Xem mục 3. | |

## 3. Bề mặt bị ảnh hưởng nếu thêm backend

- **Rủi ro cao (đụng đường phát):** `Playback.build()` (dựng ExoPlayer/AudioSink), `reapplyDevice` / `pauseIfSelectedOutputLost` / `retryAfterFailure` (Playback.kt:~365-392), `applySettings` (dựng lại player), `PlayLogic.decide` (phục hồi lỗi/hạ tốc độ DSD).
- **Phụ thuộc vào AudioSink:** `LevelProcessor` (VU, đo ở cửa vào sink — ExoPlayer **không** có backend USB nên backend mới phải tự cấp dữ liệu cho VU), `Playback.sinkFmt`, `Spectrogram`.
- **Trạng thái/UI:** `BitPerfect.java` + `BitPerfectProbe.kt` + `BitPerfectUi.kt`, `DeviceCatalog`/`DeviceRegistry`/`DeviceVerification` (mô hình xác minh 4 mức đã có; cần thêm nhận biết "backend đang dùng"), `OutputPage.kt`, `SoundScreen.kt`, thông tin "Đường tín hiệu" trong NowPlaying/SciFi.
- **Không bị ảnh hưởng nếu backend mới là tuỳ chọn tách riêng:** UPnP/DLNA và Cast (rẽ nhánh `rc != null`, ExoPlayer chỉ giữ hàng đợi), Cloud/FTP/SMB (nguồn dữ liệu, độc lập đầu ra), thư viện, hàng đợi.
- **Test hiện có liên quan (chạy trên JVM, không cần thiết bị):** `BitPerfectTests`, `DeviceCatalogTests`, `DeviceRegistryTests`, `DeviceVerificationTests`, `DsdPcmTests`, `FlacPcmTests`, `AudioCoreTests` (~10.4k kiểm tra qua `run_core_tests.sh`). Không có test nào cho USB/AudioTrack thật.

## 4. Khả thi Giai đoạn 2 — Android USB Bit-perfect

**Đã xác minh trên `android.jar` API 34 (máy build):**
- Có `AudioMixerAttributes`, `AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT`.
- Có `AudioManager.getSupportedMixerAttributes`, `setPreferredMixerAttributes`, `getPreferredMixerAttributes`.
- **Không có** `AudioTrack.setPreferredMixerAttributes` (đã quét `AudioTrack.class`). Đề bài ghi API này nằm ở AudioTrack là không đúng: API nằm ở **`AudioManager`**, gắn theo (`AudioAttributes`, `AudioDeviceInfo`) chứ không theo từng track.

**Kết luận: khả thi, chỉ trên Android 14+ (API 34).** Dưới 34 giữ nguyên đường hiện tại. Cách làm:
1. Chỉ gọi khi `SDK_INT ≥ 34` và thiết bị đích (USB) có trong danh sách `getSupportedMixerAttributes(device)` với hành vi BIT_PERFECT.
2. Gọi `setPreferredMixerAttributes(USAGE_MEDIA/MUSIC attrs, device, attrs)`; kết quả trả về (thành công/ không hỗ trợ/ lỗi) hiển thị nguyên văn; theo dõi `OnPreferredMixerAttributesChangedListener` để biết yêu cầu có thật sự được áp.
3. Gọi lại khi thiết bị cắm/rút (đã có `AudioDeviceCallback`, Playback.kt:309).
4. Trạng thái tách riêng: *Requested* → *Accepted (Android báo)* → tuyệt đối không tự nâng lên *Verified*.

**Rủi ro/ràng buộc đã thấy (cần thiết bị thật để chốt):**
- **Khớp định dạng:** chế độ BIT_PERFECT chỉ có hiệu lực khi AudioTrack dùng đúng tần số/kênh/mã hoá mà mixer attributes quy định. Hiện sink chỉ ra 16-bit hoặc float (mục 2, câu 3); nếu HAL USB chỉ liệt kê PCM int 24/32-bit thì cần cho `DefaultAudioSink` xuất đúng định dạng đó. **Chưa xác minh** media3 1.3.1 có hỗ trợ xuất PCM 24/32-bit int hay phải nâng media3/viết AudioProcessor — cần kiểm tra mã nguồn media3 trước khi ước lượng công sức.
- **DSP/EQ phải tắt cứng** khi bật chế độ (Giai đoạn 8) — `DspProcessor` đang nằm trong chuỗi; khi chế độ bật cần vô hiệu hoá và báo lý do. Âm lượng hệ thống: Android BIT_PERFECT thường cố định âm lượng phần mềm; hành vi phụ thuộc HAL, phải ghi nhận chứ không giả định.
- **TV Mibox 4 chạy Android 12** (đã ghi trong ghi chú vận hành) → **không có API này**; chức năng chỉ dùng được trên điện thoại/TV Android 14+. Chưa có thiết bị Android 14 trong tay để thử (cần xác nhận).
- Gọi API thành công ≠ đã bit-perfect thật; nhãn phải là "Android báo đã chấp nhận".

## 5. Khả thi Giai đoạn 3 — Direct USB Exclusive

**Bằng chứng về API Android (đã quét `android.jar` API 34):** `UsbDeviceConnection` có `claimInterface`, `bulkTransfer`, `controlTransfer`, `getFileDescriptor`, `requestWait`/`UsbRequest`; **không có truyền isochronous** trong API Java. USB Audio Class phát nhạc cần **endpoint isochronous** (kể cả feedback endpoint với chế độ asynchronous). Do đó:

- **Không thể làm hoàn toàn bằng Java.** Cần mã native (NDK) gửi URB isochronous qua `usbfs` bằng file descriptor lấy từ `UsbDeviceConnection.getFileDescriptor()`.
- **Hướng ứng viên (chưa kiểm chứng trên phần cứng):**
  - **A. libusb (NDK)** bọc fd hệ thống (`libusb_wrap_sys_device`, không dò thiết bị) + `libusb_submit_transfer` kiểu isochronous. Giấy phép libusb: **LGPL-2.1** (theo hiểu biết của mình, chưa tra lại nguồn; cần xác nhận trước khi dùng; liên kết động `.so` + đính kèm thông báo/ mã nguồn thư viện; repo công khai nên khả thi về pháp lý nhưng phải làm đúng).
  - **B. Tự viết lớp gọi ioctl `USBDEVFS_SUBMITURB`/`REAPURB`** (JNI nhỏ, không phụ thuộc ngoài). Ít phụ thuộc nhưng đúng là "driver tự viết" mà đề bài cấm làm suy đoán; chỉ chấp nhận nếu A không chạy được.
  - Phân tích mô tả UAC1/UAC2 (descriptor, alt-setting, sample-rate control, feedback) phải tự viết trong cả hai hướng (libusb không có lớp audio).
- **Rủi ro nền tảng chưa loại bỏ:**
  - Driver kernel `snd-usb-audio` đang giữ interface: phải ngắt (`claimInterface(force=true)` / `USBDEVFS_DISCONNECT`); khi đó **Android mất đầu ra USB** (thông báo, ứng dụng khác, mixer hệ thống) cho tới khi nhả. Phải khôi phục an toàn khi app bị kill/rút cáp/Service restart.
  - Khả năng truy cập `usbfs` của app, SELinux và khác biệt theo hãng/ROM/kernel (TV box thường rất khác điện thoại) — **chỉ biết được khi chạy thử thật**.
  - Thời gian thực: cần luồng nền ưu tiên cao, không cấp phát bộ nhớ trong vòng truyền, xử lý feedback/clock cho DAC asynchronous, underrun.
  - USB-C điện thoại cấp nguồn thấp; TV box có thể chỉ có USB-A không đủ nguồn cho DAC bus-power.
- **Khác biệt điện thoại vs TV:** nhiều khả năng cùng mã nhưng **ma trận tương thích riêng** (quyền host, nguồn, kernel). Mibox 4 (Android 12) là thiết bị đại diện TV duy nhất đã biết; chỉ được đọc log, không được cài/chạy thử nếu chưa có phép mới.
- **DSD:** DoP = PCM 24-bit/176,4 kHz → cùng đường PCM (đã có `DopPcm`, cần mở rộng cho phát cục bộ, vì hiện chỉ gửi UPnP). Native DSD qua USB phụ thuộc giao thức từng DAC (UAC2 raw-data hay vendor-specific) → hoãn tới khi PCM ổn định và có DAC cụ thể.

**Kết luận khả thi:** *Có đường kỹ thuật hợp lý (NDK + usbfs isochronous, libusb là ứng viên), nhưng CHƯA được chứng minh là chạy được trên Android thật và trên TV.* Theo đúng đề bài ("không viết driver theo suy đoán"), **không được vào Giai đoạn 4** cho tới khi có một **spike thử nghiệm với DAC thật** chứng minh: (1) ngắt/claim interface, (2) đọc descriptor, (3) gửi được URB isochronous PCM 16/44.1 và nghe/đo được, (4) khôi phục khi rút cáp. Mình không có DAC và không có quyền chạy thử trên TV, nên bước này cần người dùng có DAC/điện thoại tham gia.

## 6. Kiến trúc đề xuất (khi được duyệt)

Không dùng framework mới. Tối thiểu hoá thay đổi lên Audio Engine:
- Thêm interface nhỏ `OutputBackend` (id, trạng thái, `describe()`: backend thật đang dùng/ định dạng đàm phán/ lý do không khả dụng) chỉ để **báo cáo và chọn chế độ**; đường phát mặc định vẫn là ExoPlayer→DefaultAudioSink→AudioTrack **không đổi**.
- Chế độ 1 `Android Output` = hiện tại (mặc định, không bắt buộc đổi).
- Chế độ 2 `Android USB Bit-perfect` = cùng đường AudioTrack + `setPreferredMixerAttributes` (Giai đoạn 2).
- Chế độ 3 `Direct USB Exclusive` = backend riêng, **không qua AudioTrack**; nối vào ExoPlayer bằng `AudioSink` tuỳ biến (`ForwardingAudioSink` đã được dùng sẵn) để giữ nguyên điều khiển phát/tua/hàng đợi; lỗi → báo và **yêu cầu người dùng chọn lại**, không tự chuyển (Playback hiện đã có tiền lệ: tạm dừng thay vì tự đổi đầu ra, Playback.kt:~365).
- Trạng thái xác minh mới (tách khỏi nhau): `Connected / PermissionGranted / InterfaceClaimed / SessionActive / FormatNegotiated / Streaming / BP-Requested / BP-Accepted`, và **Verified chỉ khi có bằng chứng ngoài** (hiện `BitPerfect.Status.VERIFIED` đã đòi `pathProof` hoặc hồ sơ thiết bị; giữ nguyên nguyên tắc: USB luôn ra `USB_ACTUAL_UNVERIFIED` trừ khi có bằng chứng, BitPerfect.java:152).

## 7. Các điểm chưa kiểm chứng / giới hạn của báo cáo này

- Chưa chạy bất kỳ thứ gì trên điện thoại API 34, DAC, hay TV; mọi nhận định về hành vi HAL/kernel là **suy luận từ API và mã nguồn**, ghi rõ ở trên.
- Chưa đọc mã nguồn media3 1.3.1 để xác nhận khả năng xuất PCM int 24/32-bit (chỉ dựa vào chú thích nội bộ của app tại BitPerfect.java:125).
- Giấy phép libusb và khả năng build NDK chưa kiểm tra lại từ nguồn chính thức.
- Số liệu "hơn 10.4k kiểm tra" là kết quả `run_core_tests.sh` ở lần chạy gần nhất của phiên trước, không chạy lại trong báo cáo này.

## 8. Đề xuất bước tiếp (theo đúng thứ tự Stage của đề bài)

1. **Stage 2 làm được ngay, rủi ro thấp**: phát hiện + yêu cầu BIT_PERFECT (API 34), tắt DSP khi bật, hiển thị trạng thái trung thực. Cần xác nhận mức hỗ trợ media3 24-bit trước (nửa ngày đọc mã nguồn), và đã xác nhận không đổi đường mặc định.
2. **Stage 3 spike với DAC thật** (cần người dùng cung cấp DAC + thiết bị Android): chỉ chứng minh isochronous + claim/restore, chưa tích hợp vào player.
3. Chỉ khi spike đạt mới làm Stage 4 (PCM), rồi TV, rồi DSD.
