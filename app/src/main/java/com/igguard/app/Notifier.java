package com.igguard.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.net.Uri;
import android.util.Log;

/** 負責建立頻道、發出「強制跳出」的通知。 */
final class Notifier {
    static final String CH_MSG = "ig_msg_v1";
    static final String CH_CALL = "ig_call_v1";

    private static final int ID_MSG = 1;
    private static final int ID_CALL = 2;
    private static final String TAG = "IgGuard";

    private Notifier() {}

    static void ensureChannels(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);

        if (nm.getNotificationChannel(CH_MSG) == null) {
            NotificationChannel msg = new NotificationChannel(
                    CH_MSG, "IG 訊息（強制跳出）", NotificationManager.IMPORTANCE_HIGH);
            msg.setDescription("IG 的通知被靜音或降級時，由這裡重新跳出並發出聲音");
            msg.enableVibration(true);
            msg.setVibrationPattern(new long[]{0, 250, 150, 250});
            msg.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);
            msg.setBypassDnd(true); // 需要使用者在頻道設定裡打開「覆寫勿擾」才會生效
            nm.createNotificationChannel(msg);
        }

        if (nm.getNotificationChannel(CH_CALL) == null) {
            NotificationChannel call = new NotificationChannel(
                    CH_CALL, "IG 來電（強制響鈴）", NotificationManager.IMPORTANCE_HIGH);
            call.setDescription("IG 語音／視訊來電時，用手機鈴聲持續響鈴並全螢幕顯示");
            Uri ring = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE);
            AudioAttributes aa = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build();
            call.setSound(ring, aa);
            call.enableVibration(true);
            call.setVibrationPattern(new long[]{0, 800, 600, 800, 600, 800});
            call.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
            call.setBypassDnd(true);
            nm.createNotificationChannel(call);
        }
    }

    /** 補發一則 IG 訊息通知。open 與 actions 直接沿用 IG 原本的，點下去會進到對應聊天室。 */
    static void postMessage(Context c, String tag, CharSequence title, CharSequence text,
                            PendingIntent open, Notification.Action[] actions, long when) {
        ensureChannels(c);
        NotificationManager nm = c.getSystemService(NotificationManager.class);

        Notification.Builder b = new Notification.Builder(c, CH_MSG)
                .setSmallIcon(android.R.drawable.stat_notify_chat)
                .setContentTitle(title != null ? title : "Instagram")
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setSubText("Instagram")
                .setCategory(Notification.CATEGORY_MESSAGE)
                .setAutoCancel(true)
                .setShowWhen(true)
                .setWhen(when > 0 ? when : System.currentTimeMillis());
        if (open != null) b.setContentIntent(open);

        try {
            if (actions != null) {
                for (Notification.Action a : actions) b.addAction(a); // 保留「回覆」等按鈕
            }
            nm.notify(tag, ID_MSG, b.build());
        } catch (RuntimeException e) {
            // 少數機型不接受別的 App 的按鈕，改成不帶按鈕再發一次
            Log.w(TAG, "post with actions failed, retry without", e);
            b.setActions();
            nm.notify(tag, ID_MSG, b.build());
        }
    }

    /**
     * 發出來電提醒：持續響鈴＋全螢幕畫面。
     * open = 打開 IG 來電畫面的 intent（可為 null，會改成直接開 IG）。
     */
    static void postCall(Context c, String tag, CharSequence caller, PendingIntent open,
                         Notification.Action[] igActions) {
        ensureChannels(c);
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        CharSequence who = caller != null ? caller : "有人";

        Intent full = new Intent(c, CallAlertActivity.class)
                .putExtra(CallAlertActivity.EXTRA_CALLER, who)
                .putExtra(CallAlertActivity.EXTRA_TAG, tag)
                .putExtra(CallAlertActivity.EXTRA_OPEN, open)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_USER_ACTION);
        PendingIntent fullPi = PendingIntent.getActivity(c, tag.hashCode(), full,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        Intent mute = new Intent(c, ActionReceiver.class)
                .setAction(ActionReceiver.ACTION_MUTE_CALL)
                .putExtra(ActionReceiver.EXTRA_TAG, tag);
        PendingIntent mutePi = PendingIntent.getBroadcast(c, tag.hashCode(), mute,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        Notification.Builder b = new Notification.Builder(c, CH_CALL)
                .setSmallIcon(android.R.drawable.stat_sys_phone_call)
                .setContentTitle("IG 來電")
                .setContentText(who + " 正在打給你")
                .setCategory(Notification.CATEGORY_CALL)
                .setOngoing(true)
                .setFullScreenIntent(fullPi, true)
                .setContentIntent(open != null ? open : fullPi)
                .setTimeoutAfter(60_000); // 最多響 60 秒

        int count = 0;
        if (igActions != null) {
            for (Notification.Action a : igActions) { // IG 自己的「接聽／拒接」
                if (count >= 2) break;
                b.addAction(a);
                count++;
            }
        }
        b.addAction(new Notification.Action.Builder(null, "靜音", mutePi).build());

        Notification n;
        try {
            n = b.build();
        } catch (RuntimeException e) {
            Log.w(TAG, "build call with IG actions failed", e);
            b.setActions(new Notification.Action.Builder(null, "靜音", mutePi).build());
            n = b.build();
        }
        n.flags |= Notification.FLAG_INSISTENT; // 鈴聲一直重複直到被取消
        nm.notify(tag, ID_CALL, n);
    }

    static void cancelMessage(Context c, String tag) {
        c.getSystemService(NotificationManager.class).cancel(tag, ID_MSG);
    }

    static void cancelCall(Context c, String tag) {
        c.getSystemService(NotificationManager.class).cancel(tag, ID_CALL);
    }
}
