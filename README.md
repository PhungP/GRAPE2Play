# GRAPE2Play

Trình phát nhạc chất lượng cao cho Android (TV, điện thoại, máy tính bảng), tên cũ GRAPEPlay. Phát FLAC/DSD và các định dạng thông dụng từ bộ nhớ máy, USB, SMB, WebDAV, UPnP/DLNA, Google Drive, OneDrive và link Google Drive công khai; xuất tới loa mạng qua UPnP/Cast. Bản ổn định mới nhất: **3.8.5** (`versionCode 148`), package `com.grape.play`, `minSdk 26` (Android 8.0).

**Hướng dẫn sử dụng / User guide:** [Tiếng Việt](docs/USER_GUIDE.vi.md) · [English](docs/USER_GUIDE.en.md)

## Hình ảnh / Screenshots

**Điện thoại / Phone**

| Thư viện · Library | Đang phát · Now Playing | Đầu ra âm thanh · Audio output |
|---|---|---|
| <img src="docs/images/phone_albums.jpg" width="250" alt="Lưới album trên điện thoại"> | <img src="docs/images/phone_now.jpg" width="250" alt="Màn Đang phát trên điện thoại"> | <img src="docs/images/phone_output.jpg" width="250" alt="Trang Đầu ra âm thanh trên điện thoại"> |

**Android TV**

Thư viện · Library

<img src="docs/images/tv_albums.jpg" width="800" alt="Lưới album trên TV">

Đang phát · Now Playing

<img src="docs/images/tv_now.jpg" width="800" alt="Màn Đang phát trên TV">

Cài đặt · Settings

<img src="docs/images/tv_settings.jpg" width="800" alt="Trang Cài đặt trên TV">

*Ảnh chụp trên máy ảo với thư viện demo (tên và bìa album tự tạo). Screenshots taken on emulators with a made-up demo library.*

## Thông tin thêm / More

- Các bản phát hành (kể cả bản thử nghiệm Pre-release): [GitHub Releases](https://github.com/PhungP/GRAPE2Play/releases)
- Thay đổi từng bản: [CHANGELOG.md](CHANGELOG.md) (tóm tắt) · [RELEASE_NOTES.md](RELEASE_NOTES.md) (chi tiết)
- Nhật ký phát triển cũ (0.2.x → 2.9.6): [docs/DEV_LOG_0.2_to_2.9.6.md](docs/DEV_LOG_0.2_to_2.9.6.md)
- Kết quả kiểm thử và phần chưa kiểm chứng: [TEST_REPORT.md](TEST_REPORT.md)
- Tình trạng phát hành: [docs/RELEASE_READINESS.md](docs/RELEASE_READINESS.md)
- Trạng thái dự án và ràng buộc kiến trúc: [docs/CHECKPOINT_3.3.1_2026-12-12.md](docs/CHECKPOINT_3.3.1_2026-12-12.md)

**Build:** mở thư mục bằng Android Studio → Sync → Run / Build APK, hoặc chạy test lõi bằng `./run_core_tests.sh`. Bản phát hành được ký bằng khoá riêng của chủ dự án qua biến môi trường (xem `docs/RELEASE_READINESS.md`).
