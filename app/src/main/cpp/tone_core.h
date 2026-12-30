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
    uint32_t fbQ16 = 0, accQ16 = 0;   // DAC bất đồng bộ: số khung mỗi vi khung (16.16) do DAC báo; 0 = dùng tần số danh định
    explicit PacketPlan(uint32_t r) : rate(r) {}
    uint32_t next() {
        if (fbQ16) { accQ16 += fbQ16; uint32_t f = accQ16 >> 16; accQ16 &= 0xffffu; return f; }
        acc += rate; uint32_t f = acc / perSec; acc -= f * perSec; return f;
    }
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

// S3: chuỗi tiếng bíp ngắn lặp theo chu kỳ (để chạy lâu mà tai không phải chịu âm liên tục).
// Trong mỗi chu kỳ, bíp chiếm beep khung đầu (có fade ở hai đầu), phần còn lại im lặng.
struct Pulse {
    double phase = 0.0, inc, amp;
    uint64_t pos = 0, total, period, beep, fade;
    Pulse(uint32_t rate, double hz, double ampDb, double seconds, uint32_t periodMs, uint32_t beepMs, double fadeSeconds)
        : inc(2.0 * M_PI * hz / rate), amp(32767.0 * std::pow(10.0, clampAmpDb(ampDb) / 20.0)),
          total((uint64_t)(seconds * rate)), period((uint64_t)periodMs * rate / 1000), beep((uint64_t)beepMs * rate / 1000),
          fade((uint64_t)(fadeSeconds * rate)) {
        if (period == 0) period = 1;
        if (beep > period) beep = period;
        if (fade * 2 > beep) fade = beep / 2;
    }
    // Mẫu kế tiếp dạng số thực theo thang 16-bit (±32767·biên độ đã kẹp).
    double nextD() {
        uint64_t p = pos % period; bool on = pos < total && p < beep; pos++;
        if (!on) return 0.0;
        double g = 1.0;
        if (fade > 0) { if (p < fade) g = (double)p / fade; else if (p + fade > beep) g = (double)(beep - p) / fade; }
        double s = std::sin(phase) * amp * g;
        phase += inc; if (phase > 2.0 * M_PI) phase -= 2.0 * M_PI;
        return s;
    }
    int16_t next() { return (int16_t)std::lrint(nextD()); }
    // 24-bit thật (độ phân giải 24-bit, cùng biên độ đã kẹp -20 dBFS): thang 16-bit nhân 256.
    int32_t next24() { return (int32_t)std::lrint(nextD() * 256.0); }
};

}  // namespace tone
