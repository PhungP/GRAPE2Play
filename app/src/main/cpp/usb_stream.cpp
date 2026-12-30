// P2.2 (Giai đoạn 2): phiên phát LIÊN TỤC (nhạc thật) qua usbfs isochronous OUT. Java đã claim interface, chọn alt, đặt clock; file này chỉ chạy luồng URB.
// Lõi (ring, điền URB, gain/fade, vị trí) nằm ở stream_core.h và đã có test host; ở đây chỉ là lớp ioctl + JNI. KHÔNG dùng cho âm thử (xem usb_iso.cpp).
#include <jni.h>
#include <linux/usbdevice_fs.h>
#include <sys/ioctl.h>
#include <sys/syscall.h>
#include <unistd.h>
#include <poll.h>
#include <errno.h>
#include <string.h>
#include <stdio.h>
#include <stdlib.h>
#include <time.h>
#include <atomic>
#include <mutex>
#include <string>
#include <thread>
#include "stream_core.h"

namespace {
constexpr int kPackets = 40;   // 40 gói x 125 µs = 5 ms mỗi URB
constexpr int kFbUrbs = 4;    // URB đọc phản hồi (chỉ DAC bất đồng bộ)
constexpr int kUrbs = 64;      // P2.6: 64 URB xếp hàng = 320 ms đệm (p25: máy khựng 175-473 ms khi bật/tắt màn hình, 80 ms không đủ); đổi gain/seek trễ thêm ~0,3 s

double nowMs() { timespec ts; clock_gettime(CLOCK_MONOTONIC, &ts); return ts.tv_sec * 1000.0 + ts.tv_nsec / 1e6; }

struct Sess {
    int fd, ep, maxPacket, rate, ch, bps;
    int fbEp = 0;
    std::atomic<long> fbOk{0}, fbBad{0};
    std::atomic<uint32_t> fbLast{0};
    stream::Ring ring;
    stream::Feeder feeder;
    std::thread th;
    std::atomic<bool> stop{false}, failed{false}, ended{false};
    std::atomic<int> tid{0};
    std::atomic<long> urbs{0}, urbErr{0}, pktErr{0}, gap20{0}, gap40{0}, gap80{0}, gapMaxUs{0}, stalls{0}, lastStallMs{0};   // stalls: khoảng trễ giữa hai URB hoàn thành > 300 ms (gần bằng đệm 320 ms; P2.6)
    std::atomic<int> minOut{1000};
    std::atomic<uint32_t> underEv{0};
    std::atomic<uint64_t> underFr{0}, real{0}, silence{0};
    std::mutex errMu; std::string err;
    Sess(int fd_, int ep_, int mp, int r, int c, int b, uint32_t ringFrames)
        : fd(fd_), ep(ep_), maxPacket(mp), rate(r), ch(c), bps(b), ring(uint32_t(c * b), ringFrames), feeder(ring, uint32_t(r)) {}
    void fail(const std::string& why) { std::lock_guard<std::mutex> l(errMu); if (err.empty()) err = why; failed = true; }
    std::string error() { std::lock_guard<std::mutex> l(errMu); return err; }
};

std::mutex gMu;
Sess* g = nullptr;

struct Slot { usbdevfs_urb* urb = nullptr; uint8_t* buf = nullptr; bool pending = false; stream::Fill fill; };

void runLoop(Sess* s) {
    s->tid = (int)syscall(SYS_gettid);
    const size_t urbSize = sizeof(usbdevfs_urb) + kPackets * sizeof(usbdevfs_iso_packet_desc);
    Slot slots[kUrbs];
    bool allocOk = true;
    for (int i = 0; i < kUrbs; i++) {
        slots[i].urb = (usbdevfs_urb*)calloc(1, urbSize);
        slots[i].buf = (uint8_t*)calloc(1, (size_t)kPackets * s->maxPacket);
        if (!slots[i].urb || !slots[i].buf) allocOk = false;
    }
    int outstanding = 0;
    double lastReap = 0;
    uint32_t pbytes[kPackets];
    auto fillSlot = [&](int i) {
        Slot& sl = slots[i];
        usbdevfs_urb* u = sl.urb;
        memset(u, 0, urbSize);
        sl.fill = s->feeder.fillUrb(sl.buf, kPackets, pbytes);
        u->type = USBDEVFS_URB_TYPE_ISO; u->endpoint = (unsigned char)s->ep; u->flags = USBDEVFS_URB_ISO_ASAP;
        u->buffer = sl.buf; u->number_of_packets = kPackets; u->usercontext = (void*)(intptr_t)i;
        size_t off = 0;
        for (int p = 0; p < kPackets; p++) { u->iso_frame_desc[p].length = pbytes[p]; off += pbytes[p]; }
        u->buffer_length = (int)off;
        s->underEv = s->feeder.underrunEvents(); s->underFr = s->feeder.underrunFrames(); s->real = s->feeder.realSubmitted(); s->silence = s->feeder.silenceSubmitted();
    };
    auto submit = [&](int i) -> bool {
        if (ioctl(s->fd, USBDEVFS_SUBMITURB, slots[i].urb) < 0) { char b[96]; snprintf(b, sizeof b, "SUBMITURB errno=%d (%s)", errno, strerror(errno)); s->fail(b); return false; }
        slots[i].pending = true; outstanding++; return true;
    };
    // Phản hồi: mỗi URB một gói 4 byte trên endpoint IN.
    struct FbSlot { usbdevfs_urb* urb = nullptr; uint8_t buf[4] = {0}; bool pending = false; };
    FbSlot fbs[kFbUrbs];
    const size_t fbUrbSize = sizeof(usbdevfs_urb) + sizeof(usbdevfs_iso_packet_desc);
    int fbOut = 0;
    auto submitFb = [&](int i) {
        FbSlot& fs = fbs[i];
        memset(fs.urb, 0, fbUrbSize);
        fs.urb->type = USBDEVFS_URB_TYPE_ISO; fs.urb->endpoint = (unsigned char)s->fbEp; fs.urb->flags = USBDEVFS_URB_ISO_ASAP;
        fs.urb->buffer = fs.buf; fs.urb->buffer_length = 4; fs.urb->number_of_packets = 1; fs.urb->usercontext = (void*)(intptr_t)(kUrbs + i);
        fs.urb->iso_frame_desc[0].length = 4;
        if (ioctl(s->fd, USBDEVFS_SUBMITURB, fs.urb) < 0) { char b[96]; snprintf(b, sizeof b, "SUBMITURB phan hoi errno=%d (%s)", errno, strerror(errno)); s->fail(b); return; }
        fs.pending = true; fbOut++;
    };
    if (s->fbEp) for (int i = 0; i < kFbUrbs; i++) { fbs[i].urb = (usbdevfs_urb*)calloc(1, fbUrbSize); if (!fbs[i].urb) allocOk = false; }
    if (!allocOk) s->fail("het bo nho");
    if (s->fbEp) for (int i = 0; i < kFbUrbs && !s->failed.load(); i++) submitFb(i);
    for (int i = 0; i < kUrbs && !s->failed.load(); i++) { fillSlot(i); if (!submit(i)) break; }
    double lastOk = nowMs();
    while (outstanding > 0 && !s->stop.load() && !s->failed.load()) {
        pollfd pf = {s->fd, POLLOUT, 0};
        int pr = poll(&pf, 1, 200);
        if (pr == 0) { if (nowMs() - lastOk > 2000) s->fail("qua 2 s khong co URB hoan thanh"); continue; }
        if (pr < 0) { if (errno == EINTR) continue; s->fail("poll loi"); break; }
        usbdevfs_urb* done = nullptr;
        if (ioctl(s->fd, USBDEVFS_REAPURBNDELAY, &done) < 0) {
            if (errno == EAGAIN) continue;
            char b[96]; snprintf(b, sizeof b, "REAPURBNDELAY errno=%d (%s)", errno, strerror(errno)); s->fail(b); break;
        }
        int idx = (int)(intptr_t)done->usercontext;
        if (idx >= kUrbs) {
            FbSlot& fs = fbs[idx - kUrbs];
            fs.pending = false; fbOut--;
            const usbdevfs_iso_packet_desc& d = done->iso_frame_desc[0];
            if (done->status == -ENODEV || done->status == -ESHUTDOWN) { s->fail("thiet bi bi rut (phan hoi)"); break; }
            if (done->status == 0 && d.status == 0 && d.actual_length == 4) {
                uint32_t v = uint32_t(fs.buf[0]) | uint32_t(fs.buf[1]) << 8 | uint32_t(fs.buf[2]) << 16 | uint32_t(fs.buf[3]) << 24;
                if (s->feeder.setFeedbackQ16(v)) { s->fbOk++; s->fbLast = v; } else s->fbBad++;
            }
            if (!s->stop.load()) submitFb(idx - kUrbs);
            continue;
        }
        lastOk = nowMs();
        slots[idx].pending = false; outstanding--; s->urbs++;
        {
            double tn = nowMs();
            if (lastReap > 0) {
                double gap = tn - lastReap; long us = (long)(gap * 1000.0);
                if (us > s->gapMaxUs.load()) s->gapMaxUs = us;
                if (gap > 300.0) { s->lastStallMs = (long)gap; s->stalls++; }
                if (gap > 20.0) s->gap20++; if (gap > 40.0) s->gap40++; if (gap > 80.0) s->gap80++;
                if (outstanding < s->minOut.load()) s->minOut = outstanding;
            }
            lastReap = tn;
        }
        bool bad = done->status != 0;
        if (bad) { s->urbErr++; if (done->status == -ENODEV || done->status == -ESHUTDOWN) { s->fail("thiet bi bi rut (URB bao ENODEV/ESHUTDOWN)"); } }
        for (int p = 0; p < kPackets; p++) if (done->iso_frame_desc[p].status != 0) { s->pktErr++; }
        if (!bad) s->feeder.onUrbCompleted(slots[idx].fill);
        if (s->failed.load() || s->stop.load()) break;
        fillSlot(idx);
        if (!submit(idx)) break;
    }
    // Dọn: huỷ và thu hồi mọi URB còn treo trước khi giải phóng bộ nhớ.
    for (int i = 0; i < kFbUrbs; i++) if (fbs[i].pending) ioctl(s->fd, USBDEVFS_DISCARDURB, fbs[i].urb);
    if (outstanding > 0 || fbOut > 0) {
        for (int i = 0; i < kUrbs; i++) if (slots[i].pending) ioctl(s->fd, USBDEVFS_DISCARDURB, slots[i].urb);
        for (int tries = 0; tries < 40 && (outstanding > 0 || fbOut > 0); tries++) {
            pollfd pf = {s->fd, POLLOUT, 0}; poll(&pf, 1, 100);
            usbdevfs_urb* done = nullptr;
            while (ioctl(s->fd, USBDEVFS_REAPURBNDELAY, &done) == 0) { int k = (int)(intptr_t)done->usercontext; if (k >= kUrbs) { fbs[k - kUrbs].pending = false; fbOut--; } else { slots[k].pending = false; outstanding--; } }
        }
        if (outstanding > 0) s->fail("con URB chua thu hoi khi dong (khong giai phong bo nho cua chung)");
    }
    for (int i = 0; i < kUrbs; i++) if (!slots[i].pending) { free(slots[i].urb); free(slots[i].buf); }
    for (int i = 0; i < kFbUrbs; i++) if (!fbs[i].pending) free(fbs[i].urb);
    s->ended = true;
}

std::string stats(Sess* s) {
    char b[400];
    snprintf(b, sizeof b, "URB=%ld lỗiURB=%ld lỗiGói=%ld trễMax=%.1fms >20ms=%ld >40ms=%ld >80ms=%ld treoMin=%d underrun(đợt=%u khung=%llu) thật=%llu lặng=%llu vịtrí=%llu",
             s->urbs.load(), s->urbErr.load(), s->pktErr.load(), s->gapMaxUs.load() / 1000.0, s->gap20.load(), s->gap40.load(), s->gap80.load(),
             s->minOut.load() == 1000 ? -1 : s->minOut.load(), s->underEv.load(), (unsigned long long)s->underFr.load(),
             (unsigned long long)s->real.load(), (unsigned long long)s->silence.load(), (unsigned long long)s->feeder.positionFrames());
    std::string out = b;
    if (s->fbEp) { snprintf(b, sizeof b, " phảnHồi=%ld bỏ=%ld khung/vikhung=%.4f", s->fbOk.load(), s->fbBad.load(), s->fbLast.load() / 65536.0); out += b; }
    return out;
}
}  // namespace

extern "C" {

// Trả "OK" hoặc mô tả lỗi. Bắt đầu ở trạng thái GIỮ (im lặng) cho tới khi streamHold(false).
JNIEXPORT jstring JNICALL Java_com_grape_play_UsbIsoNative_streamOpen(JNIEnv* env, jclass, jint fd, jint ep, jint maxPacket, jint rate, jint ch, jint bps, jint ringFrames, jfloat gainDb, jboolean unity, jint fbEp) {
    std::lock_guard<std::mutex> l(gMu);
    if (g) return env->NewStringUTF("phien dang mo");
    if (fd < 0 || (bps != 2 && bps != 3) || ch != 2 || rate < 8000 || rate > 384000 || ringFrames < 1024) return env->NewStringUTF("tham so khong hop le");
    uint32_t maxFrames = (uint32_t)((rate + 7999) / 8000);
    if (fbEp) maxFrames = (uint32_t)((rate + rate / 100 + 7999) / 8000);   // DAC bất đồng bộ có thể xin nhanh hơn danh định tới 1%
    if ((int)(maxFrames * ch * bps) > maxPacket) return env->NewStringUTF("goi vuot maxPacket");
    int speed = ioctl(fd, _IO('U', 31));   // USBDEVFS_GET_SPEED
    if (speed >= 0 && speed < 3) return env->NewStringUTF("bus khong phai high-speed");
    Sess* s = new Sess(fd, ep, maxPacket, rate, ch, bps, (uint32_t)ringFrames);
    s->feeder.enableGain((uint32_t)ch, (uint32_t)bps, (double)gainDb);
    if (unity) s->feeder.enableUnity();
    s->feeder.setHold(true);
    s->fbEp = fbEp;
    s->th = std::thread(runLoop, s);
    for (int i = 0; i < 200 && s->tid.load() == 0; i++) usleep(2000);
    g = s;
    return env->NewStringUTF("OK");
}

JNIEXPORT jint JNICALL Java_com_grape_play_UsbIsoNative_streamTid(JNIEnv*, jclass) { std::lock_guard<std::mutex> l(gMu); return g ? g->tid.load() : 0; }

// Ghi tối đa `frames` khung từ buffer trực tiếp (tính từ byteOffset). Trả số khung được nhận, -1 nếu không có phiên/đã lỗi.
JNIEXPORT jint JNICALL Java_com_grape_play_UsbIsoNative_streamWrite(JNIEnv* env, jclass, jobject buf, jint byteOffset, jint frames) {
    std::lock_guard<std::mutex> l(gMu);
    if (!g || g->failed.load()) return -1;
    uint8_t* base = (uint8_t*)env->GetDirectBufferAddress(buf);
    if (!base || byteOffset < 0 || frames < 0) return -1;
    return (jint)g->ring.write(base + byteOffset, (uint32_t)frames);
}

JNIEXPORT void JNICALL Java_com_grape_play_UsbIsoNative_streamRequestFlush(JNIEnv*, jclass, jlong base) { std::lock_guard<std::mutex> l(gMu); if (g) g->ring.requestFlush((uint64_t)base); }
JNIEXPORT jboolean JNICALL Java_com_grape_play_UsbIsoNative_streamFlushPending(JNIEnv*, jclass) { std::lock_guard<std::mutex> l(gMu); return g ? (jboolean)g->ring.flushPending() : (jboolean)0; }
JNIEXPORT jlong JNICALL Java_com_grape_play_UsbIsoNative_streamPositionFrames(JNIEnv*, jclass) { std::lock_guard<std::mutex> l(gMu); return g ? (jlong)g->feeder.positionFrames() : 0; }
JNIEXPORT jint JNICALL Java_com_grape_play_UsbIsoNative_streamFreeFrames(JNIEnv*, jclass) { std::lock_guard<std::mutex> l(gMu); return g ? (jint)g->ring.freeFrames() : 0; }
JNIEXPORT void JNICALL Java_com_grape_play_UsbIsoNative_streamHold(JNIEnv*, jclass, jboolean hold) { std::lock_guard<std::mutex> l(gMu); if (g) g->feeder.setHold(hold != 0); }
// P2.5: đếm các lần luồng bị khựng > 300 ms, lần gần nhất (ms), và số đợt underrun (để Java ghi log + tự lùi về AudioTrack khi lặp lại).
JNIEXPORT jint JNICALL Java_com_grape_play_UsbIsoNative_streamStallCount(JNIEnv*, jclass) { std::lock_guard<std::mutex> l(gMu); return g ? (jint)g->stalls.load() : 0; }
JNIEXPORT jint JNICALL Java_com_grape_play_UsbIsoNative_streamLastStallMs(JNIEnv*, jclass) { std::lock_guard<std::mutex> l(gMu); return g ? (jint)g->lastStallMs.load() : 0; }
JNIEXPORT jint JNICALL Java_com_grape_play_UsbIsoNative_streamUnderrunEvents(JNIEnv*, jclass) { std::lock_guard<std::mutex> l(gMu); return g ? (jint)g->underEv.load() : 0; }
// P2.4: đổi mức (dB) khi đang phát; native kẹp [-60, -20] dB và làm mượt.
JNIEXPORT void JNICALL Java_com_grape_play_UsbIsoNative_streamSetGain(JNIEnv*, jclass, jfloat db) { std::lock_guard<std::mutex> l(gMu); if (g) g->feeder.setGainDb((double)db); }
JNIEXPORT jboolean JNICALL Java_com_grape_play_UsbIsoNative_streamHeldSilent(JNIEnv*, jclass) { std::lock_guard<std::mutex> l(gMu); return g ? (jboolean)g->feeder.heldSilent() : (jboolean)1; }
JNIEXPORT void JNICALL Java_com_grape_play_UsbIsoNative_streamExpectSilence(JNIEnv*, jclass, jboolean v) { std::lock_guard<std::mutex> l(gMu); if (g) g->feeder.setExpectSilence(v != 0); }
// "" nếu ổn; khác rỗng = lý do lỗi (rút thiết bị, SUBMIT/REAP lỗi...).
JNIEXPORT jstring JNICALL Java_com_grape_play_UsbIsoNative_streamError(JNIEnv* env, jclass) { std::lock_guard<std::mutex> l(gMu); return env->NewStringUTF(g ? g->error().c_str() : ""); }
JNIEXPORT jstring JNICALL Java_com_grape_play_UsbIsoNative_streamStats(JNIEnv* env, jclass) { std::lock_guard<std::mutex> l(gMu); return env->NewStringUTF(g ? stats(g).c_str() : "(khong co phien)"); }

// Dừng luồng, thu hồi URB, trả số liệu cuối. PHẢI gọi trước khi Java nhả interface/đóng kết nối.
JNIEXPORT jstring JNICALL Java_com_grape_play_UsbIsoNative_streamClose(JNIEnv* env, jclass) {
    Sess* s;
    { std::lock_guard<std::mutex> l(gMu); s = g; g = nullptr; }
    if (!s) return env->NewStringUTF("(khong co phien)");
    s->stop = true;
    if (s->th.joinable()) s->th.join();
    std::string out = stats(s); std::string e = s->error();
    if (!e.empty()) out += " | LOI: " + e;
    delete s;
    return env->NewStringUTF(out.c_str());
}

}  // extern "C"
