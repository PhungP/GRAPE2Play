// P2.0 (Giai đoạn 2): lõi phát LIÊN TỤC cho backend USB độc quyền — ring buffer một-người-ghi/một-người-đọc,
// bộ điền URB (điền khoảng lặng khi thiếu dữ liệu, đếm underrun) và đồng hồ vị trí tính từ URB đã hoàn thành.
// Thuần C++ không phụ thuộc Android/JNI; CHƯA được nối vào usb_iso.cpp hay vào app (xem docs/V39X_STAGE2_DESIGN.md mục 9, P2.0).
// Luồng: producer = luồng ExoPlayer (write/requestFlush), consumer = luồng native USB (Feeder). Không cấp phát/khoá trong đường consumer.
#pragma once
#include <algorithm>
#include <atomic>
#include <cstdint>
#include <cmath>
#include <cstring>
#include <vector>
#include "tone_core.h"

namespace stream {

class Ring {
public:
    Ring(uint32_t frameBytes, uint32_t capFrames) : fb_(frameBytes), cap_(capFrames), buf_(size_t(frameBytes) * capFrames) {}
    uint32_t frameBytes() const { return fb_; }
    uint32_t capacityFrames() const { return cap_; }

    // ---- producer ----
    uint32_t freeFrames() const { return cap_ - uint32_t(w_.load(std::memory_order_relaxed) - r_.load(std::memory_order_acquire)); }
    // Ghi tối đa `frames` khung; trả số khung thực nhận. Trả 0 khi đang chờ consumer xác nhận flush (không bao giờ ghi lẫn dữ liệu cũ/mới).
    uint32_t write(const uint8_t* src, uint32_t frames) {
        if (flushPending()) return 0;
        uint32_t n = std::min(frames, freeFrames());
        uint64_t w = w_.load(std::memory_order_relaxed);
        copyIn(w, src, n);
        w_.store(w + n, std::memory_order_release);
        return n;
    }
    // Yêu cầu xả hết dữ liệu và đặt lại vị trí về newBaseFrames. Producer không ghi được cho tới khi consumer xác nhận (flushPending() == false).
    void requestFlush(uint64_t newBaseFrames) {
        base_.store(newBaseFrames, std::memory_order_relaxed);
        req_.fetch_add(1, std::memory_order_release);
    }
    bool flushPending() const { return req_.load(std::memory_order_acquire) != ack_.load(std::memory_order_acquire); }

    // ---- consumer ----
    uint32_t availableFrames() const { return uint32_t(w_.load(std::memory_order_acquire) - r_.load(std::memory_order_relaxed)); }
    uint32_t read(uint8_t* dst, uint32_t frames) {
        uint32_t n = std::min(frames, availableFrames());
        uint64_t r = r_.load(std::memory_order_relaxed);
        copyOut(r, dst, n);
        r_.store(r + n, std::memory_order_release);
        return n;
    }
    // Nếu có yêu cầu flush: bỏ toàn bộ dữ liệu đang có, trả vị trí mới qua *newBase, xác nhận cho producer.
    bool serviceFlush(uint64_t* newBase) {
        uint32_t q = req_.load(std::memory_order_acquire);
        if (q == ack_.load(std::memory_order_relaxed)) return false;
        r_.store(w_.load(std::memory_order_acquire), std::memory_order_release);
        *newBase = base_.load(std::memory_order_relaxed);
        ack_.store(q, std::memory_order_release);
        return true;
    }

private:
    void copyIn(uint64_t pos, const uint8_t* src, uint32_t n) {
        uint32_t i = uint32_t(pos % cap_), first = std::min(n, cap_ - i);
        if (first) std::memcpy(&buf_[size_t(i) * fb_], src, size_t(first) * fb_);
        if (n > first) std::memcpy(&buf_[0], src + size_t(first) * fb_, size_t(n - first) * fb_);
    }
    void copyOut(uint64_t pos, uint8_t* dst, uint32_t n) const {
        uint32_t i = uint32_t(pos % cap_), first = std::min(n, cap_ - i);
        if (first) std::memcpy(dst, &buf_[size_t(i) * fb_], size_t(first) * fb_);
        if (n > first) std::memcpy(dst + size_t(first) * fb_, &buf_[0], size_t(n - first) * fb_);
    }
    const uint32_t fb_, cap_;
    std::vector<uint8_t> buf_;
    std::atomic<uint64_t> w_{0}, r_{0}, base_{0};
    std::atomic<uint32_t> req_{0}, ack_{0};
};

// P2.2: gain tối đa cho nhạc thật (so với file gốc). Cứng, bất kể tham số. Chốt chính thức ở P2.4.
constexpr double kMaxMusicGainDb = -20.0;
constexpr double kMinMusicGainDb = -60.0;   // P2.4: sàn của mức chỉnh bằng phím âm lượng

// Kết quả điền một URB; gen dùng để loại URB cũ (phát trước flush) khỏi đồng hồ vị trí.
struct Fill { uint32_t realFrames = 0, silenceFrames = 0, gen = 0; };

class Feeder {
public:
    Feeder(Ring& ring, uint32_t rate) : ring_(ring), plan_(rate), fb_(ring.frameBytes()), rate_(rate) {}

    // Điền `packets` gói liên tiếp vào dst (đủ chỗ cho packets * maxFramesPerPacket * frameBytes); packetBytes[i] = số byte gói i.
    // Thiếu dữ liệu -> điền 0 (im lặng với PCM có dấu). Đếm underrun trừ khi đang ở chế độ "chủ ý im lặng" (pause/hết bài).
    Fill fillUrb(uint8_t* dst, uint32_t packets, uint32_t* packetBytes) {
        uint64_t nb;
        if (ring_.serviceFlush(&nb)) { gen_++; pos_.store(nb, std::memory_order_release); inUnder_ = false; ramp_ = 0.0; }   // sau flush luôn fade-in
        Fill f; f.gen = gen_;
        size_t off = 0;
        const bool expectSilence = expectSilence_.load(std::memory_order_relaxed);
        const bool holdReq = gainOn_ && hold_.load(std::memory_order_relaxed);
        for (uint32_t i = 0; i < packets; i++) {
            uint32_t n = plan_.next();
            uint32_t want = n;
            if (holdReq) want = ramp_ <= 0.0 ? 0 : std::min<uint32_t>(n, uint32_t(std::ceil(ramp_ / step_)));   // giữ: chỉ tiêu đúng đoạn fade-out rồi dừng đọc ring
            uint32_t got = want ? ring_.read(dst + off, want) : 0;
            if (gainOn_ && got) {
                // P2.11 chế độ 0 dB: ở trạng thái ổn định (gain = 1,0, không fade, không giữ) KHÔNG nhân/làm tròn gì cả: mẫu ra == mẫu vào từng bit.
                if (bp_.load(std::memory_order_relaxed) && !holdReq && ramp_ == 1.0 && gain_ == 1.0 && gainTarget_.load(std::memory_order_relaxed) == 1.0f) untouchedFrames_ += got;
                else { applyGain(dst + off, got, holdReq); touchedFrames_ += got; }
            }
            if (got < n) {
                std::memset(dst + off + size_t(got) * fb_, 0, size_t(n - got) * fb_);
                f.silenceFrames += n - got;
                if (!expectSilence && !holdReq) {
                    underrunFrames_ += n - got;
                    if (!inUnder_) { underrunEvents_++; inUnder_ = true; }
                }
            } else inUnder_ = false;
            f.realFrames += got;
            packetBytes[i] = n * fb_;
            off += size_t(n) * fb_;
        }
        realSubmitted_ += f.realFrames; silenceSubmitted_ += f.silenceFrames;
        heldSilent_.store(holdReq && ramp_ <= 0.0, std::memory_order_relaxed);
        return f;
    }
    // P2.2: bật tầng gain + fade cho PCM số nguyên little-endian 16/24-bit. Gọi trước khi chạy luồng. gainDb bị kẹp <= kMaxMusicGainDb.
    // Bắt đầu ở mức 0 (fade-in fadeMs); setHold(true) = fade-out rồi ngừng đọc ring (pause), setHold(false) = fade-in.
    void enableGain(uint32_t channels, uint32_t bytesPerSample, double gainDb, double fadeMs = 50.0) {
        chan_ = channels; bps_ = bytesPerSample;
        if (!(gainDb == gainDb)) gainDb = -90.0;
        gainDb = std::max(kMinMusicGainDb, std::min(gainDb, kMaxMusicGainDb));
        gain_ = std::pow(10.0, gainDb / 20.0); gainTarget_.store(float(gain_), std::memory_order_relaxed);
        gstep_ = 0.1 / std::max(1.0, 0.03 * rate_);   // đổi gain mượt: mọi bước (<= 0,1 tuyến tính) xong trong <= 30 ms
        double ff = std::max(1.0, fadeMs * rate_ / 1000.0);
        step_ = 1.0 / ff; ramp_ = 0.0;
        gainOn_ = channels >= 1 && (bytesPerSample == 2 || bytesPerSample == 3) && fb_ == channels * bytesPerSample;
    }
    bool gainEnabled() const { return gainOn_; }
    // P2.11: chế độ 0 dB ("bit-perfect phía app"). enableBitPerfect() gọi ngay sau enableGain khi mở phiên: gain = 1,0 NGAY (phiên bắt đầu ở trạng thái GIỮ im lặng nên
    // không có bước nhảy nghe được); disableBitPerfect(dB) thoát về mức dB (đã kẹp [-60,-20]) và lõi tự làm mượt (<= ~0,3 s từ 0 dB xuống). Chỉ bước này được vượt kMaxMusicGainDb.
    void enableBitPerfect() { if (!gainOn_) return; gain_ = 1.0; gainTarget_.store(1.0f, std::memory_order_relaxed); bp_.store(true, std::memory_order_relaxed); }
    void disableBitPerfect(double db) { bp_.store(false, std::memory_order_relaxed); setGainDb(db); }
    bool bitPerfect() const { return bp_.load(std::memory_order_relaxed); }
    uint64_t untouchedFrames() const { return untouchedFrames_; }   // khung gửi đi nguyên vẹn (bit-exact so với ring)
    uint64_t touchedFrames() const { return touchedFrames_; }       // khung đã qua gain/fade
    // P2.4: đổi mức khi đang phát (gọi từ luồng bất kỳ). Luôn bị kẹp vào [kMinMusicGainDb, kMaxMusicGainDb]; lõi tự làm mượt.
    void setGainDb(double db) {
        if (!(db == db)) db = kMinMusicGainDb;
        db = std::max(kMinMusicGainDb, std::min(db, kMaxMusicGainDb));
        gainTarget_.store(float(std::pow(10.0, db / 20.0)), std::memory_order_relaxed);
    }
    void setHold(bool v) { hold_.store(v, std::memory_order_relaxed); }
    bool heldSilent() const { return heldSilent_.load(std::memory_order_relaxed); }   // true khi đã fade-out xong và đang không đọc ring
    // Gọi khi URB đã hoàn thành (reap). Chỉ khung thật của cùng thế hệ mới làm vị trí tiến lên.
    void onUrbCompleted(const Fill& f) {
        if (f.gen == gen_) pos_.fetch_add(f.realFrames, std::memory_order_release);
    }
    void setExpectSilence(bool v) { expectSilence_.store(v, std::memory_order_relaxed); }

    uint64_t positionFrames() const { return pos_.load(std::memory_order_acquire); }
    int64_t positionUs() const { uint64_t f = positionFrames(); return int64_t(f / rate_ * 1000000ull + (f % rate_) * 1000000ull / rate_); }   // không dùng __int128 (armeabi-v7a không hỗ trợ)
    uint64_t underrunFrames() const { return underrunFrames_; }
    uint32_t underrunEvents() const { return underrunEvents_; }
    uint64_t realSubmitted() const { return realSubmitted_; }
    uint64_t silenceSubmitted() const { return silenceSubmitted_; }

private:
    void applyGain(uint8_t* p, uint32_t frames, bool holdReq) {
        const double target = holdReq ? 0.0 : 1.0;
        for (uint32_t f = 0; f < frames; f++) {
            if (ramp_ < target) ramp_ = std::min(target, ramp_ + step_); else if (ramp_ > target) ramp_ = std::max(target, ramp_ - step_);
            if (target == 0.0 && ramp_ < step_ * 0.5) ramp_ = 0.0; else if (target == 1.0 && ramp_ > 1.0 - step_ * 0.5) ramp_ = 1.0;   // chống sai số số thực
            const double gt = double(gainTarget_.load(std::memory_order_relaxed));
            if (gain_ < gt) gain_ = std::min(gt, gain_ + gstep_); else if (gain_ > gt) gain_ = std::max(gt, gain_ - gstep_);
            const double g = ramp_ * gain_;
            for (uint32_t c = 0; c < chan_; c++, p += bps_) {
                if (bps_ == 2) { int16_t v; std::memcpy(&v, p, 2); long o = std::lrint(v * g); v = int16_t(std::max(-32768L, std::min(32767L, o))); std::memcpy(p, &v, 2); }
                else { int32_t v = int32_t(uint32_t(p[0]) | (uint32_t(p[1]) << 8) | (uint32_t(p[2]) << 16)); if (v & 0x800000) v -= 0x1000000;
                       long o = std::lrint(v * g); o = std::max(-8388608L, std::min(8388607L, o)); int32_t w = int32_t(o); p[0] = uint8_t(w & 0xff); p[1] = uint8_t((w >> 8) & 0xff); p[2] = uint8_t((w >> 16) & 0xff); }
            }
        }
    }
    Ring& ring_;
    tone::PacketPlan plan_;
    const uint32_t fb_, rate_;
    uint32_t gen_ = 0;
    bool inUnder_ = false;
    uint64_t underrunFrames_ = 0, realSubmitted_ = 0, silenceSubmitted_ = 0;
    uint32_t underrunEvents_ = 0;
    std::atomic<bool> expectSilence_{false};
    std::atomic<uint64_t> pos_{0};
    bool gainOn_ = false; uint32_t chan_ = 0, bps_ = 0; double gain_ = 0.0, gstep_ = 0.0, step_ = 1.0, ramp_ = 0.0;
    std::atomic<float> gainTarget_{0.0f};
    std::atomic<bool> bp_{false};
    uint64_t untouchedFrames_ = 0, touchedFrames_ = 0;
    std::atomic<bool> hold_{false}, heldSilent_{false};
};

}  // namespace stream
