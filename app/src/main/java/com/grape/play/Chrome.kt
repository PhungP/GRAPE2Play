package com.grape.play

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Trạng thái các hộp thoại toàn cục mở từ thanh bên trái (hiển thị ở MainActivity). */
object Overlay {
    val spectrum = mutableStateOf(false)
    val exit = mutableStateOf(false)
    /** Hộp thoại Tìm nhanh / Playlist đã lưu. [quickStart] = "quick" | "plist". */
    val quick = mutableStateOf(false)
    var quickStart = "quick"
    /** Hộp thoại "Ảnh bìa". */
    val media = mutableStateOf(false)
    /** Hộp thoại "Thông tin bài hát" của bài đang phát (không AI). */
    val info = mutableStateOf(false)
    var mediaStart = "menu"
}

/**
 * Thanh điều hướng mỏng bên trái: logo + 6 mục (Đang phát, Thư viện, Nguồn nhạc, Đầu ra, Phổ tần, Cài đặt), biểu tượng đường nét mảnh;
 * mục đang mở có nền nhấn. Góc dưới: huy hiệu, Thoát và Quét lại. Nguồn nhạc / Đầu ra là trang riêng (Screen.SOURCES / Screen.OUTPUT).
 * Hai tham số cuối giữ lại để tương thích, không còn dùng.
 */
@Composable
@Suppress("UNUSED_PARAMETER")
fun Rail(cur: Screen, onNav: (Screen) -> Unit, onSources: () -> Unit = {}, onOut: () -> Unit = {}) {
    val ctx = LocalContext.current
    val scanning by Library.scanning.collectAsState()
    val count by Library.tracks.collectAsState()
    val remote by Playback.remote.collectAsState()
    val st = Themes.style.value
    val rm = when (st) {
        5 -> Modifier.padding(start = 12.dp, top = 12.dp, bottom = 12.dp).width(132.dp).fillMaxHeight().sfPanel()
        4 -> Modifier.width(132.dp).fillMaxHeight().background(Brush.verticalGradient(listOf(C.Panel, C.Side))).drawBehind {
            drawLine(Brush.verticalGradient(listOf(Color.Transparent, C.Gold.copy(alpha = .5f), Color.Transparent)), Offset(size.width - 1f, 0f), Offset(size.width - 1f, size.height), 2f)
        }
        GlassTheme.ID -> Modifier.padding(start = 16.dp, top = 16.dp, bottom = 16.dp).width(132.dp).fillMaxHeight().glassPanel(36.dp)
        else -> Modifier.width(132.dp).fillMaxHeight().background(C.Side)
    }
    Column(
        rm.padding(horizontal = 8.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        GrapeLogo(Modifier.size(56.dp))
        Wordmark(15, Modifier.padding(top = 4.dp))
        LimitedBadge()
        Spacer(Modifier.height(10.dp))
        RailItem(Icons.Outlined.MusicNote, "Đang phát", cur == Screen.NOW) { onNav(Screen.NOW) }
        RailItem(Icons.Outlined.GridView, "Thư viện", cur == Screen.LIB) { onNav(Screen.LIB) }
        RailItem(Icons.Outlined.PlaylistPlay, "DS phát", cur == Screen.PLAYLISTS) { onNav(Screen.PLAYLISTS) }
        RailItem(Icons.Outlined.CloudQueue, "Nguồn nhạc", cur == Screen.SOURCES) { onNav(Screen.SOURCES) }
        RailItem(Icons.Outlined.Cast, "Đầu ra", cur == Screen.OUTPUT, highlight = remote != null) { onNav(Screen.OUTPUT) }
        RailItem(Icons.Outlined.Speaker, "UPnP", cur == Screen.WIIM) { onNav(Screen.WIIM) }
        RailItem(Icons.Outlined.Equalizer, "Phổ tần", false) { Overlay.spectrum.value = true }
        RailItem(Icons.Outlined.Settings, "Cài đặt", cur == Screen.SOUND) { onNav(Screen.SOUND) }
        Spacer(Modifier.weight(1f))
        if (scanning) T("Đang quét… ${count.size} bài", 12, C.Gold)
        RailItem(Icons.Outlined.PowerSettingsNew, "Thoát", false, tintOverride = Color(0xFFE5575A)) { Overlay.exit.value = true }
    }
}

@Composable
private fun RailItem(icon: ImageVector, label: String, selected: Boolean, highlight: Boolean = false, tintOverride: Color? = null, onClick: () -> Unit) =
    Focusable(onClick, Modifier.fillMaxWidth(), RoundedCornerShape(14.dp), selected = selected) {

        Column(Modifier.fillMaxWidth().padding(vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Icon(icon, null, tint = tintOverride ?: if (selected || highlight) C.Gold else C.Muted, modifier = Modifier.size(30.dp))
            T(label, 13, if (selected) C.Gold else C.Muted, bold = selected)
        }
    }

/**
 * Huy hiệu "Limited Edition" (giữ nguyên tiếng Anh ở mọi ngôn ngữ): chữ serif nghiêng, vàng chuyển sắc, khung vàng mảnh.
 * [engraved] = khắc laser chìm trên nhôm: chữ và khung màu than, kèm vệt sáng mảnh lệch xuống dưới/phải như vết khắc lõm.
 */
@Composable
fun LimitedBadge(engraved: Boolean = false) =
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { LimitedArt(104.dp, if (engraved) AluTheme.m.gold else C.Gold) }


/**
 * Thanh điều hướng phía trên của TV Liquid Glass Hi-End: logo bên trái, các mục nằm ngang trong một dải kính.
 * Mỗi mục là một Focusable (vùng bấm cao 52dp, viền vàng + nền vàng nhạt khi D-pad chọn) nên không phụ thuộc chuột hay cảm ứng.
 * Classic không dùng thanh này: vẫn là thanh bên trái (Rail).
 */
@Composable
fun GlassTopNav(cur: Screen, onNav: (Screen) -> Unit) {
    val scanning by Library.scanning.collectAsState()
    val count by Library.tracks.collectAsState()
    val remote by Playback.remote.collectAsState()
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp).glassPanel(32.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        GrapeLogo(Modifier.size(40.dp))
        Wordmark(14, Modifier.padding(start = 6.dp, end = 14.dp))
        TopItem(Icons.Outlined.MusicNote, "Đang phát", cur == Screen.NOW) { onNav(Screen.NOW) }
        TopItem(Icons.Outlined.GridView, "Thư viện", cur == Screen.LIB) { onNav(Screen.LIB) }
        TopItem(Icons.Outlined.PlaylistPlay, "DS phát", cur == Screen.PLAYLISTS) { onNav(Screen.PLAYLISTS) }
        TopItem(Icons.Outlined.CloudQueue, "Nguồn nhạc", cur == Screen.SOURCES) { onNav(Screen.SOURCES) }
        TopItem(Icons.Outlined.Cast, "Đầu ra", cur == Screen.OUTPUT, highlight = remote != null) { onNav(Screen.OUTPUT) }
        TopItem(Icons.Outlined.Speaker, "UPnP Audio", cur == Screen.WIIM) { onNav(Screen.WIIM) }
        TopItem(Icons.Outlined.Equalizer, "Phổ tần", false) { Overlay.spectrum.value = true }
        TopItem(Icons.Outlined.Settings, "Cài đặt", cur == Screen.SOUND) { onNav(Screen.SOUND) }
        Spacer(Modifier.weight(1f))
        if (scanning) T("Đang quét… ${count.size} bài", 13, C.Gold)
        TopItem(Icons.Outlined.PowerSettingsNew, "Thoát", false, tint = Color(0xFFE5575A)) { Overlay.exit.value = true }
    }
}

@Composable
private fun TopItem(icon: ImageVector, label: String, selected: Boolean, highlight: Boolean = false, tint: Color? = null, onClick: () -> Unit) =
    Focusable(onClick, Modifier.height(52.dp), RoundedCornerShape(26.dp), selected = selected) {
        Row(Modifier.fillMaxHeight().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icon, null, tint = tint ?: if (selected || highlight) C.Gold else C.Muted, modifier = Modifier.size(26.dp))
            T(label, 16, if (selected) C.Gold else C.Text, bold = selected)
        }
    }
