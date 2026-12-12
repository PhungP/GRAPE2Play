# GRAPE2Play Music Edition — báo cáo thực hiện (nhánh `music-edition`, chưa commit)

Cơ sở: `main` @ 3.5.5 (versionCode 136). applicationId, versionCode, khoá ký KHÔNG đổi.

## 1. Đã làm
**Tách phần dùng chung khỏi file AI (chỉ di chuyển)**: `UserData.kt` (UserPlaylists, TagFix, Lyrics.load, FolderMeta ← AiMeta, LegacyCleanup), `LibIndex.kt` (← AiIndex), `DialogUi.kt` (DialogFrame, Btn, errText), `QuickHub.kt` (Tìm nhanh + Playlist đã lưu).

**WebDAV gỡ hẳn**: `Remote.kt` (davUrl, propfind, walkDav, basic, reader/URI `dav://`, test), `Library.kt`, `SourcesPage.kt`, `Models.kt`, `FolderBrowser.kt`, chuỗi Lang. Nguồn WebDAV đã lưu được GIỮ NGUYÊN trong kho (không xoá, không hiện, không quét) và có dòng thông báo ở trang Nguồn.

**Auto Find Lyrics gỡ**: `LyricsSearch` (LRCLIB) và trang tìm lời. Giữ: đọc `.lrc/.txt`/tag nhúng, đọc lời người dùng đã lưu từ trước (`UserLyrics`, chỉ đọc), `LyricsText`, màn "Thông tin & lời". Hộp thoại còn lại đổi tên "Ảnh bìa" (tìm ảnh bìa giữ nguyên).

**AI Assistant gỡ**: xoá `Ai`, `AiTasks`, `AiHub`, `AiContext`, `AiExtras` (gồm màn hình chờ AI và Buổi thử dàn), `AiFeatures` + `AiFeaturesTests`, AI DJ, đồng ý chia sẻ dữ liệu, khoá API 5 nhà cung cấp. Điểm vào "✨ AI"/"Trợ lý AI"/thẻ AI trong Cài đặt/phím mic AI được bỏ hoặc đổi thành "🔎 Tìm nhanh" (giữ nhập bằng giọng nói + điện thoại cho TV). Lần chạy đầu `LegacyCleanup` xoá các SharedPreferences `ai`, `aidj`, `ai_consent`, `aisaver` (có khoá API đã mã hoá). KHÔNG đụng `aimeta` (tên thư mục đã duyệt), playlist, sửa tag, lời đã lưu.
Dọn ~57 dòng dịch chuỗi AI/WebDAV trong `LangExtra`/`LogLang`/`Lang`.

## 2. Dependency
Bỏ được: **0** (không có SDK AI/Retrofit/serialization; OkHttp, org.json còn dùng cho UPnP, Drive, OneDrive, Updater, ảnh bìa). Giữ: okhttp, smbj (+BouncyCastle), commons-net, zxing (QR đăng nhập đám mây + nhập bằng điện thoại), tvprovider, Compose, media3. `RECORD_AUDIO` GIỮ vì Tìm nhanh bằng giọng nói còn dùng `Voice`.

## 3. Đo được (cùng điều kiện: `assembleRelease` + `bundleRelease` không ký, `--offline`, trước = `main` 3.5.5 build trong worktree riêng)
| Chỉ số | Trước | Sau | Chênh |
|---|---:|---:|---:|
| APK (không ký) | 17.620.069 B | 17.464.363 B | −155.706 B (−0,88%) |
| AAB | 17.322.947 B | 17.167.191 B | −155.756 B (−0,90%) |
| DEX chưa nén | 53.559.816 B | 53.106.224 B | −453.592 B (−0,85%) |
| DEX nén trong APK | 15.538.961 B | 15.382.788 B | −156.173 B |
| `res/` + `resources.arsc` | 765.774 B | 765.774 B | 0 |
| Native `lib/` | 0 | 0 | 0 |
| Số module / dependency khai báo | 1 / 13 | 1 / 13 | 0 |
Chưa đo: dung lượng cài thực tế, dung lượng tải theo thiết bị, startup, RAM idle/phát (không có thiết bị đo; không đưa số ước lượng).

## 4. Kiểm thử
- `./gradlew :app:testDebugUnitTest :app:assembleDebug`: BUILD SUCCESSFUL. `sh run_core_tests.sh`: passed=10414 failed=0 (trước 10424; −10 là đúng 10 kiểm tra của `AiFeaturesTests` đã xoá).
- Smoke test trên emulator Android (AVD API 37, màn hình ngang): cài bản debug, mở app, thư viện hiện và quét 10.038 bài bộ nhớ máy, không có crash/FATAL trong logcat của tiến trình app. Emulator chậm nên hộp thoại hệ thống "Process system isn't responding" xuất hiện (của hệ thống/launcher, không phải app). Chưa thao tác đủ để xác nhận giao diện Tìm nhanh/Nguồn bằng mắt.

## 5. CHƯA kiểm chứng (không được coi là đạt)
USB, SMB, FTP, Google Drive, UPnP/DLNA, Cast, Playlist/Favorites/Recent, Sleep Timer, chọn đầu ra, phục hồi mất kết nối, tốc độ quét NAS/USB — không chạy trên thiết bị/NAS thật. Thuật toán quét và audio engine không bị sửa, nhưng chưa có bằng chứng thực nghiệm sau thay đổi. Migration nguồn WebDAV/`LegacyCleanup` không có test tự động (cần Android Context). Tìm nhanh bằng giọng nói/điện thoại trên TV chưa thử. Hàng đợi/playlist đã lưu chứa bài `dav://` sẽ báo lỗi khi phát (không crash theo thiết kế, chưa thử). Cache `src_<id>.json` của nguồn WebDAV cũ còn nằm trên đĩa (không dùng).

## 6. Giới hạn & đề xuất
- Mức giảm 0,9% là thực tế; ba tính năng nhỏ so với toàn app.
- Thu gọn đáng kể chỉ có khi bật R8 + resource shrinking (hiện tắt; DEX 53 MB do `material-icons-extended`). Rủi ro với ExoPlayer/smbj/commons-net/reflection → làm riêng, cần kiểm thử thiết bị.
- Docs người dùng (README, USER_GUIDE, CHANGELOG, THIRD_PARTY_LICENSES) chưa viết lại; `ScanSafetyTests`/`SmbPersistTests` còn dùng chuỗi `"dav"` ở các hàm thuần (vẫn đạt).
