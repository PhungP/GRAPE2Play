# Checklist kiểm thử thủ công FTP/FTPS (Synology DS120j) — từ 3.5.1

Trạng thái: **CHƯA XÁC MINH TRÊN NAS THẬT.** Test tự động chỉ dùng máy chủ FTP giả trong JVM (`FakeFtp`), không có TLS (FTPS chưa có test tự động) và không chạy `Library`/giao diện.

Chuẩn bị: bật FTP (và FTPS nếu thử) trên DS120j, tạo cây thư mục lồng nhau, một thư mục lớn (>500 file), một thư mục rỗng, một thư mục không có quyền đọc. Lấy nhật ký ứng dụng (AppLog: dòng "mở thư mục … · …" có số lệnh FTP) để ghi số lệnh; trên DSM có thể bật Nhật ký truyền tập tin của FTP để đếm lệnh.

Ghi mỗi dòng: số lệnh MLSD/LIST, RETR, SIZE, MDTM, số thư mục được truy cập, thời gian, kết quả Đạt/Không.

| # | Tình huống | Kết quả mong muốn | Ghi nhận |
|---|---|---|---|
| 1 | Thêm nguồn NAS (FTP, rồi FTPS) | Vài giây; đúng 1 MLSD/LIST (thư mục gốc); 0 RETR/SIZE/MDTM | |
| 2 | NAS có nhiều thư mục lồng nhau | Chỉ thấy thư mục con cấp 1; không tự duyệt sâu hơn | |
| 3 | Mở một thư mục | 1 MLSD/LIST + đọc thẻ nhạc file trực tiếp; không đụng thư mục con/cha/ngang hàng | |
| 4 | Mở lại thư mục vừa mở | Hiện ngay từ cache, 0 lệnh (trong 6 giờ) | |
| 5 | Đóng hẳn ứng dụng (vuốt tắt / Force stop) rồi mở lại | Không quét gì khi khởi động; thư mục đã mở vẫn còn | |
| 6 | Khởi động lại thiết bị rồi mở app | Như dòng 5 | |
| 7 | Tắt NAS rồi mở ứng dụng, mở thư mục đã cache | Không treo; vẫn hiện dữ liệu cache | |
| 8 | Bật lại NAS, bấm "↻ Làm mới" trong một thư mục | Chỉ 1 thư mục được liệt kê; thư mục khác giữ nguyên | |
| 9 | Thư mục rỗng / không có quyền | Rỗng: hiện "Trống"; không quyền: báo lỗi, giữ dữ liệu cũ, không treo | |
| 10 | "Quét lại" nguồn | Chỉ liệt kê thư mục gốc | |
| 11 | "Làm mới toàn bộ" | Chỉ chạy sau khi xác nhận; ghi số lệnh và thời gian thật | |
| 12 | Bấm "Dừng quét" khi đang làm mới toàn bộ | Dừng trong vài giây; không còn kết nối FTP treo trên NAS | |
| 13 | Xoá nguồn rồi thêm lại | Như dòng 1; không còn dữ liệu cũ | |
| 14 | Phát nhạc FTP trong lúc mở thư mục khác | Nhạc không giật/ngắt | |
| 15 | Android TV: cuộn và focus màn Thư mục | Điều khiển được bằng remote | |
