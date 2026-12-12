package com.grape.play

import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * BENCHMARK GIẢ LẬP (máy chủ FTP giả cùng JVM, độ trễ lệnh cấu hình được) — KHÔNG phải số đo trên NAS thật.
 * Mô phỏng đúng đường đi của Library.scanSource cho nguồn FTP: walkFtp (discovery) → so cache → đọc 64 KB đầu file (như flacMeta) cho file mới/đổi.
 * Chỉ chạy khi đặt biến môi trường FTP_BENCH=1 (mặc định bị bỏ qua để bộ test thường chạy nhanh). Kết quả ghi vào build/ftp-bench.txt.
 */
class FtpScanBench {
    private val servers = ArrayList<FakeFtp>()
    @After fun tearDown() { servers.forEach { it.stop() } }

    private val blob = ByteArray(70_000) { (it * 31 + 7).toByte() }

    private fun server(layout: String, n: Int, latency: Long): FakeFtp {
        val files = LinkedHashMap<String, ByteArray>(); val dirs = LinkedHashSet<String>(); dirs += "/music"
        when (layout) {
            "flat" -> for (i in 0 until n) files["/music/t$i.flac"] = blob
            "nested" -> { var i = 0; var a = 0; while (i < n) { for (b in 0 until 10) { for (c in 0 until 10) { if (i >= n) break; files["/music/a$a/b$b/t$i.flac"] = blob; i++ } }; a++ } }
            else -> { var d = 0; var i = 0; while (i < n) { for (k in 0 until 5) { if (i >= n) break; files["/music/d$d/t$i.flac"] = blob; i++ }; d++ } }   // nhiều thư mục nhỏ
        }
        for (f in files.keys) { var p = f.substringBeforeLast('/'); while (p.length > 1) { dirs += p; p = p.substringBeforeLast('/') } }
        return FakeFtp(files, dirs).also { it.latencyMs = latency; servers += it }
    }

    class Res(val label: String, val discoveryMs: Long, val metaMs: Long, val totalMs: Long, val dirs: Int, val files: Int, val reads: Int, val hit: Int, val miss: Int,
              val mlsd: Int, val list: Int, val size: Int, val conns: Int, val peak: Int, val cmds: Map<String, Int>)

    /** Một lần quét mô phỏng. [mode] "old" = hành vi 3.4.1 (mỗi file một kết nối + SIZE, quy tắc DriveRules.reuse); "new" = nhóm kết nối + size đã biết + đóng mềm + FtpCachePolicy. */
    private fun scan(label: String, f: FakeFtp, cache: MutableMap<String, Pair<Long, Long>>, workers: Int, mode: String): Res {
        val src = Source("sBench", "ftp", "NAS", host = "127.0.0.1:${f.port}", share = "ftp", root = "/music", user = "u", pass = "pw")
        val cfg = FtpConfig("127.0.0.1", f.port, "u", "pw", root = "/music", connectTimeoutMs = 5000, controlTimeoutMs = 30000, dataTimeoutMs = 30000)
        val before = HashMap<String, Int>().also { m -> f.cmd.forEach { (k, v) -> m[k] = v.get() } }
        val c0 = f.totalControls.get()
        val sess = FtpScanSession(cfg, workers)
        val t0 = System.nanoTime()
        val found = ArrayList<Triple<String, Long, Long>>(); var dirs = 0
        Remote.walkFtp(src, { false }, 10, { fd, _ -> dirs = fd }, { }, if (mode == "new") sess.stats else null) { p, sz, mt -> found += Triple(p, sz, mt); sess.hint("/music/$p", sz) }
        val t1 = System.nanoTime()
        val hit = AtomicInteger(); val miss = AtomicInteger(); val reads = AtomicInteger()
        val pool = Executors.newFixedThreadPool(workers)
        val buf = ThreadLocal.withInitial { ByteArray(65536) }
        for ((p, sz, mt) in found) pool.execute {
            val o = synchronized(cache) { cache[p] }
            val reuse = o != null && (if (mode == "new") o.first > 0 && sz > 0 && o.first == sz && o.second == mt else DriveRules.reuse(o.first, o.second, sz, mt))
            if (reuse) { hit.incrementAndGet(); return@execute }
            miss.incrementAndGet(); reads.incrementAndGet()
            val abs = "/music/$p"
            val rd = if (mode == "new") sess.within { FtpReader(cfg, abs, { sess.pool.lease() }, log = {}, sizeHint = sess.sizeOf(abs), soft = true) } else FtpReader(cfg, abs, log = {})
            try { rd.read(0, buf.get(), 0, 65536) } finally { rd.close() }
            synchronized(cache) { cache[p] = sz to mt }
        }
        pool.shutdown(); pool.awaitTermination(10, TimeUnit.MINUTES)
        sess.close()
        val t2 = System.nanoTime()
        val d = f.cmd.mapValues { it.value.get() - (before[it.key] ?: 0) }.filter { it.value > 0 }
        return Res(label, (t1 - t0) / 1_000_000, (t2 - t1) / 1_000_000, (t2 - t0) / 1_000_000, dirs, found.size, reads.get(), hit.get(), miss.get(),
            d["MLSD"] ?: 0, d["LIST"] ?: 0, d["SIZE"] ?: 0, f.totalControls.get() - c0, f.peakControls.get(), d)
    }

    private fun row(r: Res) = "| ${r.label} | ${r.totalMs} | ${r.discoveryMs} | ${r.metaMs} | ${r.dirs} | ${r.files} | ${r.reads} | ${r.hit}/${r.miss} | ${r.mlsd} | ${r.list} | ${r.size} | ${r.conns} (đỉnh ${r.peak}) |"
    private val head = "| Kịch bản | Tổng ms | Discovery ms | Đọc thẻ ms | Thư mục | File | File đọc thẻ | Cache hit/miss | MLSD | LIST | SIZE | Kết nối |\n|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|"

    @Test fun bench() {
        assumeTrue(System.getenv("FTP_BENCH") == "1")
        val tag = System.getenv("FTP_BENCH_TAG") ?: "run"
        val latency = (System.getenv("FTP_BENCH_LAT") ?: "2").toLong()
        val sizes = (System.getenv("FTP_BENCH_SIZES") ?: "100,1000").split(',').map { it.toInt() }
        val out = StringBuilder("## $tag — độ trễ giả lập ${latency} ms/lệnh (MÁY CHỦ FTP GIẢ, không phải NAS thật)\n$head\n")
        val modes = listOf("old" to 1, "new" to 1, "new" to 2, "new" to 4)
        for (layout in listOf("flat", "nested", "small")) for (n in sizes) for ((mode, w) in modes) {
            val f = server(layout, n, latency)
            val cache = HashMap<String, Pair<Long, Long>>()
            val tagm = "$layout $n · ${if (mode == "old") "TRƯỚC (3.4.1)" else "SAU w=$w"}"
            out.append(row(scan("$tagm · lần 1", f, cache, w, mode))).append('\n')
            out.append(row(scan("$tagm · lần 2 không đổi", f, cache, w, mode))).append('\n')
            // thêm 5 file mới + sửa 5 file cũ (mtime đổi)
            val files = f.files as MutableMap<String, ByteArray>
            for (i in 0 until 5) files["/music/zz_new$i.flac"] = blob
            files.keys.filter { it.contains("/t") }.take(5).forEach { f.mtimes[it] = "20250505050505" }
            out.append(row(scan("$tagm · lần 3 (+5 mới, 5 sửa)", f, cache, w, mode))).append('\n')
            f.stop()
        }
        File("build").apply { mkdirs() }; File("build/ftp-bench-$tag.txt").writeText(out.toString())
        println(out)
    }


    /**
     * Benchmark kiến trúc LAZY (L1–L3): Tree Scan (chỉ liệt kê) → mở thư mục đầu tiên (liệt kê 1 thư mục + đọc thẻ file trực tiếp) → mở lại → làm mới sau khi đổi 4 file.
     * Mô phỏng bằng LazySim trên máy chủ FTP giả; không chạy Library/Compose. Ghi build/ftp-bench-<tag>-lazy.txt.
     */
    @Test fun benchLazy() {
        assumeTrue(System.getenv("FTP_BENCH") == "1")
        val tag = System.getenv("FTP_BENCH_TAG") ?: "run"
        val latency = (System.getenv("FTP_BENCH_LAT") ?: "2").toLong()
        val sizes = (System.getenv("FTP_BENCH_SIZES") ?: "100,1000").split(',').map { it.toInt() }
        val workers = (System.getenv("FTP_BENCH_WORKERS") ?: "2").toInt()
        val sim = LazySim()
        val out = StringBuilder("## $tag LAZY — độ trễ giả lập ${latency} ms/lệnh, $workers worker (MÁY CHỦ FTP GIẢ, không phải NAS thật)\n")
        out.append("| Kịch bản | Bước | ms | File index | File đọc thẻ | MLSD | SIZE | RETR | Kết nối |\n|---|---|---:|---:|---:|---:|---:|---:|---:|\n")
        fun step(label: String, step: String, f: FakeFtp, indexed: Int, body: () -> Int) {
            val m0 = f.count("MLSD") + f.count("LIST"); val s0 = f.count("SIZE"); val r0 = f.count("RETR"); val c0 = f.totalControls.get()
            val t0 = System.nanoTime(); val reads = body(); val ms = (System.nanoTime() - t0) / 1_000_000
            out.append("| $label | $step | $ms | $indexed | $reads | ${f.count("MLSD") + f.count("LIST") - m0} | ${f.count("SIZE") - s0} | ${f.count("RETR") - r0} | ${f.totalControls.get() - c0} |\n")
        }
        for (layout in listOf("flat", "nested", "small")) for (n in sizes) {
            val f = server(layout, n, latency); val label = "$layout $n"
            var lib: LazySim.Lib? = null
            step(label, "Tree Scan (thêm nguồn)", f, 0) { lib = sim.treeScan(f, null); 0 }
            val l = lib!!
            val first = l.tracks.map { FolderIndex.parentOf(it.path.removePrefix(sim.PRE)) }.first()
            val direct = FolderReconcile.direct(l.tracks, sim.PRE, first).size
            step(label, "Mở thư mục đầu ($direct file trực tiếp) lần 1", f, l.tracks.size) { sim.openFolder(f, l, first, workers = workers) }
            step(label, "Mở lại thư mục đó", f, l.tracks.size) { sim.openFolder(f, l, first, workers = workers) }
            val files = f.files as MutableMap<String, ByteArray>
            val dirPath = if (first.isEmpty()) "/music" else "/music/$first"
            files["$dirPath/zz_new0.flac"] = blob; files["$dirPath/zz_new1.flac"] = blob
            files.keys.filter { it.startsWith("$dirPath/") && !it.substring(dirPath.length + 1).contains('/') && it.contains("/t") }.take(2).forEach { f.mtimes[it] = "20250505050505" }
            step(label, "Làm mới thư mục (+2 mới, 2 sửa)", f, l.tracks.size) { sim.openFolder(f, l, first, force = true, workers = workers) }
            val other = l.tracks.map { FolderIndex.parentOf(it.path.removePrefix(sim.PRE)) }.firstOrNull { it != first }
            if (other != null) step(label, "Mở thư mục thứ hai", f, l.tracks.size) { sim.openFolder(f, l, other, workers = workers) }
            f.stop()
        }
        File("build").apply { mkdirs() }; File("build/ftp-bench-$tag-lazy.txt").writeText(out.toString())
        println(out)
    }
}
