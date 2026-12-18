# USB Bit-perfect (Android) — Hướng dẫn kiểm chứng phần cứng cho cộng đồng

Áp dụng cho chế độ **Android USB Bit-perfect** (Stage 2, từ GRAPE2Play 3.8.x có tính năng này). Đây KHÔNG phải USB Exclusive: âm thanh vẫn đi qua AudioTrack của Android; app chỉ xin Android dùng mixer BIT_PERFECT.
Phần mềm đã tự kiểm (xem `docs/USB_STAGE2_REPORT.md`); phần cần bạn là **chạy trên điện thoại Android 14+ và USB DAC thật**. Chưa ai làm bước này, nên mọi thiết bị đều đang ở trạng thái **Hardware: NOT VERIFIED**.

## 1. Chuẩn bị
- Điện thoại/máy bảng **Android 14 trở lên** (Cài đặt ▸ Giới thiệu ▸ phiên bản Android). TV Android 12 (như Mibox 4) không có tính năng này.
- USB DAC (ghi rõ hãng/model) + cáp OTG/USB-C chất lượng tốt. DAC nguồn bus cần điện thoại đủ pin; DAC có nguồn rời thì cắm nguồn.
- Âm lượng DAC/ampli để thấp trước khi thử; không dùng chế độ DoP/DSD trong bài kiểm này.
- Cài bản APK có chế độ này; tắt EQ/ReplayGain của app khác; tắt hiệu ứng âm thanh của hãng (Dolby, "Âm thanh hi-fi" của ROM…).

## 2. Các bước
1. Cắm DAC. Trong GRAPE2Play: **Đầu ra** ▸ chọn đúng DAC USB (không để "Mặc định hệ thống" nếu Android chưa định tuyến tới DAC).
2. Mở mục **ANDROID USB BIT-PERFECT**. Nếu không thấy mục này: Android < 14, hoặc thiết bị/HAL không công bố BIT_PERFECT → vẫn xuất **Chẩn đoán USB Audio** (bước 6) rồi dừng; đó cũng là kết quả hữu ích.
3. Bật công tắc. Phát file thử (mục 3). Ghi lại trạng thái hiện trên màn hình: *Accepted (Android báo)* / *Format Compatible* / *Not Verified*.
4. Quan sát DAC: màn hình/đèn báo tần số và độ sâu bit (nhiều DAC có). Ghi lại đúng chữ DAC hiển thị.
5. Làm các thử nghiệm ở mục 4–7.
6. Xuất báo cáo: **Đầu ra ▸ CHẨN ĐOÁN USB AUDIO ▸ TXT / JSON** (làm khi đang phát file thử, DAC đang cắm). Đính kèm vào báo cáo (mục 9).

## 3. File thử nghiệm
Dùng tín hiệu tổng hợp để ai cũng tự tạo được (cần `sox`; không ràng buộc bản quyền). Đặt tên rõ độ sâu/tần số:
```bash
sox -n -b 16 -r 44100  t_16_44.wav  synth 20 sine 1000 gain -6
sox -n -b 24 -r 96000  t_24_96.wav  synth 20 sine 1000 gain -6
sox -n -b 24 -r 192000 t_24_192.wav synth 20 sine 1000 gain -6
sox -n -b 16 -r 48000  t_16_48.wav  synth 20 sine 1000 gain -6
```
(Mỗi lệnh một dòng; bản FLAC cùng thông số cũng nên thử.) Lưu ý: với **Hi-res tắt**, app đưa PCM 24-bit về 16-bit (Media3 1.3.1); thử cả hai: Hi-res tắt (mặc định) và Hi-res bật (PCM float). Mục "Định dạng AudioTrack hiện tại" trong màn hình cho biết app thực sự xin định dạng nào, và có "giữ nguyên mẫu" hay không.

## 4. Đổi tần số
Phát lần lượt `t_16_44` → `t_16_48` → `t_24_96` → `t_24_192` (cùng một hàng đợi, bấm Tiếp). Với mỗi bài ghi: DAC hiển thị gì, trạng thái app, có tiếng bật/tắt/ngắt không. Kết quả mong đợi: yêu cầu được gửi lại cho từng định dạng mới; định dạng không được thiết bị công bố → app nói "Format Incompatible" và Android dùng mixer thường (không báo bit-perfect).

## 5. Pause / Resume / Seek
Pause 10 giây rồi Resume; tua đầu/giữa/cuối bài; Tiếp/Trước. Mong đợi: không crash, không mất kết nối DAC, trạng thái không đổi sang thứ khác ngoài định dạng của bài.

## 6. Rút và cắm lại DAC
Rút DAC khi đang phát (app tạm dừng và báo, **không** tự chuyển sang loa); cắm lại, chọn lại DAC nếu cần, bấm phát. Mong đợi: yêu cầu BIT_PERFECT được gửi lại (xem mục "Requested/Accepted"). Thử thêm: khoá màn hình 2 phút rồi mở; tắt/bật Bluetooth khi đang phát.

## 7. EQ/DSP bypass
Bật chế độ rồi mở **Cài đặt ▸ Âm thanh ▸ EQ**: phải có banner "Android USB Bit-perfect đang bật: EQ bị bỏ qua". Bật EQ, tăng một băng +6 dB, phát: **không được nghe thay đổi** (nếu nghe thay đổi → lỗi, báo ngay). Tắt chế độ: EQ phải hoạt động lại như cũ.

## 8. Tiêu chí xác nhận (mức bằng chứng)
| Mức | Điều kiện | Được gọi là |
|---|---|---|
| L0 | Mặc định | Not Verified |
| L1 | App: Accepted (Android báo đã áp dụng BIT_PERFECT) | "Android báo chấp nhận" — **chưa** là bit-perfect |
| L2 | L1 + DAC hiển thị đúng tần số/độ sâu của file, tất cả bài mục 3 | "Khớp định dạng theo DAC" — vẫn **chưa** chứng minh dữ liệu |
| L3 | L1 + bắt tín hiệu số ra của DAC (S/PDIF/AES hoặc phân tích USB) và **so sánh từng mẫu** với file gốc (căn thời gian, bỏ phần im lặng đầu/cuối): trùng 100% | **Bit-perfect đã kiểm chứng (Hardware Verified)** cho đúng tổ hợp thiết bị+định dạng đó |
Chỉ L3 mới được ghi "Hardware Verified". Đo analog (ghi âm đầu ra) chỉ chứng minh không có DSP lớn, **không** chứng minh bit-perfect. Kết quả cho 16/44.1 không đại diện cho 24/96 hay 24/192: mỗi định dạng ghi riêng.

## 9. Mẫu báo cáo (sao chép, điền, gửi kèm 2 file chẩn đoán)
```
Thiết bị Android: (hãng/model) · Android: (số) · Phiên bản GRAPE2Play:
USB DAC: (hãng/model) · Cáp/OTG: · Nguồn DAC: bus / rời
Hi-res trong app: tắt / bật
Mục Android USB Bit-perfect có hiện không: có / không
Trạng thái app (chép nguyên chữ): 
Định dạng BIT_PERFECT Android công bố (từ chẩn đoán):

Kết quả theo file (DAC hiển thị gì | app báo gì | nghe có lỗi gì):
  16/44.1:
  16/48:
  24/96:
  24/192:
Đổi tần số (có tiếng bật/ngắt?):
Pause/Resume/Seek:
Rút/cắm DAC (app tạm dừng? yêu cầu gửi lại?):
EQ bypass (nghe thay đổi khi bật EQ ở chế độ này? có / không):
Mức bằng chứng đạt được: L0 / L1 / L2 / L3  (nếu L3: mô tả cách bắt và so sánh)
Vấn đề khác:
Đã đính kèm: chẩn đoán TXT / JSON
```
**Quyền riêng tư:** báo cáo chẩn đoán chứa hãng/model máy, phiên bản Android, tên và VID:PID của DAC; không có số seri, địa chỉ thiết bị, địa chỉ mạng hay đường dẫn file. Hãy xem lại trước khi gửi.
