// Chạy trên máy build: c++ -std=c++17 -pthread -I.. stream_core_test.cpp -o /tmp/stream_core_test && /tmp/stream_core_test
#include "../stream_core.h"
#include <cstdio>
#include <random>
#include <thread>
static int fails = 0;
#define CHECK(c, msg) do { if (!(c)) { printf("FAIL: %s\n", msg); fails++; } } while (0)
// Khung 24-bit stereo = 6 byte; nội dung khung k: 6 byte suy từ k để kiểm tra thứ tự/không mất/không trùng.
static void mk(uint8_t* p, uint64_t k) { for (int i = 0; i < 6; i++) p[i] = uint8_t((k * 2654435761u >> (i * 4)) + i + 1); }
static bool isFrame(const uint8_t* p, uint64_t k) { uint8_t e[6]; mk(e, k); return std::memcmp(p, e, 6) == 0; }
static void fillSrc(std::vector<uint8_t>& v, uint64_t from, uint32_t n) { v.resize(size_t(n) * 6); for (uint32_t i = 0; i < n; i++) mk(&v[size_t(i) * 6], from + i); }

int main() {
    // 1) Ring: giới hạn dung lượng, vòng quanh, giữ thứ tự (đơn luồng, chunk ngẫu nhiên).
    { stream::Ring r(6, 1000); std::mt19937 g(1); uint64_t wk = 0, rk = 0; bool ok = true; std::vector<uint8_t> src, dst(6 * 400);
      for (int it = 0; it < 20000; it++) {
          uint32_t w = g() % 400; fillSrc(src, wk, w); uint32_t a = r.write(src.data(), w); if (a > r.capacityFrames()) ok = false; wk += a;
          uint32_t rd = g() % 400; uint32_t b = r.read(dst.data(), rd);
          for (uint32_t i = 0; i < b; i++) if (!isFrame(&dst[size_t(i) * 6], rk + i)) ok = false; rk += b; }
      CHECK(ok, "ring: thu tu va noi dung dung khi vong quanh"); CHECK(wk >= rk && wk - rk == r.availableFrames(), "ring: so khung con lai khop");
      std::vector<uint8_t> big; fillSrc(big, 0, 5000); stream::Ring r2(6, 1000); CHECK(r2.write(big.data(), 5000) == 1000, "ring: ghi qua dung luong chi nhan 1000"); CHECK(r2.freeFrames() == 0, "ring: day"); }
    // 2) Ring hai luồng thật: producer ghi chuỗi tăng dần, consumer đọc; không mất/trùng/đảo.
    { stream::Ring r(6, 4096); const uint64_t total = 3000000; std::atomic<bool> ok{true};
      std::thread prod([&] { std::mt19937 g(7); uint64_t k = 0; std::vector<uint8_t> s; while (k < total) { uint32_t n = 1 + g() % 777; if (k + n > total) n = uint32_t(total - k); fillSrc(s, k, n); uint32_t put = 0; while (put < n) { uint32_t a = r.write(s.data() + size_t(put) * 6, n - put); put += a; if (!a) std::this_thread::yield(); } k += n; } });
      std::thread cons([&] { std::mt19937 g(9); uint64_t k = 0; std::vector<uint8_t> d(6 * 900); while (k < total) { uint32_t b = r.read(d.data(), 1 + g() % 900); for (uint32_t i = 0; i < b; i++) if (!isFrame(&d[size_t(i) * 6], k + i)) ok = false; k += b; if (!b) std::this_thread::yield(); } });
      prod.join(); cons.join(); CHECK(ok.load(), "ring 2 luong: 3 trieu khung khong mat/trung/dao"); }
    // 3) Feeder bình thường (44,1 kHz): gói 5 hoặc 6 khung, dữ liệu đúng thứ tự, không im lặng, tổng khung đúng.
    { stream::Ring r(6, 300000); std::vector<uint8_t> s; fillSrc(s, 0, 220500); r.write(s.data(), 220500); stream::Feeder f(r, 44100);
      std::vector<uint8_t> out(40 * 6 * 8); uint32_t pb[40]; uint64_t k = 0; bool ok = true; uint32_t mn = 99, mx = 0;
      for (int u = 0; u < 1000; u++) { auto fl = f.fillUrb(out.data(), 40, pb); size_t off = 0; for (int i = 0; i < 40; i++) { uint32_t n = pb[i] / 6; mn = std::min(mn, n); mx = std::max(mx, n); for (uint32_t j = 0; j < n; j++) { if (!isFrame(&out[off + size_t(j) * 6], k)) ok = false; k++; } off += pb[i]; } f.onUrbCompleted(fl); if (fl.silenceFrames) ok = false; }
      CHECK(ok, "feeder: du lieu dung thu tu, khong im lang"); CHECK(mn == 5 && mx == 6, "feeder: goi 5 hoac 6 khung"); CHECK(k == 220500 && f.positionFrames() == k, "feeder: 40000 goi = 5 giay = 220500 khung, vi tri khop"); CHECK(f.underrunEvents() == 0, "feeder: khong underrun"); }
    // 4) Underrun: thiếu dữ liệu -> điền 0, đếm đúng số khung và số đợt; vị trí không tăng theo khoảng lặng.
    { stream::Ring r(6, 100000); stream::Feeder f(r, 48000); std::vector<uint8_t> out(40 * 6 * 8), s; uint32_t pb[40];
      fillSrc(s, 0, 1000); r.write(s.data(), 1000);   // 1000 khung = 166,7 gói
      auto a = f.fillUrb(out.data(), 40, pb); f.onUrbCompleted(a); // 240 khung thật
      for (int i = 0; i < 3; i++) { auto b = f.fillUrb(out.data(), 40, pb); f.onUrbCompleted(b); }   // thêm 720 -> còn 40
      auto c = f.fillUrb(out.data(), 40, pb); f.onUrbCompleted(c);   // 40 thật + 200 lặng
      CHECK(c.realFrames == 40 && c.silenceFrames == 200, "underrun: 40 that + 200 lang");
      bool zero = true; size_t tailStart = 0; for (int i = 0; i < 40; i++) { if (i == 6) tailStart = size_t(i) * 36; } for (size_t i = 40 * 6; i < 240 * 6; i++) if (out[i] != 0) zero = false; (void)tailStart; CHECK(zero, "underrun: phan thieu la 0");
      CHECK(f.underrunEvents() == 1 && f.underrunFrames() == 200, "underrun: 1 dot, 200 khung");
      auto d = f.fillUrb(out.data(), 40, pb); f.onUrbCompleted(d); CHECK(f.underrunEvents() == 1 && f.underrunFrames() == 440, "underrun: dot keo dai van tinh 1 dot");
      fillSrc(s, 1000, 5000); r.write(s.data(), 5000); auto e = f.fillUrb(out.data(), 40, pb); f.onUrbCompleted(e);   // hồi phục
      { std::vector<uint8_t> drain(size_t(r.availableFrames()) * 6); r.read(drain.data(), r.availableFrames()); }   // làm cạn lần nữa
      auto g = f.fillUrb(out.data(), 40, pb); f.onUrbCompleted(g); CHECK(f.underrunEvents() == 2, "underrun: dot thu hai duoc dem rieng");
      CHECK(f.positionFrames() == f.realSubmitted(), "vi tri = tong khung THAT (khong tinh khoang lang)"); }
    // 5) Chủ ý im lặng (pause/hết bài): điền 0 nhưng KHÔNG tính underrun.
    { stream::Ring r(6, 1000); stream::Feeder f(r, 96000); std::vector<uint8_t> out(40 * 12 * 8); uint32_t pb[40]; f.setExpectSilence(true);
      for (int i = 0; i < 10; i++) { auto fl = f.fillUrb(out.data(), 40, pb); f.onUrbCompleted(fl); }
      CHECK(f.underrunEvents() == 0 && f.underrunFrames() == 0, "pause: khong tinh underrun"); CHECK(f.silenceSubmitted() == 4800 && f.positionFrames() == 0, "pause: 400 goi * 12 = 4800 khung lang, vi tri khong doi"); }
    // 6) Flush: bỏ dữ liệu cũ, producer bị chặn tới khi consumer xác nhận, vị trí về base mới; URB cũ hoàn thành muộn bị bỏ qua.
    { stream::Ring r(6, 100000); stream::Feeder f(r, 48000); std::vector<uint8_t> out(40 * 6 * 8), s; uint32_t pb[40];
      fillSrc(s, 0, 5000); r.write(s.data(), 5000); auto old1 = f.fillUrb(out.data(), 40, pb);   // URB cũ còn "treo", chưa hoàn thành
      r.requestFlush(123456); CHECK(r.flushPending(), "flush: dang cho xac nhan"); fillSrc(s, 777, 10); CHECK(r.write(s.data(), 10) == 0, "flush: producer bi chan truoc khi xac nhan");
      auto after = f.fillUrb(out.data(), 40, pb);   // consumer xác nhận
      CHECK(!r.flushPending(), "flush: da xac nhan"); CHECK(after.realFrames == 0 && after.silenceFrames == 240, "flush: du lieu cu bi bo, chi con lang");
      f.onUrbCompleted(old1); CHECK(f.positionFrames() == 123456, "flush: URB cu hoan thanh muon KHONG lam vi tri nhay"); f.onUrbCompleted(after);
      CHECK(f.positionFrames() == 123456, "flush: khoang lang sau flush khong tang vi tri");
      CHECK(r.write(s.data(), 10) == 10, "flush: producer ghi lai duoc"); auto n1 = f.fillUrb(out.data(), 40, pb); f.onUrbCompleted(n1);
      CHECK(f.positionFrames() == 123456 + 10 && isFrame(out.data(), 777), "flush: du lieu moi phat tu dau, vi tri tang 10"); }
    // 7) Vị trí theo µs chính xác ở 96 kHz và 44,1 kHz; mô phỏng 10 phút 24-bit/96 kHz có jitter producer, kiểm tra bảo toàn byte.
    { stream::Ring r(6, 96000); stream::Feeder f(r, 96000); std::mt19937 g(3); std::vector<uint8_t> out(40 * 12 * 8), s; uint32_t pb[40];
      uint64_t produced = 0, total = 96000ull * 600; uint64_t outBytes = 0;
      for (uint64_t u = 0; u < 15000 * 10; u++) {   // 150000 URB x 5 ms = 750 s đủ để tiêu 600 s dữ liệu thật
          // producer nạp khi ring còn chỗ, kích thước ngẫu nhiên, đôi lúc "nghỉ" (jitter)
          if (produced < total && g() % 10 != 0) { uint32_t n = std::min<uint64_t>(total - produced, 2000 + g() % 4000); fillSrc(s, produced, n); produced += r.write(s.data(), n) ; /* phan khong nhan duoc se duoc nap lai o vong sau */ if (produced > total) produced = total; }
          if (produced == total) f.setExpectSilence(true);   // hết dữ liệu: im lặng chủ ý, không tính underrun
          auto fl = f.fillUrb(out.data(), 40, pb); f.onUrbCompleted(fl); for (int i = 0; i < 40; i++) outBytes += pb[i]; }
      CHECK(f.underrunEvents() == 0, "mo phong 10 phut: khong underrun khi producer co jitter (ring 1 giay)");
      // Do nạp lại theo `produced` (khung đã nhận), dữ liệu phát đúng bằng tổng đã nhận.
      CHECK(f.realSubmitted() + r.availableFrames() == produced, "mo phong 10 phut: khung ghi = khung phat + con lai (bao toan)");
      CHECK(outBytes == (f.realSubmitted() + f.silenceSubmitted()) * 6, "mo phong: so byte URB = (that + lang) * 6");
      CHECK(f.positionUs() == int64_t((__int128)f.positionFrames() * 1000000 / 96000), "vi tri us khop cong thuc");
      printf("  mo phong 10 phut 24-bit/96k: URB=%d that=%llu lang=%llu underrun(dot=%u, khung=%llu)\n", 150000, (unsigned long long)f.realSubmitted(), (unsigned long long)f.silenceSubmitted(), f.underrunEvents(), (unsigned long long)f.underrunFrames()); }
    { stream::Ring r(8, 10); stream::Feeder f(r, 44100); CHECK(f.positionUs() == 0, "vi tri ban dau = 0"); }
    // 8) P2.2 gain/fade/hold (16-bit stereo, 48 kHz, gain -30 dB): fade-in 50 ms, tỉ lệ gain đúng, pause fade-out rồi dừng đọc ring (không underrun), resume fade-in, flush fade-in lại, kẹp -20 dB.
    { stream::Ring r(4, 200000); stream::Feeder f(r, 48000); f.enableGain(2, 2, -30.0); std::vector<int16_t> src(2 * 96000, 10000); std::vector<uint8_t> out(40 * 4 * 8); uint32_t pb[40];
      CHECK(f.gainEnabled(), "gain: bat duoc cho 16-bit stereo"); r.write((const uint8_t*)src.data(), 96000);
      auto fl = f.fillUrb(out.data(), 40, pb); f.onUrbCompleted(fl); const int16_t* o = (const int16_t*)out.data();
      CHECK(o[0] == 0 && o[1] == 0, "gain: mau dau tien = 0 (fade-in bat dau tu im lang)");
      double expect = 10000.0 * std::pow(10.0, -30.0 / 20.0); int16_t last = 0; for (int u = 0; u < 20; u++) { auto q = f.fillUrb(out.data(), 40, pb); f.onUrbCompleted(q); } last = ((const int16_t*)out.data())[2 * 200];
      CHECK(std::abs(last - int(std::lrint(expect))) <= 1, "gain: sau fade-in dat dung -30 dB (316 voi 10000)");
      // fade-in dài 50 ms = 2400 khung: mau thu 1200 xấp xỉ một nửa
      { stream::Ring r2(4, 200000); stream::Feeder f2(r2, 48000); f2.enableGain(2, 2, -30.0); r2.write((const uint8_t*)src.data(), 96000); std::vector<uint8_t> big(4 * 48 * 40 * 2); uint32_t pbb[40]; int16_t mid = 0, endv = 0; uint32_t k = 0;
        for (int u = 0; u < 20 && k < 4000; u++) { f2.fillUrb(big.data(), 40, pbb); const int16_t* q = (const int16_t*)big.data(); uint32_t tot = 0; for (int i = 0; i < 40; i++) tot += pbb[i] / 4; for (uint32_t j = 0; j < tot; j++, k++) { if (k == 1200) mid = q[2 * j]; if (k == 3000) endv = q[2 * j]; } }
        CHECK(std::abs(mid - int(std::lrint(expect / 2))) <= 3, "gain: fade-in tuyen tinh, 25 ms = nua muc"); CHECK(std::abs(endv - int(std::lrint(expect))) <= 1, "gain: het fade-in (50 ms) dat muc day du"); }
      // hold: fade-out rồi dừng đọc ring; vị trí chỉ tăng theo khung đã tiêu; không underrun
      uint32_t avail0 = r.availableFrames(); f.setHold(true); uint64_t pos0 = f.positionFrames();
      for (int u = 0; u < 10; u++) { auto q = f.fillUrb(out.data(), 40, pb); f.onUrbCompleted(q); }
      uint32_t consumed = avail0 - r.availableFrames(); CHECK(consumed >= 2300 && consumed <= 2500, "hold: chi tieu dung doan fade-out (~2400 khung = 50 ms)"); CHECK(f.heldSilent(), "hold: da fade-out xong");
      CHECK(f.positionFrames() - pos0 == consumed, "hold: vi tri chi tang theo khung da tieu"); CHECK(f.underrunEvents() == 0, "hold: khong tinh underrun");
      auto h = f.fillUrb(out.data(), 40, pb); CHECK(h.realFrames == 0 && r.availableFrames() == avail0 - consumed, "hold: khong doc them ring khi dang giu"); bool zero = true; for (int i = 0; i < 40 * 4; i++) if (out[i]) zero = false; CHECK(zero, "hold: URB toan 0");
      // resume: fade-in lại từ 0
      f.setHold(false); auto rs = f.fillUrb(out.data(), 40, pb); CHECK(rs.realFrames > 0, "resume: doc ring tro lai"); CHECK(((const int16_t*)out.data())[0] == 0 || std::abs(((const int16_t*)out.data())[0]) <= 1, "resume: bat dau tu gan 0 (fade-in)");
      // flush: fade-in lại
      for (int u = 0; u < 30; u++) f.fillUrb(out.data(), 40, pb); r.requestFlush(0); std::vector<int16_t> s2(2 * 4000, 10000); f.fillUrb(out.data(), 40, pb); r.write((const uint8_t*)s2.data(), 4000); f.fillUrb(out.data(), 40, pb);
      CHECK(std::abs(((const int16_t*)out.data())[0]) <= 1, "flush: du lieu moi fade-in tu 0"); }
    // 8b) 24-bit va kẹp gain: yêu cầu +6 dB vẫn bị kẹp -20 dB.
    { stream::Ring r(6, 100000); stream::Feeder f(r, 96000); f.enableGain(2, 3, +6.0, 1.0); std::vector<uint8_t> src(6 * 4000); for (int i = 0; i < 8000; i++) { int32_t v = 4000000; src[size_t(i) * 3] = v & 255; src[size_t(i) * 3 + 1] = (v >> 8) & 255; src[size_t(i) * 3 + 2] = (v >> 16) & 255; }
      r.write(src.data(), 4000); std::vector<uint8_t> out(40 * 6 * 16); uint32_t pb[40]; f.fillUrb(out.data(), 40, pb); f.fillUrb(out.data(), 40, pb); size_t at = 6 * 200;
      int32_t v = int32_t(uint32_t(out[at]) | (uint32_t(out[at + 1]) << 8) | (uint32_t(out[at + 2]) << 16)); if (v & 0x800000) v -= 0x1000000;
      CHECK(v <= 400001 + 1 && v >= 1, "gain 24-bit: +6 dB bi kep -20 dB (<= 10% bien do)"); }
    // 9) P2.4: doi muc khi dang phat: muot (khong nhay), dung dich, bi kep [-60, -20] dB.
    { stream::Ring r(4, 200000); stream::Feeder f(r, 48000); f.enableGain(2, 2, -40.0, 1.0); f.setHold(false);
      std::vector<int16_t> src(2 * 100000, 10000); r.write((const uint8_t*)src.data(), 100000);
      std::vector<uint8_t> out(40 * 4 * 8); uint32_t pb[40]; auto last = [&]() { return int(((const int16_t*)out.data())[2 * 200]); };
      for (int u = 0; u < 4; u++) f.fillUrb(out.data(), 40, pb);
      CHECK(last() >= 99 && last() <= 101, "gain: -40 dB -> ~100");
      f.setGainDb(-30.0); int prev = last(), maxJump = 0; bool mono = true;
      for (int u = 0; u < 4; u++) { f.fillUrb(out.data(), 40, pb); const int16_t* q = (const int16_t*)out.data(); size_t n = 0; for (uint32_t i = 0; i < 40; i++) n += pb[i] / 4;
        for (size_t k = 0; k < n; k++) { int v = q[2 * k]; if (v < prev) mono = false; if (v - prev > maxJump) maxJump = v - prev; prev = v; } }
      CHECK(mono && maxJump <= 2, "gain: doi muc muot, khong nhay (moi mau tang <= 2)"); CHECK(prev >= 315 && prev <= 318, "gain: -30 dB -> ~316");
      f.setGainDb(+10.0); for (int u = 0; u < 8; u++) f.fillUrb(out.data(), 40, pb); CHECK(last() >= 999 && last() <= 1001, "gain: +10 dB bi kep -20 dB -> ~1000");
      f.setGainDb(-100.0); for (int u = 0; u < 40; u++) f.fillUrb(out.data(), 40, pb); CHECK(last() >= 9 && last() <= 11, "gain: -100 dB bi kep -60 dB -> ~10"); }
    { stream::Ring r(8, 10); stream::Feeder f(r, 48000); f.enableGain(2, 2, -30.0); CHECK(!f.gainEnabled(), "gain: tu choi khi kich thuoc khung khong khop (8 byte)"); }
    // 10) P2.11: chế độ 0 dB (bit-perfect phía app): sau fade-in 50 ms mọi byte gửi đi == byte trong ring (16 và 24-bit, dữ liệu ngẫu nhiên đủ cả hai cực); thoát về mức dB mượt, bị kẹp -20 dB.
    for (uint32_t bps : {2u, 3u}) {
        const uint32_t fb = 2 * bps, N = 48000 * 4;   // 4 giây
        std::mt19937 rg(bps); std::vector<uint8_t> src(size_t(N) * fb); for (auto& x : src) x = uint8_t(rg());
        for (uint32_t i = 0; i < 40; i++) { for (uint32_t c = 0; c < 2; c++) { uint8_t* q = &src[size_t(i) * fb + c * bps]; if (bps == 2) { q[0] = 0x00; q[1] = 0x80; } else { q[0] = 0xff; q[1] = 0xff; q[2] = 0x7f; } } }   // cực trị: -32768 / +8388607
        stream::Ring r(fb, N + 10); stream::Feeder f(r, 48000); f.enableGain(2, bps, -40.0); f.enableBitPerfect(); CHECK(f.bitPerfect(), "bp: da bat"); f.setHold(false);
        r.write(src.data(), N); std::vector<uint8_t> out(size_t(40) * fb * 8), all; uint32_t pb[40]; uint64_t got = 0;
        while (got < N) { auto q = f.fillUrb(out.data(), 40, pb); f.onUrbCompleted(q); size_t nbytes = size_t(q.realFrames) * fb; all.insert(all.end(), out.begin(), out.begin() + nbytes); got += q.realFrames; if (!q.realFrames) break; }
        const uint32_t fade = 2400 + 400;   // 50 ms + du
        bool exact = all.size() == src.size() && std::memcmp(all.data() + size_t(fade) * fb, src.data() + size_t(fade) * fb, (all.size() - size_t(fade) * fb)) == 0;
        CHECK(exact, bps == 2 ? "bp 16-bit: sau fade-in moi byte == nguon" : "bp 24-bit: sau fade-in moi byte == nguon");
        CHECK(f.untouchedFrames() >= N - 2500 && f.touchedFrames() <= 2500, "bp: dem khung nguyen ven / qua gain hop ly (fade-in <= 50 ms)");
        // thoát: về -40 dB, mượt (<= ~0,3 s), kẹp -20 dB
        stream::Ring r2(fb, N + 10); stream::Feeder g(r2, 48000); g.enableGain(2, bps, -40.0); g.enableBitPerfect(); g.setHold(false);
        std::vector<uint8_t> flat(size_t(N) * fb); for (size_t i = 0; i < flat.size(); i += bps) { if (bps == 2) { int16_t v = 10000; std::memcpy(&flat[i], &v, 2); } else { flat[i] = 0x10; flat[i + 1] = 0x27; flat[i + 2] = 0; } }
        r2.write(flat.data(), N); for (int u = 0; u < 30; u++) g.fillUrb(out.data(), 40, pb);
        g.disableBitPerfect(-40.0); CHECK(!g.bitPerfect(), "bp: da tat");
        for (int u = 0; u < 400; u++) g.fillUrb(out.data(), 40, pb);
        int vv = bps == 2 ? int(((const int16_t*)out.data())[0]) : int(out[0] | (out[1] << 8) | (out[2] << 16));
        CHECK(bps == 2 ? (vv >= 99 && vv <= 101) : (vv >= 99 && vv <= 101), "bp: thoat ve -40 dB dung dich (10000 -> ~100)");
        g.setGainDb(+10.0); for (int u = 0; u < 60; u++) g.fillUrb(out.data(), 40, pb);
        int cl = bps == 2 ? int(((const int16_t*)out.data())[0]) : int(out[0] | (out[1] << 8) | (out[2] << 16)); CHECK(cl >= 999 && cl <= 1001, "bp: sau khi thoat, +10 dB lai bi kep -20 dB (~1000)");
    }
    { stream::Ring r(4, 100); stream::Feeder f(r, 48000); f.enableBitPerfect(); CHECK(!f.bitPerfect(), "bp: khong bat duoc khi chua enableGain"); }
    printf(fails ? "CO LOI: %d\n" : "TAT CA DAT\n", fails); return fails ? 1 : 0;
}
