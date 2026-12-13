# Stage 2 — Android USB Bit-perfect (báo cáo)

Chưa commit. Chưa chạy trên điện thoại/DAC thật. Nguồn Media3: `media3-exoplayer-1.3.1-sources.jar` / `media3-common-1.3.1-sources.jar` (đọc trực tiếp).

## 1. Media3 1.3.1 (đọc mã, không suy từ tên "Hi-res")
| Câu hỏi | Kết quả | Nguồn |
|---|---|---|
| Decoder xuất PCM gì? | FLAC/DSD: WAV ảo 16/24/32-bit LE → WavExtractor cho PCM 16/24/32 int. MP3/AAC (MediaCodec): thường 16-bit. | FlacPcm.java:9, DsdPcm.java:198-199, MediaCodecAudioRenderer:533-544 |
| AudioSink nhận gì? | Đúng định dạng trên (app ghi nhận ở `ForwardingAudioSink.configure` → `sinkFmt`). | Playback.kt:335 |
| AudioTrack tạo với encoding nào? | `Util.getAudioFormat(outputSampleRate, channelConfig, outputEncoding)` — `outputEncoding` là đầu ra của chuỗi AudioProcessor. Chỉ có 2 khả năng: **PCM 16-bit** hoặc **PCM float**. | DefaultAudioSink:683-739, 2235, 2307 |
| Xuất PCM 24-bit packed được không? | **Không.** Nhánh int luôn qua `ToInt16PcmAudioProcessor` (24/32→16, cắt bit, không dither); nhánh float (`setEnableFloatOutput` + nguồn 24/32/float) qua `ToFloatPcmAudioProcessor`. Không có đường ra `ENCODING_PCM_24BIT_PACKED`/`PCM_32BIT` int. `ToInt16PcmAudioProcessor` được khởi tạo cứng trong constructor, không tiêm được. | DefaultAudioSink:581-584, 683-689; ToInt16PcmAudioProcessor |
| Nguồn 24-bit có bị đổi không? | **Có**: Hi-res tắt → 16-bit (mất 8 bit thấp). Hi-res bật → float32 (nhân 2^-31 trên số đã dịch 8 bit: **chính xác** cho 24-bit; 32-bit int **không** chính xác, mất tối đa 8 bit). | `int24ToFloatExactButInt32Not` (test) |
| Giữ nguyên mẫu 24-bit không sửa decoder? | Chỉ qua float32 (giá trị mẫu đúng, nhưng AudioTrack là float, không phải 24-bit). Qua int 24-bit: không thể với DefaultAudioSink 1.3.1. | như trên |
| Phát hiện phụ | Nhánh float **bỏ qua** `audioProcessorChain` (DspProcessor/EQ chỉ nằm ở nhánh int): khi bật Hi-res, nguồn 24/32-bit không bị EQ. Đây là hành vi có sẵn, không sửa. | DefaultAudioSink:683-689 |

**Hệ quả cho Bit-perfect:** mixer attribute 24-bit packed/32-bit int của DAC **không bao giờ khớp** AudioTrack hiện tại. Chỉ khớp được: 16-bit int (nguồn 16-bit nguyên vẹn) hoặc float (nếu thiết bị công bố float BIT_PERFECT — chưa biết). Giải pháp ít xâm lấn để hỗ trợ 24-bit int là một `AudioSink` riêng (hoặc nâng media3), thuộc thay đổi Audio Engine, **chưa làm** theo giới hạn giai đoạn.

## 2. Đã làm
- `MixerPlan.java` (logic thuần, có test): chọn attribute khớp CHÍNH XÁC (tần số, kênh, mã hoá, BIT_PERFECT); tính mã hoá AudioTrack thực từ định dạng sink + Hi-res; trạng thái; không có trạng thái "Verified".
- `UsbBitPerfect.kt`: dùng `AudioManager.getSupportedMixerAttributes / setPreferredMixerAttributes / getPreferredMixerAttributes / clearPreferredMixerAttributes / addOnPreferredMixerAttributesChangedListener` (API 34; mọi chỗ chạm lớp API 34 nằm trong `UsbBpApi34`). Thiết bị đích: thiết bị USB người dùng chọn, hoặc thiết bị USB Android đang định tuyến khi để mặc định (API 33+). Yêu cầu gửi trong `ForwardingAudioSink.configure` (trước khi AudioTrack tạo) và khi DAC cắm/rút; đọc lại để xác nhận.
- Tắt EQ: `DspParams.bypass` (chỉ true khi người dùng bật VÀ thiết bị USB hỗ trợ); `DspProcessor`, tín hiệu Bit-perfect và NowPlaying dùng `passThrough()`. Cấu hình EQ của người dùng không đổi; ở chế độ Android Output thường không có gì khác đi.
- Giao diện: mục "ANDROID USB BIT-PERFECT" trong Đầu ra, chỉ hiện khi API ≥ 34 và thiết bị USB công bố BIT_PERFECT; trạng thái: Connected / Routed / Supported / Requested-Accepted (Android báo) / Format / **Not Verified**. Banner trong màn EQ khi bypass.
- Khởi động lại Service/app: cài đặt `usbBp` lưu bền; `UsbBitPerfect.init` sau khi dựng player, yêu cầu gửi lại ở lần `configure` tiếp theo.
- Manifest: thêm `MODIFY_AUDIO_SETTINGS` (quyền thường; nhớ từ tài liệu AOSP là bắt buộc cho `setPreferredMixerAttributes`, chưa thử trên máy).

## 3. Không đổi
ExoPlayer, DefaultAudioSink, AudioTrack, PlaybackService, decoder, DSD, UPnP/Cast, Media3 (vẫn 1.3.1), đường Android Output mặc định.

## 4. Kiểm thử
- Build `assembleDebug` OK; `lintVitalRelease` OK (không lỗi NewApi); 135 unit test JUnit (16 mới `MixerPlanTests`), 0 lỗi; `run_core_tests.sh` passed=10418 failed=0.
- Chỉ là unit test logic thuần: API<34, API34 không hỗ trợ, hỗ trợ, không có USB, 16/24/32/float, đổi tần số, bypass DSP, "Accepted ≠ Verified".
- **Chưa kiểm**: toàn bộ lời gọi Android thật (không có thiết bị API 34, không có DAC); đổi tần số/Pause/Seek/Service restart/rút-cắm DAC trên thiết bị; hồi quy UPnP/Cast chạy tay. Mibox 4 là Android 12 nên không dùng được tính năng này.

## 5. Vấn đề cần xử lý trước Stage tiếp
1. Thử trên điện thoại Android 14+ có USB DAC: xem `getSupportedMixerAttributes` thực sự công bố gì (16/24/32/float) và `setPreferredMixerAttributes` có trả true không.
2. Nếu DAC chỉ công bố 24/32-bit int: cần AudioSink riêng hoặc nâng Media3 (quyết định của người dùng).
3. Nhóm "bit-perfect" mặc định vẫn Not Verified: cần đo ngoài (loopback/phân tích USB) mới được nâng.

---
# Cập nhật — Software Verification & chuẩn bị Hardware Validation

**Trạng thái: Software Verified = ĐẠT (phạm vi dưới). Hardware Verified = CHƯA (không có Android 14 + USB DAC).**
Hướng dẫn cho người kiểm thử cộng đồng: [USB_HARDWARE_VALIDATION.md](USB_HARDWARE_VALIDATION.md).

## Thay đổi trong lần này
- Tách bộ quyết định ra `MixerPlan.evaluate` (Java thuần, nhận `Platform` giả khi test); `UsbBitPerfect.kt` chỉ còn thu thập dữ liệu Android và gọi nó. Hành vi giữ nguyên.
- Chẩn đoán USB Audio: `UsbDiagnostic.java` (4 mức định dạng tách riêng: Source / Requested Output / Android Reported / Hardware Verified — mục cuối luôn NOT VERIFIED, không thể ghi đè, có test) + `UsbDiagnosticCollect.kt` + mục "CHẨN ĐOÁN USB AUDIO" trong Đầu ra (xuất TXT/JSON qua chia sẻ). Không có seri/địa chỉ/đường dẫn file; lỗi lấy từ nhật ký chỉ các dòng UsbBP/đầu ra bị rút.
- Không đổi Audio Core, Media3, UPnP/Cast, Direct USB.

## Đã kiểm chứng (phần mềm)
| Hạng mục | Cách | Kết quả |
|---|---|---|
| Build Debug + Release | `assembleDebug`, `assembleRelease` (không có khoá ký trong phiên → APK **unsigned**, 17,5 MB), `lintVitalRelease` | OK, không lỗi NewApi |
| Toàn bộ unit test | `testDebugUnitTest` | 157 test, 0 lỗi (thêm 22 `MixerEngineTests` + 16 `MixerPlanTests`) |
| Core test | `run_core_tests.sh` | passed=10418 failed=0 |
| Quản lý trạng thái (attach/detach, cắm lại gửi lại, đổi tần số, bị từ chối + thử lại, Android ném ngoại lệ, đọc lại không gửi, tắt/OFF, <API 34, không hỗ trợ, không USB) | Platform giả | Đạt |
| PCM 16/24/32/float, tần số, kênh | `MixerPlanTests`, `MixerEngineTests`, số học 24-bit→float chính xác, 32-bit không | Đạt |
| Chưa bao giờ ra "Verified" | test quét SDK × bật/tắt × 4 mã hoá; test ghi đè trạng thái phần cứng | Đạt |
| Emulator Android 17 (API 37, arm64, AVD có sẵn; không có API 34) | cài bản debug, mở app, trang Đầu ra, phát WAV 16/44.1, xuất chẩn đoán TXT/JSON (JSON parse được) | App không crash; mục Bit-perfect đúng là ẨN (không có USB); trạng thái NO_USB_ROUTE; chẩn đoán đúng 4 mức, Hardware NOT VERIFIED; phát nhạc nội bộ hoạt động, nhãn "NOT VERIFIED" |
| USB Permission | đọc mã | Stage 2 **không dùng** quyền USB host (không UsbDeviceConnection); chỉ `MODIFY_AUDIO_SETTINGS` (quyền thường, lúc cài). Không có luồng xin quyền USB để kiểm. Sẽ cần ở Stage 4 |
| AudioTrack init thất bại / khôi phục playback | đọc mã + test | Lỗi `setPreferredMixerAttributes` được bắt (không ném ra luồng phát); lỗi tạo AudioTrack vẫn do `PlayLogic` hiện có xử lý (không sửa) |

## Lỗi phát hiện và đã sửa trong lần này
1. Khi thêm khoá chống ghi đè "Hardware Verified" tôi vô tình chặn luôn việc đặt mặc định NOT VERIFIED trong constructor → báo cáo thiếu mục này. Test `diagnosticHardwareAlwaysNotVerified` bắt được; sửa (constructor ghi trực tiếp).
2. Báo cáo chẩn đoán sắp xếp theo thứ tự thêm nên mục Hardware nằm đầu. Test `diagnosticFourLevels…` bắt được; chuyển sang `TreeMap` theo khoá đánh số.
Phát hiện nhưng KHÔNG sửa (ngoài phạm vi): chuỗi float của Media3 bỏ qua DspProcessor (EQ không áp cho nguồn 24/32-bit khi Hi-res bật).

## Chưa kiểm chứng / giới hạn do thiếu phần cứng
- Mọi lời gọi `getSupportedMixerAttributes/setPreferredMixerAttributes` thực: emulator API 37 không có DAC USB nên không đi nhánh "hỗ trợ". Chưa biết HAL thật công bố gì, Android có trả true không, và AudioTrack có thật sự vào mixer BIT_PERFECT không.
- Chưa có Android 14 (API 34) thật hay emulator API 34; mới chạy emulator API 37.
- Không kiểm: rút/cắm DAC, Pause/Seek/đổi tần số, Service restart, màn hình tắt, trên thiết bị thật; hồi quy UPnP/Cast chỉ dựa vào việc không đổi mã các nhánh đó (emulator có quét mạng LAN nhưng không phát gì).
- `MODIFY_AUDIO_SETTINGS` có thật sự cần hay không: chưa thử trên máy.
- APK Release chưa ký, chưa cài thử.
- Hardware Verified: **không có thiết bị nào**.
