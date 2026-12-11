# GRAPE2Play — Hướng dẫn sử dụng

[English](USER_GUIDE.en.md) · Tiếng Việt

GRAPE2Play là trình phát nhạc lossless / Hi-Res cho **Android TV** (điều khiển bằng remote) và **điện thoại / máy tính bảng Android** (cảm ứng). Yêu cầu Android 8.0 trở lên.

> Tài liệu này mô tả đúng những gì app có. Phần nào chưa được thử trên thiết bị thật sẽ được ghi rõ.

## Mục lục
1. [Cài đặt và cập nhật](#1-cài-đặt-và-cập-nhật)
2. [Mở app lần đầu](#2-mở-app-lần-đầu)
3. [Thêm nguồn nhạc](#3-thêm-nguồn-nhạc)
4. [Thư viện](#4-thư-viện)
5. [Màn Đang phát](#5-màn-đang-phát)
6. [Đầu ra âm thanh (USB DAC, HDMI, Bluetooth, stream)](#6-đầu-ra-âm-thanh)
7. [Cài đặt: EQ, DSD, giao diện, ngôn ngữ](#7-cài-đặt)
8. [Danh sách phát, Yêu thích, Lịch sử](#8-danh-sách-phát-yêu-thích-lịch-sử)
9. [Trợ lý AI (tuỳ chọn)](#9-trợ-lý-ai-tuỳ-chọn)
10. [Điều khiển bằng remote TV](#10-điều-khiển-bằng-remote-tv)
11. [Xử lý sự cố](#11-xử-lý-sự-cố)
12. [Giới hạn đã biết](#12-giới-hạn-đã-biết)

---

## 1. Cài đặt và cập nhật

**Cài lần đầu**
1. Tải file `GRAPE2Play-X.Y.Z.apk` từ trang phát hành: https://github.com/PhungP/GRAPE2Play/releases/latest
2. Mở file APK trên máy (hoặc chép vào TV bằng USB / trình quản lý file). Android sẽ hỏi quyền "cài app từ nguồn này" — bật cho ứng dụng bạn dùng để mở file.
3. Bấm Cài đặt.

App chưa có trên CH Play, chỉ phát hành qua GitHub.

**Cập nhật ngay trong app (OTA)**
1. Vào **Cài đặt**, kéo xuống mục **CẬP NHẬT ỨNG DỤNG** (nằm ngay trên mục Về ứng dụng).
2. App tự kiểm tra bản mới trên GitHub khi mở; bạn cũng có thể bấm **Kiểm tra cập nhật**.
3. Có bản mới thì hộp thoại hiện ra (bấm **Cập nhật ngay**, hoặc **Để sau**), hoặc ở mục này bấm **Tải và cài đặt**. App tải APK về; khi xong bấm **Cài đặt ngay**.
4. Lần đầu Android yêu cầu bật **"Cho phép từ nguồn này"** cho GRAPE2Play: bật, quay lại app, bấm Cài đặt ngay lần nữa.
5. Bấm xác nhận ở trình cài đặt của Android. Bản mới cài đè lên bản cũ, giữ nguồn nhạc và cài đặt.

Lưu ý: cập nhật không chạy ngầm — bạn luôn phải xác nhận ở trình cài đặt. Bản mới phải cùng khoá ký với bản đang cài, nên chỉ dùng APK từ trang phát hành chính thức ở trên.

**Quay về bản cũ:** app không có nút quay về. Muốn cài bản thấp hơn, tải APK cũ từ trang phát hành; Android bắt buộc gỡ app trước, nên nguồn và cài đặt sẽ mất (file nhạc không bị ảnh hưởng).

## 2. Mở app lần đầu

- App xin quyền đọc bộ nhớ / nhạc để quét thư viện. Từ chối thì vẫn dùng được nguồn NAS, DLNA và đám mây.
- Thanh điều hướng (bên trái trên TV, bên dưới trên điện thoại) gồm: **Đang phát · Thư viện · DS phát · Nguồn nhạc · Đầu ra · Cài đặt**.
- Lần quét đầu có thể mất một lúc nếu thư viện lớn. Quét lần sau chỉ đọc lại file đã đổi.

## 3. Thêm nguồn nhạc

Vào **Nguồn nhạc** ▸ **+ Thêm nguồn**, chọn loại nguồn ở danh sách bên trái, điền thông tin ở bảng bên phải. Các nguồn đã thêm nằm ở mục **ĐÃ THÊM**.

### Bộ nhớ máy và USB
Quét tự động thư mục nhạc trên ổ nhớ và USB. Rút USB thì bài của ổ đó tự ẩn khỏi thư viện (không bị xoá khỏi dữ liệu) và hiện lại khi cắm lại.

### NAS: SMB / WebDAV
Điền địa chỉ máy chủ, thư mục, tên đăng nhập và mật khẩu. App duyệt thư mục trực tiếp và quét thư viện. Mật khẩu được lưu mã hoá trên máy.

### DLNA / UPnP (MinimServer, Synology, WiiM…)
- App tìm máy chủ trong mạng nội bộ; bấm tên thiết bị để **duyệt trực tiếp** cây thư mục, phát ngay hoặc quét vào thư viện.
- Có nút **Dừng quét** (giữ lại những bài đã tìm được).
- Nếu thư mục không mở được, dòng lỗi hiện nguyên văn kèm nút Thử lại. Xem thêm [mục 11](#11-xử-lý-sự-cố).

### Google Drive
1. Chọn tab **Google Drive**, làm theo 3 bước: **1 Đăng nhập · 2 Chọn thư mục · 3 Quét thư viện**.
2. Đăng nhập thực hiện bằng điện thoại: trên TV, app mở một trang nhỏ trong mạng LAN (hoặc mã QR); điện thoại đăng nhập Google, rồi dán địa chỉ trình duyệt dừng ở `127.0.0.1?code=…` (bình thường) vào trang của TV.
3. Google hiện cảnh báo **"chưa xác minh"**: bấm **Nâng cao ▸ Tiếp tục**. App chỉ xin quyền **chỉ đọc** (`drive.readonly`).
4. Có thể thêm nhiều tài khoản; mỗi tài khoản là một nguồn riêng.
5. Từ 3.1.6, ở bước chọn thư mục có thêm **Được chia sẻ với tôi** (thư mục người khác chia sẻ — không cần thêm shortcut vào Drive của tôi) và **Ổ đĩa dùng chung** (Google Workspace). Shortcut được phân giải sang đích thật. *Chưa thử trên tài khoản thật.*

**Giới hạn:** OAuth client dùng chung của app chưa được Google xác minh nên chỉ phục vụ khoảng **100 tài khoản Google đầu tiên** (giới hạn trọn đời của Google). Nếu bạn không đăng nhập được vì hết hạn mức, hoặc muốn không phụ thuộc, bạn có thể tự tạo Client ID Google riêng (miễn phí) và nhập vào mục **Nâng cao** trong màn đăng nhập Google Drive (từ bản 3.1.5). Nguồn đã đăng nhập trước đó không bị ảnh hưởng. Các nguồn khác (OneDrive, NAS, DLNA…) không bị giới hạn này. Đăng nhập bằng Client ID riêng chưa được thử trên thiết bị thật.

### OneDrive (cá nhân và doanh nghiệp)
Chọn tab **OneDrive**, nhập mã hiển thị trên điện thoại (device code), chọn thư mục, quét. Tài khoản cơ quan/trường học có thể cần quản trị viên cho phép ứng dụng ngoài.

Từ 3.1.7: muốn dùng thư mục người khác chia sẻ, bật ô **“Cho phép đọc thư mục được chia sẻ”** trước khi đăng nhập (Microsoft sẽ hỏi thêm quyền), rồi ở bước chọn thư mục bấm **Được chia sẻ với tôi**. Chủ yếu hợp với OneDrive cá nhân. *Chưa thử với tài khoản thật.*

### Link Google Drive công khai (không đăng nhập)
Thêm nguồn ▸ “Link Google Drive công khai”: dán link thư mục đã chia sẻ “Bất kỳ ai có đường liên kết” (có thể dán nhiều link). App đọc danh sách qua trang xem công khai của Google và tải file qua đường tải công khai; Google có thể giới hạn lượt tải, và chủ sở hữu có thể thu hồi chia sẻ bất cứ lúc nào. Chưa được kiểm tra với Google thật.

### Đổi thư mục của nguồn đã đăng nhập (Drive / OneDrive)
Từ 3.1.9: mỗi nguồn NAS/đám mây hiện trạng thái (Sẵn sàng, Ngoại tuyến, Sai tài khoản/mật khẩu…) và luôn dùng bản đã lưu khi NAS tắt; thư viện NAS không còn mất sau khi mở lại. Menu **Trợ lý AI** nay mô tả từng chức năng, ghi rõ cần khoá API không và dữ liệu nào được gửi đi; AI DJ và dịch lời bài hát hỏi xác nhận lần đầu. *Chưa thử trên NAS thật.*

Từ 3.1.8, bước chọn thư mục có nút **Quét tất cả nhạc (mặc định)** (Drive/OneDrive của tôi + được chia sẻ) và cho chọn nhiều thư mục bằng **＋ Chọn thư mục này**. *Chưa thử với tài khoản thật.*

Từ 3.1.7, ở **Nguồn nhạc**, mỗi nguồn trong mục **ĐÃ THÊM** có nút **Đổi thư mục**: chọn lại thư mục (kể cả “Được chia sẻ với tôi”) mà không phải đăng nhập lại hay xoá nguồn.

## 4. Thư viện

Các tab trên TV: **Album · Nghệ sĩ · Bài hát · Thư mục · Thể loại · Yêu thích · Lịch sử · Thói quen · Tìm**. Điện thoại có thêm Nghệ sĩ album, Năm, Mới thêm, Playlist; ô tìm nằm trong tab Bài hát.

- **Nút lọc nguồn** ở đầu trang: xem Tất cả hoặc từng nguồn. **⚙ Nguồn hiển thị** để tick nguồn muốn hiện và đổi thứ tự ưu tiên bằng ▲ ▼.
- **Lưới / Danh sách:** đổi cách hiển thị các tab nhóm.
- **Trộn & phát:** phát ngẫu nhiên toàn bộ phạm vi đang xem.
- **Tab Thư mục:** duyệt theo cây thư mục. Ở cấp ngoài cùng, mỗi thẻ nguồn có biểu tượng riêng: máy chủ cho NAS/DLNA, logo Google Drive, logo OneDrive; bộ nhớ TV/máy, USB, thẻ nhớ và ổ ngoài có biểu tượng riêng kèm dung lượng còn trống (từ 3.1.6). Android không công khai loại USB/thẻ SD nên khi không chắc, app dùng biểu tượng ổ ngoài trung tính.
- **Thói quen:** nhạc hay phát, nhạc ít phát, chưa nghe bao giờ, thời gian nghe.
- Nhãn trên bìa album cho biết định dạng, ví dụ `FLAC 24/96`, `DSD64`.

## 5. Màn Đang phát

- Bìa, tên bài, nghệ sĩ, album và các ô thông số: định dạng, độ sâu bit, tần số, số kênh, nguồn.
- Dòng **Tín hiệu** / **Đường tín hiệu** cho thấy luồng âm thanh và nhãn **Bit-perfect**:
  - **Xanh** — app không can thiệp (lossless, không EQ, không hạ bit).
  - **Vàng** — gần đạt (EQ bật, hạ độ sâu bit, DSD chuyển sang PCM…).
  - **Đỏ** — định dạng nén mất dữ liệu (MP3/AAC/OGG/Opus).
  - Bấm **ⓘ** để xem giải thích. Nhãn chỉ đánh giá phần app kiểm soát; Android/TV vẫn có thể đổi tần số ở tầng dưới. App **chưa có phương pháp đo toàn tuyến** nên không tuyên bố "VERIFIED" cho đường phát nào.
- Điều khiển: phát/tạm dừng, bài trước/sau, tua, trộn, lặp, yêu thích, hàng đợi, phổ tần.
- Có nhiều **bố cục Đang phát** và **giao diện** để chọn ở Cài đặt.

## 6. Đầu ra âm thanh

Vào **Đầu ra**. Bên trái là danh sách lựa chọn, bên phải là chi tiết thiết bị đang chọn.

**Trên TV / máy này:** Mặc định hệ thống, USB DAC / USB audio, HDMI (kể cả ARC), S/PDIF quang, analogue, tai nghe có dây, Bluetooth. Danh sách tự cập nhật khi bạn cắm hoặc rút thiết bị.

- **USB DAC:** cắm DAC, chọn thẻ của nó rồi xác nhận. Nhiều DAC cùng loại hiện riêng từng cái. Nếu rút DAC khi đang phát, app **tạm dừng** thay vì tự chuyển ra loa; thẻ vẫn hiện "Chưa kết nối" và app tự chuyển lại khi cắm lại. Việc Android/TV có nhận DAC hay không phụ thuộc firmware của thiết bị.
- **Cổng quang S/PDIF** thường chỉ nhận tới 48 kHz. Nếu mất tiếng, chọn DSD về 44.1 kHz và chế độ PCM **Tương thích**.
- **Bluetooth** luôn có trong danh sách; chọn trước, ghép đôi sau.
- **KHI MỞ APP:** chọn đầu ra mặc định khi mở app.

**Stream không dây:** mục **STREAM KHÔNG DÂY** ▸ **Quét lại thiết bị** ▸ chọn thiết bị hoặc loa UPnP / OpenHome (ví dụ WiiM) hoặc **Google Cast**. Bài đang nghe chuyển sang thiết bị đó, giữ vị trí. Chọn lại đầu ra của TV/máy để quay về.
- App phát file gốc (không chuyển mã) cho thiết bị kéo về qua máy chủ HTTP nhỏ trong mạng LAN.
- Âm lượng chỉnh trên thiết bị nhận. Chưa hỗ trợ gapless khi stream. Cast có thể không phát được DSD/ALAC tuỳ thiết bị.

**Bit-perfect và hồ sơ thiết bị:** app có danh mục thiết bị và hộp thoại xác nhận cho USB/HDMI/S/PDIF/Bluetooth. Trạng thái "VERIFIED – CONFIGURATION" là xác minh theo cấu hình, **không phải phép đo toàn tuyến**. Chi tiết: [BITPERFECT.md](../BITPERFECT.md).

## 7. Cài đặt

Vào **Cài đặt** (biểu tượng bánh răng; điện thoại: mục Cài đặt ở thanh điều hướng). Các mục chính:

- **EQ (BỘ CÂN BẰNG):** 10 băng, cân bằng trái/phải, preamp. Khi EQ phẳng và cân bằng ở giữa, âm thanh đi thẳng, không xử lý. Khi nâng băng, app tự hạ độ lợi để tránh cắt đỉnh (nghe nhỏ hơn một chút nhưng không méo). Trên TV: ◂ ▸ chọn băng, OK rồi ▴ ▾ chỉnh.
- **PHÁT DSD:** DSD (DSF/DFF) được giải mã bằng phần mềm sang PCM 24-bit; chọn 44.1 / 88.2 / 176.4 kHz. Không có DSD gốc/DoP trên Android 8; DFF nén DST chưa hỗ trợ.
- **GIAO DIỆN / BỐ CỤC:** chọn bộ giao diện cho toàn app và màu tuỳ biến; chọn bố cục màn Đang phát.
- **HIỂN THỊ:** Tự động / FHD / 4K. TV Full HD thấy chữ nhỏ thì chọn FHD.
- **NGÔN NGỮ:** Tiếng Việt / English.
- **CHẠY NGẦM, TRANG CHỦ TV:** tuỳ chọn cho TV.
- **CHỐNG LƯU ẢNH MÀN HÌNH OLED:** tuỳ chọn dành cho màn OLED.
- **CẬP NHẬT ỨNG DỤNG, NHẬT KÝ LỖI, VỀ ỨNG DỤNG:** nằm cuối trang.

## 8. Danh sách phát, Yêu thích, Lịch sử

- **DS phát** (trên TV là mục riêng trên thanh điều hướng): tạo và quản lý playlist của bạn.
- **Yêu thích:** đánh dấu ♥ khi đang nghe; trên TV bấm **Menu** để thêm/bỏ yêu thích.
- **Lịch sử** và **Thói quen:** tự ghi các bài đã nghe.
- Nếu bạn đổi tên hoặc chuyển file, Yêu thích/Lịch sử tự theo đường dẫn mới khi chỉ có đúng một file khớp; mơ hồ thì app không làm gì và không xoá gì.
- Danh sách thông minh: Mới thêm, Nghe nhiều, Chưa nghe, Hi-Res, DSD, Ngẫu nhiên.

## 8b. Ảnh bìa và lời bài hát (không cần AI)
Cài đặt ▸ “Ảnh bìa & lời bài hát”.
- **Ảnh bìa bài đang phát** và **Album/thư mục chưa có ảnh bìa**: app tìm ở Deezer, iTunes, MusicBrainz/Cover Art Archive theo tên bài, nghệ sĩ, album, tên file (có dấu và không dấu); mỗi ảnh hiện nguồn, kích thước (px, KB) và độ khớp để bạn chọn. Trên điện thoại có thể sửa nội dung tìm.
- **Tìm lời bài hát theo tiêu đề** (LRCLIB): xem trước, so thời lượng rồi mới xác nhận.
- Mọi thứ chỉ lưu trong app, không ghi vào file nhạc, và chỉ sau khi bạn xác nhận. Tên bài/nghệ sĩ/album được gửi tới các dịch vụ trên khi bạn tìm.

## 9. Trợ lý AI (tuỳ chọn)

Mở từ menu **Trợ lý AI**. Mọi tính năng AI chỉ chạy khi bạn chủ động bấm. Để dùng, bạn tự nhập khoá API của dịch vụ AI (ví dụ Google Gemini, lấy tại https://aistudio.google.com/apikey); khoá được lưu mã hoá trên máy. Không có khoá thì app vẫn phát nhạc bình thường.

Tính năng gồm gợi ý nghe nhạc theo thời tiết, lễ hội, tâm trạng; tìm nhanh. (Chọn ảnh bìa và tìm lời bài hát KHÔNG dùng AI: xem “Ảnh bìa & lời bài hát” ở Cài đặt.) Khi dùng AI, tên bài/nghệ sĩ/album và các số đo có thể được gửi tới dịch vụ AI bạn chọn.

## 10. Điều khiển bằng remote TV

| Phím | Tác dụng |
|---|---|
| ◂ ▸ ▴ ▾ | Di chuyển giữa các mục |
| OK | Chọn / Phát – Tạm dừng |
| Menu | Thêm/bỏ Yêu thích |
| Back | Quay lại (về Thư viện) |

Một số bố cục Đang phát cho tua ±10 giây bằng ◂ ▸. Phím có thể khác theo bố cục và từng TV.

## 11. Xử lý sự cố

- **Không thấy nhạc:** kiểm tra đã cấp quyền đọc bộ nhớ; vào **Nguồn nhạc** bấm Quét lại; kiểm tra nguồn có đang được tick ở **⚙ Nguồn hiển thị**.
- **Thư mục DLNA/WiiM không mở được:** vào **Cài đặt ▸ Nhật ký lỗi**, tìm dòng `W/Folder` (chỉ rõ thư mục nào không mở được) rồi gửi cho nhà phát triển. Duyệt trực tiếp từ tên thiết bị ở thanh nguồn là cách thay thế.
- **Mất tiếng ở S/PDIF quang:** xem [mục 6](#6-đầu-ra-âm-thanh).
- **Loa UPnP tắt/bật lại:** app tự quét lại để lấy địa chỉ điều khiển mới; nếu vẫn lỗi, chọn lại thiết bị ở **Đầu ra**.
- **Không đăng nhập được Google Drive:** xem phần giới hạn ~100 tài khoản ở [mục 3](#google-drive), hoặc dùng Client ID riêng.
- **Quét chậm / báo cáo hiệu năng:** từ 3.1.6 mỗi lần quét bộ nhớ ghi một dòng `ScanMetrics` trong Nhật ký lỗi (chỉ có số, không có tên file). Gửi dòng này kèm loại USB và hệ file để giúp tối ưu.
- **Gửi lỗi:** Cài đặt ▸ **Nhật ký lỗi** (Xem / gửi nhật ký) cho phép xem và xuất nhật ký (nhật ký hiển thị theo ngôn ngữ giao diện).

## 12. Giới hạn đã biết

- Chưa có gapless thật trong mọi trường hợp: khi định dạng đổi giữa hai bài, bộ xuất âm thanh phải cấu hình lại và có thể có khoảng lặng ngắn.
- Chưa có DoP / DSD gốc; chưa có ReplayGain.
- Không có phương pháp xác minh bit-perfect toàn tuyến; USB DAC chưa được đo kiểm.
- Một số tính năng mới chưa được kiểm thử trên mọi thiết bị: đã thử chủ yếu trên TV (Sony Bravia 2015), WiiM Ultra và NAS MinimServer; điện thoại ít được thử hơn.

---

Bản quyền © 2026 Phan Kim Phụng. Xem [LICENSE](../LICENSE) và [THIRD_PARTY_LICENSES.md](../THIRD_PARTY_LICENSES.md). GitHub: https://github.com/PhungP
