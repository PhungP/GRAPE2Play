package com.grape.play;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Danh mục tính năng AI theo LỢI ÍCH người dùng (thuần Java, có test): mô tả ngắn, ví dụ, có cần khoá API không, và DỮ LIỆU nào rời khỏi máy.
 * Nội dung "gửi đi" phản ánh đúng mã trong AiTasks/AiExtras/AiHub — sửa mã gửi dữ liệu thì phải sửa ở đây.
 */
public final class AiFeatures {
    private AiFeatures() {}

    public static final class Feature {
        public final String id, page, titleVi, titleEn, whatVi, whatEn, exampleVi, exampleEn, sendsVi, sendsEn;
        public final boolean needsKey, needsConsent;
        Feature(String id, String page, String titleVi, String titleEn, String whatVi, String whatEn, String exampleVi, String exampleEn, boolean needsKey, String sendsVi, String sendsEn, boolean needsConsent) {
            this.id = id; this.page = page; this.titleVi = titleVi; this.titleEn = titleEn; this.whatVi = whatVi; this.whatEn = whatEn;
            this.exampleVi = exampleVi; this.exampleEn = exampleEn; this.needsKey = needsKey; this.sendsVi = sendsVi; this.sendsEn = sendsEn; this.needsConsent = needsConsent;
        }
    }

    public static final List<Feature> ALL = Collections.unmodifiableList(Arrays.asList(
        new Feature("quick", "quick", "Tìm nhanh trong thư viện", "Quick library search",
            "Gõ hoặc nói để tìm bài hát và thư mục trong mọi nguồn đã quét. Chạy hoàn toàn trên máy.", "Type or speak to find tracks and folders across every scanned source. Runs entirely on this device.",
            "“Trịnh Công Sơn”, “jazz 2023”, “DSD”", "“Trinh Cong Son”, “jazz 2023”, “DSD”",
            false, "Không gửi gì ra ngoài.", "Nothing leaves your device.", false),
        new Feature("search", "ask", "1. Tìm nhạc thông minh", "1. Smart music search",
            "Mô tả điều bạn muốn nghe bằng lời thường; AI hiểu ý và lọc thư viện của bạn.", "Describe what you want to hear in plain words; the AI understands and filters your library.",
            "“nhạc nhẹ buổi tối, ít lời” · “piano hi-res”", "“calm evening music with few vocals” · “hi-res piano”",
            true, "Câu bạn gõ/nói, giờ hiện tại, các định dạng file, một số nghệ sĩ nhiều bài nhất, rồi danh sách album ứng viên (nghệ sĩ, album, thư mục chứa, số bài, định dạng) để đối chiếu. Không gửi file nhạc, đường dẫn hay toàn bộ thư viện.",
            "Your query, the current time, file formats, some of your most-represented artists, then a shortlist of candidate albums (artist, album, containing folder, track count, format) to cross-check. No music files, paths or the whole library.", false),
        new Feature("playlist", "ask", "2. Playlist thông minh", "2. Smart playlist",
            "Tạo playlist theo tâm trạng, thể loại, nghệ sĩ hoặc tổng thời lượng; bạn xem rồi mới phát hoặc lưu.", "Build a playlist from mood, genre, artist or total duration; you review it before playing or saving.",
            "“playlist 45 phút để làm việc” · “nhạc Pháp thập niên 70”", "“a 45-minute playlist for working” · “1970s French music”",
            true, "Giống mục 1: câu yêu cầu và danh sách album ứng viên (nghệ sĩ, album, định dạng).", "Same as item 1: your request and a shortlist of candidate albums (artist, album, format).", false),
        new Feature("dj", "dj", "3. AI DJ", "3. AI DJ",
            "Khi bật, AI tự thêm vài album hợp mạch vào cuối hàng đợi mỗi khi sắp hết bài. Bạn tắt bất cứ lúc nào.", "When on, the AI appends a few fitting albums to the end of the queue whenever it is about to run out. Turn it off anytime.",
            "Nghe jazz → DJ nối tiếp bằng các album jazz/bossa nhẹ", "Listening to jazz → the DJ continues with mellow jazz/bossa albums",
            true, "Tên bài, nghệ sĩ, album của khoảng 6 bài vừa phát; danh sách album ứng viên (nghệ sĩ, album, định dạng); giờ, thời tiết và thành phố ước lượng. Gửi lặp lại mỗi lần cần thêm bài, cho tới khi bạn tắt.",
            "Title, artist and album of about the last 6 tracks; a shortlist of candidate albums (artist, album, format); the time, weather and estimated city. Sent again each time more tracks are needed, until you turn it off.", true),
        new Feature("suggest", "suggest", "4. Gợi ý theo bối cảnh", "4. Listening recommendations",
            "3–4 danh sách nghe hợp thời tiết, mùa, lễ hội, giờ trong ngày, tâm trạng và thói quen nghe của bạn.", "3–4 listening lists that fit the weather, season, holidays, time of day, mood and your listening habits.",
            "Trời mưa tối thứ Sáu → “Mưa và cà phê”", "A rainy Friday evening → “Rain and coffee”",
            true, "Thành phố ước lượng, thời tiết, ngày/lễ, các nghệ sĩ nghe nhiều nhất (tối đa 8), 6 bài nghe gần nhất và danh sách album (nghệ sĩ, album, định dạng). Vị trí và thời tiết lấy từ dịch vụ IP và Open-Meteo, không phải từ AI.",
            "Estimated city, weather, date/holidays, your most-played artists (up to 8), your last 6 tracks and a list of albums (artist, album, format). Location and weather come from an IP service and Open-Meteo, not from the AI.", false),
        new Feature("forgot", "forgot", "5. Album bị bỏ quên", "5. Forgotten albums",
            "Tìm lại album chất lượng cao hoặc lâu chưa nghe mà đáng nghe hôm nay.", "Rediscover high-quality or long-unplayed albums worth hearing today.",
            "Một album FLAC 24-bit bạn chưa mở từ năm ngoái", "A 24-bit FLAC album you have not opened since last year",
            true, "Danh sách album bạn ít/chưa nghe (nghệ sĩ, album, định dạng, lần nghe gần nhất) và bối cảnh giờ/thời tiết.", "A list of albums you rarely or never play (artist, album, format, last played) and the time/weather context.", false),
        new Feature("testset", "testset", "6. Buổi thử dàn", "6. Hi-Fi test session",
            "Chọn bài từ thư viện để thử loa/tai nghe: giọng nữ, giọng nam, trầm, không gian, chi tiết dải cao…", "Picks tracks from your library for auditioning speakers or headphones: female/male vocals, bass, soundstage, treble detail…",
            "Thử loa mới bằng 8 bài đủ các dạng âm thanh", "Audition new speakers with 8 tracks covering different kinds of sound",
            true, "Trọng tâm bạn nhập (nếu có) và danh sách album (nghệ sĩ, album, định dạng/độ phân giải, số bài). AI chỉ CHỌN bài; không đo hay thay đổi âm thanh.",
            "The focus you type (if any) and a list of albums (artist, album, format/resolution, track count). The AI only SELECTS tracks; it does not measure or change the sound.", false),
        new Feature("cleanup", "clean", "7. Dọn dẹp thư viện", "7. Library cleanup",
            "Gợi ý chuẩn hoá tên thư mục, thể loại, tên nghệ sĩ/album bị trùng và chọn ảnh bìa. Bạn duyệt từng đề xuất; không có gì tự thay đổi.", "Suggests tidier folder names, genres, merged artist/album duplicates and cover art. You review every suggestion; nothing changes by itself.",
            "“Nguyen Van A - Album (FLAC 24bit) [2019]” → “Nguyễn Văn A – Album”", "“Artist - Album (FLAC 24bit) [2019]” → “Artist – Album”",
            true, "Tên thư mục (gửi theo lô nhỏ) hoặc tên nghệ sĩ/album cần gộp. Ảnh bìa: tên bài/nghệ sĩ/album gửi tới Deezer, MusicBrainz, iTunes; sau đó tên và số đo ảnh (không gửi ảnh) tới AI. Chỉ hiển thị trong app, không ghi vào file nhạc.",
            "Folder names (sent in small batches) or artist/album names to merge. Cover art: track/artist/album names go to Deezer, MusicBrainz and iTunes; then names and image measurements (no images) go to the AI. Applied only inside the app; music files are never modified.", false),
        new Feature("info", "info", "8. Giới thiệu nhạc", "8. Music information",
            "Giải thích ngắn về bài, album, nghệ sĩ đang phát: bối cảnh, phong cách, điểm đáng nghe. AI có thể sai; chỗ không chắc sẽ được nói rõ.", "A short explanation of the playing track, album and artist: background, style, what to listen for. The AI can be wrong; uncertain points are stated.",
            "Bấm khi đang nghe một album lạ để biết nó là gì", "Press while an unfamiliar album plays to learn what it is",
            true, "Tên bài, nghệ sĩ, album và định dạng của bài đang phát.", "Title, artist, album and format of the playing track.", false),
        new Feature("lyrics", "lyrics", "9. Trợ lý lời bài hát", "9. Lyrics assistant",
            "Xem lời (đọc từ file .lrc/.txt hoặc thẻ nhúng trên máy), dịch sang ngôn ngữ của bạn và giải nghĩa.", "View lyrics (read from .lrc/.txt files or embedded tags on this device), translate them and explain their meaning.",
            "Dịch lời một bài tiếng Anh sang tiếng Việt", "Translate an English song's lyrics into your language",
            true, "Khi bạn bấm Dịch/Giải nghĩa: TOÀN BỘ lời bài (tối đa 6000 ký tự) cùng tên bài và nghệ sĩ được gửi tới nhà cung cấp AI. Chỉ bài lưu trên máy/USB có lời; không tải lời từ mạng.",
            "When you press Translate/Explain: the WHOLE lyrics (up to 6000 characters) plus the title and artist are sent to the AI provider. Only tracks stored on this device/USB have lyrics; nothing is downloaded from the internet.", true)
    ));

    public static final String INTRO_VI = "AI hoàn toàn tuỳ chọn: chỉ chạy khi bạn bấm vào một chức năng. Không có khoá API thì app vẫn phát nhạc và tìm nhanh trong thư viện bình thường.";
    public static final String INTRO_EN = "AI is entirely optional: it runs only when you press a feature. Without an API key the app still plays music and searches your library as usual.";
    public static final String NO_AUDIO_VI = "AI chỉ gợi ý và chọn nhạc. Nó KHÔNG cải thiện chất lượng âm thanh và không liên quan tới phát bit-perfect, giải mã hay đầu ra âm thanh.";
    public static final String NO_AUDIO_EN = "The AI only suggests and selects music. It does NOT improve audio quality and has nothing to do with bit-perfect playback, decoding or audio output.";
    public static final String COST_VI = "Chức năng AI dùng khoá API CỦA BẠN (Gemini, Groq, OpenRouter, Cloudflare, NVIDIA). Các nhà cung cấp đều có gói miễn phí với hạn mức riêng (số yêu cầu/phút và/ngày, thay đổi theo từng nhà); vượt hạn mức có thể báo lỗi hoặc bị tính phí tuỳ gói bạn đăng ký. App không thu phí và không biết số dư của bạn — hãy xem trang quản lý của nhà cung cấp.";
    public static final String COST_EN = "AI features use YOUR OWN API key (Gemini, Groq, OpenRouter, Cloudflare, NVIDIA). Each provider has a free tier with its own limits (requests per minute/day, which vary); going over may return errors or be billed depending on the plan you signed up for. The app charges nothing and cannot see your balance — check the provider's dashboard.";
    public static final String PRIVACY_VI = "Chỉ những dữ liệu ghi ở mỗi mục dưới đây được gửi tới nhà cung cấp AI bạn chọn. Thư viện đầy đủ, đường dẫn file và file nhạc KHÔNG bao giờ được gửi. App không thay đổi tag hay ảnh bìa nếu bạn chưa xác nhận.";
    public static final String PRIVACY_EN = "Only the data listed under each feature below is sent to the AI provider you chose. Your full library, file paths and music files are NEVER sent. The app never changes tags or cover art without your confirmation.";

    public static Feature byId(String id) { for (Feature f : ALL) if (f.id.equals(id)) return f; return null; }
}
