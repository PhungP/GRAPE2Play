# UI visual enhancement & phone-only HI-RES badge — báo cáo

Nền: tag `v3.8.4-diag1` (0b3f2ad). Chưa commit/push/tag/release; versionCode/versionName không đổi; không tạo APK phát hành.

## 1. File thay đổi
| File | Nội dung |
|---|---|
| `HiRes.kt` (mới) | Bộ phân loại HI-RES dùng chung, hàm thuần |
| `HiResBadge.kt` (mới) | Composable `HiResBadge` (phone-only) + `hiResShown(tv, track, info)` |
| `HiResTests.kt` (mới, test) | 15 unit test cho quy tắc |
| `Models.kt` | `AudioInfo` thêm `enc` (mặc định UNKNOWN; các chỗ gọi cũ không đổi) |
| `Probe.kt` | Ghi thêm `enc` từ header file nguồn (FLAC = int; WAV: fmt tag 1 = int, 3 = float). Không đổi cách đọc sr/bits/kbps |
| `GlassNow.kt` | Gắn nhãn cạnh dòng thông tin file trên cùng FlowRow; chỉnh 2 màu viền/nhấn |
| `Components.kt` | `TrackRow` (Queue/Playlist/Thư viện): nhãn nhỏ ở dòng phụ, chỉ khi `!Device.tv` |
| `Glass.kt` | Token màu + nền + `glassPanel` |
| `Themes.kt` | Palette `grape` (mặc định TV) và `oled` |

Không đụng: audio engine, Media3, USB, DSP/EQ, UPnP/DLNA, Cast, NAS, `BitPerfect*`, `bitPerfectShown`, `Focusable` (D-pad/remote), bố cục TV.

## 2. Design tokens trước → sau
Tăng bão hòa ≈ +10% tương đối (giữ nguyên sắc độ HSV); tương phản ≈ +10% bằng cách làm sáng chữ/xám và tối nền.

| Token | Trước | Sau |
|---|---|---|
| `HiEnd.Champagne` | D9B96C | D9B661 |
| `HiEnd.WarmGold` | EACB82 | EAC878 |
| `HiEnd.MutedGold` | 806B40 | 80693A |
| `HiEnd.TextMain` | F3F0E8 | FAF7EF |
| `HiEnd.Silver` (chữ phụ) | A9A7A2 | B7B5AF |
| `HiEnd.Graphite` | 171717 | 191919 |
| `HiEnd.PureBlack` | — | 000000 (mới) |
| Nền Glass gốc (`GlassTheme.base`, palette bg, đỉnh gradient) | 080808 | **000000** |
| Gradient nền (giữa/đáy) | 110F0C / 2A2112 | 0C0A07 / 2D2310 |
| Quầng nền (alpha) | .16 / .20 | .13 / .18 |
| `glassPanel` nền | trắng 14%→4% chéo | trắng 17%→3% dọc (highlight mép trên) |
| Viền kính / line | 80F4DFA8… / 33EACB82 | 8CF4DFA8… / 38EAC878 |
| Palette `grape` (TV mặc định): accent / text / muted / bg / line | D4B36A / ECE7DC / 9C94A8 / 0C0911 / 2B2236 | D4B05F / F3EEE2 / A9A1B5 / 09060E / 33283F |
| Palette `oled`: accent / text / muted | D4B36A / EDEDED / 9A9A9A | D4B05F / F5F5F5 / A8A8A8 |

Pure black chỉ dùng ở nền gốc Glass (đỉnh gradient). Panel/kính/hộp thoại vẫn là xám/trong suốt. Chưa đo pin nên **không** tuyên bố tiết kiệm pin.
Không dùng neon/glow mạnh; quầng sáng thực ra giảm nhẹ. Các palette khác (midnight, forest, sunset, ivory) và SciFi/Alu/Brands không đổi.

## 3. Quy tắc HI-RES đã triển khai (`HiRes.isHiRes(ext, sourceBits, enc, floatConfirmed)`)
- Chỉ xét định dạng PCM không nén: flac, wav, alac, aif/aiff. Lossy (mp3/aac/m4a/ogg/opus), DSD, đuôi lạ → không.
- `sourceBits` < 24 hoặc thiếu/âm/>64 → không.
- FLAC/ALAC/AIFF: số nguyên theo đặc tả → ≥24 là có (kể cả 32).
- WAV: đọc fmt tag từ header. int → có; float → chỉ 32-bit và `floatConfirmed` (tag float trong header); tag không rõ → chỉ 24-bit mới có, 32+ không.
- Nguồn bit-depth: `AudioInfo.bits` (Probe đọc từ header file; không phải đầu ra DAC/decoder/DSP) rồi `Track.bits`. Không dùng sample rate, tên file, tên album/nghệ sĩ.
- Độc lập Bit-perfect: không chạm `BitPerfect*`, `bitPerfectShown` (vẫn chỉ hiện khi VERIFIED).
- Giới hạn đã biết: `.m4a` không phân biệt được ALAC/AAC từ metadata sẵn có → không gắn nhãn (an toàn); WAV 32-bit mà `Track.bits` đã có từ lần quét (không qua Probe) không có `enc` nên không gắn nhãn.
- Không phân tích lặp: hàm thuần trên số liệu có sẵn; Now Playing `remember(t, info)`, hàng danh sách `remember(bits, ext)`. Không I/O mới (Probe vốn chạy trên IO, chỉ thêm đọc 2 byte đã có trong buffer).

## 4. Màn hình Phone có nhãn
- **Now Playing** (Glass, giao diện duy nhất của phone): `♫ WAV · 24-bit / 96 kHz  [HI-RES]` cùng FlowRow với nhãn Bit-perfect; thiếu chỗ thì tự xuống dòng; không đạt → không có phần tử nào, hàng vẫn căn giữa.
- **Hàng bài `TrackRow`** (Queue, Playlist, Thư viện, thư mục): nhãn nhỏ sau "nghệ sĩ · FLAC".
- Không thêm vào ô album/nhóm (`AlbumTile`, `GroupRow`): nhãn đó đại diện cả nhóm bằng bài đầu tiên, dễ gây hiểu nhầm.
- Dùng chung `TrackRow` với TV nhưng cổng `!Device.tv` nên TV không vẽ gì.

## 5. TV không có nhãn mới
- Mọi điểm vẽ nhãn đi qua `HiResBadge` (tự `return` khi `Device.tv`) hoặc cổng `!Device.tv`/`hiResShown(tv)`. `grep`: chỉ 2 điểm gọi (`GlassNow.kt`, `Components.kt`), cả hai có cổng.
- Test `phoneOnlyGate`: `hiResShown(tv=true, …)` = false dù 24-bit.
- Màn TV (`NowPlayingScreen`, `SciFi`, `Alu`, `Brands`, `TvHome`, Library) không sửa. TV chỉ đổi màu qua palette `grape`/`oled` và token Glass (nếu người dùng chọn kiểu 20).
- **Lưu ý có sẵn (không sửa, ngoài phạm vi):** `NowPlayingScreen`/`SciFi` TV đã có sẵn thẻ `quality()` "HI-RES LOSSLESS" theo quy tắc cũ (bits>16 hoặc sr>48k) — khác quy tắc mới; giữ nguyên theo yêu cầu "không đổi TV".
- **Chưa kiểm thử trên TV thật/emulator TV** (không có AVD TV, và không được chạm thiết bị LAN). Chứng minh TV là qua code, unit test và grep, không phải ảnh chụp TV.

## 6. Kết quả kiểm thử
- Build offline: `gradle --offline :app:testDebugUnitTest :app:assembleDebug` → BUILD SUCCESSFUL. 164 test, 0 fail (15 test mới `HiResTests`: 16/24/32-int/32-float xác nhận & không, >32, lossy, DSD, thiếu/sai, không suy từ sample rate/tên, nguồn 16-bit lên 24-bit khi phát, ưu tiên bits nguồn, WAV float từ header, độc lập Bit-perfect, cổng phone/TV).
- Đây là test logic mô phỏng; không có compose-ui-test/Robolectric offline.
- Emulator `Medium_Phone_API_37.0` (phone, APK debug, không phải bản phát hành), chụp thủ công:
  - Ngang, WAV 24-bit/96 kHz (file thử 20 s thay tạm "So What.wav", đã khôi phục): hiện `♫ WAV · 24-bit / 96 kHz [HI-RES]`, không tràn.
  - Dọc + font scale 1.3: nhãn vẫn nằm cạnh dòng thông tin, không che metadata.
  - WAV 16-bit/44.1 kHz: không nhãn, hàng thông tin căn giữa, bố cục cân đối.
  - Bài không có bit-depth (trước khi probe): không nhãn.
  - Màu mới trên Thư viện/Now Playing: nền đen sâu, vàng đậm hơn nhẹ, panel kính có highlight mép trên.
- Đã xong thiết lập emulator: font scale/rotation trả lại, emulator tắt, file thử xoá.

## 7. Chưa kiểm chứng
- TV thật hoặc emulator TV (màu mới, và việc không có nhãn) — chưa chụp.
- Nhãn trên hàng Queue/Playlist/Thư viện: chỉ kiểm bằng code + build, chưa chụp (thao tác mở Queue trên emulator không thành công).
- Màn hình nhỏ/ máy tablet, orientation khác ngoài 1080×2400 và 2400×1080; font scale chỉ 1.3 và 1.0.
- AMOLED thật (độ đen, banding gradient) và pin: chưa đo.
- WAV 32-bit float/int, FLAC 32-bit, ALAC `.m4a`: chỉ test logic, chưa có file thật.
- Tỷ lệ "+10%" bão hòa/tương phản là tính theo HSV/độ chói, chưa đo contrast ratio bằng công cụ.
