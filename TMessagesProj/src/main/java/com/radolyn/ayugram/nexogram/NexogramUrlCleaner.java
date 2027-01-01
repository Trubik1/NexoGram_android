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
            if (host.startsWith("[") && host.endsWith("]")) {
                return isSafeIpv6Literal(host.substring(1, host.length() - 1));
            }
            host = IDN.toASCII(host, IDN.USE_STD3_ASCII_RULES).toLowerCase(Locale.ROOT);
            if (host.endsWith(".")) host = host.substring(0, host.length() - 1);
            if (host.isEmpty() || host.equals("localhost") || host.endsWith(".localhost") || host.endsWith(".local")) {
                return false;
            }
            long ipv4 = parseIpv4Literal(host);
            if (ipv4 >= 0) {
                return isPublicIpv4(ipv4);
            }
            return true;
        } catch (IllegalArgumentException | java.net.MalformedURLException ignored) {
            return false;
        }
    }

    /** Parses dotted, shorthand, octal, hex, or decimal IPv4 literals without DNS lookup. Returns -1 if not an IPv4 literal. */
    private static long parseIpv4Literal(String host) {
        String[] parts = host.split("\\.", -1);
        if (parts.length < 1 || parts.length > 4) return -1;
        long[] vals = new long[parts.length];
        for (int i = 0; i < parts.length; i++) {
            String p = parts[i];
            if (p.isEmpty()) return -1;
            long v;
            try {
                if (p.startsWith("0x") || p.startsWith("0X")) {
                    if (p.length() <= 2) return -1;
                    v = Long.parseLong(p.substring(2), 16);
                } else if (p.length() > 1 && p.startsWith("0")) {
                    v = Long.parseLong(p.substring(1), 8);
                } else {
                    v = Long.parseLong(p, 10);
                }
            } catch (NumberFormatException ignored) {
                return -1;
            }
            if (v < 0) return -1;
            vals[i] = v;
        }
        int last = parts.length - 1;
        for (int i = 0; i < last; i++) {
            if (vals[i] > 255) return -1;
        }
        long maxLast = 1L << (8 * (4 - last));
        if (vals[last] >= maxLast) return -1;
        long result = vals[last];
        for (int i = 0; i < last; i++) {
            result |= vals[i] << (8 * (3 - i));
        }
        return result & 0xFFFFFFFFL;
    }

    private static boolean isPublicIpv4(long ip) {
        int a = (int) ((ip >>> 24) & 0xFF);
        int b = (int) ((ip >>> 16) & 0xFF);
        if (a == 0 || a == 10 || a == 127) return false;
        if (a == 100 && b >= 64 && b <= 127) return false;   // CGNAT 100.64.0.0/10
        if (a == 169 && b == 254) return false;              // Link-local 169.254.0.0/16
        if (a == 172 && b >= 16 && b <= 31) return false;    // RFC1918 172.16.0.0/12
        if (a == 192 && b == 168) return false;              // RFC1918 192.168.0.0/16
        if (a >= 224) return false;                          // Multicast / reserved
        return true;
    }

    private static boolean isSafeIpv6Literal(String raw) {
        int zone = raw.indexOf('%');
        if (zone >= 0) return false;
        int[] groups = new int[8];
        String addr = raw.toLowerCase(Locale.ROOT);
        int lastColon = addr.lastIndexOf(':');
        String ipv4Tail = (lastColon >= 0 && addr.indexOf('.', lastColon) >= 0)
                ? addr.substring(lastColon + 1) : null;
        if (ipv4Tail != null) {
            long tailIp = parseIpv4Literal(ipv4Tail);
            if (tailIp < 0) return false;
            addr = addr.substring(0, lastColon + 1)
                    + Integer.toHexString((int) ((tailIp >>> 16) & 0xFFFF)) + ":"
                    + Integer.toHexString((int) (tailIp & 0xFFFF));
        }
        String[] halves = addr.split("::", -1);
        if (halves.length > 2) return false;
        try {
            String[] left = halves[0].isEmpty() ? new String[0] : halves[0].split(":", -1);
            String[] right = halves.length == 2 && !halves[1].isEmpty() ? halves[1].split(":", -1) : new String[0];
            if (halves.length == 1 && left.length != 8) return false;
            if (halves.length == 2 && left.length + right.length >= 8) return false;
            int idx = 0;
            for (String g : left) groups[idx++] = Integer.parseInt(g, 16);
            int rStart = 8 - right.length;
            for (int i = 0; i < right.length; i++) groups[rStart + i] = Integer.parseInt(right[i], 16);
        } catch (NumberFormatException ignored) {
            return false;
        }
        boolean allZeroFirst5 = groups[0] == 0 && groups[1] == 0 && groups[2] == 0 && groups[3] == 0 && groups[4] == 0;
        // Unspecified (::), loopback (::1), IPv4-compatible (::a.b.c.d)
        if (allZeroFirst5 && groups[5] == 0) {
            if (groups[6] == 0 && (groups[7] == 0 || groups[7] == 1)) return false;
            long embedded = ((groups[6] & 0xFFFFL) << 16) | (groups[7] & 0xFFFFL);
            return isPublicIpv4(embedded);
        }
        // IPv4-mapped (::ffff:a.b.c.d)
        if (allZeroFirst5 && groups[5] == 0xFFFF) {
            long embedded = ((groups[6] & 0xFFFFL) << 16) | (groups[7] & 0xFFFFL);
            return isPublicIpv4(embedded);
        }
        int g0 = groups[0];
        if ((g0 & 0xFE00) == 0xFC00) return false; // ULA fc00::/7
        if ((g0 & 0xFFC0) == 0xFE80) return false; // Link-local fe80::/10
        if ((g0 & 0xFF00) == 0xFF00) return false; // Multicast ff00::/8
        return true;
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
