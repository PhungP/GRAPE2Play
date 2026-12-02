# GRAPE2Play 3.1.2 — Ghi chú phát hành

Sửa tab Thư mục của nguồn DLNA/NAS chỉ hiện danh sách Album thay vì thư mục thật. Ứng dụng dùng cùng applicationId `com.grape.play` và cùng khoá ký với 3.1.1.

## Thư mục DLNA/NAS
- Khi quét máy chủ DLNA/NAS, app tìm "cây thư mục thật" ở cấp gốc và cả bên trong từng container gốc (nhiều NAS đặt "Folder" bên trong "Music" cùng các kiểu xem Album/Artist/Genre). Trước đây chỉ tìm ở cấp gốc nên với các NAS này app quét theo kiểu xem Album và tab Thư mục chỉ có "Album › hàng nghìn album".
- Nhận thêm tên "Directories", "Music Folders", tên có chữ "folder" hoặc "thư mục"; bỏ qua kiểu xem Album/Artist/Genre; nếu không có thì ưu tiên container loại thư mục lưu trữ; không có nữa thì quét như cũ.
- Thư mục gốc của cây không còn thêm một tầng tên "Folders" ở đầu.
- **Cần quét lại nguồn NAS** (hộp "Nguồn") để thấy cấu trúc mới; dữ liệu đã quét cũ giữ nguyên cho đến khi quét lại.

## Mức kiểm chứng
- Unit test lõi `passed=10308 failed=0` và build; thêm DV1–DV8 cho logic chọn cây thư mục.
- **Chưa thử với máy chủ DLNA/NAS thật** (nguyên nhân được suy ra từ code, chưa xác nhận trên máy chủ của người dùng); chưa đo hiệu năng trên thiết bị thật; chưa thử D-pad bằng remote thật.
- Các hạng mục phần cứng vẫn **chưa được kiểm trên thiết bị thật**.
- Cài đè từ 3.1.1 giữ nguyên dữ liệu (không đổi định dạng tệp).

---
