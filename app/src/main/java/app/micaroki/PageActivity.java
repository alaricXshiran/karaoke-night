package app.micaroki;

import android.app.Activity;
import android.os.Bundle;
import android.webkit.WebView;

/** Shows the bundled privacy policy or user agreement, offline. */
public class PageActivity extends Activity {
    static final String PRIVACY = "privacy-policy.html", AGREEMENT = "user-agreement.html";
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        String page = AGREEMENT.equals(getIntent().getStringExtra("page")) ? AGREEMENT : PRIVACY;
        android.widget.FrameLayout f = new android.widget.FrameLayout(this);
        f.setBackgroundColor(Ui.INK);
        WebView w = new WebView(this);
        f.addView(w);
        f.setOnApplyWindowInsetsListener((v, in) -> { Ui.padForBars(v, in); return in; });
        setContentView(f);
        w.loadUrl("file:///android_asset/pages/" + page);
    }
}
