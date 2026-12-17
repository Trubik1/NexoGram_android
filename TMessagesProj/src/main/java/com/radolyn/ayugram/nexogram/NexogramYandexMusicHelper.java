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
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;

/**
 * Yandex Music integration via OAuth token:
 * supports searching tracks, loading "Liked" ("Мне нравится") tracks,
 * resolving full MP3 stream URLs, playing with M3 wavy progress, viewing lyrics, and sharing to chat.
 */
public final class NexogramYandexMusicHelper {

    public interface SendCallback {
        void onSendTrack(String text);
    }

    private static final class YmTrack {
        final String id;
        final String title;
        final String artist;
        final String webUrl;
        final String durationLabel;

        YmTrack(String id, String title, String artist, String webUrl, String durationLabel) {
            this.id = id;
            this.title = title;
            this.artist = artist;
            this.webUrl = webUrl;
            this.durationLabel = durationLabel;
        }
    }

    private static final String YM_SALT = "XGRlBW9FXlekgbPrRHuSiA";

    private NexogramYandexMusicHelper() {
    }

    public static void open(Activity activity, SendCallback sendCallback) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;

        int bgColor = Theme.getColor(Theme.key_dialogBackground);
        int cardBg = Theme.getColor(Theme.key_windowBackgroundGray);
        int textColor = Theme.getColor(Theme.key_dialogTextBlack);
        int subColor = Theme.getColor(Theme.key_dialogTextGray3);
        int accent = 0xFFFFCC00;
        int onAccent = 0xFF141414;

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(AndroidUtilities.dp(18), AndroidUtilities.dp(18), AndroidUtilities.dp(18), AndroidUtilities.dp(14));
        NexogramM3Ui.applyLiquidGlassCard(root, bgColor, Theme.multAlpha(accent, 0.35f), 28);

        LinearLayout headerRow = new LinearLayout(activity);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView titleTv = new TextView(activity);
        titleTv.setText("Яндекс Музыка");
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18);
        titleTv.setTypeface(AndroidUtilities.bold());
        titleTv.setTextColor(textColor);
        titleTv.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        headerRow.addView(titleTv);

        TextView tokenBtn = new TextView(activity);
        tokenBtn.setText(NexogramConfig.getYandexMusicToken().isEmpty() ? "Войти (Токен)" : "Токен OK");
        tokenBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        tokenBtn.setTypeface(AndroidUtilities.bold());
        tokenBtn.setTextColor(onAccent);
        tokenBtn.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(6), AndroidUtilities.dp(12), AndroidUtilities.dp(6));
        NexogramM3Ui.attachButtonMorph(tokenBtn, accent, 0, 0, 14, 7);
        headerRow.addView(tokenBtn);
        root.addView(headerRow);

        LinearLayout searchRow = new LinearLayout(activity);
        searchRow.setOrientation(LinearLayout.HORIZONTAL);
        searchRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams srLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        srLp.topMargin = AndroidUtilities.dp(10);
        searchRow.setLayoutParams(srLp);

        EditText queryInput = new EditText(activity);
        queryInput.setHint("Поиск в Яндекс Музыке...");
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
        searchBtn.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(10), AndroidUtilities.dp(14), AndroidUtilities.dp(10));
        NexogramM3Ui.attachButtonMorph(searchBtn, accent, 0, 0, 20, 10);
        searchRow.addView(searchBtn);
        root.addView(searchRow);

        TextView likesBtn = new TextView(activity);
        likesBtn.setText("Мои треки (Мне нравится)");
        likesBtn.setGravity(Gravity.CENTER);
        likesBtn.setTextColor(textColor);
        likesBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        likesBtn.setTypeface(AndroidUtilities.bold());
        likesBtn.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(9), AndroidUtilities.dp(14), AndroidUtilities.dp(9));
        NexogramM3Ui.attachButtonMorph(likesBtn, cardBg, Theme.multAlpha(subColor, 0.3f), 1, 16, 8);
        LinearLayout.LayoutParams lLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lLp.topMargin = AndroidUtilities.dp(8);
        likesBtn.setLayoutParams(lLp);
        root.addView(likesBtn);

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
                LinearLayout.LayoutParams.MATCH_PARENT, AndroidUtilities.dp(260));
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

        tokenBtn.setOnClickListener(v -> showTokenDialog(activity, () -> {
            tokenBtn.setText(NexogramConfig.getYandexMusicToken().isEmpty() ? "Войти (Токен)" : "Токен OK");
        }));

        searchBtn.setOnClickListener(v -> {
            String tok = NexogramConfig.getYandexMusicToken();
            if (TextUtils.isEmpty(tok)) {
                Toast.makeText(activity, "Сначала укажите OAuth-токен Яндекс Музыки", Toast.LENGTH_SHORT).show();
                showTokenDialog(activity, () -> tokenBtn.setText(NexogramConfig.getYandexMusicToken().isEmpty() ? "Войти (Токен)" : "Токен OK"));
                return;
            }
            String q = queryInput.getText().toString().trim();
            if (q.isEmpty()) return;
            AndroidUtilities.hideKeyboard(queryInput);
            loadTracksAsync(activity, resultsBox, wave, cardBg, textColor, subColor, accent, onAccent, playerHolder, sendCallback, dlgHolder[0], () -> searchYm(tok, q));
        });

        likesBtn.setOnClickListener(v -> {
            String tok = NexogramConfig.getYandexMusicToken();
            if (TextUtils.isEmpty(tok)) {
                Toast.makeText(activity, "Сначала укажите OAuth-токен Яндекс Музыки", Toast.LENGTH_SHORT).show();
                showTokenDialog(activity, () -> tokenBtn.setText(NexogramConfig.getYandexMusicToken().isEmpty() ? "Войти (Токен)" : "Токен OK"));
                return;
            }
            loadTracksAsync(activity, resultsBox, wave, cardBg, textColor, subColor, accent, onAccent, playerHolder, sendCallback, dlgHolder[0], () -> fetchLikedYm(tok));
        });

        dlg.show();
    }

    public static void showTokenDialog(Activity activity, Runnable onSaved) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        int bgColor = Theme.getColor(Theme.key_dialogBackground);
        int cardBg = Theme.getColor(Theme.key_windowBackgroundGray);
        int textColor = Theme.getColor(Theme.key_dialogTextBlack);
        int subColor = Theme.getColor(Theme.key_dialogTextGray3);
        int accent = 0xFFFFCC00;
        int onAccent = 0xFF141414;

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(18), AndroidUtilities.dp(20), AndroidUtilities.dp(16));
        NexogramM3Ui.applyLiquidGlassCard(root, bgColor, Theme.multAlpha(accent, 0.35f), 26);

        TextView title = new TextView(activity);
        title.setText("OAuth-токен Яндекс Музыки");
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        title.setTypeface(AndroidUtilities.bold());
        title.setTextColor(textColor);
        root.addView(title);

        TextView hint = new TextView(activity);
        hint.setText("Вставьте ваш OAuth-токен Яндекс Музыки (начинается с y0_...). Он хранится только локально на устройстве.");
        hint.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        hint.setTextColor(subColor);
        hint.setPadding(0, AndroidUtilities.dp(6), 0, AndroidUtilities.dp(12));
        root.addView(hint);

        EditText input = new EditText(activity);
        input.setHint("y0_AgAAAA...");
        input.setText(NexogramConfig.getYandexMusicToken());
        input.setTextColor(textColor);
        input.setHintTextColor(subColor);
        input.setSingleLine();
        input.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(10), AndroidUtilities.dp(12), AndroidUtilities.dp(10));
        NexogramM3Ui.applyLiquidGlassCard(input, cardBg, Theme.multAlpha(subColor, 0.35f), 14);
        root.addView(input);

        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.END);
        row.setPadding(0, AndroidUtilities.dp(14), 0, 0);

        final AlertDialog[] holder = new AlertDialog[1];

        TextView cancel = new TextView(activity);
        cancel.setText("Отмена");
        cancel.setTextColor(subColor);
        cancel.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        cancel.setTypeface(AndroidUtilities.bold());
        cancel.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(9), AndroidUtilities.dp(14), AndroidUtilities.dp(9));
        NexogramM3Ui.attachButtonMorph(cancel, cardBg, 0, 0, 18, 9);
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cLp.rightMargin = AndroidUtilities.dp(8);
        cancel.setLayoutParams(cLp);
        cancel.setOnClickListener(v -> {
            if (holder[0] != null) holder[0].dismiss();
        });
        row.addView(cancel);

        TextView save = new TextView(activity);
        save.setText("Сохранить");
        save.setTextColor(onAccent);
        save.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        save.setTypeface(AndroidUtilities.bold());
        save.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(9), AndroidUtilities.dp(16), AndroidUtilities.dp(9));
        NexogramM3Ui.attachButtonMorph(save, accent, 0, 0, 18, 9);
        save.setOnClickListener(v -> {
            NexogramConfig.setYandexMusicToken(input.getText().toString());
            if (holder[0] != null) holder[0].dismiss();
            if (onSaved != null) onSaved.run();
        });
        row.addView(save);
        root.addView(row);

        AlertDialog d = new AlertDialog.Builder(activity).setView(root).create();
        holder[0] = d;
        NexogramM3Ui.applyTransparentWindow(d);
        d.show();
    }

    private interface TrackLoader {
        List<YmTrack> load();
    }

    private static void loadTracksAsync(
            Activity activity, LinearLayout resultsBox, NexogramM3Ui.WavyProgressView wave,
            int cardBg, int textColor, int subColor, int accent, int onAccent,
            MediaPlayer[] playerHolder, SendCallback sendCallback, AlertDialog dlg, TrackLoader loader) {
        resultsBox.removeAllViews();
        wave.setVisibility(View.VISIBLE);
        wave.setActive(true);
        new Thread(() -> {
            List<YmTrack> tracks = loader.load();
            AndroidUtilities.runOnUIThread(() -> {
                wave.setActive(false);
                wave.setVisibility(View.GONE);
                if (tracks.isEmpty()) {
                    TextView empty = new TextView(activity);
                    empty.setText("Треки не найдены или неверный токен.");
                    empty.setTextColor(subColor);
                    empty.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
                    empty.setPadding(AndroidUtilities.dp(6), AndroidUtilities.dp(12), AndroidUtilities.dp(6), AndroidUtilities.dp(12));
                    resultsBox.addView(empty);
                    return;
                }
                for (YmTrack item : tracks) {
                    resultsBox.addView(createTrackCard(
                            activity, item, cardBg, textColor, subColor, accent, onAccent,
                            playerHolder, wave, sendCallback, dlg));
                }
            });
        }, "NexogramYmLoad").start();
    }

    private static View createTrackCard(
            Activity activity, YmTrack item, int cardBg, int textColor, int subColor, int accent, int onAccent,
            MediaPlayer[] playerHolder, NexogramM3Ui.WavyProgressView wave, SendCallback sendCallback, AlertDialog dlg) {
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(10), AndroidUtilities.dp(12), AndroidUtilities.dp(10));
        NexogramM3Ui.applyLiquidGlassCard(card, cardBg, Theme.multAlpha(subColor, 0.25f), 16);
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cLp.bottomMargin = AndroidUtilities.dp(8);
        card.setLayoutParams(cLp);

        TextView tTv = new TextView(activity);
        tTv.setText(item.title);
        tTv.setTextColor(textColor);
        tTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        tTv.setTypeface(AndroidUtilities.bold());
        tTv.setSingleLine();
        tTv.setEllipsize(TextUtils.TruncateAt.END);
        card.addView(tTv);

        TextView aTv = new TextView(activity);
        aTv.setText(item.artist + (TextUtils.isEmpty(item.durationLabel) ? "" : " · " + item.durationLabel));
        aTv.setTextColor(subColor);
        aTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        aTv.setSingleLine();
        aTv.setEllipsize(TextUtils.TruncateAt.END);
        card.addView(aTv);

        LinearLayout btnRow = new LinearLayout(activity);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setPadding(0, AndroidUtilities.dp(8), 0, 0);

        TextView playBtn = new TextView(activity);
        playBtn.setText("Слушать");
        playBtn.setTextColor(onAccent);
        playBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        playBtn.setTypeface(AndroidUtilities.bold());
        playBtn.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(6), AndroidUtilities.dp(12), AndroidUtilities.dp(6));
        NexogramM3Ui.attachButtonMorph(playBtn, accent, 0, 0, 14, 7);
        playBtn.setOnClickListener(v -> playYmTrack(activity, item, playerHolder, wave));
        btnRow.addView(playBtn);

        TextView lyricsBtn = new TextView(activity);
        lyricsBtn.setText("Текст");
        lyricsBtn.setTextColor(textColor);
        lyricsBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        lyricsBtn.setTypeface(AndroidUtilities.bold());
        lyricsBtn.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(6), AndroidUtilities.dp(12), AndroidUtilities.dp(6));
        NexogramM3Ui.attachButtonMorph(lyricsBtn, Color.TRANSPARENT, Theme.multAlpha(subColor, 0.5f), 1, 14, 7);
        LinearLayout.LayoutParams lyLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lyLp.leftMargin = AndroidUtilities.dp(6);
        lyricsBtn.setLayoutParams(lyLp);
        lyricsBtn.setOnClickListener(v -> NexogramLyricsHelper.showLyrics(activity, item.artist, item.title));
        btnRow.addView(lyricsBtn);

        if (sendCallback != null) {
            TextView sendBtn = new TextView(activity);
            sendBtn.setText("В чат");
            sendBtn.setTextColor(textColor);
            sendBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
            sendBtn.setTypeface(AndroidUtilities.bold());
            sendBtn.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(6), AndroidUtilities.dp(12), AndroidUtilities.dp(6));
            NexogramM3Ui.attachButtonMorph(sendBtn, Color.TRANSPARENT, Theme.multAlpha(subColor, 0.5f), 1, 14, 7);
            LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            sLp.leftMargin = AndroidUtilities.dp(6);
            sendBtn.setLayoutParams(sLp);
            sendBtn.setOnClickListener(v -> {
                sendCallback.onSendTrack(item.artist + " - " + item.title + "\n" + item.webUrl);
                if (dlg != null) dlg.dismiss();
            });
            btnRow.addView(sendBtn);
        }
        card.addView(btnRow);
        return card;
    }

    private static void playYmTrack(Activity activity, YmTrack item, MediaPlayer[] playerHolder, NexogramM3Ui.WavyProgressView wave) {
        String tok = NexogramConfig.getYandexMusicToken();
        if (TextUtils.isEmpty(tok)) return;
        wave.setVisibility(View.VISIBLE);
        wave.setIndeterminate(true);
        wave.setActive(true);
        new Thread(() -> {
            String streamUrl = resolveMp3Url(tok, item.id);
            AndroidUtilities.runOnUIThread(() -> {
                if (TextUtils.isEmpty(streamUrl)) {
                    wave.setActive(false);
                    wave.setVisibility(View.GONE);
                    Toast.makeText(activity, "Не удалось получить аудиопоток (проверьте токен)", Toast.LENGTH_SHORT).show();
                    return;
                }
                releasePlayer(playerHolder);
                try {
                    MediaPlayer mp = new MediaPlayer();
                    mp.setAudioAttributes(new AudioAttributes.Builder()
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .build());
                    mp.setDataSource(activity, Uri.parse(streamUrl));
                    mp.setOnPreparedListener(m -> {
                        m.start();
                        Toast.makeText(activity, "Играет: " + item.title, Toast.LENGTH_SHORT).show();
                    });
                    mp.setOnCompletionListener(m -> {
                        wave.setActive(false);
                        wave.setVisibility(View.GONE);
                    });
                    mp.setOnErrorListener((m, what, extra) -> {
                        wave.setActive(false);
                        wave.setVisibility(View.GONE);
                        return true;
                    });
                    playerHolder[0] = mp;
                    mp.prepareAsync();
                } catch (Throwable t) {
                    FileLog.e(t);
                    wave.setActive(false);
                    wave.setVisibility(View.GONE);
                }
            });
        }, "NexogramYmStream").start();
    }

    private static void releasePlayer(MediaPlayer[] holder) {
        if (holder != null && holder[0] != null) {
            try { holder[0].stop(); } catch (Throwable ignored) {}
            try { holder[0].release(); } catch (Throwable ignored) {}
            holder[0] = null;
        }
    }

    private static List<YmTrack> searchYm(String token, String query) {
        List<YmTrack> out = new ArrayList<>();
        try {
            String url = "https://api.music.yandex.net/search?text="
                    + URLEncoder.encode(query, "UTF-8") + "&type=track&page=0";
            String body = httpRequest("GET", url, token, null);
            if (TextUtils.isEmpty(body)) return out;
            JSONObject root = new JSONObject(body);
            JSONObject result = root.optJSONObject("result");
            if (result == null) return out;
            JSONObject tracks = result.optJSONObject("tracks");
            if (tracks == null) return out;
            JSONArray arr = tracks.optJSONArray("results");
            parseTrackArray(arr, out, 15);
        } catch (Throwable ignored) {
        }
        return out;
    }

    private static List<YmTrack> fetchLikedYm(String token) {
        List<YmTrack> out = new ArrayList<>();
        try {
            String statusBody = httpRequest("GET", "https://api.music.yandex.net/account/status", token, null);
            if (TextUtils.isEmpty(statusBody)) return out;
            JSONObject acc = new JSONObject(statusBody).optJSONObject("result");
            if (acc == null) return out;
            JSONObject accountObj = acc.optJSONObject("account");
            if (accountObj == null) return out;
            long uid = accountObj.optLong("uid", 0L);
            if (uid <= 0L) return out;

            String likesBody = httpRequest("GET", "https://api.music.yandex.net/users/" + uid + "/likes/tracks", token, null);
            if (TextUtils.isEmpty(likesBody)) return out;
            JSONObject lib = new JSONObject(likesBody).optJSONObject("result");
            if (lib == null) return out;
            JSONObject library = lib.optJSONObject("library");
            if (library == null) return out;
            JSONArray arr = library.optJSONArray("tracks");
            if (arr == null || arr.length() == 0) return out;

            StringBuilder ids = new StringBuilder();
            int lim = Math.min(20, arr.length());
            for (int i = 0; i < lim; i++) {
                JSONObject t = arr.optJSONObject(i);
                if (t == null) continue;
                String id = t.optString("id", "");
                if (!id.isEmpty()) {
                    if (ids.length() > 0) ids.append(",");
                    ids.append(id);
                }
            }
            if (ids.length() == 0) return out;
            String tracksBody = httpRequest("POST", "https://api.music.yandex.net/tracks", token, "track-ids=" + URLEncoder.encode(ids.toString(), "UTF-8"));
            if (TextUtils.isEmpty(tracksBody)) return out;
            JSONArray tracksArr = new JSONObject(tracksBody).optJSONArray("result");
            parseTrackArray(tracksArr, out, 20);
        } catch (Throwable ignored) {
        }
        return out;
    }

    private static void parseTrackArray(JSONArray arr, List<YmTrack> out, int max) {
        if (arr == null) return;
        for (int i = 0; i < Math.min(max, arr.length()); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            String id = o.optString("id", "");
            String title = o.optString("title", "").trim();
            JSONArray artists = o.optJSONArray("artists");
            String artist = "Яндекс Музыка";
            if (artists != null && artists.length() > 0) {
                JSONObject a0 = artists.optJSONObject(0);
                if (a0 != null) artist = a0.optString("name", artist);
            }
            long ms = o.optLong("durationMs", 0L);
            String dur = ms > 0 ? ((ms / 1000L) / 60L) + ":" + String.format(java.util.Locale.US, "%02d", (ms / 1000L) % 60L) : "";
            String webUrl = "https://music.yandex.ru/track/" + id;
            if (!id.isEmpty() && !title.isEmpty()) {
                out.add(new YmTrack(id, title, artist, webUrl, dur));
            }
        }
    }

    private static String resolveMp3Url(String token, String trackId) {
        try {
            String infoBody = httpRequest("GET", "https://api.music.yandex.net/tracks/" + trackId + "/download-info", token, null);
            if (TextUtils.isEmpty(infoBody)) return "";
            JSONArray arr = new JSONObject(infoBody).optJSONArray("result");
            if (arr == null || arr.length() == 0) return "";
            String bestUrl = "";
            int bestBr = -1;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                if (!"mp3".equalsIgnoreCase(o.optString("codec", ""))) continue;
                int br = o.optInt("bitrateInKbps", 0);
                if (br > bestBr) {
                    bestBr = br;
                    bestUrl = o.optString("downloadInfoUrl", "");
                }
            }
            if (bestUrl.isEmpty()) {
                bestUrl = arr.optJSONObject(0).optString("downloadInfoUrl", "");
            }
            if (bestUrl.isEmpty()) return "";
            String sep = bestUrl.contains("?") ? "&" : "?";
            String dlJson = httpRequest("GET", bestUrl + sep + "format=json", token, null);
            if (TextUtils.isEmpty(dlJson)) return "";
            JSONObject d = new JSONObject(dlJson);
            String host = d.optString("host", "");
            String path = d.optString("path", "");
            String ts = d.optString("ts", "");
            String s = d.optString("s", "");
            if (host.isEmpty() || path.isEmpty() || ts.isEmpty() || s.isEmpty()) return "";
            String raw = YM_SALT + (path.startsWith("/") ? path.substring(1) : path) + s;
            String sign = md5Hex(raw);
            return "https://" + host + "/get-mp3/" + sign + "/" + ts + path;
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static String md5Hex(String s) throws Exception {
        MessageDigest md = MessageDigest.getInstance("MD5");
        byte[] digest = md.digest(s.getBytes(StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        for (byte b : digest) {
            sb.append(String.format(java.util.Locale.US, "%02x", b & 0xff));
        }
        return sb.toString();
    }

    private static String httpRequest(String method, String urlStr, String token, String formBody) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setRequestMethod(method);
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(8000);
            conn.setRequestProperty("Authorization", "OAuth " + token);
            conn.setRequestProperty("User-Agent", "Yandex-Music-API");
            conn.setRequestProperty("X-Yandex-Music-Client", "YandexMusicAndroid/24023621");
            if (formBody != null) {
                conn.setDoOutput(true);
                conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
                try (OutputStream os = conn.getOutputStream()) {
                    os.write(formBody.getBytes(StandardCharsets.UTF_8));
                }
            }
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
