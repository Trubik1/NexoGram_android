package com.radolyn.ayugram.nexogram;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;

/** Only contact the configured API. Media URLs never come from the message itself. */
public final class NexogramArchiveEndpoint {
    private NexogramArchiveEndpoint() {}

    static String server(String value) {
        String base = value.trim();
        while (base.endsWith("/")) base = base.substring(0, base.length() - 1);
        URI uri = URI.create(base);
        String host = uri.getHost();
        boolean local = "localhost".equalsIgnoreCase(host) || "127.0.0.1".equals(host)
                || "[::1]".equals(host) || "10.0.2.2".equals(host);
        if (host == null || uri.getRawUserInfo() != null || uri.getRawQuery() != null || uri.getRawFragment() != null
                || !("https".equalsIgnoreCase(uri.getScheme()) || (local && "http".equalsIgnoreCase(uri.getScheme())))) {
            throw new IllegalArgumentException("Invalid archive address");
        }
        return base;
    }

    static String page(String base, long owner, long since) {
        if (owner < 0 || since < 0) throw new IllegalArgumentException();
        return server(base) + "/api/v1/sync?owner_user_id=" + owner + "&since=" + since
                + "&limit=" + NexogramArchiveSync.LIMIT;
    }

    static String media(String base, long owner, long dialog, int message) {
        if (owner <= 0 || dialog == 0 || message <= 0) throw new IllegalArgumentException();
        return server(base) + "/api/v1/media/" + dialog + "/" + message + "?owner_user_id=" + owner;
    }

    static boolean matchesOwner(long owner, String header) {
        return owner > 0 && Long.toString(owner).equals(header);
    }

    static byte[] read(InputStream stream, long length, int max) throws IOException {
        if (length > max) throw new IOException("Archive response too large");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int n;
        while ((n = stream.read(buffer)) != -1) {
            if (n > max - out.size()) throw new IOException("Archive response too large");
            out.write(buffer, 0, n);
        }
        return out.toByteArray();
    }
}
