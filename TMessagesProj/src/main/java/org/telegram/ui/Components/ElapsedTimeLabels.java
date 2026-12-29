package org.telegram.ui.Components;

import android.graphics.Paint;
import android.text.format.DateUtils;

import com.radolyn.ayugram.nexogram.NexogramConfig;
import com.radolyn.ayugram.nexogram.NexogramElapsedTime;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;

/** Relative labels are confined to the open chat, profile and message menu. */
public final class ElapsedTimeLabels {
    private ElapsedTimeLabels() {}

    static String ago(int seconds) {
        if (seconds <= 0) return LocaleController.getString(R.string.NexogramJustNow);
        if (seconds < 60) return LocaleController.formatPluralString("NexogramSecondsAgo", seconds);
        return LocaleController.formatRelativeDate(seconds);
    }

    public static String status(int account, TLRPC.User user, boolean[] online, boolean[] shorter,
                                boolean[] relative, Paint paint, int width, Runnable refresh) {
        // Keep the original relative-only setting intact when the combined display is off.
        boolean enabled = NexogramConfig.isElapsedTimeEnabled();
        String status = LocaleController.formatUserStatus(account, user, online, shorter, enabled ? null : relative);
        if (!enabled) return status;
        int now = ConnectionsManager.getInstance(account).getCurrentTime();
        if (!NexogramElapsedTime.canShowLastSeen(user, online[0], now)) return status;

        int timestamp = user.status.expires;
        AndroidUtilities.cancelRunOnUIThread(refresh);
        AndroidUtilities.runOnUIThread(refresh, NexogramElapsedTime.nextUpdateSeconds(timestamp, now) * 1000L);
        String suffix = " (" + ago(now - timestamp) + ")";
        String full = status + suffix;
        if (paint == null || width > 0 && paint.measureText(full) <= width) return full;

        // A narrow header must still show both the clock and the age.
        long millis = timestamp * 1000L;
        LocaleController locale = LocaleController.getInstance();
        String clock = locale.getFormatterDay().format(millis);
        if (DateUtils.isToday(millis)) {
            String shortStatus = LocaleController.formatString(R.string.LastSeenFormatted, clock) + suffix;
            if (width > 0 && paint.measureText(shortStatus) <= width) return shortStatus;
        } else {
            clock = locale.getFormatterDayMonth().format(millis) + " " + clock;
        }
        if (shorter != null) shorter[0] = true;
        return clock + suffix;
    }
}
