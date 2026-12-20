package com.musdamulyaandi.idealday;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONObject;

/** Layar alarm: muncul di atas layar kunci, dengan tombol Matikan dan Tunda. */
public class AlarmActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable autoClose = new Runnable() {
        @Override
        public void run() {
            finish();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        wake();
        build();
        handler.postDelayed(autoClose, 10 * IdealCore.MIN);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        build();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(autoClose);
        super.onDestroy();
    }

    @SuppressWarnings("deprecation")
    private void wake() {
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
    }

    private int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private TextView text(String s, float sp, boolean bold, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private Button button(String s, int bg, int fg, boolean outline) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setTextColor(fg);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(16));
        g.setColor(bg);
        if (outline) g.setStroke(dp(2), 0x66FFFFFF);
        b.setBackground(g);
        b.setMinHeight(dp(60));
        return b;
    }

    private LinearLayout.LayoutParams lp(int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(top);
        return p;
    }

    private void build() {
        final JSONObject r = IdealCore.ringing(this);
        String tm = r.optString("tm", IdealCore.hm(System.currentTimeMillis()));
        String ti = r.optString("ti", "Alarm Ideal Day");
        String q = r.optString("q", "");

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(0xFF1F2148);
        root.setPadding(dp(28), dp(48), dp(28), dp(36));

        root.addView(text("Ideal Day", 16, true, 0xFFCBC4DC), lp(0));
        root.addView(text(tm, 64, true, 0xFFFFFFFF), lp(6));
        root.addView(text(ti, 24, true, 0xFFFFFFFF), lp(8));
        if (!q.isEmpty()) root.addView(text(q, 17, false, 0xFFDDD7E8), lp(14));

        Button off = button("Matikan", 0xFFFF7A5C, 0xFF1D1230, false);
        off.setOnClickListener(v -> {
            IdealCore.alarmOff(this);
            finish();
        });
        root.addView(off, lp(40));

        Button snooze = button("Tunda " + IdealCore.SNOOZE_MIN + " menit", 0x00000000, 0xFFFFFFFF, true);
        snooze.setOnClickListener(v -> {
            IdealCore.snooze(this);
            finish();
        });
        root.addView(snooze, lp(12));

        TextView open = text("Matikan & buka Ideal Day", 16, true, 0xFFFFB4A3);
        open.setPadding(0, dp(18), 0, dp(10));
        open.setOnClickListener(v -> {
            IdealCore.alarmOff(this);
            Intent i = IdealCore.appIntent(this);
            i.setAction(IdealCore.ACT_OPEN);
            i.putExtra(IdealCore.EXTRA_OPEN, r.optString("d", "") + "|" + r.optString("sid", ""));
            if (Build.VERSION.SDK_INT >= 26) {
                KeyguardManager km = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
                if (km != null) km.requestDismissKeyguard(this, null);
            }
            try {
                startActivity(i);
            } catch (Exception ignored) {
            }
            finish();
        });
        root.addView(open, lp(8));

        setContentView(root);
    }
}
