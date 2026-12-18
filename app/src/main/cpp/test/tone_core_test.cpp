// Chạy trên máy build: c++ -std=c++17 -I.. tone_core_test.cpp -o /tmp/tone_core_test && /tmp/tone_core_test
#include "../tone_core.h"
#include <cstdio>
#include <cstdlib>
static int fails = 0;
#define CHECK(c, msg) do { if (!(c)) { printf("FAIL: %s\n", msg); fails++; } } while (0)
int main() {
    // 1) Tổng số khung sau 10 giây đúng bằng rate*10 và gói chỉ 5 hoặc 6 khung (44100).
    { tone::PacketPlan p(44100); uint64_t sum = 0; uint32_t mn = 99, mx = 0;
      for (int i = 0; i < 80000; i++) { uint32_t f = p.next(); sum += f; if (f < mn) mn = f; if (f > mx) mx = f; }
      CHECK(sum == 441000, "44100: tong khung = 441000"); CHECK(mn == 5 && mx == 6, "44100: goi 5 hoac 6 khung"); }
    // 2) 48000 chia hết: luôn 6 khung. 384000: luôn 48 khung (= maxPacket 192 byte / 4).
    { tone::PacketPlan p(48000); bool ok = true; for (int i = 0; i < 1000; i++) ok &= (p.next() == 6); CHECK(ok, "48000: luon 6"); }
    { tone::PacketPlan p(384000); bool ok = true; for (int i = 0; i < 1000; i++) ok &= (p.next() == 48); CHECK(ok, "384000: luon 48"); }
    // 3) Biên độ không vượt -20 dBFS dù yêu cầu 0 dBFS; đỉnh ~ biên độ yêu cầu khi hợp lệ.
    { tone::Tone t(44100, 440.0, 0.0, 1.0, 0.1); int mx = 0; while (!t.done()) { int v = std::abs((int)t.next()); if (v > mx) mx = v; }
      double lim = 32767.0 * std::pow(10.0, -20.0 / 20.0);
      CHECK(mx <= (int)lim + 1, "biên độ bị kẹp ở -20 dBFS"); CHECK(mx > (int)(lim * 0.95), "đỉnh gần mức kẹp"); }
    { tone::Tone t(44100, 440.0, -40.0, 1.0, 0.1); int mx = 0; while (!t.done()) { int v = std::abs((int)t.next()); if (v > mx) mx = v; }
      double want = 32767.0 * std::pow(10.0, -40.0 / 20.0);
      CHECK(mx <= (int)want + 1 && mx > (int)(want * 0.95), "-40 dBFS đúng mức"); }
    // 4) Fade: mẫu đầu và cuối bằng 0; sau khi hết trả 0.
    { tone::Tone t(44100, 440.0, -40.0, 0.5, 0.1); int first = t.next(); CHECK(first == 0, "mau dau = 0");
      int last = 0; while (!t.done()) last = t.next(); CHECK(std::abs(last) <= 2, "mau cuoi ~ 0"); CHECK(t.next() == 0, "sau khi het = 0"); }
    // 5) NaN và giá trị lạ không làm hỏng giới hạn.
    CHECK(tone::clampAmpDb(NAN) <= -20.0, "NaN bi kep"); CHECK(tone::clampAmpDb(10.0) == -20.0, "+10 dB bi kep"); CHECK(tone::clampAmpDb(-500.0) == -90.0, "-500 dB bi kep");
    // 6) Pulse: chu kỳ/bíp đúng, im lặng ngoài bíp, kẹp -20 dBFS, biên bíp bằng 0.
    { tone::Pulse p(48000, 440.0, 0.0, 10.0, 3000, 300, 0.05); int mx = 0; long nz = 0; long n = 48000L * 10; bool silentOk = true; bool edgeOk = true;
      for (long i = 0; i < n; i++) { int v = p.next(); long ph = i % 144000; if (ph >= 14400 && v != 0) silentOk = false; if ((ph == 0 || ph == 14399) && std::abs(v) > 2) edgeOk = false; if (v) nz++; if (std::abs(v) > mx) mx = std::abs(v); }
      double lim = 32767.0 * std::pow(10.0, -20.0 / 20.0);
      CHECK(silentOk, "pulse im lang ngoai bip"); CHECK(edgeOk, "pulse bien bip ~0"); CHECK(mx <= (int)lim + 1 && mx > (int)(lim * 0.95), "pulse bi kep -20 dBFS");
      CHECK(nz > 3 * 14400 * 0.9 && nz < 4 * 14400, "pulse so mau ~ 3 bip (10 s = 4 chu ky, bip cuoi cat o 10 s)"); CHECK(p.next() == 0, "pulse sau het = 0"); }
    // 7) 24-bit/96 kHz: 12 khung mỗi gói (72 byte <= 288), biên độ 24-bit kẹp -20 dBFS, im lặng ngoài bíp.
    { tone::PacketPlan pp(96000); bool ok = true; for (int i = 0; i < 80000; i++) if (pp.next() != 12) ok = false; CHECK(ok, "96 kHz = 12 khung/goi");
      tone::Pulse p(96000, 440.0, 0.0, 10.0, 3000, 300, 0.05); long mx = 0; bool silentOk = true; long n = 96000L * 10;
      for (long i = 0; i < n; i++) { long v = p.next24(); long ph = i % 288000; if (ph >= 28800 && v != 0) silentOk = false; if (std::labs(v) > mx) mx = std::labs(v); }
      double lim = 8388607.0 * std::pow(10.0, -20.0 / 20.0);
      CHECK(silentOk, "24-bit im lang ngoai bip"); CHECK(mx <= (long)lim + 300 && mx > (long)(lim * 0.95), "24-bit bi kep -20 dBFS"); }
    printf(fails ? "CO LOI: %d\n" : "TAT CA DAT\n", fails);
    return fails ? 1 : 0;
}
