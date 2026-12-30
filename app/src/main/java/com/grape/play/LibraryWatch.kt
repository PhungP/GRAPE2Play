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
 * Tự cập nhật thư viện khi có file nhạc mới/đổi/xoá: nghe thay đổi của MediaStore khi app đang chạy, và kiểm tra mỗi lần mở lại app.
 * Không quét lại cả bộ nhớ: chỉ đọc các file khác với thư viện đã lưu (xem [Library.applyLocalChanges]).
 */
object LibraryWatch {
    private const val SETTLE_MS = 3_000L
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
        schedule(app, 1_000L)
    }

    /** Đang có lượt chờ thì thôi: thay đổi dồn dập (chép cả thư mục) không đẩy lùi mãi. */
    @Synchronized private fun schedule(app: Context, wait: Long) {
        if (pending?.isActive == true) return
        pending = scope.launch {
            delay(wait)
            synchronized(this@LibraryWatch) { pending = null }   // thay đổi đến trong lúc cập nhật sẽ được xếp lượt kế tiếp
            runCatching {
                Library.loadCacheOnly(app)
                if (!Library.applyLocalChanges(app)) schedule(app, 10_000L)   // đang quét đầy đủ: thử lại sau
            }.onFailure { AppLog.i("Library", "tự cập nhật lỗi: ${it.message}") }
        }
    }
}
