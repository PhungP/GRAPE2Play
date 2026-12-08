package com.grape.play;

import static com.grape.play.AudioCoreTests.check;

/** Chỉ số đo quét (B-0): phân vị, dòng nhật ký, không lộ đường dẫn. */
final class ScanMetricsTests {
    private ScanMetricsTests() {}
    static void run() {
        ScanMetrics m = new ScanMetrics("local");
        check(m.metadataPercentileNs(50) == 0 && m.metadataCount() == 0, "SM-1. chưa có mẫu: phân vị = 0, không lỗi");
        for (int i = 1; i <= 100; i++) m.addMetadata(i * 1_000_000L);        // 1..100 ms
        check(m.metadataCount() == 100 && m.metadataNs == 5_050_000_000L, "SM-2. cộng dồn thời gian đọc thẻ và đếm mẫu (qua nhiều lần mở rộng mảng)");
        check(m.metadataPercentileNs(50) == 50_000_000L && m.metadataPercentileNs(95) == 95_000_000L && m.metadataPercentileNs(100) == 100_000_000L, "SM-3. P50/P95/P100 theo hạng gần nhất");
        m.samplePeak(10 << 20); m.samplePeak(5 << 20); m.samplePeak(30 << 20);
        check(m.peakMemBytes == 30L << 20, "SM-4. đỉnh bộ nhớ giữ giá trị lớn nhất");
        m.totalNs = 2_000_000_000L; m.totalFiles = 1000; m.cacheHit = 900; m.cacheMiss = 100; m.newFiles = 60; m.modifiedFiles = 40; m.unchangedFiles = 900;
        String s = m.toLine();
        check(s.contains("totalScanTimeMs=2000") && s.contains("totalFiles=1000") && s.contains("filesPerSec=500.0") && s.contains("cacheHitCount=900")
            && s.contains("p95MetadataMs=95.00") && s.contains("peakMemoryMb=30.0") && s.contains("artworkReadMs=0"), "SM-5. dòng nhật ký có đủ chỉ số bắt buộc, định dạng cố định (không phụ thuộc locale)");
        check(!s.contains("/") || s.indexOf('/') < 0, "SM-6. dòng nhật ký không chứa đường dẫn");
        ScanMetrics z = new ScanMetrics("local"); z.totalFiles = 5;
        check(z.toLine().contains("filesPerSec=0.0"), "SM-7. tổng thời gian 0: không chia cho 0");
    }
}
