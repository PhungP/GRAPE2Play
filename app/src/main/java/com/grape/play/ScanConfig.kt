package com.grape.play

import android.content.Context

/** Cấu hình quét NAS (SMB): số thư mục liệt kê song song và độ sâu tối đa. Mặc định giữ hành vi cũ (1 luồng, sâu 12); chỉ đổi khi người dùng chọn. */
object ScanConfig {
    private var sp: android.content.SharedPreferences? = null
    fun init(ctx: Context) { if (sp == null) sp = ctx.applicationContext.getSharedPreferences("scan_cfg", Context.MODE_PRIVATE) }
    fun parallel(): Int = ScanFilter.clampParallel(sp?.getInt("smb_parallel", ScanFilter.DEFAULT_PARALLEL) ?: ScanFilter.DEFAULT_PARALLEL)
    fun depth(): Int = ScanFilter.clampDepth(sp?.getInt("max_depth", ScanFilter.DEFAULT_DEPTH) ?: ScanFilter.DEFAULT_DEPTH)
    fun setParallel(n: Int) { sp?.edit()?.putInt("smb_parallel", ScanFilter.clampParallel(n))?.apply() }
    fun setDepth(n: Int) { sp?.edit()?.putInt("max_depth", ScanFilter.clampDepth(n))?.apply() }
}
