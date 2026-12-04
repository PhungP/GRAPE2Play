# GRAPE2Play 3.1.3 — Ghi chú phát hành

Sửa "ổ USB ảo": ổ USB đã rút ra vẫn hiện trong thư viện và bấm vào không phát được. Ứng dụng dùng cùng applicationId `com.grape.play` và cùng khoá ký với 3.1.2.

## Ổ USB / thẻ nhớ
- Bài nằm trên ổ ngoài (USB, thẻ nhớ) mà ổ đó **không còn mặt** thì không hiện trong thư viện nữa (trước đây app giữ lại và vẫn hiện thành thư mục "USB …" không phát được).
- Bài của ổ đã rút vẫn **được giữ trong cache**: cắm lại ổ là hiện lại ngay, không mất dữ liệu. Bộ nhớ trong, NAS, DLNA, đám mây luôn hiện.
- App nay nghe sự kiện cắm/rút ổ khi đang chạy: cắm → quét lại bộ nhớ; rút → ẩn bài của ổ đó sau khoảng 1,5 giây.
- Ngày thêm bài vẫn tính trên toàn bộ bài đã biết, kể cả ổ đang rút, nên cắm lại không bị coi là bài mới.

## Mức kiểm chứng
- Unit test lõi `passed=10308 failed=0` và build.
- **Chưa thử rút/cắm USB thật** và chưa chạy trên TV; trên một số Android TV (như Android 8) sự kiện rút ổ có thể không tới app, khi đó bài chỉ được ẩn ở lần mở app hoặc quét tiếp theo. Logic ẩn bài ổ vắng mặt chưa có test riêng.
- Các hạng mục phần cứng vẫn **chưa được kiểm trên thiết bị thật**.
- Cài đè từ 3.1.2 giữ nguyên dữ liệu (không đổi định dạng tệp).

---
