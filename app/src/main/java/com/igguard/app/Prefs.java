package com.igguard.app;

import android.content.Context;
import android.content.SharedPreferences;

/** 簡單的設定與統計。 */
final class Prefs {
    private static final String FILE = "igguard";
    private static final String K_ALWAYS = "always_repost";
    private static final String K_LAST_SEEN = "last_seen";
    private static final String K_LAST_BOOST = "last_boost";
    private static final String K_BOOST_COUNT = "boost_count";

    private Prefs() {}

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    /** true = 每則 IG 通知都補發（可能重複）；false = 只有 IG 原通知不會跳出時才補發。 */
    static boolean alwaysRepost(Context c) {
        return sp(c).getBoolean(K_ALWAYS, false);
    }

    static void setAlwaysRepost(Context c, boolean v) {
        sp(c).edit().putBoolean(K_ALWAYS, v).apply();
    }

    static void markSeen(Context c) {
        sp(c).edit().putLong(K_LAST_SEEN, System.currentTimeMillis()).apply();
    }

    static long lastSeen(Context c) {
        return sp(c).getLong(K_LAST_SEEN, 0);
    }

    static void markBoost(Context c) {
        SharedPreferences s = sp(c);
        s.edit()
                .putLong(K_LAST_BOOST, System.currentTimeMillis())
                .putInt(K_BOOST_COUNT, s.getInt(K_BOOST_COUNT, 0) + 1)
                .apply();
    }

    static long lastBoost(Context c) {
        return sp(c).getLong(K_LAST_BOOST, 0);
    }

    static int boostCount(Context c) {
        return sp(c).getInt(K_BOOST_COUNT, 0);
    }
}
