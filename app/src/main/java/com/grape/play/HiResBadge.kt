package com.grape.play

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Nhãn "HI-RES" chỉ dành cho ĐIỆN THOẠI/máy tính bảng: champagne gold, nhỏ gọn, viền mảnh. Không dùng logo/hình có bản quyền.
 * Trên TV ([Device.tv]) hàm không vẽ gì (không chiếm chỗ). Người gọi cũng nên kiểm tra [hiResShown] để tránh tạo hàng thừa.
 */
@Composable
fun HiResBadge(modifier: Modifier = Modifier, size: Int = 11) {
    if (Device.tv) return
    T("HI-RES", size, C.Gold, modifier.border(1.dp, C.Gold.copy(alpha = 0.55f), RoundedCornerShape(5.dp)).padding(horizontal = 5.dp, vertical = 1.dp), bold = true, lines = 1)
}

/** Điều kiện hiển thị nhãn: không phải TV và bài đạt quy tắc nguồn (xem [HiRes]). Hàm thuần (đọc cờ thiết bị), test được. */
fun hiResShown(tv: Boolean, t: Track, info: AudioInfo? = null): Boolean = !tv && HiRes.forTrack(t, info)
