// Spike S2: phần thuần (không phụ thuộc USB/Android) của bộ phát âm thử, để test được trên máy build.
#pragma once
#include <cstdint>
#include <cmath>

namespace tone {

// Giới hạn an toàn cứng: không bao giờ vượt -20 dBFS, bất kể tham số truyền vào.
constexpr double kMaxAmpDb = -20.0;

inline double clampAmpDb(double db) {
    if (!(db == db)) return -60.0;          // NaN
    if (db > kMaxAmpDb) return kMaxAmpDb;
    if (db < -90.0) return -90.0;
    return db;
}

// Bộ chia số mẫu mỗi gói (mỗi vi khung 125 µs, 8000 gói/giây). Tần số mẫu / 8000 thường không nguyên
// (44100/8000 = 5,5125) nên gói có 5 hoặc 6 khung; tích luỹ phần dư để trung bình đúng tần số mẫu.
struct PacketPlan {
    uint32_t rate;
    uint32_t perSec = 8000;
    uint32_t acc = 0;
    explicit PacketPlan(uint32_t r) : rate(r) {}
    uint32_t next() { acc += rate; uint32_t f = acc / perSec; acc -= f * perSec; return f; }
};

// Sin 16-bit hai kênh giống nhau, có tăng/giảm dần (fade) để không có tiếng "tách" ở đầu/cuối.
struct Tone {
    double phase = 0.0, inc, amp;
    uint64_t pos = 0, total, fade;
    Tone(uint32_t rate, double hz, double ampDb, double seconds, double fadeSeconds)
        : inc(2.0 * M_PI * hz / rate), amp(32767.0 * std::pow(10.0, clampAmpDb(ampDb) / 20.0)),
          total((uint64_t)(seconds * rate)), fade((uint64_t)(fadeSeconds * rate)) {
        if (fade * 2 > total) fade = total / 2;
    }
    bool done() const { return pos >= total; }
    // Mẫu kế tiếp; sau khi hết thì trả 0 (im lặng).
    int16_t next() {
        if (pos >= total) { pos++; return 0; }
        double g = 1.0;
        if (fade > 0) {
            if (pos < fade) g = (double)pos / fade;
            else if (pos + fade > total) g = (double)(total - pos) / fade;
        }
        double s = std::sin(phase) * amp * g;
        phase += inc; if (phase > 2.0 * M_PI) phase -= 2.0 * M_PI;
        pos++;
        return (int16_t)std::lrint(s);
    }
};

}  // namespace tone
