# GRAPE2Play — Thử nghiệm cộng đồng: USB độc quyền P2.2 (3.9.1-usb)

Đây là **bản thử nghiệm**, không phải bản ổn định. Tính năng **tắt sẵn**, mặc định app vẫn phát bằng AudioTrack như trước.

## Nó là gì
App ghi âm thanh trực tiếp tới USB DAC (usbfs, bỏ qua AudioTrack) cho nhạc thật 16/24-bit ở 44,1/48/96 kHz. **Chỉ DAC có VID:PID 06cb:1594** (Synaptics CX31993). DAC khác, định dạng khác, EQ bật, Android TV: tự dùng AudioTrack.

## Không phải
- Không phải bit-perfect: có gain mềm, mức nghe cố định trong -50…-20 dB (mặc định -40 dB mỗi phiên).
- Chưa "Hardware Verified". Chưa thử trên nhiều máy/DAC. Chưa chạy dài hơn vài chục phút liên tục trên nhiều thiết bị.
- Máy có thể **nóng hơn bình thường** (luồng USB chạy liên tục): nếu nóng, tắt tính năng.

## An toàn tai nghe
Âm lượng hệ thống **không** tác dụng lên đường này và DAC không có núm âm lượng. **Bỏ tai nghe ra khỏi tai** khi bật lần đầu và khi đổi bài đầu tiên.

## Cách bật
1. Android 12 trở lên, cắm DAC, đặt đầu ra ưu tiên của app là USB DAC, EQ phẳng.
2. Vào mục USB, bật "P2.2" và cấp quyền USB khi được hỏi. Phát một bài 16/24-bit.
3. Phím âm lượng chỉnh mức nghe 2 dB mỗi nấc (cả khi tắt màn hình/chạy nền); âm lượng nhạc hệ thống được giữ nguyên mức cũ trong lúc chạy.
4. Tắt "P2.2" để quay về AudioTrack bất cứ lúc nào.

## Chế độ 0 dB (bit-perfect phía app) — nút riêng, có cảnh báo
- Chỉ hiện khi P2.2 đang bật. Bấm nút sẽ hiện hộp cảnh báo âm lượng; nút BẬT chỉ bấm được sau 4 giây.
- Ở chế độ này gain = 1,0: sau fade-in 50 ms, dữ liệu gửi tới DAC giống từng bit với dữ liệu app nhận (có test tự động trên máy tính; log có bộ đếm nguyênVẹn/quaGain). Fade vẫn dùng khi bắt đầu, tua, tạm dừng.
- **Rất to**: lớn hơn mức mặc định -40 dB tới 40 dB. **Bỏ tai nghe ra khỏi tai**, thử bằng loa nhỏ hoặc ampli có núm chỉnh âm lượng.
- Không có chỉnh âm lượng: phím giảm thoát ngay về -40 dB, phím tăng không có tác dụng. Chế độ tự tắt khi khởi động lại app, tắt P2.2, rút DAC, hoặc tự lùi về AudioTrack.
- **Chưa Hardware Verified**: chưa ai đo bit-exact tại DAC; phần giải mã phía trước app chưa được kiểm chứng.

## Tự lùi về AudioTrack
Nếu luồng USB khựng lặp lại (≥ 3 lần khựng hoặc ≥ 5 đợt underrun trong 10 phút) app tự đóng phiên, trả DAC về hệ thống và phát tiếp bằng AudioTrack. Log ghi dòng "TỰ LÙI về AudioTrack".

## Báo lỗi
Bấm GỬI LOG S3, gửi file log kèm: giờ xảy ra, mô tả, mẫu điện thoại và DAC (nếu bạn muốn chia sẻ), có nóng máy không. **Không** đăng log công khai nếu bạn không muốn lộ thông tin thiết bị.

## Đã biết (xem `USB_EXCLUSIVE_FEASIBILITY_ANDROID12.md`, `V39X_STAGE2_DESIGN.md`)
- Chưa kiểm chứng: UPnP/Cast/WiiM cùng lúc, máy/DAC thứ hai, 192/384 kHz, 32-bit, EQ trong đường độc quyền.
- Khi rút DAC giữa phiên: phiên đóng sạch; âm lượng hệ thống được giữ nguyên (đang cần thêm xác nhận trên máy thật).
- Tua một đoạn dài trong file lớn có thể mất vài giây (độ trễ nguồn/bộ giải mã).
