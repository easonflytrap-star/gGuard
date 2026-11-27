package com.igguard.app;

import android.app.Activity;
import android.app.ActivityOptions;
import android.app.KeyguardManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.lang.ref.WeakReference;

/** IG 來電的全螢幕畫面（鎖屏時也會亮起）。 */
public class CallAlertActivity extends Activity {
    static final String EXTRA_CALLER = "caller";
    static final String EXTRA_TAG = "tag";
    static final String EXTRA_OPEN = "open";

    private static WeakReference<CallAlertActivity> current = new WeakReference<>(null);

    private String tag;
    private PendingIntent open;
    private TextView callerView;

    /** 來電結束時由服務呼叫，把畫面關掉。 */
    static void closeIfShowing(String tag) {
        CallAlertActivity a = current.get();
        if (a != null && !a.isFinishing() && (tag == null || tag.equals(a.tag))) {
            a.finish();
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setShowWhenLocked(true);
        setTurnScreenOn(true);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        buildUi();
        readIntent(getIntent());
        current = new WeakReference<>(this);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        readIntent(intent);
    }

    @Override
    protected void onDestroy() {
        if (current.get() == this) current.clear();
        super.onDestroy();
    }

    @SuppressWarnings("deprecation")
    private void readIntent(Intent i) {
        tag = i.getStringExtra(EXTRA_TAG);
        CharSequence caller = i.getCharSequenceExtra(EXTRA_CALLER);
        if (Build.VERSION.SDK_INT >= 33) {
            open = i.getParcelableExtra(EXTRA_OPEN, PendingIntent.class);
        } else {
            open = i.getParcelableExtra(EXTRA_OPEN);
        }
        callerView.setText(caller != null ? caller : "有人");
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(Color.parseColor("#121212"));
        int pad = dp(32);
        root.setPadding(pad, pad, pad, pad);

        TextView label = new TextView(this);
        label.setText("Instagram 來電");
        label.setTextColor(Color.parseColor("#BBBBBB"));
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        label.setGravity(Gravity.CENTER);
        root.addView(label);

        callerView = new TextView(this);
        callerView.setTextColor(Color.WHITE);
        callerView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 34);
        callerView.setTypeface(Typeface.DEFAULT_BOLD);
        callerView.setGravity(Gravity.CENTER);
        callerView.setPadding(0, dp(16), 0, dp(64));
        root.addView(callerView);

        root.addView(bigButton("打開 IG 接聽", "#2E7D32", v -> answer()));
        root.addView(bigButton("靜音並關閉", "#555555", v -> dismiss()));

        setContentView(root);
    }

    private Button bigButton(String text, String color, android.view.View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(Color.WHITE);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        b.setAllCaps(false);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor(color));
        bg.setCornerRadius(dp(32));
        b.setBackground(bg);
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(64));
        lp.topMargin = dp(16);
        b.setLayoutParams(lp);
        return b;
    }

    private void answer() {
        KeyguardManager km = getSystemService(KeyguardManager.class);
        if (km != null && km.isKeyguardLocked()) {
            km.requestDismissKeyguard(this, new KeyguardManager.KeyguardDismissCallback() {
                @Override
                public void onDismissSucceeded() {
                    openIg();
                }
            });
        } else {
            openIg();
        }
    }

    private void openIg() {
        if (tag != null) Notifier.cancelCall(this, tag);
        boolean ok = false;
        if (open != null) {
            try {
                Bundle opts = null;
                if (Build.VERSION.SDK_INT >= 34) {
                    ActivityOptions o = ActivityOptions.makeBasic();
                    o.setPendingIntentBackgroundActivityStartMode(
                            ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED);
                    opts = o.toBundle();
                }
                open.send(this, 0, null, null, null, null, opts);
                ok = true;
            } catch (PendingIntent.CanceledException e) {
                ok = false; // 來電已經被取消
            }
        }
        if (!ok) {
            String pkg = Ig.installedPackage(this);
            Intent launch = pkg == null ? null : getPackageManager().getLaunchIntentForPackage(pkg);
            if (launch != null) {
                startActivity(launch);
            } else {
                Toast.makeText(this, "找不到 Instagram", Toast.LENGTH_SHORT).show();
            }
        }
        finish();
    }

    private void dismiss() {
        if (tag != null) Notifier.cancelCall(this, tag);
        finish();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
