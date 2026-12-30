package app.kareoki;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;

/** Keeps the mic running while YouTube is in front, and owns the floating controls. */
public class MicService extends Service {
    static final String STOP = "stop", TEST = "test";
    static MicService running;
    /** Last delay test: null none, "" running, otherwise text to show. */
    static String testText;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private HandlerThread audioThread;
    private Handler audio;
    private AudioManager am;
    private Overlay overlay;
    private Settings settings;
    boolean micOn = true;
    String speaker;       // null when only the phone's own speaker is available
    String error;
    private volatile boolean stopped;
    private boolean testing;

    // Deliberately no audio focus request: asking for focus would pause YouTube.
    @Override public void onCreate() {
        super.onCreate();
        running = this;
        settings = new Settings(this);
        am = getSystemService(AudioManager.class);
        audioThread = new HandlerThread("audio-control");
        audioThread.start();
        audio = new Handler(audioThread.getLooper());
    }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        if (i != null && STOP.equals(i.getAction())) { stopSelf(); return START_NOT_STICKY; }
        if (overlay == null) {
            startForeground(1, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
            overlay = new Overlay(this, settings);
            overlay.show();
            am.registerAudioDeviceCallback(devices, ui);  // also fires once right away
            ui.postDelayed(tick, 200);
        }
        if (i != null && TEST.equals(i.getAction())) startTest();
        return START_NOT_STICKY;
    }

    private Notification notification() {
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel("mic", "Live mic", NotificationManager.IMPORTANCE_LOW));
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop = PendingIntent.getService(this, 1,
                new Intent(this, MicService.class).setAction(STOP), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, "mic").setSmallIcon(R.drawable.ic_mic)
                .setContentTitle("Kareoki mic is ready").setContentText("Tap to open settings")
                .setContentIntent(open).setOngoing(true)
                .addAction(new Notification.Action.Builder(null, "Stop", stop).build()).build();
    }

    private final AudioDeviceCallback devices = new AudioDeviceCallback() {
        @Override public void onAudioDevicesAdded(AudioDeviceInfo[] d) { routeChanged(); }
        @Override public void onAudioDevicesRemoved(AudioDeviceInfo[] d) { routeChanged(); }
    };

    /** Name to show for an external speaker, or null for the phone's own outputs. */
    private static String external(AudioDeviceInfo d) {
        switch (d.getType()) {
            case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP:
            case 26: // TYPE_BLE_HEADSET
            case 27: // TYPE_BLE_SPEAKER
                return d.getProductName() + " (Bluetooth)";
            case AudioDeviceInfo.TYPE_WIRED_HEADPHONES:
            case AudioDeviceInfo.TYPE_WIRED_HEADSET:
            case AudioDeviceInfo.TYPE_LINE_ANALOG:
            case AudioDeviceInfo.TYPE_AUX_LINE:
            case AudioDeviceInfo.TYPE_USB_DEVICE:
            case AudioDeviceInfo.TYPE_USB_HEADSET:
            case AudioDeviceInfo.TYPE_USB_ACCESSORY:
                return "your cable";
            default:
                return null;
        }
    }
    static String findSpeaker(AudioManager am) {
        for (AudioDeviceInfo d : am.getDevices(AudioManager.GET_DEVICES_OUTPUTS))
            if (external(d) != null) return external(d);
        return null;
    }
    /** With cable and Bluetooth both connected, goes by where the sound really comes out. */
    private String actualSpeaker(int openDevice) {
        for (AudioDeviceInfo d : am.getDevices(AudioManager.GET_DEVICES_OUTPUTS))
            if (d.getId() == openDevice) return external(d);
        return findSpeaker(am);
    }

    private void routeChanged() {
        String now = findSpeaker(am);
        speaker = now;
        applySettings();
        // Android moves media to the new speaker a moment after announcing it.
        audio.removeCallbacksAndMessages(null);
        audio.postDelayed(this::reopen, 600);
    }

    private void reopen() {
        if (stopped) return;
        int mic = 0;
        for (AudioDeviceInfo d : am.getDevices(AudioManager.GET_DEVICES_INPUTS))
            if (d.getType() == AudioDeviceInfo.TYPE_BUILTIN_MIC) { mic = d.getId(); break; }
        String e = Engine.open(mic);
        String now = e == null ? actualSpeaker(Engine.outputDevice()) : findSpeaker(am);
        ui.post(() -> { error = e; speaker = now; applySettings(); });
        if (e != null) audio.postDelayed(this::reopen, 3000);
    }

    /** With no external speaker the voice stays off, or the phone would squeal. */
    void applySettings() {
        settings.apply(!micOn || speaker == null);
        if (overlay != null) overlay.refresh();
    }

    void toggleMic() { micOn = !micOn; applySettings(); }

    private void startTest() {
        if (testing) return;
        testing = true;
        testText = "";
        ui.postDelayed(() -> {
            if (error != null || Engine.outputDevice() == 0) { finishTest("The mic could not start: " + error); return; }
            Engine.startTest();
        }, 1500);
        ui.postDelayed(() -> { if (testing && Engine.testState() == 1) finishTest("The test did not finish. Try again."); }, 12000);
    }
    private void finishTest(String s) { testText = s; testing = false; }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (stopped) return;
            if (Engine.lost() && !audio.hasMessages(7)) {
                audio.sendMessageDelayed(android.os.Message.obtain(audio, MicService.this::reopen), 400);
                audio.sendEmptyMessageDelayed(7, 2000);  // at most one reopen every 2 s
            }
            if (testing && Engine.testState() == 2) {
                testing = false;
                audio.post(() -> {
                    float ms = Engine.testResult();
                    int own = Engine.ownDelay();
                    String t = ms < 0
                            ? "Could not hear the test sounds. Turn the speaker up, bring the phone closer and try again."
                            : report(Math.round(ms), own);
                    ui.post(() -> testText = t);
                });
            }
            overlay.level(Engine.level());
            ui.postDelayed(this, 80);
        }
    };

    private String report(int ms, int own) {
        String app = " Kareoki's own part is about " + own + " ms.";
        if (speaker == null) {
            settings.put(Settings.PHONE_MS, ms);
            return "This phone on its own: " + ms + " ms." + app + " Now connect your speaker and test again to compare.";
        }
        int phone = settings.get(Settings.PHONE_MS);
        return "On " + speaker + " your voice comes out about " + ms + " ms late. " + verdict(ms) + app
                + (phone > 0 && ms > phone ? " About " + (ms - phone) + " ms comes from the speaker and its connection." : "");
    }

    private static String verdict(float ms) {
        if (ms < 60) return "That should feel close to live.";
        if (ms < 130) return "You will notice it a little.";
        return "You will hear it as an echo. A cable is the best fix if your speaker has an AUX input.";
    }

    @Override public void onDestroy() {
        stopped = true;
        running = null;
        testText = null;
        am.unregisterAudioDeviceCallback(devices);
        ui.removeCallbacksAndMessages(null);
        audio.removeCallbacksAndMessages(null);
        audio.post(Engine::close);
        audioThread.quitSafely();
        if (overlay != null) overlay.hide();
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent i) { return null; }
}
