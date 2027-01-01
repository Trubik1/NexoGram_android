package com.radolyn.ayugram.nexogram;

import org.junit.Test;
import static org.junit.Assert.*;

public class NexogramUrlCleanerTest {
    @Test public void stripsTelegramBotReferralParamsAndKeepsLegitimateParams() {
        assertEquals("https://t.me/mybot", NexogramUrlCleaner.clean("https://t.me/mybot?start=ref123"));
        assertEquals("https://t.me/mybot/app", NexogramUrlCleaner.clean("https://t.me/mybot/app?startapp=abc"));
        assertEquals("https://t.me/durov/123?single",
                NexogramUrlCleaner.clean("https://t.me/durov/123?single&start=xyz"));
        assertEquals("https://t.me/mybot",
                NexogramUrlCleaner.clean("https://t.me/mybot?startattach=foo"));
    }

    @Test public void stripsWebTrackingParamsWhilePreservingSearchAndFragment() {
        assertEquals("https://example.com/item?id=42#specs",
                NexogramUrlCleaner.clean("https://example.com/item?utm_source=tg&id=42&fbclid=aaa&gclid=bbb#specs"));
        assertEquals("https://youtu.be/dQw4w9WgXcQ?t=10",
                NexogramUrlCleaner.clean("https://youtu.be/dQw4w9WgXcQ?si=track123&t=10"));
        assertEquals("https://example.com/page",
                NexogramUrlCleaner.clean("https://example.com/page?yclid=1&utm_campaign=x&igsh=y"));
    }

    @Test public void leavesCleanUrlsAndNonHttpSchemesUntouched() {
        assertEquals("https://example.com/docs?page=2&lang=ru",
                NexogramUrlCleaner.clean("https://example.com/docs?page=2&lang=ru"));
        assertEquals("tg://resolve?domain=durov",
                NexogramUrlCleaner.clean("tg://resolve?domain=durov"));
        assertEquals("mailto:test@example.com",
                NexogramUrlCleaner.clean("mailto:test@example.com"));
        assertNull(NexogramUrlCleaner.clean(null));
    }

    @Test public void validatesSafePreviewUrls() {
        assertTrue(NexogramUrlCleaner.isSafePreviewUrl("https://example.com/news"));
        assertTrue(NexogramUrlCleaner.isSafePreviewUrl("http://docs.example.org/a?b=1"));
        assertFalse(NexogramUrlCleaner.isSafePreviewUrl("javascript:alert(1)"));
        assertFalse(NexogramUrlCleaner.isSafePreviewUrl("file:///etc/passwd"));
        assertFalse(NexogramUrlCleaner.isSafePreviewUrl("http://localhost:8080/admin"));
        assertFalse(NexogramUrlCleaner.isSafePreviewUrl("http://127.0.0.1/secret"));
        assertFalse(NexogramUrlCleaner.isSafePreviewUrl("http://127.1/secret"));
        assertFalse(NexogramUrlCleaner.isSafePreviewUrl("http://2130706433/"));
        assertFalse(NexogramUrlCleaner.isSafePreviewUrl("http://0x7f000001/"));
        assertFalse(NexogramUrlCleaner.isSafePreviewUrl("http://0177.0.0.1/"));
        assertFalse(NexogramUrlCleaner.isSafePreviewUrl("http://10.0.0.1/"));
        assertFalse(NexogramUrlCleaner.isSafePreviewUrl("http://172.16.0.1/"));
        assertFalse(NexogramUrlCleaner.isSafePreviewUrl("http://192.168.1.1/"));
        assertFalse(NexogramUrlCleaner.isSafePreviewUrl("http://169.254.169.254/latest/meta-data"));
        assertFalse(NexogramUrlCleaner.isSafePreviewUrl("http://100.64.0.1/"));
        assertFalse(NexogramUrlCleaner.isSafePreviewUrl("http://[::ffff:127.0.0.1]/"));
        assertFalse(NexogramUrlCleaner.isSafePreviewUrl("http://[::ffff:7f00:1]/"));
        assertFalse(NexogramUrlCleaner.isSafePreviewUrl("http://[fc00::1]/"));
        assertFalse(NexogramUrlCleaner.isSafePreviewUrl("http://[fe80::1]/"));
        assertTrue(NexogramUrlCleaner.isSafePreviewUrl("http://1.1.1.1/"));
        assertTrue(NexogramUrlCleaner.isSafePreviewUrl("http://172.32.0.1/"));
        assertFalse(NexogramUrlCleaner.isSafePreviewUrl(""));
        assertFalse(NexogramUrlCleaner.isSafePreviewUrl("http://[::1]:8000"));
        assertFalse(NexogramUrlCleaner.isSafePreviewUrl("http://localhost./path"));
        assertFalse(NexogramUrlCleaner.isSafePreviewUrl("https://foo:password@example.org/"));
        assertFalse(NexogramUrlCleaner.isSafePreviewUrl("https://host:99999/"));
        assertFalse(NexogramUrlCleaner.isSafePreviewUrl("https://example.org\\@localhost"));
        assertTrue(NexogramUrlCleaner.isSafePreviewUrl("HTTPS://пример.рф/новости"));
        assertEquals("example.com", NexogramUrlCleaner.extractHost("https://www.Example.COM:443/path?x=1"));
    }
}
