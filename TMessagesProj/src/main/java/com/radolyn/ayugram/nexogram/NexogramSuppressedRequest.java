package com.radolyn.ayugram.nexogram;

import org.telegram.tgnet.RequestDelegate;
import org.telegram.tgnet.RequestDelegateTimestamp;
import org.telegram.tgnet.TLRPC;

/** Local completion only. An unsent read has no server pts and must never look successful. */
public final class NexogramSuppressedRequest {
    private NexogramSuppressedRequest() {}

    public static void complete(RequestDelegate delegate, RequestDelegateTimestamp timed) {
        if (delegate == null && timed == null) return;
        TLRPC.TL_error error = new TLRPC.TL_error();
        error.code = -2000; // Telegram's local cancellation code
        error.text = "NEXOGRAM_SUPPRESSED";
        if (delegate != null) {
            delegate.run(null, error);
        } else {
            timed.run(null, error, 0);
        }
    }
}
