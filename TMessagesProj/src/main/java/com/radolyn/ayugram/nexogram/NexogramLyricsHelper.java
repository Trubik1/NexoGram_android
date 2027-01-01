package com.radolyn.ayugram.nexogram;

import android.app.Activity;
import android.app.AlertDialog;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessageObject;
import org.telegram.ui.ActionBar.Theme;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * Fetches song lyrics from lrclib.net without an API key and displays them in an M3 Expressive card.
 */
public final class NexogramLyricsHelper {

    private NexogramLyricsHelper() {
    }

    public static void showLyrics(Activity activity, MessageObject playing) {
        if (activity == null || playing == null || activity.isFinishing() || activity.isDestroyed()) return;
        String rawTitle = playing.getMusicTitle();
        String rawAuthor = playing.getMusicAuthor();
        showLyrics(activity, rawAuthor != null ? rawAuthor.trim() : "", rawTitle != null ? rawTitle.trim() : "");
    }

    public static void showLyrics(Activity activity, String rawAuthor, String rawTitle) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;

        final String title = rawTitle != null ? rawTitle.trim() : "";
        final String author = rawAuthor != null ? rawAuthor.trim() : "";

        int bgColor = Theme.getColor(Theme.key_dialogBackground);
        int cardBg = Theme.getColor(Theme.key_windowBackgroundGray);
        int textColor = Theme.getColor(Theme.key_dialogTextBlack);
        int subColor = Theme.getColor(Theme.key_dialogTextGray3);
        int accent = Theme.getColor(Theme.key_featuredStickers_addButton);

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(18), AndroidUtilities.dp(20), AndroidUtilities.dp(14));
        NexogramM3Ui.applyLiquidGlassCard(root, bgColor, Theme.multAlpha(accent, 0.25f), 28);

        TextView header = new TextView(activity);
        header.setText(TextUtils.isEmpty(title) ? "Текст песни" : title);
        header.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18);
        header.setTypeface(AndroidUtilities.bold());
        header.setTextColor(textColor);
        header.setSingleLine();
        header.setEllipsize(TextUtils.TruncateAt.END);
        root.addView(header);

        TextView sub = new TextView(activity);
        sub.setText(TextUtils.isEmpty(author) ? "Поиск текста через lrclib.net..." : author);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        sub.setTextColor(subColor);
        sub.setPadding(0, AndroidUtilities.dp(2), 0, AndroidUtilities.dp(10));
        root.addView(sub);

        NexogramM3Ui.WavyProgressView wave = new NexogramM3Ui.WavyProgressView(activity, accent, cardBg);
        wave.setIndeterminate(true);
        LinearLayout.LayoutParams wLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, AndroidUtilities.dp(20));
        wLp.bottomMargin = AndroidUtilities.dp(8);
        wave.setLayoutParams(wLp);
        root.addView(wave);

        ScrollView scroll = new ScrollView(activity);
        LinearLayout.LayoutParams scLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, AndroidUtilities.dp(320));
        scroll.setLayoutParams(scLp);

        TextView lyricsTv = new TextView(activity);
        lyricsTv.setText("Загрузка текста...");
        lyricsTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14.5f);
        lyricsTv.setTextColor(textColor);
        lyricsTv.setLineSpacing(AndroidUtilities.dp(4), 1.0f);
        lyricsTv.setTextIsSelectable(true);
        scroll.addView(lyricsTv);
        root.addView(scroll);

        final AlertDialog[] holder = new AlertDialog[1];
        TextView closeBtn = new TextView(activity);
        closeBtn.setText("Закрыть");
        closeBtn.setGravity(Gravity.CENTER);
        closeBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        closeBtn.setTypeface(AndroidUtilities.bold());
        closeBtn.setTextColor(textColor);
        closeBtn.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(10), AndroidUtilities.dp(16), AndroidUtilities.dp(10));
        NexogramM3Ui.attachButtonMorph(closeBtn, cardBg, 0, 0, 20, 10);
        LinearLayout.LayoutParams clLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clLp.topMargin = AndroidUtilities.dp(12);
        closeBtn.setLayoutParams(clLp);
        closeBtn.setOnClickListener(v -> {
            if (holder[0] != null) holder[0].dismiss();
        });
        root.addView(closeBtn);

        AlertDialog dlg = new AlertDialog.Builder(activity)
                .setView(root)
                .create();
        holder[0] = dlg;
        NexogramM3Ui.applyTransparentWindow(dlg);
        dlg.show();

        new Thread(() -> {
            String result = fetchLyrics(author, title);
            AndroidUtilities.runOnUIThread(() -> {
                wave.setActive(false);
                wave.setVisibility(View.GONE);
                if (TextUtils.isEmpty(result)) {
                    lyricsTv.setText("Текст для этого трека не найден.");
                } else {
                    lyricsTv.setText(result);
                }
            });
        }, "NexogramLyricsFetch").start();
    }

    private static String fetchLyrics(String artist, String title) {
        if (TextUtils.isEmpty(title)) return "";
        try {
            if (!TextUtils.isEmpty(artist)) {
                String getUrl = "https://lrclib.net/api/get?artist_name="
                        + URLEncoder.encode(artist, "UTF-8")
                        + "&track_name=" + URLEncoder.encode(title, "UTF-8");
                String body = httpGet(getUrl);
                if (!TextUtils.isEmpty(body)) {
                    JSONObject obj = new JSONObject(body);
                    String plain = obj.optString("plainLyrics", "").trim();
                    if (!plain.isEmpty()) return plain;
                    String synced = obj.optString("syncedLyrics", "").trim();
                    if (!synced.isEmpty()) return stripTimestamps(synced);
                }
            }
            String q = TextUtils.isEmpty(artist) ? title : (artist + " " + title);
            String searchUrl = "https://lrclib.net/api/search?q=" + URLEncoder.encode(q, "UTF-8");
            String searchBody = httpGet(searchUrl);
            if (!TextUtils.isEmpty(searchBody)) {
                JSONArray arr = new JSONArray(searchBody);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    String plain = o.optString("plainLyrics", "").trim();
                    if (!plain.isEmpty()) return plain;
                    String synced = o.optString("syncedLyrics", "").trim();
                    if (!synced.isEmpty()) return stripTimestamps(synced);
                }
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    private static String stripTimestamps(String synced) {
        return synced.replaceAll("\\[\\d{2}:\\d{2}\\.\\d{2,3}\\]\\s*", "").trim();
    }

    private static String httpGet(String urlStr) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setConnectTimeout(7000);
            conn.setReadTimeout(7000);
            conn.setRequestProperty("User-Agent", "Nexogram-Android/1.0");
            if (conn.getResponseCode() >= 400) return "";
            try (InputStream in = conn.getInputStream(); ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
                byte[] buf = new byte[8192];
                int r;
                while ((r = in.read(buf)) != -1) {
                    bos.write(buf, 0, r);
                }
                return bos.toString(StandardCharsets.UTF_8.name());
            }
        } catch (Throwable ignored) {
            return "";
        } finally {
            if (conn != null) conn.disconnect();
        }
    }
}
