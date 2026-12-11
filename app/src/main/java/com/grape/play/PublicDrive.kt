package com.grape.play

import okhttp3.Request
import java.io.IOException

/**
 * Thư mục Google Drive được chia sẻ CÔNG KHAI ("bất kỳ ai có đường liên kết") — nguồn "gdlink": người dùng chỉ dán link, KHÔNG đăng nhập.
 *  • Liệt kê: trang "embeddedfolderview" công khai của Google (không cần khoá API/đăng nhập), đọc bằng [PublicDriveHtml].
 *  • Phát: drive.usercontent.google.com/download?id=…&confirm=t (hỗ trợ Range/tua).
 * Source.root = các id thư mục, nối bằng "\n" (như đa thư mục gốc của Drive); đường dẫn bài: gl://{sourceId}/{fileId}.
 * Hạn chế: Google quy định định dạng trang và có thể giới hạn lượt tải của file công khai; khi bị từ chối app báo rõ thay vì phát dữ liệu rác.
 * CHƯA kiểm tra với Google thật (chỉ có unit test cho phần đọc trang và nhận link).
 */
object PublicDrive {
    private const val UA = "Mozilla/5.0 (Linux; Android 10) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120 Mobile Safari/537.36"

    fun fileUrl(id: String) = "https://drive.usercontent.google.com/download?id=$id&export=download&confirm=t"

    fun list(folderId: String): List<CloudItem> {
        val url = "https://drive.google.com/embeddedfolderview?id=$folderId"
        val html = Http.client.newCall(Request.Builder().url(url).header("User-Agent", UA).header("Accept-Language", "en").build()).execute().use { r ->
            if (r.code == 404) throw IOException(if (Lang.en.value) "Folder not found — check the link." else "Không tìm thấy thư mục — kiểm tra lại link.")
            if (r.code == 403 || r.code == 401) throw IOException(if (Lang.en.value) "This folder is not public. Set sharing to “Anyone with the link”." else "Thư mục này không công khai. Hãy đặt chia sẻ là “Bất kỳ ai có đường liên kết”.")
            if (!r.isSuccessful) throw IOException("Google Drive lỗi ${r.code}")
            r.body?.string().orEmpty()
        }
        val entries = PublicDriveHtml.parse(html)
        // Không có mục nào: thư mục rỗng thật (trang vẫn có khung "flip-") hay trang lạ (cần đăng nhập / Google đổi định dạng)?
        if (entries.isEmpty() && !html.contains("flip-")) {
            throw IOException(if (Lang.en.value) "Could not read this folder. It may not be public, or Google changed the page format." else "Không đọc được thư mục này: có thể chưa công khai (cần “Bất kỳ ai có đường liên kết”) hoặc Google đã đổi định dạng trang.")
        }
        return entries.map { CloudItem(it.id, it.name, it.folder, if (it.folder) DriveRules.FOLDER else "") }
    }
}
