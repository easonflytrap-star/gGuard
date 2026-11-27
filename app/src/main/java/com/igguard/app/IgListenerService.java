package com.igguard.app;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.os.Build;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.util.Log;

import java.util.HashMap;
import java.util.Map;

/**
 * 核心服務：系統每有一則通知就會叫我們。
 * 只處理 IG 的通知；如果 IG 原本的通知不會跳出（被靜音、降級、被勿擾擋掉），
 * 就用我們自己的高優先頻道重新發一次。IG 來電則改成持續響鈴＋全螢幕。
 */
public class IgListenerService extends NotificationListenerService {
    private static final String TAG = "IgGuard";

    /** key -> 內容雜湊，避免 IG 更新同一則通知時重複響。 */
    private final Map<String, Integer> lastContent = new HashMap<>();

    @Override
    public void onListenerConnected() {
        Notifier.ensureChannels(this);
        // 連上時把「已經在通知欄」的 IG 通知記下來，不要重複提醒舊的
        try {
            StatusBarNotification[] active = getActiveNotifications();
            if (active != null) {
                for (StatusBarNotification sbn : active) {
                    if (!Ig.isIg(sbn.getPackageName())) continue;
                    Ig.Parsed p = Ig.Parsed.from(sbn);
                    if (p != null) lastContent.put(sbn.getKey(), p.hash);
                }
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "getActiveNotifications failed", e);
        }
    }

    @Override
    public void onListenerDisconnected() {
        // 被系統斷開時要求重新綁定，提高存活率
        requestRebind(new ComponentName(this, IgListenerService.class));
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn, RankingMap rankingMap) {
        if (!Ig.isIg(sbn.getPackageName())) return;

        Notification n = sbn.getNotification();
        if ((n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return; // 群組摘要不處理

        String key = sbn.getKey();
        int kind = Ig.callKind(n);

        if (kind == Ig.CALL_OTHER) {
            // 來電已變成「通話中」或結束 → 停止我們的響鈴
            stopCall(key);
            return;
        }
        if (kind == Ig.CALL_NONE && (n.flags & Notification.FLAG_ONGOING_EVENT) != 0) {
            return; // 上傳進度之類的常駐通知，不處理
        }

        Ig.Parsed p = Ig.Parsed.from(sbn);
        if (p == null) return;

        Integer prev = lastContent.get(key);
        if (prev != null && prev == p.hash) return; // 內容沒變，只是 IG 更新通知
        lastContent.put(key, p.hash);
        Prefs.markSeen(this);

        if (!Prefs.alwaysRepost(this) && originalWillAlert(key, rankingMap)) {
            return; // IG 自己的通知本來就會跳出，不用重複
        }

        if (kind == Ig.CALL_INCOMING) {
            PendingIntent open = n.fullScreenIntent != null ? n.fullScreenIntent : n.contentIntent;
            CharSequence caller = p.title != null ? p.title : p.text;
            Notifier.postCall(this, key, caller, open, n.actions);
        } else {
            Notifier.postMessage(this, key, p.title, p.text, n.contentIntent, n.actions, n.when);
        }
        Prefs.markBoost(this);
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        if (!Ig.isIg(sbn.getPackageName())) return;
        String key = sbn.getKey();
        lastContent.remove(key);
        // IG 那邊已讀 / 來電結束 → 我們補發的也一起收掉
        Notifier.cancelMessage(this, key);
        stopCall(key);
    }

    private void stopCall(String key) {
        Notifier.cancelCall(this, key);
        CallAlertActivity.closeIfShowing(key);
    }

    /** IG 原本那則通知會不會自己跳出＋發聲？ */
    private boolean originalWillAlert(String key, RankingMap map) {
        if (map == null) map = getCurrentRanking();
        if (map == null) return false;
        Ranking r = new Ranking();
        if (!map.getRanking(key, r)) return false;
        if (r.getImportance() < NotificationManager.IMPORTANCE_HIGH) return false; // 不會彈出
        if (!r.matchesInterruptionFilter()) return false;                         // 被勿擾擋掉
        if (Build.VERSION.SDK_INT >= 29 && r.isSuspended()) return false;          // App 被暫停
        return true;
    }
}
