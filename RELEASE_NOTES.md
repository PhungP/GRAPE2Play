# GRAPE2Play 3.8.6 — Ghi chú phát hành

**Chưa kiểm chứng trên thiết bị thật (chưa biên dịch và chưa chạy thử).**

- **Điện thoại — nhãn HI-RES:** chuyển sang góc dưới bên phải ảnh bìa của bài đang phát (mọi giao diện Đang phát trên điện thoại) và đổi thành nhãn vuông "Hi-Res AUDIO" màu vàng/đen, rộng khoảng 10% ảnh bìa. Nhãn chữ nhỏ cạnh thông tin file ở màn Glass được bỏ; nhãn chữ trong danh sách bài (Queue, Playlist, Thư viện) giữ nguyên. Điều kiện hiển thị không đổi (độ sâu bit PCM nguồn từ 24 trở lên); TV không có nhãn.
- **Giao diện Liquid Glass Hi-End (điện thoại và TV Liquid Glass):** chỉnh tông màu theo ảnh mẫu: nền đen ấm có quầng vàng ở góc dưới trái và góc trên phải, thêm hai dải lụa vàng mờ (ít đường vàng); khối kính tối và ấm hơn; mục/phân đoạn đang chọn là viên vàng có viền vàng; nút Phát và thanh tiến trình vàng sáng, đậm ấm hơn.
- **Độ bo góc:** giảm còn khoảng một nửa ở mọi thành phần của giao diện Liquid Glass (khối kính, thanh điều hướng, viên chọn, nút, ảnh bìa). Bố cục không đổi; TV Classic không đổi.
- Không thay đổi phát nhạc, giải mã, DSP, UPnP, Cast, NAS hay quét thư viện.

<!-- EN -->
# GRAPE2Play 3.8.6 — Release notes

**Not tested on real devices (not built or run yet).**

- **Phone — HI-RES label:** moved to the bottom-right corner of the current track's cover art (all phone Now Playing looks) and replaced by a square gold/black "Hi-Res AUDIO" badge, about 10% of the cover width. The small text label next to the file info on the Glass screen is removed; the text label in track rows (Queue, Playlist, Library) is unchanged. Display rule is unchanged (source PCM bit depth of 24 or more); no label on TV.
- **Liquid Glass Hi-End look (phone and TV Liquid Glass):** colour tone adjusted to the reference image: warm black background with gold glows at the bottom-left and top-right plus two soft gold silk bands (few gold lines); darker, warmer glass panels; the selected item/segment is a gold pill with a gold outline; brighter, warmer gold Play button and progress bar.
- **Corner rounding:** reduced to about half on every component of the Liquid Glass look (glass panels, navigation bars, selection pills, buttons, cover art). Layout is unchanged; TV Classic is unchanged.
- No change to playback, decoding, DSP, UPnP, Cast, NAS or library scanning.

---

# GRAPE2Play 3.8.5 — Ghi chú phát hành

**Chưa kiểm chứng trên TV thật và màn AMOLED thật (chỉ có unit test, build và ảnh chụp emulator điện thoại).**

- **Điện thoại — nhãn HI-RES:** hiện cạnh thông tin file ở màn Đang phát và trong hàng bài (Queue, Playlist, Thư viện) khi độ sâu bit PCM của file nguồn từ 24 trở lên (WAV/FLAC/ALAC/AIFF; 32-bit float chỉ khi header xác nhận). MP3/AAC, DSD, 16-bit hoặc thiếu thông tin: không có nhãn. Không dựa vào sample rate, tên file hay đầu ra DAC/DSP. Nhãn chỉ nêu thông số của file, không chứng minh bản thu gốc chất lượng cao; độc lập với Bit-perfect. TV không có nhãn mới.
- **Giao diện:** nền đen thuần rộng hơn, vàng champagne sáng và rõ hơn, chữ tương phản hơn, bỏ khối kính sau dãy nút phát (điện thoại); TV chỉ đổi màu, bố cục và điều khiển giữ nguyên.
- Bao gồm các sửa menu nhanh của bài hát (nhấn giữ chuột) của 3.8.4. Chưa thử lại trên chuột/TV thật.
- Không thay đổi phát nhạc, giải mã, DSP, UPnP, Cast, NAS hay quét thư viện.

<!-- EN -->
# GRAPE2Play 3.8.5 — Release notes

**Not tested on a real TV or AMOLED screen (unit tests, build and phone-emulator screenshots only).**

- **Phone — HI-RES label:** shown next to the file info on Now Playing and in track rows (Queue, Playlist, Library) when the source file's PCM bit depth is 24 or more (WAV/FLAC/ALAC/AIFF; 32-bit float only if the header confirms it). MP3/AAC, DSD, 16-bit or missing info: no label. It never relies on sample rate, file name or DAC/DSP output. The label only describes the file's parameters, it does not prove a high-quality original recording; it is independent of Bit-perfect. No new label on TV.
- **Look:** larger pure-black background, brighter and clearer champagne gold, higher text contrast, no glass block behind the transport buttons (phone); TV only gets the colours, layout and controls are unchanged.
- Includes the 3.8.4 track quick-menu (mouse long-press) fixes. Not re-tested on a real mouse/TV.
- No change to playback, decoding, DSP, UPnP, Cast, NAS or library scanning.

---

# GRAPE2Play 3.8.4 — Ghi chú phát hành (bản thử nghiệm cho cộng đồng)

**Chưa kiểm chứng trên thiết bị thật (chỉ có unit test và build). Mong bạn thử và báo lỗi.**

- **Điện thoại, màn Đang phát (giao diện Glass và kiểu 1–3):** nhãn Bit-perfect chỉ hiện khi trạng thái là VERIFIED; NOT VERIFIED / UNKNOWN / NOT BIT-PERFECT được ẩn hẳn. Khi hiện, nhãn cùng hàng và căn giữa theo chiều dọc với thông tin file; khi ẩn, thông tin file nằm chính giữa. TV và cách xác minh không đổi.
- **Menu nhanh của bài hát (nhấn giữ chuột):** làm lại cách đóng menu: nền tảng không còn tự đóng menu theo chạm; chỉ đóng khi chọn mục, nhấn ra ngoài (đủ nhấn và nhả) hoặc Back. Chưa thử trên chuột/TV thật. Nếu vẫn lỗi, gửi Nhật ký (các dòng "TrackMenu") kèm cách bạn nhả chuột.
- Không thay đổi phát nhạc, giải mã, DSP, UPnP, Cast, NAS hay quét thư viện.

<!-- EN -->
# GRAPE2Play 3.8.4 — Release notes (community test build)

**Not tested on real devices (unit tests and build only). Please test and report issues.**

- **Phone Now Playing (Glass theme and styles 1–3):** the Bit-perfect label shows only when the status is VERIFIED; NOT VERIFIED / UNKNOWN / NOT BIT-PERFECT are fully hidden. When shown it sits on the same row as the file info, vertically centred; when hidden the file info is centred. TV and the verification logic are unchanged.
- **Track quick menu (mouse long-press):** reworked dismissal: the platform no longer closes the menu on touch; it closes only on choosing an item, an outside press (full press and release) or Back. Not tested on a real mouse/TV. If it still fails, share the Log (the "TrackMenu" lines) and how you released the button.
- No change to playback, decoding, DSP, UPnP, Cast, NAS or library scanning.

---

# GRAPE2Play 3.8.3 — Ghi chú phát hành

**Chưa kiểm chứng trên thiết bị thật (chỉ có unit test và build).**

- **Menu nhanh của bài hát (nhấn giữ chuột):** sửa lại để nhả chuột không làm menu tự đóng dù giữ lâu bao nhiêu (3.8.2 chỉ chống được khi nhả trong chưa đầy 1 giây). Cách sửa dựa trên suy luận về sự kiện nhả chuột của Android, chưa thử bằng chuột thật.
- Không thay đổi phát nhạc, giải mã, DSP, UPnP, Cast, NAS hay quét thư viện.

<!-- EN -->
# GRAPE2Play 3.8.3 — Release notes

**Not tested on real devices (unit tests and build only).**

- **Track quick menu (mouse long-press):** reworked so releasing the button no longer closes the menu however long it was held (3.8.2 only covered releases within about a second). Based on reasoning about Android's mouse-release handling; not tried with a real mouse.
- No change to playback, decoding, DSP, UPnP, Cast, NAS or library scanning.

---

# GRAPE2Play 3.8.2 — Ghi chú phát hành

**Chưa kiểm chứng trên thiết bị thật (chỉ có unit test và build).**

- **Màn Đang phát, danh sách phát:** nhấn giữ chuột vào một bài hiện menu nhanh, nhả chuột không còn làm menu tự đóng.
- **Công cụ tìm ảnh bìa:** bỏ chữ "Mở"; bấm hoặc chọn cả ô menu để mở.
- Không thay đổi phát nhạc, giải mã, DSP, UPnP, Cast, NAS hay quét thư viện.

<!-- EN -->
# GRAPE2Play 3.8.2 — Release notes

**Not tested on real devices (unit tests and build only).**

- **Now Playing, queue:** long-pressing a track with the mouse opens the quick menu; releasing the button no longer closes it.
- **Cover-art tools:** the "Open" label is gone; click or select the whole menu card to open it.
- No change to playback, decoding, DSP, UPnP, Cast, NAS or library scanning.

---

# GRAPE2Play 3.8.1 — Ghi chú phát hành

**Chưa kiểm chứng trên thiết bị thật và chưa thử với tài khoản Google Drive / OneDrive thật (chỉ có unit test và build).**

- **Quét lười đổi được ngay khi đang đăng nhập:** mỗi nguồn Drive/OneDrive đã thêm có dòng "☐/☑ Quét lười" ở màn Nguồn; bấm là đổi chế độ, không cần đăng xuất/đăng nhập lại (giữ token, thư mục gốc, cache). Tắt Quét lười có hộp xác nhận vì sẽ quét đầy đủ lại.
- **Sửa app sập khi duyệt/quét "Được chia sẻ với tôi":** danh sách thư mục có thể chứa id trùng (nhiều shortcut cùng đích, cùng mục do nhiều người chia sẻ) làm danh sách giao diện sập; nay loại id trùng và bỏ qua mục thiếu id thay vì làm hỏng cả danh sách.
- Không thay đổi phát nhạc, giải mã, DSP, UPnP, Cast, NAS hay giao diện.

<!-- EN -->
# GRAPE2Play 3.8.1 — Release notes

**Not tested on real devices or with a real Google Drive / OneDrive account (unit tests and build only).**

- **Lazy Scan can be switched while signed in:** each added Drive/OneDrive source has a "☐/☑ Lazy scan" row on the Sources screen; tap to change mode, no sign-out/sign-in needed (token, root folders and cache are kept). Turning it off asks for confirmation because it triggers a full scan.
- **Fixed crash when browsing/scanning "Shared with me":** folder lists could contain duplicate ids (several shortcuts to one target, the same item shared by several people), crashing the UI list; duplicates are now removed and entries without an id are skipped instead of failing the whole listing.
- No change to playback, decoding, DSP, UPnP, Cast, NAS or UI.

---

# GRAPE2Play 3.8.0 — Ghi chú phát hành

**Chưa kiểm chứng trên thiết bị thật và chưa thử với tài khoản Google Drive / OneDrive thật (chỉ có unit test trên Drive giả và build).**

- **Quét lười cho Google Drive và OneDrive (tuỳ chọn nâng cao):** khi thêm Drive có mục "Chế độ quét thư viện". "Quét đầy đủ" vẫn là mặc định và không đổi; nguồn Drive đã có giữ nguyên chế độ cũ. "Quét lười" chỉ tải cấp thư mục đầu, danh sách bài của từng thư mục được truy vấn khi bạn mở thư mục đó (không quét đệ quy cả Drive). Có cache khôi phục sau khi mở lại app, nút Làm mới / Thử lại, trạng thái đang tải / trống / lỗi. Có thể đổi chế độ ở nút "Sửa" của nguồn mà không mất đăng nhập. Album / Nghệ sĩ / Thể loại của nguồn lười chỉ gồm các thư mục đã mở.
- **Điện thoại, hộp thoại Về ứng dụng và vài hộp thoại khác:** hết lỗi chữ bị nhân đôi/chồng lên nội dung phía sau (nền hộp thoại trước đây trong suốt ở giao diện Liquid Glass); nút Đóng rõ ràng hơn.
- **Điện thoại, màn cấu hình nguồn (FTP, đăng nhập Drive/OneDrive):** hàng nút tự xuống dòng thay vì bị ép thành viên vàng không chữ; bàn phím không che ô nhập (thêm imePadding); nút Phát / Trộn / Ngẫu nhiên không bị cắt chữ.
- Không thay đổi phát nhạc, giải mã, DSP, UPnP, Cast, NAS, quét đầy đủ hay giao diện TV Classic.

<!-- EN -->
# GRAPE2Play 3.8.0 — Release notes

**Not tested on real devices and not tried with a real Google Drive / OneDrive account (unit tests on a fake Drive and build only).**

- **Lazy Scan for Google Drive and OneDrive (advanced option):** adding a Drive now shows "Library scan mode". "Standard scan" is still the default and unchanged; existing Drive sources keep their old behavior. "Lazy scan" loads only the first folder level and queries each folder's tracks when you open it (no recursive scan of the whole Drive). It has a cache that survives app restarts, Refresh / Retry, and loading / empty / error states. You can change the mode from the source's "Edit" button without losing your sign-in. Album / Artist / Genre for a lazy source only include folders you have opened.
- **Phone, About dialog and a few other dialogs:** no more doubled text or content showing through from behind (the dialog background used to be transparent in Liquid Glass); clearer Close button.
- **Phone, source setup screens (FTP, Drive/OneDrive sign-in):** button rows wrap instead of squeezing into an empty gold pill; the keyboard no longer covers inputs (imePadding added); the Play / Mix / Shuffle buttons are no longer clipped.
- No change to playback, decoding, DSP, UPnP, Cast, NAS, standard scan or the TV Classic UI.

---

# GRAPE2Play 3.7.1 — Ghi chú phát hành

**Chưa kiểm chứng trên thiết bị thật sau thay đổi này (chỉ có unit test và build).**

- **Điện thoại, màn Đang phát (dọc):** toàn bộ nội dung vừa một màn hình, không còn bị cắt hàng nút Yêu thích / Đầu ra / Thông tin / Danh sách; ảnh bìa tự co theo chiều cao còn lại. Dòng trạng thái tín hiệu ("NOT BIT-PERFECT ⓘ" hoặc tương đương) nay nằm cùng dòng với thông tin file.
- **TV Liquid Glass:** trở lại thanh menu bên trái dạng kính (bỏ thanh ngang phía trên của 3.7.0) và bố cục ảnh bìa như Classic.
- Không thay đổi phát nhạc, giải mã, DSP, UPnP, Cast, NAS hay quét thư viện.

<!-- EN -->
# GRAPE2Play 3.7.1 — Release notes

**Not tested on real devices after this change (unit tests and build only).**

- **Phone, Now Playing (portrait):** everything now fits one screen; the Favorite / Output / Info / Queue row is no longer cut off, and the artwork shrinks to the remaining height. The signal status ("NOT BIT-PERFECT ⓘ" or similar) now shares the line with the file info.
- **TV Liquid Glass:** back to the glass side menu on the left (the 3.7.0 top bar is removed) and the Classic artwork layout.
- No change to playback, decoding, DSP, UPnP, Cast, NAS or library scanning.

---

# GRAPE2Play 3.7.0 — Ghi chú phát hành

**Chưa kiểm chứng trên thiết bị thật sau thay đổi này (chỉ có unit test và build); giao diện mới chưa được xem trên TV/điện thoại.**

- **Giao diện mới "Liquid Glass Hi-End"** (đen sang trọng + vàng champagne, kính bán trong suốt). Báo cáo chi tiết: `docs/LIQUID_GLASS_REPORT.md`.
- **Điện thoại:** đây là giao diện duy nhất; các giao diện cũ không còn hiển thị trên điện thoại (cài đặt cũ không bị xoá). Màn Đang phát, Thư viện, Cài đặt, Nguồn, Đầu ra, mini-player và thanh điều hướng đều theo giao diện mới. Chọn "Giảm hiệu ứng" trong Cài đặt nếu máy yếu (tự bật trên máy RAM thấp).
- **TV:** Classic vẫn là mặc định và không đổi. Có thể chọn "Liquid Glass Hi-End" ở Cài đặt ▸ Giao diện: thanh điều hướng nằm phía trên, ảnh bìa bên trái, thông tin bên phải.
- **Thông tin file nhạc:** hiển thị một dòng, ví dụ "♫ FLAC · 16-bit / 44.1 kHz", thay cho các viên thuốc, ở giao diện Liquid Glass và các giao diện điện thoại/Cổ điển. Đây là định dạng file, không phải tuyên bố Bit-perfect.
- Không thay đổi phát nhạc, giải mã, DSP, UPnP, Cast, NAS hay quét thư viện. Chưa có kiểm thử hồi quy trên thiết bị thật.

<!-- EN -->
# GRAPE2Play 3.7.0 — Release notes

**Not tested on real devices after this change (unit tests and build only); the new layout has not been viewed on a TV/phone.**

- **New "Liquid Glass Hi-End" look** (luxury black + champagne gold, translucent glass). Details: `docs/LIQUID_GLASS_REPORT.md`.
- **Phone:** this is now the only look; the older looks are no longer shown on phones (saved settings are not deleted). Now Playing, Library, Settings, Sources, Output, the mini-player and the navigation bar follow the new look. Choose "Reduced effects" in Settings on weaker devices (turns on automatically on low-RAM devices).
- **TV:** Classic remains the default and is unchanged. "Liquid Glass Hi-End" can be chosen in Settings ▸ Appearance: navigation bar on top, artwork on the left, info on the right.
- **Track file info:** shown as one line, e.g. "♫ FLAC · 16-bit / 44.1 kHz", instead of pills, in Liquid Glass and the phone/Classic looks. This is the file format, not a Bit-perfect claim.
- No change to playback, decoding, DSP, UPnP, Cast, NAS or library scanning. No regression testing on real devices yet.

---

# GRAPE2Play 3.6.3 — Ghi chú phát hành

**Chưa kiểm chứng trên thiết bị thật sau thay đổi này (chỉ có unit test và build); giao diện mới chưa được xem trên TV/điện thoại.**

- **Hộp "Thông tin bài hát":** kích thước bằng cửa sổ Phổ tần. Ô lời bài hát thu nhỏ khi bài có lời và bỏ hẳn khi không có lời.
- **Liquid Glass:** nền hộp thoại tối hơn nên chữ trắng dễ đọc (áp dụng cho các hộp thoại Thông tin, Ảnh bìa, Tìm nhanh).
- **TV:** bỏ nút Đầu ra ở màn Đang phát (vẫn đổi đầu ra ở mục "Đầu ra" của thanh bên).
- **Điện thoại:** nút Đầu ra và Thông tin chuyển xuống hàng dưới cùng Yêu thích, Danh sách; hàng Phát/Dừng còn 5 nút.

<!-- EN -->
# GRAPE2Play 3.6.3 — Release notes

**Not tested on real devices after this change (unit tests and build only); the new layout has not been viewed on a TV/phone.**

- **"Track info" box:** same size as the Spectrum window. The lyrics pane is smaller when the track has lyrics and removed when it has none.
- **Liquid Glass:** darker dialog background so white text is easier to read (applies to the Info, Cover art and Quick search dialogs).
- **TV:** removed the Output button on Now Playing (output can still be changed from the side bar's "Output").
- **Phone:** Output and Info moved to the lower row with Favorite and Queue; the Play/Pause row has 5 buttons again.

---

# GRAPE2Play 3.6.2 — Ghi chú phát hành

**Chưa kiểm chứng trên thiết bị thật sau thay đổi này (chỉ có unit test và build); giao diện mới chưa được xem trên TV/điện thoại.**

- **Màn Đang phát (TV và điện thoại, giao diện mặc định):** bỏ nút Phổ tần và Tìm ảnh bìa. Nút Thông tin thành biểu tượng chữ i, nút Đầu ra thành biểu tượng loa, cả hai nằm ở hai đầu hàng nút Phát/Dừng. Phổ tần và Tìm ảnh bìa vẫn mở được từ hộp Thông tin (bấm chữ i). Các giao diện Nhôm, SciFi, Sym giữ nguyên bố cục.

<!-- EN -->
# GRAPE2Play 3.6.2 — Release notes

**Not tested on real devices after this change (unit tests and build only); the new layout has not been viewed on a TV/phone.**

- **Now Playing (TV and phone, default skin):** removed the Spectrum and Find cover art buttons. Info is now an "i" icon and Output a speaker icon, both at the ends of the Play/Pause row. Spectrum and Find cover art are still reachable from the Info box (tap the "i"). The Aluminium, SciFi and Sym skins keep their layouts.

---

# GRAPE2Play 3.6.1 — Ghi chú phát hành

**Chưa kiểm chứng trên thiết bị thật sau thay đổi này (chỉ có unit test và build). Nguyên nhân crash khi mở nhạc từ mục "Được chia sẻ với tôi" vẫn chưa xác định được; bản này chỉ gia cố, chưa chắc đã hết.**

- **Ảnh bìa thư mục được chia sẻ:** lỗi tải ảnh tạm thời (mạng, 403, nguồn đang bận) không còn bị nhớ vĩnh viễn là "không có ảnh"; app nghỉ 20 giây rồi thử lại. Nếu Google chặn tải file vì vượt hạn mức thì vẫn chưa có ảnh cho tới khi hạn mức được mở (thường ~24 giờ).
- **Google Drive vượt hạn mức tải / cấm tải:** phát nhạc báo lỗi ngay, không thử lại vô ích 2 lần.
- **Gia cố chống sập:** luồng đọc HTTP bị đóng giữa chừng không còn gây NullPointerException; tác vụ nền của thư viện lỗi bất ngờ chỉ ghi log; thẻ nhạc hỏng gây hết bộ nhớ chỉ làm hỏng một file.
- **"Scanning" lâu:** mở app lại trong vòng 10 phút sau một lần quét bộ nhớ đầy đủ thì không quét lại lúc khởi động (nhạc mới chép vào sẽ hiện sau khi bấm "Quét lại"). "Quét lại" và cắm USB vẫn quét ngay. Chưa đo tốc độ quét trên thiết bị.
- **Phổ tần:** cửa sổ lớn hơn; biểu đồ không còn phóng to khi phân tích xong; thêm phần "Nhận xét phổ tần" (tần số cắt, gợi ý nguồn gốc MP3/AAC/upsample — chỉ là gợi ý, kiểm tra trên dữ liệu tổng hợp).
- **Hộp "Thông tin":** đổi tên từ "Thông tin & lời"; thêm nút Phổ tần và "Tìm ảnh bìa" (đã bỏ nút "Tìm lời" thừa từ 3.6.0). Nút Phổ tần/Tìm ảnh bìa cũng nằm ngay trên màn Đang phát (TV, điện thoại).
- **Tìm nhanh:** bỏ khỏi thanh bên/menu ngoài; chỉ còn trong Thư viện.
- **Điện thoại:** các nút thông số nhạc bo tròn, tinh tế hơn.

<!-- EN -->
# GRAPE2Play 3.6.1 — Release notes

**Not tested on real devices after this change (unit tests and build only). The cause of the crash when opening music from "Shared with me" is still unidentified; this release only hardens, and may not fully fix it.**

- **Shared-folder cover art:** transient load failures (network, 403, busy source) are no longer remembered forever as "no art"; the app waits 20 s and retries. If Google blocks the file's download quota there is still no art until the quota resets (usually ~24 h).
- **Google Drive download quota / downloads disabled:** playback reports the error immediately instead of pointlessly retrying twice.
- **Crash hardening:** an HTTP reader closed mid-read no longer throws NullPointerException; unexpected background library errors are only logged; a corrupt tag causing out-of-memory only spoils that one file.
- **Long "Scanning":** reopening the app within 10 minutes of a full storage scan no longer rescans at startup (new files appear after tapping "Rescan"). "Rescan" and USB insertion still scan immediately. Scan speed not measured on a device.
- **Spectrum:** larger window; the chart no longer zooms when analysis finishes; new "Spectrum notes" (cutoff frequency, hints such as MP3/AAC/upsampled — hints only, tested on synthetic data).
- **"Info" box:** renamed from "Info & lyrics"; added Spectrum and "Find cover art" buttons (and removed the leftover "Find lyrics" button from 3.6.0). Both buttons are also on the Now Playing screen (TV, phone).
- **Quick search:** removed from the side bar/outer menus; now only in the Library.
- **Phone:** the audio-spec chips are rounder and more refined.

---

# GRAPE2Play 3.6.0 — Music Edition — Ghi chú phát hành

**Bản Music Edition: tập trung nghe nhạc. Đã gỡ WebDAV, tìm lời bài hát qua mạng và trợ lý AI.** Cùng applicationId `com.grape.play` và cùng khoá ký với 3.5.5 — cài đè lên bản cũ, giữ thư viện, playlist, yêu thích.

**Chưa được kiểm chứng trên NAS, USB, Cast hay thiết bị thật sau thay đổi này; chỉ có unit test (test lõi 10414/0), build và một lần mở app trên emulator. Âm thanh, decoder, quét thư viện không bị sửa.**

- **Đã gỡ:** WebDAV; tìm lời qua LRCLIB; trợ lý AI (hỏi/tạo playlist, AI DJ, gợi ý, giới thiệu, dọn thư viện, dịch lời, Buổi thử dàn, màn hình chờ AI) và khoá API.
- **Giữ nguyên:** Tìm nhanh (cục bộ, có giọng nói), Playlist đã lưu, sửa tag/tên thư mục đã duyệt, đọc lời từ `.lrc`/`.txt`/tag và lời đã lưu, tìm ảnh bìa.
- **Nguồn WebDAV đã thêm:** không bị xoá nhưng bị ẩn và không quét; bài `dav://` trong hàng đợi cũ sẽ báo lỗi khi phát.
- **Lần chạy đầu:** xoá cài đặt và khoá API của AI cũ trên máy.
- Sửa bộ đếm kết nối mượn của nhóm kết nối FTP (đếm dư khi tranh chấp luồng; chỉ ảnh hưởng số liệu thống kê, từng làm một test chập chờn).
- Kích thước: APK −155.706 B (−0,88%) so với 3.5.5 (build không ký, cùng điều kiện).

<!-- EN -->
# GRAPE2Play 3.6.0 — Music Edition — Release notes

**Music Edition: focused on listening. WebDAV, online lyrics search and the AI assistant have been removed.** Same applicationId `com.grape.play` and signing key as 3.5.5 — installs over the old version and keeps your library, playlists and favorites.

**Not tested on a NAS, USB, Cast or real devices after this change; only unit tests (core 10414/0), build and one app launch on an emulator. Audio, decoders and library scanning were not modified.**

- **Removed:** WebDAV; LRCLIB lyrics search; the AI assistant (ask/create playlist, AI DJ, suggestions, info, library cleanup, lyrics translation, speaker test set, AI screensaver) and API keys.
- **Kept:** Quick search (local, with voice), saved playlists, approved tag/folder-name fixes, lyrics from `.lrc`/`.txt`/tags and saved lyrics, cover art search.
- **Existing WebDAV sources:** not deleted but hidden and not scanned; `dav://` tracks in an old queue will report an error when played.
- **First launch:** deletes the old AI settings and API keys on the device.
- Fixed the FTP connection pool's leased-connection counter (over-counted under thread contention; statistics only, it made one test flaky).
- Size: APK −155,706 B (−0.88%) vs 3.5.5 (unsigned builds, same conditions).

---

# GRAPE2Play 3.5.5 — Ghi chú phát hành

**Sửa thư mục FTP có dấu [ ] ( ) * ? trong tên (vd. "Album … [24bit-96kHz]") hiện trống dù có file.** Cùng applicationId `com.grape.play` và cùng khoá ký với 3.5.4.

**Chưa được thử trên NAS thật sau bản sửa này; chỉ có unit test với máy chủ FTP giả (mô phỏng kiểu glob) và biên dịch. Nguyên nhân là suy luận từ log, chưa xác nhận trên Synology.**

- **FTP/FTPS:** liệt kê thư mục bằng CWD rồi MLSD/LIST không đối số, vì một số máy chủ (ProFTPD…) coi đối số là mẫu glob nên tên có `[ ]` trả danh sách rỗng. Nếu CWD thất bại thì dùng đường dẫn như trước.
- Thêm test cây A/X/1/Album/Đĩa (mọi cấp hiện file và thư mục con).
- Không đổi âm thanh, UPnP, SMB, WebDAV.

<!-- EN -->
# GRAPE2Play 3.5.5 — Release notes

**Fixes FTP folders with [ ] ( ) * ? in the name (e.g. "Album … [24bit-96kHz]") showing empty although they contain files.** Same applicationId `com.grape.play` and signing key as 3.5.4.

**Not tested on a real NAS after this change; only unit tests with a fake FTP server (simulating glob behaviour) and build. The cause is inferred from logs, not confirmed on a Synology.**

- **FTP/FTPS:** folders are listed with CWD followed by argument-less MLSD/LIST, because some servers (ProFTPD…) treat the argument as a glob pattern so names with `[ ]` return an empty list. If CWD fails, the path is used as before.
- Added an A/X/1/Album/Disc tree test (every level shows files and subfolders).
- No change to audio, UPnP, SMB or WebDAV.

---

# GRAPE2Play 3.5.4 — Ghi chú phát hành

**Google Drive/OneDrive nguồn lớn không còn quét hàng giờ; FTP mở thư mục lồng nhau không còn bị bỏ qua.** Cùng applicationId `com.grape.play` và cùng khoá ký với 3.5.3.

**Chưa được thử với Drive thật (30.000 bài) hay NAS/thiết bị thật sau bản sửa này; chỉ có unit test, mô phỏng và biên dịch. Phần đọc thẻ khi mở thư mục không có test tự động. Ngưỡng 2000 file là số chọn, chưa có số đo.**

- **Drive/OneDrive/link có trên 2000 file:** quét chỉ liệt kê tên, kích thước, ngày sửa (không tải đầu từng file). Mở thư mục nào thì chỉ đọc thẻ nhạc các file trực tiếp trong đó còn thiếu thẻ, theo lô; mở thư mục khác thì việc đọc dừng và làm tiếp khi mở lại. Thẻ đã cache còn khớp được giữ. Nguồn từ 2000 file trở xuống quét như cũ.
- **Với nguồn lớn,** Album/Nghệ sĩ/Tìm kiếm chỉ có thẻ đầy đủ ở các thư mục đã mở.
- **FTP:** mở thư mục mới thì việc đọc thẻ của thư mục cũ tự dừng (trước đây thư mục con có thể bị bỏ qua sau 60 giây vì "nguồn đang bận").
- Không đổi âm thanh, UPnP, SMB, WebDAV.

<!-- EN -->
# GRAPE2Play 3.5.4 — Release notes

**Large Google Drive/OneDrive sources no longer scan for hours; opening nested FTP folders is no longer skipped.** Same applicationId `com.grape.play` and signing key as 3.5.3.

**Not tested with a real Drive (30,000 tracks) or a real NAS/device after this change; only unit tests, simulation and build. Tag reading on folder open has no automated test. The 2000-file threshold is a chosen value, not measured.**

- **Drive/OneDrive/link sources over 2000 files:** scanning only lists names, sizes and dates (no per-file header download). Opening a folder reads tags only for files directly in it that still lack tags, in batches; opening another folder stops that work and it resumes when you return. Cached tags that still match are kept. Sources of 2000 files or fewer scan as before.
- **For large sources,** Album/Artist/Search have full tags only for folders you have opened.
- **FTP:** opening a new folder stops tag reading of the previous one (before, a subfolder could be skipped after 60 s as "source busy").
- No change to audio, UPnP, SMB or WebDAV.

---

# GRAPE2Play 3.5.3 — Ghi chú phát hành

**Sửa lỗi: nguồn FTP/FTPS vừa thêm hiện "Không tìm thấy nhạc" và không thấy thư mục con.** Cùng applicationId `com.grape.play` và cùng khoá ký với 3.5.2.

**Chưa được thử trên NAS thật sau bản sửa này; chỉ có unit test, mô phỏng và biên dịch. Không có test giao diện (Compose); cuộn/focus trên Android TV chưa kiểm.**

- **Nguyên nhân (từ log máy thật):** thêm nguồn chỉ liệt kê thư mục gốc, nên chưa có bài nào; màn Thư viện coi như trống và không vẽ màn Thư mục. Lỗi có từ 3.5.1.
- **Sửa:** ở tab Thư mục, nếu có nguồn FTP/FTPS đang hiện thì luôn hiện màn Thư mục (điện thoại và TV), kể cả khi chưa có bài nào, để thấy và mở các thư mục con.
- Không đổi âm thanh, UPnP, SMB, WebDAV, Google Drive.

<!-- EN -->
# GRAPE2Play 3.5.3 — Release notes

**Fix: a newly added FTP/FTPS source showed "No music found" and no subfolders.** Same applicationId `com.grape.play` and signing key as 3.5.2.

**Not tested on a real NAS after this fix; only unit tests, simulation and build. No Compose UI tests; scrolling/focus on Android TV unchecked.**

- **Cause (from a real-device log):** adding a source lists only the root folder, so there were no tracks yet; the Library screen treated that as empty and never drew the Folders view. Present since 3.5.1.
- **Fix:** on the Folders tab, if an FTP/FTPS source is shown, the Folders view is always drawn (phone and TV), even with no tracks, so you can see and open subfolders.
- No change to audio, UPnP, SMB, WebDAV or Google Drive.

---

# GRAPE2Play 3.5.2 — Ghi chú phát hành

**Bản bổ sung test và tài liệu cho FTP/FTPS; không đổi hành vi ứng dụng.** Cùng applicationId `com.grape.play` và cùng khoá ký với 3.5.1.

**Chưa được thử trên NAS thật (Synology…) hay thiết bị thật (TV/điện thoại); chỉ có unit test (máy chủ FTP giả, không có TLS), mô phỏng và biên dịch. FTPS chưa có test tự động.**

- Thêm test cho lỗi khi mở thư mục FTP: không có quyền đọc, thư mục rỗng, timeout, NAS tắt rồi bật lại, refresh lặp không nhân bản dữ liệu.
- Thêm test so phiên bản cho bộ cập nhật (tag `v3.5.x` so với `versionName`).
- Thêm `docs/FTP_NAS_TEST_CHECKLIST.md`: checklist thử thủ công trên NAS.
- Sửa tài liệu cũ (README, RELEASE_READINESS còn ghi 3.3.0). Bộ cập nhật không ghi cứng phiên bản.
- Còn tồn tại: "Làm mới toàn bộ" chưa có trần thời gian (chỉ dừng thủ công bằng "Dừng quét").

<!-- EN -->
# GRAPE2Play 3.5.2 — Release notes

**Tests and docs for FTP/FTPS; no change in app behaviour.** Same applicationId `com.grape.play` and signing key as 3.5.1.

**Not tested on a real NAS (Synology…) or real devices (TV/phone); only unit tests (fake FTP server, no TLS), simulation and build. FTPS has no automated test.**

- Added tests for FTP folder-open failures: permission denied, empty folder, timeout, NAS off then on, repeated refresh without duplicates.
- Added a version-comparison test for the updater (`v3.5.x` tag vs `versionName`).
- Added `docs/FTP_NAS_TEST_CHECKLIST.md`: manual NAS test checklist.
- Fixed stale docs (README and RELEASE_READINESS still said 3.3.0). The updater hard-codes no version.
- Known: "Refresh everything" has no time cap (stop manually with "Stop scan").

---

# GRAPE2Play 3.5.1 — Ghi chú phát hành

**FTP/FTPS: bỏ hẳn việc quét cả cây NAS. Thêm nguồn chỉ liệt kê thư mục gốc; mỗi thư mục chỉ được liệt kê và đọc thẻ nhạc khi bạn mở nó.** Cùng applicationId `com.grape.play` và cùng khoá ký với 3.5.0.

**Chưa được thử trên NAS thật (Synology…) hay thiết bị thật (TV/điện thoại); chỉ có unit test (máy chủ FTP giả), mô phỏng và biên dịch. FTPS chưa thử với bất kỳ máy chủ nào. Chưa có Compose UI test; cuộn/focus trên Android TV chưa kiểm.**

- **Vì sao:** log từ máy thật cho thấy 3.5.0 vẫn duyệt đệ quy cả NAS khi thêm nguồn (12.637 lệnh MLSD, hơn 30 phút, chưa xong). Bản này bỏ cách đó.
- **Thêm nguồn / sửa nguồn / "Quét lại" (từng nguồn hoặc tất cả):** với FTP/FTPS chỉ liệt kê thư mục gốc — một lệnh MLSD (hoặc LIST nếu máy chủ không có MLSD); không đệ quy, không đọc thẻ nhạc, không SIZE/MDTM/RETR.
- **Màn Thư mục:** thư mục chưa quét vẫn hiện (nhãn "Chưa mở" / "Đang cập nhật…" / "Trống"). Mở thư mục nào chỉ liệt kê đúng thư mục đó và đọc thẻ các file nằm trực tiếp trong đó; thư mục con không bị đụng. "↻ Làm mới" làm mới đúng thư mục đang mở.
- **Danh sách thư mục con được lưu** (cache khôi phục sau khi khởi động lại, không quét lại NAS). Cache 3.5.0 đọc được, không mất bài.
- **Trang Nguồn:** nút mới **"Làm mới toàn bộ"** cho FTP/FTPS, có khung xác nhận; chỉ khi bấm xác nhận mới duyệt cả NAS.
- **Album/Nghệ sĩ/Thể loại/Tìm kiếm** chỉ có dữ liệu của thư mục đã mở.
- Không đổi âm thanh, UPnP, SMB, WebDAV, Google Drive.

<!-- EN -->
# GRAPE2Play 3.5.1 — Release notes

**FTP/FTPS: whole-NAS scanning is gone. Adding a source lists only the root folder; each folder is listed and its tags read only when you open it.** Same applicationId `com.grape.play` and signing key as 3.5.0.

**Not tested on a real NAS (Synology…) or real devices (TV/phone); only unit tests (fake FTP server), simulation and build. FTPS has not been tested with any server. No Compose UI tests; scrolling/focus on Android TV is unchecked.**

- **Why:** a log from a real device showed 3.5.0 still walked the whole NAS when adding a source (12,637 MLSD commands, over 30 minutes, unfinished). This version removes that.
- **Add / edit / "Rescan" (one source or all):** for FTP/FTPS this lists only the root folder — one MLSD (or LIST if the server has no MLSD); no recursion, no tag reads, no SIZE/MDTM/RETR.
- **Folders screen:** unscanned folders still appear ("Not opened yet" / "Updating…" / "Empty"). Opening a folder lists just that folder and reads tags of files directly in it; subfolders are untouched. "↻ Refresh" refreshes only the open folder.
- **Subfolder lists are stored** (cache restores after restart, no NAS rescan). The 3.5.0 cache still loads; no tracks are lost.
- **Sources page:** new **"Refresh everything"** button for FTP/FTPS with a confirmation box; only after confirming does it walk the whole NAS.
- **Album/Artist/Genre/Search** only have data from folders you have opened.
- No change to audio, UPnP, SMB, WebDAV or Google Drive.

---

# GRAPE2Play 3.5.0 — Ghi chú phát hành

**Quét NAS qua FTP/FTPS nhanh hơn nhiều: chỉ liệt kê cây thư mục khi thêm nguồn, đọc thẻ nhạc khi bạn mở thư mục.** Cùng applicationId `com.grape.play` và cùng khoá ký với 3.4.1.

**Chưa được thử trên NAS thật (Synology…) hay thiết bị thật (TV/điện thoại); chỉ có unit test (máy chủ FTP giả), mô phỏng và biên dịch. FTPS chưa thử với bất kỳ máy chủ nào. Số đo tốc độ đều từ máy chủ giả, không phải NAS thật.**

- **Thêm nguồn FTP/FTPS:** chỉ liệt kê tên/kích thước/ngày sửa (không đọc thẻ nhạc, không gửi SIZE); lưu ngay vào thư viện. Trên máy chủ giả, 1000 file trước đây mất ~20 giây ở lần quét đầu, nay bước liệt kê chỉ ~0,04–1,3 giây tuỳ số thư mục.
- **Mở thư mục:** hiện dữ liệu đã lưu ngay; chỉ đọc thẻ nhạc của các file nằm trực tiếp trong thư mục đó (không đọc thư mục con), theo lô; có nút "↻ Làm mới" và chữ "Đang cập nhật…". Mở lại thư mục đã đọc không gửi lệnh FTP nào. File mới/đổi (kích thước hoặc ngày sửa) mới bị đọc lại.
- **Trạng thái từng thư mục** lưu riêng (chưa quét / đã có danh sách / đang đọc / đủ thẻ / cần làm mới / lỗi); NAS tắt hoặc mất mạng không làm mất thư viện đã lưu.
- **Album/Nghệ sĩ/Thể loại/Tìm kiếm** chỉ đầy đủ với thư mục đã mở; thanh đếm hiện "N bài FTP chưa đọc thẻ nhạc — mở thư mục để cập nhật".
- Kết nối FTP dùng lại giữa các file, mặc định 2 kết nối song song; phát nhạc luôn có kết nối riêng.
- Người đã dùng FTP ở 3.4.x: các bài cũ thiếu dấu vết file sẽ được đọc lại thẻ khi bạn mở thư mục.
- Không đổi âm thanh, UPnP, SMB, WebDAV, Google Drive.

<!-- EN -->
# GRAPE2Play 3.5.0 — Release notes

**Much faster FTP/FTPS NAS scanning: adding a source only lists the folder tree; tags are read when you open a folder.** Same applicationId `com.grape.play` and signing key as 3.4.1.

**Not tested on a real NAS (Synology…) or real devices (TV/phone); only unit tests (fake FTP server), simulation and build. FTPS has not been tested with any server. All speed figures come from a fake server, not a real NAS.**

- **Adding an FTP/FTPS source:** lists names/sizes/modified times only (no tag reads, no SIZE commands) and saves immediately. On the fake server, 1000 files used to take ~20 s on the first scan; the listing step now takes ~0.04–1.3 s depending on folder count.
- **Opening a folder:** saved data shows instantly; tags are read only for files directly in that folder (not subfolders), in batches; there is a "↻ Refresh" button and an "Updating…" label. Reopening an already-read folder sends no FTP commands. Only new/changed files (size or modified time) are re-read.
- **Per-folder state** is stored separately (not scanned / listed / reading / complete / needs refresh / error); a NAS being offline or the connection dropping never wipes the saved library.
- **Album/Artist/Genre/Search** are complete only for folders you have opened; the counter shows "N FTP tracks without tags yet — open a folder to update".
- FTP connections are reused across files, 2 in parallel by default; playback always has its own connection.
- If you used FTP in 3.4.x: older tracks lacking file fingerprints are re-read when you open their folder.
- No change to audio, UPnP, SMB, WebDAV or Google Drive.

---

# GRAPE2Play 3.4.1 — Ghi chú phát hành

**Sửa lỗi: ảnh bìa của các bài trong cùng thư mục/album bị hiện giống ảnh của bài đầu tiên.** Cùng applicationId `com.grape.play` và cùng khoá ký với 3.4.0.

**Chưa được thử trên thiết bị thật (TV/điện thoại) hay NAS thật; chỉ có unit test (bộ đọc ảnh giả) và biên dịch. Chưa có Compose UI test.**

- **Nguyên nhân:** bộ nhớ đệm ảnh bìa dùng khoá "nguồn + thư mục + album" cho cả ảnh nhúng riêng của từng file, nên ảnh của bài nạp đầu tiên bị trả lại cho mọi bài còn lại; ngoài ra ô ảnh trong danh sách không tải lại khi đổi sang bài khác cùng thư mục/album.
- **Sửa:** ảnh riêng của từng file (nhúng/DLNA) có khoá riêng theo nguồn + đường dẫn + kích thước + ngày sửa (file đổi nội dung thì ảnh tự cập nhật); ảnh thư mục (cover.jpg…) chỉ là dự phòng dùng chung; ảnh bạn đã chọn vẫn ưu tiên cao nhất và không mất. Ô ảnh bỏ ngay ảnh cũ khi đổi bài.
- Không đổi âm thanh, UPnP, SMB, WebDAV, FTP.

<!-- EN -->
# GRAPE2Play 3.4.1 — Release notes

**Fix: tracks in the same folder/album all showed the first track's cover.** Same applicationId `com.grape.play` and same signing key as 3.4.0.

**Not tested on real devices (TV/phone) or a real NAS; only unit tests (fake cover loaders) and compilation. No Compose UI test.**

- **Cause:** the cover cache used a "source + folder + album" key even for each file's own embedded art, so the first track's image was returned for all the others; also the list cover did not reload when switching to another track in the same folder/album.
- **Fix:** each file's own art (embedded/DLNA) now has its own key (source + path + size + modified time, so a changed file refreshes); the folder image (cover.jpg…) is only a shared fallback; a cover you chose still has top priority and is kept. The cover view drops the old image immediately on track change.
- No change to audio, UPnP, SMB, WebDAV or FTP.

---

# GRAPE2Play 3.4.0 — Ghi chú phát hành

**Nguồn nhạc mới: NAS qua FTP / FTPS.** Cùng applicationId `com.grape.play` và cùng khoá ký với 3.3.2.

**Chưa được thử trên NAS thật hay thiết bị thật; chỉ có unit test (máy chủ FTP giả) và biên dịch. FTPS chưa thử với bất kỳ máy chủ nào.**

- **Thêm nguồn "NAS · FTP / FTPS"** (Thêm nguồn nhạc): địa chỉ, cổng, tài khoản, mật khẩu, thư mục gốc, chế độ FTP/FTPS, passive; nút "Kiểm tra kết nối".
- **Quét thư viện và phát** qua FTP: liệt kê bằng MLSD (dự phòng LIST), tên tiếng Việt/khoảng trắng, tua bằng REST, kết nối lại một lần khi rớt. Lỗi thư mục con → "quét chưa đầy đủ" và giữ bài cũ; NAS tắt hoặc sai mật khẩu không xoá thư viện đã lưu.
- **FTPS (thử nghiệm):** TLS tường minh, kiểm chứng chứng chỉ theo kho hệ thống, không tự hạ xuống FTP thường; NAS dùng chứng chỉ tự ký sẽ bị từ chối.
- FTP thường không mã hoá mật khẩu và nhạc trên mạng; chỉ dùng ở mạng tin cậy. SFTP chưa hỗ trợ. Không đổi âm thanh, SMB, WebDAV.

<!-- EN -->
# GRAPE2Play 3.4.0 — Release notes

**New music source: NAS over FTP / FTPS.** Same applicationId `com.grape.play` and signing key as 3.3.2.

**Not tested on a real NAS or real devices; unit tests (fake FTP server) and build only. FTPS has not been tested with any server.**

- **New "NAS · FTP / FTPS" source** (Add music source): host, port, username, password, root folder, FTP/FTPS mode, passive; "Test connection" button.
- **Library scan and playback** over FTP: MLSD listing (LIST fallback), Vietnamese/space names, REST seeking, one reconnect on drop. A failed subfolder → "incomplete scan" and old tracks are kept; an offline NAS or wrong password never deletes the saved library.
- **FTPS (experimental):** explicit TLS, certificate verified against the system store, never falls back to plain FTP; a NAS with a self-signed certificate is rejected.
- Plain FTP does not encrypt the password or music on the network; use it only on a trusted network. SFTP is not supported. No change to audio, SMB or WebDAV.

---

# GRAPE2Play 3.3.2 — Ghi chú phát hành

**Sửa quét Google Drive bị kẹt khi Google từ chối đọc nội dung file (HTTP 403).** Cùng applicationId `com.grape.play` và cùng khoá ký với 3.3.1.

**Chưa được thử trên thiết bị thật (TV/điện thoại); chỉ có unit test và biên dịch.**

- **Quét Drive không còn "quét mãi":** sau 8 file liên tiếp không đọc được nội dung, app ngừng đọc thẻ nhạc, giữ danh sách tên file và kết thúc lần quét (trạng thái báo rõ). Các file này được đọc lại ở lần quét sau.
- **Báo rõ lý do HTTP 403** trong nhật ký và lỗi phát: vượt hạn mức tải của Google, chủ file đã tắt quyền tải xuống, hoặc Google giới hạn tốc độ. Nếu là hạn mức hoặc quyền tải thì chủ thư mục phải đổi cài đặt chia sẻ trên Drive.
- Chưa thay đổi gì ở UPnP/WiiM (lỗi "không phát được bài" WAV tới WiiM còn đang theo dõi).

<!-- EN -->
# GRAPE2Play 3.3.2 — Release notes

**Fixes Google Drive scans that hung when Google refused to read file contents (HTTP 403).** Same applicationId `com.grape.play` and signing key as 3.3.1.

**Not tested on real devices (TV/phone); unit tests and build only.**

- **Drive scans no longer run forever:** after 8 files in a row cannot be read, the app stops reading tags, keeps the file-name list and finishes the scan (status says so). Those files are read again on the next scan.
- **HTTP 403 now explains why** in logs and playback errors: Google download quota exceeded, the owner disabled downloading, or Google rate limiting. For quota or download permission the folder owner must change sharing settings on Drive.
- No change to UPnP/WiiM (the WAV "could not play the track" issue on WiiM is still under investigation).

---

# GRAPE2Play 3.3.1 — Ghi chú phát hành

**Giao diện English đầy đủ hơn, nhập link Drive bằng QR trên TV, xem thông tin file + lời bài hát ở màn Đang phát, và lưu kết quả tìm ảnh bìa.** Cùng applicationId `com.grape.play` và cùng khoá ký với 3.3.0.

**Chưa được thử trên thiết bị thật (TV/điện thoại); chỉ có unit test và biên dịch.**

- **English không còn lẫn tiếng Việt** ở menu hàng đợi/playlist, điều khiển TV từ điện thoại, đăng nhập đám mây, trạng thái quét, nhật ký lỗi và thông báo lỗi. Cửa sổ cập nhật hiện ghi chú đúng ngôn ngữ.
- **TV: nhập link Google Drive công khai bằng điện thoại** — quét mã QR, dán link, gửi.
- **Lời bài hát hiện trong cửa sổ rộng** hai cột trên TV.
- **Nút "Thông tin & lời"** ở màn Đang phát: thông tin file nhạc và lời bài hát, không dùng AI.
- **Ảnh bìa:** kết quả tìm được lưu để chọn lại sau mà không phải tìm lại; nhớ danh sách album thiếu ảnh; mục "Đã tìm, chưa cập nhật ảnh bìa"; nút tìm trước hàng loạt.

<!-- EN -->
# GRAPE2Play 3.3.1 — Release notes

**More complete English UI, QR entry of Drive links on TV, file info + lyrics on Now Playing, and saved cover-search results.** Same applicationId `com.grape.play` and signing key as 3.3.0.

**Not tested on real devices (TV/phone); unit tests and build only.**

- **No more Vietnamese in the English UI** in queue/playlist menus, phone-to-TV remote, cloud sign-in, scan status, error logs and error messages. The update dialog shows notes in your language.
- **TV: enter a public Google Drive link with your phone** — scan the QR code, paste the link, send.
- **Lyrics open in a wide two-column window** on TV.
- **"Info & lyrics" button** on Now Playing: file information and lyrics, no AI.
- **Cover art:** search results are saved so you can pick later without searching again; the list of albums without a cover is remembered; new "Searched, cover not applied" page; bulk pre-search button.

---

# GRAPE2Play 3.3.0 — Ghi chú phát hành

**Ảnh bìa và lời bài hát không cần AI, và nguồn nhạc mới: link Google Drive công khai.** Cùng applicationId `com.grape.play` và cùng khoá ký với 3.2.2.

**Chưa được thử trên thiết bị thật; phần Drive công khai chưa thử với Google thật (xem "Mức kiểm chứng").**

- **Ảnh bìa tách khỏi AI** (Cài đặt ▸ "Ảnh bìa & lời bài hát"): tìm ở Deezer, iTunes, MusicBrainz / Cover Art Archive theo tên bài, nghệ sĩ, album, tên file — cả có dấu và không dấu. Mỗi ảnh hiện nguồn, kích thước (px, KB) và độ khớp để bạn chọn; trên điện thoại có thể sửa nội dung tìm. Mục "Album/thư mục chưa có ảnh bìa" tự lọc những nhóm chưa có ảnh rồi đề xuất ảnh. Ảnh chỉ lưu trong app sau khi bạn xác nhận. Mục chọn ảnh bìa trong menu AI đã bỏ.
- **Tìm lời bài hát theo tiêu đề** (LRCLIB, không AI): xem trước, so thời lượng, rồi xác nhận mới lưu (chỉ trong app, dùng được cả bài trên NAS/đám mây).
- **Nguồn "Link Google Drive công khai"**: dán link thư mục chia sẻ "Bất kỳ ai có đường liên kết" (nhiều link được), không cần đăng nhập. Google có thể giới hạn lượt tải file công khai và định dạng trang có thể đổi; khi bị từ chối app báo lỗi rõ.

**Mức kiểm chứng:** biên dịch và test lõi đạt (10416 pass, gồm phần dựng câu tìm có dấu/không dấu, chấm điểm, nhận link Drive, đọc trang thư mục, làm sạch lời). Đã gọi thử Deezer, iTunes, LRCLIB, MusicBrainz và cấu trúc dữ liệu khớp. Chưa xem giao diện mới trên điện thoại/tablet/TV; chưa thử quét NAS lớn để tìm album thiếu bìa; chưa thử Drive công khai với thư mục thật.

---

# GRAPE2Play 3.2.2 — Ghi chú phát hành

Sửa lỗi **bấm phát file trên SMB không chạy** ("DiskShare has already been closed"). Cùng applicationId `com.grape.play` và cùng khoá ký với 3.2.1.

**Chưa được thử trên NAS hay TV thật; nguyên nhân dưới đây suy ra từ nhật ký của người dùng (xem "Mức kiểm chứng").**

- **Bỏ timeout đọc socket 30 giây:** ExoPlayer ngừng đọc khi bộ đệm đầy; kết nối SMB nằm im quá 30 giây bị cắt và đóng mọi thư mục chia sẻ đang mở (lỗi giữa bài). Yêu cầu SMB vẫn giới hạn 20 giây nên kết nối chết vẫn bị phát hiện.
- **Các luồng đọc không còn đóng kết nối của nhau:** trước đây mỗi lỗi đều đóng kết nối chung nên bài đang phát và bài nạp trước đóng kết nối của nhau liên tục. Nay chỉ bỏ kết nối nếu nó vẫn là kết nối hiện hành.
- **Quét thư viện** thử thư mục gốc trước và dựng kết nối mới một lần nếu kết nối lưu sẵn đã chết.
- Giữ phần kết nối lại một lần và ghi nhật ký (thẻ `SMB`) của 3.2.1.

**Mức kiểm chứng:** biên dịch và test lõi đạt (10393 pass; test này không chạy kết nối SMB). Chưa thử trên NAS/TV. Nếu vẫn lỗi, gửi nhật ký để xem còn dòng `DiskShare has already been closed` hay lỗi khác.

---

# GRAPE2Play 3.2.1 — Ghi chú phát hành

Đăng nhập Drive/OneDrive ngay trên điện thoại, giao diện không bị cắt bởi thanh hệ thống, và phát SMB chịu lỗi hơn. Cùng applicationId `com.grape.play` và cùng khoá ký với 3.2.0.

**Chưa được thử trên NAS, điện thoại hay tablet thật (xem "Mức kiểm chứng").**

- **Đăng nhập đám mây trên điện thoại/tablet không cần QR:** Google Drive mở thẳng trình duyệt của máy và tự nhận kết quả (không phải sao chép địa chỉ rồi dán); OneDrive mở trang đăng nhập và tự sao chép mã. QR chỉ còn trong mục "Đăng nhập bằng thiết bị khác"; TV giữ nguyên.
- **Điện thoại/tablet chừa vùng thanh trạng thái, cụm camera và thanh điều hướng** (nút ảo hoặc vạch cử chỉ) để không còn nút bị cắt nửa; màn Đang phát có thêm khoảng đệm ở đáy. Rút ngắn các nhãn bị cắt thành "…".
- **SMB:** khi mở file hoặc đọc giữa chừng bị lỗi (NAS ngủ, rớt kết nối, bị ngắt khi tua), app kết nối lại và thử đúng một lần nữa; lỗi được ghi vào nhật ký (thẻ `SMB`). Đây là gia cố cho báo cáo "quét được nhưng bấm phát không chạy"; **nguyên nhân gốc chưa được xác định** — nếu vẫn lỗi, hãy gửi dòng log `Player`/`SMB` trong Nhật ký lỗi.

**Mức kiểm chứng:** biên dịch và test lõi đạt (10393 pass). Chưa thử trên thiết bị thật; luồng Google tự nhận mã giả định app còn chạy khi trình duyệt đang mở.

---

# GRAPE2Play 3.2.0 — Ghi chú phát hành

**Menu AI gọn hơn cho người đã có dịch vụ AI.** Cùng applicationId `com.grape.play` và cùng khoá ký với 3.1.9.

- **Đã có khoá AI:** menu chỉ còn dòng trạng thái ("AI sẵn sàng: dịch vụ chính", kèm lỗi nếu có), tên từng chức năng và nút mở. Ẩn phần giới thiệu, chi phí, quyền riêng tư, mô tả, ví dụ và "dữ liệu gửi đi".
- **Chưa có khoá:** giữ nguyên đầy đủ phần giải thích và hướng dẫn thêm khoá như 3.1.9; chức năng cục bộ không cần khoá vẫn dùng được.
- Hộp xác nhận trước khi gửi dữ liệu (AI DJ, lời bài hát) vẫn giữ.
- Điều kiện hiển thị dùng trạng thái khoá có sẵn của app (không thêm cơ chế đăng nhập mới); thêm/xoá khoá cập nhật menu ngay. Không đổi logic API, AI DJ, playlist, tìm kiếm, âm thanh, UPnP/Cast, SMB.

**Mức kiểm chứng:** biên dịch và test lõi đạt (10393 pass); chưa xem giao diện trên điện thoại/tablet/TV. Khoá bị từ chối (401/403) chỉ lộ ra khi gọi AI (hiện ở dòng trạng thái); menu vẫn coi là "đã có khoá" cho tới khi xoá khoá.

---

# GRAPE2Play 3.1.9 — Ghi chú phát hành

Sửa lỗi **thư viện NAS (SMB/WebDAV) biến mất sau khi mở lại app**, quét SMB bền hơn và có thể đo, và **menu AI minh bạch hơn**. Cùng applicationId `com.grape.play` và cùng khoá ký với 3.1.8.

**Chưa được thử trên NAS hay thiết bị thật (xem "Mức kiểm chứng").**

## Thư viện SMB/WebDAV không còn mất
- **Lưu tiến độ khi đang quét:** điểm lưu định kỳ (≥30 giây và ≥50 bài mới), chỉ thêm vào bản đã có, không bao giờ bớt. Tiến trình bị dừng giữa lần quét đầu không còn làm mất công quét. "Dừng quét" cũng giữ phần đã thấy.
- **Một thư mục lỗi không phá cả lần quét:** thư mục con bị từ chối quyền hoặc hết thời gian chỉ bị bỏ qua, lần quét ghi nhận là "chưa đầy đủ" và giữ mọi bài cũ. Chỉ lỗi ở thư mục gốc, kết nối hoặc xác thực mới làm quét thất bại (cache cũ vẫn nguyên).
- **Nạp bản đã lưu ngay khi mở app**, kể cả khi app chưa/không có quyền bộ nhớ.
- Thẻ nhạc đọc lỗi do mạng thoáng qua không còn bị lưu vĩnh viễn: lần quét sau đọc lại.
- **Trạng thái theo từng nguồn** trong Nguồn nhạc: Đang kết nối / Đang quét / Sẵn sàng / Quét chưa đầy đủ / Ngoại tuyến / Sai tài khoản-mật khẩu / Quét lỗi; ở các trạng thái lỗi vẫn dùng bản đã lưu.

## Quét SMB: đo, tái dùng thẻ, tuỳ chọn
- Nhật ký ghi một dòng `ScanMetrics` mỗi lần quét (thời gian liệt kê / đọc thẻ, số lệnh liệt kê, cache hit/miss, RAM).
- File không đổi dùng lại thẻ đã lưu theo kích thước + ngày sửa (lấy sẵn từ danh sách thư mục, không tốn thêm lệnh mạng); file đổi được đọc lại.
- Loại trừ thư mục hệ thống/rác (`$RECYCLE.BIN`, `System Volume Information`, `@eaDir`, `#recycle`…).
- Tuỳ chọn trong Nguồn nhạc (SMB): số thư mục liệt kê song song (1–4) và độ sâu tối đa. **Mặc định giữ như cũ (1 thư mục, sâu 12)**; chưa đo trên NAS thật nên không tự tăng tốc.
- Hiện tiến độ ngay trong lúc liệt kê.

## Trợ lý AI
- Menu AI theo 9 lợi ích (tìm nhạc, playlist, AI DJ, gợi ý theo bối cảnh, album bị bỏ quên, buổi thử dàn, dọn dẹp, giới thiệu nhạc, lời bài hát) kèm mô tả, ví dụ, ghi rõ cần khoá API hay không và **dữ liệu nào được gửi đi**.
- Giải thích chi phí/hạn mức (khoá API của chính bạn) và quyền riêng tư; nêu rõ AI **không** cải thiện chất âm và không liên quan bit-perfect.
- Người chưa có khoá vẫn xem được tính năng và dùng tìm nhanh cục bộ.
- **AI DJ** và **dịch/giải nghĩa lời bài hát** hỏi xác nhận lần đầu. Người đã bật AI DJ từ trước cần xác nhận một lần thì AI DJ mới tiếp tục chạy.

## Mức kiểm chứng (nói thẳng)
- Unit test lõi `passed=10393 failed=0` (thêm SP-1..17 cho SMB, P1-1..9 cho duyệt song song/loại trừ, AF-1..10 cho danh mục AI). Build thành công.
- **CHƯA thử:** trên NAS/SMB thật, kịch bản giết tiến trình rồi mở lại, giao diện mới trên TV/máy tính bảng/điện thoại. **CHƯA có số đo hiệu năng** — không tuyên bố nhanh hơn; hãy gửi dòng `ScanMetrics` trong Nhật ký lỗi nếu muốn giúp đo.
- Không thay đổi giải mã, phát, UPnP, Cast, bit-perfect. Cài đè từ 3.1.8 giữ nguồn và cài đặt.
- Báo lỗi tại: https://github.com/PhungP/GRAPE2Play/issues

---

# GRAPE2Play 3.1.8 — Ghi chú phát hành

Nguồn Google Drive / OneDrive **mặc định quét tất cả nhạc** (không cần chọn thư mục) và cho **chọn nhiều thư mục** cùng lúc. Cùng applicationId `com.grape.play` và cùng khoá ký với 3.1.7.

**Chưa được thử với tài khoản thật (xem "Mức kiểm chứng").**

## Quét tất cả theo mặc định
- Ở bước chọn thư mục (khi thêm nguồn hoặc bấm **Đổi thư mục**), nút chính là **✓ Quét tất cả nhạc (mặc định)**:
  - Google Drive: Drive của tôi + Được chia sẻ với tôi + Ổ đĩa dùng chung.
  - OneDrive: OneDrive của tôi, thêm Được chia sẻ với tôi nếu đã bật quyền đọc thư mục chia sẻ khi đăng nhập.
- Nguồn đã thêm từ trước giữ thư mục cũ; muốn quét tất cả thì bấm **Đổi thư mục** ▸ **Quét tất cả nhạc**.

## Chọn nhiều thư mục
- Bấm **＋ Chọn thư mục này** ở nhiều nơi (vd. một thư mục trong Drive của tôi và một thư mục trong Được chia sẻ với tôi) rồi **Quét nhạc (N thư mục)**.
- File xuất hiện ở nhiều thư mục chỉ tính một lần. Một thư mục gốc lỗi thì các thư mục còn lại vẫn quét; chỉ khi tất cả lỗi mới báo lỗi.
- Quét cả "Được chia sẻ với tôi" có thể chậm hơn với tài khoản có nhiều thư mục chia sẻ (chưa đo).

## Mức kiểm chứng (nói thẳng)
- Unit test lõi `passed=10357 failed=0` (thêm MR-1..3: tách/ghép nhiều thư mục gốc). Build thành công.
- **CHƯA thử với tài khoản Google/OneDrive thật** và chưa xem giao diện mới trên màn hình. Phần cứng vẫn chưa kiểm trên thiết bị thật. Cài đè từ 3.1.7 giữ nguồn và cài đặt.
- Báo lỗi tại: https://github.com/PhungP/GRAPE2Play/issues

---

# GRAPE2Play 3.1.7 — Ghi chú phát hành

Thêm nút **Đổi thư mục** cho nguồn Google Drive / OneDrive đã đăng nhập và đọc **thư mục được chia sẻ trên OneDrive**. Cùng applicationId `com.grape.play` và cùng khoá ký với 3.1.6.

**Phần lớn thay đổi chưa được thử với tài khoản thật (xem "Mức kiểm chứng").**

## Đổi thư mục của nguồn đã đăng nhập
- Ở **Nguồn nhạc**, mỗi nguồn Google Drive / OneDrive trong mục ĐÃ THÊM có nút **Đổi thư mục**: chọn lại thư mục gốc bằng token đã có, **không phải đăng nhập lại hay xoá nguồn**; chọn xong app quét lại.
- Với Google Drive, bộ chọn có "Được chia sẻ với tôi" (từ 3.1.6) và "Ổ đĩa dùng chung". Nguồn Drive thêm từ trước 3.1.6 dùng nút này để chuyển sang thư mục được chia sẻ.

## OneDrive: thư mục được chia sẻ
- Bộ chọn thư mục OneDrive có mục **Được chia sẻ với tôi**; thư mục trong OneDrive của người khác được duyệt và phát theo `driveId` của chủ sở hữu.
- Khi đăng nhập OneDrive có ô **"Cho phép đọc thư mục được chia sẻ (xin thêm quyền)"**, mặc định **tắt**: bật sẽ xin thêm quyền `Files.Read.All` (Microsoft hỏi thêm; một số tài khoản cơ quan/trường học cần quản trị viên cho phép). Nguồn OneDrive đã có **không bị đổi quyền**; muốn dùng thư mục chia sẻ thì đăng nhập lại một lần với ô này bật.
- Thiếu quyền hoặc chủ sở hữu thu hồi chia sẻ: app báo rõ thay vì lỗi chung.
- Microsoft đã thu hẹp API "được chia sẻ với tôi" cho tài khoản doanh nghiệp; tính năng chủ yếu hợp với OneDrive cá nhân.

## Mức kiểm chứng (nói thẳng)
- Unit test lõi `passed=10354 failed=0` (thêm 2 test cho mã thư mục chia sẻ OneDrive). Build thành công.
- **CHƯA thử với tài khoản thật:** nút Đổi thư mục, OneDrive "Được chia sẻ với tôi" (Graph `sharedWithMe`), cấp quyền `Files.Read.All`; giao diện các mục mới chưa được xem trên màn hình (emulator không có tài khoản đám mây).
- Các hạng mục phần cứng vẫn chưa được kiểm trên thiết bị thật. Cài đè từ 3.1.6 giữ nguồn và cài đặt.
- Báo lỗi tại: https://github.com/PhungP/GRAPE2Play/issues

---

# GRAPE2Play 3.1.6 — Ghi chú phát hành

Bản này thêm Google Drive "Được chia sẻ với tôi" / shortcut, ô ổ lưu trữ có biểu tượng riêng (TV / USB / thẻ nhớ) và **số đo quét thư viện** để cộng đồng giúp kiểm tra. Cùng applicationId `com.grape.play` và cùng khoá ký với 3.1.5.

**Bản này là bản để thử và góp ý: phần lớn thay đổi CHƯA được kiểm trên thiết bị thật (xem "Mức kiểm chứng").** Mong bạn thử và báo lại — cách báo ở cuối.

## Google Drive: thư mục được chia sẻ
- Khi chọn thư mục chứa nhạc, ngoài "Drive của tôi" có thêm **"Được chia sẻ với tôi"** (thư mục người khác chia sẻ, **không cần thêm shortcut vào Drive của tôi**) và **"Ổ đĩa dùng chung"** (Google Workspace).
- **Shortcut** (cả thư mục lẫn file nhạc) được phân giải sang đích thật; shortcut hỏng (mất đích/mất quyền) được bỏ qua; có chống vòng lặp và loại file trùng.
- Lỗi rõ hơn: thiếu quyền/chủ sở hữu thu hồi chia sẻ, không tìm thấy, giới hạn tốc độ (tự thử lại).
- Cache Drive nay so cả dung lượng và ngày sửa: file đổi nội dung được đọc lại thẻ; cache cũ vẫn dùng được.
- Không đổi scope (vẫn chỉ đọc, `drive.readonly`) và không tải cả kho nhạc về máy.

## Ổ lưu trữ ở thư mục gốc Thư viện
- Ô "Bộ nhớ TV / máy", USB, thẻ nhớ có **biểu tượng riêng** (TV hoặc điện thoại / USB / thẻ SD / ổ ngoài), kèm dung lượng còn trống và trạng thái đang quét.
- Loại ổ lấy từ hệ thống (`StorageManager`), không đoán theo tên thư mục. Android không công khai loại USB hay thẻ SD, nên khi không chắc, app dùng biểu tượng **ổ ngoài** trung tính thay vì đoán. Nhãn "USB …" của ổ chưa nhận diện được giữ như cũ; thẻ nhớ/ổ ngoài đổi nhãn thành "Thẻ nhớ …"/"Ổ ngoài …" (đường dẫn đang mở trước đó có thể về lại gốc một lần).

## Quét thư viện: số đo và điều chỉnh nhỏ
- Mỗi lần quét bộ nhớ TV/USB ghi **một dòng `ScanMetrics`** trong Cài đặt ▸ Nhật ký lỗi (thời gian từng giai đoạn, số file mới/đổi/không đổi, bộ nhớ đỉnh…; không có tên file hay đường dẫn).
- Điều chỉnh nhỏ, **chưa đo lợi ích trên thiết bị thật**: không ghi lại file cache khi kết quả quét y hệt cache cũ; kiểm tra đuôi file trước khi truy vấn thuộc tính; đọc header FLAC/DSD với bộ đệm 64 KB. Không đổi cơ chế bảo vệ dữ liệu khi quét lỗi, không đổi audio engine.

## Mức kiểm chứng (nói thẳng)
- Unit test lõi `passed=10352 failed=0` (thêm 44 test: logic Drive, phân loại ổ, quy tắc ghi cache, số đo). Build thành công.
- Trên **emulator điện thoại** (không phải TV, không phải USB): app chạy, ô "Bộ nhớ máy" hiện đúng biểu tượng, quét 10.038 bài hoàn tất và ghi dòng `ScanMetrics`; riêng giai đoạn duyệt thư mục chiếm ~97% thời gian trong lần đo đó (đo trên bộ nhớ emulator, **không đại diện cho USB/TV**).
- **CHƯA thử trên thiết bị thật:** Drive "Được chia sẻ với tôi"/shortcut/Ổ đĩa dùng chung (cần tài khoản thật), biểu tượng đúng với USB và thẻ SD thật, cắm/rút ổ, remote D-Pad trên TV, tốc độ quét USB. **Không tuyên bố quét nhanh hơn.**
- Cài đè từ 3.1.5 giữ nguồn và cài đặt (không đổi định dạng tệp dữ liệu).

## Nhờ cộng đồng giúp
- Gắn USB/thẻ nhớ, quét thư viện rồi gửi dòng `ScanMetrics` (Cài đặt ▸ Nhật ký lỗi), kèm: loại thiết bị, USB 2.0/3.x, hệ file (FAT32/exFAT/NTFS), số file nhạc, định dạng.
- Báo icon sai loại ổ (USB hiện thẻ nhớ hoặc ngược lại) kèm tên thiết bị.
- Thử "Được chia sẻ với tôi" / shortcut Drive và báo kết quả.
- Báo lỗi tại: https://github.com/PhungP/GRAPE2Play/issues

---

# GRAPE2Play 3.1.5 — Ghi chú phát hành

Thêm tuỳ chọn dùng **Client ID Google riêng** cho Google Drive. Ứng dụng dùng cùng applicationId `com.grape.play` và cùng khoá ký với 3.1.4.

## Google Drive: giới hạn và tuỳ chọn Client ID riêng
- Google Drive trong bản phát hành dùng một OAuth client chung của nhà phát triển, **chưa được Google xác minh**: người dùng thấy cảnh báo "ứng dụng chưa được xác minh" (bấm Nâng cao ▸ Tiếp tục) và Google chỉ cho **khoảng 100 tài khoản đầu tiên** cấp quyền, trong toàn bộ vòng đời của client. Hết hạn mức thì người mới không đăng nhập được Drive; người đã đăng nhập vẫn dùng bình thường.
- Mới: ở bước đăng nhập Google Drive có mục **"Nâng cao: dùng Client ID Google riêng"**. Tạo OAuth client loại "Desktop app" trong dự án Google Cloud của bạn (bật Google Drive API), dán Client ID và Client Secret rồi lưu; các lần đăng nhập mới dùng client này nên không phụ thuộc hạn mức chung. Client Secret được mã hoá bằng Keystore của thiết bị.
- Nguồn Drive đã thêm trước đó **không bị ảnh hưởng**: vẫn làm mới token bằng client cũ, không phải đăng nhập lại.
- Các nguồn khác (bộ nhớ máy, USB, NAS/DLNA/SMB/WebDAV, OneDrive) không bị giới hạn này.

## Mức kiểm chứng
- Unit test lõi `passed=10308 failed=0` và build (logic mới là giao diện/lưu cấu hình, không có test đơn vị riêng).
- **Chưa thử đăng nhập Drive bằng Client ID riêng trên thiết bị thật**, và chưa xem hộp "Nâng cao" trên TV/điện thoại.
- Các hạng mục phần cứng vẫn **chưa được kiểm trên thiết bị thật**.
- Cài đè từ 3.1.4 giữ nguyên dữ liệu (không đổi định dạng tệp).

---
