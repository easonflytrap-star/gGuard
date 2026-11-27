package com.igguard.app;

import android.app.Notification;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Parcelable;
import android.service.notification.StatusBarNotification;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

/** 判斷、解析 IG 通知的工具。 */
final class Ig {
    static final String PKG_MAIN = "com.instagram.android";
    static final String PKG_LITE = "com.instagram.lite";
    static final Set<String> PACKAGES = new HashSet<>(Arrays.asList(PKG_MAIN, PKG_LITE));

    static final int CALL_NONE = 0;      // 一般通知（訊息、按讚、留言…）
    static final int CALL_INCOMING = 1;  // 來電中（要響鈴）
    static final int CALL_OTHER = 2;     // 通話中 / 已結束等（不要響）

    private Ig() {}

    static boolean isIg(String pkg) {
        return PACKAGES.contains(pkg);
    }

    /** 回傳手機上裝的 IG 套件名稱（優先正式版），沒裝就回傳 null。 */
    static String installedPackage(Context c) {
        for (String p : new String[]{PKG_MAIN, PKG_LITE}) {
            try {
                c.getPackageManager().getPackageInfo(p, 0);
                return p;
            } catch (PackageManager.NameNotFoundException ignored) {
            }
        }
        return null;
    }

    static int callKind(Notification n) {
        Bundle ex = n.extras;
        String tpl = ex == null ? null : ex.getString(Notification.EXTRA_TEMPLATE);
        if (tpl != null && tpl.endsWith("$CallStyle")) {
            // android.callType: 1 = 來電, 2 = 通話中, 3 = 過濾
            return ex.getInt("android.callType", 0) == 1 ? CALL_INCOMING : CALL_OTHER;
        }
        // 舊式寫法：來電通知通常帶全螢幕 intent
        if (n.fullScreenIntent != null) return CALL_INCOMING;
        if (Notification.CATEGORY_CALL.equals(n.category)) return CALL_OTHER;
        return CALL_NONE;
    }

    /** 從通知裡拿出標題與內容。 */
    static final class Parsed {
        final CharSequence title;
        final CharSequence text;
        final int hash;

        private Parsed(CharSequence title, CharSequence text, long msgTime, int kind) {
            this.title = title;
            this.text = text;
            this.hash = Objects.hash(String.valueOf(title), String.valueOf(text), msgTime, kind);
        }

        static Parsed from(StatusBarNotification sbn) {
            Notification n = sbn.getNotification();
            Bundle ex = n.extras;
            if (ex == null) return null;

            CharSequence convo = ex.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE);
            CharSequence title = convo != null ? convo : ex.getCharSequence(Notification.EXTRA_TITLE);

            CharSequence text = null;
            long msgTime = 0;

            // MessagingStyle（私訊）：取最後一則訊息
            Parcelable[] msgs = ex.getParcelableArray(Notification.EXTRA_MESSAGES);
            if (msgs != null && msgs.length > 0 && msgs[msgs.length - 1] instanceof Bundle) {
                Bundle last = (Bundle) msgs[msgs.length - 1];
                CharSequence body = last.getCharSequence("text");
                CharSequence sender = last.getCharSequence("sender");
                msgTime = last.getLong("time", 0);
                if (body != null) {
                    text = (convo != null && sender != null) ? sender + "：" + body : body;
                }
            }
            if (text == null) text = ex.getCharSequence(Notification.EXTRA_BIG_TEXT);
            if (text == null) text = ex.getCharSequence(Notification.EXTRA_TEXT);
            if (text == null) {
                CharSequence[] lines = ex.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);
                if (lines != null && lines.length > 0) text = lines[lines.length - 1];
            }

            if (title == null && text == null) return null;
            return new Parsed(title, text, msgTime, callKind(n));
        }
    }
}
