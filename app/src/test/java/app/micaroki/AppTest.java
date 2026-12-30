package app.micaroki;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.Manifest;
import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.time.Duration;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ServiceController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.AudioDeviceInfoBuilder;
import org.robolectric.shadows.ShadowSettings;

@RunWith(RobolectricTestRunner.class)
@Config(shadows = FakeEngine.class)
public class AppTest {
    private Application app;
    private AudioManager am;

    @Before public void setUp() {
        FakeEngine.reset();
        MicService.running = null;
        MicService.testText = null;
        app = RuntimeEnvironment.getApplication();
        am = app.getSystemService(AudioManager.class);
        speaker(false);
    }

    private void speaker(boolean on) {
        AudioDeviceInfo own = AudioDeviceInfoBuilder.newBuilder().setType(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER).build();
        AudioDeviceInfo jbl = AudioDeviceInfoBuilder.newBuilder().setType(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP).build();
        shadowOf(am).setOutputDevices(on ? Arrays.asList(own, jbl) : Collections.singletonList(own));
    }
    private ServiceController<MicService> start(String action) {
        ServiceController<MicService> c = Robolectric.buildService(MicService.class,
                new Intent(app, MicService.class).setAction(action)).create().startCommand(0, 1);
        // Real phones report the current devices as soon as the callback is registered.
        try {
            java.lang.reflect.Field f = MicService.class.getDeclaredField("devices");
            f.setAccessible(true);
            ((android.media.AudioDeviceCallback) f.get(c.get())).onAudioDevicesAdded(new AudioDeviceInfo[0]);
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
        pass(1);
        return c;
    }
    private void pass(int seconds) {
        try {
            java.lang.reflect.Field f = MicService.class.getDeclaredField("audioThread");
            f.setAccessible(true);
            for (int i = 0; i < seconds * 10; i++) {
                shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100));
                android.os.HandlerThread t = MicService.running == null ? null : (android.os.HandlerThread) f.get(MicService.running);
                if (t != null && t.getLooper() != null) shadowOf(t.getLooper()).idle();
            }
            shadowOf(Looper.getMainLooper()).idle();
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }
    private static boolean shows(View v, String s) {
        if (v.getVisibility() != View.VISIBLE) return false;
        if (v instanceof TextView && ((TextView) v).getText().toString().contains(s)) return true;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++)
            if (shows(((ViewGroup) v).getChildAt(i), s)) return true;
        return false;
    }

    @Test public void voiceStaysOffWithoutASpeaker() {
        start(null);
        assertNull(MicService.running.speaker);
        assertTrue(FakeEngine.muted);
    }
    @Test public void voiceGoesLiveOnBluetooth() {
        speaker(true);
        start(null);
        assertNotNull(MicService.running.speaker);
        assertFalse(FakeEngine.muted);
        assertEquals(1, FakeEngine.opens);
    }
    @Test public void muteButtonMutesAndUnmutes() {
        speaker(true);
        start(null);
        MicService.running.toggleMic();
        assertTrue(FakeEngine.muted);
        MicService.running.toggleMic();
        assertFalse(FakeEngine.muted);
    }
    @Test public void neverAsksForAudioFocusSoYouTubeKeepsPlaying() {
        speaker(true);
        start(null);
        assertNull(shadowOf(am).getLastAudioFocusRequest());
        assertEquals(AudioManager.MODE_NORMAL, am.getMode());
    }
    @Test public void reopensWhenTheStreamIsLost() {
        speaker(true);
        start(null);
        FakeEngine.lost = true;
        pass(2);
        assertEquals(2, FakeEngine.opens);
    }
    @Test public void retriesWhenTheMicIsBusy() {
        speaker(true);
        FakeEngine.openError = "AAUDIO_ERROR_UNAVAILABLE";
        start(null);
        assertNotNull(MicService.running.error);
        FakeEngine.openError = null;
        pass(4);
        assertNull(MicService.running.error);
    }
    @Test public void stopClosesTheMic() {
        speaker(true);
        ServiceController<MicService> c = start(null);
        MicService s = c.get();
        c.destroy();
        assertNull(MicService.running);
        try { Thread.sleep(200); } catch (InterruptedException e) { throw new AssertionError(e); }
        assertEquals(1, FakeEngine.closes);
    }
    @Test public void delayTestReportsMilliseconds() {
        speaker(true);
        start(MicService.TEST);
        pass(2);
        assertEquals(1, FakeEngine.tests);
        FakeEngine.testState = 2;
        pass(1);
        assertTrue(MicService.testText, MicService.testText.contains("200 ms"));
    }
    @Test public void delayTestSeparatesPhoneFromSpeaker() {
        FakeEngine.result = 60;
        start(MicService.TEST);
        pass(2);
        FakeEngine.testState = 2;
        pass(1);
        assertTrue(MicService.testText, MicService.testText.contains("on its own: 60 ms"));
        assertTrue("voice stays off on the phone speaker", FakeEngine.muted);
        MicService.running.speaker = "JBL";
        FakeEngine.result = 260;
        MicService.running.onStartCommand(new Intent().setAction(MicService.TEST), 0, 2);
        pass(2);
        FakeEngine.testState = 2;
        pass(1);
        assertTrue(MicService.testText, MicService.testText.contains("About 200 ms comes from the speaker"));
    }
    @Test public void auxCableCountsAsASpeaker() {
        for (int type : new int[]{AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET,
                AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET}) {
            shadowOf(am).setOutputDevices(Collections.singletonList(AudioDeviceInfoBuilder.newBuilder().setType(type).build()));
            assertEquals("your cable", MicService.findSpeaker(am));
        }
        start(null);
        assertFalse(FakeEngine.muted);
    }
    @Test public void echoIsOffUntilTurnedUp() {
        new Settings(app).apply(false);
        assertEquals(0f, FakeEngine.echo, 0f);
    }
    @Test public void delayTestSaysWhenItHeardNothing() {
        speaker(true);
        FakeEngine.result = -1;
        start(MicService.TEST);
        pass(2);
        FakeEngine.testState = 2;
        pass(1);
        assertTrue(MicService.testText, MicService.testText.contains("Could not hear"));
    }
    @Test public void sliderPositionsAreRemembered() {
        new Settings(app).put(Settings.ECHO, 70);
        new Settings(app).apply(false);
        assertEquals(0.7f, FakeEngine.echo, 0.001f);
        assertEquals(70, new Settings(app).get(Settings.ECHO));
    }
    @Test public void setupScreenGuidesThroughPermissions() {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        View v = a.findViewById(android.R.id.content);
        assertTrue(shows(v, "1. Allow the microphone"));
        assertTrue(shows(v, "2. Allow floating"));
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO);
        ShadowSettings.setCanDrawOverlays(true);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1));
        assertTrue(shows(v, "Microphone allowed"));
        assertTrue(shows(v, "Can float over YouTube"));
    }
    @Test public void noticeIsShownUntilAgreed() {
        Robolectric.buildActivity(MainActivity.class).setup();
        android.app.AlertDialog d = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        String m = shadowOf(d).getMessage().toString();
        assertTrue(m.contains("responsible for having the right"));
        assertTrue(m.contains("not made, endorsed or sponsored by YouTube"));
        d.getButton(android.content.DialogInterface.BUTTON_NEUTRAL).performClick();
        assertTrue("reading the agreement keeps the notice open", d.isShowing());
        d.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        org.robolectric.shadows.ShadowAlertDialog.reset();
        Robolectric.buildActivity(MainActivity.class).setup();
        assertNull(org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog());
    }
    @Test public void overlayStepShowsAPictureThenOpensTheSetting() {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        click(a.findViewById(android.R.id.content), "2. Allow floating over YouTube");
        assertNull(shadowOf(a).getNextStartedActivity());
        android.app.AlertDialog d = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        d.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, shadowOf(a).getNextStartedActivity().getAction());
    }
    @Test public void missingSettingsScreenDoesNotCrash() {
        shadowOf(app).checkActivities(true);
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        click(a.findViewById(android.R.id.content), "3. Connect your speaker (cable is fastest)");
        assertEquals("Please open your phone's Settings app", org.robolectric.shadows.ShadowToast.getTextOfLatestToast());
    }
    @Test public void explainsTheMicBeforeAndroidAsks() {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        click(a.findViewById(android.R.id.content), "1. Allow the microphone");
        android.app.AlertDialog d = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        assertTrue(shadowOf(d).getMessage().toString().contains("never recorded"));
        assertNull(shadowOf(a).getLastRequestedPermission());
        d.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        assertNotNull(shadowOf(a).getLastRequestedPermission());
    }
    @Test public void policyAndAgreementAreBundled() throws Exception {
        for (String p : new String[]{PageActivity.PRIVACY, PageActivity.AGREEMENT})
            try (java.io.InputStream in = app.getAssets().open("pages/" + p)) { assertTrue(in.available() > 1000); }
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        click(a.findViewById(android.R.id.content), "User agreement");
        assertEquals(PageActivity.AGREEMENT, shadowOf(a).getNextStartedActivity().getStringExtra("page"));
    }
    /** Draws the real screens to build/screens so they can be looked at without a phone. */
    @Test @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    @Config(sdk = 34, qualifiers = "w411dp-h891dp-xxhdpi")
    public void screensDraw() throws Exception {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        save(a.findViewById(android.R.id.content), "main");
        OverlayGuide g = new OverlayGuide(a);
        g.measure(View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        g.layout(0, 0, g.getMeasuredWidth(), g.getMeasuredHeight());
        save(g, "guide");
        speaker(true);
        start(null);
        java.lang.reflect.Field o = MicService.class.getDeclaredField("overlay"), r = Overlay.class.getDeclaredField("root");
        o.setAccessible(true); r.setAccessible(true);
        ViewGroup root = (ViewGroup) r.get(o.get(MicService.running));
        root.getChildAt(0).performClick();
        assertTrue(shows(root, "Live on"));
        root.measure(View.MeasureSpec.makeMeasureSpec(1200, View.MeasureSpec.AT_MOST), View.MeasureSpec.makeMeasureSpec(2600, View.MeasureSpec.AT_MOST));
        root.layout(0, 0, root.getMeasuredWidth(), root.getMeasuredHeight());
        save(root, "overlay");
    }
    private static void save(View v, String name) throws Exception {
        android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(v.getWidth(), v.getHeight(), android.graphics.Bitmap.Config.ARGB_8888);
        v.draw(new android.graphics.Canvas(b));
        java.io.File f = new java.io.File("build/screens/" + name + ".png");
        f.getParentFile().mkdirs();
        try (java.io.OutputStream s = new java.io.FileOutputStream(f)) { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, s); }
    }
    private static boolean click(View v, String s) {
        if (v instanceof TextView && ((TextView) v).getText().toString().equals(s)) return v.performClick();
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++)
            if (click(((ViewGroup) v).getChildAt(i), s)) return true;
        return false;
    }
    @Config(sdk = 29) @Test public void setupScreenWorksOnAndroid10() { Robolectric.buildActivity(MainActivity.class).setup(); }

    @Test public void onlyAsksForThePermissionsWeDeclare() throws Exception {
        PackageInfo p = app.getPackageManager().getPackageInfo(app.getPackageName(), PackageManager.GET_PERMISSIONS);
        List<String> got = Arrays.asList(p.requestedPermissions);
        assertFalse(got.contains(Manifest.permission.INTERNET));
        assertEquals(got.toString(), 5, got.size());
    }
}
