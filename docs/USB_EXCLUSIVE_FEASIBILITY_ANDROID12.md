# Khả thi backend USB độc quyền (Exclusive USB) trên Android 12

Ngày: 2026-12-14 · Nhánh `post-3.6.0-fixes` @ `8e7cc20` · Chưa viết mã, chưa commit.
Bổ sung cho `USB_AUDIT_FEASIBILITY.md` (mục 5). Phạm vi: chỉ Android 12, thiết bị thử: điện thoại Android 12 + dongle CX31993 (+ MAX97220).
Mọi nhận định về kernel/ROM/DAC dưới đây là **suy luận từ API và kiến thức chung, chưa kiểm chứng bằng thiết bị**.

## 1. Trạng thái mã nguồn hiện tại (đã kiểm bằng grep)
- Không có `UsbDeviceConnection`, `openDevice`, `getRawDescriptors`, `claimInterface` trong app. `UsbManager` chỉ dùng để đọc VID/PID và đếm ổ lưu trữ.
- Manifest không khai báo `android.hardware.usb.host` và không có USB intent filter.
- Không có mã NDK (`cpp/`, `jniLibs/` không tồn tại).
- Phát cục bộ chỉ có một đường: ExoPlayer → `DefaultAudioSink` → `AudioTrack` → Android. DSD luôn → PCM (`DsdPcm`); DoP chỉ cho UPnP.

## 2. Câu hỏi khả thi và đánh giá

| # | Câu hỏi | Đánh giá | Mức chắc chắn |
|---|---|---|---|
| 1 | App xin quyền USB Host được không? | Được: `UsbManager.requestPermission` + (tuỳ chọn) intent filter `USB_DEVICE_ATTACHED`. Quyền cấp theo thiết bị, người dùng bấm đồng ý. | Cao (API chuẩn) |
| 2 | Lấy được truy cập mức interface/endpoint? | Được: `openDevice` → `claimInterface`, đọc descriptor bằng `getRawDescriptors()`. | Cao |
| 3 | Gửi dữ liệu audio thế nào? | `bulkTransfer` không dùng được cho audio UAC (cần **isochronous**). API Java không có isochronous → phải dùng **NDK**, gửi URB isochronous qua `usbfs` bằng fd từ `UsbDeviceConnection.getFileDescriptor()`. | Cao về hướng; **chưa chứng minh chạy** |
| 4 | Xung đột với driver kernel `snd-usb-audio`? | Driver đang giữ interface audio. `claimInterface(iface, force=true)` ngắt driver; khi đó **Android mất đầu ra USB** cho tới khi nhả. Phải nhả sạch khi dừng/rút/app bị kill. | Trung bình; phụ thuộc ROM |
| 5 | libusb dùng được? | Ứng viên: bọc fd bằng `libusb_wrap_sys_device`, không dò thiết bị, gửi isochronous. libusb là LGPL-2.1 (từ hiểu biết của mình, **chưa tra nguồn**): liên kết động `.so` + kèm thông báo. Phần phân tích descriptor UAC1/UAC2, đổi alt-setting, đặt tần số, feedback endpoint **phải tự viết**. | Trung bình |
| 6 | Phương án khác? | Gọi trực tiếp `ioctl USBDEVFS_SUBMITURB/REAPURB` qua JNI (không phụ thuộc ngoài, nhưng là driver tự viết). Chỉ dùng nếu libusb không chạy. | Trung bình |
| 7 | Bandwidth/lập lịch gói? | PCM 24-bit/96 kHz stereo ≈ 0,58 MB/s, 192 kHz ≈ 1,15 MB/s: nằm trong khả năng USB 2.0 full/high-speed. Cần luồng nền ưu tiên cao, vòng đệm vài chục ms, không cấp phát bộ nhớ trong vòng gửi, xử lý underrun. | Trung bình (tính toán, chưa đo) |
| 8 | DAC không đồng bộ cần feedback endpoint? | Dongle UAC thường là async hoặc adaptive; async cần đọc feedback để chỉnh số mẫu mỗi gói. Chưa biết CX31993 dùng chế độ nào. | **Chưa biết** |
| 9 | Hoạt động với DAC mục tiêu? | CX31993: thông tin về hỗ trợ UAC1/UAC2, tần số tối đa, DSD **chưa có**; chỉ biết được bằng cách đọc descriptor của chính dongle. | **Chưa biết** |
| 10 | Vòng đời, quyền, SELinux, Service? | Giữ kết nối USB trong Service nền; fd phải đóng đúng khi mất kết nối. SELinux cho phép app dùng fd do `UsbManager` cấp; khác biệt theo hãng. | Trung bình |

## 3. Rủi ro lớn nhất
1. **Isochronous qua usbfs trên ROM cụ thể** (kernel/SELinux của hãng). Nếu không chạy trên máy Android 12 của bạn thì cả hướng này dừng.
2. **Mất đầu ra USB của Android** khi claim, và khả năng kẹt trạng thái nếu app chết đột ngột (cần khôi phục: rút/cắm hoặc nhả interface).
3. **Phần UAC tự viết** (descriptor, clock, feedback) dễ sai và chỉ kiểm được bằng DAC thật.
4. **Đồng bộ với ExoPlayer**: backend riêng phải nhận PCM từ `AudioSink` tuỳ biến, đồng bộ vị trí phát, seek, pause, và cấp dữ liệu cho VU/Spectrogram.
5. **Tránh hai backend cùng chiếm USB**: cần khóa sở hữu thiết bị.

## 4. Kết luận khả thi
- **Có đường kỹ thuật hợp lý** (NDK + usbfs isochronous, libusb là ứng viên), phù hợp Android 12.
- **Chưa được chứng minh** trên máy và DAC thật. Theo brief, **không viết backend hoàn chỉnh** trước khi một **spike** chứng minh mở và truyền dữ liệu được tới DAC.
- Native DSD và DoP exclusive: hoãn, chỉ làm sau khi PCM exclusive ổn định.

## 5. Đề xuất spike (cần đồng ý, chưa làm)
Nhỏ, tách khỏi đường phát, nằm trong nhánh riêng, không vào bản phát hành.

| Bước | Nội dung | Điều kiện đạt |
|---|---|---|
| S0 | Đọc và xuất **descriptor USB** của CX31993 (`getRawDescriptors`, không claim): UAC1/UAC2, alt-setting, tần số, bit depth, kiểu đồng bộ, có feedback không, có DSD không | Có bản dump để phân tích (không chứa dữ liệu cá nhân) |
| S1 | Xin quyền, `claimInterface(force)`, chọn alt-setting PCM 16-bit/44.1 kHz | Mở được, rồi **nhả sạch** và Android khôi phục đầu ra USB |
| S2 | NDK: gửi URB isochronous một âm thử (sin) trong vài giây | DAC ra âm thử, không lỗi URB |
| S3 | Chạy 5 phút, rút/cắm, kill app, kiểm tra nhả tài nguyên | Không treo, không rò interface |

Chỉ khi S0–S3 đạt mới đề xuất Stage 2 (Exclusive PCM thật). S0 gần như không rủi ro, vì chỉ đọc descriptor.

## 6. Chưa kiểm chứng
- Giấy phép và khả năng build NDK/libusb chưa tra lại từ nguồn chính thức.
- Hành vi `snd-usb-audio`, SELinux và `usbfs` trên điện thoại Android 12 của bạn.
- Khả năng của CX31993 (UAC, tần số tối đa, đồng bộ, DSD).
- Chưa chạy bất kỳ thứ gì trên thiết bị cho khảo sát này.
