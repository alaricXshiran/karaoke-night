package app.micaroki;

/** Native audio engine (engine.cpp). */
final class Engine {
    static { System.loadLibrary("micaroki"); }
    private Engine() {}
    /** Returns null when running, otherwise the error. */
    static native String open(int micDeviceId);
    static native void close();
    static native boolean lost();
    static native int outputDevice();
    static native void set(float gain, float filter, float gateDb, float echo, boolean muted);
    static native float level();
    static native void startTest();
    static native int testState();
    /** Voice delay in ms, or negative when the test sounds were not heard. Slow. */
    static native float testResult();
    /** Milliseconds of delay from this app's own buffers. */
    static native int ownDelay();
}
