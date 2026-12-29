package org.telegram.ui;

/** A pager position has one real tab, even while its previous view is fading out. */
final class MainTabOrder {
    static final int INDEX_CHATS = 0;
    static final int INDEX_NEWS = 1;
    static final int INDEX_CONTACTS = 2;
    static final int INDEX_SETTINGS = 3;
    static final int INDEX_CALLS = 4;
    static final int INDEX_PROFILE = 5;
    static final int INDEX_FEED = 6;
    static final int COUNT = 4;

    private MainTabOrder() {}

    static int positionOf(int tab, boolean news, boolean calls) {
        switch (tab) {
            case INDEX_CHATS: return news ? 1 : 0;
            case INDEX_NEWS: return news ? 0 : -1;
            case INDEX_CONTACTS: return news ? -1 : 1;
            case INDEX_SETTINGS: return calls ? -1 : 2;
            case INDEX_CALLS: return calls ? 2 : -1;
            case INDEX_PROFILE: return 3;
            default: return -1;
        }
    }

    static boolean sameBounds(float left, float right, float targetLeft, float targetRight) {
        return Math.abs(left - targetLeft) < 0.5f && Math.abs(right - targetRight) < 0.5f;
    }

    static boolean needsMotion(boolean moving, float left, float right,
                               float previousLeft, float previousRight, float nextLeft, float nextRight) {
        // With a pending spring the current coordinates can still be the old tab's coordinates.
        return moving ? !sameBounds(previousLeft, previousRight, nextLeft, nextRight)
                : !sameBounds(left, right, nextLeft, nextRight);
    }
}
