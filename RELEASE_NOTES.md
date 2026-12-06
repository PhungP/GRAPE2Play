# GRAPE2Play 3.1.4 — Ghi chú phát hành

Ảnh bìa riêng cho từng nguồn trong thư viện, và thêm nhật ký chẩn đoán cho lỗi "bấm vào nguồn (ví dụ WiiM) không mở ra thư mục con". Ứng dụng dùng cùng applicationId `com.grape.play` và cùng khoá ký với 3.1.3.

## Ảnh bìa nguồn (Thư viện ▸ Thư mục ▸ Tất cả ổ & nguồn)
- NAS / DLNA / SMB / WebDAV hiện **biểu tượng máy chủ**.
- Google Drive hiện **logo Google Drive**; OneDrive hiện **logo OneDrive** (logo gốc, lấy từ Wikimedia Commons; là nhãn hiệu của Google và Microsoft, chỉ dùng để nhận diện nguồn đã kết nối — ghi trong THIRD_PARTY_LICENSES.md).
- Ổ cục bộ và USB giữ kiểu cũ. Thư mục bên trong một nguồn vẫn dùng ảnh bìa của bài đầu tiên.

## Nhật ký chẩn đoán thư mục
- Khi đường dẫn thư mục đang mở không còn khớp thư mục nào (tiêu đề nói một đằng, lưới hiện một nẻo), app lùi về cấp tra được và ghi vào **Nhật ký lỗi** một dòng `W/Folder`: thư mục nào không mở được, ở cấp mấy và các thư mục con thực có.
- Đây là bản **chẩn đoán**: chưa xác định được nguyên nhân gốc của lỗi mở thư mục nguồn WiiM; dòng log sẽ cho biết tên thật bên trong. Nếu gặp lại, mở Cài đặt ▸ Nhật ký lỗi và gửi dòng `W/Folder`.

## Mức kiểm chứng
- Unit test lõi `passed=10308 failed=0` và build.
- **Chưa xem ô nguồn mới trên TV/điện thoại thật** (logo có thể cần chỉnh kích thước); lỗi WiiM **chưa tái hiện** nên chưa được sửa, chỉ có log bổ sung.
- Các hạng mục phần cứng vẫn **chưa được kiểm trên thiết bị thật**.
- Cài đè từ 3.1.3 giữ nguyên dữ liệu (không đổi định dạng tệp).

---
