# Báo cáo: Liquid Glass Hi-End (Phase 1–6)

Trạng thái: **chỉ có code + test tự động. CHƯA xem/thử trên điện thoại hay TV thật.** Chưa commit, chưa phát hành.

## 1. Phân biệt Phone / TV
- `Device.tv` (đặt trong `MainActivity.onCreate`) là cơ chế nhận diện sẵn có. Điện thoại dùng `MobileApp`, TV dùng bố cục điều khiển bằng remote.
- Kiểu giao diện lưu ở `Themes.style` (prefs `theme/nowStyle`). Kiểu `20` (`GlassTheme.ID`) = Liquid Glass Hi-End.
- **Điện thoại:** `Themes.init` và `Themes.enforceDevice()` ép `style = 20`; `Themes.setStyle` bỏ qua trên điện thoại; phần chọn giao diện trong Cài đặt chỉ còn thẻ Liquid Glass Hi-End. Giá trị cũ trong prefs không bị xoá.
- **TV:** mặc định vẫn là Classic (kiểu 0). Người dùng đổi tại Cài đặt ▸ GIAO DIỆN ▸ "Liquid Glass Hi-End" và có thể đổi ngược lại bất cứ lúc nào. Các giao diện TV khác (Nhôm, Robot/Sci-Fi, Cổ điển) không bị xoá.

## 2. Cấu trúc Design System (`Glass.kt`)
- `HiEnd`: Deep Black `#080808`, Graphite `#171717`, Champagne `#D9B96C`, Warm Gold `#EACB82`, Muted Gold `#806B40`, chữ bạc `#A9A7A2`, `GoldBrush` (vàng chuyển sắc).
- `GlassTheme`: bảng màu bán trong suốt (mọi `C.Panel/Side/Line` tự thành kính), cờ `lite` (Giảm hiệu ứng, lưu prefs `glass/lite`, tự bật khi `isLowRamDevice`).
- `Modifier.glassBackdrop()`: nền tĩnh đen → than chì → vàng đậm + 2 quầng champagne (lite: chỉ chuyển sắc).
- `Modifier.glassPanel(r)`: khối kính (nền trắng mờ chuyển sắc + viền mảnh có vệt sáng).
- `Modifier.goldHalo()`: quầng vàng sau ảnh bìa (lite: tắt).
- Hộp thoại (`DialogUi.kt`): nền Graphite 95% + viền kính, chữ rõ. `C.Dlg` cùng tông.
- Kính được **mô phỏng bằng độ trong suốt**, không blur nền thật (tiết kiệm GPU).

## 3. Component mới
- `GlassNow.kt`: `GlassNowPhone` (Đang phát điện thoại), `GlassProgress` (thanh tiến trình vàng, chạm/kéo để tua), `GlassTransport` (Shuffle/Prev/Play-Pause vàng có glow/Next/Repeat), `glassMeta()` (dòng "♫ FLAC · 16-bit / 44.1 kHz").
- `Chrome.kt`: `GlassTopNav` (thanh điều hướng ngang cho TV Glass).
- `MobileApp.kt`: `MiniProgress` (tách vẽ lại tiến trình mini-player).

## 4. Component đã sửa
- `Themes.kt`, `MainActivity.kt`: ép giao diện theo thiết bị; TV Glass = Column(`GlassTopNav`, trang).
- `Chrome.kt` `Rail`: tự ẩn khi TV Glass.
- `MobileApp.kt`: thanh điều hướng trên, rail ngang, mini-player, `MButton`, tab Thư viện dạng kính; Crossfade giữa các màn (160ms, tắt khi lite).
- `NowPlayingScreen.kt` (TV): quầng vàng, bo ảnh bìa 22, một dòng metadata thay các viên thuốc (chỉ Glass), bỏ tiêu đề "ĐANG PHÁT" và hạ ảnh bìa còn 350dp (chỉ Glass).
- `Components.kt`: focus đổi nền mượt 140ms (chỉ Glass, tắt khi lite); bo ảnh bìa hàng bài hát.
- `Ui.kt`: `OptionCard`, `DetailPanel`, `PrimaryButton` (vàng chuyển sắc), `GhostButton` theo kính khi Glass.
- `LibraryScreen.kt`: ô album bo lớn. `SoundScreen.kt`: thẻ Liquid Glass (Đầy đủ/Giảm hiệu ứng).
- Dòng thông tin file nhạc một dòng ở các giao diện điện thoại khác: `AluPhone.kt`, `NowSym.kt`, `SciFi.kt` (chỉ nhánh compact), `MobileApp.kt`.
- `LangFix.kt`: chuỗi tiếng Anh cho phần mới.

## 5. Không thay đổi (đã kiểm tra bằng `git diff --name-only`)
Playback, giải mã, DSP, Bit-perfect, UPnP/DLNA, Cast, FTP/SMB/NAS, quét thư viện, quyền Android, queue/playlist/yêu thích. Không thêm player hay engine mới. Vị trí phát vẫn đọc từ `Playback` hiện có.

## 6. Kết quả kiểm thử
| Hạng mục | Kết quả |
|---|---|
| `:app:testDebugUnitTest :app:assembleDebug` | BUILD SUCCESSFUL |
| `sh run_core_tests.sh` | passed=10418 failed=0 |
| Test mới cho phần giao diện | **Không có** (thuần Compose; không có test chụp màn hình) |

**Chưa thực hiện (không được tính là đã kiểm thử):** điện thoại nhiều cỡ màn hình, portrait/landscape, cảm ứng, độ đọc chữ, RAM/hiệu năng; TV Classic ↔ Glass, D-pad/focus, 720p/1080p/4K; hồi quy trên thiết bị cho phát nhạc, queue, thư viện, yêu thích, playlist, UPnP/DLNA, Cast, USB, NAS. Chỉ có bằng chứng "không sửa file liên quan" cho phần engine/mạng, chưa phải bằng chứng chạy thật.

## 7. Vấn đề còn tồn tại / rủi ro
1. Chưa có ảnh chụp thật: độ tương phản (chữ bạc trên kính, màu thư mục/nguồn cố định ở `FolderBrowser.kt`) chưa kiểm.
2. TV: thanh trên 8 mục có thể chật nếu chữ lớn; ảnh bìa 350dp là ước lượng; hàng nội dung dưới thanh trên có thể tràn trên màn ngắn.
3. Điện thoại: bố cục Alu/SciFi/Sym vẫn còn trong code nhưng không còn hiển thị được (có thể dọn ở bản sau).
4. Không có blur thật, không có gradient chuyển động (cố ý, vì hiệu năng).
5. Fade giữa màn chỉ ở điện thoại; TV chưa làm vì lo tranh focus D-pad.
6. Hộp thoại phụ ít gặp (quản lý nguồn, nhật ký, About) chỉ đổi theo bảng màu, chưa rà từng cái.
7. Giao diện Classic trên TV vẫn hiển thị các viên thuốc thông tin; chưa đổi theo yêu cầu "tất cả giao diện" vì chờ quyết định của người dùng.
8. Người dùng điện thoại đã chọn giao diện cũ sẽ bị chuyển sang Liquid Glass sau khi cập nhật (theo yêu cầu, nhưng nên ghi rõ trong ghi chú phát hành).

## 8. Bước tiếp theo đề xuất
Cài bản debug lên điện thoại và TV, chụp: Đang phát, Thư viện, Cài đặt, Nguồn, Đầu ra, hộp Thông tin; thử D-pad trên TV; rồi chỉnh theo ảnh. Chỉ commit/phát hành khi được yêu cầu.
