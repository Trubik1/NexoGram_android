package org.telegram.messenger;

import org.junit.Test;
import org.telegram.tgnet.TLRPC;

import static org.junit.Assert.*;

public class SharedVoiceFilterTest {
    @Test public void showsBothTypesByDefault() {
        SharedVoiceFilter filter = SharedVoiceFilter.of(true, true);
        assertSame(SharedVoiceFilter.BOTH, filter);
        assertTrue(filter.telegramFilter() instanceof TLRPC.TL_inputMessagesFilterRoundVoice);
        assertTrue(filter.includes(false));
        assertTrue(filter.includes(true));
    }

    @Test public void onlyVoiceMessages() {
        SharedVoiceFilter filter = SharedVoiceFilter.of(true, false);
        assertTrue(filter.telegramFilter() instanceof TLRPC.TL_inputMessagesFilterVoice);
        assertTrue(filter.includes(false));
        assertFalse(filter.includes(true));
    }

    @Test public void onlyVideoNotes() {
        SharedVoiceFilter filter = SharedVoiceFilter.of(false, true);
        assertTrue(filter.telegramFilter() instanceof TLRPC.TL_inputMessagesFilterRoundVideo);
        assertFalse(filter.includes(false));
        assertTrue(filter.includes(true));
    }

    @Test(expected = IllegalArgumentException.class)
    public void cannotFilterOutBothTypes() {
        SharedVoiceFilter.of(false, false);
    }
}
