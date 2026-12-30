package com.radolyn.ayugram.nexogram;

import android.content.Context;
import android.content.SharedPreferences;

import org.telegram.messenger.ApplicationLoader;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Tracks recently opened chats per account (up to 100 entries, most-recent-first)
 * for the quick "Recent Chats" menu on long-press of the Chats tab.
 */
public final class NexogramRecentChats {

    public static final int MAX_ITEMS = 100;
    private static final String PREFS_NAME = "nexogram_recent_chats";

    private NexogramRecentChats() {
    }

    /** Pure LRU insertion helper (unit-tested on JVM without Android framework). */
    public static List<Long> pushFront(List<Long> current, long dialogId, int maxItems) {
        if (dialogId == 0L || maxItems <= 0) {
            return current == null ? Collections.emptyList() : new ArrayList<>(current);
        }
        ArrayList<Long> out = new ArrayList<>(Math.min(maxItems, (current == null ? 0 : current.size()) + 1));
        out.add(dialogId);
        if (current != null) {
            for (Long id : current) {
                if (id == null || id == 0L || id == dialogId) {
                    continue;
                }
                out.add(id);
                if (out.size() >= maxItems) {
                    break;
                }
            }
        }
        return out;
    }

    /** Pure CSV serialization helper. */
    public static String serialize(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (Long id : ids) {
            if (id == null || id == 0L) continue;
            if (sb.length() > 0) sb.append(',');
            sb.append(id);
        }
        return sb.toString();
    }

    /** Pure CSV deserialization helper. */
    public static List<Long> parse(String raw, int maxItems) {
        if (raw == null || raw.trim().isEmpty() || maxItems <= 0) {
            return new ArrayList<>();
        }
        ArrayList<Long> out = new ArrayList<>();
        for (String part : raw.split(",")) {
            try {
                long id = Long.parseLong(part.trim());
                if (id != 0L && !out.contains(id)) {
                    out.add(id);
                    if (out.size() >= maxItems) {
                        break;
                    }
                }
            } catch (NumberFormatException ignored) {
            }
        }
        return out;
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    private static String key(int account) {
        return "recent_" + account;
    }

    public static void record(int account, long dialogId) {
        if (dialogId == 0L || ApplicationLoader.applicationContext == null) {
            return;
        }
        try {
            SharedPreferences sp = prefs();
            List<Long> updated = pushFront(parse(sp.getString(key(account), ""), MAX_ITEMS), dialogId, MAX_ITEMS);
            sp.edit().putString(key(account), serialize(updated)).apply();
        } catch (Throwable ignored) {
        }
    }

    public static List<Long> getRecent(int account, int limit) {
        if (limit <= 0 || ApplicationLoader.applicationContext == null) {
            return Collections.emptyList();
        }
        try {
            return parse(prefs().getString(key(account), ""), Math.min(limit, MAX_ITEMS));
        } catch (Throwable ignored) {
            return Collections.emptyList();
        }
    }

    public static void clear(int account) {
        if (ApplicationLoader.applicationContext == null) {
            return;
        }
        try {
            prefs().edit().remove(key(account)).apply();
        } catch (Throwable ignored) {
        }
    }
}
