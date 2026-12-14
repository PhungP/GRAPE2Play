# Giai đoạn 4 – Kiểm chứng PCM Hi-Res trên Android 12 (kết luận và giới hạn)

Phạm vi: Android 12 (API 31), phát cục bộ qua AudioTrack, DAC USB CX31993+MAX97220. Công cụ: nút chẩn đoán S4 (chỉ đọc) trong bản pre-release `v3.8.2-s4`.
Một thiết bị, một DAC, bốn file sóng sin 997 Hz (16/44.1, 24/44.1, 24/96, 24/192). Đây KHÔNG phải xác nhận Hardware Verified.

## Đã đo được
Với cả 4 file, PCM vào AudioSink (quan sát ở `ForwardingAudioSink.configure`) khớp đúng file gốc về tần số, độ sâu bit và số kênh:

| File | PCM vào AudioSink |
|---|---|
| 16 bit / 44.1 kHz | 44100 Hz · 2ch · 16bit |
| 24 bit / 44.1 kHz | 44100 Hz · 2ch · 24bit |
| 24 bit / 96 kHz | 96000 Hz · 2ch · 24bit |
| 24 bit / 192 kHz | 192000 Hz · 2ch · 24bit |

Nghĩa là app và ExoPlayer không tự đổi tần số hay hạ độ sâu bit trước khi giao cho Android (EQ/DSP phẳng, cài đặt Hi-Res bật nhưng sink vẫn nhận PCM 24 bit nguyên bản).

## Không xác minh được
- Định dạng thật tại DAC: `/proc/asound/cards` trả `EACCES` cho app thường, nên không đọc được `hw_params`.
- Mixer Android báo `PROPERTY_OUTPUT_SAMPLE_RATE` và native output rate đều 48000 Hz. Với file 44.1/96/192 kHz, nếu nhạc đi qua mixer này thì có thể bị đổi tần số. Đây chỉ là GỢI Ý, chưa đo.
- DAC công bố hỗ trợ 8 đến 384 kHz, PCM16/24/32/float: là khả năng công bố, không phải định dạng đang chạy.

## Kết luận
Hi-Res PCM chưa được xác minh bit-exact tới DAC trên Android 12. App không đọc được AudioTrack/mixer/HAL/ALSA thật, nên nhãn Bit-perfect trên Android 12 giữ ở NOT VERIFIED (đúng thiết kế, không đổi).

## Hướng tiếp
Kiểm chứng thật sự thuộc backend USB độc quyền của v3.9.x: khi app tự điều khiển truyền tải USB nó mới biết chính xác nó gửi gì. Phương án đo ngoài app (adb: `dumpsys media.audio_flinger`, `hw_params`) chưa được thực hiện.
