package com.radolyn.ayugram.nexogram.preferences;

import org.junit.Test;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;

import static com.radolyn.ayugram.nexogram.preferences.NexogramSetting.*;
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
        assertEquals(148, ROUND_VIDEO_SHAPE.getId());
        assertEquals(149, FEED_DIGEST.getId());
        assertEquals(48, FEED_DIGEST.ordinal());
        assertSame(ROUND_VIDEO_SHAPE, design[3]);
        assertSame(ROUND_VIDEO_QUALITY, design[4]);
        assertSame(ROUND_VIDEO_IPHONE_MODE, design[5]);
        assertSame(ROUND_VIDEO_BAKE_SHAPE, design[6]);
        assertSame(NEW_PROFILE_DESIGN, design[7]);
        assertSame(GIFT_MARKET, design[8]);
        assertEquals(150, NEW_PROFILE_DESIGN.getId());
        assertEquals(151, GIFT_MARKET.getId());
        assertEquals(152, ROUND_VIDEO_QUALITY.getId());
        assertEquals(153, ROUND_VIDEO_IPHONE_MODE.getId());
        assertEquals(154, ROUND_VIDEO_BAKE_SHAPE.getId());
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

    @Test public void allPreviouslyPublishedOrdinalsStayStable() {
        NexogramSetting[] original = {
                GHOST_MASTER, SEND_READ, SEND_TYPING, SEND_ONLINE,
                STORY_GHOST, MARK_READ_AFTER_SEND, SCHEDULED_SEND, SAVE_DELETED,
                SAVE_EDITED, HIDE_FORWARD_AUTHOR, DISABLE_ADS, VIEW_ARCHIVE,
                CLEAR_ARCHIVE, CLOUD_URL, CLOUD_TOKEN, ALWAYS_ONLINE,
                TIMED_ONLINE, SCHEDULED_ONLINE_CLOUD, ONLINE_TRACKER, AUTO_REPLIES,
                VAULT_PIN, FAKE_NOTIFY, AI_PROVIDER, AI_KEY,
                AUTO_TRANSCRIBE, SHOW_GIFT_CAPTIONS, BLACK_HOLE_DELETE, DELETE_SHATTER_COUNT,
                BUBBLE_INPUT, SQUIRCLE_BUBBLES, MUSIC_ISLAND, LOCAL_PREMIUM,
                YANDEX_MUSIC_TOKEN, ANTI_TTL, ANTI_TTL_ARCHIVE, VOICE_RECORD_COLOR,
                CHECK_UPDATES, ELAPSED_TIME, DICTATION, DESIGN_STUDIO,
                QR_LOGO, CHAT_COLORS, NO_REFERRAL, LINK_PREVIEW,
                MUSIC_THEME, STARS_STATS, WRITE_LOCK_QUIET, WHATS_NEW,
                FEED_DIGEST
        };
        assertEquals(55, NexogramSetting.values().length);
        for (int i = 0; i < original.length; i++) {
            assertEquals(original[i].name(), i, original[i].ordinal());
            assertEquals(original[i] == FEED_DIGEST ? 149 : 100 + i, original[i].getId());
        }
        assertEquals(49, ROUND_VIDEO_SHAPE.ordinal());
        assertEquals(50, NEW_PROFILE_DESIGN.ordinal());
        assertEquals(51, GIFT_MARKET.ordinal());
        assertEquals(52, ROUND_VIDEO_QUALITY.ordinal());
        assertEquals(53, ROUND_VIDEO_IPHONE_MODE.ordinal());
        assertEquals(54, ROUND_VIDEO_BAKE_SHAPE.ordinal());
    }

    @Test public void openSectionNamesAndRowRoutingAreUnambiguous() {
        String[] pages = {"PRIVACY", "APPEARANCE", "CHATS", "ARCHIVE", "ONLINE", "VOICE", "MUSIC", "CLOUD"};
        assertEquals(pages.length, NexogramSection.values().length);
        for (int i = 0; i < pages.length; i++) {
            NexogramSection page = NexogramSection.named(pages[i]);
            assertNotNull(page);
            assertEquals(i + 1, page.getId());
            for (NexogramSetting item : page.getSettings()) {
                assertSame(item, NexogramSection.action(page, item.getId()));
                assertNull(NexogramSection.action(null, item.getId()));
            }
        }
        assertSame(NexogramSection.APPEARANCE, NexogramSection.named(" appearance "));
        assertNull(NexogramSection.named("UNKNOWN"));
        assertNull(NexogramSection.named(null));
        assertNull(NexogramSection.action(NexogramSection.CHATS, 148));
        assertNull(NexogramSection.action(NexogramSection.APPEARANCE, 149));
        assertNull(NexogramSection.action(null, Integer.MIN_VALUE));
        assertSame(CHECK_UPDATES, NexogramSection.action(null, 136));
        assertSame(WHATS_NEW, NexogramSection.action(null, 147));
    }

    @Test public void onlyShatterUsesFragmentCount() {
        for (NexogramSetting setting : NexogramSetting.values()) {
            assertTrue(setting.isVisible(true));
            assertEquals(setting != DELETE_SHATTER_COUNT, setting.isVisible(false));
        }
    }

    @Test public void allThreeCoverPrioritiesRoundTripIncludingStaleOverride() {
        assertEquals(3, NexogramCoverMode.values().length);
        assertSame(NexogramCoverMode.OFF, NexogramCoverMode.resolve(false, true));
        assertSame(NexogramCoverMode.STUDIO, NexogramCoverMode.resolve(true, false));
        assertSame(NexogramCoverMode.COVER, NexogramCoverMode.resolve(true, true));
        for (NexogramCoverMode mode : NexogramCoverMode.values()) {
            assertSame(mode, NexogramCoverMode.resolve(mode.getEnabled(), mode.getOverrideAccent()));
        }
    }

    @Test public void rejectNonNumericVaultPinsButKeepLeadingZeros() {
        assertTrue(NexogramSettingsMenu.validPin("0001"));
        assertTrue(NexogramSettingsMenu.validPin("0123456789"));
        for (String invalid : new String[]{"", "123", "12a4", "1 34", "0+42", "1234\n"}) {
            assertFalse(invalid, NexogramSettingsMenu.validPin(invalid));
        }
    }
}
