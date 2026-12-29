package org.telegram.messenger;

import org.telegram.tgnet.RequestDelegate;
import org.telegram.tgnet.TLRPC;

/** One logical search, including any empty pages skipped while filtering the sender locally. */
public final class SharedMediaSearch {
    interface Transport {
        int send(TLRPC.TL_messages_search request, RequestDelegate callback);
    }

    private final TLRPC.TL_messages_search request;
    private final long dialogId;
    private final long authorId;
    private final long selfId;
    private int requestId;
    private boolean finished;
    private Transport transport;
    private RequestDelegate result;

    SharedMediaSearch(TLRPC.TL_messages_search request, long dialogId, long authorId, long selfId,
                      TLRPC.InputPeer author) {
        this.request = request;
        this.dialogId = dialogId;
        this.authorId = authorId;
        this.selfId = selfId;
        if (authorId != 0) {
            // In a direct conversation the peer and the direction fully determine the sender.
            // Combining a media filter with from_id can be rejected for these dialogs.
            if (dialogId < 0) SharedMediaSender.applyTo(request, authorId, author);
            if (request.saved_reaction != null && request.saved_reaction.isEmpty()) {
                request.saved_reaction = null;
                request.flags &= ~8;
            }
        }
    }

    synchronized void start(Transport transport, RequestDelegate result) {
        this.transport = transport;
        this.result = result;
        requestId = transport.send(request, this::onPage);
    }

    public synchronized int cancel() {
        if (finished) return 0;
        finished = true;
        return requestId;
    }

    private synchronized void onPage(org.telegram.tgnet.TLObject response, TLRPC.TL_error error) {
        if (finished) return;
        if (authorId != 0) {
            if (request.from_id != null && error != null && error.code == 400
                    && ("FROM_PEER_INVALID".equals(error.text) || "INPUT_FILTER_INVALID".equals(error.text)
                    || "PEER_ID_NOT_SUPPORTED".equals(error.text))) {
                // Retry a rejected combination once, keeping the chat, topic, query and media type.
                request.from_id = null;
                request.flags &= ~1;
                requestId = transport.send(request, this::onPage);
                return;
            }
            if (error == null && response instanceof TLRPC.messages_Messages page && skipPage(page)) {
                requestId = transport.send(request, this::onPage);
                return;
            }
        }
        finished = true;
        result.run(response, error);
    }

    private boolean skipPage(TLRPC.messages_Messages page) {
        int size = page.messages.size();
        boolean newer = request.add_offset < 0;
        int cursor = request.offset_id;
        int next = cursor;
        for (TLRPC.Message message : page.messages) {
            if (message.id > 0 && (next == 0 || (newer ? message.id > next : message.id < next))) {
                next = message.id;
            }
        }
        boolean complete = page instanceof TLRPC.TL_messages_messages
                || cursor == 0 && page.count > 0 && size >= page.count;
        page.messages.removeIf(m -> !SharedMediaSender.matches(authorId, m, dialogId, selfId)
                || cursor != 0 && (newer ? m.id <= cursor : m.id >= cursor));
        if (request.from_id == null || page.messages.size() != size) {
            // The unfiltered count must not turn into blank placeholders or a false result count.
            page.count = 0;
        }
        if (!page.messages.isEmpty() || complete || next == cursor || next == 0) return false;
        request.offset_id = next;
        return true;
    }
}
