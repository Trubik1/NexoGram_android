package com.radolyn.ayugram.nexogram;

import org.junit.Test;

import java.util.TimeZone;

import static org.junit.Assert.*;

/**
 * TDD unit tests written BEFORE implementing NexogramCollectibleCardFormatter
 * and redesigning FragmentUsernameBottomSheet.
 */
public class NexogramCollectibleCardTest {

    @Test
    public void headline_formatsUsernameAndPhone() {
        assertEquals("@plackys", NexogramCollectibleCardFormatter.formatHeadline(true, "plackys"));
        assertEquals("@plackys", NexogramCollectibleCardFormatter.formatHeadline(true, "@plackys"));
        assertEquals("+888 0123 4567", NexogramCollectibleCardFormatter.formatHeadline(false, "+888 0123 4567"));
        assertEquals("+88801234567", NexogramCollectibleCardFormatter.formatHeadline(false, "88801234567"));
    }

    @Test
    public void subtitle_matchesCollectibleType() {
        assertEquals("Коллекционный юзернейм", NexogramCollectibleCardFormatter.formatSubtitle(true));
        assertEquals("Коллекционный номер", NexogramCollectibleCardFormatter.formatSubtitle(false));
    }

    @Test
    public void assignedBadge_handlesNameAndEmptyFallback() {
        assertEquals("Привязан к ecronx", NexogramCollectibleCardFormatter.formatAssignedLabel("ecronx"));
        assertEquals("Привязан к аккаунту", NexogramCollectibleCardFormatter.formatAssignedLabel(""));
        assertEquals("Привязан к аккаунту", NexogramCollectibleCardFormatter.formatAssignedLabel(null));
    }

    @Test
    public void purchaseDate_formatsRussianReadableDate() {
        // 2026-05-06 12:00:00 UTC -> 1778068800
        String formatted = NexogramCollectibleCardFormatter.formatPurchaseDate(1778068800, TimeZone.getTimeZone("UTC"));
        assertEquals("6 мая 2026", formatted);

        // 2025-01-15 12:00:00 UTC -> 1736942400
        String jan = NexogramCollectibleCardFormatter.formatPurchaseDate(1736942400, TimeZone.getTimeZone("UTC"));
        assertEquals("15 января 2025", jan);

        assertEquals("Не указано", NexogramCollectibleCardFormatter.formatPurchaseDate(0, TimeZone.getTimeZone("UTC")));
    }

    @Test
    public void priceRow_combinesCryptoAndApproxFiatCleanly() {
        assertEquals("5.01 ≈ $3.82", NexogramCollectibleCardFormatter.formatPrice("5.01", "$3.82"));
        assertEquals("5.01 ≈ $3.82", NexogramCollectibleCardFormatter.formatPrice("TON 5.01", "$3.82"));
        assertEquals("5.01", NexogramCollectibleCardFormatter.formatPrice("5.01", ""));
        assertEquals("5.01", NexogramCollectibleCardFormatter.formatPrice("5.01 TON", null));
        assertEquals("Не указано", NexogramCollectibleCardFormatter.formatPrice("", ""));
    }

    @Test
    public void ownerRow_prefersHandleThenNameThenFragmentHost() {
        assertEquals("@ecronx", NexogramCollectibleCardFormatter.formatOwnerValue("ecronx", "ecronx", "https://fragment.com/username/plackys"));
        assertEquals("@ecronx", NexogramCollectibleCardFormatter.formatOwnerValue("@ecronx", "Alice", "https://fragment.com/username/plackys"));
        assertEquals("Alice", NexogramCollectibleCardFormatter.formatOwnerValue("", "Alice", "https://fragment.com/username/plackys"));
        assertEquals("fragment.com", NexogramCollectibleCardFormatter.formatOwnerValue("", "", "https://fragment.com/username/plackys"));
        assertEquals("fragment.com", NexogramCollectibleCardFormatter.formatOwnerValue(null, null, null));
    }

    @Test
    public void primaryButtonLabel_matchesType() {
        assertEquals("Скопировать ссылку", NexogramCollectibleCardFormatter.formatPrimaryButtonLabel(true));
        assertEquals("Скопировать номер", NexogramCollectibleCardFormatter.formatPrimaryButtonLabel(false));
    }

    @Test
    public void cardColors_useProfileColorWhenPresentElseDarkObsidian() {
        // Default obsidian fallback when user has no profile color
        assertEquals(0xFF141519, NexogramCollectibleCardFormatter.resolveCardBaseColor(false, 0xFF8E24AA));
        // When user has a profile color set, card uses THAT exact color (not darkened/adapted away)
        assertEquals(0xFF8E24AA, NexogramCollectibleCardFormatter.resolveCardBaseColor(true, 0xFF8E24AA));
        assertEquals(0xFF6B2D3C, NexogramCollectibleCardFormatter.resolveCardBaseColor(true, 0xFF6B2D3C));
    }

    @Test
    public void edgeCases_handleNullsWhitespaceAndUnknownScheme() {
        assertEquals("", NexogramCollectibleCardFormatter.formatHeadline(true, null));
        assertEquals("", NexogramCollectibleCardFormatter.formatHeadline(false, ""));
        assertEquals("Привязан к аккаунту", NexogramCollectibleCardFormatter.formatAssignedLabel("   "));
        assertEquals("Не указано", NexogramCollectibleCardFormatter.formatPurchaseDate(-100, TimeZone.getTimeZone("UTC")));
        assertEquals("5.01", NexogramCollectibleCardFormatter.formatPrice("  TON   5.01  ", "   "));
        assertEquals("fragment.com", NexogramCollectibleCardFormatter.formatOwnerValue("", "", "not-a-valid-url"));
    }

    @Test
    public void collectibleUrlAndHex_validateCleanly() {
        assertTrue(NexogramCollectibleCardFormatter.isValidFragmentUrl("https://fragment.com/username/plackys"));
        assertTrue(NexogramCollectibleCardFormatter.isValidFragmentUrl("http://t.me/nft/plackys"));
        assertFalse(NexogramCollectibleCardFormatter.isValidFragmentUrl("https://example.com/test"));
        assertFalse(NexogramCollectibleCardFormatter.isValidFragmentUrl(null));

        assertEquals("#141519", NexogramCollectibleCardFormatter.formatColorHex(0xFF141519));
        assertEquals("#8E24AA", NexogramCollectibleCardFormatter.formatColorHex(0xFF8E24AA));
    }

    @Test
    public void collectibleStatusColor_overridesDefaultProfileColorWhenPresent() {
        assertEquals(0xFF3A6B88, NexogramCollectibleCardFormatter.resolveCardBaseColorWithCollectible(
                true, 0xFF3A6B88, true, 0xFF8E24AA));
        assertEquals(0xFF8E24AA, NexogramCollectibleCardFormatter.resolveCardBaseColorWithCollectible(
                false, 0, true, 0xFF8E24AA));
        assertEquals(0xFF141519, NexogramCollectibleCardFormatter.resolveCardBaseColorWithCollectible(
                false, 0, false, 0));
    }
}
