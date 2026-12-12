# GRAPE2Play Music Edition — Giai đoạn 1: AUDIT (chưa xoá/sửa code)

Cơ sở: `main` @ 3.5.5 (versionCode 136), working tree sạch lúc bắt đầu. Chỉ đọc mã + đo APK 3.5.5 đã phát hành. Chưa build lại, chưa chạy trên thiết bị.

## 0. Cấu trúc & build

- 1 module Gradle (`:app`), 1 package `com.grape.play`, ~148 file nguồn, không Version Catalog. `isMinifyEnabled = false` (KHÔNG có R8/ProGuard, không có file proguard).
- Dependency khai báo (13): Compose BOM + ui/foundation/material3/material-icons-extended, activity-compose, core-ktx, lifecycle-runtime-ktx, media3-exoplayer, **smbj**, **commons-net**, **okhttp**, tvprovider, zxing-core. Cây runtime: 15 mục cấp 1, ~101 artifact duy nhất (gồm bắc cầu).
- **Không có SDK AI, Retrofit, serialization, WorkManager nào.** AI/lời bài hát/WebDAV đều gọi HTTP bằng OkHttp + `org.json` tự viết → loại bỏ ba nhóm tính năng **không làm bỏ được dependency Gradle nào** (OkHttp còn dùng cho UPnP, Drive, OneDrive, Updater, tải ảnh bìa; org.json là của Android).
- Không có service/worker/receiver riêng cho AI, lời, WebDAV (Manifest chỉ có 1 activity, 1 service phát nhạc, 3 provider). Việc nền AI là coroutine trong app (AI DJ, màn hình chờ).

## 1. Kiểm kê

### 1.1 WebDAV — sạch, tách được
| Thành phần | Vị trí |
|---|---|
| Giao thức: `davUrl`, `propfind`, `walkDav`, reader `dav://`, nhánh "Kiểm tra kết nối" | `Remote.kt` (≈ dòng 279–288, 301–313, 375–425) |
| Quét | `Library.kt` ≈ 369, 444 (`s.type == "dav"`, `Remote.walkDav`) |
| UI thêm nguồn + nhãn | `SourcesPage.kt` 35, 42, 226, 251–252 |
| Biểu tượng/màu | `FolderBrowser.kt` 184; đường dẫn `dav://` ở `Models.kt` 76, 93 |
| Chuỗi | `Lang.kt` (2), `LangExtra.kt` (1) |
| Chú thích | `Sources.kt`, `ScanPolicy.java`, `ScanState.java`, `Decoders.kt`, `StreamServer.kt` |
| Test chạm | `PersistSafetyTests`, `ScanSafetyTests`, `SmbPersistTests` |
- Xác thực: dùng chung `basic(s)` (HTTP Basic) và mật khẩu nguồn trong `SecretBox` (dùng chung SMB/FTP) → giữ.
- **Rủi ro dữ liệu:** người dùng đã có nguồn `type="dav"` + bài `dav://…` trong cache/hàng đợi/playlist/yêu thích. Cần migration: ẩn/xoá nguồn dav kèm thông báo, bỏ track `dav://` khỏi cache an toàn (không làm hỏng file cache), hàng đợi đã lưu chứa `dav://` phải bị lọc chứ không crash.

### 1.2 Auto Find Lyrics — nhỏ, nhưng dính vào "Ảnh bìa & lời bài hát"
| Thành phần | Vị trí | Ghi chú |
|---|---|---|
| `LyricsSearch` (LRCLIB `lrclib.net`) + trang `LyricsFinder` | `MediaTools.kt` 44–80, 306–378 | **Loại bỏ** |
| `UserLyrics` (lời người dùng đã chọn, lưu `filesDir/userlyrics`) | `MediaTools.kt` 33–42; được `Lyrics.load` ở `AiStore.kt` và `Playback.kt` dùng | **Cần quyết định** (xem §3-Q1) |
| `LyricsText` (làm sạch/preview LRC) | `LyricsText.java` + `MediaToolsTests` | dùng chung với trình xem lời `.lrc/.txt` → giữ |
| `Lyrics.load` (đọc `.lrc/.txt`, tag nhúng USLT/LYRICS) | `AiStore.kt` 97+ | **Giữ** (yêu cầu cho phép; không mạng). Đang nằm trong file AI → cần chuyển ra file riêng |
| `TrackInfo.kt` 60 hiển thị lời | giữ |
- Không có cache/DB/worker riêng cho tìm lời; không provider nào khác ngoài LRCLIB.
- Hộp thoại "Ảnh bìa & lời bài hát" (`MediaToolsDialog`/`MediaCard`) còn chứa **tìm ảnh bìa** (Deezer/iTunes/MusicBrainz/CoverArtArchive, `CoverSearch.kt`, `CoverCache.kt`) — KHÔNG thuộc phạm vi loại bỏ → giữ; chỉ bỏ nút lời, đổi tên thành "Ảnh bìa". Hộp này dùng khung `AiFrame`/`Btn`/`errText` của `AiHub.kt` → phải chuyển các thành phần UI chung đó ra khỏi AiHub trước.

### 1.3 AI Assistant — lớn (~2.860 dòng cùng MediaTools/Voice) và đan xen với lõi
Tệp thuần AI (xoá được sau khi tách phần chung): `Ai.kt` (nhà cung cấp Gemini/Groq/OpenRouter/Cloudflare/NVIDIA, khoá API, tự chuyển dịch vụ), `AiTasks.kt` (Làm sạch, Hỏi/tìm, Gợi ý, Giới thiệu, AI DJ, Gom tag, Bỏ quên, Dịch lời), `AiContext.kt` (âm lịch, định vị IP `ipwho.is`/`ipapi.co`, thời tiết `open-meteo`), `AiFeatures.java` (+`AiFeaturesTests`), `AiExtras.kt` (màn hình chờ + Buổi thử dàn), `AiHub.kt` (UI), `Voice.kt` (nhận giọng nói, chỉ AiHub dùng) , chuỗi AI trong `LangExtra.kt` (46) / `LangFix.kt` (3).
Điểm vào cần gỡ: nút "✨ AI" (`MobileApp.kt` 239, `LibraryScreen.kt` 97), thẻ `AiCard` (`MobileApp.kt` 461, `SoundScreen.kt` 50), `Chrome.kt` 81 (RailItem "Trợ lý AI") + `Overlay.ai/aiStart/aiListen/aiAsk`, `MainActivity.kt` 178–189, 243–263 (AiDjEffect, AiSaverHost, phím mic gọi AI), `Playback.kt` 301 (`Ai.init`, `AiDj.init`, `AiConsent.init`).

**Thành phần nằm trong file AI nhưng KHÔNG phải AI (phải tách ra, không được xoá):**
| Thành phần | Dùng bởi | Đề xuất |
|---|---|---|
| `UserPlaylists` (playlist người dùng/AI) | `Library.kt`, `ManageUi.kt`, `Playback.kt` | **Giữ**, chuyển sang file riêng (Playlist là lõi) |
| `TagFix` (sửa hiển thị nghệ sĩ/album, áp ở `Library.kt` 48, lưu `PersistCodec`) | Library, Playback, PersistCodec | **Giữ** dữ liệu người dùng đã lưu; nguồn tạo ra chủ yếu là AI "Gom tag" (§Q3) |
| `AiMeta` (tên gọn + thể loại thư mục do AI đặt) | `FolderBrowser.kt` 228 | dữ liệu người dùng đã duyệt; (§Q3) |
| `Lyrics.load` | Playback, TrackInfo, MediaTools | **Giữ** |
| `AiIndex` (chỉ mục chuẩn hoá thư viện) | chỉ AiHub/AiTasks (Tìm nhanh) | gắn với "Tìm nhanh" (§Q2) |
| `AiFrame`, `Btn`, `errText`, `NoteBox` | `MediaTools.kt`, `TrackInfo.kt` | chuyển ra file UI chung |
| `AiSaver` (màn hình chờ OLED), `AiTestSet` | MainActivity, Playback | màn hình chờ: phần AI viết lời giới thiệu bỏ; phần chống burn-in (§Q2) |

Quyền riêng tư/Manifest sau khi bỏ AI: `RECORD_AUDIO` chỉ phục vụ `Voice` → có thể bỏ (dùng grep xác minh khi làm). Dữ liệu cũ: SharedPreferences `ai`, `aidj`, `ai_consent`, `aisaver`, `aimeta` (khoá API đã mã hoá trong `SecretBox`) → cần dọn khi nâng cấp (xoá khoá API khỏi máy).

## 2. Dependency — kết luận audit
| Thư viện | Dùng bởi | Kết luận |
|---|---|---|
| okhttp | UPnP/DLNA, Drive, OneDrive, Updater, CoverSearch, (WebDAV, LRCLIB, AI) | **GIỮ** |
| smbj (+ BouncyCastle `bcprov` 1.75, slf4j, mbassador) | SMB | GIỮ (BouncyCastle đóng góp ≈ 1 MB resource `.bin.properties`, là bắc cầu của smbj, không liên quan ba tính năng) |
| commons-net | FTP/FTPS | GIỮ |
| zxing-core | QR đăng nhập đám mây (và QR cầu nối điện thoại của AiHub) | GIỮ (còn đăng nhập đám mây) — xác minh lại sau khi gỡ AI |
| tvprovider | trang chủ Android TV | GIỮ |
| compose + material-icons-extended | UI | GIỮ (xem §4 R8) |
→ **Số dependency bỏ được do ba tính năng: 0.** Mức tiết kiệm sẽ chỉ đến từ code (~3.000+ dòng Kotlin/Java) và chuỗi/tài nguyên, nên rất nhỏ so với 17,6 MB.

## 3. Điểm cần bạn quyết định trước khi sửa
- **Q1 – Lời đã lưu (`UserLyrics`):** giữ đọc lời người dùng đã lưu từ trước (không còn nút tìm), hay bỏ hẳn? Đề xuất: giữ đọc (không mạng, không dependency), bỏ ghi/tìm.
- **Q2 – "Tìm nhanh" (cục bộ, không AI), "Playlist đã lưu", Màn hình chờ chống burn-in, "Buổi thử dàn":** các mục này nằm trong menu AI nhưng không gọi AI (Tìm nhanh, Playlist đã lưu) hoặc chỉ AI gợi ý. Đề xuất: giữ **Tìm nhanh** và **Playlist đã lưu** (chuyển ra UI chung/Playlist), bỏ **Buổi thử dàn** và phần AI của màn hình chờ; màn hình chờ OLED không AI — bỏ hay giữ?
- **Q3 – Dữ liệu AI đã áp (`TagFix`, `AiMeta`):** giữ các sửa hiển thị người dùng đã duyệt (đề xuất) hay xoá?
- **Q4 – Migration:** nguồn WebDAV hiện có sẽ bị ẩn + thông báo (đề xuất) — đồng ý?
- **Q5 – Phạm vi bản phát hành:** Music Edition làm trên nhánh riêng, **applicationId/versionCode/khoá ký giữ nguyên** (theo spec) → nếu phát hành sẽ đè bản đầy đủ; có muốn nhánh/biến thể riêng không?

## 4. Baseline đo được (APK release 3.5.5 đã ký)
| Chỉ số | Giá trị |
|---|---:|
| APK | 17.628.333 B (≈ 16,8 MiB) |
| DEX (4 file, chưa nén) | 53.559.816 B (classes 32,0 MB · classes3 12,1 MB · classes2 9,0 MB · classes4 0,48 MB); nén trong APK ≈ 15,5 MB |
| Thư viện native (`lib/`) | 0 B |
| `resources.arsc` | 449.884 B; `res/` chưa nén ≈ 0,77 MB (cả 2) |
| Số module | 1 |
| Dependency | 13 khai báo · 15 mục cấp 1 · ~101 artifact (gồm bắc cầu) |
| AAB / dung lượng cài / tải theo thiết bị | **chưa đo** (cần `bundleRelease`; app không có split ABI vì không có native) |
| Startup / RAM idle / RAM phát | **chưa đo** (cần thiết bị/emulator; sẽ ghi "không đo được" nếu không có) |

Nhận xét: DEX chiếm gần như toàn bộ APK vì **không bật R8** (đặc biệt `material-icons-extended`). Thu gọn thật sự nằm ở R8/resource shrinking, không phải ở việc xoá ba tính năng. R8 đụng tới ExoPlayer/smbj/commons-net/reflection nên **rủi ro với "không suy giảm phát nhạc"** — chỉ nên làm như bước riêng, có kiểm thử thiết bị, sau khi bạn đồng ý.

## 5. Phương án loại bỏ (chưa làm) — các nhóm commit nhỏ, dễ rollback
1. Tách phần dùng chung ra khỏi file AI (`UserPlaylists`, `TagFix`, `AiMeta`, `Lyrics`, `AiFrame/Btn/errText/NoteBox`, `AiIndex` nếu giữ Tìm nhanh) — chỉ di chuyển, test phải y nguyên.
2. Gỡ WebDAV + migration + test.
3. Gỡ Auto Find Lyrics (+ đổi hộp "Ảnh bìa").
4. Gỡ AI (UI, điểm vào, Voice, AiContext, RECORD_AUDIO, dọn prefs/khoá API) + cập nhật `AiFeaturesTests`.
5. Dọn chuỗi `Lang*`, tài nguyên không dùng; (tuỳ chọn) bước R8 riêng.
6. Build debug/release + test + đo lại.
Giữ nguyên: audio engine, decoder, DSP, bit-perfect, UPnP, Cast, USB DAC, SMB, FTP, Drive, thuật toán quét.

## 6. Giới hạn của audit này
- Chưa build "before" riêng cho AAB/RAM/startup; chỉ có APK 3.5.5 đã phát hành làm baseline kích thước.
- Chưa kiểm tra bằng thiết bị thật; danh sách tham chiếu lấy từ grep + đọc mã, chưa biên dịch thử sau khi gỡ.
- `RECORD_AUDIO`, zxing, `AiIndex` cần xác minh lại bằng tìm kiếm tham chiếu ở bước gỡ.
