package com.radolyn.ayugram.nexogram;

import android.app.AlertDialog;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.MessageObject;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.LaunchActivity;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class NexogramChatAiHelper {

    public interface ProgressListener {
        void onProgressChanged(boolean active, boolean completed, String title, float progress, String statusText);
    }

    private static final String NOTIFY_CHANNEL_ID = "nexogram_ai_analysis";
    private static final int NOTIFY_ID = 73055;

    private static volatile boolean analysisRunning = false;
    private static volatile boolean analysisCompleted = false;
    private static volatile boolean activeCancelled = false;
    private static volatile float analysisProgress = 0f;
    private static volatile String analysisTitle = "";
    private static volatile String analysisStatusText = "";
    private static volatile long analysisDialogId = 0L;
    private static volatile long lastNotifUpdateMs = 0L;
    private static volatile int lastNotifPct = -1;

    private static volatile long lastCompletedDialogId = 0L;
    private static volatile String lastCompletedTitle = "";
    private static volatile String lastCompletedReport = "";
    private static volatile int lastCompletedMsgCount = 0;
    private static volatile int lastCompletedMyCount = 0;
    private static volatile int lastCompletedOtherCount = 0;
    private static volatile int[] lastCompletedHours = new int[24];
    private static volatile SavedReport lastCompletedReportObj = null;
    private static final java.util.concurrent.CopyOnWriteArrayList<ProgressListener> progressListeners = new java.util.concurrent.CopyOnWriteArrayList<>();

    public static final class PhraseStat {
        public final String text;
        public final int count;
        public PhraseStat(String text, int count) {
            this.text = text;
            this.count = count;
        }
    }

    public static final class ReportUpdate {
        public final long atMs;
        public final int addedMsgs;
        public final String text;
        public ReportUpdate(long atMs, int addedMsgs, String text) {
            this.atMs = atMs;
            this.addedMsgs = addedMsgs;
            this.text = text;
        }
    }

    public static final class SavedReport {
        public long dialogId;
        public int account;
        public String title;
        public long savedAtMs;
        public int lastMsgId;
        public int totalMsgs;
        public int myCount;
        public int otherCount;
        public long myChars;
        public long otherChars;
        public int[] hours = new int[24];
        public List<PhraseStat> myTopPhrases = new ArrayList<>();
        public List<PhraseStat> otherTopPhrases = new ArrayList<>();
        public String aiReport = "";
        public List<ReportUpdate> updates = new ArrayList<>();

        public JSONObject toJson() throws Exception {
            JSONObject o = new JSONObject();
            o.put("dialogId", dialogId);
            o.put("account", account);
            o.put("title", title != null ? title : "Чат");
            o.put("savedAtMs", savedAtMs);
            o.put("lastMsgId", lastMsgId);
            o.put("totalMsgs", totalMsgs);
            o.put("myCount", myCount);
            o.put("otherCount", otherCount);
            o.put("myChars", myChars);
            o.put("otherChars", otherChars);
            JSONArray hArr = new JSONArray();
            for (int i = 0; i < 24; i++) hArr.put(hours != null && i < hours.length ? hours[i] : 0);
            o.put("hours", hArr);
            o.put("myTopPhrases", phrasesToJson(myTopPhrases));
            o.put("otherTopPhrases", phrasesToJson(otherTopPhrases));
            o.put("aiReport", aiReport != null ? aiReport : "");
            JSONArray uArr = new JSONArray();
            if (updates != null) {
                for (ReportUpdate u : updates) {
                    JSONObject uo = new JSONObject();
                    uo.put("atMs", u.atMs);
                    uo.put("addedMsgs", u.addedMsgs);
                    uo.put("text", u.text != null ? u.text : "");
                    uArr.put(uo);
                }
            }
            o.put("updates", uArr);
            return o;
        }

        public static SavedReport fromJson(JSONObject o) {
            SavedReport r = new SavedReport();
            r.dialogId = o.optLong("dialogId", 0L);
            r.account = o.optInt("account", 0);
            r.title = o.optString("title", "Чат");
            r.savedAtMs = o.optLong("savedAtMs", 0L);
            r.lastMsgId = o.optInt("lastMsgId", 0);
            r.totalMsgs = o.optInt("totalMsgs", 0);
            r.myCount = o.optInt("myCount", 0);
            r.otherCount = o.optInt("otherCount", 0);
            r.myChars = o.optLong("myChars", 0L);
            r.otherChars = o.optLong("otherChars", 0L);
            JSONArray hArr = o.optJSONArray("hours");
            if (hArr != null) {
                for (int i = 0; i < Math.min(24, hArr.length()); i++) {
                    r.hours[i] = hArr.optInt(i, 0);
                }
            }
            r.myTopPhrases = phrasesFromJson(o.optJSONArray("myTopPhrases"));
            r.otherTopPhrases = phrasesFromJson(o.optJSONArray("otherTopPhrases"));
            r.aiReport = o.optString("aiReport", "");
            JSONArray uArr = o.optJSONArray("updates");
            if (uArr != null) {
                for (int i = 0; i < uArr.length(); i++) {
                    JSONObject uo = uArr.optJSONObject(i);
                    if (uo != null) {
                        r.updates.add(new ReportUpdate(uo.optLong("atMs", 0L), uo.optInt("addedMsgs", 0), uo.optString("text", "")));
                    }
                }
            }
            return r;
        }

        private static JSONArray phrasesToJson(List<PhraseStat> list) throws Exception {
            JSONArray arr = new JSONArray();
            if (list != null) {
                for (PhraseStat ps : list) {
                    JSONObject po = new JSONObject();
                    po.put("text", ps.text);
                    po.put("count", ps.count);
                    arr.put(po);
                }
            }
            return arr;
        }

        private static List<PhraseStat> phrasesFromJson(JSONArray arr) {
            List<PhraseStat> out = new ArrayList<>();
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject po = arr.optJSONObject(i);
                    if (po != null) {
                        String t = po.optString("text", "");
                        int c = po.optInt("count", 0);
                        if (!t.isEmpty() && c > 0) out.add(new PhraseStat(t, c));
                    }
                }
            }
            return out;
        }
    }

    private static File getReportFile(long dialogId) {
        Context app = ApplicationLoader.applicationContext;
        if (app == null) return null;
        File dir = new File(app.getFilesDir(), "nexogram_ai_reports");
        if (!dir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        return new File(dir, dialogId + ".json");
    }

    private static void saveReportToDisk(SavedReport report) {
        if (report == null || report.dialogId == 0L) return;
        try {
            File f = getReportFile(report.dialogId);
            if (f == null) return;
            byte[] data = report.toJson().toString().getBytes(StandardCharsets.UTF_8);
            try (FileOutputStream fos = new FileOutputStream(f)) {
                fos.write(data);
                fos.flush();
            }
        } catch (Throwable ignored) {}
    }

    private static SavedReport loadReportFromDisk(long dialogId) {
        if (dialogId == 0L) return null;
        try {
            File f = getReportFile(dialogId);
            if (f == null || !f.exists() || f.length() == 0L) return null;
            try (FileInputStream fis = new FileInputStream(f); ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
                byte[] buf = new byte[4096];
                int r;
                while ((r = fis.read(buf)) != -1) bos.write(buf, 0, r);
                JSONObject o = new JSONObject(new String(bos.toByteArray(), StandardCharsets.UTF_8));
                SavedReport rep = SavedReport.fromJson(o);
                if (TextUtils.isEmpty(rep.aiReport) && rep.totalMsgs <= 0) return null;
                return rep;
            }
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static List<PhraseStat> mergeTopPhrases(List<PhraseStat> base, Map<String, Integer> extra, int maxItems) {
        Map<String, Integer> merged = new HashMap<>();
        if (base != null) {
            for (PhraseStat ps : base) {
                merged.put(ps.text, merged.getOrDefault(ps.text, 0) + ps.count);
            }
        }
        if (extra != null) {
            for (Map.Entry<String, Integer> e : extra.entrySet()) {
                merged.put(e.getKey(), merged.getOrDefault(e.getKey(), 0) + e.getValue());
            }
        }
        List<Map.Entry<String, Integer>> sorted = new ArrayList<>(merged.entrySet());
        sorted.sort((a, b) -> b.getValue().compareTo(a.getValue()));
        List<PhraseStat> out = new ArrayList<>();
        for (int i = 0; i < Math.min(maxItems, sorted.size()); i++) {
            out.add(new PhraseStat(sorted.get(i).getKey(), sorted.get(i).getValue()));
        }
        return out;
    }

    private static int findPeakHour(int[] hours) {
        if (hours == null || hours.length == 0) return 0;
        int best = 0;
        for (int i = 1; i < Math.min(24, hours.length); i++) {
            if (hours[i] > hours[best]) best = i;
        }
        return best;
    }

    private static String formatReportForShare(SavedReport r) {
        StringBuilder sb = new StringBuilder();
        SimpleDateFormat sdf = new SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault());
        String peer = TextUtils.isEmpty(r.title) ? "Собеседник" : r.title;
        sb.append("ИИ-анализ переписки: ").append(peer).append("\n");
        if (r.savedAtMs > 0L) {
            sb.append("Сохранено: ").append(sdf.format(new Date(r.savedAtMs))).append("\n");
        }
        int total = Math.max(1, r.totalMsgs);
        int myPct = Math.round(r.myCount * 100f / total);
        int otherPct = 100 - myPct;
        int myAvg = r.myCount > 0 ? (int) (r.myChars / r.myCount) : 0;
        int otherAvg = r.otherCount > 0 ? (int) (r.otherChars / r.otherCount) : 0;
        sb.append("\nБаланс общения (").append(r.totalMsgs).append(" сообщ.):\n");
        sb.append("- Вы: ").append(r.myCount).append(" (").append(myPct).append("%, ср. ").append(myAvg).append(" симв.)\n");
        sb.append("- ").append(peer).append(": ").append(r.otherCount).append(" (").append(otherPct).append("%, ср. ").append(otherAvg).append(" симв.)\n");
        int peak = findPeakHour(r.hours);
        if (r.hours != null && r.hours[peak] > 0) {
            sb.append(String.format(Locale.getDefault(), "Пик активности: %02d:00–%02d:59 (%d сообщ.)\n", peak, peak, r.hours[peak]));
        }
        if (r.myTopPhrases != null && !r.myTopPhrases.isEmpty()) {
            sb.append("\nЧастые сообщения (Вы):\n");
            for (int i = 0; i < Math.min(5, r.myTopPhrases.size()); i++) {
                PhraseStat ps = r.myTopPhrases.get(i);
                sb.append("- «").append(ps.text).append("» — ").append(ps.count).append("×\n");
            }
        }
        if (r.otherTopPhrases != null && !r.otherTopPhrases.isEmpty()) {
            sb.append("\nЧастые сообщения (").append(peer).append("):\n");
            for (int i = 0; i < Math.min(5, r.otherTopPhrases.size()); i++) {
                PhraseStat ps = r.otherTopPhrases.get(i);
                sb.append("- «").append(ps.text).append("» — ").append(ps.count).append("×\n");
            }
        }
        if (!TextUtils.isEmpty(r.aiReport)) {
            sb.append("\n").append(r.aiReport.trim()).append("\n");
        }
        if (r.updates != null && !r.updates.isEmpty()) {
            sb.append("\nДополнения:\n");
            for (ReportUpdate u : r.updates) {
                sb.append("\n[").append(sdf.format(new Date(u.atMs))).append(" · +").append(u.addedMsgs).append(" сообщ.]\n");
                sb.append(u.text.trim()).append("\n");
            }
        }
        return sb.toString().trim();
    }

    private static void renderStatsCards(Context ctx, LinearLayout container, SavedReport r) {
        String peer = TextUtils.isEmpty(r.title) ? "Собеседник" : r.title;
        int total = Math.max(1, r.totalMsgs);
        int myPct = Math.round(r.myCount * 100f / total);
        int otherPct = 100 - myPct;
        int myAvg = r.myCount > 0 ? (int) (r.myChars / r.myCount) : 0;
        int otherAvg = r.otherCount > 0 ? (int) (r.otherChars / r.otherCount) : 0;

        LinearLayout balanceCard = makeCard(ctx, "#162130", "#26384F");
        balanceCard.addView(makeLabel(ctx, "Кто больше пишет (" + r.totalMsgs + " сообщ.)", 14, true, "#FFFFFF"));
        String winner = r.myCount > r.otherCount
                ? ("Больше пишете вы (+ " + (r.myCount - r.otherCount) + ")")
                : (r.otherCount > r.myCount ? ("Больше пишет " + peer + " (+ " + (r.otherCount - r.myCount) + ")") : "Поровну");
        balanceCard.addView(makeLabel(ctx, winner, 12, true, "#60B8FF"));
        balanceCard.addView(makeLabel(ctx,
                "Вы: " + r.myCount + " (" + myPct + "%, ср. " + myAvg + " симв.)  ·  " + peer + ": " + r.otherCount + " (" + otherPct + "%, ср. " + otherAvg + " симв.)",
                12, false, "#CBD5E1"));
        View balanceBar = new View(ctx) {
            @Override
            protected void onDraw(Canvas canvas) {
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                float w = getWidth();
                float h = getHeight();
                p.setColor(Color.parseColor("#A855F7"));
                canvas.drawRoundRect(new RectF(0, 0, w, h), h / 2f, h / 2f, p);
                p.setColor(Color.parseColor("#0A95FF"));
                canvas.drawRoundRect(new RectF(0, 0, w * (myPct / 100f), h), h / 2f, h / 2f, p);
            }
        };
        LinearLayout.LayoutParams bbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, AndroidUtilities.dp(10));
        bbLp.setMargins(0, AndroidUtilities.dp(8), 0, AndroidUtilities.dp(4));
        balanceBar.setLayoutParams(bbLp);
        balanceCard.addView(balanceBar);
        container.addView(balanceCard);

        // Hours activity chart
        final int[] hours = r.hours != null && r.hours.length == 24 ? r.hours : new int[24];
        final int peak = findPeakHour(hours);
        LinearLayout hourCard = makeCard(ctx, "#162130", "#26384F");
        hourCard.addView(makeLabel(ctx, "Время актива по часам (00:00 — 23:00)", 14, true, "#FFFFFF"));
        String peakHint = hours[peak] > 0
                ? String.format(Locale.getDefault(), "Пик: %02d:00–%02d:59 (%d сообщ.) · нажмите на столбец", peak, peak, hours[peak])
                : "Нажмите на столбец, чтобы увидеть детали часа";
        final TextView hourDetailTv = makeLabel(ctx, peakHint, 12, false, "#8BA0BC");
        final int[] selectedHour = new int[]{peak};
        final int totalHourMsgs = Math.max(1, r.totalMsgs);
        View hourView = new View(ctx) {
            @Override
            protected void onDraw(Canvas canvas) {
                int maxH = 1;
                for (int hVal : hours) if (hVal > maxH) maxH = hVal;
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                float w = getWidth();
                float h = getHeight();
                float step = w / 24f;
                float bw = Math.max(4f, step - 4f);
                for (int i = 0; i < 24; i++) {
                    float ratio = hours[i] / (float) maxH;
                    float bh = Math.max(4f, ratio * (h - 8));
                    if (i == selectedHour[0]) {
                        p.setColor(Color.parseColor("#38BDF8"));
                    } else if (hours[i] == maxH) {
                        p.setColor(Color.parseColor("#0A95FF"));
                    } else {
                        p.setColor(Color.parseColor("#255685"));
                    }
                    canvas.drawRoundRect(new RectF(i * step + 2, h - bh, i * step + 2 + bw, h), 4, 4, p);
                }
            }

            @Override
            public boolean onTouchEvent(android.view.MotionEvent event) {
                if (event.getAction() == android.view.MotionEvent.ACTION_DOWN || event.getAction() == android.view.MotionEvent.ACTION_MOVE) {
                    float w = Math.max(1f, getWidth());
                    int idx = Math.max(0, Math.min(23, (int) (event.getX() / (w / 24f))));
                    if (selectedHour[0] != idx) {
                        selectedHour[0] = idx;
                        int cnt = hours[idx];
                        int pct = Math.round(cnt * 100f / totalHourMsgs);
                        hourDetailTv.setText(String.format(Locale.getDefault(), "%02d:00–%02d:59 · %d сообщ. (%d%%)", idx, idx, cnt, pct));
                        invalidate();
                    }
                    return true;
                }
                return super.onTouchEvent(event);
            }
        };
        LinearLayout.LayoutParams hvLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, AndroidUtilities.dp(74));
        hvLp.setMargins(0, AndroidUtilities.dp(8), 0, AndroidUtilities.dp(6));
        hourView.setLayoutParams(hvLp);
        hourCard.addView(hourView);
        hourCard.addView(hourDetailTv);
        container.addView(hourCard);

        renderPhraseCard(ctx, container, "Ваши самые частые сообщения", r.myTopPhrases, "#38BDF8");
        renderPhraseCard(ctx, container, "Самые частые сообщения (" + peer + ")", r.otherTopPhrases, "#A855F7");
    }

    private static void renderPhraseCard(Context ctx, LinearLayout container, String title, List<PhraseStat> phrases, String barHex) {
        if (phrases == null || phrases.isEmpty()) return;
        LinearLayout phraseCard = makeCard(ctx, "#162130", "#26384F");
        phraseCard.addView(makeLabel(ctx, title, 14, true, "#FFFFFF"));
        int maxCnt = Math.max(1, phrases.get(0).count);
        for (int i = 0; i < Math.min(6, phrases.size()); i++) {
            PhraseStat ps = phrases.get(i);
            phraseCard.addView(makeLabel(ctx, "«" + ps.text + "» — " + ps.count + "×", 12, false, "#E2E8F0"));
            final float ratio = ps.count / (float) maxCnt;
            View bar = new View(ctx) {
                @Override
                protected void onDraw(Canvas canvas) {
                    Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                    p.setColor(Color.parseColor("#243447"));
                    canvas.drawRoundRect(new RectF(0, 0, getWidth(), getHeight()), 6, 6, p);
                    p.setColor(Color.parseColor(barHex));
                    canvas.drawRoundRect(new RectF(0, 0, getWidth() * ratio, getHeight()), 6, 6, p);
                }
            };
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, AndroidUtilities.dp(6));
            blp.setMargins(0, AndroidUtilities.dp(2), 0, AndroidUtilities.dp(6));
            bar.setLayoutParams(blp);
            phraseCard.addView(bar);
        }
        container.addView(phraseCard);
    }

    private static void renderSavedUpdates(Context ctx, LinearLayout container, SavedReport r) {
        if (r.updates == null || r.updates.isEmpty()) return;
        SimpleDateFormat sdf = new SimpleDateFormat("dd.MM HH:mm", Locale.getDefault());
        for (ReportUpdate u : r.updates) {
            LinearLayout c = makeCard(ctx, "#182438", "#38BDF8");
            c.addView(makeLabel(ctx, "Дополнение от " + sdf.format(new Date(u.atMs)) + " (+" + u.addedMsgs + " сообщ.)", 13, true, "#7DD3FC"));
            c.addView(makeLabel(ctx, u.text.trim(), 13, false, "#E2E8F0"));
            container.addView(c);
        }
    }

    public static void addProgressListener(ProgressListener l) {
        if (l != null && !progressListeners.contains(l)) {
            progressListeners.add(l);
            final boolean run = analysisRunning;
            final boolean comp = analysisCompleted;
            final String title = analysisTitle;
            final float prog = analysisProgress;
            final String st = analysisStatusText;
            AndroidUtilities.runOnUIThread(() -> {
                try {
                    l.onProgressChanged(run, comp, title, prog, st);
                } catch (Throwable ignored) {}
            });
        }
    }

    public static void removeProgressListener(ProgressListener l) {
        progressListeners.remove(l);
    }

    public static boolean isAnalysisRunning() {
        return analysisRunning;
    }

    public static boolean hasCompletedReport() {
        return analysisCompleted && !TextUtils.isEmpty(lastCompletedReport);
    }

    public static void cancelActiveAnalysis() {
        activeCancelled = true;
        analysisRunning = false;
        analysisCompleted = false;
        notifyProgress(false, false, "", 0f, "");
    }

    public static void showLiveProgressDialog(Context ctx) {
        if (ctx == null) return;
        if (!analysisRunning) {
            if (hasCompletedReport()) {
                openLastCompletedReport(ctx);
            }
            return;
        }
        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        int p18 = AndroidUtilities.dp(18);
        root.setPadding(p18, p18, p18, p18);

        TextView titleTv = makeLabel(ctx, "ИИ-анализ: " + (TextUtils.isEmpty(analysisTitle) ? "Чат" : analysisTitle), 18, true, "#FFFFFF");
        root.addView(titleTv);

        TextView statusTv = makeLabel(ctx, Math.round(analysisProgress * 100f) + "% · " + analysisStatusText, 13, false, "#94A3B8");
        statusTv.setPadding(0, AndroidUtilities.dp(4), 0, AndroidUtilities.dp(12));
        root.addView(statusTv);

        NexogramM3Ui.WavyProgressView wave = new NexogramM3Ui.WavyProgressView(
                ctx, Color.parseColor("#60B8FF"), Color.parseColor("#243447"));
        wave.setIndeterminate(false);
        wave.setProgress(analysisProgress);
        wave.setActive(true);
        LinearLayout.LayoutParams waveLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, AndroidUtilities.dp(20));
        waveLp.setMargins(0, 0, 0, AndroidUtilities.dp(14));
        root.addView(wave, waveLp);

        LinearLayout btns = new LinearLayout(ctx);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        Button stopBtn = new Button(ctx);
        stopBtn.setText("Стоп");
        stopBtn.setTextColor(Color.WHITE);
        stopBtn.setAllCaps(false);
        NexogramM3Ui.attachButtonMorph(stopBtn, Color.parseColor("#2B1A20"), 0, 0, 20, 10);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(0, AndroidUtilities.dp(42), 1f);
        sLp.setMargins(0, 0, AndroidUtilities.dp(6), 0);
        btns.addView(stopBtn, sLp);

        Button minBtn = new Button(ctx);
        minBtn.setText("Свернуть");
        minBtn.setTextColor(Color.WHITE);
        minBtn.setAllCaps(false);
        NexogramM3Ui.attachButtonMorph(minBtn, Color.parseColor("#0A95FF"), 0, 0, 20, 10);
        LinearLayout.LayoutParams mLp = new LinearLayout.LayoutParams(0, AndroidUtilities.dp(42), 1f);
        mLp.setMargins(AndroidUtilities.dp(6), 0, 0, 0);
        btns.addView(minBtn, mLp);
        root.addView(btns);

        AlertDialog dialog = new AlertDialog.Builder(ctx).setView(root).create();
        if (dialog.getWindow() != null) {
            GradientDrawable winBg = new GradientDrawable();
            winBg.setColor(Color.parseColor("#0E1621"));
            winBg.setCornerRadius(AndroidUtilities.dp(24));
            dialog.getWindow().setBackgroundDrawable(winBg);
        }

        final ProgressListener[] liveListenerHolder = new ProgressListener[1];
        liveListenerHolder[0] = (active, completed, title, progress, status) -> {
            if (!active && !completed) {
                if (dialog.isShowing()) {
                    try { dialog.dismiss(); } catch (Throwable ignored) {}
                }
                return;
            }
            if (completed) {
                if (dialog.isShowing()) {
                    try { dialog.dismiss(); } catch (Throwable ignored) {}
                    openLastCompletedReport(ctx);
                }
                return;
            }
            int pct = Math.round(progress * 100f);
            titleTv.setText("ИИ-анализ: " + (TextUtils.isEmpty(title) ? "Чат" : title));
            statusTv.setText(pct + "% · " + status);
            wave.setActive(true);
            wave.setProgress(progress);
        };
        addProgressListener(liveListenerHolder[0]);
        dialog.setOnDismissListener(d -> removeProgressListener(liveListenerHolder[0]));

        stopBtn.setOnClickListener(v -> {
            cancelActiveAnalysis();
            Toast.makeText(ctx, "Анализ остановлен", Toast.LENGTH_SHORT).show();
            dialog.dismiss();
        });
        minBtn.setOnClickListener(v -> dialog.dismiss());
        dialog.show();
    }

    public static void openLastCompletedReport(Context ctx) {
        openLastCompletedReport(ctx, null);
    }

    public static void openLastCompletedReport(Context ctx, Runnable onNewAnalysis) {
        if (ctx == null) return;
        SavedReport report = lastCompletedReportObj;
        if (report == null && lastCompletedDialogId != 0L) {
            report = loadReportFromDisk(lastCompletedDialogId);
        }
        if (report == null) {
            if (!hasCompletedReport()) return;
            report = new SavedReport();
            report.dialogId = lastCompletedDialogId;
            report.title = lastCompletedTitle;
            report.totalMsgs = lastCompletedMsgCount;
            report.myCount = lastCompletedMyCount;
            report.otherCount = lastCompletedOtherCount;
            report.hours = lastCompletedHours.clone();
            report.aiReport = lastCompletedReport;
            report.savedAtMs = System.currentTimeMillis();
        }
        analysisCompleted = false;
        notifyProgress(false, false, "", 0f, "");
        openReportDialog(ctx, report, null, report.account, report.dialogId, report.title, null, onNewAnalysis);
    }

    private static void openReportDialog(
            Context ctx,
            SavedReport report,
            BaseFragment fragment,
            int currentAccount,
            long dialogId,
            String peerTitle,
            ArrayList<MessageObject> loadedMessages,
            Runnable onNewAnalysis
    ) {
        if (ctx == null || report == null) return;
        final String shareText = formatReportForShare(report);
        SimpleDateFormat sdf = new SimpleDateFormat("dd.MM HH:mm", Locale.getDefault());

        ScrollView scroll = new ScrollView(ctx);
        scroll.setBackgroundColor(Color.parseColor("#0E1621"));
        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        int p16 = AndroidUtilities.dp(16);
        root.setPadding(p16, p16, p16, p16);
        scroll.addView(root);

        root.addView(makeLabel(ctx, "ИИ-аналитика: " + (TextUtils.isEmpty(report.title) ? "Чат" : report.title), 18, true, "#FFFFFF"));
        String meta = (report.savedAtMs > 0L ? ("Сохранено " + sdf.format(new Date(report.savedAtMs)) + " · ") : "")
                + report.totalMsgs + " сообщ.";
        root.addView(makeLabel(ctx, meta, 12, false, "#8BA0BC"));

        LinearLayout container = new LinearLayout(ctx);
        container.setOrientation(LinearLayout.VERTICAL);
        root.addView(container);

        renderStatsCards(ctx, container, report);
        if (!TextUtils.isEmpty(report.aiReport)) {
            renderAiCards(ctx, container, report.aiReport);
        }
        renderSavedUpdates(ctx, container, report);

        final AlertDialog[] reportDlgHolder = new AlertDialog[1];

        LinearLayout actionRow = new LinearLayout(ctx);
        actionRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams arLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        arLp.setMargins(0, AndroidUtilities.dp(8), 0, AndroidUtilities.dp(6));
        actionRow.setLayoutParams(arLp);

        Button shareBtn = new Button(ctx);
        shareBtn.setText("Поделиться");
        shareBtn.setTextColor(Color.WHITE);
        shareBtn.setAllCaps(false);
        NexogramM3Ui.attachButtonMorph(shareBtn, Color.parseColor("#1C2736"), Color.parseColor("#2B415C"), 1, 20, 10);
        LinearLayout.LayoutParams shLp = new LinearLayout.LayoutParams(0, AndroidUtilities.dp(42), 1f);
        shLp.setMargins(0, 0, AndroidUtilities.dp(5), 0);
        actionRow.addView(shareBtn, shLp);

        Button appendBtn = new Button(ctx);
        appendBtn.setText("Дополнить");
        appendBtn.setTextColor(Color.WHITE);
        appendBtn.setAllCaps(false);
        NexogramM3Ui.attachButtonMorph(appendBtn, Color.parseColor("#0A95FF"), 0, 0, 20, 10);
        LinearLayout.LayoutParams apLp = new LinearLayout.LayoutParams(0, AndroidUtilities.dp(42), 1f);
        apLp.setMargins(AndroidUtilities.dp(5), 0, 0, 0);
        actionRow.addView(appendBtn, apLp);
        root.addView(actionRow);

        if (onNewAnalysis != null) {
            Button newBtn = new Button(ctx);
            newBtn.setText("Новый анализ (заново)");
            newBtn.setTextColor(Color.WHITE);
            newBtn.setAllCaps(false);
            NexogramM3Ui.attachButtonMorph(newBtn, Color.parseColor("#162334"), Color.parseColor("#2B415C"), 1, 20, 10);
            LinearLayout.LayoutParams nLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, AndroidUtilities.dp(40));
            nLp.setMargins(0, 0, 0, AndroidUtilities.dp(4));
            root.addView(newBtn, nLp);
            newBtn.setOnClickListener(v -> {
                if (reportDlgHolder[0] != null) reportDlgHolder[0].dismiss();
                onNewAnalysis.run();
            });
        }

        shareBtn.setOnClickListener(v -> {
            try {
                Intent send = new Intent(Intent.ACTION_SEND);
                send.setType("text/plain");
                send.putExtra(Intent.EXTRA_SUBJECT, "ИИ-анализ: " + report.title);
                send.putExtra(Intent.EXTRA_TEXT, shareText);
                ctx.startActivity(Intent.createChooser(send, "Поделиться анализом"));
            } catch (Throwable t) {
                Toast.makeText(ctx, "Не удалось открыть меню отправки", Toast.LENGTH_SHORT).show();
            }
        });

        appendBtn.setOnClickListener(v -> {
            if (dialogId == 0L) {
                Toast.makeText(ctx, "Откройте этот чат, чтобы дополнить анализ", Toast.LENGTH_SHORT).show();
                return;
            }
            if (reportDlgHolder[0] != null) reportDlgHolder[0].dismiss();
            appendNewMessagesToReport(ctx, report, currentAccount, dialogId, peerTitle != null ? peerTitle : report.title, fragment, loadedMessages);
        });

        showAnalysisDialog(ctx, scroll, root, new String[]{shareText}, null, null, reportDlgHolder, null, null);
    }

    private static void appendNewMessagesToReport(
            Context ctx,
            SavedReport existing,
            int currentAccount,
            long dialogId,
            String peerTitle,
            BaseFragment fragment,
            ArrayList<MessageObject> loadedMessages
    ) {
        NexogramCloudClient cloud = NexogramCloudClient.getInstance(ctx);
        if (TextUtils.isEmpty(cloud.getAuthToken()) || TextUtils.isEmpty(cloud.getAiApiKey())) {
            Toast.makeText(ctx, "Укажите Sync Token и AI API-ключ в Настройках Nexogram", Toast.LENGTH_LONG).show();
            return;
        }
        final String pTitle = TextUtils.isEmpty(peerTitle) ? "Чат" : peerTitle;
        final int afterId = existing.lastMsgId;
        activeCancelled = false;
        analysisDialogId = dialogId;
        notifyProgress(true, false, pTitle, 0.25f, "Поиск новых сообщений...");

        final org.telegram.tgnet.ConnectionsManager cm = org.telegram.tgnet.ConnectionsManager.getInstance(currentAccount);
        final org.telegram.messenger.MessagesController mc = org.telegram.messenger.MessagesController.getInstance(currentAccount);
        final org.telegram.tgnet.TLRPC.InputPeer inputPeer = mc.getInputPeer(dialogId);
        if (inputPeer == null) {
            notifyProgress(false, false, "", 0f, "");
            Toast.makeText(ctx, "Откройте чат, чтобы дополнить анализ", Toast.LENGTH_SHORT).show();
            return;
        }

        final List<MessageObject> fresh = new ArrayList<>();
        final int[] offsetId = new int[]{0};
        final int[] maxSeen = new int[]{afterId};
        final Runnable[] step = new Runnable[1];
        step[0] = () -> {
            if (activeCancelled) return;
            org.telegram.tgnet.TLRPC.TL_messages_getHistory req = new org.telegram.tgnet.TLRPC.TL_messages_getHistory();
            req.peer = inputPeer;
            req.offset_id = offsetId[0];
            req.limit = 100;
            cm.sendRequest(req, (response, error) -> {
                if (activeCancelled) return;
                if (error != null || !(response instanceof org.telegram.tgnet.TLRPC.messages_Messages)) {
                    AndroidUtilities.runOnUIThread(() -> finalizeAppend(ctx, cloud, existing, fresh, maxSeen[0], pTitle, fragment, currentAccount, dialogId, loadedMessages));
                    return;
                }
                org.telegram.tgnet.TLRPC.messages_Messages res = (org.telegram.tgnet.TLRPC.messages_Messages) response;
                if (res.messages.isEmpty()) {
                    AndroidUtilities.runOnUIThread(() -> finalizeAppend(ctx, cloud, existing, fresh, maxSeen[0], pTitle, fragment, currentAccount, dialogId, loadedMessages));
                    return;
                }
                boolean hitOld = false;
                int nextMin = offsetId[0] == 0 ? Integer.MAX_VALUE : offsetId[0];
                for (org.telegram.tgnet.TLRPC.Message m : res.messages) {
                    if (m.id > 0 && m.id < nextMin) nextMin = m.id;
                    if (m.id > maxSeen[0]) maxSeen[0] = m.id;
                    if (m.id <= afterId) {
                        hitOld = true;
                        continue;
                    }
                    if (!TextUtils.isEmpty(m.message)) {
                        fresh.add(new MessageObject(currentAccount, m, false, false));
                    }
                }
                offsetId[0] = nextMin;
                boolean stop = hitOld || res.messages.size() < 20 || fresh.size() >= 3000;
                notifyProgress(true, false, pTitle, stop ? 0.8f : 0.45f, "Новых сообщ.: " + fresh.size());
                AndroidUtilities.runOnUIThread(() -> {
                    if (stop) {
                        finalizeAppend(ctx, cloud, existing, fresh, maxSeen[0], pTitle, fragment, currentAccount, dialogId, loadedMessages);
                    } else {
                        AndroidUtilities.runOnUIThread(step[0], 180);
                    }
                });
            });
        };
        step[0].run();
    }

    private static void finalizeAppend(
            Context ctx,
            NexogramCloudClient cloud,
            SavedReport existing,
            List<MessageObject> fresh,
            int newMaxId,
            String pTitle,
            BaseFragment fragment,
            int currentAccount,
            long dialogId,
            ArrayList<MessageObject> loadedMessages
    ) {
        if (fresh.isEmpty()) {
            notifyProgress(false, false, "", 0f, "");
            Toast.makeText(ctx, "Новых сообщений с прошлого анализа нет", Toast.LENGTH_SHORT).show();
            openReportDialog(ctx, existing, fragment, currentAccount, dialogId, pTitle, loadedMessages,
                    fragment != null ? () -> openChatAnalysisFresh(fragment, currentAccount, dialogId, pTitle, loadedMessages) : null);
            return;
        }
        Collections.reverse(fresh);
        notifyProgress(true, false, pTitle, 0.9f, "Дополняю отчёт ИИ (+" + fresh.size() + ")...");
        Map<String, Integer> myExtra = new HashMap<>();
        Map<String, Integer> otherExtra = new HashMap<>();
        Pattern urlPattern = Pattern.compile("https?://\\S+|www\\.\\S+|t\\.me/\\S+", Pattern.CASE_INSENSITIVE);
        SimpleDateFormat sdf = new SimpleDateFormat("dd.MM HH:mm", Locale.getDefault());
        StringBuilder digest = new StringBuilder();
        int addMy = 0, addOther = 0;
        long addMyChars = 0L, addOtherChars = 0L;
        int[] hoursCopy = existing.hours != null && existing.hours.length == 24 ? existing.hours.clone() : new int[24];

        for (MessageObject mo : fresh) {
            if (mo.messageOwner == null || TextUtils.isEmpty(mo.messageOwner.message)) continue;
            String txt = mo.messageOwner.message.trim();
            String clean = urlPattern.matcher(txt).replaceAll(" ").replaceAll("\\s+", " ").trim();
            boolean out = mo.isOutOwner();
            if (out) {
                addMy++;
                addMyChars += clean.length();
                if (!clean.isEmpty() && clean.length() <= 46) {
                    String k = clean.toLowerCase(Locale.ROOT);
                    myExtra.put(k, myExtra.getOrDefault(k, 0) + 1);
                }
            } else {
                addOther++;
                addOtherChars += clean.length();
                if (!clean.isEmpty() && clean.length() <= 46) {
                    String k = clean.toLowerCase(Locale.ROOT);
                    otherExtra.put(k, otherExtra.getOrDefault(k, 0) + 1);
                }
            }
            long dateMs = (long) mo.messageOwner.date * 1000L;
            Calendar cal = Calendar.getInstance();
            cal.setTimeInMillis(dateMs);
            hoursCopy[cal.get(Calendar.HOUR_OF_DAY)]++;
            if (digest.length() < 9000) {
                digest.append("[").append(sdf.format(new Date(dateMs))).append("] ")
                        .append(out ? "Вы" : pTitle).append(": ").append(txt).append("\n");
            }
        }

        final int fAddMy = addMy;
        final int fAddOther = addOther;
        final long fAddMyChars = addMyChars;
        final long fAddOtherChars = addOtherChars;
        final int fAdded = fresh.size();
        final String sys = "Ты аналитик переписок. Вот предыдущий отчёт по чату «" + pTitle + "» и новые сообщения после него. Коротко (4–6 предложений) опиши, что нового появилось, какие темы добавились и изменилась ли динамика.";
        final JSONArray msgsArr = new JSONArray();
        try {
            JSONObject u = new JSONObject();
            u.put("role", "user");
            u.put("content", "Предыдущий отчёт:\n" + existing.aiReport + "\n\nНовые сообщения (" + fAdded + " шт.):\n" + digest);
            msgsArr.put(u);
        } catch (Exception ignored) {}

        new Thread(() -> {
            JSONObject resp = cloud.analyzeChatAi(sys, msgsArr);
            AndroidUtilities.runOnUIThread(() -> {
                if (activeCancelled) return;
                if (!resp.optBoolean("ok", false)) {
                    notifyProgress(false, false, "", 0f, "");
                    Toast.makeText(ctx, "Ошибка дополнения: " + resp.optString("error", "ИИ"), Toast.LENGTH_LONG).show();
                    return;
                }
                existing.totalMsgs += fAdded;
                existing.myCount += fAddMy;
                existing.otherCount += fAddOther;
                existing.myChars += fAddMyChars;
                existing.otherChars += fAddOtherChars;
                existing.hours = hoursCopy;
                existing.myTopPhrases = mergeTopPhrases(existing.myTopPhrases, myExtra, 6);
                existing.otherTopPhrases = mergeTopPhrases(existing.otherTopPhrases, otherExtra, 6);
                existing.lastMsgId = Math.max(existing.lastMsgId, newMaxId);
                existing.savedAtMs = System.currentTimeMillis();
                existing.updates.add(new ReportUpdate(existing.savedAtMs, fAdded, resp.optString("reply", "")));
                saveReportToDisk(existing);
                lastCompletedDialogId = dialogId;
                lastCompletedTitle = pTitle;
                lastCompletedReport = existing.aiReport;
                lastCompletedReportObj = existing;
                notifyProgress(false, true, pTitle, 1f, "Дополнено · +" + fAdded + " сообщ.");
                Toast.makeText(ctx, "Анализ дополнен (+" + fAdded + " сообщ.) и сохранён", Toast.LENGTH_LONG).show();
            });
        }, "NexogramAiAppend").start();
    }

    private static String formatEta(long startMs, int done, int total) {
        if (done < 50 || total <= done) return "";
        long elapsedMs = Math.max(200L, System.currentTimeMillis() - startMs);
        double rate = done / (elapsedMs / 1000.0);
        if (rate <= 0.1) return "";
        int remainSec = (int) Math.ceil((total - done) / rate);
        if (remainSec < 2) return "~2 сек";
        if (remainSec < 60) return "~" + remainSec + " сек";
        int min = remainSec / 60;
        int sec = remainSec % 60;
        return "~" + min + " мин " + sec + " сек";
    }

    private static void updateNotification(boolean active, boolean completed, String title, float progress, String status) {
        try {
            Context app = ApplicationLoader.applicationContext;
            if (app == null) return;
            NotificationManager nm = (NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                NotificationChannel ch = new NotificationChannel(NOTIFY_CHANNEL_ID, "ИИ-анализ чатов", NotificationManager.IMPORTANCE_LOW);
                ch.setShowBadge(false);
                nm.createNotificationChannel(ch);
            }
            if (!active && !completed) {
                lastNotifPct = -1;
                nm.cancel(NOTIFY_ID);
                return;
            }
            Intent openIntent = new Intent(app, LaunchActivity.class);
            openIntent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            int piFlags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ? PendingIntent.FLAG_IMMUTABLE : 0);
            PendingIntent pi = PendingIntent.getActivity(app, NOTIFY_ID, openIntent, piFlags);

            int pct = Math.max(0, Math.min(100, Math.round(progress * 100f)));
            if (completed) {
                lastNotifPct = 100;
                Notification.Builder b = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                        ? new Notification.Builder(app, NOTIFY_CHANNEL_ID)
                        : new Notification.Builder(app);
                b.setSmallIcon(android.R.drawable.stat_sys_download_done)
                        .setContentTitle("ИИ-анализ готов: " + (TextUtils.isEmpty(title) ? "Чат" : title))
                        .setContentText("Нажмите, чтобы открыть отчёт")
                        .setAutoCancel(true)
                        .setContentIntent(pi);
                nm.notify(NOTIFY_ID, b.build());
                return;
            }
            long now = System.currentTimeMillis();
            if (lastNotifPct >= 0 && Math.abs(pct - lastNotifPct) < 2 && now - lastNotifUpdateMs < 500L) {
                return;
            }
            lastNotifPct = pct;
            lastNotifUpdateMs = now;
            Notification.Builder b = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                    ? new Notification.Builder(app, NOTIFY_CHANNEL_ID)
                    : new Notification.Builder(app);
            b.setSmallIcon(android.R.drawable.stat_sys_download)
                    .setContentTitle("ИИ-анализ: " + (TextUtils.isEmpty(title) ? "Чат" : title))
                    .setContentText(pct + "%" + (TextUtils.isEmpty(status) ? "" : " · " + status))
                    .setOngoing(true)
                    .setOnlyAlertOnce(true)
                    .setContentIntent(pi)
                    .setProgress(100, pct, false);
            nm.notify(NOTIFY_ID, b.build());
        } catch (Throwable ignored) {}
    }

    private static void notifyProgress(boolean active, boolean completed, String title, float progress, String status) {
        analysisRunning = active;
        analysisCompleted = completed;
        analysisTitle = title != null ? title : "";
        analysisProgress = Math.max(0f, Math.min(1f, progress));
        analysisStatusText = status != null ? status : "";
        updateNotification(analysisRunning, analysisCompleted, analysisTitle, analysisProgress, analysisStatusText);
        AndroidUtilities.runOnUIThread(() -> {
            for (ProgressListener l : progressListeners) {
                try {
                    l.onProgressChanged(analysisRunning, analysisCompleted, analysisTitle, analysisProgress, analysisStatusText);
                } catch (Throwable ignored) {}
            }
        });
    }

    public static void openChatAnalysis(
            BaseFragment fragment,
            int currentAccount,
            long dialogId,
            String peerTitle,
            ArrayList<MessageObject> loadedMessages
    ) {
        if (fragment == null || fragment.getParentActivity() == null) return;
        Context ctx = fragment.getParentActivity();
        if (analysisRunning) {
            showLiveProgressDialog(ctx);
            return;
        }
        if (hasCompletedReport() && lastCompletedDialogId == dialogId) {
            openLastCompletedReport(ctx, () -> openChatAnalysisFresh(fragment, currentAccount, dialogId, peerTitle, loadedMessages));
            return;
        }
        SavedReport saved = loadReportFromDisk(dialogId);
        if (saved != null) {
            openReportDialog(ctx, saved, fragment, currentAccount, dialogId, peerTitle, loadedMessages,
                    () -> openChatAnalysisFresh(fragment, currentAccount, dialogId, peerTitle, loadedMessages));
            return;
        }
        openChatAnalysisFresh(fragment, currentAccount, dialogId, peerTitle, loadedMessages);
    }

    private static void openChatAnalysisFresh(
            BaseFragment fragment,
            int currentAccount,
            long dialogId,
            String peerTitle,
            ArrayList<MessageObject> loadedMessages
    ) {
        if (fragment == null || fragment.getParentActivity() == null) return;
        Context ctx = fragment.getParentActivity();
        NexogramCloudClient cloud = NexogramCloudClient.getInstance(ctx);

        ScrollView scroll = new ScrollView(ctx);
        scroll.setBackgroundColor(Color.parseColor("#0E1621"));

        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        int p16 = AndroidUtilities.dp(16);
        root.setPadding(p16, p16, p16, p16);
        scroll.addView(root);

        TextView titleTv = new TextView(ctx);
        titleTv.setText("ИИ-аналитика: " + (peerTitle != null ? peerTitle : "Чат"));
        titleTv.setTextColor(Color.WHITE);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18);
        titleTv.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(titleTv);

        TextView statusTv = new TextView(ctx);
        statusTv.setText("Выберите глубину анализа и нажмите «Запустить»");
        statusTv.setTextColor(Color.parseColor("#8BA0BC"));
        statusTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        statusTv.setPadding(0, AndroidUtilities.dp(4), 0, AndroidUtilities.dp(12));
        root.addView(statusTv);

        final int[] limitHolder = new int[]{1000};
        final boolean[] wifiOnlyHolder = new boolean[]{true};
        LinearLayout depthRow = new LinearLayout(ctx);
        depthRow.setOrientation(LinearLayout.HORIZONTAL);
        final int[] depths = new int[]{1000, 5000, 10000, -1};
        final String[] depthLabels = new String[]{"1к", "5к", "10к", "Весь чат"};

        final android.widget.CheckBox wifiCheck = new android.widget.CheckBox(ctx);
        wifiCheck.setText("Только по Wi-Fi (для загрузки истории)");
        wifiCheck.setTextColor(Color.parseColor("#CBD5E1"));
        wifiCheck.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
        wifiCheck.setChecked(true);
        wifiCheck.setButtonTintList(android.content.res.ColorStateList.valueOf(Color.parseColor("#0A95FF")));
        wifiCheck.setOnCheckedChangeListener((cb, checked) -> wifiOnlyHolder[0] = checked);

        for (int idx = 0; idx < depths.length; idx++) {
            final int cnt = depths[idx];
            Button b = new Button(ctx);
            b.setText(depthLabels[idx]);
            b.setTextColor(Color.WHITE);
            b.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
            b.setAllCaps(false);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(AndroidUtilities.dp(12));
            bg.setColor(cnt == 1000 ? Color.parseColor("#0A95FF") : Color.parseColor("#1C2736"));
            b.setBackground(bg);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, AndroidUtilities.dp(38), 1f);
            lp.setMargins(AndroidUtilities.dp(3), 0, AndroidUtilities.dp(3), 0);
            b.setLayoutParams(lp);
            b.setOnClickListener(v -> {
                limitHolder[0] = cnt;
                for (int i = 0; i < depthRow.getChildCount(); i++) {
                    View child = depthRow.getChildAt(i);
                    GradientDrawable d = new GradientDrawable();
                    d.setCornerRadius(AndroidUtilities.dp(12));
                    d.setColor(child == v ? Color.parseColor("#0A95FF") : Color.parseColor("#1C2736"));
                    child.setBackground(d);
                }
                wifiCheck.setVisibility(cnt < 0 || cnt >= 5000 ? View.VISIBLE : View.GONE);
            });
            depthRow.addView(b);
        }
        root.addView(depthRow);
        wifiCheck.setVisibility(View.GONE);
        LinearLayout.LayoutParams wfLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        wfLp.setMargins(0, AndroidUtilities.dp(8), 0, 0);
        root.addView(wifiCheck, wfLp);

        Button runBtn = new Button(ctx);
        runBtn.setText("Запустить ИИ-анализ");
        runBtn.setTextColor(Color.WHITE);
        runBtn.setAllCaps(false);
        NexogramM3Ui.attachButtonMorph(runBtn, Color.parseColor("#0A95FF"), 0, 0, 24, 10);
        LinearLayout.LayoutParams runLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, AndroidUtilities.dp(46));
        runLp.setMargins(0, AndroidUtilities.dp(10), 0, AndroidUtilities.dp(10));
        runBtn.setLayoutParams(runLp);
        root.addView(runBtn);

        NexogramM3Ui.WavyProgressView aiWave = new NexogramM3Ui.WavyProgressView(
                ctx, Color.parseColor("#60B8FF"), Color.parseColor("#243447"));
        aiWave.setIndeterminate(true);
        aiWave.setVisibility(View.GONE);
        LinearLayout.LayoutParams waveLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, AndroidUtilities.dp(22));
        waveLp.setMargins(0, 0, 0, AndroidUtilities.dp(8));
        aiWave.setLayoutParams(waveLp);
        root.addView(aiWave);

        LinearLayout resultsContainer = new LinearLayout(ctx);
        resultsContainer.setOrientation(LinearLayout.VERTICAL);
        root.addView(resultsContainer);

        final JSONArray conversation = new JSONArray();
        final String[] sysPromptHolder = new String[]{""};
        final String[] fullReportHolder = new String[]{""};
        final boolean[] cancelledHolder = new boolean[]{false};
        final boolean[] runningHolder = new boolean[]{false};
        final AlertDialog[] dialogHolder = new AlertDialog[1];
        final Runnable[] footerUpdater = new Runnable[1];

        runBtn.setOnClickListener(v -> {
            if (TextUtils.isEmpty(cloud.getAuthToken()) || TextUtils.isEmpty(cloud.getAiApiKey())) {
                Toast.makeText(ctx, "Укажите Sync Token и AI API-ключ в Настройках Nexogram", Toast.LENGTH_LONG).show();
                return;
            }
            final int targetLimit = limitHolder[0] < 0 ? 15000 : limitHolder[0];
            if ((limitHolder[0] < 0 || limitHolder[0] >= 5000) && wifiOnlyHolder[0]) {
                boolean isWifi = org.telegram.messenger.ApplicationLoader.isConnectedToWiFi();
                if (!isWifi) {
                    Toast.makeText(ctx, "Включено «Только по Wi-Fi» — подключитесь к Wi-Fi или снимите галочку", Toast.LENGTH_LONG).show();
                    return;
                }
            }

            cancelledHolder[0] = false;
            activeCancelled = false;
            analysisDialogId = dialogId;
            runningHolder[0] = true;
            fullReportHolder[0] = "";
            resultsContainer.removeAllViews();
            aiWave.setVisibility(View.VISIBLE);
            aiWave.setIndeterminate(true);
            aiWave.setActive(true);
            runBtn.setEnabled(false);
            if (footerUpdater[0] != null) footerUpdater[0].run();

            final List<MessageObject> initialMsgs = new ArrayList<>();
            int minLoadedId = 0;
            if (loadedMessages != null) {
                for (MessageObject mo : loadedMessages) {
                    if (mo == null || mo.messageOwner == null) continue;
                    if (mo.getId() > 0 && (minLoadedId == 0 || mo.getId() < minLoadedId)) {
                        minLoadedId = mo.getId();
                    }
                    if (!TextUtils.isEmpty(mo.messageOwner.message)) {
                        initialMsgs.add(mo);
                        if (initialMsgs.size() >= targetLimit) break;
                    }
                }
            }

            final String pTitle = peerTitle != null ? peerTitle : "Чат";
            final Runnable processReady = () -> {
                if (cancelledHolder[0] || activeCancelled) return;
                List<MessageObject> msgs = new ArrayList<>(initialMsgs);
                if (msgs.size() > targetLimit) {
                    msgs = new ArrayList<>(msgs.subList(0, targetLimit));
                }
                Collections.reverse(msgs);
                runAnalysisBody(ctx, cloud, currentAccount, dialogId, peerTitle, statusTv, runBtn, aiWave, resultsContainer, conversation, sysPromptHolder, fullReportHolder, cancelledHolder, runningHolder, dialogHolder, footerUpdater, msgs);
            };

            if (targetLimit <= 100 || initialMsgs.size() >= targetLimit || minLoadedId <= 1) {
                statusTv.setText("Сбор статистики и отправка в ИИ...");
                notifyProgress(true, false, pTitle, 0.90f, "Формирую отчёт ИИ...");
                processReady.run();
                return;
            }

            final long startMs = System.currentTimeMillis();
            final int[] knownTotal = new int[]{targetLimit};
            statusTv.setText("Загрузка истории чата (" + initialMsgs.size() + " сообщ.)...");
            notifyProgress(true, false, pTitle, 0.03f, "Загружено " + initialMsgs.size());

            final int[] offsetId = new int[]{minLoadedId};
            final org.telegram.tgnet.ConnectionsManager cm = org.telegram.tgnet.ConnectionsManager.getInstance(currentAccount);
            final org.telegram.messenger.MessagesController mc = org.telegram.messenger.MessagesController.getInstance(currentAccount);
            final org.telegram.tgnet.TLRPC.InputPeer inputPeer = mc.getInputPeer(dialogId);
            if (inputPeer == null) {
                notifyProgress(true, false, pTitle, 0.90f, "Формирую отчёт ИИ...");
                processReady.run();
                return;
            }

            final Runnable[] fetchStep = new Runnable[1];
            fetchStep[0] = () -> {
                if (cancelledHolder[0] || activeCancelled) {
                    return;
                }
                if (wifiOnlyHolder[0] && !org.telegram.messenger.ApplicationLoader.isConnectedToWiFi()) {
                    AndroidUtilities.runOnUIThread(() -> {
                        if (cancelledHolder[0] || activeCancelled) return;
                        notifyProgress(true, false, pTitle, 0.92f, "Отправка в ИИ...");
                        statusTv.setText("Wi-Fi потерян, анализирую " + initialMsgs.size() + " загруженных сообщ.");
                        processReady.run();
                    });
                    return;
                }
                org.telegram.tgnet.TLRPC.TL_messages_getHistory req = new org.telegram.tgnet.TLRPC.TL_messages_getHistory();
                req.peer = inputPeer;
                req.offset_id = offsetId[0];
                req.limit = 100;
                cm.sendRequest(req, (response, error) -> {
                    if (cancelledHolder[0] || activeCancelled) {
                        return;
                    }
                    if (error != null || !(response instanceof org.telegram.tgnet.TLRPC.messages_Messages)) {
                        AndroidUtilities.runOnUIThread(() -> {
                            if (cancelledHolder[0] || activeCancelled) return;
                            notifyProgress(true, false, pTitle, 0.96f, "Отправка в ИИ...");
                            processReady.run();
                        });
                        return;
                    }
                    org.telegram.tgnet.TLRPC.messages_Messages res = (org.telegram.tgnet.TLRPC.messages_Messages) response;
                    if (res instanceof org.telegram.tgnet.TLRPC.TL_messages_messagesSlice && res.count > 0) {
                        knownTotal[0] = Math.min(targetLimit, Math.max(initialMsgs.size(), res.count));
                    }
                    if (res.messages.isEmpty()) {
                        AndroidUtilities.runOnUIThread(() -> {
                            if (cancelledHolder[0] || activeCancelled) return;
                            notifyProgress(true, false, pTitle, 0.96f, "Отправка в ИИ...");
                            processReady.run();
                        });
                        return;
                    }
                    int nextMin = offsetId[0];
                    for (org.telegram.tgnet.TLRPC.Message m : res.messages) {
                        if (m.id > 0 && m.id < nextMin) nextMin = m.id;
                        if (!TextUtils.isEmpty(m.message)) {
                            initialMsgs.add(new MessageObject(currentAccount, m, false, false));
                        }
                    }
                    int effTotal = Math.max(initialMsgs.size(), knownTotal[0]);
                    boolean reachedEnd = nextMin >= offsetId[0] || res.messages.size() < 20 || initialMsgs.size() >= targetLimit;
                    offsetId[0] = nextMin;
                    float prog = Math.min(0.95f, initialMsgs.size() / (float) Math.max(1, effTotal));
                    int pct = Math.round(prog * 100f);
                    String eta = formatEta(startMs, initialMsgs.size(), effTotal);
                    String stLine = initialMsgs.size() + " / " + effTotal + " сообщ." + (eta.isEmpty() ? "" : " · " + eta);
                    notifyProgress(true, false, pTitle, prog, stLine);
                    AndroidUtilities.runOnUIThread(() -> {
                        if (cancelledHolder[0] || activeCancelled) return;
                        statusTv.setText("Загрузка: " + pct + "% (" + stLine + ")");
                        if (reachedEnd) {
                            notifyProgress(true, false, pTitle, 0.96f, "Формирую отчёт ИИ...");
                            processReady.run();
                        } else {
                            AndroidUtilities.runOnUIThread(fetchStep[0], 180);
                        }
                    });
                });
            };
            fetchStep[0].run();
        });

        showAnalysisDialog(ctx, scroll, root, fullReportHolder, cancelledHolder, runningHolder, dialogHolder, footerUpdater, () -> {
            cancelledHolder[0] = true;
            activeCancelled = true;
            runningHolder[0] = false;
            runBtn.setEnabled(true);
            aiWave.setActive(false);
            aiWave.setVisibility(View.GONE);
            statusTv.setText("Анализ остановлен");
            notifyProgress(false, false, "", 0f, "");
            if (footerUpdater[0] != null) footerUpdater[0].run();
        });
    }

    private static void runAnalysisBody(
            Context ctx,
            NexogramCloudClient cloud,
            int currentAccount,
            long dialogId,
            String peerTitle,
            TextView statusTv,
            Button runBtn,
            NexogramM3Ui.WavyProgressView aiWave,
            LinearLayout resultsContainer,
            JSONArray conversation,
            String[] sysPromptHolder,
            String[] fullReportHolder,
            boolean[] cancelledHolder,
            boolean[] runningHolder,
            AlertDialog[] dialogHolder,
            Runnable[] footerUpdater,
            List<MessageObject> msgs
    ) {

            int myCount = 0;
            int otherCount = 0;
            long myChars = 0;
            long otherChars = 0;
            int maxMsgId = 0;
            int[] hours = new int[24];
            Map<String, Integer> myPhraseCounts = new HashMap<>();
            Map<String, Integer> otherPhraseCounts = new HashMap<>();
            Pattern urlPattern = Pattern.compile("https?://\\S+|www\\.\\S+|t\\.me/\\S+", Pattern.CASE_INSENSITIVE);
            SimpleDateFormat sdf = new SimpleDateFormat("dd.MM HH:mm", Locale.getDefault());
            StringBuilder digest = new StringBuilder();

            for (MessageObject mo : msgs) {
                if (mo.getId() > maxMsgId) maxMsgId = mo.getId();
                String txt = mo.messageOwner.message.trim();
                String clean = urlPattern.matcher(txt).replaceAll(" ").replaceAll("\\s+", " ").trim();
                boolean out = mo.isOutOwner();
                if (out) {
                    myCount++;
                    myChars += clean.length();
                    if (!clean.isEmpty() && clean.length() <= 46) {
                        String key = clean.toLowerCase(Locale.ROOT);
                        myPhraseCounts.put(key, myPhraseCounts.getOrDefault(key, 0) + 1);
                    }
                } else {
                    otherCount++;
                    otherChars += clean.length();
                    if (!clean.isEmpty() && clean.length() <= 46) {
                        String key = clean.toLowerCase(Locale.ROOT);
                        otherPhraseCounts.put(key, otherPhraseCounts.getOrDefault(key, 0) + 1);
                    }
                }
                long dateMs = (long) mo.messageOwner.date * 1000L;
                Calendar cal = Calendar.getInstance();
                cal.setTimeInMillis(dateMs);
                hours[cal.get(Calendar.HOUR_OF_DAY)]++;

                if (digest.length() < 11000) {
                    String sender = out ? "Вы" : (peerTitle != null ? peerTitle : "Собеседник");
                    digest.append("[").append(sdf.format(new Date(dateMs))).append("] ")
                            .append(sender).append(": ").append(txt).append("\n");
                }
            }

            final List<PhraseStat> myTop = mergeTopPhrases(null, myPhraseCounts, 6);
            final List<PhraseStat> otherTop = mergeTopPhrases(null, otherPhraseCounts, 6);
            final SavedReport draftReport = new SavedReport();
            draftReport.dialogId = dialogId;
            draftReport.account = currentAccount;
            draftReport.title = peerTitle != null ? peerTitle : "Чат";
            draftReport.lastMsgId = maxMsgId;
            draftReport.totalMsgs = msgs.size();
            draftReport.myCount = myCount;
            draftReport.otherCount = otherCount;
            draftReport.myChars = myChars;
            draftReport.otherChars = otherChars;
            draftReport.hours = hours.clone();
            draftReport.myTopPhrases = myTop;
            draftReport.otherTopPhrases = otherTop;

            renderStatsCards(ctx, resultsContainer, draftReport);

            statusTv.setText("Графики построены. ИИ формирует портрет...");

            String pName = peerTitle != null ? peerTitle : "Собеседник";
            sysPromptHolder[0] = "Ты психолог-аналитик переписок. По фрагменту чата с «" + pName + "» ответь строго в 3 коротких раздела с тегами:\n"
                    + "[ЛИЧНОСТЬ]\nОпиши тип личности и стиль общения автора («Вы»), манеру речи и эмоции (3-4 предложения).\n"
                    + "[СОБЕСЕДНИК]\nОпиши стиль общения собеседника (" + pName + "), характер и отношение (3-4 предложения).\n"
                    + "[ДИНАМИКА]\nГлавные темы, кто задаёт тон и общая динамика общения (2-3 предложения).";

            try {
                while (conversation.length() > 0) conversation.remove(0);
                JSONObject userMsg = new JSONObject();
                userMsg.put("role", "user");
                userMsg.put("content", "Сообщений: " + msgs.size() + " (Ты: " + myCount + ", " + pName + ": " + otherCount + ").\nПереписка:\n" + digest);
                conversation.put(userMsg);
            } catch (Exception ignored) {}

            final int finalMyCount = myCount;
            final int finalOtherCount = otherCount;
            new Thread(() -> {
                JSONObject resp = cloud.analyzeChatAi(sysPromptHolder[0], conversation);
                AndroidUtilities.runOnUIThread(() -> {
                    if (cancelledHolder[0] || activeCancelled) {
                        return;
                    }
                    runningHolder[0] = false;
                    runBtn.setEnabled(true);
                    aiWave.setActive(false);
                    aiWave.setVisibility(View.GONE);
                    if (!resp.optBoolean("ok", false)) {
                        String err = resp.optString("error", "Ошибка ИИ");
                        statusTv.setText("Ошибка: " + err);
                        notifyProgress(false, false, peerTitle != null ? peerTitle : "Чат", 0f, "");
                        if (footerUpdater[0] != null) footerUpdater[0].run();
                        return;
                    }
                    String reply = resp.optString("reply", "");
                    try {
                        JSONObject aMsg = new JSONObject();
                        aMsg.put("role", "assistant");
                        aMsg.put("content", reply);
                        conversation.put(aMsg);
                    } catch (Exception ignored) {}

                    draftReport.savedAtMs = System.currentTimeMillis();
                    draftReport.aiReport = reply;
                    saveReportToDisk(draftReport);

                    lastCompletedDialogId = dialogId;
                    lastCompletedTitle = draftReport.title;
                    lastCompletedReport = reply;
                    lastCompletedMsgCount = msgs.size();
                    lastCompletedMyCount = finalMyCount;
                    lastCompletedOtherCount = finalOtherCount;
                    lastCompletedHours = hours.clone();
                    lastCompletedReportObj = draftReport;
                    notifyProgress(false, true, lastCompletedTitle, 1f, "Готово · сохранено");

                    String shareFormatted = formatReportForShare(draftReport);
                    statusTv.setText("Готово и сохранено · " + msgs.size() + " сообщений");
                    fullReportHolder[0] = shareFormatted;
                    if (footerUpdater[0] != null) footerUpdater[0].run();
                    if (dialogHolder[0] == null || !dialogHolder[0].isShowing()) {
                        Toast.makeText(ctx, "ИИ-анализ готов и сохранён — нажмите на полоску или откройте чат", Toast.LENGTH_LONG).show();
                    }

                    renderAiCards(ctx, resultsContainer, reply);

                    Button shareInlineBtn = new Button(ctx);
                    shareInlineBtn.setText("Поделиться анализом");
                    shareInlineBtn.setTextColor(Color.WHITE);
                    shareInlineBtn.setAllCaps(false);
                    NexogramM3Ui.attachButtonMorph(shareInlineBtn, Color.parseColor("#1C2736"), Color.parseColor("#2B415C"), 1, 20, 10);
                    LinearLayout.LayoutParams siLp = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT, AndroidUtilities.dp(40));
                    siLp.setMargins(0, AndroidUtilities.dp(4), 0, AndroidUtilities.dp(8));
                    resultsContainer.addView(shareInlineBtn, siLp);
                    shareInlineBtn.setOnClickListener(sv -> {
                        try {
                            Intent send = new Intent(Intent.ACTION_SEND);
                            send.setType("text/plain");
                            send.putExtra(Intent.EXTRA_SUBJECT, "ИИ-анализ: " + draftReport.title);
                            send.putExtra(Intent.EXTRA_TEXT, shareFormatted);
                            ctx.startActivity(Intent.createChooser(send, "Поделиться анализом"));
                        } catch (Throwable t) {
                            Toast.makeText(ctx, "Не удалось открыть меню отправки", Toast.LENGTH_SHORT).show();
                        }
                    });

                    // Mini-chat question field
                    EditText qInput = new EditText(ctx);
                    qInput.setHint("Задать вопрос по этой переписке...");
                    qInput.setTextColor(Color.WHITE);
                    qInput.setHintTextColor(Color.parseColor("#64748B"));
                    resultsContainer.addView(qInput);

                    Button askBtn = new Button(ctx);
                    askBtn.setText("Спросить ИИ");
                    askBtn.setTextColor(Color.WHITE);
                    askBtn.setAllCaps(false);
                    NexogramM3Ui.attachButtonMorph(askBtn, Color.parseColor("#0A95FF"), 0, 0, 22, 10);
                    resultsContainer.addView(askBtn);

                    askBtn.setOnClickListener(av -> {
                        String q = qInput.getText().toString().trim();
                        if (TextUtils.isEmpty(q)) return;
                        qInput.setText("");
                        askBtn.setEnabled(false);
                        try {
                            JSONObject um = new JSONObject();
                            um.put("role", "user");
                            um.put("content", q);
                            conversation.put(um);
                        } catch (Exception ignored) {}
                        new Thread(() -> {
                            JSONObject r2 = cloud.analyzeChatAi(sysPromptHolder[0], conversation);
                            AndroidUtilities.runOnUIThread(() -> {
                                askBtn.setEnabled(true);
                                if (r2.optBoolean("ok", false)) {
                                    String rep2 = r2.optString("reply", "");
                                    LinearLayout ansCard = makeCard(ctx, "#162A38", "#0A95FF");
                                    ansCard.addView(makeLabel(ctx, "Вопрос: " + q, 13, true, "#60B8FF"));
                                    ansCard.addView(makeLabel(ctx, rep2, 13, false, "#E2E8F0"));
                                    resultsContainer.addView(ansCard);
                                } else {
                                    Toast.makeText(ctx, r2.optString("error", "Ошибка"), Toast.LENGTH_SHORT).show();
                                }
                            });
                        }).start();
                    });
                });
            }).start();
    }

    private static void showAnalysisDialog(Context ctx, ScrollView scroll, LinearLayout root, String[] fullReportHolder) {
        showAnalysisDialog(ctx, scroll, root, fullReportHolder, null, null, null, null, null);
    }

    private static void showAnalysisDialog(
            Context ctx,
            ScrollView scroll,
            LinearLayout root,
            String[] fullReportHolder,
            boolean[] cancelledHolder,
            boolean[] runningHolder,
            AlertDialog[] dialogHolder,
            Runnable[] footerUpdater,
            Runnable onStopAction
    ) {
        LinearLayout footerRow = new LinearLayout(ctx);
        footerRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams fLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        fLp.setMargins(0, AndroidUtilities.dp(8), 0, AndroidUtilities.dp(4));
        footerRow.setLayoutParams(fLp);

        Button leftBtn = new Button(ctx);
        leftBtn.setTextColor(Color.WHITE);
        leftBtn.setAllCaps(false);
        LinearLayout.LayoutParams cpLp = new LinearLayout.LayoutParams(0, AndroidUtilities.dp(42), 1f);
        cpLp.setMargins(0, 0, AndroidUtilities.dp(6), 0);
        footerRow.addView(leftBtn, cpLp);

        Button rightBtn = new Button(ctx);
        rightBtn.setTextColor(Color.WHITE);
        rightBtn.setAllCaps(false);
        LinearLayout.LayoutParams clLp = new LinearLayout.LayoutParams(0, AndroidUtilities.dp(42), 1f);
        clLp.setMargins(AndroidUtilities.dp(6), 0, 0, 0);
        footerRow.addView(rightBtn, clLp);
        root.addView(footerRow);

        AlertDialog dialog = new AlertDialog.Builder(ctx)
                .setView(scroll)
                .create();
        if (dialogHolder != null) {
            dialogHolder[0] = dialog;
        }
        if (dialog.getWindow() != null) {
            GradientDrawable winBg = new GradientDrawable();
            winBg.setColor(Color.parseColor("#0E1621"));
            winBg.setCornerRadius(AndroidUtilities.dp(24));
            dialog.getWindow().setBackgroundDrawable(winBg);
        }

        final Runnable updateFooter = () -> {
            boolean isRunning = runningHolder != null && runningHolder[0];
            boolean hasReport = fullReportHolder != null && !TextUtils.isEmpty(fullReportHolder[0]);
            if (isRunning) {
                leftBtn.setVisibility(View.VISIBLE);
                leftBtn.setText("Стоп");
                NexogramM3Ui.attachButtonMorph(leftBtn, Color.parseColor("#2B1A20"), 0, 0, 20, 10);
                leftBtn.setOnClickListener(v -> {
                    if (onStopAction != null) onStopAction.run();
                });

                rightBtn.setVisibility(View.VISIBLE);
                rightBtn.setText("Свернуть");
                NexogramM3Ui.attachButtonMorph(rightBtn, Color.parseColor("#0A95FF"), 0, 0, 20, 10);
                rightBtn.setOnClickListener(v -> {
                    dialog.dismiss();
                    Toast.makeText(ctx, "Анализ продолжается в фоне · прогресс в списке чатов", Toast.LENGTH_SHORT).show();
                });
            } else if (hasReport) {
                leftBtn.setVisibility(View.VISIBLE);
                leftBtn.setText("Копировать");
                NexogramM3Ui.attachButtonMorph(leftBtn, Color.parseColor("#1C2736"), 0, 0, 20, 10);
                leftBtn.setOnClickListener(v -> {
                    ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) {
                        cm.setPrimaryClip(ClipData.newPlainText("Nexogram AI", fullReportHolder[0]));
                        Toast.makeText(ctx, "Скопировано", Toast.LENGTH_SHORT).show();
                    }
                });

                rightBtn.setVisibility(View.VISIBLE);
                rightBtn.setText("Готово");
                NexogramM3Ui.attachButtonMorph(rightBtn, Color.parseColor("#2563EB"), 0, 0, 20, 10);
                rightBtn.setOnClickListener(v -> dialog.dismiss());
            } else {
                leftBtn.setVisibility(View.GONE);
                rightBtn.setVisibility(View.VISIBLE);
                rightBtn.setText("Закрыть");
                NexogramM3Ui.attachButtonMorph(rightBtn, Color.parseColor("#1C2736"), 0, 0, 20, 10);
                rightBtn.setOnClickListener(v -> dialog.dismiss());
            }
        };
        if (footerUpdater != null) {
            footerUpdater[0] = updateFooter;
        }
        updateFooter.run();

        dialog.setOnCancelListener(d -> {
            if (runningHolder != null && runningHolder[0]) {
                Toast.makeText(ctx, "Анализ продолжается в фоне · прогресс в списке чатов", Toast.LENGTH_SHORT).show();
            }
        });
        dialog.show();
    }

    private static void renderAiCards(Context ctx, LinearLayout container, String raw) {
        int pIdx = raw.indexOf("[ЛИЧНОСТЬ]");
        int sIdx = raw.indexOf("[СОБЕСЕДНИК]");
        int dIdx = raw.indexOf("[ДИНАМИКА]");
        if (pIdx != -1 && sIdx != -1 && dIdx != -1 && pIdx < sIdx && sIdx < dIdx) {
            String pTxt = raw.substring(pIdx + 10, sIdx).trim();
            String sTxt = raw.substring(sIdx + 12, dIdx).trim();
            String dTxt = raw.substring(dIdx + 10).trim();

            LinearLayout c1 = makeCard(ctx, "#112238", "#0A95FF");
            c1.addView(makeLabel(ctx, "Твой тип личности", 14, true, "#60B8FF"));
            c1.addView(makeLabel(ctx, pTxt, 13, false, "#E2E8F0"));
            container.addView(c1);

            LinearLayout c2 = makeCard(ctx, "#0F2924", "#10B981");
            c2.addView(makeLabel(ctx, "Профиль собеседника", 14, true, "#34D399"));
            c2.addView(makeLabel(ctx, sTxt, 13, false, "#E2E8F0"));
            container.addView(c2);

            LinearLayout c3 = makeCard(ctx, "#2B2212", "#F59E0B");
            c3.addView(makeLabel(ctx, "Динамика и темы", 14, true, "#FBBF24"));
            c3.addView(makeLabel(ctx, dTxt, 13, false, "#E2E8F0"));
            container.addView(c3);
        } else {
            LinearLayout c = makeCard(ctx, "#112238", "#0A95FF");
            c.addView(makeLabel(ctx, "Разбор ИИ", 14, true, "#60B8FF"));
            c.addView(makeLabel(ctx, raw.trim(), 13, false, "#E2E8F0"));
            container.addView(c);
        }
    }

    private static LinearLayout makeCard(Context ctx, String bgHex, String strokeHex) {
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        int pad = AndroidUtilities.dp(14);
        card.setPadding(pad, pad, pad, pad);
        NexogramM3Ui.applyLiquidGlassCard(card, Color.parseColor(bgHex), Color.parseColor(strokeHex), 20);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, AndroidUtilities.dp(10));
        card.setLayoutParams(lp);
        return card;
    }

    private static TextView makeLabel(Context ctx, String text, int sp, boolean bold, String colorHex) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(Color.parseColor(colorHex));
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, sp);
        if (bold) tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setPadding(0, 0, 0, AndroidUtilities.dp(4));
        return tv;
    }

    public static void summarizeUnread(BaseFragment fragment, String peerTitle, ArrayList<MessageObject> loadedMessages) {
        if (fragment == null || fragment.getParentActivity() == null) return;
        Context ctx = fragment.getParentActivity();
        NexogramCloudClient cloud = NexogramCloudClient.getInstance(ctx);
        if (TextUtils.isEmpty(cloud.getAiApiKey())) {
            String fallback = NexogramConfig.getAiApiKey();
            if (!TextUtils.isEmpty(fallback)) {
                cloud.setAiApiKey(fallback);
                cloud.setAiProvider(NexogramConfig.getAiProvider());
            }
        }
        AlertDialog dlg = new AlertDialog.Builder(ctx)
                .setTitle("ИИ-сводка: " + (peerTitle != null ? peerTitle : "Чат"))
                .setMessage("Анализирую последние сообщения...")
                .setPositiveButton("Закрыть", null)
                .create();
        dlg.show();

        new Thread(() -> {
            try {
                StringBuilder sb = new StringBuilder();
                if (loadedMessages != null) {
                    int lim = Math.min(80, loadedMessages.size());
                    for (int i = lim - 1; i >= 0; i--) {
                        MessageObject mo = loadedMessages.get(i);
                        if (mo == null || mo.messageText == null) continue;
                        String txt = mo.messageText.toString().trim();
                        if (txt.isEmpty()) continue;
                        String sender = mo.isOutOwner() ? "Я" : "Собеседник";
                        sb.append(sender).append(": ").append(txt.length() > 300 ? txt.substring(0, 300) : txt).append("\n");
                    }
                }
                if (sb.length() == 0) {
                    AndroidUtilities.runOnUIThread(() -> dlg.setMessage("Нет текстовых сообщений для сводки."));
                    return;
                }
                JSONArray reqMsgs = new JSONArray();
                JSONObject uMsg = new JSONObject();
                uMsg.put("role", "user");
                uMsg.put("content", "Переписка:\n" + sb.toString());
                reqMsgs.put(uMsg);
                String sys = "Ты помощник в мессенджере. Кратко перескажи суть переписки на русском языке в виде 4–5 чётких пунктов (без воды, только факты, договорённости и вопросы).";
                JSONObject res = cloud.analyzeChatAi(sys, reqMsgs);
                String out = res.optBoolean("ok", false)
                        ? res.optString("reply", "Пустой ответ от ИИ")
                        : ("Ошибка ИИ: " + res.optString("error", "неизвестно"));
                AndroidUtilities.runOnUIThread(() -> {
                    try {
                        dlg.setMessage(out.trim());
                    } catch (Throwable ignored) {
                    }
                });
            } catch (Throwable t) {
                AndroidUtilities.runOnUIThread(() -> {
                    try {
                        dlg.setMessage("Ошибка: " + t.getMessage());
                    } catch (Throwable ignored) {
                    }
                });
            }
        }, "NexogramAiSummary").start();
    }

    public static void showQuickAutoReplyDialog(Context ctx, long dialogId, String peerTitle) {
        if (ctx == null) return;
        NexogramCloudClient cloud = NexogramCloudClient.getInstance(ctx);
        if (!cloud.isConfigured()) {
            Toast.makeText(ctx, "Сначала настройте URL и токен облака в Настройках Nexogram", Toast.LENGTH_SHORT).show();
            return;
        }
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = AndroidUtilities.dp(18);
        box.setPadding(pad, AndroidUtilities.dp(10), pad, AndroidUtilities.dp(4));

        EditText kwIn = new EditText(ctx);
        kwIn.setHint("Ключевые слова (напр. сладких снов; пусто = любое)");
        EditText replyIn = new EditText(ctx);
        replyIn.setHint("Текст ответа (напр. И тебе сладких снов)");

        android.widget.CheckBox oneShotCb = new android.widget.CheckBox(ctx);
        oneShotCb.setText("Одноразовый (1 раз и выключить)");
        oneShotCb.setChecked(true);

        android.widget.Spinner ttlSpin = new android.widget.Spinner(ctx);
        android.widget.ArrayAdapter<String> ttlAd = new android.widget.ArrayAdapter<>(
                ctx, android.R.layout.simple_spinner_dropdown_item,
                new String[]{"На 12 часов", "На 24 часа", "Без срока"}
        );
        ttlSpin.setAdapter(ttlAd);
        ttlSpin.setSelection(1);

        box.addView(kwIn);
        box.addView(replyIn);
        box.addView(oneShotCb);
        box.addView(ttlSpin);

        new AlertDialog.Builder(ctx)
                .setTitle("Триггер 24/7 для: " + (peerTitle != null ? peerTitle : "чат"))
                .setView(box)
                .setPositiveButton("Сохранить", (d, w) -> {
                    String reply = replyIn.getText().toString().trim();
                    if (reply.isEmpty()) {
                        Toast.makeText(ctx, "Введите текст ответа", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    String kw = kwIn.getText().toString().trim();
                    boolean oneShot = oneShotCb.isChecked();
                    int pos = ttlSpin.getSelectedItemPosition();
                    int ttlH = pos == 0 ? 12 : (pos == 1 ? 24 : 0);
                    new Thread(() -> {
                        boolean ok = cloud.createAutoReply(dialogId, peerTitle != null ? peerTitle : "", kw, reply, oneShot, false, ttlH);
                        AndroidUtilities.runOnUIThread(() -> Toast.makeText(
                                ctx,
                                ok ? "Автоответ 24/7 создан!" : "Ошибка создания автоответа",
                                Toast.LENGTH_SHORT
                        ).show());
                    }).start();
                })
                .setNegativeButton("Отмена", null)
                .show();
    }
}
