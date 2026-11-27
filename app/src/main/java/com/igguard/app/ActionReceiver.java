package com.igguard.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** 通知上的「靜音」按鈕。 */
public class ActionReceiver extends BroadcastReceiver {
    static final String ACTION_MUTE_CALL = "com.igguard.app.MUTE_CALL";
    static final String EXTRA_TAG = "tag";

    @Override
    public void onReceive(Context c, Intent i) {
        if (!ACTION_MUTE_CALL.equals(i.getAction())) return;
        String tag = i.getStringExtra(EXTRA_TAG);
        if (tag == null) return;
        Notifier.cancelCall(c, tag);
        CallAlertActivity.closeIfShowing(tag);
    }
}
