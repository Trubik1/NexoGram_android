package com.exteragram.messenger.preferences;

import org.junit.Test;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;

import static com.exteragram.messenger.preferences.NexogramSetting.*;
import static org.junit.Assert.*;

public class NexogramSettingsMenuTest {
    @Test public void allSettingsRemainReachableExactlyOnce() {
        EnumSet<NexogramSetting> found = EnumSet.of(CHECK_UPDATES, WHATS_NEW);
        for (NexogramSection page : NexogramSection.values()) {
            assertTrue(page.getSettings().length > 0);
            assertFalse(page.getTitle().isEmpty());
            assertFalse(page.getHint().isEmpty());
            for (NexogramSetting item : page.getSettings()) {
                assertTrue("duplicate: " + item, found.add(item));
            }
        }
        assertEquals(EnumSet.allOf(NexogramSetting.class), found);
    }

    @Test public void categoriesCannotCollideWithExistingActions() {
        Set<Integer> ids = new HashSet<>();
        for (NexogramSection section : NexogramSection.values()) assertTrue(ids.add(section.getId()));
        for (NexogramSetting item : NexogramSetting.values()) assertTrue(ids.add(item.getId()));
        assertEquals(100, GHOST_MASTER.getId());
        assertEquals(112, CLEAR_ARCHIVE.getId());
        assertEquals(136, CHECK_UPDATES.getId());
        assertEquals(137, ELAPSED_TIME.getId());
    }

    @Test public void studioAndQrLeadAppearanceWithoutRenumberingOldActions() {
        NexogramSetting[] design = NexogramSection.APPEARANCE.getSettings();
        assertSame(DESIGN_STUDIO, design[0]);
        assertSame(QR_LOGO, design[1]);
        assertSame(CHAT_COLORS, design[2]);
        assertEquals(138, DICTATION.getId());
        assertEquals(141, CHAT_COLORS.getId());
        assertEquals(142, NO_REFERRAL.getId());
        assertEquals(143, LINK_PREVIEW.getId());
        assertEquals(144, MUSIC_THEME.getId());
        assertEquals(145, STARS_STATS.getId());
        assertTrue(java.util.Arrays.asList(NexogramSection.CHATS.getSettings()).contains(LINK_PREVIEW));
        assertTrue(java.util.Arrays.asList(NexogramSection.MUSIC.getSettings()).contains(MUSIC_THEME));
        assertTrue(java.util.Arrays.asList(NexogramSection.APPEARANCE.getSettings()).contains(STARS_STATS));
        assertEquals(146, WRITE_LOCK_QUIET.getId());
        assertEquals(147, WHATS_NEW.getId());
        assertEquals(148, FEED_DIGEST.getId());
        assertTrue(java.util.Arrays.asList(NexogramSection.CHATS.getSettings()).contains(FEED_DIGEST));
        assertTrue(java.util.Arrays.asList(NexogramSection.PRIVACY.getSettings()).contains(WRITE_LOCK_QUIET));
        assertTrue(java.util.Arrays.asList(NexogramSection.VOICE.getSettings()).contains(VOICE_RECORD_COLOR));
    }

    @Test public void importantControlsAreInTheirExpectedSections() {
        assertTrue(java.util.Arrays.asList(NexogramSection.APPEARANCE.getSettings()).contains(ELAPSED_TIME));
        assertTrue(java.util.Arrays.asList(NexogramSection.PRIVACY.getSettings()).contains(GHOST_MASTER));
        assertTrue(java.util.Arrays.asList(NexogramSection.VOICE.getSettings()).contains(DICTATION));
        NexogramSetting[] archive = NexogramSection.ARCHIVE.getSettings();
        assertSame(CLEAR_ARCHIVE, archive[archive.length - 1]);
    }
}
