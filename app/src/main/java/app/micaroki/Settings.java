package app.micaroki;

import android.content.Context;
import android.content.SharedPreferences;

/** Slider positions, each 0..100. */
final class Settings {
    static final String VOLUME = "volume", FILTER = "filter", CLOSE = "close", ECHO = "echo";
    /** Last delay measured on the phone's own speaker, in ms, 0 when never tested. */
    static final String PHONE_MS = "phoneMs";
    private final SharedPreferences p;

    Settings(Context c) { p = c.getSharedPreferences("settings", Context.MODE_PRIVATE); }

    int get(String key) {
        int def = key.equals(VOLUME) ? 50 : key.equals(FILTER) ? 80 : key.equals(CLOSE) ? 50 : 0;
        return p.getInt(key, def);
    }
    void put(String key, int v) { p.edit().putInt(key, v).apply(); }

    void apply(boolean muted) {
        float v = get(VOLUME) / 100f;
        Engine.set(6f * v * v, get(FILTER) / 100f, -65f + 0.45f * get(CLOSE), get(ECHO) / 100f, muted);
    }
}
