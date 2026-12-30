// Platform-independent voice chain, so it can be tested on a desktop.
// highpass -> closeness gate -> voice filter -> gain -> echo effect -> limiter
// The chain adds no delay: RNNoise only listens alongside and says how likely it is that
// someone is singing. Playing RNNoise's own output instead would make the voice 20 ms later.
#pragma once
#include <algorithm>
#include <atomic>
#include <cmath>
#include <cstdint>
#include <cstring>
#include <vector>
extern "C" {
#include "rnnoise/rnnoise.h"
}

constexpr int kRate = 48000;
constexpr int kBlock = 480;  // RNNoise listens in 10 ms steps

struct VoiceParams {
    std::atomic<float> gain{1.5f};      // linear
    std::atomic<float> filter{0.8f};    // 0 = off, 1 = turn non-voice down by 14 dB
    std::atomic<float> gateDb{-42.f};   // mic level below this is muted
    std::atomic<float> echo{0.f};     // 0..1
    std::atomic<bool> muted{false};
};

class VoiceDsp {
public:
    VoiceParams params;
    std::atomic<float> inLevelDb{-90.f};

    VoiceDsp() : st_(rnnoise_create(nullptr)), delay_(kRate, 0.f) { design(); }
    ~VoiceDsp() { rnnoise_destroy(st_); }
    VoiceDsp(const VoiceDsp&) = delete;
    VoiceDsp& operator=(const VoiceDsp&) = delete;

    // Any number of mono samples in [-1, 1]. in and out may be the same buffer.
    void process(const float* in, float* out, int n) {
        const float thr = std::pow(10.f, params.gateDb.load() / 10.f);
        const float depth = 14.f * std::clamp(params.filter.load(), 0.f, 1.f);
        const float target = params.muted.load() ? 0.f : params.gain.load();
        const float fx = std::clamp(params.echo.load(), 0.f, 1.f);
        for (int i = 0; i < n; i++) {
            const float v = in[i];
            const float x = b0_ * v + z1_;
            z1_ = b1_ * v - a1_ * x + z2_;
            z2_ = b2_ * v - a2_ * x;

            heard_[fill_++] = x * 32768.f;
            if (fill_ == kBlock) {
                float unused[kBlock];
                fill_ = 0;
                const float p = rnnoise_process_frame(st_, unused, heard_);
                voice_ = std::max(p, voice_ - 0.03f);  // ~300 ms release keeps held notes
                cut_ = std::pow(10.f, -depth * (1.f - voice_) / 20.f);
            }
            // Gate on ~10 ms level, 6 dB hysteresis and 250 ms hold so note tails survive.
            level_ += 0.002f * (x * x - level_);
            // Sound that isn't voice-like has to be louder to open it.
            const float heard = level_ * cut_ * cut_;
            if (heard > thr) { open_ = true; hold_ = kRate / 4; }
            else if (open_ && heard < thr * 0.25f && --hold_ <= 0) open_ = false;
            const float gt = open_ ? 1.f : 0.f;
            gate_ += (gt > gate_ ? 0.01f : 0.0006f) * (gt - gate_);
            soft_ += (cut_ > soft_ ? 0.01f : 0.0006f) * (cut_ - soft_);
            gain_ += 0.002f * (target - gain_);

            const float dry = x * gate_ * soft_ * gain_;
            const float tail = (tap(7919) + tap(11003) + tap(14407)) * 0.4f;
            lp_ += 0.35f * (tail - lp_);
            delay_[pos_] = dry + lp_ * 0.55f;
            pos_ = (pos_ + 1) % (int)delay_.size();
            out[i] = limit(dry + fx * tail);
        }
        inLevelDb.store(10.f * std::log10(level_ + 1e-9f));
    }

private:
    float tap(int d) const {
        int p = pos_ - d;
        if (p < 0) p += (int)delay_.size();
        return delay_[p];
    }
    // Instant attack peak limiter: output never exceeds 0.9.
    float limit(float v) {
        const float a = std::fabs(v);
        env_ = a > env_ ? a : env_ * 0.9997f;
        return env_ > 0.9f ? v * (0.9f / env_) : v;
    }
    void design() {  // 100 Hz Butterworth highpass: handling noise and speaker bass
        const float w = 2.f * (float)M_PI * 100.f / kRate, c = std::cos(w);
        const float al = std::sin(w) / (2.f * 0.7071f), a0 = 1.f + al;
        b0_ = (1 + c) / 2 / a0; b1_ = -(1 + c) / a0; b2_ = b0_;
        a1_ = -2 * c / a0; a2_ = (1 - al) / a0;
    }
    DenoiseState* st_;
    std::vector<float> delay_;
    float heard_[kBlock] = {};
    float b0_, b1_, b2_, a1_, a2_, z1_ = 0, z2_ = 0;
    float gate_ = 0, gain_ = 0, lp_ = 0, env_ = 0;
    float level_ = 0, voice_ = 0, cut_ = 1, soft_ = 1;
    int pos_ = 0, hold_ = 0, fill_ = 0;
    bool open_ = false;
};

// Mono FIFO used on the audio thread only. Trims surplus audio with a crossfade,
// because the mic clock and the Bluetooth clock drift apart.
class Fifo {
public:
    explicit Fifo(int cap) : buf_(cap) {}
    int size() const { return n_; }
    void clear() { n_ = 0; }
    void push(const float* s, int n) {
        const int cap = (int)buf_.size();
        if (n > cap) { s += n - cap; n = cap; }
        if (n_ + n > cap) drop(n_ + n - cap);
        for (int i = 0; i < n; i++) buf_[(r_ + n_ + i) % cap] = s[i];
        n_ += n;
    }
    int pop(float* d, int n) {
        n = std::min(n, n_);
        for (int i = 0; i < n; i++) d[i] = buf_[(r_ + i) % buf_.size()];
        drop(n);
        return n;
    }
    void trim(int n) {
        const int f = 96, cap = (int)buf_.size();
        if (n <= 0 || n_ < n + f) return;
        for (int i = 0; i < f; i++) {
            const float t = (i + 0.5f) / f;
            float& to = buf_[(r_ + n + i) % cap];
            to = buf_[(r_ + i) % cap] * (1 - t) + to * t;
        }
        drop(n);
    }
private:
    void drop(int n) { r_ = (r_ + n) % (int)buf_.size(); n_ -= n; }
    std::vector<float> buf_;
    int r_ = 0, n_ = 0;
};

// Mic to speaker, holding as little sound as possible in between.
class VoicePipe {
public:
    VoiceDsp dsp;
    std::atomic<int> underruns{0}, held{0};
    void reset() { in_.clear(); low_ = 1 << 30; seen_ = 0; started_ = false; }
    void feed(const float* s, int n) { in_.push(s, n); }
    // use(d, n) turns raw mic sound into the sound to play.
    template <class F> void render(float* d, int n, F use) {
        const int got = in_.pop(d, n);
        if (got > 0) last_ = d[got - 1];
        for (int i = got; i < n; i++) d[i] = last_ *= 0.98f;  // fade, don't click
        if (got == n) started_ = true;
        else if (started_) underruns++;
        // Sound that was never needed during 1 s is pure added delay: remove it.
        low_ = std::min(low_, in_.size());
        seen_ += n;
        if (seen_ >= kRate) {
            if (low_ > 240) in_.trim(low_ - 120);
            low_ = 1 << 30; seen_ = 0;
        }
        held = in_.size();
        use(d, n);
    }
    void render(float* d, int n) { render(d, n, [this](float* x, int k) { dsp.process(x, x, k); }); }
private:
    Fifo in_{kRate / 2};
    int low_ = 1 << 30, seen_ = 0;
    float last_ = 0;
    bool started_ = false;
};

// Plays chirps and finds them again in the mic signal.
class DelayTest {
public:
    static constexpr int kChirp = 2400, kGap = kRate, kCount = 5;
    std::atomic<int> state{0};  // 0 idle, 1 running, 2 captured
    void start() {
        rec_.assign(kGap * kCount, 0.f); pos_ = 0; state = 1;
    }
    void run(const float* in, float* out, int n) {
        for (int i = 0; i < n; i++) {
            if (pos_ >= (int)rec_.size()) { out[i] = 0; state = 2; continue; }
            rec_[pos_] = in[i];  // read before writing: in and out may be the same buffer
            const int k = pos_ % kGap;
            out[i] = k < kChirp ? 0.6f * chirp(k) : 0.f;
            pos_++;
        }
    }
    // Median delay in ms, or -1 when the chirps were not heard clearly.
    float analyse() const {
        // Searches at 12 kHz: plenty for a 4 kHz chirp and 16 times less work.
        constexpr int D = 4, len = kChirp / D, gap = kGap / D, lags = gap - len;
        std::vector<float> ref(len, 0.f), s(gap), hits;
        for (int i = 0; i < kChirp; i++) ref[i / D] += chirp(i);
        for (int c = 0; c < kCount; c++) {
            std::fill(s.begin(), s.end(), 0.f);
            for (int i = 0; i < kGap; i++) s[i / D] += rec_[c * kGap + i];
            float best = 0; int at = 0; double sum = 0;
            for (int l = 0; l < lags; l++) {
                float v = 0;
                for (int i = 0; i < len; i++) v += s[l + i] * ref[i];
                v = std::fabs(v); sum += v;
                if (v > best) { best = v; at = l; }
            }
            if (best > 4e-4f && best > 8.0 * sum / lags) hits.push_back(at * 1000.f * D / kRate);
        }
        if (hits.size() < 3) return -1.f;
        std::sort(hits.begin(), hits.end());
        const float m = hits[hits.size() / 2];
        int near = 0;
        for (float h : hits) near += std::fabs(h - m) < 15.f;
        return near >= 3 ? m : -1.f;
    }
private:
    static float chirp(int i) {  // 1 kHz -> 4 kHz with a Hann window
        const float t = (float)i / kRate, T = (float)kChirp / kRate;
        const float ph = 2.f * (float)M_PI * (1000.f * t + 1500.f * t * t / T);
        return std::sin(ph) * 0.5f * (1.f - std::cos(2.f * (float)M_PI * i / kChirp));
    }
    std::vector<float> rec_;
    int pos_ = 0;
};
