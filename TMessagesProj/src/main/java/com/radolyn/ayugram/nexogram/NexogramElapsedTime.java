package com.radolyn.ayugram.nexogram;

import org.telegram.tgnet.TLRPC;
import org.telegram.tlgen.TLGen_User;
import org.telegram.tlgen.TLGen_UserStatus_userStatusOffline;
import org.telegram.tlgen.TLGen_UserStatus_userStatusOnline;
import org.telegram.tlgen.TLGen_User_userEmpty;

/** Telegram dates and the per-account clock are both Unix seconds. */
public final class NexogramElapsedTime {
    private NexogramElapsedTime() {}

    public static boolean canShowLastSeen(TLGen_User user, boolean online, int now) {
        if (online || user == null || user.bot || user.deleted || user instanceof TLGen_User_userEmpty) {
            return false;
        }
        // Approximate privacy statuses have no timestamp, even if a cached expires field is populated.
        return (user.status instanceof TLGen_UserStatus_userStatusOffline || user.status instanceof TLGen_UserStatus_userStatusOnline)
                && user.status.expires > 0 && user.status.expires <= now;
    }

    public static boolean canShowSent(TLRPC.Message message, int now, boolean sent, boolean scheduled) {
        return sent && !scheduled && message != null && message.date > 0 && message.date <= now
                && !(message instanceof TLRPC.TL_messageEmpty) && !(message instanceof TLRPC.TL_messageService);
    }

    public static int nextUpdateSeconds(int timestamp, int now) {
        if (timestamp <= 0 || timestamp > now) return 0;
        int age = now - timestamp;
        int unit = age < 60 ? 1 : age < 3600 ? 60 : 3600;
        return unit - age % unit;
    }
}
