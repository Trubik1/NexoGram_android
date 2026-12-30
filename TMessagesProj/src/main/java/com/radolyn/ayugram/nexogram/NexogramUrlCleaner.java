package com.radolyn.ayugram.nexogram;

import java.net.IDN;
import java.net.URI;
import java.net.URL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Pure URL cleaner for Nexogram "No Referral" (#1402):
 * strips bot referral parameters (?start, ?startapp, ?startattach, ref) and common
 * web tracking parameters (utm_*, fbclid, gclid, yclid, mc_eid, si, igsh, etc.)
 * while preserving legitimate query parameters and URL fragments.
 */
public final class NexogramUrlCleaner {

    private static final Set<String> TRACKING_PARAMS = new HashSet<>(Arrays.asList(
            "fbclid", "gclid", "gbraid", "wbraid", "yclid", "ysclid", "ymclid",
            "msclkid", "dclid", "twclid", "ttclid", "li_fat_id", "mc_cid", "mc_eid",
            "igshid", "igsh", "si", "ref", "ref_src", "ref_url", "spm", "feature",
            "mkt_tok", "vero_id", "_hsenc", "_hsmi", "rb_clickid", "s_kwcid"
    ));

    private static final Set<String> TELEGRAM_REF_PARAMS = new HashSet<>(Arrays.asList(
            "start", "startapp", "startattach", "startgroup", "startchannel", "referral", "ref"
    ));

    private static final Set<String> TELEGRAM_HOSTS = new HashSet<>(Arrays.asList(
            "t.me", "telegram.me", "telegram.dog", "www.t.me", "www.telegram.me"
    ));

    private NexogramUrlCleaner() {}

    public static String clean(String rawUrl) {
        if (rawUrl == null || rawUrl.isEmpty()) return rawUrl;
        String trimmed = rawUrl.trim();
        int schemeIdx = trimmed.indexOf("://");
        if (schemeIdx < 0) return rawUrl;
        String scheme = trimmed.substring(0, schemeIdx).toLowerCase(Locale.ROOT);
        if (!"http".equals(scheme) && !"https".equals(scheme)) return rawUrl;

        int hashIdx = trimmed.indexOf('#');
        String fragment = hashIdx >= 0 ? trimmed.substring(hashIdx) : "";
        String withoutHash = hashIdx >= 0 ? trimmed.substring(0, hashIdx) : trimmed;

        int qIdx = withoutHash.indexOf('?');
        if (qIdx < 0 || qIdx == withoutHash.length() - 1) return rawUrl;

        String base = withoutHash.substring(0, qIdx);
        String query = withoutHash.substring(qIdx + 1);
        String host = extractHost(base);
        boolean isTelegram = TELEGRAM_HOSTS.contains(host);

        String[] parts = query.split("&");
        List<String> kept = new ArrayList<>(parts.length);
        boolean changed = false;

        for (String part : parts) {
            if (part.isEmpty()) {
                changed = true;
                continue;
            }
            int eq = part.indexOf('=');
            String key = (eq >= 0 ? part.substring(0, eq) : part).toLowerCase(Locale.ROOT);
            if (shouldStrip(key, isTelegram)) {
                changed = true;
                continue;
            }
            kept.add(part);
        }

        if (!changed) return rawUrl;
        if (kept.isEmpty()) return base + fragment;
        StringBuilder sb = new StringBuilder(base.length() + query.length() + fragment.length() + 1);
        sb.append(base).append('?');
        for (int i = 0; i < kept.size(); i++) {
            if (i > 0) sb.append('&');
            sb.append(kept.get(i));
        }
        sb.append(fragment);
        return sb.toString();
    }

    private static boolean shouldStrip(String lowerKey, boolean isTelegram) {
        if (lowerKey.startsWith("utm_") || lowerKey.startsWith("ycl_") || lowerKey.startsWith("mtm_")) {
            return true;
        }
        if (TRACKING_PARAMS.contains(lowerKey)) {
            return true;
        }
        return isTelegram && TELEGRAM_REF_PARAMS.contains(lowerKey);
    }

    public static boolean isSafePreviewUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.isEmpty()) return false;
        try {
            URI uri = URI.create(rawUrl.trim());
            if (!"https".equalsIgnoreCase(uri.getScheme()) && !"http".equalsIgnoreCase(uri.getScheme())) return false;
            String authority = uri.getRawAuthority();
            if (authority == null || authority.indexOf('@') >= 0 || authority.indexOf('%') >= 0) return false;
            URL address = uri.toURL();
            if (address.getPort() > 65535) return false;
            String host = address.getHost();
            if (host.startsWith("[")) {
                return !host.equals("[::1]") && !host.equals("[::]") && !host.equals("[0:0:0:0:0:0:0:1]");
            }
            host = IDN.toASCII(host, IDN.USE_STD3_ASCII_RULES).toLowerCase(Locale.ROOT);
            if (host.endsWith(".")) host = host.substring(0, host.length() - 1);
            return !host.isEmpty() && !host.equals("localhost") && !host.endsWith(".localhost")
                    && !host.equals("127") && !host.startsWith("127.") && !host.equals("0.0.0.0")
                    && !host.endsWith(".local");
        } catch (IllegalArgumentException | java.net.MalformedURLException ignored) {
            return false;
        }
    }

    public static String extractHost(String url) {
        if (url == null) return "";
        try {
            String host = URI.create(url.trim()).toURL().getHost().toLowerCase(Locale.ROOT);
            return host.startsWith("www.") ? host.substring(4) : host;
        } catch (IllegalArgumentException | java.net.MalformedURLException ignored) {
            return "";
        }
    }
}
