#include <aaudio/AAudio.h>
#include <android/log.h>
#include <jni.h>
#include <mutex>
#include "voice_dsp.h"
#define LOG(...) __android_log_print(ANDROID_LOG_INFO, "Micaroki", __VA_ARGS__)

namespace {
VoicePipe pipe_;
DelayTest test_;
AAudioStream *in_ = nullptr, *out_ = nullptr;
std::atomic<bool> lost_{false};
std::mutex lock_;
int xruns_ = 0;
constexpr int kMax = 4096;

int readMic(float* d, int n) {
    const auto r = AAudioStream_read(in_, d, n, 0);
    if (r < 0) { lost_ = true; return 0; }
    return r;
}

aaudio_data_callback_result_t onAudio(AAudioStream* out, void*, void* data, int32_t frames) {
    auto* d = static_cast<float*>(data);
    float mic[kMax];
    for (int i = 0; i < 12; i++) {
        const int got = readMic(mic, kMax);
        if (got <= 0) break;
        pipe_.feed(mic, got);
    }
    // The delay test takes the same path as the voice, so it measures what the singer hears.
    if (test_.state == 1) pipe_.render(d, frames, [](float* x, int n) { test_.run(x, x, n); });
    else pipe_.render(d, frames);

    // Start with the smallest speaker buffer and grow it only if the phone can't keep up.
    const int x = AAudioStream_getXRunCount(out);
    if (x > xruns_) {
        const int size = AAudioStream_getBufferSizeInFrames(out), burst = AAudioStream_getFramesPerBurst(out);
        if (size < 4 * burst) AAudioStream_setBufferSizeInFrames(out, size + burst);
    }
    xruns_ = x;
    return AAUDIO_CALLBACK_RESULT_CONTINUE;
}
void onError(AAudioStream*, void*, aaudio_result_t e) {
    LOG("stream lost: %s", AAudio_convertResultToText(e));
    lost_ = true;  // the service polls this and reopens on its own thread
}
void stopAndClose(AAudioStream*& s) {
    if (!s) return;
    if (AAudioStream_requestStop(s) == AAUDIO_OK) {
        aaudio_stream_state_t next;
        AAudioStream_waitForStateChange(s, AAUDIO_STREAM_STATE_STOPPING, &next, 300'000'000);
    }
    AAudioStream_close(s);
    s = nullptr;
}
void closeLocked() {
    stopAndClose(out_);  // first: its callback reads from the mic stream
    stopAndClose(in_);
}
AAudioStreamBuilder* builder(aaudio_direction_t dir, int device) {
    AAudioStreamBuilder* b = nullptr;
    AAudio_createStreamBuilder(&b);
    AAudioStreamBuilder_setDirection(b, dir);
    AAudioStreamBuilder_setDeviceId(b, device);
    AAudioStreamBuilder_setSampleRate(b, kRate);
    AAudioStreamBuilder_setChannelCount(b, 1);
    AAudioStreamBuilder_setFormat(b, AAUDIO_FORMAT_PCM_FLOAT);
    AAudioStreamBuilder_setSharingMode(b, AAUDIO_SHARING_MODE_SHARED);
    AAudioStreamBuilder_setPerformanceMode(b, AAUDIO_PERFORMANCE_MODE_LOW_LATENCY);
    AAudioStreamBuilder_setErrorCallback(b, onError, nullptr);
    return b;
}
}  // namespace

#define FN(r, name) extern "C" JNIEXPORT r JNICALL Java_app_micaroki_Engine_##name

FN(jstring, open)(JNIEnv* env, jclass, jint mic) {
    std::lock_guard<std::mutex> g(lock_);
    closeLocked();
    lost_ = false;
    test_.state = 0;
    auto* b = builder(AAUDIO_DIRECTION_INPUT, mic);
    // Not VOICE_COMMUNICATION: that would pull Bluetooth into call-quality audio.
    AAudioStreamBuilder_setInputPreset(b, AAUDIO_INPUT_PRESET_VOICE_RECOGNITION);
    auto r = AAudioStreamBuilder_openStream(b, &in_);
    AAudioStreamBuilder_delete(b);
    if (r == AAUDIO_OK) {
        b = builder(AAUDIO_DIRECTION_OUTPUT, AAUDIO_UNSPECIFIED);
        AAudioStreamBuilder_setUsage(b, AAUDIO_USAGE_MEDIA);  // same route as YouTube
        AAudioStreamBuilder_setContentType(b, AAUDIO_CONTENT_TYPE_MUSIC);
        AAudioStreamBuilder_setDataCallback(b, onAudio, nullptr);
        r = AAudioStreamBuilder_openStream(b, &out_);
        AAudioStreamBuilder_delete(b);
    }
    if (r == AAUDIO_OK) {
        AAudioStream_setBufferSizeInFrames(out_, AAudioStream_getFramesPerBurst(out_));
        xruns_ = 0;
        pipe_.reset();
        r = AAudioStream_requestStart(in_);
        if (r == AAUDIO_OK) r = AAudioStream_requestStart(out_);
    }
    if (r != AAUDIO_OK) {
        closeLocked();
        return env->NewStringUTF(AAudio_convertResultToText(r));
    }
    LOG("open: mic dev %d burst %d, out dev %d burst %d", AAudioStream_getDeviceId(in_),
        AAudioStream_getFramesPerBurst(in_), AAudioStream_getDeviceId(out_),
        AAudioStream_getFramesPerBurst(out_));
    return nullptr;
}
FN(void, close)(JNIEnv*, jclass) { std::lock_guard<std::mutex> g(lock_); closeLocked(); }
FN(jboolean, lost)(JNIEnv*, jclass) { return lost_; }
FN(jint, outputDevice)(JNIEnv*, jclass) {
    std::lock_guard<std::mutex> g(lock_);
    return out_ ? AAudioStream_getDeviceId(out_) : 0;
}
FN(void, set)(JNIEnv*, jclass, jfloat gain, jfloat filter, jfloat gateDb, jfloat echo, jboolean muted) {
    auto& p = pipe_.dsp.params;
    p.gain = gain; p.filter = filter; p.gateDb = gateDb; p.echo = echo; p.muted = muted;
}
FN(jfloat, level)(JNIEnv*, jclass) { return pipe_.dsp.inLevelDb; }
FN(void, startTest)(JNIEnv*, jclass) {
    std::lock_guard<std::mutex> g(lock_);  // never restart while a result is being worked out
    if (test_.state != 1) test_.start();
}
FN(jint, testState)(JNIEnv*, jclass) { return test_.state; }
FN(jfloat, testResult)(JNIEnv*, jclass) {
    std::lock_guard<std::mutex> g(lock_);
    const float ms = test_.analyse();
    test_.state = 0;
    return ms;
}
// Delay from the buffers this app controls, in ms.
FN(jint, ownDelay)(JNIEnv*, jclass) {
    std::lock_guard<std::mutex> g(lock_);
    if (!in_ || !out_) return 0;
    const int frames = AAudioStream_getFramesPerBurst(in_) + pipe_.held + AAudioStream_getBufferSizeInFrames(out_);
    LOG("own delay: mic burst %d, held %d, out buffer %d, gaps %d, xruns %d, mode %d", AAudioStream_getFramesPerBurst(in_),
        pipe_.held.load(), AAudioStream_getBufferSizeInFrames(out_), pipe_.underruns.load(), AAudioStream_getXRunCount(out_),
        AAudioStream_getPerformanceMode(out_));
    return frames * 1000 / kRate;
}
