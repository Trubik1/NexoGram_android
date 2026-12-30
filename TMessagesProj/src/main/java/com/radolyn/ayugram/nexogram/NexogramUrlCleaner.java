package com.radolyn.ayugram.nexogram;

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
        String trimmed = rawUrl.trim().toLowerCase(Locale.ROOT);
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) return false;
        String host = extractHost(rawUrl.trim());
        if (host.isEmpty()) return false;
        if ("localhost".equals(host) || "127.0.0.1".equals(host) || "::1".equals(host)
                || host.endsWith(".local")) {
            return false;
        }
        return true;
    }

    public static String extractHost(String url) {
        if (url == null) return "";
        int schemeIdx = url.indexOf("://");
        int start = schemeIdx >= 0 ? schemeIdx + 3 : 0;
        int end = url.length();
        for (int i = start; i < url.length(); i++) {
            char c = url.charAt(i);
            if (c == '/' || c == '?' || c == '#' || c == ':') {
                end = i;
                break;
            }
        }
        String host = url.substring(start, end).toLowerCase(Locale.ROOT);
        if (host.startsWith("www.")) {
            host = host.substring(4);
        }
        int at = host.lastIndexOf('@');
        if (at >= 0) host = host.substring(at + 1);
        return host;
    }
}
