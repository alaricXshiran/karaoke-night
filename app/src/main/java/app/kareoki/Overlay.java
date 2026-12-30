package app.kareoki;

import android.content.Context;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Floating mic button. Tap opens the controls, drag moves it. */
final class Overlay {
    private final MicService svc;
    private final WindowManager wm;
    private final WindowManager.LayoutParams lp;
    private final LinearLayout root;
    private final ScrollView panel;  // scrolls when YouTube is full screen in landscape
    private final ImageView bubble;
    private final GradientDrawable bubbleBg;
    private final TextView status, toggle;
    private boolean shown;

    Overlay(MicService s, Settings settings) {
        svc = s;
        wm = s.getSystemService(WindowManager.class);
        Context c = s;
        lp = new WindowManager.LayoutParams(-2, -2, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = Ui.dp(c, 12);
        lp.y = Ui.dp(c, 320);

        root = new LinearLayout(c);
        root.setOrientation(LinearLayout.VERTICAL);
        bubble = new ImageView(c);
        bubble.setImageResource(R.drawable.ic_mic);
        int pad = Ui.dp(c, 14);
        bubble.setPadding(pad, pad, pad, pad);
        bubbleBg = Ui.round(Ui.CARD, Ui.dp(c, 28));
        bubble.setBackground(bubbleBg);
        bubble.setContentDescription("Kareoki mic controls");
        root.addView(bubble, new LinearLayout.LayoutParams(Ui.dp(c, 56), Ui.dp(c, 56)));

        panel = new ScrollView(c);
        LinearLayout box = new LinearLayout(c);
        panel.addView(box);
        box.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(Ui.round(0xF217131F, Ui.dp(c, 18)));
        int p = Ui.dp(c, 14);
        box.setPadding(p, p, p, p);
        panel.setVisibility(View.GONE);
        status = Ui.text(c, "", 13, Ui.TEXT);
        box.addView(status);
        toggle = Ui.button(c, "", Ui.AMBER, Ui.INK, v -> svc.toggleMic());
        box.addView(toggle, Ui.row(c, 10));
        Runnable ch = svc::applySettings;
        Ui.slider(box, c, "My voice volume", Settings.VOLUME, settings, ch);
        Ui.slider(box, c, "Ignore the speaker (higher = sing closer)", Settings.CLOSE, settings, ch);
        Ui.slider(box, c, "Voice filter", Settings.FILTER, settings, ch);
        Ui.slider(box, c, "Echo effect", Settings.ECHO, settings, ch);
        box.addView(Ui.button(c, "Stop Kareoki", Ui.CARD, Ui.TEXT, v ->
                c.startService(new Intent(c, MicService.class).setAction(MicService.STOP))), Ui.row(c, 8));
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(Ui.dp(c, 270), -2);
        pp.topMargin = Ui.dp(c, 8);
        root.addView(panel, pp);
        drag();
    }

    private void drag() {
        int slop = ViewConfiguration.get(svc).getScaledTouchSlop();
        bubble.setOnClickListener(v -> {
            panel.setVisibility(panel.getVisibility() == View.GONE ? View.VISIBLE : View.GONE);
            refresh();
        });
        bubble.setOnTouchListener(new View.OnTouchListener() {
            float dx, dy; int x, y; boolean moved;
            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        dx = e.getRawX(); dy = e.getRawY(); x = lp.x; y = lp.y; moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float mx = e.getRawX() - dx, my = e.getRawY() - dy;
                        if (moved || Math.hypot(mx, my) > slop) {
                            moved = true;
                            lp.x = Math.max(0, x + Math.round(mx));
                            lp.y = Math.max(0, y + Math.round(my));
                            if (shown) wm.updateViewLayout(root, lp);
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (!moved) v.performClick();
                        return true;
                    default:
                        return false;
                }
            }
        });
    }

    void show() { wm.addView(root, lp); shown = true; refresh(); }
    void hide() { if (shown) { shown = false; wm.removeView(root); } }

    void refresh() {
        boolean live = svc.micOn && svc.speaker != null && svc.error == null;
        status.setText(svc.error != null ? "Mic problem: " + svc.error + ". Retrying…"
                : svc.speaker == null ? "Connect your speaker first. Your voice stays off until then."
                : (svc.micOn ? "Live on " : "Muted. Connected to ") + svc.speaker);
        toggle.setText(svc.micOn ? "Mute my mic" : "Turn my mic on");
        bubbleBg.setColor(svc.error != null ? Ui.RED : live ? Ui.AMBER : Ui.CARD);
        bubble.setColorFilter(live ? Ui.INK : Ui.TEXT);
    }

    void level(float db) {
        float t = Math.max(0, Math.min(1, (db + 60) / 50));
        bubbleBg.setStroke(Math.round(Ui.dp(svc, 5) * t), 0xFFFFFFFF);
    }
}
