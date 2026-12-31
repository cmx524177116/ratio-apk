package com.chen.ratiomonitor;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            SharedPreferences sp = context.getSharedPreferences("ratio_cfg", Context.MODE_PRIVATE);
            if (sp.getBoolean("monitor_enabled", false)) {
                MainActivity.scheduleAlarm(context, 30 * 1000L);
            }
        }
    }
}