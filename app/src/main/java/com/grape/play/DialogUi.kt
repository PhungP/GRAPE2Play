package com.grape.play

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.view.WindowManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import android.os.Looper
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.net.URLDecoder

/** Khung hộp thoại chung (Tìm nhanh, Ảnh bìa). */
internal val ui = Handler(Looper.getMainLooper())
private val dlgDark = Build.VERSION.SDK_INT < 31   // Android < 12 không làm mờ nền được: kính tối

@Composable
internal fun DialogFrame(title: String, back: String?, onBack: () -> Unit, onClose: () -> Unit, wide: Boolean = false, big: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val first = remember { FocusRequester() }
    LaunchedEffect(title) { runCatching { first.requestFocus() } }
    val maxH = if (Device.tv) (if (wide) 720.dp else 520.dp) else (LocalConfiguration.current.screenHeightDp * 0.9f).dp
    Dialog(onDismissRequest = { if (back != null) onBack() else onClose() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val gl = 85
        val bl = 0
        val view = LocalView.current
        SideEffect {
            val w = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
            w.setDimAmount(if (GlassTheme.on) 0.08f else if (gl < 100) 0.15f else 0.5f)
            if (Build.VERSION.SDK_INT >= 31) {
                if (bl > 0) {
                    w.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                    val lp = w.attributes; lp.blurBehindRadius = intArrayOf(0, 16, 32, 56)[bl.coerceIn(0, 3)]; w.attributes = lp
                } else w.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            }
        }
        val al = gl / 100f
        // big = cùng cỡ cửa sổ phổ tần (TV 80% × 88% màn hình; điện thoại gần kín màn hình)
        val compactUi = LocalCompact.current
        val base = if (big) (if (compactUi) Modifier.dlgW(1500).dlgH(1000) else Modifier.dlgFrac(0.8f).dlgHFrac(0.88f))
            else (if (wide && Device.tv) Modifier.dlgFrac(0.84f) else Modifier.dlgW(560)).heightIn(max = maxH)
        val surf = when (Themes.style.value) {
            GlassTheme.ID -> if (dlgDark) base.clip(RoundedCornerShape(30.dp)).background(Color(0xFF141226).copy(alpha = al * 0.8f)).border(1.dp, androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0x99FFFFFF), Color(0x1AFFFFFF), Color(0x4DFFFFFF))), RoundedCornerShape(30.dp)) else base.clip(RoundedCornerShape(30.dp)).background(Color.Black.copy(alpha = 0.62f)).background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color.White.copy(alpha = (0.18f + (al - 0.7f) * 1.07f) * 0.4f), Color.White.copy(alpha = (0.18f + (al - 0.7f) * 1.07f) * 0.2f)))).border(1.dp, androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0x99FFFFFF), Color(0x1AFFFFFF), Color(0x4DFFFFFF))), RoundedCornerShape(30.dp))
            5, 6, 7, 8, 9, 10 -> base.clip(RoundedCornerShape(12.dp)).background(C.Bg.copy(alpha = al)).sfPanel(12.dp)
            4 -> base.clip(RoundedCornerShape(4.dp)).background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(C.Panel.copy(alpha = al), C.Side.copy(alpha = al)))).border(1.dp, C.Line, RoundedCornerShape(4.dp))
            1 -> base.clip(RoundedCornerShape(22.dp)).background(C.Panel.copy(alpha = al))
            else -> base.clip(RoundedCornerShape(12.dp)).background(C.Panel.copy(alpha = al)).border(1.dp, C.Line, RoundedCornerShape(12.dp))
        }
        Column(surf.padding(18.dp, 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (back != null) Focusable(onBack, requester = first) { T("◂ $back", 14, C.Gold, Modifier.padding(12.dp, 5.dp)) }
                T(Lang.tr(title).uppercase(), 13, C.Muted, spaced = true, modifier = Modifier.weight(1f))
                Focusable(onClose, requester = if (back == null) first else null) { T("Đóng", 14, C.Muted, Modifier.padding(12.dp, 5.dp)) }
            }
            Column(Modifier.weight(1f, fill = !big).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
        }
    }
}

@Composable
internal fun Btn(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Focusable(onClick, modifier.fillMaxWidth(), RoundedCornerShape(8.dp)) { T(text, 15, C.Gold, Modifier.padding(12.dp, 7.dp), bold = true, lines = 2) }

/** Rút gọn thông báo lỗi để không tràn cửa sổ (bỏ phần trích nguyên văn JSON). */
internal fun errText(e: Throwable): String {
    var m = e.message ?: "Lỗi"
    val i = m.indexOf(" of {"); if (i > 0) m = m.substring(0, i)
    val j = m.indexOf(" of ["); if (j > 0) m = m.substring(0, j)
    return m.lineSequence().first().take(140)
}


