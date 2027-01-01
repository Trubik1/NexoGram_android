package com.radolyn.ayugram.nexogram;

/**
 * One redirect budget per user navigation, including script-driven page loads.
 * Page finishes and changes of domain must not grant an automatic redirect a new budget.
 */
final class NexogramPreviewNavigation {
    static final int MAX_REDIRECTS = 10;
    private int redirects;
    private boolean expectingStart = true;
    private boolean stopped;
    private String current;

    NexogramPreviewNavigation(String url) {
        current = url;
    }

    String current() { return current; }

    void userNavigation() {
        redirects = 0;
        expectingStart = true;
        stopped = false;
    }

    /** Only main-frame requests enter this method. A redirect may retain the original gesture. */
    boolean request(boolean hasGesture, boolean redirect) {
        if (hasGesture && !redirect) {
            userNavigation();
        } else if (stopped || ++redirects > MAX_REDIRECTS) {
            return false;
        }
        expectingStart = true;
        return true;
    }

    boolean started(String url) {
        if (stopped || !NexogramUrlCleaner.isSafePreviewUrl(url)) return false;
        // loadUrl and some script navigations skip shouldOverrideUrlLoading.
        if (!expectingStart && ++redirects > MAX_REDIRECTS) return false;
        expectingStart = false;
        current = url;
        return true;
    }

    void visited(String url) {
        if (!stopped && NexogramUrlCleaner.isSafePreviewUrl(url)) current = url;
    }

    boolean stopOnce() {
        if (stopped) return false;
        stopped = true;
        return true;
    }
}
