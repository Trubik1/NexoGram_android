package com.exteragram.messenger.utils.chats;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ForwardParamsTest {
    private final ForwardContext.ForwardParams params = new ForwardContext.ForwardParams();

    @Test
    public void explicitShowWinsEvenWhenHidingByDefault() {
        params.set(false);
        assertFalse(params.resolve(true));
        assertFalse(params.consume(true));
        assertTrue(params.consume(true));
    }

    @Test
    public void longPressHidesOnlyThisForward() {
        params.set(true);
        assertTrue(params.consume(false));
        assertFalse(params.consume(false));
    }

    @Test
    public void switchingRecipientsPreservesTheLastChoice() {
        params.set(true);
        params.set(false);
        assertFalse(params.resolve(true));
        assertFalse(params.resolve(true));
        assertFalse(params.consume(true));
        assertTrue(params.resolve(true));
    }

    @Test
    public void dismissalClearsChoiceAndExplicitShowIsDifferentFromUnset() {
        assertFalse(params.hasChoice());
        params.set(false);
        assertTrue(params.hasChoice());
        assertFalse(params.resolve(true));
        params.clear();
        assertFalse(params.hasChoice());
        assertTrue(params.resolve(true));
    }

    @Test
    public void consumedChoiceDoesNotReachTheNextBatch() {
        params.set(true);
        assertTrue(params.hasChoice());
        assertTrue(params.resolve(false));
        assertTrue(params.resolve(false));
        assertTrue(params.consume(false));
        assertFalse(params.hasChoice());
        assertFalse(params.resolve(false));
    }

    @Test
    public void unsetFollowsTheCurrentDefault() {
        assertTrue(params.consume(true));
        assertFalse(params.consume(false));
    }
}
