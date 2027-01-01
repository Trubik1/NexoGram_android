package com.radolyn.ayugram.nexogram;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** A page is parsed completely before its rows and cursor can be committed together. */
public final class NexogramArchiveSync {
    private NexogramArchiveSync() {}

    public static final int LIMIT = 150;
    private static final int MAX_PAGES = 100;

    public interface Transport {
        String fetch(long owner, long since) throws IOException;
    }

    public interface Store {
        long cursor();
        int commit(long since, Page page) throws IOException;
    }

    public static final class Event {
        public final long sequence, dialog, sender, vaultDialog;
        public final int message, sent, observed, vaultMessage;
        public final String text, replacement, mediaKind, fileName;
        public final boolean deleted;

        private Event(JsonObject item) {
            sequence = number(item, "seq");
            dialog = number(item, "chat_id");
            sender = number(item, "sender_id");
            message = Math.toIntExact(number(item, "message_id"));
            if (sequence <= 0 || dialog == 0 || message <= 0) throw new IllegalArgumentException();
            String kind = string(item, "kind");
            if (!"deleted".equals(kind) && !"edited".equals(kind)) throw new IllegalArgumentException();
            deleted = "deleted".equals(kind);
            text = string(item, "text");
            replacement = deleted ? "" : string(item, "new_text");
            sent = timestamp(string(item, "message_date"));
            observed = timestamp(string(item, "observed_at"));
            JsonElement ref = item.get("vault_media");
            if (ref != null && !ref.isJsonNull()) {
                JsonObject media = ref.getAsJsonObject();
                vaultDialog = number(media, "vault_chat_id");
                vaultMessage = Math.toIntExact(number(media, "vault_message_id"));
                mediaKind = string(media, "media_kind");
                fileName = string(media, "file_name");
            } else {
                vaultDialog = vaultMessage = 0;
                mediaKind = fileName = "";
            }
        }
    }

    public static final class Page {
        public final long owner, next;
        public final boolean more;
        public final List<Event> events;

        private Page(JsonObject root, long scope, long since) {
            owner = scope;
            next = number(root, "next_seq");
            JsonElement hasMore = root.get("has_more");
            if (hasMore == null || !hasMore.isJsonPrimitive() || !hasMore.getAsJsonPrimitive().isBoolean()) {
                throw new IllegalArgumentException();
            }
            more = hasMore.getAsBoolean();
            ArrayList<Event> rows = new ArrayList<>();
            long last = since;
            for (JsonElement element : root.getAsJsonArray("events")) {
                Event event = new Event(element.getAsJsonObject());
                if (event.sequence <= last || rows.size() >= LIMIT) throw new IllegalArgumentException();
                last = event.sequence;
                rows.add(event);
            }
            if (next != last || (more && last <= since)) throw new IllegalArgumentException();
            events = Collections.unmodifiableList(rows);
        }
    }

    private static long number(JsonObject item, String key) {
        JsonElement element = item.get(key);
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException();
        }
        // Never round a Telegram id through a double.
        return Long.parseLong(element.getAsString());
    }

    private static String string(JsonObject item, String key) {
        JsonElement element = item.get(key);
        if (element == null || element.isJsonNull()) return "";
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) throw new IllegalArgumentException();
        return element.getAsString();
    }

    private static int timestamp(String value) {
        return Math.toIntExact(OffsetDateTime.parse(value).toEpochSecond());
    }

    /** Old server versions silently ignore the owner query. Never guess which account an event belongs to. */
    static Page parse(String json, long requested, long since) throws IOException {
        try {
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            if (!root.has("owner_user_id") && requested != 0) return null;
            long actual = root.has("owner_user_id") ? number(root, "owner_user_id") : 0;
            if (actual != requested) throw new IllegalArgumentException();
            return new Page(root, actual, since);
        } catch (RuntimeException e) {
            // JSON parser messages can include private message text. Do not copy them to logs.
            throw new IOException("Invalid archive page");
        }
    }

    public static int pull(long owner, Transport transport, Store account, Store legacy) throws IOException {
        if (owner <= 0) throw new IllegalArgumentException();
        int written = 0;
        String oldResponse = null;
        for (long target : new long[]{owner, 0}) {
            Store store = target == 0 ? legacy : account;
            long since = store.cursor();
            for (int i = 0; i < MAX_PAGES; i++) {
                String response = oldResponse == null ? transport.fetch(target, since) : oldResponse;
                oldResponse = null;
                Page page = parse(response, target, since);
                if (page == null) {
                    if (since == legacy.cursor()) oldResponse = response;
                    break;
                }
                written += store.commit(since, page);
                since = page.next;
                if (!page.more) break;
                if (i == MAX_PAGES - 1) throw new IOException("More archive pages pending");
            }
        }
        return written;
    }

    /** Serialize pulls independently of activity recreation and rapid foreground callbacks. */
    public static final class Gate {
        private boolean running;
        private long finished = -1;
        public synchronized boolean start(long now, boolean manual) {
            if (running || (!manual && finished >= 0 && now - finished < 5000)) return false;
            running = true;
            return true;
        }

        public synchronized void finish(long now, boolean complete) {
            running = false;
            finished = complete ? now : -1;
        }

        public synchronized boolean running() { return running; }
    }
}
