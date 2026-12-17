package com.radolyn.ayugram.nexogram;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.os.Build;
import android.text.TextUtils;
import android.util.Base64;

import androidx.core.app.NotificationCompat;

import org.telegram.messenger.R;
import org.telegram.ui.LaunchActivity;

public class NexogramFakeNotifyReceiver extends BroadcastReceiver {
    public static final String CHANNEL_ID = "nexogram_fake_msgs";

    @Override
    public void onReceive(Context context, Intent intent) {
        long id = intent.getLongExtra("id", System.currentTimeMillis());
        SharedPreferences sp = context.getSharedPreferences("nexogram_fake_store", Context.MODE_PRIVATE);
        String senderName = sp.getString("name_" + id, intent.getStringExtra("sender_name"));
        String text = sp.getString("text_" + id, intent.getStringExtra("text"));
        String avatarB64 = sp.getString("avatar_" + id, "");

        if (TextUtils.isEmpty(senderName)) senderName = "Telegram";
        if (TextUtils.isEmpty(text)) text = "Новое сообщение";

        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID,
                    "Сообщения",
                    NotificationManager.IMPORTANCE_HIGH
            );
            ch.enableVibration(true);
            nm.createNotificationChannel(ch);
        }

        Bitmap avatar = decodeCircleBitmap(avatarB64);

        Intent openIntent = new Intent(context, LaunchActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int piFlags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
        PendingIntent pi = PendingIntent.getActivity(context, (int) (id & 0x7fffffff), openIntent, piFlags);

        NotificationCompat.Builder b = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.notification)
                .setContentTitle(senderName)
                .setContentText(text)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(text))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setAutoCancel(true)
                .setContentIntent(pi);

        if (avatar != null) {
            b.setLargeIcon(avatar);
        }

        nm.notify((int) (id & 0x7fffffff), b.build());

        sp.edit().remove("name_" + id).remove("text_" + id).remove("avatar_" + id).apply();
    }

    private static Bitmap decodeCircleBitmap(String dataUrl) {
        if (TextUtils.isEmpty(dataUrl)) return null;
        try {
            int comma = dataUrl.indexOf(',');
            String b64 = comma != -1 ? dataUrl.substring(comma + 1) : dataUrl;
            byte[] bytes = Base64.decode(b64, Base64.DEFAULT);
            Bitmap src = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
            if (src == null) return null;
            int size = Math.min(src.getWidth(), src.getHeight());
            Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(out);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            c.drawCircle(size / 2f, size / 2f, size / 2f, p);
            p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN));
            int x = (src.getWidth() - size) / 2;
            int y = (src.getHeight() - size) / 2;
            c.drawBitmap(src, new Rect(x, y, x + size, y + size), new Rect(0, 0, size, size), p);
            return out;
        } catch (Exception ignored) {
            return null;
        }
    }
}
