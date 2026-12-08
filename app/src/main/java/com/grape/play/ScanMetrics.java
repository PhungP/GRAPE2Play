package com.grape.play;

import java.util.Arrays;
import java.util.Locale;

/**
 * Chỉ số đo của MỘT lần quét thư viện cục bộ (bước B-0: chỉ ĐO, không đổi hành vi quét). Thuần Java, có test.
 * Chỉ chứa số đếm và thời gian — không chứa đường dẫn, tên file hay thẻ nhạc.
 * Giới hạn đo hiện có (ghi trung thực):
 *  - duyệt thư mục và lọc đuôi file diễn ra trong cùng một lượt [java.io.File.walkTopDown] nên chỉ có MỘT số "traversalDiscovery";
 *  - ảnh bìa không được đọc trong lúc quét → artworkMs luôn 0 (giữ trường để so khớp báo cáo);
 *  - "cacheCompare" = thời gian lấy size/mtime của từng file (stat) + so khớp cache; "dbWrite" = ghi cache JSON (app không dùng Room).
 */
public final class ScanMetrics {
    public final String label;
    public long totalNs, traversalDiscoveryNs, cacheCompareNs, metadataNs, artworkNs, reconcileNs, dbWriteNs, publishNs;
    public int totalFiles, supportedFiles, newFiles, modifiedFiles, unchangedFiles, deletedFiles, cacheHit, cacheMiss, errors, cancellations, publishes;
    public long peakMemBytes;
    private long[] md = new long[256];
    private int mdN;

    public ScanMetrics(String label) { this.label = label; }

    /** Ghi thời gian đọc thẻ của một file (ns). */
    public void addMetadata(long ns) {
        metadataNs += ns;
        if (mdN == md.length) md = Arrays.copyOf(md, md.length * 2);
        md[mdN++] = ns;
    }

    /** Lấy mẫu bộ nhớ Java đang dùng (byte); giữ giá trị lớn nhất. */
    public void samplePeak(long usedBytes) { if (usedBytes > peakMemBytes) peakMemBytes = usedBytes; }

    public int metadataCount() { return mdN; }

    /** Phân vị p (0..100) của thời gian đọc thẻ theo ns, theo hạng gần nhất; 0 nếu chưa có mẫu. */
    public long metadataPercentileNs(double p) {
        if (mdN == 0) return 0;
        long[] s = Arrays.copyOf(md, mdN); Arrays.sort(s);
        int idx = (int) Math.ceil(p / 100.0 * mdN) - 1;
        return s[Math.max(0, Math.min(mdN - 1, idx))];
    }

    private static long ms(long ns) { return Math.round(ns / 1_000_000.0); }

    /** Một dòng nhật ký (không chứa thông tin cá nhân). */
    public String toLine() {
        double secs = totalNs / 1e9;
        double fps = secs > 0 ? totalFiles / secs : 0;
        double avgMd = mdN > 0 ? metadataNs / 1e6 / mdN : 0;
        return String.format(Locale.ROOT,
            "%s totalScanTimeMs=%d directoryTraversalMs+fileDiscoveryMs=%d cacheComparisonMs=%d metadataReadMs=%d artworkReadMs=%d reconcileMs=%d databaseWriteMs=%d publishMs=%d(x%d) "
                + "totalFiles=%d supportedFiles=%d newFiles=%d modifiedFiles=%d unchangedFiles=%d deletedFiles=%d cacheHitCount=%d cacheMissCount=%d errorCount=%d cancellationCount=%d "
                + "peakMemoryMb=%.1f filesPerSec=%.1f avgMetadataMs=%.2f p50MetadataMs=%.2f p95MetadataMs=%.2f",
            label, ms(totalNs), ms(traversalDiscoveryNs), ms(cacheCompareNs), ms(metadataNs), ms(artworkNs), ms(reconcileNs), ms(dbWriteNs), ms(publishNs), publishes,
            totalFiles, supportedFiles, newFiles, modifiedFiles, unchangedFiles, deletedFiles, cacheHit, cacheMiss, errors, cancellations,
            peakMemBytes / 1048576.0, fps, avgMd, metadataPercentileNs(50) / 1e6, metadataPercentileNs(95) / 1e6);
    }
}
