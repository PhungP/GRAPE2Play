package com.grape.play

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider

/** Cửa sổ thông báo/xác nhận trên điện thoại: căn giữa, một nút vàng rộng hết khung (nút phụ nếu có chỉ là chữ). Chạm ra ngoài hoặc Quay lại để đóng. */
@Composable
fun PromptDialog(title: String, message: String, action: String, onAction: () -> Unit, onDismiss: () -> Unit, warning: Boolean = false, secondary: String? = null) {
    PhoneCard(onDismiss) {
        if (warning) WarningTriangle()
        DialogTitle(title)
        DialogText(message)
        Spacer(Modifier.height(4.dp))
        GoldButton(action, onAction)
        if (secondary != null) TextAction(secondary, Modifier.fillMaxWidth(), onClick = onDismiss)
    }
}

/** Vỏ cửa sổ điện thoại: nền tối, viền mảnh, bo 20dp, rộng tối đa 360dp, làm tối phía sau. */
@Composable
fun PhoneCard(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        DimBehind()
        Column(
            Modifier.phoneCard().verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp), content = content,
        )
    }
}

/** Gọi bên trong nội dung Dialog. */
@Composable
fun DimBehind() {
    val view = LocalView.current
    SideEffect { (view.parent as? DialogWindowProvider)?.window?.setDimAmount(0.72f) }
}

@Composable
fun Modifier.phoneCard(): Modifier {
    val shape = RoundedCornerShape(20.dp)
    return padding(horizontal = 24.dp, vertical = 16.dp).widthIn(max = 360.dp).fillMaxWidth().clip(shape).background(Color(0xFF15130E)).border(1.dp, C.Line, shape)
}

@Composable
fun DialogTitle(text: String) = Text(Lang.tr(text), Modifier.fillMaxWidth(), color = C.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)

@Composable
fun DialogText(text: String) = Text(Lang.tr(text), Modifier.fillMaxWidth(), color = C.Muted, fontSize = 14.sp, lineHeight = 21.sp, textAlign = TextAlign.Center)

@Composable
fun GoldButton(text: String, onClick: () -> Unit) =
    Box(Modifier.fillMaxWidth().heightIn(min = 46.dp).clip(RoundedCornerShape(14.dp)).background(C.Gold).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
        Text(Lang.tr(text), color = Color(0xFF141006), fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }

@Composable
fun TextAction(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Box(modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(Lang.tr(text), color = C.Muted, fontSize = 14.sp)
    }

@Composable
private fun WarningTriangle() {
    val gold = C.Gold
    Canvas(Modifier.size(52.dp, 46.dp)) {
        val line = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val edge = Path().apply { moveTo(size.width / 2, 2.dp.toPx()); lineTo(size.width - 2.dp.toPx(), size.height - 2.dp.toPx()); lineTo(2.dp.toPx(), size.height - 2.dp.toPx()); close() }
        drawPath(edge, gold, style = line)
        drawLine(gold, Offset(size.width / 2, size.height * .36f), Offset(size.width / 2, size.height * .64f), 3.dp.toPx(), StrokeCap.Round)
        drawCircle(gold, 2.dp.toPx(), Offset(size.width / 2, size.height * .80f))
    }
}
