# CHANGELOG

Mỗi mục: phiên bản mới nằm dưới phiên bản cũ. Tất cả bản dưới đây CHƯA được biên dịch hay chạy trên thiết bị bởi người soạn (môi trường không có Android SDK); chỉ phần logic thuần Java có test chạy thật (xem TEST_REPORT.md).

## 2.9.0 — Thư viện nhạc (cải tiến của 2.8.0)
Quét tăng dần theo kích thước/ngày sửa, giữ bản ghi khi ổ vắng, cache ghi an toàn, thẻ mở rộng, relink Yêu thích/Gần đây khi file đổi chỗ. Chi tiết trong README.md.

## 2.9.1 — Chọn ảnh bìa bằng AI (có xác nhận)
Deezer / MusicBrainz+Cover Art Archive / iTunes → đo cục bộ → AI chọn → người dùng xem trước và đồng ý mới lưu (chỉ trong app).

## 2.9.2
Sửa nhạc tự phát ra loa UPnP khi bật lại Mibox: loa báo STOPPED giữa bài không còn bị hiểu là "hết bài".

## 2.9.3 — Củng cố phát nhạc
Ghim bài đang nghe lên đầu thứ tự xáo trộn; thử lại lỗi AudioTrack/mất nguồn; lỗi preload không tự phát; EQ tự giảm độ lợi tránh cắt đỉnh; chẩn đoán chuyển bài.

## 2.9.4 — Audio Core Correction & Bit-perfect
### Đầu ra âm thanh (AudioSettings.kt, OutputPage.kt)
- Bỏ `distinctBy { type }`: nhiều USB DAC / HDMI / Bluetooth cùng loại hiển thị riêng, chọn đúng thiết bị.
- Khoá thiết bị `loại|địa chỉ|tên` (không dùng `AudioDeviceInfo.id` — đổi sau mỗi lần cắm; không chỉ dựa vào `TYPE_*`). Khớp lại khi cắm lại với địa chỉ mới nếu chỉ có một thiết bị cùng loại và tên. Cấu hình cũ (chỉ lưu loại) tự đọc được.
- Thiết bị đã chọn bị rút → tự về mặc định hệ thống, hiện trong danh sách là "chưa kết nối" và tự chuyển lại khi cắm. Danh sách trang Đầu ra tự cập nhật bằng `AudioDeviceCallback` (callback của Playback vẫn giữ nguyên).
- Giới hạn tốc độ DSD→PCM lưu theo khoá thiết bị.
### Hi-res
Mô tả đúng: PCM 16-bit = chế độ tương thích; PCM float 32-bit = yêu cầu ExoPlayer dùng đầu ra float; không bảo đảm độ sâu bit vật lý tại DAC.
### Chẩn đoán chuyển bài (Playback.kt)
Phân biệt chuyển tự động / định dạng PCM đổi / `configure()` của bộ xuất âm thanh. Không còn khẳng định "gapless/liền mạch": chỉ ghi "không phát hiện thay đổi định dạng đầu ra", kèm "chưa đo được khoảng lặng thực tế". UPnP: bài nạp sẵn (SetNextAVTransportURI) được cập nhật khi đổi Trộn/Lặp/thêm bài. Cast không nạp sẵn (mỗi bài LOAD riêng).
### DSP/EQ (Dsp.kt + DspMath.java)
Toán DSP tách ra DspMath.java (dùng chung với test). Headroom tự động có dư 0,3 dB, chỉ áp dụng khi EQ/preamp thực sự nâng; EQ phẳng/tắt vẫn chép nguyên byte. Xoá trạng thái lọc khi vào lại EQ sau đoạn phẳng.
### Playback.kt
Logic quyết định lỗi/xáo trộn tách ra PlayLogic.java (có test). Phát hiện và sửa: trộn khi bật xáo trộn; thêm bài (AI DJ) không còn chèn ngẫu nhiên trước bài đang nghe; Phát/Tạm dừng khi đang chờ tự phục hồi = huỷ phục hồi; quay về TV không tự phát nếu đang tạm dừng trên loa ngoài; `loadRemote` không còn lỗi khi chỉ số ngoài phạm vi.
### Bit-perfect (BitPerfect.java, BitPerfectProbe.kt, BitPerfectUi.kt, Signal.kt)
Bốn trạng thái VERIFIED / NOT VERIFIED / NOT BIT-PERFECT / UNKNOWN; tám trường thông tin độc lập; bấm ⓘ ở trạng thái để xem giải thích. Chi tiết BITPERFECT.md. Không còn nhãn "BIT-PERFECT" thiếu căn cứ.
### Test
`./run_core_tests.sh` (JDK) và JUnit (`app/src/test`). Thêm `testImplementation junit`.

## 2.9.5 — Final Bit-perfect Accuracy Fix, Device Registry, Rollback (versionCode 98)
### File thay đổi / mới
- Mới: `DeviceRegistry.java`, `Versions.java` (thuần Java, có test); `DeviceProfiles.kt`, `DeviceRegistryUi.kt`; test `DeviceRegistryTests.java`, `VersionTests.java`.
- Sửa: `BitPerfect.java` (viết lại), `BitPerfectProbe.kt`, `BitPerfectUi.kt`, `Signal.kt`, `Updater.kt` (rollback; `isNewer` dùng `Versions`), `MainActivity.kt` (khởi tạo DeviceProfiles, gọi `check` ở AudioDeviceCallback hiện có, 2 hộp thoại mới), `OutputPage.kt` (một lời gọi `check` sau khi đổi đầu ra), `BitPerfectTests.java`, `AudioCoreTests.java`, `run_core_tests.sh`, `app/build.gradle.kts` (98 / 2.9.5), tài liệu.
- Không sửa: `Playback.kt`, Audio Engine, decoder, DSP/EQ, USB/NAS, UPnP, Cast.
### Bit-perfect
- Khả năng thiết bị (AudioDeviceInfo) và tần số mixer chỉ là gợi ý; NOT BIT-PERFECT chỉ với bằng chứng (DSP, app hạ 16-bit, DSD→PCM, codec BT lossy đã biết, `rateEvidence`). Resampling YES chỉ với bằng chứng; NO chỉ với pathProof; còn lại Unknown.
- Active output: `getAudioDevicesForAttributes` (API 33+) + `BitPerfect.activeIndex`; ngược lại "System Default – Route Unknown". Thiết bị người dùng chọn tách riêng. Route `OPTICAL` đổi thành `SPDIF` (Android không phân biệt quang/đồng trục).
- PCM: encoding lấy từ `Playback.sinkFmt.encoding` (16/24/32/Float); bỏ suy luận Float từ `AudioSettings.hires`; thêm "Android Active Output Format = không xác định", "DAC/Receiver Accepted Format = không có bằng chứng".
- VERIFIED có hai mức: CONFIGURATION (đủ điều kiện cấu hình, kèm hồ sơ danh mục đã xác nhận, đúng thiết bị đang định tuyến) và END-TO-END (chưa có phương pháp).
### Device Registry
Danh mục tích hợp (FiiO K9 Pro ESS: USB / S/PDIF / Bluetooth), hồ sơ người dùng lưu cục bộ, hộp thoại xác nhận, màn quản lý. Chi tiết: BITPERFECT.md.
### Rollback
Danh sách bản cũ từ GitHub Releases → tải (kiểm kích thước + đúng package) → lưu Download/GRAPE2Play → hướng dẫn gỡ + cài. Android từ chối cài đè bản thấp hơn nên không thể rollback "tại chỗ"; gỡ app xóa dữ liệu app.

## 2.9.6 — Tích hợp GRAPE2Launcher (versionCode 99)
MediaSession (metadata + ảnh bìa + trạng thái + hàng đợi + actions), thông báo kiểu media, `LibraryProvider` (`content://com.grape.play.library/albums`), extra `grape_open=library`. Playback.kt không đổi. Chi tiết và giả định: LAUNCHER_INTEGRATION.md.

## 2.9.7 — Sửa lỗi biên dịch (versionCode 100)
`BitPerfectUi.kt` import nhầm `androidx.media3.common.C` che object màu `C` của app (lỗi "Unresolved reference: Panel/Line/Muted/Gold/Text" ở lần build thật đầu tiên). Đã bỏ import. Các lỗi biên dịch khác (nếu còn) chưa biết: cần log đầy đủ.

## 2.9.8 — Sửa lỗi biên dịch (versionCode 101)
`MediaSessionBridge.kt`: `MediaSession` của framework không có `setActiveQueueItemId` (chỉ có ở MediaSessionCompat) → chuyển sang `PlaybackState.Builder.setActiveQueueItemId`.

## 2.9.9 — Bit-perfect Verified Devices (versionCode 102)
- **Danh mục thiết bị công khai trong app** ("Bit-perfect Verified Devices"; mở từ trang Đầu ra hoặc hộp thoại Bit-perfect): 35 thiết bị / 80 cấu hình kết nối, dữ liệu offline `assets/device_catalog.tsv`. Tìm kiếm + lọc (loại, kết nối, PCM, DSD, mức, trạng thái), màn chi tiết, bằng chứng + URL + ngày xem xét.
- **Mỗi cấu hình theo từng kết nối** (UPnP / USB / HDMI / S/PDIF…) có mức xác minh 1–4 và trạng thái riêng; `DeviceCatalog.validate` hạ mọi tuyên bố vượt bằng chứng. Hiện KHÔNG có cấu hình nào ở mức 3–4 (chưa có phép đo).
- **Nhận diện tự động** theo VID:PID → hãng + model → bí danh (chỉ là bằng chứng phụ, luôn xin xác nhận); WXC-50 ≠ WXC-500; trùng điểm → mơ hồ. Renderer UPnP nay lưu manufacturer/modelName/modelDescription từ device description.
- **Thiết bị âm thanh của tôi**: đầu ra đang dùng, thiết bị UPnP đã thấy, hồ sơ cục bộ (xác nhận/sửa danh tính/xoá), trạng thái Bit-perfect của phiên phát hiện tại — tách khỏi danh mục toàn cục. Hồ sơ lưu thêm `catalogId`, `udn` (tương thích ngược với hồ sơ cũ).
- Ba thiết bị bắt buộc: Yamaha WXC-50 (DSD có trong tài liệu nhưng KHÔNG coi là Native qua UPnP), JBL L75ms (Native DSD qua mconnect = bằng chứng do người dùng cung cấp, mức 2), WiiM Ultra (DSD qua DLNA → PCM, không Native).
- **Bỏ** dòng dedication cá nhân ở màn Về ứng dụng.
- **Bỏ** "Quay về phiên bản trước" (Android không cho cài đè bản thấp hơn): xoá `Updater.loadOlder/downloadOlder/uninstallSelf`, `RollbackDialog`, `Versions.olderThan` và test tương ứng.
- Không đổi: Playback.kt, Audio Engine, PCM/DSD/DoP, DSP/EQ, USB/NAS, UPnP phát nhạc, Cast, TV, điều khiển từ xa. Quy tắc `BitPerfect.evaluate` và `DeviceRegistry.builtin()` giữ nguyên.
- Hoàn thiện (audit): schema catalog được kiểm tra (schema lạ/thiếu tiêu đề → danh mục rỗng, app vẫn chạy); khớp hãng cần ≥3 ký tự; thông báo "danh mục chưa đầy đủ / vắng mặt ≠ không hỗ trợ" trên mọi màn catalog và hộp thoại Bit-perfect; nhãn mức 2 ghi rõ "chưa phải bit-perfect"; sửa lỗi biên dịch có sẵn của `AudioCoreTests` với `android.jar`.
- Build debug thật + unit test Gradle đạt; lint có 149 lỗi đã tồn tại từ trước (ngoài phạm vi); release APK ký chưa tạo; chưa chạy trên thiết bị (xem TEST_REPORT.md).

## Sau 2.9.9 — đổi tên repository
Repo GitHub đổi từ `PhungP/grape2play` thành `PhungP/GRAPE2Play`. Cập nhật `Updater.REPO`, liên kết GitHub ở màn Về ứng dụng, Referer của OpenRouter và README. Bản 2.9.9 đã phát hành vẫn dùng tên cũ; GitHub tự chuyển hướng liên kết/API cũ nên cập nhật OTA vẫn hoạt động (không được tạo lại repo mới tên `grape2play`, vì sẽ làm hỏng chuyển hướng). Các thay đổi này nằm trong bản kế tiếp.

## 3.0.0 — Nguồn xác minh, Verify Playback Capability, sửa cuộn, mở rộng danh mục (versionCode 103)
- **Về ứng dụng:** bỏ câu chuyện cá nhân/đùa cợt (hoàn cảnh tài chính, TV cũ…) khỏi mọi chuỗi (UI, bản dịch, README); thay bằng giới thiệu trung lập về phát nhạc, xử lý âm thanh, quản lý đầu ra và xác minh Bit-perfect.
- **Danh mục:** 91 thiết bị / 197 cấu hình (27 hãng; trước đó 35/80). JBL L75ms: đọc được quick-specs PDF chính thức → thêm cấu hình Cast, ghi rõ tài liệu không nhắc UPnP/DSD.
- **Ba nguồn xác minh** (Manufacturer / User / Community Verified) tách khỏi **Technical Confidence** (Confirmed / Supported / Inconclusive / Unverified); ba huy hiệu cùng kích thước, thứ tự cố định, hiển thị đủ nhiều nguồn trên mỗi cấu hình. `DeviceVerification.java` + dòng `E` trong tệp danh mục (cấu hình cũ tự suy bằng chứng khi nạp, tương thích ngược).
- **Verify Playback Capability** (Thiết bị của tôi): người dùng ghi nhận kết quả thử theo định dạng, điều kiện, phương pháp, firmware, phần mềm, ghi chú, thời gian → User Verified lưu cục bộ (dòng `V`, tương thích ngược). Tách khỏi Confirm Device Identity. Hồ sơ có thêm `firmware`.
- **Community Verified:** bộ gộp báo cáo (độc lập, trùng lặp, mâu thuẫn, ngưỡng); `assets/community_reports.tsv` hiện rỗng.
- **Hộp thoại Bit-perfect:** thêm mục "Xác minh cho tổ hợp này" (không đổi kết luận `evaluate`).
- **Sửa lỗi cuộn** các hộp thoại Danh mục/Chi tiết/Thiết bị của tôi/Quản lý hồ sơ: trên TV/D-pad, tiêu điểm ban đầu rơi vào nút cuối nội dung và văn bản phía trên không nhận tiêu điểm nên không cuộn lên được → phím ▲/▼ cuộn khi không còn phần tử tiêu điểm kế tiếp, khung giới hạn 92% màn hình, nút đầu trang nhận tiêu điểm đầu tiên; mở/đóng chi tiết không còn xoá tìm kiếm/bộ lọc.
- **Matcher UPnP:** nhận tên hãng mẹ (Harman→JBL, D&M/Sound United→Denon/Marantz, Panasonic→Technics) và bỏ tiền tố hãng khỏi tên model — phát hiện nhờ JBL L75ms thật trên LAN khai "Harman Luxury Audio" / "JBL L75ms" nhưng không khớp ở bản nháp; nay khớp chắc chắn.
- Không đổi: Playback.kt, Audio Engine, PCM/DSD/DoP, DSP/EQ, UPnP phát nhạc, Cast, BitPerfect.evaluate, applicationId, ký, cơ chế cập nhật.

## 3.0.1 — sửa tiêu điểm D-pad và dò loa UPnP (versionCode 104)
- **Tiêu điểm D-pad (TV):** mở "Bit-perfect Verified Devices"/"Thiết bị âm thanh của tôi"/Chi tiết/Verify làm con trỏ nhảy ra menu khác của app vì hộp thoại yêu cầu tiêu điểm trước khi cửa sổ dựng xong (tiêu điểm còn ở trang bên dưới). Nay chờ 150 ms như các hộp thoại khác của app.
- **Dò loa UPnP:** lưu URL device description của loa đã thấy; khi loa không trả lời SSDP lần quét này (loa chờ, UDP rơi gói, cổng UPnP đổi) app tải lại description theo URL, rồi thử cổng cũ, rồi SSDP unicast tới đúng IP; `describe` thử lại một lần. Trước đây chỉ thử cổng đã lưu (có thể đã đổi) nên loa có Cast + UPnP đôi khi chỉ hiện Cast. Chưa thử trên TV thật; nguyên nhân phía loa/mạng chưa loại trừ được.

## 3.0.2 — sửa con trỏ D-pad, dò JBL UPnP, User Verified cho Cast/UPnP, chữ "chạy ngầm" (versionCode 105)
- **Con trỏ D-pad nhảy sang menu khác (nguyên nhân gốc):** `Frame` đọc `LocalFocusManager` BÊN NGOÀI nội dung `Dialog` nên là FocusManager của cửa sổ chính; phím ▲/▼ trong danh mục/"Thiết bị của tôi" di chuyển tiêu điểm của trang bên dưới. Nay đọc bên trong Dialog (bản 3.0.1 chỉ thêm độ trễ 150 ms — không phải nguyên nhân).
- **Không thấy JBL L75ms UPnP (đã đo thật):** loa KHÔNG trả lời bất kỳ biến thể M-SEARCH multicast nào (thử 10 biến thể từ máy trong cùng mạng) nhưng trả lời ngay khi gửi unicast thẳng tới IP; cổng UPnP của loa là cổng ngẫu nhiên (34605 lúc đo) nên đổi sau mỗi lần khởi động. App nay quét unicast toàn dải mạng con (/24) của từng card mạng song song với multicast, ngoài cơ chế nhớ URL mô tả từ 3.0.1.
- **Cast hiển thị NOT VERIFIED:** app không quan sát được bên trong thiết bị Cast/UPnP nên mặc định NOT VERIFIED là đúng. Nay bạn có thể xác nhận danh tính thiết bị Cast ("Thiết bị âm thanh của tôi" liệt kê cả thiết bị Google Cast và thiết bị đang phát) rồi "Verify Playback Capability"; nếu kết quả bạn ghi nhận là "dữ liệu không đổi" với phương pháp ít nhất là báo hiệu trên thiết bị, đủ điều kiện, và áp dụng CHÍNH XÁC cho tổ hợp đang phát (thiết bị, kết nối, định dạng, tần số/bit) thì trạng thái là **VERIFIED – USER-VERIFIED CONFIGURATION** (`Input.userCfgVerified`, chỉ cho phiên tới thiết bị ngoài; không bao giờ lấn át bằng chứng dữ liệu bị đổi). Nghe bằng tai không đủ.
- **Chữ xanh "✓ Đang bật chạy ngầm" luôn sáng:** chữ lấy `keep || batt`; quyền miễn tối ưu pin (batt) là quyền hệ thống nên vẫn bật khi nút "Tắt". Nay chữ chỉ phản ánh nút Bật/Tắt; trạng thái pin hiển thị riêng ở dòng bên dưới.

## 3.0.3 — ô nhập mặc định đóng, cuộn hộp thoại trạng thái, chẩn đoán dò loa (versionCode 106)
- **Ô nhập mặc định ĐÓNG:** `DevField` nay là một dòng nhãn + giá trị nhận tiêu điểm như nút; bấm vào mới mở ô soạn thảo (và hiện bàn phím). Áp dụng cho ô tìm kiếm của danh mục, firmware/giao thức/phần mềm/ghi chú của Verify Playback Capability, ô tìm model; các form nhập liệu chủ đích (khai báo thiết bị, sửa thông tin khai báo) vẫn mở sẵn. Không còn bị kẹt con trỏ ở ô nhập khi không định gõ.
- **"Xem chi tiết trạng thái phát" không cuộn lên được:** hộp thoại Bit-perfect dùng cột cuộn riêng, tiêu điểm ban đầu ở nút CUỐI trang và phía trên không có phần tử nhận tiêu điểm. Nay dùng khung cuộn chung (▲ cuộn lên khi không còn gì phía trên), nút "← Đóng" ở đầu trang nhận tiêu điểm đầu tiên. Đã kiểm tra trên emulator: ▼ xuống cuối rồi ▲ về lại đầu, đọc được toàn bộ.
- **Dò loa JBL L75ms UPnP:** đo thật (24 lần multicast: 0 phản hồi; 8 lần unicast: 8 phản hồi) cho thấy loa chỉ trả lời gói gửi thẳng IP. Bản ≤2.9.8 tìm thấy nhờ "đã thấy Cast thì hỏi thẳng IP" (phụ thuộc phải thấy Cast mỗi lần). Từ 3.0.2 có quét unicast cả mạng con. 3.0.3: (1) bộ đọc mô tả thiết bị về lại y hệt ≤2.9.8, phần hãng/model đọc riêng bằng regex để một thẻ lạ không làm mất loa (2.9.9–3.0.2 đọc các thẻ này trong bộ đọc chính); (2) mọi lỗi dò loa được ghi vào Nhật ký (trước đây bị nuốt im lặng) và dòng "Chi tiết" dưới danh sách ở trang Đầu ra cho biết số phản hồi SSDP theo từng card mạng và từng cách quét. Nguyên nhân trên TV của bạn CHƯA được xác định — cần xem dòng "Chi tiết" hoặc Nhật ký sau khi quét.
- **"Manufacturer Verified" nhưng phát nhạc vẫn NOT VERIFIED (Cast/UPnP):** đúng thiết kế — nhãn nguồn Manufacturer chỉ là tài liệu của hãng nêu khả năng (Supported), không phải bằng chứng cho phiên phát. Nay giao diện nói rõ điều này ở "Thiết bị âm thanh của tôi" và ở hộp thoại Bit-perfect (kèm 2 bước ① Confirm Device Identity ② Verify Playback Capability), và form Verify tự điền sẵn định dạng bài đang phát (tần số/độ sâu bit/kiểu DSD) để xác minh khớp CHÍNH XÁC với phiên phát.

## 3.0.4 — sửa quét unicast quá chậm trên Mibox (nguyên nhân JBL UPnP không hiện) (versionCode 107)
- **Nguyên nhân (đọc từ nhật ký TV Mibox 4 / Android 12, 2026-11-27):** lượt quét unicast 3.0.2–3.0.3 gửi tuần tự ~760 gói; trên Mibox mỗi gói tới IP lạ phải chờ ARP (~12 ms) nên việc gửi mất ~9,4 giây (07:13:30 → 07:13:39), vượt cửa sổ nghe 4,5 giây ⇒ phản hồi của loa (kể cả JBL) nằm trong bộ đệm mà không ai đọc (chỉ 1 và 0 phản hồi ghi nhận, trong khi cùng kiểu quét từ máy Mac nhận loa 4/4 lần). Cũng từ nhật ký: ở lượt quét đó mDNS Cast không thấy JBL nên đường "Cast→hỏi thẳng IP" của ≤2.9.8 không có điểm tựa.
- **Sửa:** 8 luồng gửi song song (IP đã biết gửi trước, 3 vòng cách nhau 1,2 s, chỉ một loại ST) và luồng chính nghe liên tục 7 giây; ghi thời gian quét vào nhật ký.
- **Không "quên" thiết bị sau một lần quét hụt:** thiết bị đã thấy được giữ trong danh sách nhớ (không hiện) tối đa 8 lần quét liên tiếp không thấy và tự hồi sinh khi trả lời lại (trước đây danh sách nhớ bị ghi đè bằng kết quả mỗi lần quét nên JBL mất vĩnh viễn sau một lần hụt); kiểm tra cổng nới thời gian chờ 3 s và thử lại một lần (loa tiết kiệm điện Wi-Fi thức dậy chậm).

## 3.0.5 — xác minh nhanh ngay trong hộp thoại trạng thái + dò Cast bằng HTTP (versionCode 108)
- **Xác nhận trên TV (Mibox 4, nhật ký 08:07, app 3.0.4):** quét unicast nhận 9 phản hồi trong 7,2 s và **thấy "JBL L75ms" UPnP tại 192.168.1.41:34605**; người dùng xác nhận đã tìm thấy loa. Cùng lượt quét đó mDNS Cast chỉ thấy 2 thiết bị (không có JBL).
- **Thêm:** thiết bị đã thấy qua UPnP mà mDNS Cast không thấy được dò thẳng bằng API HTTP của Cast (cổng 8008, `/setup/eureka_info` — JBL trả về `name` và `ssdp_udn`). Chỉ kiểm bằng biên dịch và đo trên Mac; chưa thử trên TV.
- **Xác minh nhanh ngay tại hộp thoại trạng thái (bấm ⓘ khi đang phát):** mục "XÁC MINH NHANH THIẾT BỊ NÀY" ở đầu hộp thoại có nút **① Confirm Device Identity** (liên kết danh mục nếu khớp, vẫn xác nhận được thiết bị chưa có trong danh mục) và **② Verify Playback Capability** (mở form điền sẵn theo bài đang phát; chỉ mở sau ①, xác nhận danh tính không bao giờ tự động). Không còn phải đi tìm ở menu khác; đoạn hướng dẫn chỉ thẳng tới mục này. Trước đây hai nút chỉ có ở "Thiết bị âm thanh của tôi".

## 3.0.6 — hàng đợi/playlist, an toàn dữ liệu, FLAC CRC16, nhận diện nhạc AudD (versionCode 109)
- **Mới:** hàng đợi phát được lưu lại; quản lý hàng đợi/playlist, lịch sử đã phát, "Mới thêm", tab duyệt mới, tìm kiếm và sắp xếp tự nhiên; nhận diện nhạc môi trường AudD (khoá của người dùng, chỉ ghi âm khi bấm); launcher nhảy tới bài trong hàng đợi qua MediaSession.
- **An toàn dữ liệu:** yêu thích/playlist/nguồn/hồ sơ thiết bị/sửa tag ghi nguyên tử kèm bản dự phòng; quét thư viện không thu hẹp khi nguồn vắng, dừng được, luôn quét khi khởi động; mật khẩu NAS và khoá API mã hoá bằng Android Keystore (bản rõ chỉ xoá sau khi ghi và đọc lại đúng).
- **Âm thanh:** FLAC kiểm CRC-16 từng khung, khung hỏng thành im lặng cùng độ dài, tìm lại đồng bộ không bị mã giả đánh lừa, file cụt/hỏng được báo và không bao giờ là Bit-perfect; tự tạm dừng khi đầu ra đang chọn bị rút; nhãn DSD thống nhất. Không đổi đường xử lý âm thanh/DSP.
- **Sửa:** nhật ký chẩn đoán hệ thống không đăng ký được trên Android 14 (thiếu cờ receiver).
- **Giới hạn:** FLAC khối cố định có STREAMINFO min≠max mà mất khung thì không xác định được vị trí mẫu (báo hư hại, không đoán). Các hạng mục phần cứng chưa kiểm trên thiết bị thật (xem docs/REAL_DEVICE_TEST_PLAN.md). Không đổi applicationId/khoá ký.

## 3.0.7 — nhập khoá AudD bằng điện thoại trên TV, bỏ tự động tải ảnh bìa từ mạng (versionCode 110)
- **Nhập khoá AudD bằng điện thoại trên TV:** nút "📱 Nhập khoá bằng điện thoại" mở máy chủ tạm trong LAN (chỉ khi bấm), hiện mã QR để mở trang lấy khoá và mã QR để dán khoá từ điện thoại; khoá lưu mã hoá như khi gõ tay, máy chủ tạm tắt ngay khi nhận khoá. Kết nối TV↔điện thoại là HTTP nội bộ (giống ghép khoá AI).
- **Bỏ tự động tải ảnh bìa từ mạng** (Deezer/iTunes) và công tắc "Ảnh bìa trên mạng". Chỉ còn "Chọn ảnh bìa bằng AI" do người dùng bấm, có xem trước và xác nhận. Bộ nhớ đệm ảnh tải tự động cũ (`webcovers`) được dọn; ảnh người dùng đã xác nhận được giữ.
- Mới kiểm bằng biên dịch và test lõi (10275 đạt); chưa thử trên TV/điện thoại thật. Không đổi applicationId/khoá ký.

## 3.0.8 — Thư viện TV mới, trang Danh sách phát, thử micro điều khiển cho AudD (versionCode 111)
- **Thử nghiệm: dùng micro điều khiển TV cho AudD.** Trên TV, tính năng nhận diện luôn cho thử (TV thường không khai báo micro); app ưu tiên nguồn thu âm ngoài mà hệ thống cho thấy (Bluetooth/BLE, USB, có dây — micro điều khiển thường là Bluetooth/BLE), hiện danh sách nguồn thu âm TV báo và hướng dẫn giữ nút micro trên điều khiển trong lúc ghi. Không thu được tiếng thì báo rõ (kèm nguồn thu âm thấy) và không gửi gì tới AudD. **Chưa thử trên TV thật**: chưa biết micro điều khiển có đọc được từ app hay không (tuỳ từng TV/điều khiển). Không bao giờ chọn REMOTE_SUBMIX (tránh thu chính âm thanh đang phát). Test [UNIT] MI18–MI24 cho logic chọn nguồn.
- **Kết quả đọc thử trên TV Mibox 4 (Android 12, chỉ đọc qua adb — `dumpsys media.audio_policy`, `dumpsys bluetooth_manager`):** TV chỉ báo MỘT nguồn thu âm thật là "Built-In Mic" (địa chỉ `bottom`) cùng đường trộn hệ thống; điều khiển "Xiaomi RC" kết nối qua `input_btrcu` (Bluetooth HID) và **không** xuất hiện là nguồn thu âm Android, TV cũng không khai báo `FEATURE_MICROPHONE`. Kết luận: trên Mibox 4, micro điều khiển rất có thể **không dùng được** cho app bên thứ ba (chỉ dành cho trợ lý giọng nói hệ thống). Giao diện nay nói rõ điều này khi TV không báo micro ngoài. Micro điều khiển vẫn dùng được cho lệnh giọng nói AI trong app (SpeechRecognizer của hệ thống chỉ trả về chữ, không trả âm thanh thô). Chưa thử ghi thật.
- **Thư viện TV được sắp lại** (chưa thử trên TV thật): một hộp "Nguồn: … ▾" để tick một hoặc nhiều nguồn hiện trong thư viện (kèm đổi thứ tự và "Quét lại"; bỏ "+ Thêm nguồn" khỏi Thư viện); tab Album, Nghệ sĩ, Bài hát, Thư mục, Thể loại, Yêu thích, Lịch sử, Thói quen, Tìm; hàng nút Phát tất cả, Xáo trộn, ＋ Hàng đợi, ＋ Danh sách, Lưới/Danh sách; bỏ nút "Lên một cấp" trên TV (dùng nút Back của điều khiển). Trang mới **Danh sách phát** trong menu: tạo, mở, đổi tên, xoá và lọc theo thể loại, ca sĩ, DSD, Hi-res (test PF1–PF11). Điện thoại/máy tính bảng giữ nguyên.

## 3.0.9 — danh sách thông minh, sửa tạo playlist, chọn bài vào playlist, lưới thư mục (versionCode 112)
- **Danh sách thông minh** trong trang Danh sách phát (theo cách tổ chức của Kutit): Mới thêm (100 bài mới nhất theo ngày sửa file; nguồn từ xa không có ngày nên không xếp được), Nghe nhiều (100 bài), Chưa nghe bao giờ, Hi-res, DSD, Ngẫu nhiên (50 bài, có nút "Bốc lại"). Tính từ các nguồn đang hiện trong Thư viện; có Phát tất cả, Xáo trộn, ＋ Hàng đợi, ＋ Danh sách. Hi-res nay là từ 24-bit trở lên, trên 48 kHz hoặc DSD (như Kutit).
- **Sửa tạo playlist:** Enter/"Xong" trên bàn phím nay tạo playlist (trước đây chỉ có nút, nên gõ tên rồi bấm Xong thì không lưu); kiểm tên rỗng và tên trùng, có thông báo; tạo xong mở ngay playlist để thêm bài. Cũng áp dụng cho đổi tên và hộp "Thêm vào playlist".
- **Chọn bài bất kỳ trong thư viện** vào playlist có sẵn hoặc vừa tạo: nút "＋ Thêm bài từ thư viện" (tìm, tick nhiều bài, "Chọn hết kết quả").
- **Thư viện TV, Thư mục:** ở cấp gốc và trong thư mục đều có Phát tất cả, Xáo trộn, ＋ Hàng đợi, ＋ Danh sách, Lưới/Danh sách; kiểu Lưới nay hiện cả bài hát dạng ô có ảnh bìa (như thư mục). Màn chi tiết album/nghệ sĩ/thể loại dùng hàng nút chung, bỏ nút trùng.
- Test SL1–SL11 (danh sách thông minh, tên trùng); PF6 cập nhật. Mới xem trên giả lập; chưa thử trên TV thật.

## 3.1.0 — thư mục cho mọi nguồn, bỏ duyệt thiết bị và lọc playlist, hộp chọn bài không cắt kết quả, lượt nghe chính xác (versionCode 113)
- Thư viện: bỏ "Duyệt thiết bị" (duyệt trực tiếp DLNA) ở TV và điện thoại. Tab Thư mục dùng cho mọi nguồn; nút Lưới/Danh sách có hiệu lực ở mọi nơi (kể cả điện thoại); nguồn từ xa chưa quét được báo rõ.
- Danh sách phát: bỏ hàng lọc Thể loại/Ca sĩ/DSD/Hi-res (giữ Smart list, đếm DSD/Hi-res trên từng playlist).
- Hộp "Thêm bài vào playlist": không cắt kết quả, "Chọn hết" = mọi bài khớp, giữ lựa chọn khi đổi từ khoá, tab "Đã chọn", xác nhận khi thêm nhiều.
- Lượt nghe chỉ tính khi đã phát ≥ 30 giây (hoặc nửa bài ngắn); không tính bấm Phát rồi bỏ hoặc phát lỗi.
- "Mới thêm": dùng ngày lần đầu thấy bài (cả nguồn từ xa), báo số bài chưa có ngày.
- Hi-res: một định nghĩa duy nhất cho cả trợ lý AI. Chi tiết: docs/AUDIT_3.0.9_LIBRARY_UX.md.
- Sửa tiêu điểm D-pad khi mở/đóng playlist, Smart list và hộp chọn bài; Nhân đôi / Xoá sạch bài trong playlist; Smart list hiện thẻ có số bài.
- Test PK/PC/AD/PO (hộp chọn, lượt nghe, ngày thêm, tên bản sao, quy mô 100/1.000/10.000 bài). Mới xem trên giả lập; chưa thử trên TV thật.

## 3.1.1 — bớt việc thừa ở Smart list/ngày thêm, gọn Thư mục, D-pad theo hàng, dịch English, bỏ Nhận diện nhạc (versionCode 114)
- Smart list: thẻ chỉ đếm (không sắp xếp), không tính lại theo bộ đếm 5 giây. FirstSeen: đường nhanh khi không có bài mới, ghi file nền và gộp lần ghi.
- Thư mục: bỏ dòng gợi ý vàng và đường dẫn dài. Thư viện TV: D-pad đi theo hàng Nguồn → Tab → hàng nút.
- English: dịch DS phát và các màn 3.0.8–3.1.0 (LangNew.kt). Bỏ Nhận diện nhạc (AudD).
- Test SL12; `passed=10308`. Chưa đo hiệu năng trên thiết bị thật; chưa thử trên TV thật.

## 3.1.2 — Thư mục DLNA/NAS tìm đúng cây thư mục (versionCode 115)
- Quét DLNA/NAS tìm cây thư mục ở cấp gốc và trong từng container gốc; bỏ qua kiểu xem Album/Artist/Genre; không còn tầng "Folders" thừa ở đầu cây. Test DV1–DV8. Chưa thử với máy chủ thật; cần quét lại nguồn.

## 3.1.3 — ẩn bài của ổ USB đã rút (versionCode 116)
- Bài trên ổ ngoài không còn mặt bị ẩn khỏi thư viện (vẫn giữ trong cache, cắm lại hiện lại); nghe sự kiện cắm/rút ổ khi app chạy. Chưa thử rút/cắm thật; chưa có test riêng.

## 3.1.4 — ảnh bìa nguồn + log chẩn đoán thư mục (versionCode 117)
- Ô nguồn: biểu tượng máy chủ (NAS/DLNA), logo Google Drive/OneDrive. Thêm log `W/Folder` và tự lùi cấp khi đường dẫn thư mục không khớp (chẩn đoán lỗi mở nguồn WiiM; chưa tìm ra nguyên nhân gốc). Chưa xem trên thiết bị thật.

## 3.1.5 — Client ID Google riêng cho Drive (versionCode 118)
- Mục "Nâng cao" khi đăng nhập Google Drive: dán Client ID/Secret riêng (secret mã hoá Keystore) để không phụ thuộc hạn mức 100 người của client chung; nguồn đã có vẫn dùng client cũ. Ghi rõ giới hạn Drive trong ghi chú. Chưa thử trên thiết bị thật.

## 3.1.6 — Drive chia sẻ, ô ổ lưu trữ, số đo quét (versionCode 119)
- Google Drive: "Được chia sẻ với tôi", "Ổ đĩa dùng chung", phân giải shortcut, chống vòng lặp/file trùng, phân loại lỗi 403/404, cache so size+mtime (`DriveWalker`, `DriveRules`).
- Ô ổ lưu trữ: biểu tượng TV/điện thoại/USB/thẻ nhớ/ổ ngoài + dung lượng; phân loại bằng StorageManager (`StorageVolumes`, `StorageRules`), không đoán khi không chắc.
- Quét: dòng `ScanMetrics` (B-0); không ghi lại cache khi không đổi; kiểm tra đuôi trước stat; đệm 64 KB cho header FLAC/DSD. Chưa đo lợi ích trên thiết bị thật.

## 3.1.7 — Đổi thư mục nguồn đám mây, OneDrive chia sẻ (versionCode 120)
- Nút "Đổi thư mục" cho nguồn Google Drive/OneDrive đã đăng nhập (không cần đăng nhập lại/xoá nguồn).
- OneDrive: "Được chia sẻ với tôi" (Graph `sharedWithMe`, mã mục `<driveId>|<itemId>`); tuỳ chọn xin quyền `Files.Read.All` lúc đăng nhập (mặc định tắt, nguồn cũ giữ quyền cũ — `MsScope`). Chưa thử với tài khoản thật.

## 3.1.8 — Quét tất cả mặc định, chọn nhiều thư mục đám mây (versionCode 121)
Google Drive/OneDrive: nút "Quét tất cả nhạc" (Drive/OneDrive của tôi + được chia sẻ + ổ dùng chung) và chọn nhiều thư mục gốc cho một nguồn.

## 3.1.9 — Sửa mất thư viện SMB, quét SMB đo được, menu AI minh bạch (versionCode 122)
SMB/WebDAV: điểm lưu khi quét, lỗi thư mục con không phá quét, nạp cache không cần quyền, trạng thái theo nguồn, tái dùng thẻ theo size/mtime, duyệt song song tuỳ chọn; menu AI theo lợi ích kèm dữ liệu gửi đi.

## 3.2.0 — Menu AI gọn khi đã có khoá (versionCode 123)
Đã có khoá: ẩn giới thiệu/chi phí/quyền riêng tư/mô tả; chưa có khoá: giữ đầy đủ. Không đổi logic AI.

## 3.2.1 — Đăng nhập đám mây trực tiếp trên điện thoại, chừa vùng thanh hệ thống, SMB đọc lại khi rớt (versionCode 124)
Google/OneDrive đăng nhập không cần QR trên điện thoại/tablet; inset hệ thống; SmbReader kết nối lại một lần khi lỗi.

## 3.2.2 — Sửa phát SMB lỗi "DiskShare has already been closed" (versionCode 125)
Bỏ timeout đọc socket 30 giây; reader chỉ bỏ kết nối hiện hành; quét thử thư mục gốc và dựng lại kết nối nếu chết.

## 3.3.0 — Ảnh bìa & lời bài hát ngoài AI, link Drive công khai (versionCode 126)
Ảnh bìa: tách khỏi AI, tìm Deezer/iTunes/MusicBrainz theo tên bài/nghệ sĩ/album/tên file (có dấu + không dấu), hiện nguồn + kích cỡ, lọc album chưa có bìa. Lời bài hát: tìm theo tiêu đề (LRCLIB), xem trước rồi xác nhận. Nguồn mới "Link Google Drive công khai".

## 3.3.1 — Giao diện English đầy đủ, QR nhập link Drive, thông tin & lời ở Đang phát, lưu kết quả tìm ảnh bìa (versionCode 127)
Dịch bổ sung giao diện/nhật ký/lỗi sang English (LangFix, LogLangMore); ghi chú phát hành song ngữ trong cửa sổ cập nhật. TV: QR để nhập link Drive công khai bằng điện thoại; cửa sổ lời bài hát rộng hai cột; nút "Thông tin & lời" (không AI) ở màn Đang phát. Ảnh bìa: lưu kết quả tìm (CoverCache), nhớ danh sách album thiếu bìa, mục "Đã tìm, chưa cập nhật", nút tìm trước hàng loạt. Không đổi audio engine.

## 3.3.2 — Sửa quét Google Drive bị kẹt khi HTTP 403
`HttpReader` ghi rõ lý do Google trả 403 (hạn mức tải, cấm tải, giới hạn tốc độ); vòng quét Drive có "cầu dao": ≥8 file liên tiếp không đọc được nội dung thì ngừng đọc thẻ nhạc, giữ danh sách tên và kết thúc lần quét. Không đổi UPnP/âm thanh. Chưa thử trên thiết bị thật.

## 3.4.0 — NAS qua FTP / FTPS (versionCode 129)
Nguồn mới "NAS · FTP / FTPS" (commons-net 3.11.1, Apache 2.0): kết nối, quét thư viện (MLSD, dự phòng LIST) và phát (REST để tua) qua `ftp://<id>/<đường dẫn>`. FTPS tường minh có kiểm chứng chứng chỉ, không tự hạ xuống FTP; FTPS chưa thử với máy chủ thật. Chưa thử trên NAS thật. Không đổi âm thanh/SMB/WebDAV.

## 3.4.1 — Sửa ảnh bìa bị dùng chung giữa các bài (versionCode 130)
Khoá cache ảnh riêng của file tách khỏi ảnh thư mục/album (`CoverResolver`, `CoverKeys`); `CoverImage` đổi khoá theo bài; thêm 11 test hồi quy. Chưa thử trên thiết bị thật.

<!-- Các mục 3.5.0 → 3.8.5 dưới đây rút gọn từ RELEASE_NOTES.md (phần tiếng Việt, giữ nguyên câu chữ), không thêm nội dung mới. -->

## 3.5.0
**Quét NAS qua FTP/FTPS nhanh hơn nhiều: chỉ liệt kê cây thư mục khi thêm nguồn, đọc thẻ nhạc khi bạn mở thư mục.** Cùng applicationId `com.grape.play` và cùng khoá ký với 3.4.1.
**Chưa được thử trên NAS thật (Synology…) hay thiết bị thật (TV/điện thoại); chỉ có unit test (máy chủ FTP giả), mô phỏng và biên dịch. FTPS chưa thử với bất kỳ máy chủ nào. Số đo tốc độ đều từ máy chủ giả, không phải NAS thật.**
Chi tiết: `RELEASE_NOTES.md`.

## 3.5.1
**FTP/FTPS: bỏ hẳn việc quét cả cây NAS. Thêm nguồn chỉ liệt kê thư mục gốc; mỗi thư mục chỉ được liệt kê và đọc thẻ nhạc khi bạn mở nó.** Cùng applicationId `com.grape.play` và cùng khoá ký với 3.5.0.
**Chưa được thử trên NAS thật (Synology…) hay thiết bị thật (TV/điện thoại); chỉ có unit test (máy chủ FTP giả), mô phỏng và biên dịch. FTPS chưa thử với bất kỳ máy chủ nào. Chưa có Compose UI test; cuộn/focus trên Android TV chưa kiểm.**
Chi tiết: `RELEASE_NOTES.md`.

## 3.5.2
**Bản bổ sung test và tài liệu cho FTP/FTPS; không đổi hành vi ứng dụng.** Cùng applicationId `com.grape.play` và cùng khoá ký với 3.5.1.
**Chưa được thử trên NAS thật (Synology…) hay thiết bị thật (TV/điện thoại); chỉ có unit test (máy chủ FTP giả, không có TLS), mô phỏng và biên dịch. FTPS chưa có test tự động.**
Chi tiết: `RELEASE_NOTES.md`.

## 3.5.3
**Sửa lỗi: nguồn FTP/FTPS vừa thêm hiện "Không tìm thấy nhạc" và không thấy thư mục con.** Cùng applicationId `com.grape.play` và cùng khoá ký với 3.5.2.
**Chưa được thử trên NAS thật sau bản sửa này; chỉ có unit test, mô phỏng và biên dịch. Không có test giao diện (Compose); cuộn/focus trên Android TV chưa kiểm.**
Chi tiết: `RELEASE_NOTES.md`.

## 3.5.4
**Google Drive/OneDrive nguồn lớn không còn quét hàng giờ; FTP mở thư mục lồng nhau không còn bị bỏ qua.** Cùng applicationId `com.grape.play` và cùng khoá ký với 3.5.3.
**Chưa được thử với Drive thật (30.000 bài) hay NAS/thiết bị thật sau bản sửa này; chỉ có unit test, mô phỏng và biên dịch. Phần đọc thẻ khi mở thư mục không có test tự động. Ngưỡng 2000 file là số chọn, chưa có số đo.**
Chi tiết: `RELEASE_NOTES.md`.

## 3.5.5
**Sửa thư mục FTP có dấu [ ] ( ) * ? trong tên (vd. "Album … [24bit-96kHz]") hiện trống dù có file.** Cùng applicationId `com.grape.play` và cùng khoá ký với 3.5.4.
**Chưa được thử trên NAS thật sau bản sửa này; chỉ có unit test với máy chủ FTP giả (mô phỏng kiểu glob) và biên dịch. Nguyên nhân là suy luận từ log, chưa xác nhận trên Synology.**
Chi tiết: `RELEASE_NOTES.md`.

## 3.6.0
**Bản Music Edition: tập trung nghe nhạc. Đã gỡ WebDAV, tìm lời bài hát qua mạng và trợ lý AI.** Cùng applicationId `com.grape.play` và cùng khoá ký với 3.5.5 — cài đè lên bản cũ, giữ thư viện, playlist, yêu thích.
**Chưa được kiểm chứng trên NAS, USB, Cast hay thiết bị thật sau thay đổi này; chỉ có unit test (test lõi 10414/0), build và một lần mở app trên emulator. Âm thanh, decoder, quét thư viện không bị sửa.**
Chi tiết: `RELEASE_NOTES.md`.

## 3.6.1
- **Ảnh bìa thư mục được chia sẻ:** lỗi tải ảnh tạm thời (mạng, 403, nguồn đang bận) không còn bị nhớ vĩnh viễn là "không có ảnh"; app nghỉ 20 giây rồi thử lại. Nếu Google chặn tải file vì vượt hạn mức thì vẫn chưa có ảnh cho tới khi hạn mức được mở (thường ~24 giờ).
**Chưa kiểm chứng trên thiết bị thật sau thay đổi này (chỉ có unit test và build). Nguyên nhân crash khi mở nhạc từ mục "Được chia sẻ với tôi" vẫn chưa xác định được; bản này chỉ gia cố, chưa chắc đã hết.**
Chi tiết: `RELEASE_NOTES.md`.

## 3.6.2
- **Màn Đang phát (TV và điện thoại, giao diện mặc định):** bỏ nút Phổ tần và Tìm ảnh bìa. Nút Thông tin thành biểu tượng chữ i, nút Đầu ra thành biểu tượng loa, cả hai nằm ở hai đầu hàng nút Phát/Dừng. Phổ tần và Tìm ảnh bìa vẫn mở được từ hộp Thông tin (bấm chữ i). Các giao diện Nhôm, SciFi, Sym giữ nguyên bố cục.
**Chưa kiểm chứng trên thiết bị thật sau thay đổi này (chỉ có unit test và build); giao diện mới chưa được xem trên TV/điện thoại.**
Chi tiết: `RELEASE_NOTES.md`.

## 3.6.3
- **Hộp "Thông tin bài hát":** kích thước bằng cửa sổ Phổ tần. Ô lời bài hát thu nhỏ khi bài có lời và bỏ hẳn khi không có lời.
**Chưa kiểm chứng trên thiết bị thật sau thay đổi này (chỉ có unit test và build); giao diện mới chưa được xem trên TV/điện thoại.**
Chi tiết: `RELEASE_NOTES.md`.

## 3.7.0
- **Giao diện mới "Liquid Glass Hi-End"** (đen sang trọng + vàng champagne, kính bán trong suốt). Báo cáo chi tiết: `docs/LIQUID_GLASS_REPORT.md`.
**Chưa kiểm chứng trên thiết bị thật sau thay đổi này (chỉ có unit test và build); giao diện mới chưa được xem trên TV/điện thoại.**
Chi tiết: `RELEASE_NOTES.md`.

## 3.7.1
- **Điện thoại, màn Đang phát (dọc):** toàn bộ nội dung vừa một màn hình, không còn bị cắt hàng nút Yêu thích / Đầu ra / Thông tin / Danh sách; ảnh bìa tự co theo chiều cao còn lại. Dòng trạng thái tín hiệu ("NOT BIT-PERFECT ⓘ" hoặc tương đương) nay nằm cùng dòng với thông tin file.
**Chưa kiểm chứng trên thiết bị thật sau thay đổi này (chỉ có unit test và build).**
Chi tiết: `RELEASE_NOTES.md`.

## 3.8.0
- **Quét lười cho Google Drive và OneDrive (tuỳ chọn nâng cao):** khi thêm Drive có mục "Chế độ quét thư viện". "Quét đầy đủ" vẫn là mặc định và không đổi; nguồn Drive đã có giữ nguyên chế độ cũ. "Quét lười" chỉ tải cấp thư mục đầu, danh sách bài của từng thư mục được truy vấn khi bạn mở thư mục đó (không quét đệ quy cả Drive). Có cache khôi phục sau khi mở lại app, nút Làm mới / Thử lại, trạng thái đang tải / trống / lỗi. Có thể đổi chế độ ở nút "Sửa" của nguồn mà không mất đăng nhập. Album / Nghệ sĩ / Thể loại của nguồn lười chỉ gồm các thư mục đã mở.
**Chưa kiểm chứng trên thiết bị thật và chưa thử với tài khoản Google Drive / OneDrive thật (chỉ có unit test trên Drive giả và build).**
Chi tiết: `RELEASE_NOTES.md`.

## 3.8.1
- **Quét lười đổi được ngay khi đang đăng nhập:** mỗi nguồn Drive/OneDrive đã thêm có dòng "☐/☑ Quét lười" ở màn Nguồn; bấm là đổi chế độ, không cần đăng xuất/đăng nhập lại (giữ token, thư mục gốc, cache). Tắt Quét lười có hộp xác nhận vì sẽ quét đầy đủ lại.
**Chưa kiểm chứng trên thiết bị thật và chưa thử với tài khoản Google Drive / OneDrive thật (chỉ có unit test và build).**
Chi tiết: `RELEASE_NOTES.md`.

## 3.8.2
- **Màn Đang phát, danh sách phát:** nhấn giữ chuột vào một bài hiện menu nhanh, nhả chuột không còn làm menu tự đóng.
**Chưa kiểm chứng trên thiết bị thật (chỉ có unit test và build).**
Chi tiết: `RELEASE_NOTES.md`.

## 3.8.3
- **Menu nhanh của bài hát (nhấn giữ chuột):** sửa lại để nhả chuột không làm menu tự đóng dù giữ lâu bao nhiêu (3.8.2 chỉ chống được khi nhả trong chưa đầy 1 giây). Cách sửa dựa trên suy luận về sự kiện nhả chuột của Android, chưa thử bằng chuột thật.
**Chưa kiểm chứng trên thiết bị thật (chỉ có unit test và build).**
Chi tiết: `RELEASE_NOTES.md`.

## 3.8.4
- **Điện thoại, màn Đang phát (giao diện Glass và kiểu 1–3):** nhãn Bit-perfect chỉ hiện khi trạng thái là VERIFIED; NOT VERIFIED / UNKNOWN / NOT BIT-PERFECT được ẩn hẳn. Khi hiện, nhãn cùng hàng và căn giữa theo chiều dọc với thông tin file; khi ẩn, thông tin file nằm chính giữa. TV và cách xác minh không đổi.
**Chưa kiểm chứng trên thiết bị thật (chỉ có unit test và build). Mong bạn thử và báo lỗi.**
Chi tiết: `RELEASE_NOTES.md`.

## 3.8.5
- **Điện thoại — nhãn HI-RES:** hiện cạnh thông tin file ở màn Đang phát và trong hàng bài (Queue, Playlist, Thư viện) khi độ sâu bit PCM của file nguồn từ 24 trở lên (WAV/FLAC/ALAC/AIFF; 32-bit float chỉ khi header xác nhận). MP3/AAC, DSD, 16-bit hoặc thiếu thông tin: không có nhãn. Không dựa vào sample rate, tên file hay đầu ra DAC/DSP. Nhãn chỉ nêu thông số của file, không chứng minh bản thu gốc chất lượng cao; độc lập với Bit-perfect. TV không có nhãn mới.
**Chưa kiểm chứng trên TV thật và màn AMOLED thật (chỉ có unit test, build và ảnh chụp emulator điện thoại).**
Chi tiết: `RELEASE_NOTES.md`.
