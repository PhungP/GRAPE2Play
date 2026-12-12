package com.grape.play

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.net.URLDecoder

/**
 * Nhập văn bản (ví dụ link Google Drive) bằng điện thoại: TV mở máy chủ HTTP tạm trong mạng LAN (chỉ khi khung nhập đang mở, kèm mã ngẫu nhiên
 * trong địa chỉ), người dùng quét mã QR, dán nội dung vào trang trên điện thoại rồi bấm Gửi. Không gửi gì ra Internet.
 */
class PhoneTextLink(private val title: String, private val hint: String, private val onText: (String) -> Unit) {
    private val token = java.util.UUID.randomUUID().toString().replace("-", "").take(16)
    private var server: PairServer? = null
    var url: String? = null; private set

    fun start(): Boolean {
        if (server != null) return true
        val ip = CloudAuth.lanIp() ?: return false
        for (p in 8800..8809) {
            val s = PairServer(p) { m, path, body -> handle(m, path, body) }
            if (runCatching { s.start() }.isSuccess) { server = s; url = "http://$ip:$p/?t=$token"; return true }
        }
        return false
    }
    fun stop() { server?.stop(); server = null; url = null }

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
    private fun form(body: String): Map<String, String> = body.split('&').filter { it.isNotEmpty() }.associate {
        val kv = it.split('=', limit = 2)
        URLDecoder.decode(kv[0], "UTF-8") to URLDecoder.decode(kv.getOrElse(1) { "" }.replace('+', ' '), "UTF-8")
    }
    private fun page(msg: String, inner: String) = "<!doctype html><html><head><meta charset=utf-8><meta name=viewport content='width=device-width,initial-scale=1'><title>GRAPE2Play</title></head>" +
        "<body style='font-family:sans-serif;padding:18px;max-width:640px;margin:auto;line-height:1.5'><h2>GRAPE2Play</h2>" +
        (if (msg.isNotEmpty()) "<p style='background:#e6f4ea;padding:10px;border-radius:8px'><b>${esc(msg)}</b></p>" else "") + inner + "</body></html>"

    private fun handle(method: String, path: String, body: String): Pair<Int, String> {
        val t = path.substringAfter('?', "").split('&').firstOrNull { it.startsWith("t=") }?.substring(2)
        if (t != token) return 403 to page("", "<p>Liên kết đã hết hạn. Hãy mở lại khung nhập trên TV và quét lại mã QR. / Link expired — reopen the input on the TV and scan the QR code again.</p>")
        val tq = "?t=$token"
        if (method == "POST" && path.substringBefore('?') == "/send") {
            val text = form(body)["q"].orEmpty().trim()
            if (text.isEmpty()) return 200 to page("", "<p><a href='/$tq'>${Lang.tr("← Quay lại")}</a></p>")
            onText(text)
            return 200 to page(Lang.tr("Đã gửi tới TV ✓"), "<p><a href='/$tq'>${Lang.tr("Gửi tiếp →")}</a></p>")
        }
        return 200 to page("", "<h3>${esc(Lang.tr(title))}</h3><p style='color:#555'>${esc(Lang.tr(hint))}</p>" +
            "<form method=post action='/send$tq'><textarea name=q rows=5 style='width:100%;font-size:16px' autocomplete=off></textarea>" +
            "<p><button style='font-size:18px;padding:10px 24px'>${Lang.tr("Gửi tới TV")}</button></p></form>")
    }
}

/** Nút “Nhập bằng điện thoại” + mã QR (chỉ trên TV). [onText] nhận nội dung dán trên điện thoại. */
@Composable
fun PhoneTextInput(title: String, hint: String, onText: (String) -> Unit) {
    if (!Device.tv) return
    val cb = rememberUpdatedState(onText)
    val link = remember { PhoneTextLink(title, hint) { cb.value(it) } }
    var url by remember { mutableStateOf<String?>(null) }
    var msg by remember { mutableStateOf("") }
    DisposableEffect(Unit) { onDispose { link.stop() } }
    GhostButton(if (url == null) "📱 Nhập bằng điện thoại (quét mã QR)" else "✕ Đóng mã QR", color = C.Gold) {
        if (url != null) { link.stop(); url = null } else if (link.start()) { url = link.url; msg = "" } else msg = "Không lấy được địa chỉ mạng. Kiểm tra TV đã nối Wi-Fi/LAN."
    }
    if (msg.isNotEmpty()) T(msg, 14, C.Gold, lines = 2)
    val u = url
    if (u != null) Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
        QrCode(u, 190.dp)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
            T("Quét mã bằng điện thoại (cùng Wi-Fi với TV), dán nội dung vào trang hiện ra rồi bấm Gửi — nội dung sẽ điền vào ô trên TV.", 15, lines = 4)
            T(u, 12, C.Muted, lines = 2)
        }
    }
}
