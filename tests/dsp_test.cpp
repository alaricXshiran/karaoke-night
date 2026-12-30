#include "../app/src/main/cpp/voice_dsp.h"
#include <cstdio>
#include <cstdlib>
#include <chrono>
#include <random>
static int fails = 0;
#define CHECK(c, ...) do { bool ok = (c); printf("%s ", ok ? "PASS" : "FAIL"); printf(__VA_ARGS__); puts(""); fails += !ok; } while (0)
static std::vector<float> load(const char* p) {
    std::vector<float> v; FILE* f = fopen(p, "rb"); if (!f) { perror(p); exit(2); } int16_t s;
    while (fread(&s, 2, 1, f) == 1) v.push_back(s / 32768.f); fclose(f); return v;
}
static double rms(const std::vector<float>& v, size_t a = 0) { double e = 0; for (size_t i = a; i < v.size(); i++) e += v[i] * v[i]; return std::sqrt(e / (v.size() - a) + 1e-20); }
static double db(double x) { return 20 * std::log10(x + 1e-12); }
static std::vector<float> run(const std::vector<float>& x, float filter, float gate, float gain = 1, float echo = 0) {
    VoiceDsp d; d.params.filter = filter; d.params.gateDb = gate; d.params.gain = gain; d.params.echo = echo;
    std::vector<float> y(x.size() / kBlock * kBlock);
    for (size_t i = 0; i + kBlock <= x.size(); i += kBlock) d.process(&x[i], &y[i], kBlock);
    return y;
}
static void scale(std::vector<float>& v, double target) { double g = target / rms(v); for (auto& s : v) s *= g; }
int main(int c, char** a) {
    auto voice = load(a[1]), music = load(a[2]);
    size_t n = std::min(voice.size(), music.size()); voice.resize(n); music.resize(n);
    scale(voice, 0.1); scale(music, 0.02);  // phone at the mouth, speaker across the room: 14 dB
    auto m1 = run(music, 1, -90), v1 = run(voice, 1, -90);
    printf("     music alone: %.1f dB after filter only; voice alone: %.1f dB\n", db(rms(m1, 48000) / rms(music, 48000)), db(rms(v1, 48000) / rms(voice, 48000)));
    auto m2 = run(music, 0.8f, -30), v2 = run(voice, 0.8f, -30);
    CHECK(db(rms(m2, 48000) / rms(music, 48000)) < -30, "filter+gate: music alone %.1f dB", db(rms(m2, 48000) / rms(music, 48000)));
    CHECK(db(rms(v2, 48000) / rms(voice, 48000)) > -3, "filter+gate: voice alone %.1f dB", db(rms(v2, 48000) / rms(voice, 48000)));
    auto loud = voice; for (auto& s : loud) s *= 5;
    auto l = run(loud, 0.8f, -60, 6, 1); float pk = 0; bool fin = true;
    for (float s : l) { pk = std::max(pk, std::fabs(s)); fin &= std::isfinite(s); }
    CHECK(fin && pk <= 0.901f, "limiter peak %.3f at gain 6 + full echo", pk);
    { VoiceDsp d; d.params.muted = true; std::vector<float> y(kBlock); float p = 0; for (size_t i = 0; i + kBlock <= n; i += kBlock) { d.process(&voice[i], y.data(), kBlock); for (float s : y) p = std::max(p, std::fabs(s)); } CHECK(p == 0, "mute is silent (%.6f)", p); }
    { // mismatched callback sizes, 200 ppm clock drift, 60 s
        VoicePipe p; std::vector<float> t(4096, 0.01f), o(4096); double owed = 0; int maxbuf = 0;
        for (int i = 0; i < 60 * kRate / 960; i++) { owed += 960 * 1.0002; while (owed >= 192) { p.feed(t.data(), 192); owed -= 192; } p.render(o.data(), 960); if (i > 300) maxbuf = std::max(maxbuf, p.held.load()); }
        CHECK(maxbuf < 480, "fast mic clock: buffer stays at most %.1f ms", maxbuf / 48.0);
    }
    { VoicePipe p; std::vector<float> t(48000, 0.01f), o(960); p.feed(t.data(), 14400); for (int i = 0; i < 300; i++) { p.feed(t.data(), 960); p.render(o.data(), 960); }
      CHECK(p.held < 480, "300 ms startup backlog is trimmed to %.1f ms", p.held / 48.0); }
    { // the voice chain itself must not delay anything
        VoiceDsp d; d.params.gateDb = -90; d.params.gain = 1; d.params.filter = 0;
        std::vector<float> y(n), x = voice; for (size_t i = 0; i + 100 <= n; i += 100) d.process(&x[i], &y[i], 100);
        double best = 0; int at = -1; for (int l = 0; l < 1500; l++) { double v = 0; for (size_t i = 48000; i + l < 192000 && i + l < n; i++) v += x[i] * y[i + l]; if (v > best) { best = v; at = l; } }
        CHECK(at <= 5, "voice chain delay: %.2f ms (was 20 ms)", at / 48.0);
    }
    std::mt19937 rng(1); std::normal_distribution<float> nd(0, 0.01f);
    for (int delay : {60, 180, 320}) {
        DelayTest t; t.start(); std::vector<float> line(delay * 48, 0.f); size_t q = 0;
        while (t.state == 1) { float in[192], out[192]; for (int i = 0; i < 192; i++) in[i] = 0.05f * line[(q + i) % line.size()] + nd(rng); t.run(in, out, 192); for (int i = 0; i < 192; i++) line[(q + i) % line.size()] = out[i]; q += 192; }
        float r = t.analyse(); CHECK(std::fabs(r - delay) < 5, "delay test: true %d ms, measured %.1f ms", delay, r);
    }
    { DelayTest t; t.start(); while (t.state == 1) { float in[192], out[192]; for (auto& s : in) s = nd(rng); t.run(in, out, 192); } CHECK(t.analyse() < 0, "delay test reports nothing heard on noise"); }
    { VoiceDsp d; std::vector<float> y(kBlock); auto t0 = std::chrono::steady_clock::now(); size_t k = 0; for (size_t i = 0; i + kBlock <= n; i += kBlock, k++) d.process(&voice[i], y.data(), kBlock);
      printf("     cost: %.3f ms per 10 ms block on this machine\n", std::chrono::duration<double, std::milli>(std::chrono::steady_clock::now() - t0).count() / k); }
    return fails;
}
