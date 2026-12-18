// P2.0 (Giai đoạn 2): lõi phát LIÊN TỤC cho backend USB độc quyền — ring buffer một-người-ghi/một-người-đọc,
// bộ điền URB (điền khoảng lặng khi thiếu dữ liệu, đếm underrun) và đồng hồ vị trí tính từ URB đã hoàn thành.
// Thuần C++ không phụ thuộc Android/JNI; CHƯA được nối vào usb_iso.cpp hay vào app (xem docs/V39X_STAGE2_DESIGN.md mục 9, P2.0).
// Luồng: producer = luồng ExoPlayer (write/requestFlush), consumer = luồng native USB (Feeder). Không cấp phát/khoá trong đường consumer.
#pragma once
#include <algorithm>
#include <atomic>
#include <cstdint>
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

// Kết quả điền một URB; gen dùng để loại URB cũ (phát trước flush) khỏi đồng hồ vị trí.
struct Fill { uint32_t realFrames = 0, silenceFrames = 0, gen = 0; };

class Feeder {
public:
    Feeder(Ring& ring, uint32_t rate) : ring_(ring), plan_(rate), fb_(ring.frameBytes()), rate_(rate) {}

    // Điền `packets` gói liên tiếp vào dst (đủ chỗ cho packets * maxFramesPerPacket * frameBytes); packetBytes[i] = số byte gói i.
    // Thiếu dữ liệu -> điền 0 (im lặng với PCM có dấu). Đếm underrun trừ khi đang ở chế độ "chủ ý im lặng" (pause/hết bài).
    Fill fillUrb(uint8_t* dst, uint32_t packets, uint32_t* packetBytes) {
        uint64_t nb;
        if (ring_.serviceFlush(&nb)) { gen_++; pos_.store(nb, std::memory_order_release); inUnder_ = false; }
        Fill f; f.gen = gen_;
        size_t off = 0;
        const bool expectSilence = expectSilence_.load(std::memory_order_relaxed);
        for (uint32_t i = 0; i < packets; i++) {
            uint32_t n = plan_.next();
            uint32_t got = ring_.read(dst + off, n);
            if (got < n) {
                std::memset(dst + off + size_t(got) * fb_, 0, size_t(n - got) * fb_);
                f.silenceFrames += n - got;
                if (!expectSilence) {
                    underrunFrames_ += n - got;
                    if (!inUnder_) { underrunEvents_++; inUnder_ = true; }
                }
            } else inUnder_ = false;
            f.realFrames += got;
            packetBytes[i] = n * fb_;
            off += size_t(n) * fb_;
        }
        realSubmitted_ += f.realFrames; silenceSubmitted_ += f.silenceFrames;
        return f;
    }
    // Gọi khi URB đã hoàn thành (reap). Chỉ khung thật của cùng thế hệ mới làm vị trí tiến lên.
    void onUrbCompleted(const Fill& f) {
        if (f.gen == gen_) pos_.fetch_add(f.realFrames, std::memory_order_release);
    }
    void setExpectSilence(bool v) { expectSilence_.store(v, std::memory_order_relaxed); }

    uint64_t positionFrames() const { return pos_.load(std::memory_order_acquire); }
    int64_t positionUs() const { return int64_t((__int128)positionFrames() * 1000000 / rate_); }
    uint64_t underrunFrames() const { return underrunFrames_; }
    uint32_t underrunEvents() const { return underrunEvents_; }
    uint64_t realSubmitted() const { return realSubmitted_; }
    uint64_t silenceSubmitted() const { return silenceSubmitted_; }

private:
    Ring& ring_;
    tone::PacketPlan plan_;
    const uint32_t fb_, rate_;
    uint32_t gen_ = 0;
    bool inUnder_ = false;
    uint64_t underrunFrames_ = 0, realSubmitted_ = 0, silenceSubmitted_ = 0;
    uint32_t underrunEvents_ = 0;
    std::atomic<bool> expectSilence_{false};
    std::atomic<uint64_t> pos_{0};
};

}  // namespace stream
