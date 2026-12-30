package org.telegram.ui.QrShare;

import org.junit.Test;
import org.telegram.tgnet.RequestDelegate;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stars;

import java.util.ArrayList;
import java.util.Arrays;

import static org.junit.Assert.*;
import static org.telegram.ui.QrShare.QrGiftModelsTest.model;

public class QrGiftModelLoaderTest {
    private static final class Fake implements QrGiftModelLoader.Transport {
        final ArrayList<TLObject> requests = new ArrayList<>();
        final ArrayList<RequestDelegate> callbacks = new ArrayList<>();
        final ArrayList<Integer> cancelled = new ArrayList<>();
        @Override public int send(TLObject request, RequestDelegate callback) {
            requests.add(request);
            callbacks.add(callback);
            return requests.size();
        }
        @Override public void cancel(int requestId) { cancelled.add(requestId); }
    }

    private final Fake net = new Fake();
    private final QrGiftModelLoader loader = new QrGiftModelLoader(net);
    private final ArrayList<QrGiftModels.Results> delivered = new ArrayList<>();
    private boolean failed, throttled;
    private final QrGiftModelLoader.Callback collect = (results, error, flood) -> {
        delivered.add(results);
        failed = error;
        throttled = flood;
    };

    private static TLRPC.TL_error error(int code) {
        TLRPC.TL_error e = new TLRPC.TL_error();
        e.code = code;
        return e;
    }

    @Test public void openingAnotherGiftOrClosingTheSheetRejectsDelayedReplies() {
        loader.load(42, 0, collect);
        loader.load(45, 0, collect);
        assertEquals(Arrays.asList(1), net.cancelled);
        net.callbacks.get(0).run(null, error(400));
        assertEquals(2, net.requests.size());
        loader.cancel();
        net.callbacks.get(1).run(new TL_stars.starGiftUpgradeAttributes(), null);
        assertEquals(Arrays.asList(1, 2), net.cancelled);
        assertTrue(delivered.isEmpty());
    }

    @Test public void aCompleteAttributeListStopsFurtherRequests() {
        loader.load(1, 0, collect);
        TL_stars.starGiftUpgradeAttributes attrs = new TL_stars.starGiftUpgradeAttributes();
        attrs.attributes.add(model(333, "Blue"));
        net.callbacks.get(0).run(attrs, null);
        net.callbacks.get(0).run(attrs, null);
        assertEquals(1, delivered.size());
        assertEquals(1, net.requests.size());
        assertEquals(333, delivered.get(0).list().get(0).getDocument().id);
        assertFalse(failed);
    }

    @Test public void restorationSearchesForTheExactModelInsteadOfUsingTheFirstOne() {
        loader.load(4, 33, collect);
        TL_stars.starGiftUpgradeAttributes attrs = new TL_stars.starGiftUpgradeAttributes();
        attrs.attributes.add(model(22, "Other"));
        net.callbacks.get(0).run(attrs, null);
        assertTrue(delivered.isEmpty());
        TL_stars.resaleStarGifts market = new TL_stars.resaleStarGifts();
        market.attributes.add(model(33, "Wanted"));
        net.callbacks.get(1).run(market, null);
        assertEquals(2, net.requests.size());
        assertEquals("Wanted", delivered.get(0).find(33).title);
        assertFalse(failed);
    }

    @Test public void unsupportedMethodsFallBackToPreviewOnce() {
        loader.load(1, 0, collect);
        net.callbacks.get(0).run(null, error(400));
        net.callbacks.get(1).run(null, error(400));
        TL_stars.starGiftUpgradePreview preview = new TL_stars.starGiftUpgradePreview();
        preview.sample_attributes.add(model(55, "Sample"));
        net.callbacks.get(2).run(preview, null);
        assertEquals(3, net.requests.size());
        assertTrue(delivered.get(0).partial);
        assertEquals("Sample", delivered.get(0).find(55).title);
        assertFalse(failed);
    }

    @Test public void floodWaitStopsImmediatelyAndDoesNotCascade() {
        loader.load(1, 0, collect);
        net.callbacks.get(0).run(null, error(420));
        assertTrue(failed);
        assertTrue(throttled);
        assertEquals(1, net.requests.size());
    }

    @Test public void failedAttemptsEndAndAllowExplicitRetry() {
        loader.load(1, 0, collect);
        for (int i = 0; i < 3; i++) net.callbacks.get(i).run(null, error(500));
        assertEquals(3, net.requests.size());
        assertTrue(failed);
        assertFalse(throttled);
        loader.load(1, 0, collect);
        assertEquals(4, net.requests.size());
    }
}
