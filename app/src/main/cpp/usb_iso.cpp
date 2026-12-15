// Spike S2 (nhánh thử nghiệm, KHÔNG vào bản phát hành): gửi âm thử qua isochronous OUT trực tiếp bằng usbfs.
// Java đã claim interface + chọn alt + đặt clock; file này chỉ gửi URB trên fd của UsbDeviceConnection.
// Không dùng thư viện ngoài (không libusb), chỉ ioctl usbfs.
#include <jni.h>
#include <linux/usbdevice_fs.h>
#include <sys/ioctl.h>
#include <poll.h>
#include <errno.h>
#include <string.h>
#include <stdio.h>
#include <stdlib.h>
#include <time.h>
#include <string>
#include <map>
#include <atomic>
#include "tone_core.h"

#ifndef USBDEVFS_GET_SPEED
#define USBDEVFS_GET_SPEED _IO('U', 31)
#endif

namespace {
std::atomic<bool> g_cancel{false};
std::atomic<long> g_urbs{0}, g_pktErr{0}, g_urbErr{0};
std::atomic<long long> g_frames{0};
constexpr int kPackets = 40;   // 40 gói x 125 µs = 5 ms mỗi URB
constexpr int kUrbs = 16;      // 16 URB xếp hàng = 80 ms đệm
constexpr int kTailMs = 64;    // thêm im lặng ở cuối

const char* speedName(int s) {
    switch (s) { case 0: return "unknown"; case 1: return "low"; case 2: return "full"; case 3: return "high"; case 4: return "wireless"; case 5: return "super"; case 6: return "super+"; default: return "?"; }
}
double nowMs() { timespec ts; clock_gettime(CLOCK_MONOTONIC, &ts); return ts.tv_sec * 1000.0 + ts.tv_nsec / 1e6; }

struct Slot {
    usbdevfs_urb* urb = nullptr;   // cấp phát kèm iso_frame_desc
    uint8_t* buf = nullptr;
    bool pending = false;
};
}  // namespace

extern "C" JNIEXPORT jstring JNICALL
Java_com_grape_play_UsbIsoNative_runTone(JNIEnv* env, jclass, jint fd, jint endpoint, jint maxPacket, jint rate,
                                          jint channels, jint bytesPerSample, jfloat seconds, jfloat ampDb, jint periodMs, jint beepMs) {
    g_cancel = false; g_urbs = 0; g_pktErr = 0; g_urbErr = 0; g_frames = 0;
    std::string out;
    char line[256];
#define ADD(...) do { snprintf(line, sizeof line, __VA_ARGS__); out += line; out += "\n"; } while (0)

    if (bytesPerSample != 2 || channels != 2) { ADD("S2 bản đầu chỉ hỗ trợ 16-bit stereo (nhận %d byte/mẫu, %d kênh).", bytesPerSample, channels); return env->NewStringUTF(out.c_str()); }
    if (rate < 8000 || rate > 384000) { ADD("Tần số mẫu %d ngoài phạm vi.", rate); return env->NewStringUTF(out.c_str()); }
    if (seconds < 0.5f) seconds = 0.5f;
    const bool pulse = periodMs > 0;
    if (pulse) { if (periodMs < 1000) periodMs = 1000; if (beepMs < 100) beepMs = 100; if (beepMs > 500) beepMs = 500; if (beepMs > periodMs) beepMs = periodMs; }
    float maxSec = pulse ? 330.0f : 5.0f;   // giới hạn cứng: liên tục tối đa 5 s; chuỗi bíp tối đa 330 s
    if (seconds > maxSec) seconds = maxSec;
    double db = tone::clampAmpDb(ampDb);

    int speed = ioctl(fd, USBDEVFS_GET_SPEED);
    ADD("USBDEVFS_GET_SPEED = %d (%s)", speed, speed < 0 ? strerror(errno) : speedName(speed));
    if (speed >= 0 && speed < 3) { ADD("Bus không phải high-speed: dừng (S2 giả định 8000 gói/giây)."); return env->NewStringUTF(out.c_str()); }
    ADD("Tham số: ep=0x%02x maxPacket=%d rate=%d Hz 16-bit stereo, %.2f s, %.1f dBFS (đã kẹp), %d gói/URB x %d URB", endpoint, maxPacket, rate, (double)seconds, db, kPackets, kUrbs);

    tone::PacketPlan plan(rate);
    tone::Tone gen(rate, 440.0, db, seconds, 0.2);
    tone::Pulse pgen(rate, 440.0, db, seconds, (uint32_t)(pulse ? periodMs : 1000), (uint32_t)(pulse ? beepMs : 100), 0.05);
    if (pulse) ADD("Chế độ chuỗi bíp: chu kỳ %d ms, mỗi bíp %d ms, tổng tối đa %.0f s; có thể dừng sớm bằng cancel().", periodMs, beepMs, (double)seconds);
    const uint64_t tailFrames = (uint64_t)rate * kTailMs / 1000;
    const uint64_t endFrames = (pulse ? pgen.total : gen.total) + tailFrames;
    uint64_t producedFrames = 0;
    bool finished = false;

    Slot slots[kUrbs];
    size_t urbSize = sizeof(usbdevfs_urb) + kPackets * sizeof(usbdevfs_iso_packet_desc);
    for (int i = 0; i < kUrbs; i++) {
        slots[i].urb = (usbdevfs_urb*)calloc(1, urbSize);
        slots[i].buf = (uint8_t*)calloc(1, (size_t)kPackets * maxPacket);
        if (!slots[i].urb || !slots[i].buf) { ADD("Hết bộ nhớ."); for (int j = 0; j <= i; j++) { free(slots[j].urb); free(slots[j].buf); } return env->NewStringUTF(out.c_str()); }
    }

    // Điền một URB bằng các gói kế tiếp. Trả false nếu gói vượt maxPacket (lỗi cấu hình).
    auto fill = [&](Slot& s, int idx) -> bool {
        usbdevfs_urb* u = s.urb;
        memset(u, 0, urbSize);
        u->type = USBDEVFS_URB_TYPE_ISO;
        u->endpoint = (unsigned char)endpoint;
        u->flags = USBDEVFS_URB_ISO_ASAP;
        u->buffer = s.buf;
        u->number_of_packets = kPackets;
        u->usercontext = (void*)(intptr_t)idx;
        size_t off = 0;
        for (int p = 0; p < kPackets; p++) {
            uint32_t frames = plan.next();
            uint32_t bytes = frames * channels * bytesPerSample;
            if ((int)bytes > maxPacket) return false;
            int16_t* w = (int16_t*)(s.buf + off);
            for (uint32_t f = 0; f < frames; f++) { int16_t v = pulse ? pgen.next() : gen.next(); *w++ = v; *w++ = v; }
            u->iso_frame_desc[p].length = bytes;
            off += bytes;
            producedFrames += frames;
        }
        u->buffer_length = (int)off;
        if (producedFrames >= endFrames) finished = true;
        else if (g_cancel.load() && (!pulse || pgen.pos % pgen.period >= pgen.beep)) finished = true;   // huỷ: với chuỗi bíp thì đợi hết bíp hiện tại để không bị "tách"
        g_frames = (long long)producedFrames;
        return true;
    };

    long urbsDone = 0, pktsDone = 0, pktErr = 0, urbErr = 0, bytesSent = 0, bytesWanted = 0, shortPk = 0;
    std::map<int, long> errHist;
    int outstanding = 0;
    bool fatal = false;
    const char* fatalWhy = nullptr;

    auto submit = [&](int i) -> bool {
        if (ioctl(fd, USBDEVFS_SUBMITURB, slots[i].urb) < 0) { ADD("SUBMITURB lỗi: errno=%d (%s)", errno, strerror(errno)); return false; }
        slots[i].pending = true; outstanding++; return true;
    };

    double t0 = nowMs();
    for (int i = 0; i < kUrbs && !finished && !fatal; i++) {
        if (!fill(slots[i], i)) { fatal = true; fatalWhy = "gói vượt maxPacket"; break; }
        if (!submit(i)) { fatal = true; fatalWhy = "SUBMITURB thất bại"; break; }
    }

    while (outstanding > 0) {
        pollfd pf = {fd, POLLOUT, 0};
        int pr = poll(&pf, 1, 2000);
        if (pr == 0) { ADD("Quá 2 s không có URB hoàn thành."); fatal = true; fatalWhy = "timeout"; break; }
        if (pr < 0) { if (errno == EINTR) continue; ADD("poll lỗi: %s", strerror(errno)); fatal = true; fatalWhy = "poll"; break; }
        usbdevfs_urb* done = nullptr;
        if (ioctl(fd, USBDEVFS_REAPURBNDELAY, &done) < 0) {
            if (errno == EAGAIN) continue;
            ADD("REAPURBNDELAY lỗi: errno=%d (%s)", errno, strerror(errno)); fatal = true; fatalWhy = "reap"; break;
        }
        int idx = (int)(intptr_t)done->usercontext;
        slots[idx].pending = false; outstanding--; urbsDone++; g_urbs = urbsDone;
        if (done->status != 0) { urbErr++; g_urbErr = urbErr; errHist[done->status]++; }
        for (int p = 0; p < kPackets; p++) {
            auto& d = done->iso_frame_desc[p];
            pktsDone++; bytesWanted += d.length; bytesSent += d.actual_length;
            if (d.status != 0) { pktErr++; g_pktErr = pktErr; errHist[(int)d.status]++; }
            else if (d.actual_length != d.length) shortPk++;
        }
        if (!finished && !fatal) {
            if (!fill(slots[idx], idx)) { fatal = true; fatalWhy = "gói vượt maxPacket"; }
            else if (!submit(idx)) { fatal = true; fatalWhy = "SUBMITURB thất bại"; }
        }
    }

    // Dọn: huỷ và thu hồi mọi URB còn treo trước khi giải phóng bộ nhớ.
    if (outstanding > 0) {
        for (int i = 0; i < kUrbs; i++) if (slots[i].pending) ioctl(fd, USBDEVFS_DISCARDURB, slots[i].urb);
        for (int tries = 0; tries < 40 && outstanding > 0; tries++) {
            pollfd pf = {fd, POLLOUT, 0};
            poll(&pf, 1, 100);
            usbdevfs_urb* done = nullptr;
            while (ioctl(fd, USBDEVFS_REAPURBNDELAY, &done) == 0) { slots[(int)(intptr_t)done->usercontext].pending = false; outstanding--; }
        }
        if (outstanding > 0) ADD("CẢNH BÁO: còn %d URB chưa thu hồi; không giải phóng bộ nhớ của chúng (rò rỉ có chủ đích để an toàn).", outstanding);
    }
    double t1 = nowMs();
    for (int i = 0; i < kUrbs; i++) if (!slots[i].pending) { free(slots[i].urb); free(slots[i].buf); }

    double wantMs = (double)producedFrames * 1000.0 / rate;
    ADD("Kết quả: URB hoàn thành=%ld (lỗi URB=%ld), gói=%ld (lỗi gói=%ld, ngắn hơn dự kiến=%ld)", urbsDone, urbErr, pktsDone, pktErr, shortPk);
    ADD("Byte: yêu cầu=%ld, thực tế=%ld; khung đã tạo=%llu", bytesWanted, bytesSent, (unsigned long long)producedFrames);
    ADD("Thời gian thực: %.0f ms; thời lượng dữ liệu: %.0f ms (lệch %.0f ms)", t1 - t0, wantMs, (t1 - t0) - wantMs);
    for (auto& kv : errHist) ADD("Mã trạng thái %d (%s): %ld lần", kv.first, strerror(-kv.first), kv.second);
    if (fatal) ADD("DỪNG SỚM: %s", fatalWhy ? fatalWhy : "?");
    ADD("Truyền %s", (!fatal && pktErr == 0 && urbErr == 0) ? "KHÔNG LỖI (ở tầng USB; có nghe được hay không phải do người test báo)" : "CÓ LỖI");
    return env->NewStringUTF(out.c_str());
}

extern "C" JNIEXPORT void JNICALL
Java_com_grape_play_UsbIsoNative_cancel(JNIEnv*, jclass) { g_cancel = true; }

extern "C" JNIEXPORT jstring JNICALL
Java_com_grape_play_UsbIsoNative_progress(JNIEnv* env, jclass) {
    char b[160];
    snprintf(b, sizeof b, "URB=%ld lỗiURB=%ld lỗiGói=%ld khung=%lld", g_urbs.load(), g_urbErr.load(), g_pktErr.load(), g_frames.load());
    return env->NewStringUTF(b);
}
