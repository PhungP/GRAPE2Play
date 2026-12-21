# v3.9.x Giai đoạn 2 — Thiết kế backend USB độc quyền (Exclusive USB)

Trạng thái: **THIẾT KẾ, chưa có mã backend nào.** Người dùng duyệt thiết kế ngày 2026-12-18. Mỗi bước triển khai (P2.x) vẫn cần duyệt riêng.
Căn cứ: `docs/V39X_STAGE1_FEASIBILITY.md` (mục 4, 5, 8.1-8.9, 10). Nhãn bằng chứng: **[ĐO]** đo thật, **[MÃ]** từ mã, **[SUY LUẬN]**, **[ĐỀ XUẤT]** quyết định thiết kế (chưa kiểm chứng).

## 1. Mục tiêu và phi mục tiêu
Mục tiêu: phát nhạc cục bộ qua USB DAC bằng đường usbfs isochronous riêng (bỏ AudioTrack/mixer/HAL của Android) để app biết chính xác định dạng và số byte đã gửi.
Phi mục tiêu (v1): resample, mọi DAC (chỉ danh sách cho phép), UAC1, Android TV, UPnP/Cast, đổi engine giải mã/DSP, thay Media3.
Nguyên tắc: **AudioTrack luôn là mặc định và đường dự phòng**; backend mới tắt mặc định, bật theo từng thiết bị; mọi lỗi → tự về AudioTrack, không bao giờ để người dùng không nghe được gì mà không có thông báo.

## 2. Bằng chứng nền đã có (một máy Android 12 + CX31993) [ĐO]
claim `force=true` được; usbfs iso 16-bit/44,1 kHz 5 phút và 24-bit/96 kHz 4x60 s: 0 lỗi, lệch thời lượng <= 6 ms, trễ thu URB lớn nhất 11,2 ms trên đệm 80 ms, không gần underrun, nghe sạch; kill app giữa chừng để clock kẹt ở tần số thử -> phát thường im lặng, **PHỤC HỒI DAC** cứu được, cắm lại một mình **không** cứu; rút DAC khi đang phát: dừng có kiểm soát, không crash; quyền USB mất sau mỗi lần cắm lại/cài đè.
Chưa có: nhạc thật, nhiều giờ, máy/DAC khác, tắt màn hình có log, 192/384 kHz, đo bit-perfect ngoài.

## 3. Kiến trúc [ĐỀ XUẤT]
Điểm chèn [MÃ]: `Playback.build()` -> `DefaultRenderersFactory.buildAudioSink()` hiện trả `ForwardingAudioSink(DefaultAudioSink)` (VU `level.tap`, `UsbBitPerfect.onSink`, `dsp`). Backend mới là một `AudioSink` khác chọn tại đây; `applySettings()` đã dựng lại player nên đổi backend dùng lại đường này.

| Lớp | Việc | Nguồn tái dùng |
|---|---|---|
| `UsbDeviceModel` | Mô hình thiết bị từ descriptor: alt/bit/maxPacket, clock, feature unit, danh sách tần số | `UsbDescParser`, `UsbClockProbe` |
| `UsbExclusiveSession` | Máy trạng thái claim/alt/clock/nhả, khóa sở hữu, ghi cờ chạy dở | `UsbClaimProbe` |
| `NativeIsoWriter` | Ring buffer PCM -> URB, luồng native ưu tiên cao, đếm byte/lỗi/trễ | `usb_iso.cpp`, `tone_core.h` |
| `FormatNegotiator` | PCM vào sink -> (alt, rate, bit) hoặc "không hỗ trợ" | mới |
| `ExclusiveAudioSink` | Hợp đồng `AudioSink` của Media3 1.3.1 | mới |
| `RecoveryManager` | Tự khôi phục sau kill/crash (mục 7) | `recover()` của S3c |
| `BackendSelector` | Chính sách chọn backend + tự về AudioTrack | mới |

Không đụng: UPnP, Cast, OAuth, quét thư viện, `PlaybackService` ngoài việc đăng ký vòng đời, HID (`HidKeyGate`, `HidAttachQuarantine`; interface HID 3 không bao giờ claim).

## 4. Hợp đồng AudioSink (ExoPlayer gọi từ luồng phát)
- `configure(format)`: chạy `FormatNegotiator`; nếu không hỗ trợ -> ném `ConfigurationException`, `BackendSelector` dựng lại player với AudioTrack và ghi lý do. Nhận PCM 16/24/32-bit và float; float/32 chuyển về 24-bit có dither tắt (ghi rõ "chuyển đổi" thì không gắn nhãn bit-perfect).
- `handleBuffer`: ghi vào ring buffer, **không chặn**; trả `false` khi đầy để ExoPlayer thử lại. Tái dùng `level.tap` để VU không đổi.
- `getCurrentPositionUs`: số khung **đã hoàn thành URB** trừ phần chưa phát, cộng offset sau flush/seek; không dùng đồng hồ tường. Có test với writer giả.
- `play/pause`: pause -> fade 50 ms rồi gửi im lặng (giữ session); im lặng quá N giây -> nhả thiết bị để hệ thống dùng lại DAC; play -> mở lại + fade-in.
- `flush`: dừng đưa PCM, xả ring buffer, reset offset (seek, đổi bài). `playToEndOfStream/isEnded/hasPendingData` theo ring buffer rỗng + URB đã hoàn thành.
- Đổi định dạng giữa bài (gapless): cùng rate/bit -> liền mạch; khác -> xả hết, mute ngắn, đổi alt và `SET_CUR` clock, fade-in. Chấp nhận có khoảng lặng khi đổi rate (ghi vào ghi chú, không giả gapless).
- `setPlaybackParameters` (tốc độ), `setSkipSilenceEnabled`, tunneling, audio session id: không hỗ trợ -> giá trị mặc định; bật tốc độ khác 1.0 làm backend tự về AudioTrack.
- Audio focus: ExoPlayer vẫn xử lý focus; mất focus -> pause như trên.

## 5. Chính sách định dạng v1 [ĐỀ XUẤT]
DAC mục tiêu: 16/24/32-bit (alt 1/2/3), clock 8/16/32/44,1/48/96/192/384 kHz, **không có 88,2/176,4 kHz** [ĐO].
v1: chỉ khớp chính xác tần số và độ sâu bit sẵn có (44,1, 48, 96, 192 kHz; 16/24-bit); mọi thứ khác (gồm 88,2/176,4 kHz, 32-bit) -> tự dùng AudioTrack cho bài đó. Không resample trong v1. 192 kHz chỉ mở sau khi có spike riêng (chưa thử, **chưa duyệt**).

## 6. Âm lượng và an toàn tai nghe — **cần bạn quyết định**
Sự thật [ĐO]: phím âm lượng hệ thống không có tác dụng trên đường này; DAC không có volume phần cứng.
Phương án A [khuyến nghị]: **gain phần mềm trong sink**, bắt phím âm lượng khi backend đang chạy. Khi gain = 0 dB và không EQ thì mới được nhãn bit-perfect; gain khác 0 dB hiển thị "đã chỉnh âm lượng". Phương án B: luôn full-scale, không có điều khiển (nguy hiểm, không khuyến nghị).
Ràng buộc an toàn (áp dụng cho cả A): lần bật đầu tiên mỗi thiết bị bắt đầu ở mức thấp (ví dụ -30 dBFS, con số chờ chốt), fade-in 50 ms ở mọi lần bắt đầu/tiếp tục/đổi định dạng, mute khi chuyển trạng thái, cảnh báo "tháo tai nghe khỏi tai" khi bật lần đầu, không bao giờ tự tăng.
EQ/DSP: `dsp` hiện là `AudioProcessor` đưa vào `DefaultAudioSink`. v1: bật EQ -> sink tự chạy cùng chuỗi processor và hiển thị "không bit-perfect"; hoặc tự về AudioTrack (chốt ở P2.3).

## 7. Vòng đời, khóa sở hữu và phục hồi [ĐỀ XUẤT]
Máy trạng thái: `Idle -> Requested -> Claimed -> Streaming -> Releasing -> Idle` (+ `Error`). Chỉ **Streaming có byte đã gửi** mới được gắn "Verified" (nối với `BitPerfect.java`).
- **Khóa sở hữu:** trước khi claim, đảm bảo AudioTrack không giữ cùng DAC (pause/release); claim `force=true` làm kernel nhả interface cho Android -> âm hệ thống/thông báo không ra DAC khi đang chạy; sau nhả Android lấy lại (quan sát được [ĐO]).
- **Cờ chạy dở:** ghi cờ khi bắt đầu, xóa khi kết thúc bình thường (đã có ở S3c). Khởi động app thấy cờ -> `RecoveryManager` tự chạy claim 0/1 -> alt 0 -> SET_CUR clock 48000 -> nhả, **trước khi** phát bài đầu tiên; thất bại -> báo người dùng, vẫn dùng AudioTrack.
- **Thoát bình thường:** `onDestroy`/`onTaskRemoved`/đổi backend đều nhả (alt 0, trả clock, release). Không thể chặn được kill cứng, nên phục hồi lúc khởi động là bắt buộc.
- **Rút DAC:** dừng có kiểm soát (đã thấy [ĐO]), pause như `pauseIfSelectedOutputLost` hiện có, không tự chuyển loa.
- **Quyền USB:** mất mỗi lần cắm lại [ĐO]. Cắm lại -> hiện thẻ "cấp quyền USB để dùng chế độ độc quyền"; không tự bật; chưa có quyền -> AudioTrack.
- **Nền:** chạy trong dịch vụ phát hiện có (foreground) + wakelock một phần + `URGENT_AUDIO` như S4. Chưa chứng minh tắt màn hình có log -> bắt buộc ở P2.5.
- **Underrun:** theo dõi số URB treo; chạm 0 lần nào -> ghi log; lặp lại -> tự về AudioTrack và báo người dùng.

## 8. Phạm vi thiết bị [ĐỀ XUẤT]
v1: danh sách cho phép theo VID/PID (khởi đầu: 06cb:1594), UAC2 high-speed, arm64-v8a, Android 12+ (chưa thử bản khác). Ghi chú ABI: `armeabi-v7a` trong APK là **cố ý** (để cài được trên TV 32-bit, commit 7074872); backend exclusive vẫn khóa cứng theo DAC 06cb:1594 nên các thiết bị/TV khác dùng AudioTrack. Thiết bị khác: nút bật bị khóa kèm lý do. Mở rộng danh sách chỉ khi có log thử thật trên thiết bị đó. Android TV (Mibox 4) tuyệt đối không bật backend, không chạm khi chưa có phép riêng.

## 9. Kế hoạch triển khai theo cổng (mỗi bước: pre-release, tester báo, duyệt rồi mới sang bước sau)
| Bước | Nội dung | Cổng đạt |
|---|---|---|
| P2.0 | `NativeIsoWriter` phát liên tục từ ring buffer (không chỉ bíp), test host: ring buffer, tính vị trí | test host đạt, chưa nối vào app |
| P2.1 | `RecoveryManager` tự chạy lúc khởi động + sửa quyền USB; thử kill/rút/cắm trên máy thật | kill rồi mở app -> phát thường có tiếng, không cần nút tay |
| P2.2 | `ExclusiveAudioSink` khung, cờ ẩn, chỉ 16-bit/44,1-48 kHz; test hợp đồng JVM với writer giả | test hợp đồng đạt; nghe được nhạc thật vài phút |
| P2.3 | 24-bit 96 kHz, đổi định dạng/gapless, seek/pause/flush, chính sách EQ | chuỗi bài đa định dạng không lỗi |
| P2.4 | Âm lượng phần mềm + phím + UI + an toàn (mục 6) | duyệt mức khởi đầu; không có mức đột ngột |
| P2.5 | Dịch vụ nền, tắt màn hình có log, rút/cắm, focus, cuộc gọi; soak >= 1 giờ | không underrun/lỗi; tự phục hồi |
| P2.6 | Hồi quy: UPnP, Cast, EQ/VU, WiiM, Android TV (chỉ đọc) + máy/DAC thứ hai | không hồi quy; log đối chiếu |
| P2.7 | Pre-release cộng đồng; Stable/merge `main` **chỉ khi bạn duyệt** | do bạn quyết |

## 10. Rủi ro còn lại
Bit-perfect **không thể tự chứng minh bằng app**: app chỉ biết byte đã gửi; DAC có interface capture nhưng không vòng lặp được. Cần đo ngoài (phân tích USB hoặc DAC có hiển thị tần số/bit) — ghi rõ khi báo cáo. usbfs iso phụ thuộc ROM/kernel (mới thấy một máy). Kill cứng khi đang claim vẫn là rủi ro, giảm bằng P2.1 chứ không loại bỏ. NDK/APK: chỉ arm64-v8a, `libgrapeusb.so` ~330 KB.

## 11. Quyết định đã/chưa có
Đã duyệt: thiết kế này. **Chưa duyệt, cần bạn chốt trước P2.4:** (1) chính sách âm lượng A hay B; (2) mức gain khởi đầu lần đầu; (3) EQ bật -> chạy trong sink hay tự về AudioTrack. **Chưa duyệt:** mọi bước P2.x, 192/384 kHz, Stable/merge `main`.

## 12. Tiến độ triển khai
- **P2.0 (2026-12-18): xong ở mức test host.** Nhánh `p2-0-stream-core` (từ `main`), file `app/src/main/cpp/stream_core.h` + `test/stream_core_test.cpp`. Gồm: ring SPSC theo khung, `Feeder` điền URB (thiếu dữ liệu -> khung 0, đếm đợt/khung underrun, bỏ qua khi chủ ý im lặng), flush có xác nhận và thế hệ (URB cũ hoàn thành muộn không làm vị trí nhảy), đồng hồ vị trí chỉ tính khung thật của URB đã hoàn thành. Kiểm tra: 3 triệu khung hai luồng thật không mất/trùng/đảo; mô phỏng 10 phút 24-bit/96 kHz có jitter producer: bảo toàn khung, 0 underrun; ASAN+UBSAN, TSAN và bản thường 8 lần mỗi loại, 0 lỗi. **Chưa nối vào `usb_iso.cpp`/app, chưa chạy trên máy thật, chưa phát hành.** Lần chạy đầu lộ một lỗi trong chính test (đệm đọc quá nhỏ) và đã sửa.
- **P2.1 (2026-12-18): đã phát hành pre-release `v3.9.0-p21`, thử trên máy thật một phần.** Nhánh `p2-1-recovery` (từ `main`, commit `5586ea6`), versionCode 180 khi build thử, source vẫn 149. Gồm `UsbRecoveryPolicy` (quyết định thuần, 7 test đơn vị đạt), `UsbAutoRecover` (kích hoạt lúc mở app, lúc cắm DAC, lúc có kết quả quyền USB), `UsbClaimProbe.autoRecover/executeRecover(auto)` (chỉ xóa cờ khi xác nhận alt 0 và clock 48 kHz), tối đa 3 lần thử.
  - **Kết quả thử [ĐO], một máy + một DAC, từ log tester gửi:** kịch bản kill app khi đang chạy S4 rồi mở lại app (quyền USB còn): mở app -> chính sách `RUN` -> phục hồi tự động `ok=true` trong khoảng 1 s -> tester báo **phát nhạc thường có tiếng mà không bấm PHỤC HỒI DAC**. Tiêu chí đạt của P2.1 được thỏa ở kịch bản này.
  - **Chưa rõ:** lần hỏi quyền đầu tiên (sau cắm lại DAC) kết thúc bằng sự kiện quyền với `quyền=false` (người thử có thể đã bấm hủy/đóng hộp thoại; chưa xác nhận). Chính sách đúng ý: không hỏi lại (`WAIT`). Sau đó người thử bấm S4, cấp quyền, và phục hồi tự động chạy (`RUN`, `ok=true`). Vì vậy đường "cắm lại -> hộp thoại -> cấp quyền -> tự phục hồi" mới thấy qua đường bấm S4, chưa thấy qua đường hộp thoại tự bật khi mở app.
  - **Điểm bất thường cần theo dõi:** log S4 của lần chạy ngay sau phục hồi ghi `trễMax=681,5 ms` (1 lần >20/40/80 ms) trong 10 s đầu, trong khi 4 lần chạy S4 trước đều tối đa 8–11 ms. Không có lỗi URB/gói. Chưa rõ nguyên nhân [SUY LUẬN: có thể do hệ thống bận ngay sau hộp thoại quyền/phục hồi] và chưa biết có nghe thấy ngắt quãng không. Chưa kết luận; cần quan sát ở các lần thử sau.
  - **Sai sót quy trình thử:** bước "kill rồi chỉ rút/cắm DAC, không mở app" không gửi log được vì không còn tiến trình; bản P2.1 cũng không phục hồi trong trường hợp này (receiver chỉ sống cùng app). Quy trình thử sửa lại: sau rút/cắm, mở lại app rồi bấm S3 để gửi log. Mở app sẽ tự kích hoạt phục hồi nên bước này không đo được "chỉ rút/cắm", chỉ ghi lại hành vi.
  - **Chưa làm:** chưa thử trên máy khác/DAC khác, chưa thử màn hình tắt, chưa thử bấm play ngay trước khi phục hồi xong, chưa hợp nhất vào `main`. APK có thêm `armeabi-v7a/libgrapeusb.so` do `main` bỏ giới hạn ABI; về sau xác nhận là cố ý để hỗ trợ TV 32-bit (xem mục 8).
- **P2.2-P2.3 (2026-12-19), nhánh `p2-2-sink`:** `ExclusiveAudioSink` sau cờ ẩn; pre-release `v3.9.0-p22`..`p23`. [ĐO] một máy + một DAC: 16-bit/44,1 kHz, 24-bit/48 và 96 kHz, lỗi 0, underrun 0, trễ tối đa 11,5-13,5 ms; tester nghe sạch. Quyết định của user: không EQ trong đường độc quyền (EQ bật -> AudioTrack).
- **P2.4-P2.5 (âm lượng, nền):** gain phần mềm; Java -50..-20 dB, native kẹp -60..-20 dB, mặc định -40 dB mỗi phiên (chốt mục 11 cho phương án A, mức khởi đầu, không cho > -20 dB). `ExclusiveHealthPolicy` tự về AudioTrack khi >=3 stall hoặc >=5 underrun/10 phút.
- **P2.6-P2.10 (theo log tester, p26-p30; pre-release `v3.9.0-p26`..`p30`):** p26 hàng đợi URB 80 -> 320 ms (`kUrbs=64`) [ĐO: URB lỗi 0, không underrun, một lần dừng 515 ms không kèm underrun, chưa giải thích]. p27 AudioTrack im lặng giữ phiên: giả thuyết bị bác. p28 chẩn đoán [ĐO]: khi app ở nền/tắt màn hình phím cứng chỉ đổi âm lượng hệ thống STREAM_MUSIC (`android.media.VOLUME_CHANGED_ACTION`), không tới VolumeProvider của MediaSession. p29 cầu nối broadcast: mỗi lần âm lượng hệ thống đổi thì chỉnh mức USB +-2 dB rồi đỗ lại âm lượng hệ thống; phím nền chạy. [ĐO] rút DAC làm âm lượng hệ thống kẹt ở mức đỗ (3 -> 7). p30 đỗ ở mức GỐC, chỉ khôi phục khi hiện tại == mức đỗ; log p30: phím nền chạy, không stall/underrun, nhưng `trễMax` tăng 29-32,5 ms trong 5 phút (chưa giải thích). Rút DAC với p30 chưa thấy trong log.
- **Nóng máy (chưa kết luận):** tester báo DAC "nóng ran", máy quá nhiệt. Log không phải nguyên nhân [SUY LUẬN]; nghi luồng USB ưu tiên cao liên tục, wakelock, AudioTrack im lặng, nguồn bus của DAC. Chưa có số đo; usb2 ghi nhiệt độ pin/sạc mỗi 2 phút.
- **P2.7 (pre-release cộng đồng), nhánh `release-3.9.1-usb-exclusive`:** gộp `p2-2-sink` vào `origin/main` 3.9.1 (nguồn vc182/"3.9.1"; chưa merge `main`). `v3.9.1-usb1` (vc202) và `v3.9.1-usb2` (vc203, SHA-256 01a0b571637c42159d28b50ac0d3d283791269d17fdab03a2c2679dfbce908bc). Cờ P2.2 ẩn/tắt mặc định. usb2 thêm: chế độ 0 dB "bit-perfect PHÍA APP" (bypass gain native, bit-exact sau fade-in 50 ms, chỉ trong bộ nhớ, cảnh báo 4 s, giảm âm lượng thoát về -40 dB; 16/24-bit test host đạt cả ASAN/UBSAN/TSAN; **chưa Hardware Verified**, chưa chứng minh phía DAC), mục About có lời cảm ơn, log gọn. Cài đè được từ 3.9.1, không hạ cấp; Stable sau này cần versionCode > 203. Hướng dẫn tester: `docs/USB_EXCLUSIVE_P2_TESTING.md`.
- **Chưa kiểm chứng trên máy thật:** hồi quy cờ tắt vs 3.8.6, EQ về AudioTrack, UPnP/Cast/WiiM, Android TV (chỉ đọc), máy/DAC thứ hai, soak >= 1 giờ, so sánh nhiệt AudioTrack vs exclusive, chế độ 0 dB, About trên điện thoại/TV, nâng cấp đè từ 3.9.1. Hướng: người dùng dùng thường ngày và báo lỗi. Stable/merge `main` và nới điều kiện "đầu ra ưu tiên phải là USB DAC" **chưa được duyệt**.

