package com.grape.play

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Tự quét lại bộ nhớ máy khi có file nhạc mới/đổi: nghe thay đổi của MediaStore khi app đang chạy, và so dấu vân tay mỗi lần mở lại app.
 * Chỉ quét sau khi thay đổi đã lắng xuống; lần quét dùng lại thẻ của file không đổi (xem [Library.rescanLocal]).
 */
object LibraryWatch {
    private const val SETTLE_MS = 10_000L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var watching = false
    private var pending: Job? = null

    /** Gọi khi app hiện lên và đã có quyền đọc nhạc. */
    @Synchronized fun start(ctx: Context) {
        val app = ctx.applicationContext
        if (!watching) watching = runCatching {
            app.contentResolver.registerContentObserver(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, true, object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean, uri: Uri?) = schedule(app, SETTLE_MS)
            })
        }.isSuccess
        schedule(app, SETTLE_MS / 4)
    }

    /** Đang có lượt chờ thì thôi: thay đổi dồn dập (chép cả thư mục) không đẩy lùi mãi. */
    @Synchronized private fun schedule(app: Context, wait: Long) {
        if (pending?.isActive == true) return
        pending = scope.launch {
            delay(wait)
            while (Library.localScanning) delay(SETTLE_MS)
            synchronized(this@LibraryWatch) { pending = null }   // thay đổi đến trong lúc quét sẽ được xếp lượt kế tiếp
            runCatching { check(app) }.onFailure { AppLog.i("Library", "tự quét lỗi: ${it.message}") }
        }
    }

    private suspend fun check(app: Context) {
        val prefs = app.getSharedPreferences("scanmeta", Context.MODE_PRIVATE)
        val sig = signature(app)
        val stored = prefs.getString("mediaSig", null)
        if (LibraryChange.rescanDue(stored, sig, prefs.getLong("localDone", 0L), System.currentTimeMillis())) {
            AppLog.i("Library", "tự quét bộ nhớ: " + if (stored != null && sig != stored) "có thay đổi file nhạc" else "đến lượt kiểm tra lại")
            Library.loadCacheOnly(app)
            Library.rescanLocal(app)
        }
        if (sig != null) prefs.edit().putString("mediaSig", sig).apply()
    }

    private fun signature(app: Context): String? = runCatching {
        @Suppress("DEPRECATION") val cols = arrayOf(MediaStore.Audio.Media.DATA, MediaStore.Audio.Media.SIZE, MediaStore.Audio.Media.DATE_MODIFIED)
        app.contentResolver.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, cols, null, null, null)?.use { c ->
            var n = 0; var sum = 0L
            while (c.moveToNext()) { n++; sum = LibraryChange.add(sum, c.getString(0), c.getLong(1), c.getLong(2)) }
            LibraryChange.signature(n, sum)
        }
    }.getOrNull()
}
