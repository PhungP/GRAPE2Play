package com.grape.play

import android.content.Context
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbManager
import android.os.StatFs
import android.os.storage.StorageManager
import java.io.File

/**
 * Loại ổ lưu trữ cho thẻ ở thư mục gốc của Thư viện (TV / USB / thẻ nhớ / ổ ngoài). Dựa trên StorageManager + UsbManager, KHÔNG dựa vào tên thư mục;
 * quy tắc phân loại và giới hạn xem [StorageRules]. Không chắc → "ổ ngoài" trung tính. Chưa thử trên TV/USB/thẻ SD thật.
 */
object StorageVolumes {
    /** Gốc ổ ("/storage/<uuid>" hoặc gốc bộ nhớ trong) → loại. Cập nhật khi nạp thư viện, quét, cắm/rút. */
    @Volatile private var kinds: Map<String, StorageRules.Kind> = emptyMap()

    fun refresh(ctx: Context) {
        runCatching {
            val sm = ctx.getSystemService(Context.STORAGE_SERVICE) as StorageManager
            val vols = sm.storageVolumes
            val removable = vols.count { it.isRemovable && !it.isPrimary && it.uuid != null }
            val usbMass = runCatching {
                (ctx.getSystemService(Context.USB_SERVICE) as UsbManager).deviceList.values.count { d ->
                    (0 until d.interfaceCount).any { d.getInterface(it).interfaceClass == UsbConstants.USB_CLASS_MASS_STORAGE }
                }
            }.getOrDefault(0)
            val m = HashMap<String, StorageRules.Kind>()
            for (v in vols) {
                val internal = v.isPrimary || !v.isRemovable
                val root = if (internal) null else v.uuid?.let { "/storage/$it" }
                if (internal) continue        // bộ nhớ trong nhận diện theo localRoot (emulated)
                if (root != null && v.state == android.os.Environment.MEDIA_MOUNTED)
                    m[root] = StorageRules.classify(false, v.getDescription(ctx), removable, usbMass)
            }
            kinds = m
        }
    }

    /** Loại ổ của một gốc (kết quả của [localRoot]). Ổ chưa biết (chưa refresh/đã rút) → EXTERNAL. */
    fun kindOf(root: String?): StorageRules.Kind = when {
        root == null -> StorageRules.Kind.EXTERNAL
        root.startsWith("/storage/emulated") || root.startsWith("/sdcard") -> StorageRules.Kind.TV
        else -> kinds[root] ?: StorageRules.Kind.EXTERNAL
    }

    /** true nếu đã phân loại được ổ này (có trong danh sách volume đang gắn). */
    fun known(root: String): Boolean = kinds.containsKey(root)

    /** Tên hiển thị của gốc ổ. Ổ chưa phân loại giữ nhãn cũ "USB <id>" để đường dẫn đã lưu vẫn khớp. */
    fun label(root: String): String {
        val id = root.substringAfterLast('/')
        return when {
            root.startsWith("/storage/emulated") || root.startsWith("/sdcard") -> if (Device.tv) "Bộ nhớ TV" else "Bộ nhớ máy"
            !known(root) -> "USB $id"
            else -> when (kindOf(root)) { StorageRules.Kind.SD -> "Thẻ nhớ $id"; StorageRules.Kind.EXTERNAL -> "Ổ ngoài $id"; else -> "USB $id" }
        }
    }

    /** (còn trống, tổng) tính bằng byte; null nếu không đọc được. Gọi trên luồng nền. */
    fun space(root: String?): Pair<Long, Long>? = root?.let {
        runCatching { val p = if (it == "/sdcard") android.os.Environment.getExternalStorageDirectory().path else it; if (!File(p).exists()) return null
            StatFs(p).let { s -> s.availableBytes to s.totalBytes } }.getOrNull()?.takeIf { it.second > 0 }
    }
}
