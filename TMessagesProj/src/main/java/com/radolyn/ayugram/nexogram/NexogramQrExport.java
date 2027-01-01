package com.radolyn.ayugram.nexogram;

/** One deferred save/share for the exact QR pattern. A frame may arrive during a draw. */
public final class NexogramQrExport {
    private Object expected;
    private Runnable action;
    private boolean posted;

    public void await(Object pattern, Runnable export) {
        expected = pattern;
        action = export;
        posted = false;
    }

    /** Schedule outside draw only once, even when both layers of a transition are still drawing. */
    public boolean frame(Object pattern) {
        if (action == null || pattern != expected || posted) return false;
        posted = true;
        return true;
    }

    public Runnable take(Object current) {
        if (!posted || current != expected) return null;
        Runnable ready = action;
        cancel();
        return ready;
    }

    public boolean cancel() {
        boolean waiting = action != null;
        action = null;
        expected = null;
        posted = false;
        return waiting;
    }

    /** A rebuilt link and its bitmap arrive separately. Never pair a new URL with the previous code. */
    public static String readyLink(boolean free, String baseLink, String encodedBase,
                                   String freeLink, String encodedFree) {
        String active = free ? freeLink : baseLink;
        String encoded = free ? encodedFree : encodedBase;
        return active == null || active.isEmpty() || !active.equals(encoded) ? null : active;
    }

    public static float modelOpacity(boolean exporting, boolean hasFrame, float progress) {
        if (!hasFrame) return 0f;
        return exporting ? 1f : Math.max(0f, Math.min(1f, progress));
    }
}
