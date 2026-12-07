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
