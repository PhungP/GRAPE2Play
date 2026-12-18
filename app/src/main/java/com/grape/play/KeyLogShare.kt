package com.grape.play

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File

/** Spike S0d: xuất nhật ký phím media (trong bộ nhớ) ra file để gửi. Không đụng USB. */
object KeyLogShare {
    fun share(ctx: Context): String = try {
        val f = File(File(ctx.cacheDir, "logs").apply { mkdirs() }, "GRAPE2Play-keylog.txt")
        f.writeText(KeyEventLog.dump())
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", f)
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(send, "Nhật ký phím").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        "Đã xuất nhật ký phím."
    } catch (e: Exception) { "Không xuất được: ${e.message}" }
}
