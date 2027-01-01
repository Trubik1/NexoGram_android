package org.telegram.ui.QrShare;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.RequestDelegate;
import org.telegram.tgnet.TLMethod;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;

/** All callbacks on the UI thread. One in-flight attribute request per sheet or QR restore. */
final class QrGiftModelLoader {
    interface Transport {
        int send(TLMethod<?> request, RequestDelegate callback);
        void cancel(int id);
    }

    interface Callback {
        void done(QrGiftModels.Results results, boolean failed, boolean throttled);
    }

    private final Transport transport;
    private int generation;
    private int requestId;

    QrGiftModelLoader(ConnectionsManager connections) {
        this(new Transport() {
            @Override public int send(TLMethod<?> request, RequestDelegate callback) {
                return connections.sendRequest(request, (result, error) ->
                        AndroidUtilities.runOnUIThread(() -> callback.run(result, error)));
            }
            @Override public void cancel(int id) { connections.cancelRequest(id, true); }
        });
    }

    QrGiftModelLoader(Transport transport) { this.transport = transport; }

    void cancel() {
        generation++;
        if (requestId != 0) transport.cancel(requestId);
        requestId = 0;
    }

    void load(long collection, long wantedDocument, Callback callback) {
        cancel();
        request(new QrGiftModels.Results(collection), wantedDocument, callback, 0, false);
    }

    static boolean throttled(TLRPC.TL_error error) {
        return error != null && (error.code == 420 || error.code == 429
                || error.text != null && error.text.startsWith("FLOOD_WAIT"));
    }

    private void request(QrGiftModels.Results results, long wanted, Callback callback, int attempt, boolean received) {
        TLMethod<?> req = QrGiftModels.modelRequest(results.collection, attempt);
        if (req == null) {
            callback.done(results, !received && results.isEmpty(), false);
            return;
        }
        final int expected = ++generation;
        requestId = transport.send(req, (response, error) -> {
            if (expected != generation) return;
            requestId = 0;
            generation++;
            if (throttled(error)) {
                callback.done(results, true, true);
                return;
            }
            results.collect(response);
            if (wanted != 0 ? results.find(wanted) != null : !results.isEmpty() && !results.partial) {
                callback.done(results, false, false);
            } else {
                request(results, wanted, callback, attempt + 1, received || response != null);
            }
        });
    }
}
