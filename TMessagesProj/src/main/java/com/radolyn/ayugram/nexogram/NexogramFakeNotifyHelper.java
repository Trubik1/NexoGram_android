package com.radolyn.ayugram.nexogram;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;

public class NexogramFakeNotifyHelper {
    private static volatile boolean pollerStarted = false;

    public static void scheduleLocalNotification(
            Context ctx,
            long id,
            String senderName,
            String text,
            String avatarB64,
            long triggerAtUnix
    ) {
        Context app = ctx.getApplicationContext();
        SharedPreferences sp = app.getSharedPreferences("nexogram_fake_store", Context.MODE_PRIVATE);
        sp.edit()
                .putString("name_" + id, senderName)
                .putString("text_" + id, text)
                .putString("avatar_" + id, avatarB64 == null ? "" : avatarB64)
                .apply();

        Intent intent = new Intent(app, NexogramFakeNotifyReceiver.class);
        intent.putExtra("id", id);
        intent.putExtra("sender_name", senderName);
        intent.putExtra("text", text);

        int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
        PendingIntent pi = PendingIntent.getBroadcast(app, (int) (id & 0x7fffffff), intent, flags);

        long triggerMs = Math.max(System.currentTimeMillis() + 1200L, triggerAtUnix * 1000L);
        AlarmManager am = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi);
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi);
            } else {
                am.setExact(AlarmManager.RTC_WAKEUP, triggerMs, pi);
            }
        } catch (SecurityException se) {
            am.set(AlarmManager.RTC_WAKEUP, triggerMs, pi);
        }
    }

    public static void startServerPoller(Context ctx) {
        if (pollerStarted) return;
        pollerStarted = true;
        Context app = ctx.getApplicationContext();
        new Thread(() -> {
            while (true) {
                try {
                    NexogramCloudClient client = NexogramCloudClient.getInstance(app);
                    if (client.isConfigured()) {
                        JSONArray items = client.listFakeNotifications();
                        long now = System.currentTimeMillis() / 1000L;
                        for (int i = 0; i < items.length(); i++) {
                            JSONObject n = items.getJSONObject(i);
                            long id = n.optLong("id", 0L);
                            long trig = n.optLong("trigger_at_unix", 0L);
                            boolean firedAndroid = n.optBoolean("fired_android", false);
                            if (id > 0 && !firedAndroid && trig <= now + 5) {
                                String name = n.optString("sender_name", "");
                                String text = n.optString("text", "");
                                String ava = n.optString("avatar_base64", "");
                                scheduleLocalNotification(app, id, name, text, ava, now + 1);
                                client.ackFakeNotification(id, "android");
                            }
                        }
                    }
                    Thread.sleep(10000);
                } catch (Exception e) {
                    FileLog.e(e);
                    try { Thread.sleep(15000); } catch (InterruptedException ignored) {}
                }
            }
        }).start();
    }
}
