package com.grape.play

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.foundation.gestures.animateScrollBy
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.grape.play.BitPerfect.DevLevel
import com.grape.play.BitPerfect.Route

private fun s(vi: String, en: String) = if (Lang.en.value) en else vi

fun connLabel(r: Route): String = when (r) {
    Route.USB -> "USB Audio"
    Route.HDMI -> "HDMI"
    Route.SPDIF -> s("S/PDIF (quang hoặc đồng trục — Android không phân biệt)", "S/PDIF (optical or coaxial — Android cannot tell)")
    Route.BLUETOOTH -> "Bluetooth"
    Route.UPNP -> "UPnP/DLNA"
    Route.CAST -> "Google Cast"
    Route.SPEAKER -> s("Loa tích hợp", "Built-in speaker")
    Route.WIRED_ANALOG -> s("Analog có dây", "Wired analog")
    Route.ROUTE_UNKNOWN -> "System Default – Route Unknown"
    else -> s("Khác", "Other")
}

fun devLevelText(l: DevLevel): String = when (l) {
    DevLevel.NONE -> s("Chưa có hồ sơ xác minh", "No verification profile")
    DevLevel.USER_DECLARED -> s("Bạn tự khai báo — chưa được xác minh", "Declared by you — not verified")
    DevLevel.REGISTRY_UNVERIFIED -> s("Có trong danh mục nhưng chưa có căn cứ Bit-perfect cho phương thức này", "In the registry, but no Bit-perfect basis for this connection")
    DevLevel.REGISTRY_CONFIG -> s("Verified – Configuration (theo thông số kỹ thuật, không phải phép đo toàn tuyến)", "Verified – Configuration (from technical specs, not an end-to-end measurement)")
    DevLevel.REGISTRY_E2E -> "Verified – End-to-end"
}

/**
 * Ô nhập: MẶC ĐỊNH ĐÓNG (chỉ là một dòng nhãn + giá trị, nhận tiêu điểm như nút) để không chặn luồng tiêu điểm D-pad khi người dùng không định nhập;
 * bấm vào mới mở ô soạn thảo (và hiện bàn phím). [startOpen] = true cho các form nhập liệu chủ đích.
 */
@Composable
internal fun DevField(label: String, value: String, startOpen: Boolean = false, onDone: (() -> Unit)? = null, onChange: (String) -> Unit) {
    var open by remember { mutableStateOf(startOpen) }
    val req = remember { FocusRequester() }
    if (!open) {
        Focusable({ open = true }, Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                T(label, 12, C.Muted, bold = true, lines = 2)
                T(if (value.isEmpty()) s("(trống) — bấm để nhập", "(empty) — press to type") else value, 15, if (value.isEmpty()) C.Dim else C.Text, lines = 2)
            }
        }
    } else {
        var f by remember { mutableStateOf(false) }
        T(label, 12, C.Muted, bold = true)
        Box(Modifier.fillMaxWidth().border(if (f) 2.dp else 1.dp, if (f) C.Gold else C.Dim, RoundedCornerShape(10.dp)).background(C.Inset, RoundedCornerShape(10.dp)).padding(horizontal = 14.dp, vertical = 10.dp)) {
            BasicTextField(
                value, onChange, singleLine = true,
                textStyle = TextStyle(color = C.Text, fontSize = 17.sp), cursorBrush = SolidColor(C.Gold),
                // Enter / "Xong" trên bàn phím = xác nhận (nếu form cung cấp [onDone]); không có thì chỉ đóng bàn phím như trước.
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { onDone?.invoke() }),
                modifier = Modifier.fillMaxWidth().focusRequester(req).onFocusChanged { f = it.isFocused },
            )
        }
        if (!startOpen) LaunchedEffect(Unit) { delay(120); runCatching { req.requestFocus() } }   // người dùng vừa chủ động mở ô → đưa con trỏ vào đó
    }
}

/**
 * Khung hộp thoại cuộn dọc dùng chung (danh mục, chi tiết, thiết bị của tôi, quản lý hồ sơ).
 * Lỗi cũ "không cuộn lên được" trên TV/D-pad: tiêu điểm ban đầu rơi vào nút ở CUỐI nội dung (đẩy trang xuống cuối), mà văn bản phía trên không nhận tiêu điểm nên phím ▲ không có đích để lên
 * Sửa tận gốc: (1) phím ▲/▼ chưa có phần tử nhận tiêu điểm tiếp theo thì cuộn nội dung; (2) khung có chiều cao tối đa 92% màn hình (không tràn ra ngoài vùng hiển thị);
 * (3) nút đầu trang là nút nhận tiêu điểm đầu tiên. Cảm ứng vẫn cuộn bằng verticalScroll như cũ.
 *
 * [ownOutside] = true (menu bài hát mở bằng nhấn-giữ chuột): TẮT cơ chế đóng-theo-chạm của nền tảng (dismissOnClickOutside = false) và tự xử lý "nhấn ra ngoài" bằng [OutsideTap]
 * (chỉ đóng khi có đủ DOWN → UP trong cửa sổ menu). Nhờ vậy UP/OUTSIDE lạc của lần nhấn giữ ban đầu không thể đóng menu, mà không cần hẹn giờ hay nuốt sự kiện.
 * Back vẫn đóng (onDismissRequest); chọn một mục do chính mục đó xử lý.
 */
@Composable
internal fun Frame(onDismiss: () -> Unit, ownOutside: Boolean = false, onOutside: () -> Unit = onDismiss, menu: Boolean = false, content: @Composable () -> Unit) {
    val compact = LocalCompact.current
    val phone = menu && !Device.tv
    val scroll = rememberScrollState()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = !ownOutside)) {
        // QUAN TRỌNG: LocalFocusManager phải đọc BÊN TRONG nội dung Dialog (cửa sổ riêng). Đọc ở ngoài sẽ là FocusManager của cửa sổ chính,
        // khiến phím ▲/▼ di chuyển tiêu điểm của trang bên dưới ("con trỏ nhảy sang menu khác của app").
        val fm = androidx.compose.ui.platform.LocalFocusManager.current
        if (ownOutside) {
            val v = androidx.compose.ui.platform.LocalView.current
            androidx.compose.runtime.DisposableEffect(Unit) {
                TrackMenuDiag.log("[menu] hộp thoại được tạo (composition)")
                TrackMenuDiag.hook((v.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window, "menu")
                v.post { TrackMenuDiag.log("[menu] hộp thoại đã gắn vào cửa sổ, attached=${v.isAttachedToWindow}") }
                onDispose { TrackMenuDiag.log("[menu] hộp thoại bị huỷ") }
            }
        }
        val keys = remember { KeyGesture() }
        if (phone) DimBehind()
        val box = if (phone) Modifier.phoneCard().dlgH(1400)
            else (if (compact) Modifier.dlgW(560) else Modifier.dlgFrac(0.5f)).dlgH(1400).clip(RoundedCornerShape(14.dp)).background(C.Dlg).border(1.dp, C.Line, RoundedCornerShape(14.dp))
        val card: @Composable () -> Unit = {
            Column(
                box
                    .then(if (ownOutside) Modifier.onPreviewKeyEvent { ev ->
                        // Dư âm phím OK/Enter của cú giữ đã mở menu (KeyDown lặp / KeyUp không có KeyDown đầu tiên trong cửa sổ này): không cho kích hoạt mục.
                        val code = ev.nativeKeyEvent.keyCode
                        val pass = if (!KeyGesture.isClickKey(code)) true
                                   else if (ev.type == androidx.compose.ui.input.key.KeyEventType.KeyDown) keys.onKeyDown(code, ev.nativeKeyEvent.repeatCount)
                                   else if (ev.type == androidx.compose.ui.input.key.KeyEventType.KeyUp) keys.onKeyUp(code) else true
                        if (!pass) TrackMenuDiag.log("[menu] bỏ qua phím dư âm của cú giữ mở menu: ${ev.type} ${android.view.KeyEvent.keyCodeToString(code)} repeat=${ev.nativeKeyEvent.repeatCount}")
                        !pass
                    } else Modifier)
                    .then(if (ownOutside) Modifier.pointerInput(Unit) {
                        // Chạm vào thân menu (kể cả chỗ không phải nút) không bao giờ là "ra ngoài": đánh dấu đã xử lý để lớp nền phía ngoài bỏ qua.
                        awaitPointerEventScope { while (true) { val e = awaitPointerEvent(); e.changes.forEach { if (it.changedToDown() || it.changedToUp()) it.consume() } } }
                    } else Modifier)
                    .onKeyEvent { ev ->
                        val up = ev.key == androidx.compose.ui.input.key.Key.DirectionUp
                        val down = ev.key == androidx.compose.ui.input.key.Key.DirectionDown
                        if ((up || down) && ev.type == androidx.compose.ui.input.key.KeyEventType.KeyDown) {
                            val moved = fm.moveFocus(if (up) androidx.compose.ui.focus.FocusDirection.Up else androidx.compose.ui.focus.FocusDirection.Down)
                            if (!moved) scope.launch { scroll.animateScrollBy(if (up) -420f else 420f) }
                            true
                        } else false
                    }
                    .verticalScroll(scroll).dlgPad(24, 16),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) { content() }
        }
        if (!ownOutside) card()
        else {
            val slop = androidx.compose.ui.platform.LocalViewConfiguration.current.touchSlop
            val tap = remember(slop) { OutsideTap(slop) }
            Box(Modifier.fillMaxSize().pointerInput(Unit) {
                // chỉ quan sát (Initial, không tiêu thụ): mọi sự kiện Compose tới cửa sổ menu
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                        val c = e.changes.firstOrNull() ?: continue
                        if (e.type != PointerEventType.Move) TrackMenuDiag.log("[menu/nền] Compose ${e.type} ${c.type} pressed=${c.pressed} consumed=${c.isConsumed} xy=${c.position.x.toInt()},${c.position.y.toInt()}")
                    }
                }
            }.pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent()
                        val c = e.changes.firstOrNull() ?: continue
                        if (c.isConsumed) { tap.onCancel(); continue }   // đã do thân menu / một mục xử lý
                        when (e.type) {
                            PointerEventType.Press -> tap.onDown(c.position.x, c.position.y)
                            PointerEventType.Move -> tap.onMove(c.position.x, c.position.y)
                            PointerEventType.Release -> if (tap.onUp()) { TrackMenuDiag.log("[menu/nền] nhấn ra ngoài hoàn chỉnh (DOWN+UP trong cửa sổ menu, ${c.type})"); onOutside() }
                            else -> {}
                        }
                    }
                }
            }, contentAlignment = androidx.compose.ui.Alignment.Center) { card() }
        }
    }
}

/** Hộp thoại xác nhận thiết bị: ngắn gọn; chỉ hiện khi DeviceProfiles.pending != null (xem DeviceRegistry.decide). */
@Composable
fun DeviceConfirmDialog() {
    val pend by DeviceProfiles.pending.collectAsState()
    val p = pend ?: return
    val first = remember(p) { FocusRequester() }
    LaunchedEffect(p) { delay(150); runCatching { first.requestFocus() } }   // chờ cửa sổ hộp thoại dựng xong, nếu không tiêu điểm D-pad vẫn ở trang bên dưới
    val det = p.det
    Frame(onDismiss = { DeviceProfiles.later(p) }) {
        if (p.declare) {
            var maker by remember(p) { mutableStateOf("") }
            var model by remember(p) { mutableStateOf(det.name) }
            var notes by remember(p) { mutableStateOf("") }
            T(s("Khai báo thiết bị", "Declare device"), 20, serif = true)
            T(s("Thiết bị phát hiện: ", "Detected device: ") + det.name + " · " + connLabel(det.conn), 14, C.Muted, lines = 3)
            DevField(s("Hãng", "Manufacturer"), maker, startOpen = true) { maker = it }
            DevField(s("Model", "Model"), model, startOpen = true) { model = it }
            DevField(s("Ghi chú kỹ thuật (tuỳ chọn)", "Technical notes (optional)"), notes, startOpen = true) { notes = it }
            T(s("Thông tin bạn khai báo chỉ lưu trong hồ sơ cá nhân; KHÔNG tự đưa vào danh mục Verified và KHÔNG làm thiết bị được coi là Bit-perfect.",
                "What you declare is stored in your personal profile only; it is NOT added to the Verified registry and does NOT make the device count as Bit-perfect."), 12, C.Muted, lines = 5)
            Focusable({ DeviceProfiles.declare(det, maker, model, notes) }, requester = first) { T(s("Lưu hồ sơ", "Save profile"), 16, C.Gold, Modifier.padding(24.dp, 8.dp), bold = true) }
            Focusable({ DeviceProfiles.later(p) }) { T(s("Để sau", "Later"), 16, C.Muted, Modifier.padding(24.dp, 8.dp)) }
        } else if (p.ask == DeviceRegistry.Ask.REGISTRY_MATCH && p.match.entry != null) {
            val e = p.match.entry!!
            T(s("GRAPE2Play phát hiện thiết bị", "GRAPE2Play detected a device"), 20, serif = true)
            T(det.name.ifEmpty { e.label() }, 18, C.Gold, bold = true, lines = 2)
            T(s("Phương thức kết nối: ", "Connection: ") + connLabel(det.conn), 14, C.Text, lines = 3)
            T(s("Khớp bản ghi danh mục: ", "Matches registry entry: ") + e.label() + " · " + connLabel(e.conn), 13, C.Muted, lines = 3)
            T(devLevelText(e.level), 13, if (e.level == DevLevel.REGISTRY_CONFIG) C.Text else C.Muted, lines = 4)
            if (p.match.quality == DeviceRegistry.NAME_ONLY) T(s("Khớp theo tên (không đọc được mã phần cứng USB).", "Matched by name (the USB hardware ID could not be read)."), 12, C.Muted, lines = 3)
            if (!det.activeKnown) T(s("Lưu ý: Android không xác nhận thiết bị này đang thực sự nhận âm thanh.", "Note: Android does not confirm that this device is actually receiving the audio."), 12, C.Muted, lines = 3)
            T(s("Đây có đúng là thiết bị bạn đang sử dụng không? Xác nhận chỉ liên kết hồ sơ, không chứng minh dữ liệu được bảo toàn.", "Is this the device you are using? Confirming only links your profile; it does not prove the data is preserved."), 13, C.Text, lines = 5)
            Focusable({ DeviceProfiles.confirmYes(p) }, requester = first) { T(s("Đúng thiết bị", "Yes, this device"), 16, C.Gold, Modifier.padding(24.dp, 8.dp), bold = true) }
            Focusable({ DeviceProfiles.confirmNo(p) }) { T(s("Không đúng thiết bị", "Not this device"), 16, C.Muted, Modifier.padding(24.dp, 8.dp)) }
        } else {
            T(s("Phát hiện thiết bị mới", "New device detected"), 20, serif = true)
            T(det.name, 18, C.Gold, bold = true, lines = 2)
            T(s("Phương thức kết nối: ", "Connection: ") + connLabel(det.conn), 14, C.Text, lines = 3)
            T(s("Thiết bị này chưa có trong danh mục Bit-perfect tích hợp. Bạn có thể khai báo hãng/model để lưu vào hồ sơ cá nhân (không tự thành Verified).", "This device is not in the built-in Bit-perfect registry. You can declare its make/model for your personal profile (it will not become Verified)."), 13, C.Muted, lines = 5)
            Focusable({ DeviceProfiles.pending.value = DeviceProfiles.Pending(det, p.match, p.ask, declare = true) }, requester = first) { T(s("Khai báo thiết bị", "Declare device"), 16, C.Gold, Modifier.padding(24.dp, 8.dp), bold = true) }
            Focusable({ DeviceProfiles.later(p) }) { T(s("Để sau", "Later"), 16, C.Muted, Modifier.padding(24.dp, 8.dp)) }
        }
    }
}

/** Quản lý hồ sơ thiết bị: xem, sửa (chỉ phần người dùng khai báo), xoá; phân biệt dữ liệu app phát hiện / người dùng khai báo / danh mục tích hợp. */
@Composable
fun DeviceManagerDialog() {
    val ver by DeviceProfiles.version.collectAsState()
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(150); runCatching { first.requestFocus() } }   // chờ cửa sổ hộp thoại dựng xong, nếu không tiêu điểm D-pad vẫn ở trang bên dưới
    var editing by remember { mutableStateOf<String?>(null) }
    var maker by remember { mutableStateOf("") }
    var model by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    val close = { DeviceProfiles.manage.value = false }
    val profiles = remember(ver) { DeviceProfiles.store.profiles.toList() }
    Frame(onDismiss = { close() }) {
        T(s("Thiết bị Bit-perfect đã xác nhận", "Confirmed Bit-perfect devices"), 20, serif = true)
        if (profiles.isEmpty()) T(s("Chưa có thiết bị nào. Thiết bị USB/HDMI/S/PDIF/Bluetooth sẽ được hỏi xác nhận khi phát hiện.", "No devices yet. USB/HDMI/S/PDIF/Bluetooth devices are confirmed when detected."), 13, C.Muted, lines = 4)
        for (p in profiles) {
            val entry = if (p.entryId.isEmpty()) null else DeviceRegistry.byId(DeviceProfiles.regs, p.entryId)
            SectionLabel(p.label().ifEmpty { p.name })
            T(s("Kết nối đã xác nhận: ", "Confirmed connection: ") + connLabel(p.conn), 13, C.Text, lines = 3)
            T(s("Nguồn dữ liệu: ", "Data source: ") + if (p.source == DeviceRegistry.SRC_USER) s("bạn khai báo", "declared by you") else s("app phát hiện, bạn xác nhận", "detected by the app, confirmed by you"), 12, C.Muted, lines = 2)
            if (p.vid >= 0) T("USB VID:PID " + Integer.toHexString(p.vid) + ":" + Integer.toHexString(p.pid), 12, C.Muted)
            if (entry != null) {
                T(devLevelText(entry.level), 12, C.Muted, lines = 4)
                if (entry.bits.isNotEmpty()) T(s("Danh mục: PCM ", "Registry: PCM ") + entry.bits.joinToString("/") + "-bit · " + s("tối đa ", "up to ") + khz(entry.rates.maxOrNull() ?: 0) + " · DSD: " + entry.dsd, 12, C.Muted, lines = 4)
                T(s("Nguồn xác minh: ", "Verification source: ") + entry.source + " (" + entry.updated + ")", 11, C.Dim, lines = 6)
            } else T(devLevelText(DevLevel.USER_DECLARED), 12, C.Muted, lines = 3)
            if (p.notes.isNotEmpty()) T(s("Ghi chú: ", "Notes: ") + p.notes, 12, C.Muted, lines = 4)
            if (editing == p.key) {
                DevField(s("Hãng", "Manufacturer"), maker, startOpen = true) { maker = it }
                DevField("Model", model) { model = it }
                DevField(s("Ghi chú", "Notes"), notes) { notes = it }
                Focusable({ DeviceProfiles.edit(p.key, maker, model, notes); editing = null }) { T(s("Lưu", "Save"), 15, C.Gold, Modifier.padding(16.dp, 6.dp), bold = true) }
            } else {
                if (p.source == DeviceRegistry.SRC_USER) Focusable({ maker = p.manufacturer; model = p.model; notes = p.notes; editing = p.key }) { T(s("Sửa thông tin khai báo", "Edit declared info"), 14, C.Text, Modifier.padding(16.dp, 6.dp)) }
                Focusable({ DeviceProfiles.remove(p.key) }) { T(s("Xóa khỏi hồ sơ cá nhân", "Remove from my profile"), 14, C.Muted, Modifier.padding(16.dp, 6.dp)) }
            }
        }
        SectionLabel(s("DANH MỤC TÍCH HỢP (chỉ đọc)", "BUILT-IN REGISTRY (read-only)"))
        for (e in DeviceProfiles.regs) T("• " + e.label() + " · " + connLabel(e.conn) + " — " + devLevelText(e.level), 12, C.Muted, lines = 4)
        T(s("Danh mục còn nhỏ và chỉ dựa trên thông số nhà sản xuất; GRAPE2Play chưa tự kiểm thử thiết bị thật nào. Thông tin bạn khai báo không ghi đè danh mục.", "The registry is small and based on manufacturer specs only; GRAPE2Play has not tested any real device. What you declare never overrides the registry."), 11, C.Dim, lines = 6)
        Focusable({ close() }, requester = first) { T(s("Đóng", "Close"), 16, C.Gold, Modifier.padding(24.dp, 8.dp), bold = true) }
    }
}
