# GRAPE2Play — Tình trạng phát hành

Bản Stable mới nhất (Latest): **v3.8.5** (versionCode 148). Bản thử nghiệm (Pre-release, `Updater` không tự đề xuất): xem [GitHub Releases](https://github.com/PhungP/GRAPE2Play/releases). Các số SHA-256 và nhánh phát hành của từng bản nằm ở trang Release tương ứng; dòng trước đây ghi v3.8.0 (versionCode 143) đã lỗi thời.

`Updater` đọc tag của release "latest" trên GitHub (bỏ tiền tố `v`/`V`), so từng số với `versionName` đang chạy (`Versions.isNewer`) và cần đúng **một** tệp `.apk` đính kèm; không có số phiên bản nào được ghi cứng trong mã. Tag, `versionName` và nội dung `RELEASE_NOTES.md` phải khớp nhau mỗi lần phát hành.

## Mức kiểm chứng (3.3.0, chưa cập nhật cho 3.4–3.5; FTP/FTPS: xem `docs/FTP_NAS_TEST_CHECKLIST.md`)
- Đạt: test lõi 10416 pass / 0 fail; build release ký thành công; chứng chỉ khớp.
- Chưa có: kiểm tra trên thiết bị thật (`docs/REAL_DEVICE_TEST_PLAN.md`, tối thiểu A1–A4, B1–B3, G1 trước khi gọi là Stable); Drive công khai với thư mục thật. Chi tiết: `TEST_REPORT.md`.

## Quy trình phát hành (chủ dự án chạy; mật khẩu chỉ gõ tại máy, không ghi vào repo/log/lệnh)
1. Nâng `versionCode`/`versionName` trong `app/build.gradle.kts`; cập nhật `RELEASE_NOTES.md` (mới ở trên), `CHANGELOG.md` (mới ở dưới), `TEST_REPORT.md`, tệp này.
2. `./run_core_tests.sh` phải `failed=0`.
3. `build/release_local.sh` (thư mục `build/` bị .gitignore; script đặt `GRAPE_KEYSTORE`, `GRAPE_KEY_ALIAS`, đọc mật khẩu bằng `read -s`, chạy `gradle clean :app:testDebugUnitTest :app:assembleRelease`, `apksigner verify`, so SHA-256 chứng chỉ). Phải thấy `CERT MATCH`.
4. Kiểm cài đè giữ dữ liệu: `scripts/verify_ota.sh <apk bản cũ> <apk mới>` phải thoát 0.
5. Commit → push `main` → `git tag -a vX.Y.Z` + push tag → `gh release create --draft --verify-tag --notes-file` (ghi chú = mục đầu `RELEASE_NOTES.md` tới dòng `---` đầu tiên). Ghi chú song ngữ: mục đầu có phần tiếng Việt, một dòng `<!-- EN -->`, rồi phần English — cửa sổ cập nhật chọn phần theo ngôn ngữ giao diện (`ReleaseNotes.java`); bản chỉ tiếng Việt vẫn hiện được → `gh release upload --clobber` → `gh release edit --draft=false --latest` → tải lại và so SHA-256.

Bản Stable không dùng `--prerelease`; bản thử nghiệm dùng `--prerelease` (Updater chỉ đọc release "latest" nên không tự đề xuất bản đó). Không commit `.apk`/keystore. Không đổi applicationId hay khoá ký.

## Kiểm tra tự động đã chạy (tại thời điểm soạn)
Xem mục "Kết quả" trong `docs/CHECKPOINT_phase1-4_2026-11-27.md`. Release không ký: `app-release-unsigned.apk` (≈17 MB, 3 dex, không có thư viện native; `apksigner verify` báo không ký — đúng mong đợi).

## Cấu hình/Rủi ro đã biết (không chặn nhưng cần biết)
- **R8/ProGuard tắt** (`isMinifyEnabled=false`, không có tệp rules): APK lớn (≈17 MB; dex ≈ 52 MB giải nén) vì kèm BouncyCastle (qua smbj). Bật R8 là thay đổi rủi ro cao (phản chiếu của smbj/okhttp/Compose) và không thể kiểm trên thiết bị lúc này → để cho bản sau, có thử nghiệm.
- `CastClient` dùng TrustManager chấp nhận mọi chứng chỉ khi nối thiết bị Cast trong LAN (cổng 8009 dùng chứng chỉ tự ký theo giao thức Cast). Chỉ dùng trong mạng nội bộ; nếu cần thắt chặt phải ghim chứng chỉ thiết bị.
- `usesCleartextTraffic=true` (NAS WebDAV/UPnP qua HTTP trong LAN); `CoverProvider`/`LibraryProvider` exported (launcher TV đọc; LibraryProvider chỉ trả tên album/nghệ sĩ/ảnh bìa ≤256 px, không đường dẫn).
- Lint (`lintDebug`): còn 149 lỗi, **đều đã có ở 3.0.5 và không phải lỗi chạy**: ~137 `UnsafeOptInUsageError` (media3 `@UnstableApi`, mã vẫn biên dịch/chạy đúng) và RestrictedApi (tvprovider, `dispatchKeyEvent`) là dương tính giả/đã biết. Không sửa hàng loạt trong đợt này để tránh rủi ro.
- Hạ cấp về bản cũ không được hỗ trợ (bí mật đã mã hoá bằng Keystore).

## Kiểm tra đồng bộ cuối mỗi lần phát hành
Trước khi coi một bản là xong, đối chiếu cả năm chỗ cùng một số phiên bản:
1. `versionName` và `versionCode` trong `app/build.gradle.kts`.
2. Git tag `vX.Y.Z` (đã push) trỏ đúng commit phát hành.
3. GitHub Release: tên, Stable/Pre-release (chỉ Stable gắn `--latest`), đúng **một** tệp `.apk`, SHA-256 khớp tệp đã tải lại.
4. `RELEASE_NOTES.md` (mục mới nhất, song ngữ) và `CHANGELOG.md` (mục tóm tắt cùng phiên bản).
5. `README.md` (dòng "Bản ổn định mới nhất") và tệp này (dòng "Bản Stable mới nhất").
