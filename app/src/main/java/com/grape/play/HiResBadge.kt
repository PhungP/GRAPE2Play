package com.grape.play

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp

/**
 * Nhãn "HI-RES" dạng chữ nhỏ (viền mảnh) — chỉ còn dùng trong danh sách bài hát ([TrackRow]) trên điện thoại/máy tính bảng.
 * Trên TV ([Device.tv]) hàm không vẽ gì (không chiếm chỗ).
 */
@Composable
fun HiResBadge(modifier: Modifier = Modifier, size: Int = 11) {
    if (Device.tv) return
    T("HI-RES", size, C.Gold, modifier.border(1.dp, C.Gold.copy(alpha = 0.55f), RoundedCornerShape(5.dp)).padding(horizontal = 5.dp, vertical = 1.dp), bold = true, lines = 1)
}

/** Điều kiện hiển thị nhãn: không phải TV và bài đạt quy tắc nguồn (xem [HiRes]). Hàm thuần (đọc cờ thiết bị), test được. */
fun hiResShown(tv: Boolean, t: Track, info: AudioInfo? = null): Boolean = !tv && HiRes.forTrack(t, info)

/**
 * Nhãn vuông "Hi-Res AUDIO" (ảnh res/drawable-nodpi/hires_badge.png). Luôn vuông, co giãn theo kích thước được truyền vào.
 * Đặt bằng [HiResCornerBadge] để nằm góc dưới phải ảnh bìa.
 */
@Composable
fun HiResSquareBadge(modifier: Modifier = Modifier) {
    Image(painterResource(R.drawable.hires_badge), contentDescription = "Hi-Res Audio", modifier = modifier.aspectRatio(1f))
}

/** Gắn nhãn vuông vào góc DƯỚI PHẢI của hộp ảnh bìa ([frac] = cạnh nhãn / chiều rộng ảnh bìa). Gọi bên trong Box của ảnh bìa. */
@Composable
fun BoxScope.HiResCornerBadge(frac: Float = 0.10f, margin: Int = 10) {
    HiResSquareBadge(Modifier.align(Alignment.BottomEnd).padding(end = margin.dp, bottom = margin.dp).fillMaxWidth(frac))
}
