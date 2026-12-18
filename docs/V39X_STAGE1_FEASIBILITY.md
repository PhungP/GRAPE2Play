# v3.9.x Giai đoạn 1 — Báo cáo khả thi Exclusive USB Backend (Android 12)

Ngày: 2026-12-14, chốt 2026-12-15 · Nhánh `feasibility-v39-stage1` (cắt từ `fix-3.8.2-media-key-repeat`) · Tài liệu trên nhánh này không có mã. Mã spike S0..S3c nằm ở các nhánh `spike-usb-*` riêng, **không vào `main`, không vào Stable**.
Trạng thái: **GIAI ĐOẠN 1 ĐÃ CHỐT (xem mục 10)**: đường kỹ thuật đã được chứng minh ở mức spike trên một máy + một DAC; chưa vào Giai đoạn 2, không backend nào được viết. AudioTrack vẫn là mặc định/dự phòng.
Kế thừa: `USB_EXCLUSIVE_FEASIBILITY_ANDROID12.md` và `USB_AUDIT_FEASIBILITY.md` (nhánh `spike-usb-s0`), cộng dữ liệu thật của spike S0 (đọc descriptor, không claim).

## 0. Phân loại bằng chứng
| Ký hiệu | Nghĩa |
|---|---|
| **[ĐO]** | Lấy từ thiết bị thật trong S0/S4 (một điện thoại Android 12 + một dongle CX31993) |
| **[MÃ]** | Đọc từ mã nguồn hiện tại / `android.jar` |
| **[SUY LUẬN]** | Từ kiến thức chung về Linux USB/UAC, **chưa kiểm chứng ở đây** (không tra lại nguồn chính thức trong lần này) |

## 1. Hiện trạng [MÃ]
- Phát cục bộ chỉ có một đường: ExoPlayer (Media3 1.3.1) → `DefaultAudioSink` → `AudioTrack` → Android mixer/HAL → DAC.
- Không có `UsbDeviceConnection`, `claimInterface`, `getFileDescriptor`; manifest không khai báo `android.hardware.usb.host`, không có intent filter USB.
- `app/build.gradle.kts`: minSdk 26, targetSdk/compileSdk 34; **không có NDK, CMake, `abiFilters`**. Máy build hiện tại **không có NDK/CMake** (`~/Library/Android/sdk/ndk`, `cmake` không tồn tại) → phải cài trước khi có bất kỳ mã native nào.
- Các điểm nối đường phát: `Playback.build()`/`buildAudioSink`, `reapplyDevice`, `pauseIfSelectedOutputLost`, `retryAfterFailure` (mới sửa ở 3.8.2), `LevelProcessor`/`Spectrogram` (đo ở cửa vào sink).

## 2. Dữ liệu thật về DAC mục tiêu (S0) [ĐO]
Thiết bị: Synaptics CX31993 + MAX97220, VID 06cb PID 1594, `bcdUSB 0x0201`, 440 byte descriptor, 1 cấu hình.

| Mục | Giá trị đo được | Ý nghĩa cho backend |
|---|---|---|
| Lớp | **UAC2** (`bcdADC 0x0200`), IAD gom interface 0–2 | Phải viết UAC2, không phải UAC1 |
| Interface 0 | Audio Control | Chứa clock/unit; điều khiển qua control transfer |
| Interface 1 (phát) | alt 1 = 16-bit (subslot 2 B), alt 2 = 24-bit (3 B), alt 3 = 32-bit (4 B); 2 kênh; `bmFormats = PCM` | PCM 16/24/32 khả dụng. **Không có IEEE_FLOAT, không có RAW_DATA/DSD** trong descriptor |
| Endpoint phát | `0x01 OUT`, **isochronous, đồng bộ kiểu "synchronous"**, `maxPacket` 192/288/384, `bInterval=1` | **Không có endpoint feedback** → không cần viết cơ chế feedback; gói đều theo SOF |
| Interface 2 (thu) | 1 kênh 16/24-bit, `0x81 IN` iso | Không dùng cho phát; chỉ cần để không làm hỏng cấu trúc |
| Clock | 2 clock source (id 9 phát, id 10 thu), **internal programmable**, `bmControls=0x07` (đọc/ghi tần số) | Tần số đặt bằng `SET_CUR` lên clock 9 qua control transfer (Java API đủ cho bước này). Danh sách tần số hợp lệ nằm ở `RANGE` control, **chưa đọc** |
| Feature unit | Master: **mute có, volume KHÔNG** | DAC không có volume phần cứng qua USB → xem rủi ro 5.6 |
| HID (interface 3) | `0x83 IN` interrupt, báo PLAY_PAUSE, VOL_UP, VOL_DOWN | Là interface tách; nguồn gốc lỗi "phím ma" 3.8.2. Backend không được chạm HID |
| Tốc độ bus | Suy ra **high-speed** (maxPacket 192 B ứng với 48 khung/microframe 125 µs → tối đa 384 kHz, khớp `AudioDeviceInfo` báo 8–384 kHz ở S4) | Băng thông thừa: 24-bit/192 kHz stereo ≈ 1,15 MB/s so với ~60 MB/s bus. **Suy ra từ số liệu, chưa đọc tốc độ trực tiếp** |

Hệ quả: DAC này là **ca dễ nhất** của UAC2 (không feedback, PCM thuần, clock lập trình được). Nó **không đại diện** cho DAC async cao cấp. Kết quả trên CX31993 không chứng minh được cho DAC khác.

## 3. Câu hỏi khả thi theo brief
| # | Hạng mục brief | Đánh giá | Bằng chứng | Chắc chắn |
|---|---|---|---|---|
| 1 | **USB Host API trên Android 12** | Có: `UsbManager`, `requestPermission`, `openDevice`, `getRawDescriptors`, `claimInterface(intf, force)`, `controlTransfer`, `bulkTransfer`, `getFileDescriptor`. **Không có isochronous trong API Java** | [MÃ] `android.jar` 34; [ĐO] `openDevice` + `getRawDescriptors` chạy thật ở S0 | Cao |
| 2 | **Quyền USB** | Quyền theo thiết bị qua hộp thoại hệ thống; đã cấp thành công ở S0 trên điện thoại. Cần khai báo `android.hardware.usb.host` (`required=false` để không loại máy khỏi Play/TV) | [ĐO] S0 | Cao |
| 3 | **Tương thích UAC** | UAC2 đã xác nhận cho CX31993; UAC1 và các DAC khác **chưa có mẫu**. Thiết kế phải tách tầng "đọc descriptor → mô hình thiết bị" (đã có `UsbDescParser` ở nhánh spike, 5 test JVM) | [ĐO] 1 DAC | Trung bình |
| 4 | **Xung đột claim interface với driver audio Android** | Lõi rủi ro. Claim interface audio buộc **ngắt `snd-usb-audio`** khỏi interface đó; Android mất đầu ra USB (và có thể gỡ cả card ALSA của DAC) cho tới khi nhả. Phải nhả khi dừng/rút/app chết. Việc kernel có tự gắn lại driver khi `releaseInterface`/`close` hay không: **chưa biết, phải đo ở S1**; phương án dự phòng là hướng dẫn rút/cắm | [SUY LUẬN] | Thấp–Trung bình, **chưa kiểm chứng** |
| 5 | **libusb / NDK** | Cần native vì isochronous. Ứng viên A: libusb bọc fd (`libusb_wrap_sys_device`) + `libusb_submit_transfer` iso. Ứng viên B: gọi `ioctl USBDEVFS_SUBMITURB/REAPURB` qua JNI, không phụ thuộc ngoài. libusb là LGPL-2.1 theo hiểu biết của mình — **chưa tra nguồn chính thức** trong báo cáo này; phải xác nhận trước khi đưa vào repo. **Chưa có NDK trên máy build** | [MÃ] không NDK; [SUY LUẬN] phần còn lại | Trung bình |
| 6 | **Băng thông** | PCM 24-bit/192 kHz stereo ≈ 1,15 MB/s; 32-bit/384 kHz ≈ 3,07 MB/s; trong khả năng high-speed. Nếu thiết bị rơi về full-speed (12 Mbit/s ≈ 1,5 MB/s thực dụng), 192 kHz/24-bit **không** chạy được | [SUY LUẬN] từ [ĐO] maxPacket | Trung bình |
| 7 | **Buffering** | Gói 125 µs; cần nhiều URB đang bay (ví dụ vòng 8–16 URB, mỗi URB 8 gói = 1 ms), luồng nền ưu tiên cao, không cấp phát bộ nhớ trong vòng gửi, xử lý underrun/overrun. Đồng bộ clock: DAC "synchronous" bám SOF nên không drift tương đối như async, nhưng nguồn nhịp phía điện thoại (AudioSink/ExoPlayer) vẫn cần bộ đệm | [SUY LUẬN] | Trung bình |

## 4. Kiến trúc đề xuất (chỉ khi spike đạt)
- Giữ AudioTrack làm mặc định và fallback. Backend USB là tuỳ chọn tách rời, bật theo thiết bị.
- Tầng: `UsbDeviceModel` (từ descriptor) → `UsbExclusiveSession` (permission/claim/restore, khóa sở hữu duy nhất) → `NativeIsoWriter` (JNI, vòng URB) → `ExclusiveAudioSink` (thay `DefaultAudioSink`, nhận PCM từ ExoPlayer, cấp dữ liệu cho VU/Spectrogram, báo vị trí phát cho seek/pause).
- Không đụng: UPnP, Cast, Cloud, thư viện, EQ (EQ vẫn là DSP trong chuỗi nên bật EQ = không bit-perfect, đã có nhãn).
- Trạng thái hiển thị riêng: *Requested → Opened → Streaming*; chỉ gắn "Verified" khi app **tự biết** những byte nó đã gửi (đây chính là lợi ích mà quyết định "dừng ở S4" đã chốt).

## 5. Rủi ro (xếp theo mức nguy hiểm)
1. **Isochronous qua usbfs trên ROM/kernel cụ thể** (SELinux, quyền `usbfs`): nếu không chạy trên điện thoại Android 12 của tester thì hướng này dừng. **Chưa biết.**
2. **Mất đầu ra USB của Android và kẹt trạng thái** nếu app chết khi đang claim. Cần cơ chế nhả (Service `onDestroy`, `ACTION_USB_DEVICE_DETACHED`, watchdog), và kịch bản người dùng rút/cắm để khôi phục.
3. **Phần UAC tự viết** (descriptor, clock `SET_CUR`/`RANGE`, đổi alt-setting, đồng bộ khung) chỉ kiểm được bằng DAC thật; một DAC không đủ.
4. **Đồng bộ với ExoPlayer**: sink tuỳ biến phải xử lý `handleBuffer`, `getCurrentPositionUs`, `flush`, pause/seek, thay đổi định dạng giữa bài (gapless).
5. **Hai backend cùng chiếm USB**: cần khóa sở hữu; chặn AudioTrack ra cùng thiết bị khi exclusive đang mở.
6. **Âm lượng**: DAC không có volume phần cứng (feature unit chỉ có mute). Âm lượng phím hệ thống sẽ **không tác dụng** khi exclusive. Hoặc để người dùng chỉnh bằng núm ngoài, hoặc thêm gain phần mềm (mất bit-perfect, phải ghi rõ). Cần quyết định sản phẩm trước Giai đoạn 2.
7. **HID cùng thiết bị**: không claim interface 3; giữ nguyên bộ lọc `HidKeyGate`/`HidAttachQuarantine` (3.8.2).
8. **Công cụ build**: chưa có NDK/CMake; thêm native làm tăng kích thước APK, ABI (`arm64-v8a` đủ cho thiết bị mục tiêu?) và yêu cầu kiểm tra giấy phép.
9. **TV (Mibox 4, Android 12)**: nguồn USB-A và kernel khác điện thoại; không được cài/chạy thử nếu chưa có phép riêng (ghi chú vận hành).

## 6. Giới hạn của báo cáo này
- Chỉ **một** thiết bị, **một** DAC, **chỉ đọc** descriptor. Chưa claim, chưa truyền dữ liệu, chưa chạy NDK.
- Chưa đọc `RANGE` của clock (danh sách tần số hợp lệ), chưa đo tốc độ bus trực tiếp.
- Hành vi gắn lại driver, SELinux và `usbfs` chưa kiểm chứng.
- Giấy phép libusb và khả năng build NDK chưa tra nguồn chính thức.
- Không có kết luận về DSD (descriptor của DAC này **không** quảng bá RAW_DATA nên Native DSD không áp dụng cho nó).

## 7. Kết luận khả thi
**Có đường kỹ thuật hợp lý (NDK + isochronous qua usbfs), CHƯA được chứng minh.** CX31993 là DAC thuận lợi (UAC2, synchronous, không feedback, PCM 16/24/32). Theo brief, **không viết backend** trước khi spike chứng minh được: mở/claim → gửi iso → nghe/đo được → nhả sạch.

## 8. Kế hoạch spike đề xuất (chưa làm, cần duyệt từng bước)
| Bước | Nội dung | Điều kiện đạt | Rủi ro với DAC/máy |
|---|---|---|---|
| S0 | Đọc descriptor | **ĐÃ XONG** | Không |
| S0.5 | Chỉ đọc thêm: `GET_RANGE` clock 9 (tần số), tốc độ bus, `AudioManager`/`/proc` không cần quyền | Có danh sách tần số hợp lệ | **ĐÃ XONG (kết quả: bị từ chối, xem 8.1)** |
| S1 | Claim interface 1 (force), chọn alt 1 (16-bit), rồi **nhả** và quan sát Android có khôi phục đầu ra USB không; đo xem cần rút/cắm không | Nhả sạch, hoặc biết chắc cách khôi phục | **Trung bình**: tạm mất tiếng USB; dự phòng rút/cắm | **ĐÃ CHẠY 1 LẦN (xem 8.2): claim/alt thành công; khôi phục CHƯA kết luận.**
| S2 | Cài NDK, gửi iso một âm thử sin vài giây (16-bit/44,1 rồi 24-bit/96) | DAC ra âm, 0 lỗi URB | Trung bình (âm lượng đột ngột: **giảm âm lượng trước khi thử**, nghe bằng tai nghe có thể hại tai) | **ĐÃ CHẠY 1 LẦN (xem 8.4): tầng USB không lỗi; nghe được hay không CHỜ người test báo.**
| S3 | 5 phút liên tục + rút/cắm + kill app | Không treo, không rò interface, không vòng khôi phục | Trung bình | **ĐÃ CHẠY (xem 8.7, 8.8): 5 phút sạch; rút cáp dừng có kiểm soát; kill app để clock sai → câm, nút phục hồi cứu được.**

Mỗi bước: build bản thử nghiệm trên nhánh spike, đăng pre-release, **không vào Stable/`main`**, báo cáo theo mẫu (nguyên nhân/giả thuyết, file, diff, build, test JVM, test thiết bị thật, hồi quy, tồn đọng, bước tiếp).

### 8.1 Kết quả S0.5 (bản `v3.9.0-s05b`, một máy Android 12 + CX31993) [ĐO]
- Tốc độ bus: **không đọc được** (sysfs không cho đọc từ app). Tốc độ high-speed vẫn chỉ là **[SUY LUẬN]** từ `bInterval=1`, `maxPacket` và dải 8–384 kHz của S4.
- Clock 9 và clock 10: `GET_RANGE` và `GET_CUR` đều trả **-1**. `UsbDeviceConnection.controlTransfer` chỉ trả -1 khi lỗi, **không cho mã lỗi** nên không biết lỗi cụ thể.
- Lý do nghi ngờ (**[SUY LUẬN], chưa chứng minh**): usbfs đòi interface phải được tiến trình này claim trước khi gửi control transfer có người nhận là interface; interface Audio Control đang do driver hệ thống giữ. Hướng khác chưa loại trừ: SELinux/ROM chặn, hoặc tham số yêu cầu chưa đúng với chip này.
- Ý nghĩa: **không có đường chỉ-đọc** để hỏi clock mà không claim. Muốn đọc dải tần số thật của DAC, cần claim interface 0 (Audio Control) — tức là thuộc **S1**, cần duyệt riêng.
- Phần chưa ảnh hưởng: danh sách tần số 8–384 kHz đã có từ S4 qua `AudioDeviceInfo` (Android báo), nên thiếu `GET_RANGE` chưa chặn việc đánh giá khả thi; chỉ chặn việc kiểm tra tần số thật mà DAC chấp nhận.
- Đồng thời, S0c cho thấy HID (`PLAY_PAUSE`, `VOL_UP`, `VOL_DOWN`) là một thiết bị nhập riêng trùng VID/PID với DAC; backend không được claim interface 3.

### 8.2 Kết quả S1 (bản `v3.9.0-s1`, một lần chạy, một máy Android 12 + CX31993) [ĐO]
- `claimInterface(0, force=false)` = false; `force=true` = **true**. Tương tự interface 1: false rồi true. Interface 3 (HID) không đụng.
- Sau khi claim interface 0, `GET_RANGE` và `GET_CUR` **đọc được** (trước đó S0.5 không claim thì -1). Điều này **nhất quán** với giả thuyết "phải claim mới gửi được control transfer tới interface", nhưng chưa phải chứng minh cô lập (chỉ so sánh hai bản/lần chạy).
- **Clock 9 (phát):** rời rạc 8000, 16000, 32000, 44100, 48000, 96000, **192000, 384000 Hz**; hiện tại 48000. **Không có 88200 và 176400 Hz.** Hệ quả: nhạc họ 44,1 kHz chỉ native tới 44,1 kHz; 88,2/176,4 kHz phải chuyển về 96/192 kHz (resample) hoặc không phát native. Cần nêu rõ trong thiết kế.
- **Clock 10 (thu):** tới 96000 Hz; hiện tại 96000.
- `setInterface(1, alt 1 = 16-bit)` = true, `setInterface(1, alt 0)` = true: kernel chấp nhận chọn alt streaming. `releaseInterface` 1 và 0 đều true, close OK. Toàn bộ mất khoảng 0,7 giây.
- **Khôi phục: CHƯA kết luận.** Android vẫn liệt kê đầu ra USB (id không đổi) và `AudioDeviceCallback` không ghi sự kiện rút/thêm nào. Nhưng bản S1 này thoát vòng quan sát ngay lần đầu thấy đầu ra (0 ms), nên **không quan sát 15 giây** như dự định; và việc liệt kê còn thấy thiết bị **không chứng minh** âm thanh còn ra được. Chưa biết kernel có gắn lại `snd-usb-audio` hay không. Cần: (a) người test phát nhạc ngay sau S1 và báo còn ra tiếng không, (b) sửa vòng quan sát để chạy đủ thời gian.
- Chưa có: isochronous, thông lượng, độ ổn định, bất kỳ phép đo nào ở tầng dữ liệu. S1 mới chứng minh quyền điều khiển, chưa chứng minh truyền âm thanh.

### 8.3 Bổ sung sau S1: phát nhạc ngay sau claim/nhả [ĐO một phần]
- Người test báo (lời kể, không đo): **bấm Play thì có tiếng sau khoảng 1,5 giây**, không cần rút/cắm DAC. Đây là hiện tượng người dùng nghe được, không có số đo; **chưa có mốc so sánh** (không biết trước S1 độ trễ là bao nhiêu), nên không quy độ trễ cho S1.
- Nhật ký phím cùng phiên: id thiết bị âm thanh 3615/3618 giữ nguyên từ lúc cắm tới hết nhật ký (khoảng 455 s), **không có sự kiện rút/thêm** nào quanh S1.
- Cơ chế gắn lại driver **chưa biết**: `claimInterface(force=true)` chỉ thành công khi driver hệ thống bị gỡ (lần `force=false` bị từ chối), vậy mà Android không báo rút thiết bị. Có thể Android tự gắn lại driver khi `releaseInterface` (nhớ từ mã AOSP, **chưa kiểm lại trong phiên này**). Cần kiểm trên nhiều máy/ROM trước khi coi là bảo đảm.
- HID: PLAY_PAUSE bị kẹt/lặp hàng trăm lần (rep tới 2170) vẫn bị bộ lọc bỏ; mọi lệnh phát/dừng trong phiên đều là `USER_REQUEST` do chạm màn hình. Hành vi kẹt phím này đã thấy trong log trước S1, nên **không quy cho S1**.
- Cập nhật kết luận S1: claim, đọc clock, chọn alt, nhả đều chạy; sau đó phát nhạc bình thường (1 máy, 1 DAC, 1 lần). Vẫn chưa có isochronous.

### 8.4 Kết quả S2 (bản `v3.9.0-s2`, một lần chạy, một máy Android 12 + CX31993) [ĐO ở tầng USB]
- Đặt clock: `SET_CUR` 44100 Hz trả 4 byte, `GET_CUR` đọc lại 44100; sau khi gửi, trả về 48000 và `GET_CUR` = 48000.
- `USBDEVFS_GET_SPEED` = 3 (**high-speed**): đo được trực tiếp, thay cho suy luận trước đây. Endpoint 0x01, maxPacket 192, interval 1.
- Isochronous OUT bằng usbfs, không libusb, không NDK lib ngoài: 613 URB, 24520 gói, **0 lỗi URB, 0 lỗi gói, 0 gói ngắn**; byte yêu cầu = byte thực tế = 540664.
- Thời gian thực 3066 ms so với thời lượng dữ liệu 3065 ms (lệch 1 ms): bộ điều khiển host tiêu thụ gói đúng nhịp 8000 gói/giây. Lưu ý: số này chứng minh lịch truyền đúng, **không tự chứng minh** DAC phát đúng âm.
- Nhả sạch: `setInterface` alt 0, `releaseInterface` 1 và 0, close đều thành công; đầu ra USB trong danh sách Android không đổi id (dòng "khôi phục sau 1 ms" trong nhật ký vẫn chịu lỗi vòng quan sát của S1, không dùng làm bằng chứng).
- **Chưa có:** (a) lời người test có nghe tiếng 440 Hz hay không, sạch hay rè (chờ báo); (b) 24-bit và tần số cao; (c) chạy lâu, rút/cắm khi đang phát, kill app (S3); (d) hành vi khi máy bận (underrun); (e) bit-perfect đo được (không đo được bằng app).

### 8.5 Kết quả S2 về nghe được hay không, và S2b (bản `v3.9.0-s2b`) [ĐO]
- Người test báo **không có tiếng** ở S2 (-40 dBFS) và ở S2b (-30 dBFS). Sau S2, phát nhạc bình thường qua đường Android vẫn có tiếng, không cần cắm lại DAC.
- S2b đọc thêm trước khi phát: Feature Unit 2 (nguồn terminal 1, đường phát) **MUTE = 0** (không tắt tiếng); Clock 9 **CLOCK_VALID = 1**, cả trước và sau khi đặt 44100 Hz. Vậy hai giả thuyết "DAC đang mute" và "clock chưa hợp lệ" **bị loại** cho lần chạy này.
- Tầng USB vẫn sạch: 613 URB, 24520 gói, 0 lỗi, thời gian thực lệch 1 ms.
- Còn lại (chưa kiểm chứng): mức -30 dBFS quá nhỏ với tai nghe/loa đang dùng; DAC cần thao tác khác ngoài claim + alt 1 + clock (ví dụ mixer/selector, hoặc thứ driver kernel của Android làm khi mở stream); alt 1 không đúng số kênh/định dạng giả định; hoặc không nghe được vì thiết bị nghe. Chưa biết người test nối gì vào DAC.
- Hệ quả: **chưa chứng minh được đường isochronous trực tiếp cho ra âm thanh**. Không chuyển sang S3 hay 24-bit khi chưa có tiếng.

### 8.6 Kết quả S2c (bản `v3.9.0-s2c`, mức -20 dBFS, hai lần chạy, một máy Android 12 + CX31993) [ĐO + người nghe]
- **Có tiếng.** Người test báo: đầu tiên có tiếng tách rất nhỏ, sau đó là tiếng 440 Hz kéo dài, **sạch, trong**. Phát nhạc thường ngay sau đó có tiếng **ngay lập tức**, không trễ dù nửa giây (khác nhận xét "1,5 giây" sau S1).
- Hai lần chạy cho nhật ký giống nhau: MUTE=0, CLOCK_VALID=1, SET_CUR 44100 đọc lại đúng, 613 URB, 24520 gói, 0 lỗi, lệch thời gian 1 ms, trả clock về 48000.
- Kết luận: các lần S2/S2b im lặng là do **mức quá nhỏ** (-40/-30 dBFS) với thiết bị nghe đang dùng, không phải do mute hay clock. Đường isochronous trực tiếp qua usbfs (claim + alt 1 + đặt clock + gói đúng nhịp) **cho ra âm thanh thật** trên cấu hình này. Đây là bằng chứng đầu tiên cho câu hỏi "mở và truyền tới DAC thật được không".
- Quan sát nhỏ: Clock 10 (thu) đọc 48000 ở S2c, trước đó 96000; chưa rõ nguyên nhân (có thể do trạng thái DAC khác nhau), không ảnh hưởng đường phát.
- Tiếng tách đầu: chưa rõ nguồn (có thể do DAC khi đổi alt/clock, dù tín hiệu của app có fade-in 0,2 s). Cần xét trước khi dùng thật.
- **Vẫn chưa có:** 24-bit và tần số cao (96/192/384 kHz), chạy lâu, rút/cắm khi đang phát, kill app (S3), underrun khi máy bận, bit-perfect đo được, thiết bị/ROM khác. Mỗi bước cần duyệt riêng.

### 8.7 Kết quả S3/S3b (bản `v3.9.0-s3`, `v3.9.0-s3b`; chuỗi bíp 0,3 s mỗi 3 s, -20 dBFS, tối đa 300 s; một máy Android 12 + CX31993) [ĐO + người nghe]
- **A, chạy đủ 5 phút:** 300,09 s, 60013 URB, 2.400.520 gói, **0 lỗi URB, 0 lỗi gói**, lệch thời lượng 25 ms, tiến độ đều 2000 URB mỗi 10 s, clock trả về đúng, Android còn thấy thiết bị (id đầu ra không đổi). Người nghe: **bíp trong**. Đã lặp lại nhiều lần với kết quả tương tự.
- **B, rút cáp lúc đang phát (~41 s):** SUBMITURB `errno=19`, 16 URB lỗi `-108`, 606 gói lỗi `-18`; vòng phát **dừng sớm có kiểm soát, app không crash**; các bước dọn dẹp thất bại như dự đoán (thiết bị đã mất); Android báo RÚT rồi THÊM khi cắm lại (id đầu ra đổi). Người nghe: phát nhạc thường sau đó **có tiếng**.
- **C, kill app lúc đang phát (~10 s) [GIỚI HẠN ĐÃ THẤY]:** log dừng đột ngột, không có bước dọn dẹp (không trả clock, không về alt 0, không nhả interface). Người nghe: sau khi mở lại app, phát nhạc thường thì **trạng thái vẫn "play" nhưng KHÔNG có tiếng**. Chưa biết rút/cắm lại DAC có cứu được không (chưa báo). Nguyên nhân chưa xác định: [SUY LUẬN] DAC bị bỏ ở alt 1 + clock 44100 Hz, hoặc driver kernel chưa gắn lại đúng; chưa có đo để phân biệt.
- Hệ quả: nếu dùng exclusive thật thì phải xử lý khôi phục sau khi tiến trình bị kill (ví dụ bước phục hồi khi mở lại app). Đây là **điều kiện chặn** trước khi nghĩ tới đưa vào sản phẩm.
- Phát hiện về công cụ thử: lần "không có log" ban đầu có khả năng do lần bấm đầu chỉ mở hộp thoại cấp quyền USB (quyền mất mỗi lần cắm lại; lịch sử bấm của s3b cho thấy mẫu này) [SUY LUẬN, phù hợp dữ liệu].
- Quan sát: sau khi cắm lại DAC, clock 9 mặc định đọc 384000 Hz (trước đó 48000) [ĐO].
- **Chưa có:** 24-bit/tần số cao, underrun khi máy bận, phục hồi sau kill, máy/ROM/DAC khác, bit-perfect. Mỗi bước cần duyệt riêng.

### 8.8 Kết quả S3c: phục hồi DAC sau khi app bị kill (bản `v3.9.0-s3c`, một lần chạy, một máy Android 12 + CX31993) [ĐO + người nghe]
- Kill app lúc S3 đang phát (~50 s, 0 lỗi trước đó): mở lại app, phát nhạc thường → **không có tiếng** (lặp lại kết quả lần C của S3).
- Nút phục hồi (claim 0/1, GET_INTERFACE, về alt 0, đặt clock 48000 nếu khác, nhả) đọc được trạng thái DAC **trước khi sửa**: `GET_INTERFACE(1)=0` (kernel đã đưa về alt 0 khi tiến trình chết), MUTE=0, CLOCK_VALID=1, nhưng **clock vẫn bị bỏ ở 44100 Hz** (bình thường 48000). Sau khi đặt lại 48000 và nhả: phát nhạc thường **có tiếng**. Id đầu ra USB của Android không đổi suốt quá trình.
- Kết luận có giới hạn: [SUY LUẬN, phù hợp dữ liệu] nguyên nhân gần nhất của việc câm là clock bị bỏ ở giá trị app đặt (Android/driver không đặt lại clock khi bắt đầu phát). Chưa tách riêng được tác dụng của "đặt clock" so với "chu trình claim/nhả"; phải claim mới đọc/ghi được clock nên khó tách bằng cách khác.
- Hệ quả thiết kế nếu làm backend exclusive thật: (1) **bắt buộc có bước phục hồi** (cờ "đang chạy dở" + khôi phục clock khi mở lại app; có thể thêm nút/tự động); (2) tránh đổi clock khi không cần; (3) khi thoát bình thường/rút cáp đã dọn được, nhưng kill/crash/hết pin thì không, nên (1) là điều kiện chặn; (4) người dùng cần cách tự cứu rõ ràng (nút phục hồi, hoặc rút/cắm DAC — chưa đo rút/cắm có cứu được không).
- **Chưa có:** đo rút/cắm DAC sau kill; 24-bit/tần số cao; underrun khi máy bận; máy/ROM/DAC khác; bit-perfect. Mỗi bước cần duyệt riêng.

### 8.9 Kết quả S4 (bản `v3.9.0-s4`/`v3.9.0-s4b`; 24-bit/96 kHz, 60 s, -20 dBFS; một máy Android 12 + CX31993) [ĐO + người nghe]

- **Chạy:** bốn lần 60 s liên tiếp (bao gồm một lượt "máy bận: mở app nặng", theo lời người test). Log không ghi trạng thái màn hình, nên kịch bản tắt màn hình **chưa được log chứng minh**. Ngoài ra có bốn lần bấm khi chưa cắm DAC (bị từ chối, đúng thiết kế).
- **Tầng USB [ĐO], cả bốn lần giống nhau:** alt 2 (24-bit, maxPacket 288) nhận; clock 9 đặt 96000 Hz đọc lại đúng 96000; URB 12013, lỗi URB 0, gói 480520, lỗi gói 0, byte thực tế = byte yêu cầu (34 597 440), thời lượng lệch 5-6 ms trên 60 s.
- **Độ trễ [ĐO]:** khoảng cách lớn nhất giữa hai lần thu URB 8,2 / 8,4 / 11,2 / 10,9 ms (bình thường ~5 ms, đệm 80 ms); số lần >20 ms = 0; số URB còn treo thấp nhất 15/16 (không lần nào gần underrun). Lần nặng nhất là 11,2 ms.
- **Nghe [người test]:** mọi tiếng bíp đầy đủ, rõ, trong, không rè.
- **Rút/cắm sau kill:** kill app khi đang chạy, chỉ rút/cắm DAC, không bấm PHỤC HỒI, rồi phát nhạc thường -> **không có tiếng**. Cắm lại **không** thay thế bước PHỤC HỒI DAC (khớp 8.8). Log của lần kill không nằm trong bốn file đã nhận.
- **Quan sát phụ [ĐO]:** sau khi DAC cắm lại, clock 9 đọc 384000 Hz (sau lần chạy đầu: 48000). Đây là giá trị mặc định sau cắm lại, không phải do app.
- **Giới hạn:** chỉ một máy, một DAC, 60 s, chỉ âm thử (chưa phải nhạc), chưa đo bit-perfect ở đầu ra DAC; wakelock và ưu tiên luồng đều bật nên chưa biết thiếu chúng có underrun không; tải "app nặng" chưa được định lượng; chưa thử 192/384 kHz.
- **Kết luận S4:** ở điều kiện trên, đường usbfs 24-bit/96 kHz ổn định và nghe sạch; rủi ro underrun khi máy bận **chưa thấy**. Điều kiện chặn còn lại: khôi phục sau kill, chính sách âm lượng, quyền USB mất khi cắm lại, đo bit-perfect.

## 9. Điều cần bạn quyết định
1. Duyệt báo cáo này (đóng Giai đoạn 1 về mặt tài liệu)?
2. S0.5 đã chạy xong: kết quả -1 (8.1). Có duyệt chuyển sang S1 không?
3. S1 chỉ làm khi bạn đồng ý riêng, vì có thể làm tạm mất đầu ra USB của máy tester.
4. Quyết định sản phẩm về âm lượng khi exclusive (5.6) có thể để sau, nhưng phải chốt trước Giai đoạn 2.

## 10. Chốt Giai đoạn 1 (2026-12-15)
**Phạm vi đã chứng minh (một điện thoại Android 12 + một DAC CX31993, số lần chạy nhỏ) [ĐO + người nghe]:**
| Hạng mục | Kết quả |
|---|---|
| Claim interface 0/1 bằng `force=true`, chọn alt, nhả | Được (force=false thất bại) — 8.2 |
| Đọc/đặt clock phát (44100), trả lại | Được; đọc clock cần claim interface 0 — 8.1, 8.6 |
| Gửi isochronous qua usbfs thuần (không libusb), 16-bit/44,1 kHz, 5 phút | 0 lỗi, lệch thời lượng 25 ms; **nghe được, tiếng trong** (mức -20 dBFS) — 8.6, 8.7 |
| Âm im lặng ở -40/-30 dBFS | Do mức quá nhỏ, không phải mute/clock — 8.5, 8.6 |
| Rút cáp khi đang phát | Dừng sớm có kiểm soát, không crash, nhạc thường sau đó có tiếng — 8.7 |
| Nhạc thường sau khi nhả bình thường | Có tiếng ngay — 8.6 |
| Kill app khi đang phát | **DAC bị bỏ ở clock cũ → nhạc thường câm**; nút phục hồi (đặt lại clock, claim/nhả) cứu được — 8.8 |

**Điều kiện chặn trước khi nghĩ tới Giai đoạn 2 (nếu được duyệt):**
1. Cơ chế phục hồi sau kill/crash (cờ "chạy dở" + khôi phục clock khi mở lại app, cách tự cứu cho người dùng). Chưa đo rút/cắm có cứu được không.
2. Quyết định sản phẩm về âm lượng khi exclusive: hệ thống KHÔNG điều khiển được âm lượng đường này, DAC không có volume phần cứng (mục 5.6).
3. Chứng minh 24-bit và tần số cao (96/192/384 kHz), underrun khi máy bận/màn hình tắt, tiếng tách đầu (8.6), máy/ROM/DAC khác. Chưa làm.
4. Không có bit-perfect đo được ở đầu ra DAC (chưa có phép đo); không tuyên bố Hardware Verified.

**Chưa làm và chưa được duyệt:** mọi thay đổi lõi âm thanh, tích hợp backend vào PlaybackService, Stable, merge `main`, đổi versionCode nguồn, hồi quy UPnP/Cast/EQ/Android TV.

**Quyết định cần bạn (Giai đoạn 2):** (a) dừng ở đây và giữ AudioTrack; (b) duyệt thêm spike S4 (24-bit/96 kHz + underrun khi máy bận + đo rút/cắm sau kill) trước khi quyết định có làm backend; (c) duyệt thiết kế Giai đoạn 2 ngay với các điều kiện chặn ở trên. Khuyến nghị: (b).
