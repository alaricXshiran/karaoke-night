package app.micaroki;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

final class Ui {
    static final int INK = 0xFF17131F, CARD = 0xFF2A2435, AMBER = 0xFFFFB02E, TEXT = 0xFFF4EFFA,
            DIM = 0xFFB9B0C8, RED = 0xFFE5484D;
    private Ui() {}

    /** The app's name, set only in AndroidManifest.xml. */
    static String name(Context c) { return c.getApplicationInfo().loadLabel(c.getPackageManager()).toString(); }
    static int dp(Context c, float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }
    static void padForBars(View v, android.view.WindowInsets in) {
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            android.graphics.Insets i = in.getInsets(android.view.WindowInsets.Type.systemBars()
                    | android.view.WindowInsets.Type.displayCutout());
            v.setPadding(i.left, i.top, i.right, i.bottom);
        } else {
            v.setPadding(in.getSystemWindowInsetLeft(), in.getSystemWindowInsetTop(),
                    in.getSystemWindowInsetRight(), in.getSystemWindowInsetBottom());
        }
    }
    static GradientDrawable round(int color, float r) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(r);
        return g;
    }
    static TextView text(Context c, String s, float sp, int color) {
        TextView t = new TextView(c);
        t.setText(s); t.setTextSize(sp); t.setTextColor(color);
        return t;
    }
    static TextView button(Context c, String s, int bg, int fg, View.OnClickListener l) {
        TextView t = text(c, s, 16, fg);
        t.setGravity(android.view.Gravity.CENTER);
        t.setMinHeight(dp(c, 48));
        t.setPadding(dp(c, 16), dp(c, 8), dp(c, 16), dp(c, 8));
        t.setBackground(round(bg, dp(c, 14)));
        t.setOnClickListener(l);
        return t;
    }
    static LinearLayout.LayoutParams row(Context c, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(c, top);
        return p;
    }
    static void slider(LinearLayout to, Context c, String label, String key, Settings s, Runnable changed) {
        TextView t = text(c, label, 13, DIM);
        to.addView(t, row(c, 8));
        SeekBar b = new SeekBar(c);
        b.setMax(100);
        b.setProgress(s.get(key));
        android.content.res.ColorStateList amber = android.content.res.ColorStateList.valueOf(AMBER);
        b.setProgressTintList(amber);
        b.setThumbTintList(amber);
        b.setContentDescription(label);
        b.setMinimumHeight(dp(c, 36));
        b.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar x, int v, boolean user) {
                if (user) { s.put(key, v); changed.run(); }
            }
            @Override public void onStartTrackingTouch(SeekBar x) {}
            @Override public void onStopTrackingTouch(SeekBar x) {}
        });
        to.addView(b, new LinearLayout.LayoutParams(-1, -2));
    }
}
