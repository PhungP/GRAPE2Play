# GRAPE2Play — Thử nghiệm cộng đồng USB Audio (Android-managed USB Bit-perfect)

Đây là **bản thử nghiệm cộng đồng**, không phải bản ổn định. Cảm ơn bạn đã giúp kiểm tra.

## 1. Mục đích

Kiểm tra chế độ **Android USB Bit-perfect** trên máy thật. Chế độ này nhờ chính Android (14+) giữ tín hiệu bit-perfect tới USB DAC thông qua `AudioManager` mixer attributes.

Trạng thái hiện tại:

| Mức | Ý nghĩa | Hiện nay |
|---|---|---|
| Software Verified | Build, lint và test tự động đạt | **Đạt** |
| Android Reported | Android nhận yêu cầu và báo đã áp dụng | Chưa có báo cáo thật |
| Hardware Verified | Dữ liệu tại DAC được chứng minh bit-exact (mức L3, xem `USB_HARDWARE_VALIDATION.md`) | **NOT VERIFIED** |

Ba mức này **không thay thế nhau**. "Android báo đã áp dụng" không có nghĩa là bit-perfect đã được chứng minh. App không bao giờ tự ghi "Hardware Verified".

Những gì bản này **không phải**:
- Không phải Direct USB Exclusive (app không tự điều khiển DAC; âm thanh vẫn đi qua ExoPlayer → AudioTrack → Android).
- Native DSD qua USB chưa được xác minh. DSD cục bộ vẫn chuyển sang PCM như trước.
- Không thay đổi chế độ mặc định. Chế độ mới tắt sẵn, bạn phải tự bật.

## 2. Thiết bị khuyến nghị

- Điện thoại/máy tính bảng **Android 14 (API 34) trở lên**, có cổng USB-C (hoặc OTG). Android dưới 14: mục này ẩn, không thể thử.
- Không dùng Android TV Mibox/hộp TV cho đợt thử này (chưa nằm trong phạm vi).

## 3. Yêu cầu USB DAC

- DAC/dongle USB Audio Class (cắm là chạy, không cần driver riêng).
- Mục **Android USB Bit-perfect** chỉ hiện khi Android thấy DAC công bố hành vi BIT_PERFECT. Nếu mục không hiện, DAC/ROM của bạn có thể không hỗ trợ — hãy xuất Diagnostic (mục 5) và gửi để chúng tôi ghi nhận.
- Lưu ý: bản này chỉ xuất được PCM 16-bit hoặc float. DAC chỉ công bố BIT_PERFECT dạng 24/32-bit số nguyên sẽ báo "định dạng không tương thích" — đó là kết quả hợp lệ, hãy báo lại.

## 4. Cài đặt

1. Tải APK (và `SHA256SUMS.txt`) từ trang Pre-release trên GitHub.
2. Kiểm tra SHA-256 nếu muốn: `shasum -a 256 <tên-file>.apk` rồi so với `SHA256SUMS.txt`.
3. Cho phép cài từ nguồn ngoài Play Store cho trình duyệt/trình quản lý file bạn dùng, rồi mở APK.
4. Bản này dùng cùng tên gói và khoá ký với bản chính thức nên cài đè được, dữ liệu giữ nguyên. Nên sao lưu cài đặt/thư viện trước nếu bạn quan trọng dữ liệu.
5. Pre-release không được đề xuất làm bản cập nhật tự động cho người dùng bản ổn định.

## 5. Mở USB Audio Diagnostic

1. Cắm DAC, mở app.
2. Vào trang **Đầu ra** (Output).
3. Cuộn xuống mục **Chẩn đoán USB Audio** (USB Audio Diagnostic). Mục này luôn có, kể cả khi không có DAC hay Android < 14.
4. Nếu máy/DAC đủ điều kiện, phía trên còn có mục **Android USB Bit-perfect** với công tắc. Bật công tắc để thử.

Khi chế độ này bật, **EQ/preamp/cân bằng bị bỏ qua** (app hiện cảnh báo vàng ở màn Âm thanh). Cấu hình EQ của bạn không bị xoá.

## 6. Xuất báo cáo TXT/JSON

1. Phát bài thử cần kiểm tra (để báo cáo có định dạng nguồn/định dạng yêu cầu).
2. Trang **Đầu ra** ▸ **Chẩn đoán USB Audio** ▸ nhấn **TXT** hoặc **JSON**.
3. Chia sẻ file qua nút chia sẻ của Android (email, chat, lưu vào Drive…). Nên đính kèm **cả hai** nếu được.

Báo cáo gồm bốn mức tách riêng: **Source** (định dạng file), **Requested** (định dạng app xin), **Android Reported** (Android báo), **Hardware Verified** (luôn NOT VERIFIED trừ khi bạn tự có bằng chứng L3). Báo cáo **không** chứa số serial, địa chỉ thiết bị, địa chỉ IP hay đường dẫn file của bạn. Hãy tự kiểm tra file trước khi gửi.

## 7. Các bài kiểm thử

File thử và cách tạo (sox) nằm trong `USB_HARDWARE_VALIDATION.md`. Với mỗi bài, ghi lại: kết quả nghe được, thông tin DAC hiển thị (đèn/màn hình tần số/độ sâu bit nếu có), và xuất Diagnostic **trong lúc đang phát**.

| # | Bài thử | Cần làm | Cần ghi lại |
|---|---|---|---|
| 1 | PCM 16-bit / 44,1 kHz | Bật chế độ, phát file 16/44.1 | Headline trong app; DAC hiển thị bao nhiêu kHz |
| 2 | PCM 24-bit / 96 kHz | Phát file 24/96 | Có báo "định dạng không tương thích" không; nếu Hi-res bật thì DAC hiển thị gì |
| 3 | PCM 24-bit / 192 kHz | Phát file 24/192 | Như trên |
| 4 | PCM 32-bit (nếu DAC hỗ trợ) | Phát file 32-bit | Kết quả và lý do trong báo cáo |
| 5 | Đổi sample rate | Phát lần lượt 44.1 → 96 → 48 → 192 kHz | DAC có đổi tần số theo bài không; có tiếng lụp bụp/ngắt không |
| 6 | Pause / Resume / Seek | Tạm dừng, tiếp tục, tua giữa bài, tua về đầu | Có mất tiếng/lỗi/đổi trạng thái không |
| 7 | Rút DAC khi đang phát | Rút cáp khi đang phát | App có tạm dừng, có bị sập không, âm thanh có tự ra loa máy ngoài ý muốn không |
| 8 | Kết nối lại DAC | Cắm lại, nhấn phát | Chế độ có tự áp dụng lại không; headline sau khi cắm lại |
| 9 | DSP/EQ | Bật EQ ở màn Âm thanh, rồi bật/tắt Bit-perfect | EQ có bị bỏ qua khi Bit-perfect bật; cảnh báo có hiện; tắt Bit-perfect thì EQ có trở lại |

Ở mỗi bài, hãy ghi rõ trạng thái headline: "Android đã nhận yêu cầu (chưa xác minh)", "đã yêu cầu, Android chưa xác nhận", "bị từ chối", "định dạng không tương thích", v.v. Đừng làm tròn thành "bit-perfect".

## 8. Gửi báo cáo và Logcat

Gửi báo cáo bằng cách mở một Issue trên trang GitHub của dự án (hoặc nơi người điều phối chỉ định), đính kèm file TXT/JSON.

Logcat (không bắt buộc nhưng rất có ích khi có lỗi). Bật Gỡ lỗi USB trên điện thoại, nối máy tính (khi đó DAC tạm dùng cổng khác/hub, hoặc dùng adb không dây), rồi:

```bash
adb logcat -d -s GRAPEPlay > grape-logcat.txt
```

Dòng liên quan nằm ở tag `UsbBP`. **Trước khi gửi**, mở file và xoá mọi thứ bạn không muốn công khai (tên máy, địa chỉ mạng, tên người dùng, đường dẫn thư mục cá nhân).

## 9. Mẫu ghi nhận

Dán mẫu này vào Issue:

```text
Điện thoại (hãng + model): 
Phiên bản Android (vd 14, bản vá): 
Phiên bản GRAPE2Play (Cài đặt/Giới thiệu): 
Model USB DAC (hãng + model, không cần serial): 
Cáp/hub (nếu có): 

Mục "Android USB Bit-perfect" có hiện không: có / không
Bài thử số (1–9): 
Định dạng file nguồn (bit / kHz / codec): 
Sample rate app yêu cầu (theo Diagnostic): 
Android báo (theo Diagnostic): 
Thông tin DAC hiển thị (kHz / bit / đèn): 
Kết quả nghe và phát (tốt / lụp bụp / ngắt / im / khác): 
Lỗi (nếu có): 
Tệp đính kèm: Diagnostic TXT / JSON / logcat (đã xoá thông tin cá nhân)
Bạn có bằng chứng L3 (bắt tín hiệu số, so sánh bit-exact)? không / có (đính kèm)
```

## 10. Cách báo lỗi

Một Issue cho mỗi lỗi. Nêu: bài thử số mấy, các bước chính xác, điều bạn thấy, điều bạn mong đợi, tần suất (luôn/thỉnh thoảng), kèm mẫu ở mục 9 và Diagnostic xuất **ngay sau** khi lỗi xảy ra. Không cần và xin đừng gửi: số serial, địa chỉ MAC/IP, vị trí, thông tin cá nhân.

## Cách chúng tôi phân loại kết quả

- **Software Verified**: do kiểm thử tự động, đã đạt.
- **Android Reported**: báo cáo của bạn cho thấy Android chấp nhận định dạng yêu cầu. Không đủ để gọi là bit-perfect.
- **Hardware Verified**: chỉ khi có bằng chứng L3 (bắt tín hiệu số tại ngõ ra DAC/loopback số và so sánh bit-exact với nguồn). Nghe bằng tai, đèn DAC hay "Android báo OK" không đủ.

## Thiết bị đã thử

Bảng này chỉ ghi kết quả tester báo, không phải Hardware Verified.

| Máy / Android | USB DAC | Bản app | Kết quả | Ghi chú |
|---|---|---|---|---|
| Android 12 (API 31) | Dongle CX31993 + op-amp MAX97220 (Android nhận là `USB-Audio - CX31993+MAX97220`) | 3.9.0-fix (versionCode 146) | Định tuyến ra DAC: OK. Phím media: OK. | Android dưới 14 nên mục "Android USB Bit-perfect" tự ẩn (đúng thiết kế); chưa kiểm thử được bit-perfect. |

### Lỗi đã gặp và đã sửa (phím Play/Pause tự lặp)

- **Hiện tượng:** với dongle trên, khi cắm cùng tai nghe, âm thanh giật và không điều khiển được Play/Pause. Cắm dongle không có tai nghe thì không bị.
- **Nguyên nhân (từ log chẩn đoán):** một thiết bị đầu vào phát phím `KEYCODE_MEDIA_PLAY_PAUSE` bị giữ và tự lặp khoảng 25 giây, app coi mỗi lần lặp là một lần bấm nên chuyển phát/dừng hàng trăm lần. Vì sao dongle phát phím này chưa rõ.
- **Cách sửa:** app chỉ nhận lần bấm đầu (`repeatCount == 0`) với các phím media, bỏ qua các lần lặp. Một phím kẹt vẫn có thể bắt đầu phát một lần khi cắm.
- **Trạng thái:** tester xác nhận hết lỗi trên máy trên ở bản 3.9.0-fix.
