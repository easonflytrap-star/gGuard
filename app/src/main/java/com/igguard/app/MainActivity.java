package com.igguard.app;

import android.Manifest;
import android.app.Activity;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.text.format.DateUtils;
import android.util.TypedValue;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

/** 設定檢查頁：一步步把「收不到 IG 通知」的原因排除。 */
public class MainActivity extends Activity {
    private LinearLayout list;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        list.setPadding(pad, pad, pad, dp(48));
        scroll.addView(list);
        setContentView(scroll);
        Notifier.ensureChannels(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
        ComponentName cn = listener();
        if (nm().isNotificationListenerAccessGranted(cn)) {
            NotificationListenerService.requestRebind(cn); // 若服務被殺，順便叫醒
        }
    }

    private void render() {
        list.removeAllViews();
        String ig = Ig.installedPackage(this);

        header("① 讓這個 App 能運作");
        row("通知存取權（必要）",
                nm().isNotificationListenerAccessGranted(listener()),
                "去開啟", this::openListenerSettings,
                "找不到或無法開啟？Android 13 以上的側載 App 要先到「應用程式資訊 → 右上角 ⋮ → 允許受限設定」。");

        boolean canPost = nm().areNotificationsEnabled();
        row("允許本 App 發通知", canPost, "允許", () -> {
            if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(
                    Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
            } else {
                openAppNotificationSettings(getPackageName());
            }
        }, null);

        if (Build.VERSION.SDK_INT >= 34) {
            row("來電可全螢幕顯示", nm().canUseFullScreenIntent(), "允許", () ->
                    tryStart(new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                            Uri.parse("package:" + getPackageName()))), null);
        }

        PowerManager pm = getSystemService(PowerManager.class);
        row("本 App 不被省電關掉", pm.isIgnoringBatteryOptimizations(getPackageName()), "設定", () ->
                tryStart(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        Uri.parse("package:" + getPackageName()))), null);

        header("② 修好 IG 本身（收不到的主因）");
        if (ig == null) {
            note("⚠️ 沒有偵測到 Instagram。");
        } else {
            row("IG 的通知設定", null, "打開", () -> openAppNotificationSettings(ig),
                    "確認通知總開關打開，「私人訊息」「通話」等類別都開啟，並設為「彈出式／顯示在螢幕上」。");
            row("IG 的電池設定", null, "打開", () ->
                            tryStart(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.parse("package:" + ig))),
                    "電池 → 選「不受限制」。並關閉「暫停未使用的應用程式活動／移除權限」。");
            row("IG 背景數據", null, "打開", () ->
                            tryStart(new Intent(Settings.ACTION_IGNORE_BACKGROUND_DATA_RESTRICTIONS_SETTINGS,
                                    Uri.parse("package:" + ig))),
                    "打開「背景數據」與「不受數據節省模式限制」。");
            row("電池最佳化清單", null, "打開", () ->
                            tryStart(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)),
                    "切到「所有應用程式」，把 Instagram 和「IG 通知守門員」設成「不要最佳化」。");
            row("IG App 內設定", null, "開 IG", () -> {
                        Intent launch = getPackageManager().getLaunchIntentForPackage(ig);
                        if (launch != null) startActivity(launch);
                    },
                    "IG → 個人檔案 → ☰ → 通知 → 確認沒有開「全部暫停」，訊息與通話都設為開啟。");
        }
        note(brandTip());

        header("③ 強制效果");
        CheckBox always = new CheckBox(this);
        always.setText("每則 IG 通知都補發（關掉 = 只在 IG 原通知不會跳出時才補發，避免重複）");
        always.setChecked(Prefs.alwaysRepost(this));
        always.setOnCheckedChangeListener((b, v) -> Prefs.setAlwaysRepost(this, v));
        list.addView(always);

        row("勿擾模式也要響", null, "設定", () -> openChannelSettings(Notifier.CH_CALL),
                "在「IG 來電」頻道打開「覆寫勿擾」；訊息頻道也可以照做。");

        LinearLayout tests = hbox();
        tests.addView(smallButton("測試訊息", () -> {
            Notifier.postMessage(this, "igguard-test", "測試帳號", "這是一則測試訊息 👋",
                    null, null, 0);
            if (!nm().areNotificationsEnabled()) toast("請先允許本 App 發通知");
        }));
        tests.addView(smallButton("測試來電（10 秒）", () -> {
            toast("10 秒後響鈴，可以先關螢幕");
            list.postDelayed(() -> Notifier.postCall(this, "igguard-test-call", "測試帳號",
                    null, null), 10_000);
        }));
        list.addView(tests);

        header("④ 狀態");
        note("上次收到 IG 通知：" + ago(Prefs.lastSeen(this))
                + "\n上次強制補發：" + ago(Prefs.lastBoost(this))
                + "\n累計補發：" + Prefs.boostCount(this) + " 次"
                + "\n\n如果「上次收到 IG 通知」一直沒更新，代表 IG 根本沒收到推播，"
                + "問題在第 ② 步（IG 被系統限制），請用附帶的 ADB 腳本處理。");
    }

    // ---------- 各品牌額外設定 ----------

    private String brandTip() {
        String m = Build.MANUFACTURER.toLowerCase(Locale.ROOT);
        String tip;
        if (m.contains("samsung")) {
            tip = "三星：設定 → 電池 → 背景使用限制 → 把 Instagram 從「休眠／深度休眠」移除，"
                    + "加入「永不休眠的應用程式」。本 App 也一樣。";
        } else if (m.contains("xiaomi") || m.contains("redmi") || m.contains("poco")) {
            tip = "小米／紅米：設定 → 應用程式 → Instagram → 打開「自動啟動」，"
                    + "省電策略選「無限制」。多工畫面長按 IG 卡片 → 鎖定。";
        } else if (m.contains("oppo") || m.contains("realme") || m.contains("oneplus")) {
            tip = "OPPO／realme／OnePlus：應用程式資訊 → 電池使用 → 打開「允許背景活動」"
                    + "「允許自動啟動」。多工畫面把 IG 鎖定。";
        } else if (m.contains("vivo")) {
            tip = "vivo：設定 → 電池 → 背景耗電管理 → Instagram 選「允許背景高耗電」；"
                    + "i管家 → 應用程式管理 → 自啟動 → 打開 IG。";
        } else if (m.contains("asus")) {
            tip = "ASUS：手機管家 → 自動啟動管理員 → 允許 Instagram；電池 → 不最佳化。";
        } else if (m.contains("huawei") || m.contains("honor")) {
            tip = "華為／榮耀：設定 → 電池 → 應用程式啟動管理 → Instagram 改「手動管理」並全部打開。";
        } else {
            tip = "你的手機（" + Build.MANUFACTURER + "）：照上面把 IG 電池設為「不受限制」通常就夠了。";
        }
        return "📱 " + tip + "\n另外：不要用「清除全部」或清理 App 把 IG 殺掉，那會讓 IG 收不到推播直到你再打開它。";
    }

    // ---------- 開設定頁 ----------

    private void openListenerSettings() {
        Intent i;
        if (Build.VERSION.SDK_INT >= 30) {
            i = new Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                    .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                            listener().flattenToString());
            if (tryStart(i)) return;
        }
        tryStart(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
    }

    private void openAppNotificationSettings(String pkg) {
        Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, pkg);
        if (!tryStart(i)) {
            tryStart(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + pkg)));
        }
    }

    private void openChannelSettings(String channel) {
        Intent i = new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName())
                .putExtra(Settings.EXTRA_CHANNEL_ID, channel);
        if (!tryStart(i)) openAppNotificationSettings(getPackageName());
    }

    private boolean tryStart(Intent i) {
        try {
            startActivity(i);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    // ---------- UI 小工具 ----------

    private void header(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, dp(20), 0, dp(6));
        list.addView(t);
    }

    private void note(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        t.setTextColor(Color.DKGRAY);
        t.setPadding(0, dp(6), 0, dp(6));
        list.addView(t);
    }

    /** ok: true=✅ false=❌ null=不顯示狀態（只能手動確認的項目） */
    private void row(String label, Boolean ok, String btn, Runnable action, String hint) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, dp(6), 0, dp(6));

        LinearLayout line = hbox();
        TextView t = new TextView(this);
        String mark = ok == null ? "▫️ " : (ok ? "✅ " : "❌ ");
        t.setText(mark + label);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        t.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        line.addView(t);
        if (ok == null || !ok) line.addView(smallButton(btn, action));
        box.addView(line);

        if (hint != null) {
            TextView h = new TextView(this);
            h.setText(hint);
            h.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            h.setTextColor(Color.GRAY);
            box.addView(h);
        }
        list.addView(box);
    }

    private LinearLayout hbox() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(android.view.Gravity.CENTER_VERTICAL);
        return l;
    }

    private Button smallButton(String text, Runnable r) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setOnClickListener((View v) -> r.run());
        return b;
    }

    private String ago(long t) {
        if (t == 0) return "還沒有";
        return DateUtils.getRelativeTimeSpanString(t, System.currentTimeMillis(),
                DateUtils.MINUTE_IN_MILLIS).toString();
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private NotificationManager nm() {
        return getSystemService(NotificationManager.class);
    }

    private ComponentName listener() {
        return new ComponentName(this, IgListenerService.class);
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
