package app.micaroki;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.InputStream;

public class MainActivity extends Activity {
    private final Handler h = new Handler(Looper.getMainLooper());
    private TextView mic, over, restricted, speaker, start, test, result;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 20);
        l.setPadding(p, p, p, p);
        ScrollView s = new ScrollView(this);
        s.setBackgroundColor(Ui.INK);
        s.addView(l);
        s.setOnApplyWindowInsetsListener((v, in) -> { Ui.padForBars(v, in); return in; });
        setContentView(s);

        l.addView(Ui.text(this, Ui.name(this), 30, Ui.TEXT));
        l.addView(Ui.text(this, "Sing over YouTube with this phone as your mic.", 15, Ui.DIM));
        mic = Ui.button(this, "", Ui.CARD, Ui.TEXT, v -> askMic());
        l.addView(mic, Ui.row(this, 20));
        over = Ui.button(this, "", Ui.CARD, Ui.TEXT, v -> showOverlayGuide());
        l.addView(over, Ui.row(this, 10));
        restricted = Ui.text(this, "Switch greyed out or blocked? Tap here for help.", 14, Ui.AMBER);
        restricted.setMinHeight(Ui.dp(this, 48));
        restricted.setGravity(android.view.Gravity.CENTER_VERTICAL);
        restricted.setOnClickListener(v -> new android.app.AlertDialog.Builder(this).setTitle("If the switch is blocked")
                .setMessage("Android sometimes blocks this for apps installed from a file.\n\n"
                        + "1. Tap \"Open app info\" below.\n2. Tap the three dots at the top right.\n"
                        + "3. Tap \"Allow restricted settings\".\n4. Come back here and try step 2 again.\n\n"
                        + "No three dots? Try the switch once first, then look again.")
                .setPositiveButton("Open app info", (d, w) -> openAppInfo())
                .setNegativeButton("Close", null).show());
        l.addView(restricted, Ui.row(this, 2));
        speaker = Ui.button(this, "", Ui.CARD, Ui.TEXT, v ->
                openSetting(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS, false));
        l.addView(speaker, Ui.row(this, 10));
        start = Ui.button(this, "", Ui.AMBER, Ui.INK, v -> toggle());
        l.addView(start, Ui.row(this, 24));
        l.addView(Ui.text(this, "By using " + Ui.name(this) + " you accept the User agreement.", 13, Ui.DIM), Ui.row(this, 6));
        l.addView(Ui.button(this, "Open YouTube", Ui.CARD, Ui.TEXT, v -> youtube()), Ui.row(this, 10));

        l.addView(Ui.text(this, "Voice delay", 20, Ui.TEXT), Ui.row(this, 28));
        l.addView(Ui.text(this, "Pause YouTube, put the phone near the speaker and test. It plays five short "
                + "chirps and measures how late they arrive. Test once without the speaker too, to see which part is Bluetooth.", 14, Ui.DIM), Ui.row(this, 4));
        test = Ui.button(this, "Test the delay", Ui.CARD, Ui.TEXT, v -> {
            if (!ready()) return;
            startForegroundService(new Intent(this, MicService.class).setAction(MicService.TEST));
        });
        l.addView(test, Ui.row(this, 10));
        result = Ui.text(this, "", 16, Ui.AMBER);
        l.addView(result, Ui.row(this, 10));

        l.addView(link("Privacy policy", PageActivity.PRIVACY), Ui.row(this, 24));
        l.addView(link("User agreement", PageActivity.AGREEMENT), Ui.row(this, 0));
        TextView about = Ui.text(this, "Version 1.0. Works offline and records nothing. Voice filter: RNNoise (tap for licence).", 12, Ui.DIM);
        about.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 12));
        about.setOnClickListener(v -> about.setText(licence()));
        l.addView(about, Ui.row(this, 4));
        showNotice();
    }

    private void openAppInfo() {
        openSetting(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, true);
    }
    /** Some phones leave out a settings screen: fall back to plain Settings instead of crashing. */
    private void openSetting(String action, boolean forThisApp) {
        Intent i = new Intent(action);
        if (forThisApp) i.setData(Uri.parse("package:" + getPackageName()));
        for (Intent x : new Intent[]{i, new Intent(android.provider.Settings.ACTION_SETTINGS)}) {
            try { startActivity(x); return; } catch (android.content.ActivityNotFoundException e) { /* try the next */ }
        }
        toast("Please open your phone's Settings app");
    }

    private void showOverlayGuide() {
        if (android.provider.Settings.canDrawOverlays(this)) return;
        ScrollView s = new ScrollView(this);
        s.addView(new OverlayGuide(this));
        new android.app.AlertDialog.Builder(this).setTitle("Let the mic button float over YouTube").setView(s)
                .setPositiveButton("Open the setting", (d, w) ->
                        openSetting(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, true))
                .setNegativeButton("Not now", null).show();
    }

    /** Shown once. Wording follows sections 3 and 4 of docs/play-store/pages/user-agreement.html. */
    private void showNotice() {
        if (getPreferences(0).getBoolean("agreed", false)) return;
        android.app.AlertDialog d = new android.app.AlertDialog.Builder(this).setTitle("Before you sing")
                .setMessage("You choose the songs, and you are responsible for having the right to play them. YouTube allows "
                        + "personal use only, so get the licences you need for a business or public event.\n\n"
                        + Ui.name(this) + " is independent. It is not made, endorsed or sponsored by YouTube, Google or any speaker maker.\n\n"
                        + "Start with the volume low and keep the phone away from the speaker, because a mic near a speaker can squeal loudly.")
                .setCancelable(false)
                .setPositiveButton("I agree", (x, w) -> getPreferences(0).edit().putBoolean("agreed", true).apply())
                .setNeutralButton("Read the agreement", null).show();
        // Opens the agreement without closing the notice.
        d.getButton(android.app.AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v ->
                startActivity(new Intent(this, PageActivity.class).putExtra("page", PageActivity.AGREEMENT)));
    }

    private TextView link(String label, String page) {
        TextView t = Ui.text(this, label, 15, Ui.AMBER);
        t.setMinHeight(Ui.dp(this, 48));
        t.setGravity(android.view.Gravity.CENTER_VERTICAL);
        t.setOnClickListener(v -> startActivity(new Intent(this, PageActivity.class).putExtra("page", page)));
        return t;
    }

    private boolean hasMic() { return checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED; }

    private void askMic() {
        if (hasMic()) return;
        if (getPreferences(0).getBoolean("asked", false) && !shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)) {
            openAppInfo();  // Android no longer shows the prompt: open app settings
            return;
        }
        new android.app.AlertDialog.Builder(this).setTitle("Your microphone")
                .setMessage(Ui.name(this) + " uses your microphone to play your voice through your speaker, even while another app "
                        + "such as YouTube is on screen. The sound stays on your phone and speaker. It is never recorded or sent to us.")
                .setPositiveButton("Continue", (d, w) -> requestMic())
                .setNegativeButton("Not now", null).show();
    }

    private void requestMic() {
        getPreferences(0).edit().putBoolean("asked", true).apply();
        requestPermissions(Build.VERSION.SDK_INT >= 33
                ? new String[]{Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS}
                : new String[]{Manifest.permission.RECORD_AUDIO}, 1);
    }

    private boolean ready() {
        if (!hasMic()) { askMic(); return false; }
        if (!android.provider.Settings.canDrawOverlays(this)) { over.performClick(); return false; }
        return true;
    }

    private void toggle() {
        if (MicService.running != null) stopService(new Intent(this, MicService.class));
        else if (ready()) startForegroundService(new Intent(this, MicService.class));
    }

    private void youtube() {
        Intent i = getPackageManager().getLaunchIntentForPackage("com.google.android.youtube");
        if (i != null) startActivity(i); else toast("YouTube is not installed");
    }
    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
    private String licence() {
        try (InputStream in = getAssets().open("rnnoise-license.txt")) {
            java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
            byte[] b = new byte[4096];
            for (int n; (n = in.read(b)) > 0; ) o.write(b, 0, n);
            return o.toString();
        }
        catch (java.io.IOException e) { return "RNNoise, BSD licence, Xiph.Org Foundation"; }
    }

    private final Runnable update = new Runnable() {
        @Override public void run() {
            boolean o = android.provider.Settings.canDrawOverlays(MainActivity.this);
            mic.setText(hasMic() ? "✓ Microphone allowed" : "1. Allow the microphone");
            over.setText(o ? "✓ Can float over YouTube" : "2. Allow floating over YouTube");
            restricted.setVisibility(o ? View.GONE : View.VISIBLE);
            String n = MicService.findSpeaker(getSystemService(AudioManager.class));
            if (MicService.running != null && MicService.running.speaker != null) n = MicService.running.speaker;
            speaker.setText(n != null ? "✓ Speaker: " + n : "3. Connect your speaker (cable is fastest)");
            start.setText(MicService.running != null ? "Stop the mic" : "Start the mic");
            String t = MicService.testText;
            result.setText(t == null ? "" : t.isEmpty() ? "Listening…" : t);
            h.postDelayed(this, 400);
        }
    };
    @Override protected void onResume() { super.onResume(); h.post(update); }
    @Override protected void onPause() { h.removeCallbacks(update); super.onPause(); }
}
