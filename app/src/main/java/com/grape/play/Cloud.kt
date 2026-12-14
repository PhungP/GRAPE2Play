package com.grape.play

import android.net.Uri
import okhttp3.FormBody
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException

data class CloudFile(val path: String, val name: String, val dir: String, val size: Long = 0, val mtime: Long = 0)
/** Mục đã phân giải: shortcut Google Drive đã được đổi thành id/loại của ĐÍCH. size/mtime = 0 nghĩa là chưa biết. */
data class CloudItem(val id: String, val name: String, val folder: Boolean, val mime: String = "", val size: Long = 0, val mtime: Long = 0)

/** Lỗi OAuth do máy chủ trả về (error + error_description). */
class AuthException(val code: String, msg: String) : IOException(msg)

/**
 * Google Drive ("gdrive") và OneDrive ("onedrive", cá nhân + doanh nghiệp).
 * Source: pass = refresh token, user = email tài khoản, root = id thư mục gốc đã chọn ("" = toàn bộ), host = "personal"/"work".
 * Đường dẫn bài hát: gd://{sourceId}/{fileId}  hoặc  od://{sourceId}/{itemId}.
 */
object Cloud {
    const val GOOGLE_TOKEN = "https://oauth2.googleapis.com/token"
    const val MS_TOKEN = "https://login.microsoftonline.com/common/oauth2/v2.0/token"
    const val MS_DEVICE = "https://login.microsoftonline.com/common/oauth2/v2.0/devicecode"
    const val MS_SCOPE = "offline_access Files.Read User.Read"
    /** Thêm quyền đọc thư mục người khác chia sẻ. Chỉ dùng khi người dùng bật tuỳ chọn lúc đăng nhập; nguồn cũ không đổi. */
    const val MS_SCOPE_SHARED = "offline_access Files.Read.All User.Read"
    const val GOOGLE_SCOPE = "https://www.googleapis.com/auth/drive.readonly"

    private class Tok(val value: String, val exp: Long)
    private val cache = HashMap<String, Tok>()

    fun isCloud(type: String) = type == "gdrive" || type == "onedrive"
    /** Nguồn "gdlink": thư mục Google Drive công khai dán bằng link, không đăng nhập (xem [PublicDrive]). */
    fun isLink(type: String) = type == "gdlink"
    fun configured(type: String) = if (type == "gdrive") GoogleClient.configured() else OAuthConfig.MS_CLIENT_ID.isNotBlank()
    private fun title(type: String) = if (type == "gdrive") "Google Drive" else "OneDrive"

    fun postForm(url: String, vararg kv: Pair<String, String>): JSONObject {
        val b = FormBody.Builder(); kv.forEach { b.add(it.first, it.second) }
        Http.client.newCall(Request.Builder().url(url).post(b.build()).build()).execute().use { r ->
            val txt = r.body?.string().orEmpty()
            val j = runCatching { JSONObject(txt) }.getOrNull() ?: JSONObject()
            if (!r.isSuccessful) throw AuthException(j.optString("error", "http_${r.code}"), j.optString("error_description").ifEmpty { j.optString("error", "HTTP ${r.code}") }.lineSequence().first())
            return j
        }
    }

    @Synchronized fun prime(id: String, access: String, expiresInSec: Long) { cache[id] = Tok(access, System.currentTimeMillis() + expiresInSec * 1000) }
    @Synchronized fun forget(id: String) { cache.remove(id) }

    /** Access token còn hạn của nguồn; tự làm mới bằng refresh token (và lưu refresh token mới nếu máy chủ xoay vòng). */
    @Synchronized fun access(s0: Source): String {
        val s = SourceStore.get(s0.id) ?: s0
        cache[s.id]?.let { if (it.exp > System.currentTimeMillis() + 60_000) return it.value }
        val j = try {
            if (s.type == "gdrive") GoogleClient.forSource(s.id).let { (cid, sec) -> postForm(GOOGLE_TOKEN, "client_id" to cid, "client_secret" to sec,
                "refresh_token" to s.pass, "grant_type" to "refresh_token") }
            else postForm(MS_TOKEN, "client_id" to OAuthConfig.MS_CLIENT_ID, "refresh_token" to s.pass, "grant_type" to "refresh_token", "scope" to (if (MsScope.shared(s.id)) MS_SCOPE_SHARED else MS_SCOPE))
        } catch (e: AuthException) {
            if (e.code == "invalid_grant" || e.code == "interaction_required") throw IOException("Phiên đăng nhập ${title(s.type)} đã hết hạn. Hãy xoá nguồn này rồi đăng nhập lại.")
            throw e
        }
        val at = j.getString("access_token")
        cache[s.id] = Tok(at, System.currentTimeMillis() + j.optLong("expires_in", 3600) * 1000)
        val nr = j.optString("refresh_token")
        if (nr.isNotEmpty() && nr != s.pass) SourceStore.update(s.copy(pass = nr))
        return at
    }
    fun bearer(s: Source) = "Bearer " + access(s)

    private fun getJson(s: Source, url: String): JSONObject {
        var last: IOException? = null
        repeat(3) { attempt ->
            Http.client.newCall(Request.Builder().url(url).header("Authorization", bearer(s)).build()).execute().use { r ->
                val txt = r.body?.string().orEmpty()
                if (r.isSuccessful) return JSONObject(txt)
                if (s.type == "gdrive") {
                    val kind = DriveRules.classify(r.code, txt)
                    when (kind) {
                        DriveRules.Kind.AUTH -> { forget(s.id); last = IOException("${title(s.type)}: token bị từ chối (401)") }
                        DriveRules.Kind.RATE_LIMIT, DriveRules.Kind.SERVER -> last = IOException("${title(s.type)} đang bận (${r.code})")
                        DriveRules.Kind.NO_PERMISSION -> throw IOException(if (Lang.en.value) "No access to this folder (the owner may have revoked sharing)." else "Không có quyền truy cập thư mục này (chủ sở hữu có thể đã thu hồi chia sẻ).")
                        DriveRules.Kind.NOT_FOUND -> throw IOException(if (Lang.en.value) "Not found (deleted, or no longer shared with you)." else "Không tìm thấy (đã bị xoá hoặc không còn được chia sẻ với bạn).")
                        else -> throw IOException("${title(s.type)} lỗi ${r.code}: ${txt.take(140)}")
                    }
                } else when {
                    r.code == 401 -> { forget(s.id); last = IOException("${title(s.type)}: token bị từ chối (401)") }
                    r.code == 429 || r.code >= 500 -> last = IOException("${title(s.type)} đang bận (${r.code})")
                    else -> throw IOException("${title(s.type)} lỗi ${r.code}: ${txt.take(140)}")
                }
                Unit
            }
            Thread.sleep(1200L * (attempt + 1))
        }
        throw last ?: IOException("${title(s.type)} không phản hồi")
    }

    /** Liệt kê con trực tiếp của một thư mục (gdrive: "" hoặc "root" = gốc; onedrive: "" = gốc). */
    fun list(s: Source, folderId: String): List<CloudItem> {
        val out = ArrayList<CloudItem>()
        if (isLink(s.type)) return PublicDrive.list(folderId)
        if (s.type == "gdrive") {
            if (folderId == DriveRules.SHARED_DRIVES) return listSharedDrives(s)
            val fields = "nextPageToken,files(id,name,mimeType,size,modifiedTime,shortcutDetails(targetId,targetMimeType))"
            val base = "https://www.googleapis.com/drive/v3/files?pageSize=1000&orderBy=folder,name&supportsAllDrives=true&includeItemsFromAllDrives=true" +
                DriveRules.corporaParams(folderId) + "&fields=" + Uri.encode(fields) + "&q=" + Uri.encode(DriveRules.childrenQuery(folderId))
            var token: String? = null; var brokenShortcuts = 0
            do {
                val j = getJson(s, if (token == null) base else base + "&pageToken=" + Uri.encode(token))
                val a = j.optJSONArray("files")
                for (i in 0 until (a?.length() ?: 0)) {
                    val o = a!!.optJSONObject(i) ?: continue; val m = o.optString("mimeType")
                    val size = o.optString("size").toLongOrNull() ?: 0L
                    val mtime = runCatching { java.time.Instant.parse(o.optString("modifiedTime")).toEpochMilli() }.getOrDefault(0L)
                    if (DriveRules.isShortcut(m)) {
                        // Shortcut: phân giải sang ĐÍCH (id/loại của đích); shortcut hỏng (mất đích/quyền) bị bỏ qua
                        val sd = o.optJSONObject("shortcutDetails")
                        val tg = DriveRules.resolveShortcut(sd?.optString("targetId"), sd?.optString("targetMimeType"))
                        if (tg == null) { brokenShortcuts++; continue }
                        out += CloudItem(tg.id, o.optString("name"), tg.folder, tg.mime, 0L, mtime)
                    } else { val gid = o.optString("id"); if (gid.isEmpty()) continue; out += CloudItem(gid, o.optString("name"), m == DriveRules.FOLDER, m, size, mtime) }
                }
                token = j.optString("nextPageToken").ifEmpty { null }
            } while (token != null)
            if (brokenShortcuts > 0) AppLog.i("Drive", "bỏ qua $brokenShortcuts shortcut hỏng (mất đích hoặc mất quyền)")
        } else {
            // OneDrive. Mã thư mục: "" = gốc của tôi; "sharedWithMe" = mục được chia sẻ; "<driveId>|<itemId>" = mục nằm trong OneDrive của người khác.
            val shared = folderId == DriveRules.SHARED_WITH_ME
            val sh = DriveRules.oneDriveShared(folderId); val bar = if (sh != null) 1 else -1
            val head = when {
                shared -> "https://graph.microsoft.com/v1.0/me/drive/sharedWithMe"
                sh != null -> "https://graph.microsoft.com/v1.0/drives/${Uri.encode(sh[0])}/items/${Uri.encode(sh[1])}/children"
                folderId.isEmpty() -> "https://graph.microsoft.com/v1.0/me/drive/root/children"
                else -> "https://graph.microsoft.com/v1.0/me/drive/items/${Uri.encode(folderId)}/children"
            }
            val drive = sh?.get(0).orEmpty()
            var url: String? = if (shared) "$head?\$top=200" else "$head?\$top=200&\$select=id,name,folder,file"
            try {
                while (url != null) {
                    val j = getJson(s, url)
                    val a = j.optJSONArray("value")
                    for (i in 0 until (a?.length() ?: 0)) {
                        val o = a!!.getJSONObject(i)
                        if (shared) {
                            // Mục được chia sẻ: thông tin thật nằm trong remoteItem (kèm driveId của chủ sở hữu)
                            val r = o.optJSONObject("remoteItem") ?: continue
                            val d = r.optJSONObject("parentReference")?.optString("driveId").orEmpty()
                            if (d.isEmpty()) continue
                            val rid = r.optString("id"); if (rid.isEmpty()) continue
                            out += CloudItem(DriveRules.oneDriveSharedId(d, rid), r.optString("name").ifEmpty { o.optString("name") }, r.has("folder"), r.optJSONObject("file")?.optString("mimeType").orEmpty(), r.optLong("size", 0L))
                        } else {
                            val id = o.optString("id"); if (id.isEmpty()) continue
                            out += CloudItem(if (drive.isNotEmpty()) DriveRules.oneDriveSharedId(drive, id) else id, o.optString("name"), o.has("folder"), o.optJSONObject("file")?.optString("mimeType").orEmpty())
                        }
                    }
                    url = j.optString("@odata.nextLink").ifEmpty { null }
                }
            } catch (e: IOException) {
                // 401/403 ở thư mục chia sẻ = thiếu quyền Files.Read.All (đăng nhập cũ) hoặc chủ sở hữu thu hồi chia sẻ
                if ((shared || sh != null) && Regex("\\b(401|403)\\b").containsMatchIn(e.message.orEmpty()))
                    throw IOException(if (Lang.en.value) "No access to shared OneDrive items. Sign in again with “Allow reading shared folders” turned on, or the owner has revoked sharing." else "Không đọc được mục chia sẻ của OneDrive. Hãy đăng nhập lại và bật “Cho phép đọc thư mục được chia sẻ”, hoặc chủ sở hữu đã thu hồi chia sẻ.")
                throw e
            }
        }
        return LazyCloud.distinctById(out)
    }

    /** Ổ đĩa dùng chung (Google Workspace): mỗi ổ là một thư mục gốc, id dạng "sd:<driveId>". Chưa thử trên tài khoản Workspace thật. */
    private fun listSharedDrives(s: Source): List<CloudItem> {
        val out = ArrayList<CloudItem>(); var token: String? = null
        do {
            val u = "https://www.googleapis.com/drive/v3/drives?pageSize=100&fields=" + Uri.encode("nextPageToken,drives(id,name)")
            val j = getJson(s, if (token == null) u else u + "&pageToken=" + Uri.encode(token))
            val a = j.optJSONArray("drives")
            for (i in 0 until (a?.length() ?: 0)) { val o = a!!.getJSONObject(i); out += CloudItem(DriveRules.DRIVE_PREFIX + o.getString("id"), o.optString("name"), true, DriveRules.FOLDER) }
            token = j.optString("nextPageToken").ifEmpty { null }
        } while (token != null)
        return out
    }

    private fun extFor(name: String, mime: String): String {
        val e = name.substringAfterLast('.', "").lowercase()
        if (e in AUDIO_EXTS) return e
        return when {
            mime.contains("flac") -> "flac"
            mime.contains("mpeg") -> "mp3"
            mime.contains("wav") -> "wav"
            mime.contains("mp4") || mime.contains("m4a") || mime.contains("aac") -> "m4a"
            mime.contains("ogg") -> "ogg"
            else -> ""
        }
    }
    fun extOf(name: String) = extFor(name, "")
    /** Mục là file nhạc (cùng điều kiện với [walk]). */
    fun isAudioItem(x: CloudItem) = extFor(x.name, x.mime).isNotEmpty() && (isAudioName(x.name) || x.mime.startsWith("audio/"))
    /** Tiền tố đường dẫn bài hát của nguồn: gd:// , od:// hoặc gl:// . */
    fun pathPrefix(s: Source) = if (isLink(s.type)) "gl" else if (s.type == "gdrive") "gd" else "od"

    /** Quét toàn bộ cây thư mục (không đệ quy; chống vòng lặp shortcut và file trùng — xem [DriveWalker]). Lỗi ở thư mục gốc được ném ra; lỗi ở thư mục con thì bỏ qua thư mục đó. */
    fun walk(s: Source, cancelled: () -> Boolean, progress: (folders: Int, files: Int) -> Unit, rep: ScanResult.Report?, sink: (CloudFile) -> Unit): Int {
        val prefix = if (isLink(s.type)) "gl" else if (s.type == "gdrive") "gd" else "od"
        val roots = DriveRules.splitRoots(s.root)
        val seen = HashSet<String>()   // file xuất hiện ở nhiều thư mục gốc (vd. cùng file nằm cả trong Drive của tôi lẫn mục được chia sẻ) chỉ tính một lần
        var failed = 0; var firstErr: Exception? = null; var okRoots = 0
        for (root in roots) {
            if (cancelled()) { rep?.cancelled = true; break }
            val r = try {
                DriveWalker.walk(
                    { id -> list(s, id).map { DriveWalker.Item(it.id, it.name, it.folder, it.mime, it.size, it.mtime) } },
                    root, 8000, cancelled, { f, n -> progress(f, n) },
                    { x -> extFor(x.name, x.mime).isNotEmpty() && (isAudioName(x.name) || x.mime.startsWith("audio/")) },
                    { x, dir -> if (seen.add(x.id)) sink(CloudFile("$prefix://${s.id}/${x.id}", x.name, dir, x.size, x.mtime)) })
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { if (roots.size == 1) throw e; if (firstErr == null) firstErr = e; failed++; rep?.error(); continue }
            okRoots++
            if (r.cancelled) rep?.cancelled = true
            if (r.limitReached) rep?.limitReached = true
            repeat(r.failed) { rep?.error() }
            failed += r.failed
            if (r.duplicateFiles + r.loopsSkipped > 0) AppLog.i("Drive", "${s.name}: bỏ ${r.duplicateFiles} file trùng id, ${r.loopsSkipped} thư mục/shortcut vòng lặp")
            if (r.cancelled) break
        }
        if (okRoots == 0 && firstErr != null) throw firstErr   // mọi thư mục gốc đều lỗi: báo lỗi như trước, không coi là thư viện rỗng
        return failed
    }

    /** Đọc nội dung file (hỗ trợ Range/tua), tự gắn token mới nhất cho mỗi lần mở kết nối. */
    fun reader(path: String): RemoteReader {
        val scheme = path.substringBefore("://")
        val rest = path.substringAfter("://")
        val sid = rest.substringBefore('/'); val fid = rest.substringAfter('/', "")
        val s = SourceStore.get(sid) ?: throw IOException("Nguồn đã bị xoá")
        if (scheme == "gl") return HttpReader(PublicDrive.fileUrl(fid), null, rejectHtml = true)
        val url = if (scheme == "gd") "https://www.googleapis.com/drive/v3/files/${Uri.encode(fid)}?alt=media&supportsAllDrives=true"
        else if (DriveRules.oneDriveShared(fid) != null) DriveRules.oneDriveShared(fid)!!.let { "https://graph.microsoft.com/v1.0/drives/${Uri.encode(it[0])}/items/${Uri.encode(it[1])}/content" }
        else "https://graph.microsoft.com/v1.0/me/drive/items/${Uri.encode(fid)}/content"
        return HttpReader(url, null) { bearer(s) }
    }

    /** (nhãn tài khoản, loại "personal"/"work") */
    fun profile(type: String, access: String): Pair<String, String> {
        fun get(url: String): JSONObject = Http.client.newCall(Request.Builder().url(url).header("Authorization", "Bearer $access").build()).execute().use {
            if (!it.isSuccessful) throw IOException("Không đọc được thông tin tài khoản (${it.code})")
            JSONObject(it.body!!.string())
        }
        if (type == "gdrive") {
            val u = get("https://www.googleapis.com/drive/v3/about?fields=" + Uri.encode("user(emailAddress,displayName)")).optJSONObject("user")
            val mail = u?.optString("emailAddress").orEmpty().ifEmpty { u?.optString("displayName").orEmpty() }
            return mail to (if (mail.endsWith("@gmail.com") || mail.endsWith("@googlemail.com")) "personal" else "work")
        }
        val me = get("https://graph.microsoft.com/v1.0/me?\$select=userPrincipalName,displayName,mail")
        val name = me.optString("mail").ifEmpty { me.optString("userPrincipalName") }.ifEmpty { me.optString("displayName") }
        val kind = runCatching { get("https://graph.microsoft.com/v1.0/me/drive?\$select=driveType").optString("driveType") }.getOrDefault("")
        return name to (if (kind == "personal") "personal" else "work")
    }
}
