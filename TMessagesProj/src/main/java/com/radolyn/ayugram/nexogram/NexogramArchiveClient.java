package com.radolyn.ayugram.nexogram;

import android.os.SystemClock;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.UserConfig;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/** Foreground pulls for the active account. The shared legacy stream is serialized across accounts. */
public final class NexogramArchiveClient {
    private NexogramArchiveClient() {}

    private static final ExecutorService QUEUE = Executors.newSingleThreadExecutor(
            task -> new Thread(task, "NexogramArchiveSync"));
    private static final ConcurrentHashMap<Long, State> STATES = new ConcurrentHashMap<>();

    public enum Phase { IDLE, DISABLED, UNCONFIGURED, RUNNING, UPDATED, LEGACY, AUTH_ERROR, ADDRESS_ERROR, ERROR }

    private static final class State {
        final NexogramArchiveSync.Gate gate = new NexogramArchiveSync.Gate();
        volatile Phase phase = Phase.IDLE;
        boolean requestedAgain;
    }

    private static final class Unauthorized extends IOException {}

    static Phase phase(long owner) {
        State state = STATES.get(owner);
        return state == null ? Phase.IDLE : state.phase;
    }

    static NexogramCloudClient cloud() {
        return NexogramCloudClient.getInstance(ApplicationLoader.applicationContext);
    }

    static boolean active(int account, long owner) {
        return owner > 0 && !SharedConfig.isWaitingForPasscodeEnter && !SharedConfig.appLocked
                && UserConfig.selectedAccount == account && UserConfig.getInstance(account).getClientUserId() == owner;
    }

    /** Called on the UI thread after resume, passcode acceptance, account changes and explicit retry. */
    public static void request(int account, boolean manual) {
        if (!UserConfig.isValidAccount(account)) return;
        long owner = UserConfig.getInstance(account).getClientUserId();
        if (!active(account, owner)) return;
        State state = STATES.computeIfAbsent(owner, key -> new State());
        if (state.gate.running()) {
            state.requestedAgain |= manual;
            return;
        }
        boolean deletes = NexogramConfig.isSaveDeletedMessages();
        boolean edits = NexogramConfig.isSaveEditedMessages();
        NexogramCloudClient config = cloud();
        if ((!deletes && !edits) || !config.isConfigured()) {
            state.phase = !deletes && !edits ? Phase.DISABLED : Phase.UNCONFIGURED;
            notifyChange(account, owner, Collections.emptySet());
            return;
        }
        if (!state.gate.start(SystemClock.elapsedRealtime(), manual)) return;
        String token = config.getAuthToken();
        String server = config.getServerUrl();
        state.phase = Phase.RUNNING;
        notifyChange(account, owner, Collections.emptySet());
        QUEUE.execute(() -> {
            Pull pull = new Pull(account, owner, server, token, deletes, edits);
            Phase result;
            try {
                result = pull.run();
            } catch (Unauthorized e) {
                result = Phase.AUTH_ERROR;
            } catch (IllegalArgumentException e) {
                result = Phase.ADDRESS_ERROR;
            } catch (IOException | RuntimeException e) {
                // Transport and parser exceptions may contain a private URL or a message body.
                result = Phase.ERROR;
            }
            Phase finished = result;
            AndroidUtilities.runOnUIThread(() -> {
                boolean current = pull.valid();
                state.phase = current ? finished : Phase.IDLE;
                state.gate.finish(SystemClock.elapsedRealtime(), current &&
                        (finished == Phase.UPDATED || finished == Phase.LEGACY));
                boolean again = state.requestedAgain;
                state.requestedAgain = false;
                if (active(account, owner)) {
                    notifyChange(account, owner, pull.changed);
                    if (again) request(account, true);
                }
            });
        });
    }

    static void notifyChange(int account, long owner, Set<Long> dialogs) {
        if (active(account, owner)) {
            NotificationCenter.getInstance(account).postNotificationName(
                    NotificationCenter.nexogramArchiveChanged, owner, dialogs);
        }
    }

    private static final class Pull {
        final int account;
        final long owner;
        final String server, token;
        final boolean deletes, edits;
        final Set<Long> changed = new HashSet<>();
        boolean scoped;

        Pull(int account, long owner, String server, String token, boolean deletes, boolean edits) {
            this.account = account;
            this.owner = owner;
            this.server = server;
            this.token = token;
            this.deletes = deletes;
            this.edits = edits;
        }

        boolean valid() {
            return active(account, owner) && server.equals(cloud().getServerUrl()) && token.equals(cloud().getAuthToken())
                    && deletes == NexogramConfig.isSaveDeletedMessages() && edits == NexogramConfig.isSaveEditedMessages();
        }

        Phase run() throws IOException {
            String origin = NexogramArchiveEndpoint.server(server);
            NexogramArchiveSync.Store own = NexogramArchiveDb.forOwner(owner).store(origin, deletes, edits, this::valid);
            NexogramArchiveSync.Store legacy = NexogramArchiveDb.forOwner(0).store(origin, deletes, edits, this::valid);
            NexogramArchiveSync.pull(owner, (target, since) -> {
                if (!valid()) throw new IOException("Session changed");
                byte[] bytes = fetch(NexogramArchiveEndpoint.page(origin, target, since), token, 8 * 1024 * 1024, 0);
                return new String(bytes, StandardCharsets.UTF_8);
            }, new NexogramArchiveSync.Store() {
                @Override public long cursor() { return own.cursor(); }

                @Override public int commit(long since, NexogramArchiveSync.Page page) throws IOException {
                    int count = own.commit(since, page);
                    scoped = true;
                    if (count > 0) {
                        for (NexogramArchiveSync.Event e : page.events) {
                            if (e.deleted && deletes) changed.add(e.dialog);
                        }
                    }
                    return count;
                }
            }, legacy);
            return scoped ? Phase.UPDATED : Phase.LEGACY;
        }
    }

    private static byte[] fetch(String url, String token, int maxBytes, long mediaOwner) throws IOException {
        OkHttpClient http = cloud().archiveHttp();
        Request request = new Request.Builder().url(url).header("Authorization", "Bearer " + token).get().build();
        try (Response response = http.newCall(request).execute()) {
            if (response.code() == 401 || response.code() == 403) throw new Unauthorized();
            ResponseBody body = response.body();
            if (!response.isSuccessful() || body == null) throw new IOException("Archive unavailable");
            if (mediaOwner > 0 && !NexogramArchiveEndpoint.matchesOwner(mediaOwner, response.header("x-nexogram-owner"))) {
                throw new IOException("Unassigned attachment");
            }
            return NexogramArchiveEndpoint.read(body.byteStream(), body.contentLength(), maxBytes);
        }
    }

    static byte[] loadMedia(int account, long owner, NexogramArchiveDb.Entry entry) throws IOException {
        String base = cloud().getServerUrl();
        String token = cloud().getAuthToken();
        if (token.isEmpty() || !active(account, owner) || !base.equals(entry.origin)) {
            throw new IOException("Archive media unavailable");
        }
        byte[] bytes = fetch(NexogramArchiveEndpoint.media(base, owner, entry.dialog, entry.message), token, 4 * 1024 * 1024, owner);
        if (!active(account, owner) || !base.equals(cloud().getServerUrl()) || !token.equals(cloud().getAuthToken())) {
            throw new IOException("Session changed");
        }
        return bytes;
    }
}
