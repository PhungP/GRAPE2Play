package com.grape.play

import android.content.Context
import android.content.SharedPreferences

/**
 * Các khoá đăng nhập đám mây KHÔNG còn nằm trong mã nguồn.
 * Điền vào file local.properties (đã bị .gitignore) ở thư mục gốc dự án:
 *
 *   GOOGLE_CLIENT_ID=xxxx.apps.googleusercontent.com
 *   GOOGLE_CLIENT_SECRET=GOCSPX-xxxx
 *   MS_CLIENT_ID=xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx   (tuỳ chọn, mặc định dùng ID có sẵn)
 *
 * Gradle đọc các dòng này và sinh ra BuildConfig khi build. Để trống thì app vẫn chạy,
 * chỉ là bấm Google Drive / OneDrive sẽ báo "chưa cấu hình".
 * (Có thể đặt cùng tên làm biến môi trường khi build trên CI.)
 */
object OAuthConfig {
    /** Google Cloud Console ▸ Credentials ▸ OAuth client ID, loại "Desktop app". */
    val GOOGLE_CLIENT_ID: String = BuildConfig.GOOGLE_CLIENT_ID
    /** Client secret của OAuth client loại Desktop (Google vẫn yêu cầu gửi, dù không thực sự bí mật). */
    val GOOGLE_CLIENT_SECRET: String = BuildConfig.GOOGLE_CLIENT_SECRET
    /** Azure portal ▸ App registrations ▸ Application (client) ID. */
    val MS_CLIENT_ID: String = BuildConfig.MS_CLIENT_ID
}

/**
 * Client ID/Secret Google RIÊNG của người dùng (tuỳ chọn, mục "Nâng cao" khi thêm Google Drive): mỗi người dùng hạn mức của chính họ,
 * không dùng chung hạn mức 100 người của client có sẵn trong app. Secret được mã hoá bằng Keystore. Nguồn đã đăng nhập bằng client có sẵn
 * vẫn làm mới token bằng client có sẵn (token gắn với client đã cấp); chỉ nguồn đăng nhập sau khi đặt client riêng mới dùng client riêng.
 */
/** Nguồn OneDrive nào đã đăng nhập với quyền đọc thư mục được chia sẻ (Files.Read.All). Nguồn cũ giữ quyền cũ (Files.Read) để token không bị vô hiệu. */
object MsScope {
    private var sp: SharedPreferences? = null
    @Synchronized fun init(ctx: Context) { if (sp == null) sp = ctx.applicationContext.getSharedPreferences("ms_scope", Context.MODE_PRIVATE) }
    private fun set(): Set<String> = sp?.getStringSet("shared", emptySet()) ?: emptySet()
    fun shared(sourceId: String) = sourceId in set()
    @Synchronized fun mark(sourceId: String, shared: Boolean) {
        val p = sp ?: return
        p.edit().putStringSet("shared", HashSet(set()).apply { if (shared) add(sourceId) else remove(sourceId) }).apply()
    }
}

object GoogleClient {
    private var sp: SharedPreferences? = null
    @Synchronized fun init(ctx: Context) { if (sp == null) sp = ctx.applicationContext.getSharedPreferences("google_client", Context.MODE_PRIVATE) }

    fun customId(): String = sp?.getString("id", "")?.trim().orEmpty()
    fun customSecret(): String = sp?.getString("secret", "")?.let { SecretBox.decrypt(it) }.orEmpty().trim()
    fun hasCustom(): Boolean = customId().isNotEmpty() && customSecret().isNotEmpty()

    /** false nếu không mã hoá được secret (khi đó không lưu gì, tránh để secret dạng rõ). */
    @Synchronized fun save(id: String, secret: String): Boolean {
        val p = sp ?: return false
        val enc = SecretBox.encrypt(secret.trim()) ?: return false
        p.edit().putString("id", id.trim()).putString("secret", enc).apply(); return true
    }
    @Synchronized fun clear() { sp?.edit()?.remove("id")?.remove("secret")?.apply() }

    private fun customSources(): Set<String> = sp?.getStringSet("src", emptySet()) ?: emptySet()
    /** Ghi nhớ nguồn nào đăng nhập bằng client riêng (token gắn với client đã cấp nó). */
    @Synchronized fun mark(sourceId: String, custom: Boolean) {
        val p = sp ?: return
        p.edit().putStringSet("src", HashSet(customSources()).apply { if (custom) add(sourceId) else remove(sourceId) }).apply()
    }

    private fun builtIn() = OAuthConfig.GOOGLE_CLIENT_ID to OAuthConfig.GOOGLE_CLIENT_SECRET
    private fun custom() = customId() to customSecret()
    /** Client dùng cho lần đăng nhập mới: client riêng nếu đã đặt, không thì client có sẵn. */
    fun forNewLogin(): Pair<String, String> = if (hasCustom()) custom() else builtIn()
    /** Client dùng để làm mới token của một nguồn đã có. */
    fun forSource(sourceId: String): Pair<String, String> = if (sourceId in customSources() && hasCustom()) custom() else builtIn()
    fun configured(): Boolean = hasCustom() || (OAuthConfig.GOOGLE_CLIENT_ID.isNotBlank() && OAuthConfig.GOOGLE_CLIENT_SECRET.isNotBlank())
}
