package com.grape.play

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items as listItems
import androidx.compose.foundation.lazy.itemsIndexed as listItemsIndexed
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.outlined.SdCard
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.Usb
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.util.TreeMap

internal class Node(val name: String) {
    /** Thư mục của nguồn FTP/FTPS: (id nguồn, đường dẫn tương đối). null = không phải FTP. Có thể là thư mục chưa liệt kê (không có bài). */
    var ftp: Pair<String, String>? = null
    /** Thư mục của nguồn Drive/OneDrive/link: (id nguồn, đường dẫn thư mục không gồm tên nguồn). Mở thư mục đọc thẻ nhạc các file trực tiếp còn thiếu thẻ. */
    var cloud: Pair<String, String>? = null
    val dirs = TreeMap<String, Node>(String.CASE_INSENSITIVE_ORDER)
    val tracks = ArrayList<Track>()
    fun all(): List<Track> = tracks + dirs.values.flatMap { it.all() }
    val count: Int by lazy { tracks.size + dirs.values.sumOf { it.count } }
    /** Bài đại diện để lấy ảnh bìa cho ô thư mục: ưu tiên bài nằm ngay trong thư mục, rồi mới tới thư mục con. */
    fun first(): Track? = tracks.firstOrNull() ?: dirs.values.firstNotNullOfOrNull { it.first() }
}

internal fun build(all: List<Track>, ftpIds: Collection<String> = emptyList(), states: Map<String, Map<String, FolderRec>> = emptyMap(), lazyIds: Collection<String> = emptyList()): Node {
    val root = Node("")
    for (t in all) {
        val s = segs(t); var n = root
        val cl = t.path.startsWith("gd://") || t.path.startsWith("gl://") || t.path.startsWith("od://")
        var key = ""
        for (i in 0 until s.size - 1) {
            n = n.dirs.getOrPut(s[i]) { Node(s[i]) }
            if (cl) { if (i >= 1) key = if (key.isEmpty()) s[i] else "$key/${s[i]}"; n.cloud = t.src to key }
        }
        n.tracks += t
    }
    // Nguồn FTP/FTPS: thêm thư mục đã liệt kê nhưng chưa có bài (và thư mục con chưa mở) từ hồ sơ thư mục; gắn khoá (nguồn, đường dẫn) cho mọi thư mục của nguồn
    for (id in ftpIds.toSet() + all.filter { it.path.startsWith("ftp://") }.map { it.src }) {
        val rec = states[id] ?: continue
        val node = root.dirs.getOrPut(SourceStore.name(id)) { Node(SourceStore.name(id)) }
        fun tag(n: Node, rel: String) {
            n.ftp = id to rel
            for (sub in rec[rel]?.subdirs.orEmpty()) n.dirs.getOrPut(sub) { Node(sub) }
            for (c in n.dirs.values.toList()) tag(c, if (rel.isEmpty()) c.name else "$rel/${c.name}")
        }
        tag(node, "")
    }
    // Nguồn Drive/OneDrive Quét lười: thư mục con lấy từ hồ sơ thư mục (đã liệt kê khi mở), chưa mở thì hiện tên nhưng rỗng. Khoá = đường dẫn hiển thị, khớp cây của [segs].
    for (id in lazyIds.toSet()) {
        val rec = states[id] ?: continue
        val node = root.dirs.getOrPut(SourceStore.name(id)) { Node(SourceStore.name(id)) }
        fun tagL(n: Node, key: String) {
            n.cloud = id to key
            for (sub in rec[key]?.subdirs.orEmpty()) n.dirs.getOrPut(sub) { Node(sub) }
            for (c in n.dirs.values.toList()) tagL(c, LazyCloud.childKey(key, c.name))
        }
        tagL(node, "")
    }
    return root
}

/** Kiểu thư mục theo tên: màu nền tối dịu, biểu tượng trắng và chữ cái lớn. Bolero, Jazz, Pop, 24bit, DSD có kiểu riêng; thư mục khác lấy màu/biểu tượng theo tên. */
private class FolderLook(val color: Color, val icon: Int, val letter: String, val known: Boolean = true)
private val FOLDER_COLORS = listOf(0xFF3F6B5B, 0xFF8F5B2F, 0xFF4A4F8F, 0xFF6B3F4F, 0xFF2F6F7F, 0xFF6F6F2F, 0xFF7F3F2F, 0xFF4F7F3F).map { Color(it) }
// icon: 0 guitar, 1 sax, 2 micro, 3 tai nghe, 4 đĩa than, 5 nốt nhạc, 6 album
private fun kindLook(k: String, name: String): FolderLook? = when (k) {
    "dsd" -> FolderLook(Color(0xFF2F5F8F), 4, "DSD")
    "24bit" -> FolderLook(Color(0xFF5B3F8F), 3, "24")
    "bolero" -> FolderLook(Color(0xFF7A2E2E), 0, "B")
    "jazz" -> FolderLook(Color(0xFF9A6B2A), 1, "J")
    "pop" -> FolderLook(Color(0xFFA8446F), 2, "P")
    "rock" -> FolderLook(Color(0xFF4A4A55), 0, "R")
    "classical" -> FolderLook(Color(0xFF3F5F6B), 5, "C")
    else -> null
}
private fun kindOfName(name: String): String? {
    val n = name.lowercase().replace(" ", "").replace("-", "").replace("_", "")
    return when {
        "dsd" in n -> "dsd"                       // DSD luôn ưu tiên, kể cả thư mục Jazz DSD
        "24bit" in n || n.startsWith("24") -> "24bit"
        "bolero" in n -> "bolero"
        "jazz" in n || "blues" in n -> "jazz"
        n == "pop" || n.startsWith("pop") || n.endsWith("pop") -> "pop"
        "rock" in n -> "rock"
        "classic" in n || "cổđiển" in n || "classical" in n -> "classical"
        else -> null
    }
}
private fun kindOfGenre(g: String): String? {
    val x = g.lowercase()
    return when {
        "jazz" in x || "blues" in x -> "jazz"
        "latin" in x || "bolero" in x -> "bolero"
        "pop" in x || "dance" in x || "r&b" in x || "soul" in x || "vocal" in x -> "pop"
        "rock" in x || "metal" in x || "alternative" in x || "country" in x || "folk" in x -> "rock"
        "classic" in x || "opera" in x -> "classical"
        else -> null
    }
}
private fun folderLook(name: String, genre: String?, letterSrc: String = name): FolderLook {
    val k = kindOfName(name) ?: genre?.let { kindOfGenre(it) }
    val first = letterSrc.trim().firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "#"
    kindLook(k ?: "", name)?.let { return if (it.letter == "DSD" || it.letter == "24") it else FolderLook(it.color, it.icon, first) }
    val h = Math.floorMod(name.hashCode(), 1000)
    return FolderLook(FOLDER_COLORS[h % FOLDER_COLORS.size], 5 + (h / 8) % 2, first, false)
}

@Composable
private fun FolderGlyph(icon: Int, bg: Color, modifier: Modifier) {
    when (icon) {
        2 -> Icon(Icons.Filled.Mic, null, tint = Color.White, modifier = modifier)
        3 -> Icon(Icons.Filled.Headphones, null, tint = Color.White, modifier = modifier)
        5 -> Icon(Icons.Filled.MusicNote, null, tint = Color.White, modifier = modifier)
        6 -> Icon(Icons.Filled.Album, null, tint = Color.White, modifier = modifier)
        else -> Canvas(modifier) {
            val u = size.minDimension / 100f
            val w = Color.White
            when (icon) {
                0 -> rotate(-40f, Offset(50f * u, 50f * u)) {   // guitar
                    drawCircle(w, 14f * u, Offset(50f * u, 52f * u)); drawCircle(w, 20f * u, Offset(50f * u, 74f * u))
                    drawCircle(bg, 6f * u, Offset(50f * u, 66f * u))
                    drawRect(w, Offset(47f * u, 6f * u), Size(6f * u, 44f * u)); drawRect(w, Offset(44f * u, 0f), Size(12f * u, 12f * u))
                }
                1 -> {   // kèn saxophone (loa kèn bên trái, ống thổi bên phải)
                    fun o(x: Float, y: Float) = Offset(x * u, y * u)
                    fun q(a: Offset, b: Offset, c: Offset): List<Offset> = (0..30).map { i ->
                        val t = i / 30f; val m = 1f - t
                        Offset(m * m * a.x + 2 * m * t * b.x + t * t * c.x, m * m * a.y + 2 * m * t * b.y + t * t * c.y)
                    }
                    val pts = q(Offset(28f, 50f), Offset(28f, 92f), Offset(52f, 92f)) + q(Offset(52f, 92f), Offset(74f, 92f), Offset(73f, 66f)).drop(1) +
                        (1..43).map { Offset(74f, 66f - it) } + q(Offset(74f, 22f), Offset(75f, 8f), Offset(92f, 12f)).drop(1)
                    val n = pts.size
                    pts.forEachIndexed { i, p ->
                        val t = i / (n - 1f)
                        val wd = if (t < 0.35f) 12f + 12f * kotlin.math.sin(t / 0.35f * 1.5708f) else if (t < 0.8f) 24f - 15f * ((t - 0.35f) / 0.45f) else 9f - 3f * ((t - 0.8f) / 0.2f)
                        drawCircle(w, wd / 2f * u, o(p.x, p.y))
                    }
                    val flare = androidx.compose.ui.graphics.Path().apply { moveTo(8f * u, 44f * u); lineTo(48f * u, 38f * u); lineTo(40f * u, 58f * u); lineTo(18f * u, 58f * u); close() }
                    drawPath(flare, w)
                    rotate(-14.3f, o(28f, 42f)) {
                        drawOval(w, o(6f, 34f), Size(44f * u, 16f * u))
                        drawOval(bg, o(10.4f, 36.5f), Size(35.2f * u, 9.9f * u))
                    }
                    for ((k, yy) in listOf(68f, 58f, 48f, 38f, 29f).withIndex()) drawCircle(w, (4.2f - 0.35f * k) * u, o(63f, yy))
                    drawRect(bg, o(68f, 24f), Size(12f * u, 6f * u)); drawRect(w, o(69f, 25f), Size(10f * u, 4f * u))
                    val mp = androidx.compose.ui.graphics.Path().apply { moveTo(88f * u, 9f * u); lineTo(98f * u, 13f * u); lineTo(88f * u, 15f * u); close() }
                    drawPath(mp, w)
                }
                else -> {   // đĩa than
                    drawCircle(w, 46f * u, Offset(50f * u, 50f * u))
                    drawCircle(bg, 34f * u, Offset(50f * u, 50f * u), style = androidx.compose.ui.graphics.drawscope.Stroke(2.5f * u))
                    drawCircle(bg, 24f * u, Offset(50f * u, 50f * u), style = androidx.compose.ui.graphics.drawscope.Stroke(2.5f * u))
                    drawCircle(bg, 13f * u, Offset(50f * u, 50f * u)); drawCircle(w, 3.5f * u, Offset(50f * u, 50f * u))
                }
            }
        }
    }
}

private class SourceBrand(val bg: Color)
/** Nguồn từ xa có ảnh bìa riêng thay cho ảnh bài hát: NAS/DLNA = máy chủ, Google Drive/OneDrive = logo của dịch vụ. Ổ cục bộ giữ kiểu cũ. */
private fun sourceBrand(type: String): SourceBrand? = when (type) {
    "smb", "ftp", "dlna" -> SourceBrand(Color(0xFF2F4F5F))
    "gdrive", "gdlink" -> SourceBrand(Color(0xFFF4F6F8))
    "onedrive" -> SourceBrand(Color(0xFFEAF3FB))
    // Ổ lưu trữ cục bộ (xem [StorageVolumes]): mỗi loại một màu nền dịu + biểu tượng riêng, khác hẳn thư mục thường
    "vol:TV" -> SourceBrand(Color(0xFF3A3F6B))
    "vol:USB" -> SourceBrand(Color(0xFF2E5E4E))
    "vol:SD" -> SourceBrand(Color(0xFF6B4E2E))
    "vol:EXTERNAL" -> SourceBrand(Color(0xFF454B52))
    else -> null
}

private val DRIVE_PATHS = listOf(
    0xFF0066DA to "m6.6 66.85 3.85 6.65c.8 1.4 1.95 2.5 3.3 3.3l13.75-23.8h-27.5c0 1.55.4 3.1 1.2 4.5z",
    0xFF00AC47 to "m43.65 25-13.75-23.8c-1.35.8-2.5 1.9-3.3 3.3l-25.4 44a9.06 9.06 0 0 0-1.2 4.5h27.5z",
    0xFFEA4335 to "m73.55 76.8c1.35-.8 2.5-1.9 3.3-3.3l1.6-2.75 7.65-13.25c.8-1.4 1.2-2.95 1.2-4.5h-27.502l5.852 11.5z",
    0xFF00832D to "m43.65 25 13.75-23.8c-1.35-.8-2.9-1.2-4.5-1.2h-18.5c-1.6 0-3.15.45-4.5 1.2z",
    0xFF2684FC to "m59.8 53h-32.3l-13.75 23.8c1.35.8 2.9 1.2 4.5 1.2h50.8c1.6 0 3.15-.45 4.5-1.2z",
    0xFFFFBA00 to "m73.4 26.5-12.7-22c-.8-1.4-1.95-2.5-3.3-3.3l-13.75 23.8 16.15 28h27.45c0-1.55-.4-3.1-1.2-4.5z",
)

@Composable
private fun SourceLogo(type: String?, modifier: Modifier) {
    when (type) {
        "gdrive", "gdlink" -> Canvas(modifier) {
            val k = size.minDimension / 87.3f
            val dy = (size.height - 78f * k) / 2f
            for ((c, d) in DRIVE_PATHS) {
                val path = androidx.compose.ui.graphics.vector.PathParser().parsePathString(d).toPath()
                withTransform({ translate(0f, dy); scale(k, k, Offset.Zero) }) { drawPath(path, Color(c)) }
            }
        }
        "onedrive" -> androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(R.drawable.logo_onedrive), null, modifier)
        "vol:TV" -> Icon(if (Device.tv) Icons.Outlined.Tv else Icons.Outlined.Smartphone, null, tint = Color.White, modifier = modifier)   // điện thoại: bộ nhớ máy, không vẽ TV
        "vol:USB" -> Icon(Icons.Outlined.Usb, null, tint = Color.White, modifier = modifier)
        "vol:SD" -> Icon(Icons.Outlined.SdCard, null, tint = Color.White, modifier = modifier)
        "vol:EXTERNAL" -> Icon(Icons.Outlined.Storage, null, tint = Color.White, modifier = modifier)
        else -> Icon(Icons.Filled.Dns, null, tint = Color.White, modifier = modifier)
    }
}

/** Ô thư mục: vuông 1:1, nền màu phẳng tối dịu, ở giữa một biểu tượng trắng và một chữ cái lớn; không viền, không chữ nhỏ, không đổ bóng. Tên thư mục ở dưới. */
@Composable
internal fun FolderTile(name: String, count: Int, cover: Track?, unit: String = "bài", srcType: String? = null, volRoot: String? = null, note: String? = null, onClick: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val meta = FolderMeta.map[name]
    val shown = meta?.title?.takeIf { it.isNotBlank() } ?: name
    val aiGenre = meta?.genre?.takeIf { it.isNotBlank() && it != "other" }
    val genre = aiGenre ?: FolderGenre.genreOf(ctx, name)
    val look = folderLook(name, genre?.takeIf { it.isNotEmpty() }, shown)
    if (!look.known && genre == null && meta == null) LaunchedEffect(name) { FolderGenre.fetch(ctx, name) }
    Focusable(onClick, Modifier.fillMaxWidth(), RoundedCornerShape(12.dp)) {
        Column(Modifier.padding(8.dp)) {
            val brand = srcType?.let { sourceBrand(it) }
            BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(10.dp)).background(brand?.bg ?: look.color)) {
                val w = maxWidth
                if (brand != null) SourceLogo(srcType, Modifier.align(Alignment.Center).size(w * 0.6f))
                else if (cover != null) CoverImage(cover, Modifier.fillMaxSize(), 0)
                else Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    FolderGlyph(look.icon, look.color, Modifier.size(w * 0.36f))
                    Spacer(Modifier.height(w * 0.04f))
                    androidx.compose.material3.Text(look.letter, color = Color.White, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, maxLines = 1,
                        fontSize = (w.value * (if (look.letter.length > 2) 0.2f else if (look.letter.length > 1) 0.26f else 0.3f)).sp)
                }
            }
            Spacer(Modifier.height(8.dp))
            T(shown, 19, bold = true, lines = 2)
            if (count >= 0) T("$count $unit", 15, color = C.Muted) else if (note != null) T(note, 15, color = C.Muted)
            if (volRoot != null) {
                // Dung lượng còn trống / tổng (đọc ở luồng nền; không hiện nếu không đọc được) và trạng thái đang quét
                val space by androidx.compose.runtime.produceState<Pair<Long, Long>?>(null, volRoot) { value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { StorageVolumes.space(volRoot) } }
                val busy by Library.scanning.collectAsState()
                val en = Lang.en.value
                if (busy) T(if (en) "Scanning…" else "Đang quét…", 14, color = C.Gold)
                else space?.let { (free, total) -> T(if (en) "${StorageRules.size(free, false)} free of ${StorageRules.size(total, false)}" else "Còn ${StorageRules.size(free, true)} / ${StorageRules.size(total, true)}", 14, color = C.Muted, lines = 1) }
            }
        }
    }
}

/** Duyệt theo cây thư mục thật: ổ/nguồn ▸ thư mục ▸ thư mục con ▸ bài hát. Thư mục hiện dạng ô có ảnh bìa; bài hát nằm ngay trong thư mục hiện thành danh sách bên dưới. */
@Composable
fun FolderBrowser(all: List<Track>, onNav: (Screen) -> Unit, onScope: ((List<Track>) -> Unit)? = null, grid: Boolean = true, wanted: List<String> = emptyList()) {
    val compact = LocalCompact.current
    val appCtx = LocalContext.current
    val ftpStates by Library.folderStore(appCtx).flow.collectAsState()
    val ftpIds = remember(wanted, ftpStates) { wanted.filter { SourceStore.get(it)?.type == "ftp" } }
    val lazyIds = remember(wanted, ftpStates) { wanted.filter { SourceStore.get(it)?.lazyScan == true } }
    val root = remember(all, ftpStates, ftpIds, lazyIds) { build(all, ftpIds, ftpStates, lazyIds) }
    var crumbs by LibNav.crumbs
    var node = root
    var resolved = 0
    for (c in crumbs) { node = node.dirs[c] ?: break; resolved++ }
    // Đường dẫn đã lưu/đã bấm mà không còn khớp thư mục nào (đổi tên nguồn, quét lại…): tiêu đề không được nói một đằng, nội dung một nẻo.
    if (resolved < crumbs.size) LaunchedEffect(crumbs, root) {
        AppLog.w("Folder", "không mở được thư mục \"${crumbs[resolved]}\" (cấp ${resolved + 1}/${crumbs.size}); có ${node.dirs.size} thư mục con: ${node.dirs.keys.take(8).joinToString(" | ")}")
        crumbs = crumbs.take(resolved)
    }
    BackHandler(enabled = crumbs.isNotEmpty()) { crumbs = crumbs.dropLast(1) }
    val direct = remember(node) { node.tracks.sortedWith(compareBy({ if (it.no > 0) it.no else Int.MAX_VALUE }, { it.path.lowercase() })) }
    val dirs = remember(node, crumbs, SourceOrder.order.value) { if (crumbs.isEmpty()) node.dirs.values.sortedBy { SourceOrder.rankOfName(it.name) } else node.dirs.values.toList() }
    val cur = Playback.queue.collectAsState().value.getOrNull(Playback.index.collectAsState().value)
    // Thư mục FTP/FTPS: mở thư mục mới kích hoạt quét (liệt kê + đọc thẻ) CHỈ thư mục này, nền, theo lô; dữ liệu cache hiện sẵn (xem Library.scanFolder)
    val ftpSrc = node.ftp
    LaunchedEffect(crumbs, ftpSrc) { ftpSrc?.let { Library.openFolderAsync(appCtx, it.first, it.second) } }
    val cloudSrc = node.cloud
    LaunchedEffect(crumbs, cloudSrc) { cloudSrc?.let { Library.openCloudFolderAsync(appCtx, it.first, it.second) } }
    val folderBusy by Library.folderBusy.collectAsState()
    val lazySrc = cloudSrc?.takeIf { SourceStore.get(it.first)?.lazyScan == true }
    val updating = (ftpSrc != null && "${ftpSrc.first}|${ftpSrc.second}" in folderBusy) || (lazySrc != null && "${lazySrc.first}|${lazySrc.second}" in folderBusy)
    val lazyErr = lazySrc != null && !updating && ftpStates[lazySrc.first]?.get(lazySrc.second)?.status == FolderStatus.SCAN_ERROR
    /** Ghi chú trạng thái cho ô thư mục FTP chưa có bài: chưa mở / đang cập nhật / trống. null = hiện số bài như thường. */
    fun ftpNote(d: Node): String? {
        val lz = d.cloud?.takeIf { SourceStore.get(it.first)?.lazyScan == true }
        if (lz != null) {
            if ("${lz.first}|${lz.second}" in folderBusy) return "Đang tải…"
            if (d.count > 0) return null
            val r = ftpStates[lz.first]?.get(lz.second) ?: return "Chưa mở"
            return if (r.status == FolderStatus.SCAN_ERROR) "Lỗi · thử lại" else if (r.files == 0 && r.subdirs?.isEmpty() == true) "Trống" else null
        }
        val f = d.ftp ?: return null
        if ("${f.first}|${f.second}" in folderBusy) return "Đang cập nhật…"
        if (d.count > 0) return null
        val rec = ftpStates[f.first]?.get(f.second) ?: return "Chưa mở"
        return if (rec.files == 0 && rec.subdirs?.isEmpty() == true) "Trống" else null
    }
    // TV: hàng nút của Thư viện thao tác trên thư mục đang mở; nút Back của điều khiển đi lên một cấp (đã có BackHandler ở trên).
    if (onScope != null) LaunchedEffect(node) { onScope(node.all()) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            T(if (crumbs.isEmpty()) "Tất cả ổ & nguồn" else crumbs.last(), if (compact) 16 else 20, C.Text, Modifier.weight(1f), lines = 1)
            if (updating) T("Đang cập nhật…", if (compact) 13 else 15, C.Muted)
            else if (ftpSrc != null) Focusable({ Library.openFolderAsync(appCtx, ftpSrc.first, ftpSrc.second, force = true) }) { T("↻ Làm mới", if (compact) 15 else 18, C.Gold, Modifier.padding(16.dp, 8.dp)) }
            else if (lazySrc != null) Focusable({ Library.openCloudFolderAsync(appCtx, lazySrc.first, lazySrc.second, force = true) }) { T(if (lazyErr) "↻ Thử lại" else "↻ Làm mới", if (compact) 15 else 18, C.Gold, Modifier.padding(16.dp, 8.dp)) }
            if (compact && crumbs.isNotEmpty()) Focusable({ crumbs = crumbs.dropLast(1) }) { T("◂ Lên một cấp", if (compact) 15 else 18, C.Text, Modifier.padding(16.dp, 8.dp)) }
            if (onScope == null && node.count > 0 && crumbs.isNotEmpty()) {
                Focusable({ Playback.play(node.all(), 0, false); onNav(Screen.NOW) }) { T("▶ Phát cả thư mục", if (compact) 15 else 18, C.Gold, Modifier.padding(16.dp, 8.dp)) }
                Focusable({ Playback.playMixed(node.all()); onNav(Screen.NOW) }) { T("⤮ Trộn", if (compact) 15 else 18, C.Gold, Modifier.padding(16.dp, 8.dp)) }
                if (!compact) Focusable({ Playback.playShuffled(node.all()); onNav(Screen.NOW) }) { T("🎲 Ngẫu nhiên", 18, C.Gold, Modifier.padding(16.dp, 8.dp)) }
            }
        }
        if (lazyErr) T("Không tải được thư mục này (mạng hoặc đăng nhập). Dữ liệu đã có được giữ nguyên.", if (compact) 13 else 15, C.Gold, lines = 2)
        else if (lazySrc != null && node.count == 0 && node.dirs.isEmpty() && !updating && ftpStates[lazySrc.first]?.get(lazySrc.second)?.let { it.treeAt > 0L && it.status != FolderStatus.SCAN_ERROR } == true) T("Thư mục trống (không có nhạc hay thư mục con).", if (compact) 13 else 15, C.Muted)
        if (crumbs.isEmpty()) {
            // Nguồn từ xa (NAS/DLNA/đám mây) đang hiện nhưng chưa có bài nào = chưa quét: nói rõ thay vì để trống.
            val have = remember(all, ftpStates) { all.mapTo(HashSet()) { it.src } + ftpStates.filter { it.value[""] != null }.keys }
            val unscanned = wanted.filter { it !in have }.mapNotNull { SourceStore.get(it)?.name }
            if (unscanned.isNotEmpty()) T("Chưa có bài từ: ${unscanned.joinToString(", ")}. Bấm quét ở hộp Nguồn để lấy thư mục của nguồn này.", if (compact) 13 else 15, C.Muted, lines = 3)
        }
        if (!grid) LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            listItems(dirs, key = { "d:" + it.name }) { d ->
                Focusable({ crumbs = crumbs + d.name }, Modifier.fillMaxWidth(), RoundedCornerShape(10.dp)) {
                    Row(Modifier.padding(14.dp, 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        val v0 = if (crumbs.isEmpty()) d.first()?.takeIf { it.src == "local" }?.let { localRoot(it.path) } else null
                        if (v0 != null) SourceLogo("vol:" + StorageVolumes.kindOf(v0).name, Modifier.size(if (compact) 22.dp else 26.dp)) else T("📁", if (compact) 17 else 20); T(d.name, if (compact) 16 else 19, bold = true, modifier = Modifier.weight(1f), lines = 1); T(ftpNote(d) ?: "${d.count} bài", if (compact) 12 else 14, C.Muted)
                    }
                }
            }
            listItemsIndexed(direct) { i, t -> TrackRow(i, t, t.path == cur?.path) { Playback.play(direct, i, false); onNav(Screen.NOW) } }
        } else
        LazyVerticalGrid(
            if (compact) GridCells.Adaptive(130.dp) else GridCells.Fixed(6),
            horizontalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 18.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 18.dp),
        ) {
            items(dirs, key = { "d:" + it.name }) { d ->
                val t0 = if (crumbs.isEmpty()) d.first() else null
                val vol = if (t0 != null && t0.src == "local") localRoot(t0.path) else null
                FolderTile(d.name, if (ftpNote(d) != null) -1 else d.count, d.first(), note = ftpNote(d), srcType = if (vol != null) "vol:" + StorageVolumes.kindOf(vol).name else t0?.src?.let { SourceStore.get(it)?.type }, volRoot = vol) { crumbs = crumbs + d.name }
            }
            // TV, kiểu Lưới: bài hát cũng là ô có ảnh bìa (như thư mục); điện thoại giữ dòng ngang.
            if (compact) itemsIndexed(direct, span = { _, _ -> GridItemSpan(maxLineSpan) }) { i, t ->
                TrackRow(i, t, t.path == cur?.path) { Playback.play(direct, i, false); onNav(Screen.NOW) }
            } else itemsIndexed(direct) { i, t ->
                TrackTile(t, t.path == cur?.path) { Playback.play(direct, i, false); onNav(Screen.NOW) }
            }
        }
    }
}
