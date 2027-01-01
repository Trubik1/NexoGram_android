package com.radolyn.ayugram.nexogram;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;

import java.util.Calendar;
import java.util.HashMap;
import java.util.Map;

/**
 * Per-chat accidental-send protection (#1361): locks sending/forwarding into chosen chats
 * forever, for a timer (1h / 3h / until 08:00), or during global quiet hours.
 */
public final class NexogramChatWriteLock {

    private static final String PREFS = "nexogram_write_lock";
    private static volatile Map<Long, Long> cache;
    private static final NexogramWriteLockPolicy.Approval approval = new NexogramWriteLockPolicy.Approval();

    private NexogramChatWriteLock() {}

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static synchronized Map<Long, Long> map() {
        if (cache != null) return cache;
        Map<Long, Long> out = new HashMap<>();
        try {
            String raw = prefs().getString("locks", "");
            if (raw != null && !raw.isEmpty()) {
                for (String entry : raw.split(",")) {
                    int sep = entry.indexOf(':');
                    if (sep <= 0) continue;
                    try {
                        long id = Long.parseLong(entry.substring(0, sep).trim());
                        long until = Long.parseLong(entry.substring(sep + 1).trim());
                        if (id != 0L && until != 0L) out.put(id, until);
                    } catch (NumberFormatException ignored) {}
                }
            }
        } catch (Throwable ignored) {}
        cache = out;
        return out;
    }

    private static synchronized void save() {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<Long, Long> e : map().entrySet()) {
            if (sb.length() > 0) sb.append(',');
            sb.append(e.getKey()).append(':').append(e.getValue());
        }
        prefs().edit().putString("locks", sb.toString()).apply();
    }

    public static boolean isQuietHoursEnabled() {
        return prefs().getBoolean("quiet_enabled", false);
    }

    public static void setQuietHoursEnabled(boolean enabled) {
        prefs().edit().putBoolean("quiet_enabled", enabled).apply();
    }

    public static int getQuietStartHour() {
        return prefs().getInt("quiet_start", 23);
    }

    public static int getQuietEndHour() {
        return prefs().getInt("quiet_end", 8);
    }

    public static void setQuietHours(int startHour, int endHour) {
        prefs().edit()
                .putInt("quiet_start", ((startHour % 24) + 24) % 24)
                .putInt("quiet_end", ((endHour % 24) + 24) % 24)
                .apply();
    }

    public static synchronized long getLockedUntil(long dialogId) {
        if (dialogId == 0L) return 0L;
        Long val = map().get(dialogId);
        return val == null ? 0L : val;
    }

    public static synchronized int getLockedCount() {
        long now = System.currentTimeMillis();
        int count = 0;
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        boolean quiet = NexogramWriteLockPolicy.isInQuietHours(isQuietHoursEnabled(), getQuietStartHour(), getQuietEndHour(), hour);
        for (long until : map().values()) {
            if (NexogramWriteLockPolicy.isLocked(until, now)
                    || (quiet && until == NexogramWriteLockPolicy.LOCK_QUIET_ONLY)) count++;
        }
        return count;
    }

    public static synchronized void unlockAll() {
        if (!map().isEmpty()) {
            map().clear();
            save();
        }
    }

    public static String quietHoursSummary() {
        int count = getLockedCount();
        String hours = isQuietHoursEnabled()
                ? String.format(java.util.Locale.US, "%02d:00–%02d:00", getQuietStartHour(), getQuietEndHour())
                : "Выкл";
        return hours + " · чатов: " + count;
    }

    public static boolean isChatLockedNow(long dialogId) {
        if (dialogId == 0L) return false;
        long now = System.currentTimeMillis();
        if (approval.allows(dialogId)) {
            return false;
        }
        long until = getLockedUntil(dialogId);
        if (until > 0L && now >= until) {
            unlock(dialogId);
            return false;
        }
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        return NexogramWriteLockPolicy.isLockedNow(
                until, now, isQuietHoursEnabled(), getQuietStartHour(), getQuietEndHour(), hour);
    }

    public static synchronized void lockUntil(long dialogId, long untilMs) {
        if (dialogId == 0L) return;
        map().put(dialogId, untilMs);
        save();
    }

    public static synchronized void unlock(long dialogId) {
        if (dialogId == 0L) return;
        if (map().remove(dialogId) != null) save();
    }

    public static String menuLabel(long dialogId) {
        if (getLockedUntil(dialogId) == NexogramWriteLockPolicy.LOCK_QUIET_ONLY) {
            return isChatLockedNow(dialogId) ? "Замок · тихие часы" : "Замок · по расписанию";
        }
        if (isChatLockedNow(dialogId)) {
            long until = getLockedUntil(dialogId);
            return "Замок отправки: Вкл (" + NexogramWriteLockPolicy.formatRemaining(until, System.currentTimeMillis()) + ")";
        }
        return "Замок отправки: Выкл";
    }

    private static boolean isContextAlive(Context ctx) {
        if (ctx == null) return false;
        Activity activity = AndroidUtilities.findActivity(ctx);
        return activity == null || (!activity.isFinishing() && !activity.isDestroyed());
    }

    public static void showConfigDialog(Context ctx, long dialogId, String chatTitle, Runnable onChanged) {
        if (!isContextAlive(ctx) || dialogId == 0L) return;
        long now = System.currentTimeMillis();
        boolean locked = isChatLockedNow(dialogId);
        final int accent = NexogramConfig.getDesign().color(NexogramDesign.Slot.ACCENT,
                Theme.getColor(Theme.key_featuredStickers_addButton));
        final int textPri = Theme.getColor(Theme.key_dialogTextBlack);
        final int cardBg = Theme.getColor(Theme.key_windowBackgroundGray);

        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(AndroidUtilities.dp(18), AndroidUtilities.dp(8), AndroidUtilities.dp(18), AndroidUtilities.dp(4));

        TextView desc = new TextView(ctx);
        desc.setTextSize(13.5f);
        desc.setTextColor(Theme.getColor(Theme.key_dialogTextGray3));
        desc.setText(locked
                ? "Отправка и пересылка в «" + chatTitle + "» заблокированы (" + NexogramWriteLockPolicy.formatRemaining(getLockedUntil(dialogId), now) + ")."
                : "Защитите «" + chatTitle + "» от случайной отправки сообщений и пересылки.");
        desc.setPadding(0, 0, 0, AndroidUtilities.dp(12));
        root.addView(desc);

        String[] labels = {"На 1 час", "На 3 часа", "До 08:00 утра", "Только в тихие часы", "Навсегда (до ручного снятия)"};
        long[] targets = {
                now + 3_600_000L,
                now + 3 * 3_600_000L,
                NexogramWriteLockPolicy.untilNextMorningMs(now, 8),
                NexogramWriteLockPolicy.LOCK_QUIET_ONLY,
                NexogramWriteLockPolicy.LOCK_FOREVER
        };

        final AlertDialog[] dlg = new AlertDialog[1];
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            TextView row = new TextView(ctx);
            row.setText(labels[i]);
            row.setTextSize(14.5f);
            row.setTypeface(AndroidUtilities.bold());
            row.setTextColor(textPri);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12), AndroidUtilities.dp(14), AndroidUtilities.dp(12));
            NexogramM3Ui.applyLiquidGlassCard(row, cardBg, ColorUtils.setAlphaComponent(accent, 42), 14);
            row.setOnClickListener(v -> {
                lockUntil(dialogId, targets[idx]);
                Toast.makeText(ctx, "Замок включён: " + labels[idx], Toast.LENGTH_SHORT).show();
                if (onChanged != null) onChanged.run();
                if (dlg[0] != null) dlg[0].dismiss();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.bottomMargin = AndroidUtilities.dp(8);
            root.addView(row, lp);
        }

        AlertDialog.Builder b = new AlertDialog.Builder(ctx)
                .setTitle("Замок отправки")
                .setView(root)
                .setNegativeButton("Закрыть", null);
        if (locked || getLockedUntil(dialogId) == NexogramWriteLockPolicy.LOCK_QUIET_ONLY) {
            b.setPositiveButton("Снять замок", (d, w) -> {
                unlock(dialogId);
                Toast.makeText(ctx, "Замок снят", Toast.LENGTH_SHORT).show();
                if (onChanged != null) onChanged.run();
            });
        }
        dlg[0] = b.show();
    }

    /** Returns true if send should be blocked (and shows an unlock confirmation dialog). */
    public static boolean checkAndBlock(Context ctx, long dialogId, Runnable retrySend) {
        if (!isChatLockedNow(dialogId)) return false;
        if (isContextAlive(ctx)) {
            String rem = NexogramWriteLockPolicy.formatRemaining(getLockedUntil(dialogId), System.currentTimeMillis());
            new AlertDialog.Builder(ctx)
                    .setTitle("Чат под замком")
                    .setMessage("В этом чате включён замок отправки (" + rem + "). Всё равно отправить?")
                    .setPositiveButton("Отправить один раз", (d, w) -> {
                        if (retrySend != null) approval.run(dialogId, retrySend);
                    })
                    .setNeutralButton("Снять и отправить", (d, w) -> {
                        unlock(dialogId);
                        Toast.makeText(ctx, "Замок снят", Toast.LENGTH_SHORT).show();
                        if (retrySend != null) retrySend.run();
                    })
                    .setNegativeButton("Отмена", null)
                    .show();
        }
        return true;
    }
}
