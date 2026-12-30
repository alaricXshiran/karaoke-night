package app.micaroki;

import android.content.Context;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

/** Steps with a drawn example of Android's "Display over other apps" screens. */
final class OverlayGuide extends LinearLayout {
    OverlayGuide(Context c) {
        super(c);
        setOrientation(VERTICAL);
        int p = Ui.dp(c, 20);
        setPadding(p, Ui.dp(c, 12), p, 0);
        setBackgroundColor(Ui.INK);
        step("1. Tap \"Open the setting\" below. If you see a list of apps, scroll to " + Ui.name(c) + " and tap it.");
        LinearLayout list = screen("Display over other apps");
        app(list, "Another app", false, false);
        app(list, Ui.name(c), true, false);
        step("2. Turn the switch on.");
        LinearLayout one = screen(Ui.name(c));
        app(one, "Allow display over other apps", true, true);
        step("3. Press back until you see " + Ui.name(c) + " again. Step 2 will show a tick.");
        TextView n = Ui.text(c, "The pictures are examples. Your phone may look a little different, and the setting may be "
                + "called \"Appear on top\" or \"Draw over other apps\".", 13, Ui.DIM);
        addView(n, Ui.row(c, 12));
    }
    private void step(String s) { addView(Ui.text(getContext(), s, 15, Ui.TEXT), Ui.row(getContext(), 14)); }

    private LinearLayout screen(String title) {
        Context c = getContext();
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(VERTICAL);
        int p = Ui.dp(c, 10);
        l.setPadding(p, p, p, p);
        l.setBackground(Ui.round(0xFFF3F0F7, Ui.dp(c, 14)));
        l.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        l.addView(Ui.text(c, "\u2190  " + title, 15, Ui.INK));
        addView(l, Ui.row(c, 8));
        return l;
    }
    private void app(LinearLayout to, String name, boolean marked, boolean withSwitch) {
        Context c = getContext();
        LinearLayout r = new LinearLayout(c);
        r.setGravity(android.view.Gravity.CENTER_VERTICAL);
        int p = Ui.dp(c, 8);
        r.setPadding(p, p, p, p);
        android.graphics.drawable.GradientDrawable g = Ui.round(0xFFFFFFFF, Ui.dp(c, 10));
        if (marked) g.setStroke(Ui.dp(c, 3), Ui.AMBER);
        r.setBackground(g);
        if (!withSwitch) {
            ImageView i = new ImageView(c);
            if (marked) i.setImageResource(R.mipmap.ic_launcher);
            else i.setBackground(Ui.round(0xFFCFC8DA, Ui.dp(c, 14)));
            LayoutParams ip = new LayoutParams(Ui.dp(c, 28), Ui.dp(c, 28));
            ip.setMarginEnd(Ui.dp(c, 10));
            r.addView(i, ip);
        }
        r.addView(Ui.text(c, name, 14, Ui.INK), new LayoutParams(0, -2, 1));
        if (withSwitch) {
            Switch s = new Switch(c);
            s.setChecked(true);
            s.setClickable(false);
            s.setThumbTintList(android.content.res.ColorStateList.valueOf(Ui.AMBER));
            s.setTrackTintList(android.content.res.ColorStateList.valueOf(0xFFB9860F));
            r.addView(s);
        } else if (marked) r.addView(Ui.text(c, "\u25C0 tap", 14, 0xFF8A5A00));
        to.addView(r, Ui.row(c, 6));
    }
}
