# GRAPE2Play 3.1.1 — Ghi chú phát hành

Bản sửa nhỏ sau 3.1.0: giảm việc tính toán thừa ở danh sách thông minh và ngày thêm, gọn giao diện Thư mục, điều hướng D-pad theo hàng ở Thư viện, bổ sung bản dịch English. Ứng dụng dùng cùng applicationId `com.grape.play` và cùng khoá ký với 3.1.0.

## Hiệu năng (giảm việc thừa)
- **Thẻ Danh sách thông minh** chỉ đếm số bài (không sắp xếp), và không tính lại mỗi 5 giây khi đang phát nhạc; chỉ tính lại khi một lượt nghe được ghi nhận hoặc thư viện đổi.
- **Ngày thêm (FirstSeen):** không có bài mới thì chỉ tra bảng, không tạo danh sách hay ghi file; khi có bài mới thì ghi file ở luồng riêng và gộp các lần ghi.
- Chưa đo được mức cải thiện trên thiết bị thật (xem "Mức kiểm chứng"); đây là bớt việc thừa đã xác định bằng đọc code và benchmark logic trên máy tính.

## Giao diện
- **Thư mục:** bỏ dòng gợi ý vàng "Bạn chưa nghe thư mục…" và đường dẫn dài; chỉ hiện tên thư mục đang mở.
- **Thư viện TV:** điều hướng D-pad theo hàng: Nguồn → Tab → hàng nút (Phát tất cả…) → nội dung; lên/xuống không còn nhảy cóc qua hàng.
- **English:** dịch "DS phát" (Playlists) và các màn mới của 3.0.8–3.1.0 (danh sách phát, Smart list, hộp chọn bài, hộp Nguồn, tìm kiếm).
- **Đã bỏ phần Nhận diện nhạc (AudD)** khỏi Cài đặt. Quyền micro vẫn giữ cho lệnh giọng nói AI.

## Mức kiểm chứng
- Unit test lõi `passed=10308 failed=0` và build; thêm SL12 (số trên thẻ = kết quả danh sách).
- **Chưa đo hiệu năng 3.0.6 so với 3.1.x trên thiết bị thật**, nên chưa khẳng định đã khôi phục tốc độ; chưa thử D-pad bằng remote thật; chưa thử cài đè bằng khoá release trên thiết bị.
- Các hạng mục phần cứng (Android TV và remote, USB DAC, HDMI, optical, Cast, UPnP, gapless, Bit-perfect) vẫn **chưa được kiểm trên thiết bị thật**.
- Cài đè từ 3.1.0 giữ nguyên dữ liệu (không đổi định dạng tệp). Thống kê/khoá AudD đã lưu từ trước không còn dùng nữa nhưng không bị xoá.

---
# GRAPE2Play 3.1.0 — Ghi chú phát hành

Thư mục dùng được cho mọi nguồn nhạc, trang Danh sách phát gọn hơn, hộp chọn bài không còn cắt kết quả, và số lần nghe chính xác hơn. Ứng dụng dùng cùng applicationId `com.grape.play` và cùng khoá ký với 3.0.9.

## Thư viện
- **Tab Thư mục cho mọi nguồn** (bộ nhớ máy, USB, NAS, DLNA, đám mây). Nút **Lưới / Danh sách** có hiệu lực ở mọi nơi, kể cả điện thoại (trước đây chế độ Danh sách chỉ chạy trên TV).
- **Đã bỏ "Duyệt thiết bị"** (duyệt trực tiếp máy chủ DLNA). Thư mục DLNA hiện từ dữ liệu đã quét và chỉ cập nhật khi bạn quét lại trong hộp "Nguồn"; nguồn từ xa chưa quét được báo rõ trên màn hình.

## Danh sách phát
- **Đã bỏ hàng lọc** Thể loại / Ca sĩ / DSD / Hi-res khỏi trang Danh sách phát. Danh sách thông minh (Hi-res, DSD…) vẫn còn.
- **Tách rõ** "Danh sách thông minh" (tự động, không chỉnh sửa, mỗi thẻ có mục đích và số bài) và "Playlist của bạn".
- **Nhân đôi** playlist và **Xoá sạch bài** (bấm hai lần để xác nhận).
- **Hộp "Thêm bài từ thư viện":** không còn cắt ở 300/500 bài; "Chọn hết" chọn mọi bài khớp tìm kiếm; giữ lựa chọn khi đổi từ khoá; tab "Đã chọn" để xem lại và bỏ từng bài; lọc theo Thể loại/Nghệ sĩ; thêm từ 200 bài phải xác nhận.

## Thống kê và ngày thêm
- **Lượt nghe** chỉ tính khi bài đã phát thật ít nhất 30 giây (hoặc nửa bài ngắn), không tính bấm Phát rồi bỏ hay phát lỗi. Lượt nghe cũ giữ nguyên.
- **"Mới thêm"** dùng ngày app thấy bài lần đầu (kể cả NAS/đám mây); bài có từ trước khi nâng cấp dùng ngày sửa file, bài từ xa cũ chưa có ngày được đếm và báo riêng.
- Định nghĩa **Hi-res** thống nhất trong cả ứng dụng: từ 24-bit, trên 48 kHz, hoặc DSD.

## Android TV
- Sửa tiêu điểm D-pad: mở playlist, Smart list hoặc hộp chọn bài thì tiêu điểm vào đúng nút đầu; Back về đúng mục vừa mở.

## Mức kiểm chứng
- Kiểm bằng test đơn vị (hộp chọn, lượt nghe, ngày thêm, tên bản sao; quy mô 100, 1.000, 10.000 bài) và build; giao diện xem trên giả lập (bố cục TV ép trên máy ảo điện thoại, và điện thoại dọc). **Chưa thử trên TV thật**: remote/D-pad thật, nút Back, kích thước hộp thoại; chưa thử với máy chủ DLNA/NAS thật.
- Các hạng mục phần cứng (Android TV và remote, USB DAC, HDMI, optical, Cast, UPnP, gapless, Bit-perfect) vẫn **chưa được kiểm trên thiết bị thật**; không hạng mục nào được coi là Passed.
- Cài đè từ 3.0.9 được thiết kế để giữ nguyên dữ liệu (thêm một tệp ngày-thêm mới, không đụng playlist/lịch sử/cache).

---
# GRAPE2Play 3.0.9 — Ghi chú phát hành

Trang Danh sách phát có danh sách thông minh, tạo playlist được sửa lỗi, và bạn chọn được bài bất kỳ trong thư viện để thêm vào playlist. Ứng dụng dùng cùng applicationId `com.grape.play` và cùng khoá ký với 3.0.8.

## Danh sách phát
- **Danh sách thông minh (mới):** Mới thêm, Nghe nhiều, Chưa nghe bao giờ, Hi-res, DSD, Ngẫu nhiên. Bấm vào hiện các bài thuộc các nguồn đang hiện trong Thư viện, có Phát tất cả, Xáo trộn, ＋ Hàng đợi, ＋ Danh sách. "Mới thêm" dựa vào ngày sửa file nên nguồn từ xa (NAS, đám mây) không có ngày và không xếp được; "Ngẫu nhiên" có nút "Bốc lại".
- **Hi-res** nay là từ 24-bit trở lên, hoặc trên 48 kHz, hoặc DSD (cả ở bộ lọc playlist).
- **Sửa lỗi tạo playlist:** Enter hoặc "Xong" trên bàn phím nay tạo playlist (trước đây chỉ có nút, nên gõ tên rồi bấm Xong thì không lưu). Tên rỗng hoặc trùng được báo rõ; tạo xong mở ngay playlist để thêm bài. Áp dụng cả cho đổi tên và hộp "Thêm vào playlist".
- **Thêm bài từ thư viện:** nút "＋ Thêm bài từ thư viện" trong mỗi playlist (có sẵn hoặc vừa tạo): tìm theo bài, nghệ sĩ, album, thể loại; tick nhiều bài; "Chọn hết kết quả".

## Thư viện (Android TV)
- **Thư mục:** ở cấp gốc và trong thư mục đều có Phát tất cả, Xáo trộn, ＋ Hàng đợi, ＋ Danh sách, Lưới/Danh sách. Kiểu Lưới nay hiện cả bài hát dạng ô có ảnh bìa. Màn chi tiết album/nghệ sĩ/thể loại dùng hàng nút chung.

## Mức kiểm chứng
- Kiểm bằng test đơn vị (danh sách thông minh, tên playlist trùng, bộ lọc) và build; giao diện được xem trên giả lập (bố cục TV trên máy ảo điện thoại): danh sách thông minh, tạo playlist bằng Enter, thêm bài vào playlist. **Chưa thử trên TV thật**: điều khiển/D-pad, nút Back, tiêu điểm, kích thước hộp "Thêm bài" và Thư mục lồng nhau chưa được kiểm.
- Các hạng mục phần cứng (Android TV và remote, USB DAC, HDMI, optical, Cast, UPnP, gapless, Bit-perfect) vẫn **chưa được kiểm trên thiết bị thật**; không hạng mục nào được coi là Passed.
- Cài đè từ 3.0.8 được thiết kế để giữ nguyên dữ liệu (playlist hiện có không đổi); điện thoại/máy tính bảng giữ giao diện cũ.

---
# GRAPE2Play 3.0.8 — Ghi chú phát hành

Thư viện trên TV được sắp lại gọn hơn và có trang Danh sách phát riêng. Ứng dụng dùng cùng applicationId `com.grape.play` và cùng khoá ký với 3.0.7.

## Thư viện (Android TV)
- **Hộp "Nguồn: … ▾":** tick một hoặc nhiều nguồn muốn hiện (bộ nhớ TV & USB, từng Google Drive, WiiM, NAS…), đổi thứ tự ưu tiên và "Quét lại" ngay trong hộp. Nút "+ Thêm nguồn" đã bỏ khỏi Thư viện (vẫn có ở menu "Nguồn nhạc").
- **Tab:** Album, Nghệ sĩ, Bài hát, Thư mục, Thể loại, Yêu thích, Lịch sử, Thói quen, Tìm. Các tab Nghệ sĩ album, Năm, Mới thêm không còn trên TV (dữ liệu không bị xoá).
- **Hàng nút:** Phát tất cả, Xáo trộn, ＋ Hàng đợi, ＋ Danh sách, và nút xem Lưới/Danh sách (được nhớ). Thao tác trên nội dung đang xem (cả thư viện, nhóm, thư mục hiện tại, Yêu thích hoặc Lịch sử). "Trộn & phát" gộp vào "Xáo trộn".
- **Bỏ nút "Lên một cấp"** trên TV: dùng nút Back của điều khiển để lên một cấp thư mục.

## Danh sách phát (mới)
- Mục "DS phát" trong menu: tạo, mở, đổi tên, xoá playlist; lọc theo thể loại, ca sĩ, DSD và Hi-res (trên 16-bit hoặc trên 48 kHz, gồm cả DSD). Playlist hiện khi có ít nhất một bài khớp; bên trong playlist chỉ hiện bài khớp.

## Nhận diện nhạc (AudD) trên TV — thử nghiệm
- Trên TV luôn cho thử nhận diện; app ưu tiên micro ngoài (Bluetooth, USB, có dây) nếu hệ thống báo và hiện danh sách nguồn thu âm. Trên TV Mibox 4 chỉ thấy "Built-In Mic": micro điều khiển rất có thể không dùng được (chỉ dành cho trợ lý giọng nói của hệ thống, vẫn dùng được cho lệnh giọng nói AI trong app). Không thu được tiếng thì app báo rõ và không gửi gì.

## Mức kiểm chứng
- Các thay đổi này được kiểm bằng test đơn vị (logic lọc playlist, chọn nguồn thu âm) và build; giao diện Thư viện/Danh sách phát được xem trên giả lập (bố cục TV trên máy ảo điện thoại). **Chưa thử trên TV thật**: điều khiển/D-pad, nút Back, tiêu điểm và độ vừa của menu chưa được kiểm. Micro điều khiển cho AudD chưa thử ghi thật.
- Các hạng mục phần cứng (Android TV và remote, USB DAC, HDMI, optical, Cast, UPnP, gapless, Bit-perfect) vẫn **chưa được kiểm trên thiết bị thật**; không hạng mục nào được coi là Passed.
- Cài đè từ 3.0.7 được thiết kế để giữ nguyên dữ liệu; điện thoại/máy tính bảng giữ nguyên giao diện cũ.

---
# GRAPE2Play 3.0.7 — Ghi chú phát hành

Nhập khoá AudD bằng điện thoại ngay trên TV, và ảnh bìa không còn tự tải từ mạng. Ứng dụng dùng cùng applicationId `com.grape.play` và cùng khoá ký với 3.0.6.

## Mới
- **Nhập khoá AudD bằng điện thoại (TV):** trong Cài đặt ▸ Nhận diện nhạc, bấm "📱 Nhập khoá bằng điện thoại". TV hiện hai mã QR: mã ① mở trang lấy khoá, mã ② mở trang dán khoá trên điện thoại. Dán khoá, bấm Gửi — TV lưu mã hoá và tự đóng kết nối. Trang chỉ mở khi bạn bấm nút và chỉ dùng được trong mạng nội bộ (HTTP, giống cách ghép khoá AI).

## Thay đổi
- **Bỏ tự động tải ảnh bìa từ mạng** (Deezer/iTunes) và công tắc "Ảnh bìa trên mạng". Ảnh bìa lấy từ file nhạc, thư mục hoặc ảnh bạn đã xác nhận. "Chọn ảnh bìa bằng AI" vẫn còn: chỉ chạy khi bạn bấm, AI chọn, bạn xem trước và đồng ý thì ảnh mới được lưu (chỉ trong app). Bộ nhớ đệm ảnh tải tự động cũ được dọn; ảnh bạn đã xác nhận được giữ.

## Mức kiểm chứng
- Thay đổi này mới được kiểm tra bằng build và test lõi (unit test); **chưa thử trên TV hoặc điện thoại thật**. Các hạng mục phần cứng (Android TV và remote, USB DAC, HDMI, optical, Cast, UPnP, gapless, Bit-perfect) vẫn **chưa được kiểm trên thiết bị thật**; không hạng mục nào được coi là Passed.
- Cài đè từ 3.0.6/3.0.5 được thiết kế để giữ nguyên dữ liệu; việc cài đè bằng APK release chính thức trên thiết bị thật chưa được kiểm chứng.

---
# GRAPE2Play 3.0.6 — Ghi chú phát hành

Tập trung vào **an toàn dữ liệu**, **quản lý hàng đợi/playlist** và **độ tin cậy giải mã**. Ứng dụng được thiết kế để bảo toàn và di trú dữ liệu từ phiên bản trước, dùng cùng applicationId `com.grape.play` và cùng khoá ký. Việc cài đè bằng APK release ký bằng keystore chính thức **chưa được kiểm chứng**.

## Mới
- **Hàng đợi phát được lưu lại**: mở lại app vẫn còn hàng đợi, bài đang nghe, vị trí, shuffle/repeat.
- **Quản lý hàng đợi và playlist**: thêm/bớt/sắp xếp, menu bài hát (có trong các giao diện Alu và SciFi), lịch sử đã phát, "Mới thêm", các tab duyệt mới, tìm kiếm thư viện và sắp xếp tự nhiên (Track 2 trước Track 10).
- **Nhận diện nhạc môi trường (AudD)**: tuỳ chọn, dùng khoá API của chính bạn; chỉ ghi âm khi bạn bấm nút, không tự gửi gì khi không thao tác.
- Launcher có thể nhảy tới bài trong hàng đợi qua MediaSession.

## An toàn dữ liệu
- Yêu thích, playlist, nguồn NAS, hồ sơ thiết bị và sửa tag được ghi **nguyên tử** kèm bản sao dự phòng; dữ liệu hỏng được phục hồi thay vì bị xoá.
- Quét thư viện không còn làm thu hẹp/xoá thư viện khi nguồn tạm vắng (NAS/USB), có thể dừng giữa chừng; luôn quét khi khởi động.
- Mật khẩu NAS và khoá API (AI, AudD) được **mã hoá bằng Android Keystore**; bản rõ chỉ bị xoá sau khi bản mã hoá đã ghi và đọc lại đúng. Nếu khoá bảo mật của máy bị mất, app báo "cần nhập lại" thay vì mất dữ liệu âm thầm.

## Âm thanh
- FLAC: kiểm **CRC-16** từng khung; khung hỏng thay bằng im lặng cùng độ dài (không phát dữ liệu sai), tìm lại đồng bộ không bị đánh lừa bởi mã giả trong dữ liệu; file cụt/hỏng được báo và không bao giờ được gắn nhãn Bit-perfect.
- Tự tạm dừng khi thiết bị đầu ra đang chọn bị rút.
- Nhãn DSD thống nhất trên mọi đường phát. Không thay đổi đường xử lý âm thanh (không DSP mới).

## Sửa lỗi
- Nhật ký chẩn đoán hệ thống (Home/HDMI/thiết bị âm thanh) không đăng ký được trên Android 14 do thiếu cờ receiver; đã sửa.

## Giới hạn đã biết
- FLAC khối cố định mà STREAMINFO `min != max`: nếu mất khung, không xác định được vị trí mẫu chính xác (theo đặc tả); app báo hư hại thay vì đoán.
- **Mức kiểm chứng:** các chức năng mới và các sửa lỗi trong bản này — hàng đợi/playlist, tự tạm dừng khi rút đầu ra, launcher nhảy bài qua MediaSession, nhận diện AudD, mã hoá Keystore, giải mã FLAC kiểm CRC — mới được kiểm tra bằng unit test (và emulator ở một số hạng mục), **chưa** thử trên thiết bị thật.
- Các hạng mục phần cứng (Android TV và remote, USB DAC, HDMI, optical, Cast, UPnP, gapless, Bit-perfect, AudD với micro thật) **chưa được kiểm trên thiết bị thật**; không hạng mục nào được coi là Passed. Trạng thái "Verified" chỉ áp dụng cho thiết bị đã được đo.
- Không hỗ trợ hạ cấp từ 3.0.6 về bản cũ (bí mật đã mã hoá).

---
# GRAPE2Play 3.0.5 — Ghi chú phát hành

**Xác minh nhanh ngay trong hộp thoại trạng thái:** bấm ⓘ ở màn Đang phát, mục "XÁC MINH NHANH THIẾT BỊ NÀY" ở đầu hộp thoại có nút **① Confirm Device Identity** và **② Verify Playback Capability** (điền sẵn theo bài đang phát) cho đúng thiết bị đang phát — không cần đi tìm ở menu khác. Xác nhận danh tính vẫn là thao tác của bạn, không tự động.

**Dò Cast bằng HTTP (mới):** thiết bị đã thấy qua UPnP mà mDNS Cast không thấy (ví dụ JBL L75ms) được hỏi thẳng qua API HTTP của Cast, nên cả UPnP lẫn Google Cast cùng hiện ổn định hơn. Bản 3.0.4 đã xác nhận trên TV Mibox: JBL L75ms UPnP được tìm thấy.

Không đổi: phát nhạc, Audio Engine, DSP/EQ, ký và cập nhật OTA. Dò Cast bằng HTTP và khối xác minh nhanh chưa được thử trên TV/loa thật.

---
# GRAPE2Play 3.0.4 — Ghi chú phát hành

**Sửa dò loa trên TV (JBL L75ms UPnP):** đọc nhật ký của Mibox cho thấy lượt quét unicast quá chậm trên TV (gửi mất ~9 giây, vượt cửa sổ nghe 4,5 giây) nên phản hồi của loa bị bỏ sót. Nay gửi song song và nghe đủ lâu. App cũng không còn "quên" loa sau một lần quét hụt (giữ trong danh sách nhớ tối đa 8 lần quét liên tiếp và tự hồi sinh khi loa trả lời lại).

Không đổi: phát nhạc, Audio Engine, DSP/EQ, ký và cập nhật OTA. Chưa kiểm thử trên TV sau bản sửa này.

---
# GRAPE2Play 3.0.3 — Ghi chú phát hành

**Ô nhập mặc định đóng:** ô tìm kiếm của danh mục, các ô firmware/giao thức/phần mềm/ghi chú và ô tìm model chỉ mở khi bạn bấm vào — không còn chặn con trỏ khi bạn không định gõ.

**"Xem chi tiết trạng thái phát" cuộn lên được:** dùng khung cuộn chung; nút "← Đóng" ở đầu trang; ▲ cuộn ngược lên đọc toàn bộ nội dung.

**Thiết bị Cast/UPnP và "Manufacturer Verified":** nhãn này chỉ là tài liệu của hãng nêu khả năng, không đổi trạng thái khi phát nhạc (vẫn NOT VERIFIED vì app không quan sát được bên trong thiết bị nhận). Giao diện nay giải thích rõ và form "Verify Playback Capability" tự điền sẵn theo bài đang phát để bạn tự xác minh đúng định dạng.

**Dò loa:** bộ đọc mô tả thiết bị về lại như bản ≤2.9.8 (phần hãng/model đọc riêng); mọi lỗi dò loa được ghi vào Nhật ký, và dưới danh sách ở trang Đầu ra có dòng "Chi tiết" cho biết số phản hồi theo từng card mạng. Nếu loa JBL L75ms UPnP vẫn không hiện, hãy quét một lần rồi gửi dòng "Chi tiết" đó hoặc Nhật ký để tìm nguyên nhân.

Không đổi: phát nhạc, Audio Engine, DSP/EQ, ký và cập nhật OTA. Chưa kiểm thử trên TV/loa thật.

---
# GRAPE2Play 3.0.2 — Ghi chú phát hành

**Sửa lỗi con trỏ D-pad (TV):** mở "Bit-perfect Verified Devices" / "Thiết bị âm thanh của tôi" không còn làm con trỏ nhảy sang menu khác — nguyên nhân gốc là khung hộp thoại điều khiển tiêu điểm của cửa sổ chính thay vì của chính hộp thoại.

**Dò loa JBL L75ms UPnP:** đo thật cho thấy loa không trả lời gói tìm kiếm multicast (nhưng trả lời gói gửi thẳng IP). App nay quét thêm unicast toàn mạng con nên thấy cả UPnP lẫn Google Cast.

**Cast/UPnP và trạng thái Bit-perfect:** app không thể quan sát bên trong loa/thiết bị nhận nên mặc định "NOT VERIFIED". Nay bạn có thể xác nhận thiết bị (mục "Thiết bị âm thanh của tôi" liệt kê cả Google Cast) rồi "Verify Playback Capability"; nếu bạn tự kiểm tra đúng tổ hợp đang phát (thiết bị, kết nối, định dạng, tần số/bit) với phương pháp ít nhất là báo hiệu trên thiết bị, trạng thái sẽ là "VERIFIED – USER-VERIFIED CONFIGURATION" — kết quả của bạn, không phải phép đo của app.

**Chạy ngầm:** chữ xanh "Đang bật chạy ngầm" nay chỉ phản ánh nút Bật/Tắt; quyền miễn tối ưu pin hiển thị riêng.

Không đổi: Audio Engine, DSP/EQ, ký và cập nhật OTA. Chưa kiểm thử trên TV/loa thật.

---
# GRAPE2Play 3.0.1 — Ghi chú phát hành

**Sửa lỗi TV/D-pad:** mở "Bit-perfect Verified Devices", "Thiết bị âm thanh của tôi", Chi tiết thiết bị và form Verify không còn làm con trỏ nhảy ra các menu khác của app.

**Dò loa UPnP chắc hơn:** app nhớ URL mô tả của loa đã thấy và tải lại trực tiếp khi lần quét SSDP không thấy (loa chờ, gói UDP rơi, cổng UPnP đổi sau khi khởi động lại); loa có cả Google Cast và UPnP (ví dụ JBL L75ms) ít bị chỉ hiện Cast hơn. Nếu loa vẫn không hiện, nguyên nhân có thể ở loa/mạng Wi-Fi — chưa loại trừ được.

Không đổi: phát nhạc, Audio Engine, DSP/EQ, ký và cập nhật OTA. Chưa kiểm thử trên TV/loa thật.

---
# GRAPE2Play 3.0.0 — Ghi chú phát hành

**Nguồn xác minh minh bạch:** mỗi cấu hình thiết bị nay hiển thị riêng *nguồn* (Manufacturer Verified / User Verified / Community Verified) và *độ chắc chắn kỹ thuật* (Confirmed / Supported / Inconclusive / Unverified) — hai thứ độc lập, không phải thứ hạng. **Verify Playback Capability**: tự ghi nhận kết quả bạn đã thử (định dạng, điều kiện, phương pháp, firmware) — lưu trên máy, tách khỏi xác nhận danh tính.

**Danh mục mở rộng:** 91 thiết bị / 197 cấu hình từ trang chính thức của hãng (ngày nghiên cứu 2026-11-26). Vẫn chưa đầy đủ; thiết bị không có trong danh mục không có nghĩa là không hỗ trợ Bit-perfect, và có trong danh mục không có nghĩa là đã bit-perfect. Chưa có cấu hình nào đạt Confirmed/mức 3–4.

**Sửa lỗi:** các màn Danh mục/Chi tiết/Thiết bị của tôi không cuộn lên được trên TV/D-pad; mở/đóng chi tiết không còn mất bộ lọc. **Về ứng dụng:** nội dung giới thiệu mới, trung lập.

Không đổi: phát nhạc, Audio Engine, DSP/EQ, UPnP, Cast, USB, TV, ký và cập nhật OTA.

---
# GRAPE2Play 2.9.9 — Ghi chú phát hành (build debug + unit test đạt; chưa kiểm thử trên thiết bị, chưa có APK release ký)

**Bit-perfect Verified Devices (mới):** danh mục 35 thiết bị / 80 cấu hình kết nối đã nghiên cứu từ trang chính thức của nhà sản xuất (ngày nghiên cứu 2026-11-25), dùng offline. Mở từ Đầu ra ▸ "Bit-perfect Verified Devices". Mỗi kết nối được đánh giá riêng, với bốn trạng thái hiển thị khác nhau: *cấu hình bit-perfect đã xác minh*, *khả năng định dạng/giao thức đã xác minh*, *ứng viên*, *không bit-perfect theo cấu hình đã ghi nhận*.

**Trung thực về bằng chứng:** hiện mọi mục chỉ ở mức 1–2 (nhận diện / khả năng theo tài liệu). Chưa có mục nào đạt mức 3–4 vì GRAPE2Play chưa đo dữ liệu tại đầu nhận. Có tên trong danh mục **không** có nghĩa là thiết bị bit-perfect. Danh mục chưa phải toàn bộ thiết bị trên thế giới (xem BITPERFECT.md, phần độ phủ).

**Thiết bị âm thanh của tôi (mới):** đầu ra đang dùng, thiết bị UPnP đã thấy, hồ sơ cục bộ; xác nhận/sửa/xoá danh tính. Xác nhận danh tính không phải bằng chứng bit-perfect.

**Lưu ý hiển thị:** danh mục chưa đầy đủ; thiết bị không có trong danh mục không có nghĩa là không hỗ trợ Bit-perfect.

**Đã bỏ:** dòng dedication ở màn Về ứng dụng; chức năng "Quay về phiên bản trước".

Không đổi: Playback.kt, Audio Engine, DSD/DoP/PCM, DSP/EQ, USB/NAS, UPnP, Cast, TV. Sleep Timer / Fade Out vẫn đã gỡ. Không tạo APK phát hành.

---
# GRAPE2Play 2.9.6 — Ghi chú phát hành (chưa biên dịch/kiểm thử trên thiết bị)

**Tích hợp launcher GRAPE2Launcher:** app công bố MediaSession (tên bài, nghệ sĩ, album, thời lượng, ảnh bìa, trạng thái/vị trí, hàng đợi, điều khiển phát/tạm dừng/tiếp/trước/tua), thông báo dạng media, và ContentProvider `content://com.grape.play.library/albums` (≤12 album). Launcher có thể mở thẳng thư viện bằng extra `grape_open=library`. Xem LAUNCHER_INTEGRATION.md (giả định và cách kiểm tra). Bản 2.9.6 gồm cả các thay đổi của 2.9.5 bên dưới (chưa phát hành riêng).

---
# GRAPE2Play 2.9.5 — Ghi chú phát hành (chưa biên dịch/kiểm thử trên thiết bị)

**Bit-perfect chính xác hơn**
- Danh sách tần số/độ sâu bit mà thiết bị công bố, và tần số mixer Android báo, nay chỉ là *gợi ý* (NOT VERIFIED), không còn kết luận NOT BIT-PERFECT. Resampling = Yes chỉ khi có bằng chứng đáng tin; còn lại là Unknown.
- Phân biệt thiết bị bạn chọn với thiết bị Android thực sự định tuyến. Không xác định được → "System Default – Route Unknown" (Android 13+ mới xác định được; app không đoán HDMI/quang/Bluetooth).
- Hiển thị đúng PCM 16-bit / 24-bit / 32-bit / Float theo định dạng AudioSink nhận; không suy ra Float từ cài đặt Hi-res. Định dạng Android/DAC thực tế ghi rõ là không xác định.

**Bit-perfect Device Registry (mới)**
- Khi phát hiện USB/HDMI/S/PDIF/Bluetooth, app đối chiếu danh mục tích hợp (hiện có FiiO K9 Pro ESS theo thông số nhà sản xuất) và hỏi bạn xác nhận; hồ sơ lưu cục bộ, không hỏi lại. Thiết bị lạ có thể tự khai báo (không thành Verified).
- Hai mức tách riêng: trạng thái xác minh của thiết bị và trạng thái Bit-perfect của phiên phát. "VERIFIED – CONFIGURATION" dựa trên cấu hình/thông số, **không phải phép đo toàn tuyến**.
- Quản lý hồ sơ: ⓘ ở trạng thái Bit-perfect → "Quản lý thiết bị Bit-perfect".

**Quay về phiên bản trước:** Cập nhật ▸ "Quay về phiên bản trước" tải bản cũ vào Download/GRAPE2Play. Android không cho cài đè bản có versionCode thấp hơn nên phải gỡ GRAPEPlay hiện tại rồi cài file đó — **gỡ app xóa dữ liệu của app** (nguồn nhạc đã thêm, cài đặt, hồ sơ thiết bị); file nhạc không bị xóa.

Không đổi: Playback.kt, Audio Engine, decoder, DSD/DoP/PCM, DSP/EQ, USB/NAS, UPnP, Cast, buffering. Sleep Timer / Fade Out vẫn đã gỡ.

Giới hạn: xem BITPERFECT.md (mục 7) và TEST_REPORT.md. Build chưa được xác minh; chưa thử trên thiết bị thật.
