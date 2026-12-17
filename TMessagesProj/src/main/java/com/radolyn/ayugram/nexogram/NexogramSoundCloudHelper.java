package com.radolyn.ayugram.nexogram;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.ui.ActionBar.Theme;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Built-in SoundCloud / music search & preview helper inspired by mokaGram.
 * Searches SoundCloud public client tracks (with automatic iTunes preview fallback)
 * and lets the user preview tracks with an M3 Expressive wavy bar or send to chat.
 */
public final class NexogramSoundCloudHelper {

    public interface SendCallback {
        void onSendTrack(String text);
    }

    private static final class TrackItem {
        final String title;
        final String artist;
        final String streamUrl;
        final String webUrl;
        final String durationLabel;

        TrackItem(String title, String artist, String streamUrl, String webUrl, String durationLabel) {
            this.title = title;
            this.artist = artist;
            this.streamUrl = streamUrl;
            this.webUrl = webUrl;
            this.durationLabel = durationLabel;
        }
    }

    private static volatile String cachedScClientId = "";

    private NexogramSoundCloudHelper() {
    }

    public static void open(Activity activity, SendCallback sendCallback) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;

        int bgColor = Theme.getColor(Theme.key_dialogBackground);
        int cardBg = Theme.getColor(Theme.key_windowBackgroundGray);
        int textColor = Theme.getColor(Theme.key_dialogTextBlack);
        int subColor = Theme.getColor(Theme.key_dialogTextGray3);
        int accent = Theme.getColor(Theme.key_featuredStickers_addButton);
        int onAccent = Theme.getColor(Theme.key_featuredStickers_buttonText);

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(AndroidUtilities.dp(18), AndroidUtilities.dp(18), AndroidUtilities.dp(18), AndroidUtilities.dp(14));
        NexogramM3Ui.applyLiquidGlassCard(root, bgColor, Theme.multAlpha(accent, 0.25f), 28);

        TextView titleTv = new TextView(activity);
        titleTv.setText("Поиск музыки (SoundCloud)");
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18);
        titleTv.setTypeface(AndroidUtilities.bold());
        titleTv.setTextColor(textColor);
        root.addView(titleTv);

        LinearLayout searchRow = new LinearLayout(activity);
        searchRow.setOrientation(LinearLayout.HORIZONTAL);
        searchRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams srLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        srLp.topMargin = AndroidUtilities.dp(10);
        searchRow.setLayoutParams(srLp);

        EditText queryInput = new EditText(activity);
        queryInput.setHint("Трек или исполнитель...");
        queryInput.setTextColor(textColor);
        queryInput.setHintTextColor(subColor);
        queryInput.setSingleLine();
        queryInput.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(10), AndroidUtilities.dp(12), AndroidUtilities.dp(10));
        NexogramM3Ui.applyLiquidGlassCard(queryInput, cardBg, Theme.multAlpha(subColor, 0.35f), 16);
        LinearLayout.LayoutParams qLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        qLp.rightMargin = AndroidUtilities.dp(8);
        queryInput.setLayoutParams(qLp);
        searchRow.addView(queryInput);

        TextView searchBtn = new TextView(activity);
        searchBtn.setText("Найти");
        searchBtn.setTextColor(onAccent);
        searchBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
        searchBtn.setTypeface(AndroidUtilities.bold());
        searchBtn.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(10), AndroidUtilities.dp(16), AndroidUtilities.dp(10));
        NexogramM3Ui.attachButtonMorph(searchBtn, accent, 0, 0, 20, 10);
        searchRow.addView(searchBtn);
        root.addView(searchRow);

        NexogramM3Ui.WavyProgressView wave = new NexogramM3Ui.WavyProgressView(activity, accent, cardBg);
        wave.setIndeterminate(true);
        wave.setVisibility(View.GONE);
        LinearLayout.LayoutParams wLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, AndroidUtilities.dp(20));
        wLp.topMargin = AndroidUtilities.dp(8);
        wave.setLayoutParams(wLp);
        root.addView(wave);

        ScrollView scroll = new ScrollView(activity);
        LinearLayout.LayoutParams scLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, AndroidUtilities.dp(280));
        scLp.topMargin = AndroidUtilities.dp(10);
        scroll.setLayoutParams(scLp);

        LinearLayout resultsBox = new LinearLayout(activity);
        resultsBox.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(resultsBox);
        root.addView(scroll);

        final MediaPlayer[] playerHolder = new MediaPlayer[1];
        final AlertDialog[] dlgHolder = new AlertDialog[1];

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
        clLp.topMargin = AndroidUtilities.dp(10);
        closeBtn.setLayoutParams(clLp);
        closeBtn.setOnClickListener(v -> {
            if (dlgHolder[0] != null) dlgHolder[0].dismiss();
        });
        root.addView(closeBtn);

        AlertDialog dlg = new AlertDialog.Builder(activity)
                .setView(root)
                .create();
        dlgHolder[0] = dlg;
        dlg.setOnDismissListener(d -> releasePlayer(playerHolder));
        NexogramM3Ui.applyTransparentWindow(dlg);

        searchBtn.setOnClickListener(v -> {
            String q = queryInput.getText().toString().trim();
            if (q.isEmpty()) return;
            AndroidUtilities.hideKeyboard(queryInput);
            resultsBox.removeAllViews();
            wave.setVisibility(View.VISIBLE);
            wave.setActive(true);

            new Thread(() -> {
                List<TrackItem> tracks = searchTracks(q);
                AndroidUtilities.runOnUIThread(() -> {
                    wave.setActive(false);
                    wave.setVisibility(View.GONE);
                    if (tracks.isEmpty()) {
                        TextView empty = new TextView(activity);
                        empty.setText("Ничего не найдено. Попробуйте другой запрос.");
                        empty.setTextColor(subColor);
                        empty.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
                        empty.setPadding(AndroidUtilities.dp(6), AndroidUtilities.dp(12), AndroidUtilities.dp(6), AndroidUtilities.dp(12));
                        resultsBox.addView(empty);
                        return;
                    }
                    for (TrackItem item : tracks) {
                        resultsBox.addView(createTrackCard(
                                activity, item, cardBg, textColor, subColor, accent, onAccent,
                                playerHolder, wave, sendCallback, dlgHolder[0]));
                    }
                });
            }, "NexogramSoundCloudSearch").start();
        });

        dlg.show();
    }

    private static View createTrackCard(
            Context ctx, TrackItem item, int cardBg, int textColor, int subColor, int accent, int onAccent,
            MediaPlayer[] playerHolder, NexogramM3Ui.WavyProgressView wave, SendCallback sendCallback, AlertDialog dlg) {
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(10), AndroidUtilities.dp(12), AndroidUtilities.dp(10));
        NexogramM3Ui.applyLiquidGlassCard(card, cardBg, Theme.multAlpha(subColor, 0.25f), 16);
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cLp.bottomMargin = AndroidUtilities.dp(8);
        card.setLayoutParams(cLp);

        LinearLayout info = new LinearLayout(ctx);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView tTv = new TextView(ctx);
        tTv.setText(item.title);
        tTv.setTextColor(textColor);
        tTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
        tTv.setTypeface(AndroidUtilities.bold());
        tTv.setSingleLine();
        tTv.setEllipsize(TextUtils.TruncateAt.END);
        info.addView(tTv);

        TextView aTv = new TextView(ctx);
        aTv.setText(item.artist + (TextUtils.isEmpty(item.durationLabel) ? "" : " · " + item.durationLabel));
        aTv.setTextColor(subColor);
        aTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        aTv.setSingleLine();
        aTv.setEllipsize(TextUtils.TruncateAt.END);
        info.addView(aTv);
        card.addView(info);

        if (!TextUtils.isEmpty(item.streamUrl)) {
            TextView playBtn = new TextView(ctx);
            playBtn.setText("Слушать");
            playBtn.setTextColor(onAccent);
            playBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
            playBtn.setTypeface(AndroidUtilities.bold());
            playBtn.setPadding(AndroidUtilities.dp(11), AndroidUtilities.dp(7), AndroidUtilities.dp(11), AndroidUtilities.dp(7));
            NexogramM3Ui.attachButtonMorph(playBtn, accent, 0, 0, 14, 7);
            LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            pLp.leftMargin = AndroidUtilities.dp(6);
            playBtn.setLayoutParams(pLp);
            playBtn.setOnClickListener(v -> playPreview(ctx, item.streamUrl, playerHolder, wave));
            card.addView(playBtn);
        }

        if (sendCallback != null) {
            TextView sendBtn = new TextView(ctx);
            sendBtn.setText("В чат");
            sendBtn.setTextColor(textColor);
            sendBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
            sendBtn.setTypeface(AndroidUtilities.bold());
            sendBtn.setPadding(AndroidUtilities.dp(11), AndroidUtilities.dp(7), AndroidUtilities.dp(11), AndroidUtilities.dp(7));
            NexogramM3Ui.attachButtonMorph(sendBtn, Color.TRANSPARENT, Theme.multAlpha(subColor, 0.5f), 1, 14, 7);
            LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            sLp.leftMargin = AndroidUtilities.dp(6);
            sendBtn.setLayoutParams(sLp);
            sendBtn.setOnClickListener(v -> {
                String msg = item.artist + " - " + item.title + "\n" + item.webUrl;
                sendCallback.onSendTrack(msg);
                if (dlg != null) dlg.dismiss();
            });
            card.addView(sendBtn);
        }
        return card;
    }

    private static void playPreview(Context ctx, String url, MediaPlayer[] playerHolder, NexogramM3Ui.WavyProgressView wave) {
        releasePlayer(playerHolder);
        wave.setVisibility(View.VISIBLE);
        wave.setIndeterminate(true);
        wave.setActive(true);
        try {
            MediaPlayer mp = new MediaPlayer();
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .build());
            mp.setDataSource(ctx, Uri.parse(url));
            mp.setOnPreparedListener(m -> {
                m.start();
                Toast.makeText(ctx, "Воспроизведение...", Toast.LENGTH_SHORT).show();
            });
            mp.setOnCompletionListener(m -> {
                wave.setActive(false);
                wave.setVisibility(View.GONE);
            });
            mp.setOnErrorListener((m, what, extra) -> {
                wave.setActive(false);
                wave.setVisibility(View.GONE);
                Toast.makeText(ctx, "Не удалось воспроизвести трек", Toast.LENGTH_SHORT).show();
                return true;
            });
            playerHolder[0] = mp;
            mp.prepareAsync();
        } catch (Throwable t) {
            FileLog.e(t);
            wave.setActive(false);
            wave.setVisibility(View.GONE);
        }
    }

    private static void releasePlayer(MediaPlayer[] holder) {
        if (holder != null && holder[0] != null) {
            try {
                holder[0].stop();
            } catch (Throwable ignored) {
            }
            try {
                holder[0].release();
            } catch (Throwable ignored) {
            }
            holder[0] = null;
        }
    }

    private static List<TrackItem> searchTracks(String query) {
        List<TrackItem> sc = searchSoundCloud(query);
        if (!sc.isEmpty()) return sc;
        return searchItunesFallback(query);
    }

    private static List<TrackItem> searchSoundCloud(String query) {
        List<TrackItem> out = new ArrayList<>();
        try {
            String cid = resolveSoundCloudClientId();
            if (TextUtils.isEmpty(cid)) return out;
            String url = "https://api-v2.soundcloud.com/search/tracks?q="
                    + URLEncoder.encode(query, "UTF-8")
                    + "&client_id=" + URLEncoder.encode(cid, "UTF-8")
                    + "&limit=12";
            String body = httpGet(url);
            if (TextUtils.isEmpty(body)) return out;
            JSONObject root = new JSONObject(body);
            JSONArray col = root.optJSONArray("collection");
            if (col == null) return out;
            for (int i = 0; i < col.length(); i++) {
                JSONObject o = col.optJSONObject(i);
                if (o == null) continue;
                String title = o.optString("title", "").trim();
                JSONObject user = o.optJSONObject("user");
                String artist = user != null ? user.optString("username", "SoundCloud") : "SoundCloud";
                String webUrl = o.optString("permalink_url", "");
                long ms = o.optLong("duration", 0L);
                String dur = ms > 0 ? formatMs(ms) : "";
                if (!title.isEmpty() && !webUrl.isEmpty()) {
                    out.add(new TrackItem(title, artist, "", webUrl, dur));
                }
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    private static List<TrackItem> searchItunesFallback(String query) {
        List<TrackItem> out = new ArrayList<>();
        try {
            String url = "https://itunes.apple.com/search?term="
                    + URLEncoder.encode(query, "UTF-8")
                    + "&media=music&limit=12";
            String body = httpGet(url);
            if (TextUtils.isEmpty(body)) return out;
            JSONObject root = new JSONObject(body);
            JSONArray results = root.optJSONArray("results");
            if (results == null) return out;
            for (int i = 0; i < results.length(); i++) {
                JSONObject o = results.optJSONObject(i);
                if (o == null) continue;
                String title = o.optString("trackName", "").trim();
                String artist = o.optString("artistName", "Artist").trim();
                String stream = o.optString("previewUrl", "");
                String web = o.optString("trackViewUrl", stream);
                long ms = o.optLong("trackTimeMillis", 0L);
                if (!title.isEmpty()) {
                    out.add(new TrackItem(title, artist, stream, web, ms > 0 ? formatMs(ms) : "0:30"));
                }
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    private static String resolveSoundCloudClientId() {
        if (!TextUtils.isEmpty(cachedScClientId)) return cachedScClientId;
        try {
            String html = httpGet("https://soundcloud.com/");
            if (TextUtils.isEmpty(html)) return "";
            Matcher m = Pattern.compile("https://a-v2\\.sndcdn\\.com/assets/[^\"']+\\.js").matcher(html);
            List<String> scripts = new ArrayList<>();
            while (m.find()) scripts.add(m.group());
            for (int i = scripts.size() - 1; i >= Math.max(0, scripts.size() - 4); i--) {
                String js = httpGet(scripts.get(i));
                if (TextUtils.isEmpty(js)) continue;
                Matcher cm = Pattern.compile("client_id\\s*:\\s*\"([A-Za-z0-9]{20,40})\"").matcher(js);
                if (cm.find()) {
                    cachedScClientId = cm.group(1);
                    return cachedScClientId;
                }
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    private static String formatMs(long ms) {
        long sec = ms / 1000L;
        return (sec / 60L) + ":" + String.format(java.util.Locale.US, "%02d", sec % 60L);
    }

    private static String httpGet(String urlStr) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setConnectTimeout(7000);
            conn.setReadTimeout(7000);
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 Nexogram");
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
