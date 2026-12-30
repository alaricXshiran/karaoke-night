package app.micaroki;

import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;

/** Stands in for the native engine, which needs a phone's audio hardware. */
@Implements(Engine.class)
public class FakeEngine {
    static int device, opens, closes, tests, testState;
    static String openError;
    static boolean muted, lost;
    static float gain, filter, gateDb, echo, result;

    static void reset() {
        device = 999; opens = closes = tests = testState = 0;
        openError = null; muted = lost = false; result = 200;
    }
    @Implementation protected static void __staticInitializer__() {}
    @Implementation protected static String open(int mic) { opens++; lost = false; return openError; }
    @Implementation protected static void close() { closes++; }
    @Implementation protected static boolean lost() { return lost; }
    @Implementation protected static int outputDevice() { return device; }
    @Implementation protected static void set(float g, float f, float d, float e, boolean m) {
        gain = g; filter = f; gateDb = d; echo = e; muted = m;
    }
    @Implementation protected static float level() { return -30; }
    @Implementation protected static void startTest() { tests++; testState = 1; }
    @Implementation protected static int ownDelay() { return 30; }
    @Implementation protected static int testState() { return testState; }
    @Implementation protected static float testResult() { testState = 0; return result; }
}
