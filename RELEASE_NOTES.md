# GRAPE2Play 3.1.6 — Ghi chú phát hành

Bản này thêm Google Drive "Được chia sẻ với tôi" / shortcut, ô ổ lưu trữ có biểu tượng riêng (TV / USB / thẻ nhớ) và **số đo quét thư viện** để cộng đồng giúp kiểm tra. Cùng applicationId `com.grape.play` và cùng khoá ký với 3.1.5.

**Bản này là bản để thử và góp ý: phần lớn thay đổi CHƯA được kiểm trên thiết bị thật (xem "Mức kiểm chứng").** Mong bạn thử và báo lại — cách báo ở cuối.

## Google Drive: thư mục được chia sẻ
- Khi chọn thư mục chứa nhạc, ngoài "Drive của tôi" có thêm **"Được chia sẻ với tôi"** (thư mục người khác chia sẻ, **không cần thêm shortcut vào Drive của tôi**) và **"Ổ đĩa dùng chung"** (Google Workspace).
- **Shortcut** (cả thư mục lẫn file nhạc) được phân giải sang đích thật; shortcut hỏng (mất đích/mất quyền) được bỏ qua; có chống vòng lặp và loại file trùng.
- Lỗi rõ hơn: thiếu quyền/chủ sở hữu thu hồi chia sẻ, không tìm thấy, giới hạn tốc độ (tự thử lại).
- Cache Drive nay so cả dung lượng và ngày sửa: file đổi nội dung được đọc lại thẻ; cache cũ vẫn dùng được.
- Không đổi scope (vẫn chỉ đọc, `drive.readonly`) và không tải cả kho nhạc về máy.

## Ổ lưu trữ ở thư mục gốc Thư viện
- Ô "Bộ nhớ TV / máy", USB, thẻ nhớ có **biểu tượng riêng** (TV hoặc điện thoại / USB / thẻ SD / ổ ngoài), kèm dung lượng còn trống và trạng thái đang quét.
- Loại ổ lấy từ hệ thống (`StorageManager`), không đoán theo tên thư mục. Android không công khai loại USB hay thẻ SD, nên khi không chắc, app dùng biểu tượng **ổ ngoài** trung tính thay vì đoán. Nhãn "USB …" của ổ chưa nhận diện được giữ như cũ; thẻ nhớ/ổ ngoài đổi nhãn thành "Thẻ nhớ …"/"Ổ ngoài …" (đường dẫn đang mở trước đó có thể về lại gốc một lần).

## Quét thư viện: số đo và điều chỉnh nhỏ
- Mỗi lần quét bộ nhớ TV/USB ghi **một dòng `ScanMetrics`** trong Cài đặt ▸ Nhật ký lỗi (thời gian từng giai đoạn, số file mới/đổi/không đổi, bộ nhớ đỉnh…; không có tên file hay đường dẫn).
- Điều chỉnh nhỏ, **chưa đo lợi ích trên thiết bị thật**: không ghi lại file cache khi kết quả quét y hệt cache cũ; kiểm tra đuôi file trước khi truy vấn thuộc tính; đọc header FLAC/DSD với bộ đệm 64 KB. Không đổi cơ chế bảo vệ dữ liệu khi quét lỗi, không đổi audio engine.

## Mức kiểm chứng (nói thẳng)
- Unit test lõi `passed=10352 failed=0` (thêm 44 test: logic Drive, phân loại ổ, quy tắc ghi cache, số đo). Build thành công.
- Trên **emulator điện thoại** (không phải TV, không phải USB): app chạy, ô "Bộ nhớ máy" hiện đúng biểu tượng, quét 10.038 bài hoàn tất và ghi dòng `ScanMetrics`; riêng giai đoạn duyệt thư mục chiếm ~97% thời gian trong lần đo đó (đo trên bộ nhớ emulator, **không đại diện cho USB/TV**).
- **CHƯA thử trên thiết bị thật:** Drive "Được chia sẻ với tôi"/shortcut/Ổ đĩa dùng chung (cần tài khoản thật), biểu tượng đúng với USB và thẻ SD thật, cắm/rút ổ, remote D-Pad trên TV, tốc độ quét USB. **Không tuyên bố quét nhanh hơn.**
- Cài đè từ 3.1.5 giữ nguồn và cài đặt (không đổi định dạng tệp dữ liệu).

## Nhờ cộng đồng giúp
- Gắn USB/thẻ nhớ, quét thư viện rồi gửi dòng `ScanMetrics` (Cài đặt ▸ Nhật ký lỗi), kèm: loại thiết bị, USB 2.0/3.x, hệ file (FAT32/exFAT/NTFS), số file nhạc, định dạng.
- Báo icon sai loại ổ (USB hiện thẻ nhớ hoặc ngược lại) kèm tên thiết bị.
- Thử "Được chia sẻ với tôi" / shortcut Drive và báo kết quả.
- Báo lỗi tại: https://github.com/PhungP/GRAPE2Play/issues

---

# GRAPE2Play 3.1.5 — Ghi chú phát hành

Thêm tuỳ chọn dùng **Client ID Google riêng** cho Google Drive. Ứng dụng dùng cùng applicationId `com.grape.play` và cùng khoá ký với 3.1.4.

## Google Drive: giới hạn và tuỳ chọn Client ID riêng
- Google Drive trong bản phát hành dùng một OAuth client chung của nhà phát triển, **chưa được Google xác minh**: người dùng thấy cảnh báo "ứng dụng chưa được xác minh" (bấm Nâng cao ▸ Tiếp tục) và Google chỉ cho **khoảng 100 tài khoản đầu tiên** cấp quyền, trong toàn bộ vòng đời của client. Hết hạn mức thì người mới không đăng nhập được Drive; người đã đăng nhập vẫn dùng bình thường.
- Mới: ở bước đăng nhập Google Drive có mục **"Nâng cao: dùng Client ID Google riêng"**. Tạo OAuth client loại "Desktop app" trong dự án Google Cloud của bạn (bật Google Drive API), dán Client ID và Client Secret rồi lưu; các lần đăng nhập mới dùng client này nên không phụ thuộc hạn mức chung. Client Secret được mã hoá bằng Keystore của thiết bị.
- Nguồn Drive đã thêm trước đó **không bị ảnh hưởng**: vẫn làm mới token bằng client cũ, không phải đăng nhập lại.
- Các nguồn khác (bộ nhớ máy, USB, NAS/DLNA/SMB/WebDAV, OneDrive) không bị giới hạn này.

## Mức kiểm chứng
- Unit test lõi `passed=10308 failed=0` và build (logic mới là giao diện/lưu cấu hình, không có test đơn vị riêng).
- **Chưa thử đăng nhập Drive bằng Client ID riêng trên thiết bị thật**, và chưa xem hộp "Nâng cao" trên TV/điện thoại.
- Các hạng mục phần cứng vẫn **chưa được kiểm trên thiết bị thật**.
- Cài đè từ 3.1.4 giữ nguyên dữ liệu (không đổi định dạng tệp).

---
