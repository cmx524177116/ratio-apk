package com.chen.ratiomonitor;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Vibrator;

public class MonitorReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(final Context context, Intent intent) {
        final PendingResult pendingResult = goAsync();

        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    SharedPreferences sp = context.getSharedPreferences("ratio_cfg", Context.MODE_PRIVATE);
                    boolean enabled = sp.getBoolean("monitor_enabled", false);
                    if (enabled) {
                        MainActivity.QuoteData q = MainActivity.fetchQuotes();
                        double ratio = q.cyb / q.hl;
                        float low = sp.getFloat("low_thresh", 0.332f);
                        float high = sp.getFloat("high_thresh", 0.665f);

                        String prevState = sp.getString("last_state", "");
                        String curState = ratio <= low ? "LOW" : (ratio >= high ? "HIGH" : "MID");
                        long lastNotifyTime = sp.getLong("last_notify_time", 0L);
                        long now = System.currentTimeMillis();

                        boolean shouldNotify = false;
                        String msg = "";

                        if (ratio <= low) {
                            if (!"LOW".equals(prevState) || now - lastNotifyTime > 12 * 3600 * 1000L) {
                                shouldNotify = true;
                                msg = String.format("比值 %.4f ≤ 低阈值 %s，建议买/持 创业板ETF(159915)", ratio, low);
                            }
                        } else if (ratio >= high) {
                            if (!"HIGH".equals(prevState) || now - lastNotifyTime > 12 * 3600 * 1000L) {
                                shouldNotify = true;
                                msg = String.format("比值 %.4f ≥ 高阈值 %s，建议买/持 红利低波100ETF(515100)", ratio, high);
                            }
                        }

                        SharedPreferences.Editor ed = sp.edit();
                        ed.putFloat("last_ratio", (float) ratio);
                        ed.putString("last_state", curState);
                        ed.putString("last_check_time", q.timeStr);
                        if (shouldNotify) {
                            ed.putLong("last_notify_time", now);
                            sendNotification(context, "比值轮动触发信号", msg);
                        }
                        ed.apply();
                    }
                } catch (Exception ignored) {
                } finally {
                    SharedPreferences sp2 = context.getSharedPreferences("ratio_cfg", Context.MODE_PRIVATE);
                    if (sp2.getBoolean("monitor_enabled", false)) {
                        MainActivity.scheduleAlarm(context, 30 * 60 * 1000L);
                    }
                    pendingResult.finish();
                }
            }
        }).start();
    }

    public static void sendNotification(Context context, String title, String content) {
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        String channelId = "ratio_channel";

        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(
                    channelId, "比值阈值提醒", NotificationManager.IMPORTANCE_HIGH
            );
            nm.createNotificationChannel(ch);
        }

        Intent openIntent = new Intent(context, MainActivity.class);
        int piFlags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) piFlags |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent pi = PendingIntent.getActivity(context, 0, openIntent, piFlags);

        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= 26) {
            builder = new Notification.Builder(context, channelId);
        } else {
            builder = new Notification.Builder(context);
        }

        builder.setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setContentText(content)
                .setStyle(new Notification.BigTextStyle().bigText(content))
                .setAutoCancel(true)
                .setContentIntent(pi);

        nm.notify(2001, builder.build());

        try {
            Vibrator v = (Vibrator) context.getSystemService(Context.VIBRATOR_SERVICE);
            if (v != null) v.vibrate(400);
        } catch (Exception ignored) {
        }
    }
}