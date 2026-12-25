package com.radolyn.ayugram.nexogram;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.net.Uri;
import android.text.TextUtils;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Generates a clean Material Design 3 PNG summary card (1080x1350) for Chat Analysis sharing.
 */
public final class NexogramChatShareCard {

    private static final int CARD_W = 1080;
    private static final int CARD_H = 1350;

    private NexogramChatShareCard() {
    }

    public static void shareAsPng(Context ctx, NexogramChatAiHelper.ChatReport r, boolean darkTheme) {
        if (ctx == null || r == null) return;
        new Thread(() -> {
            try {
                Bitmap bmp = render(r, darkTheme);
                File out = new File(ctx.getCacheDir(), "nexogram_chat_report_" + Math.abs(r.dialogId) + ".png");
                try (FileOutputStream fos = new FileOutputStream(out)) {
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, fos);
                    fos.flush();
                }
                bmp.recycle();

                Uri uri = FileProvider.getUriForFile(ctx, ctx.getPackageName() + ".provider", out);
                Intent send = new Intent(Intent.ACTION_SEND);
                send.setType("image/png");
                send.putExtra(Intent.EXTRA_STREAM, uri);
                send.putExtra(Intent.EXTRA_SUBJECT, "Анализ чата: " + (r.title != null ? r.title : "Чат"));
                send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                org.telegram.messenger.AndroidUtilities.runOnUIThread(() -> {
                    try {
                        ctx.startActivity(Intent.createChooser(send, "Поделиться карточкой (PNG)"));
                    } catch (Throwable t) {
                        Toast.makeText(ctx, "Не удалось открыть меню отправки", Toast.LENGTH_SHORT).show();
                    }
                });
            } catch (Throwable t) {
                org.telegram.messenger.AndroidUtilities.runOnUIThread(() ->
                        Toast.makeText(ctx, "Ошибка генерации PNG: " + t.getMessage(), Toast.LENGTH_SHORT).show()
                );
            }
        }, "NexogramReportPng").start();
    }

    public static Bitmap render(NexogramChatAiHelper.ChatReport r, boolean dark) {
        // Editorial Warm-Paper Archival Poster (approved non-slop design)
        int bg = 0xFFF4F1EA;
        int ink = 0xFF111215;
        int inkMuted = 0x99111215;
        int rule = 0x29111215;
        int accent = 0xFFD93800;
        int gold = 0xFFFFCC00;
        int barTrack = 0x22111215;

        Bitmap bmp = Bitmap.createBitmap(CARD_W, CARD_H, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        c.drawColor(bg);

        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);

        float pad = 72f;
        float contentW = CARD_W - pad * 2f;

        // Top Eyebrow + Edition Stamp
        tp.setColor(inkMuted);
        tp.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        tp.setTextSize(26f);
        c.drawText("ИТОГИ ЧАТА · NEXOGRAM", pad, 92f, tp);

        String pace = NexogramWrappedSlideBuilder.describePace(r.nightMsgs, r.totalMsgs, r.maxStreakDays).toUpperCase(Locale.getDefault());
        tp.setTextSize(24f);
        float badgeW = tp.measureText(pace) + 44f;
        p.setStyle(Paint.Style.FILL);
        p.setColor(ink);
        c.drawRoundRect(new RectF(CARD_W - pad - badgeW, 56f, CARD_W - pad, 108f), 26f, 26f, p);
        tp.setColor(gold);
        tp.setTextAlign(Paint.Align.CENTER);
        c.drawText(pace, CARD_W - pad - badgeW / 2f, 90f, tp);
        tp.setTextAlign(Paint.Align.LEFT);

        // Peer Header + Heavy Bottom Rule
        String peer = TextUtils.isEmpty(r.title) ? "Чат" : r.title;
        if (peer.length() > 22) peer = peer.substring(0, 22) + "…";
        tp.setColor(ink);
        tp.setTextSize(64f);
        c.drawText(peer.toUpperCase(Locale.getDefault()), pad, 186f, tp);
        p.setColor(ink);
        c.drawRect(pad, 214f, CARD_W - pad, 220f, p);

        // Hero Count
        tp.setColor(ink);
        tp.setTextSize(136f);
        c.drawText(NexogramChatStatsMath.formatCountSpaced(r.totalMsgs), pad, 368f, tp);

        SimpleDateFormat sdf = new SimpleDateFormat("dd.MM.yyyy", Locale.getDefault());
        String dateStr = r.savedAtMs > 0 ? sdf.format(new Date(r.savedAtMs)) : sdf.format(new Date());
        tp.setColor(inkMuted);
        tp.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        tp.setTextSize(28f);
        c.drawText("СООБЩЕНИЙ · " + r.totalActiveDays + " АКТ. ДНЕЙ · " + dateStr, pad, 418f, tp);

        // 4-Column Typographic Ledger (1px rules, zero gray boxes)
        float ledgerTop = 468f;
        float ledgerBot = 602f;
        p.setColor(rule);
        c.drawRect(pad, ledgerTop, CARD_W - pad, ledgerTop + 2f, p);
        c.drawRect(pad, ledgerBot, CARD_W - pad, ledgerBot + 2f, p);

        int total = Math.max(1, r.totalMsgs);
        int myPct = Math.round(r.myCount * 100f / total);
        int peakH = 0;
        if (r.hours != null) {
            for (int i = 1; i < r.hours.length; i++) if (r.hours[i] > r.hours[peakH]) peakH = i;
        }
        String replyStr = r.myReplyMedSec > 0 ? (r.myReplyMedSec < 60 ? r.myReplyMedSec + " сек" : (r.myReplyMedSec / 60) + " мин") : "—";
        String[] kLabels = new String[]{"СЕРИЯ", "БАЛАНС", "ПИК", "ОТВЕТ"};
        String[] kVals = new String[]{
                r.maxStreakDays + " дн.",
                myPct + "/" + (100 - myPct) + "%",
                String.format(Locale.US, "%02d:00", peakH),
                replyStr
        };
        float colStep = contentW / 4f;
        for (int i = 0; i < 4; i++) {
            float cx = pad + colStep * i;
            tp.setColor(inkMuted);
            tp.setTextSize(22f);
            c.drawText(kLabels[i], cx, ledgerTop + 44f, tp);
            tp.setColor(i == 3 ? accent : ink);
            tp.setTextSize(42f);
            c.drawText(kVals[i], cx, ledgerTop + 104f, tp);
        }

        // Balance Proportion Bar
        float barY = 648f;
        p.setColor(barTrack);
        c.drawRoundRect(new RectF(pad, barY, CARD_W - pad, barY + 20f), 10f, 10f, p);
        p.setColor(ink);
        c.drawRoundRect(new RectF(pad, barY, pad + contentW * (myPct / 100f), barY + 20f), 10f, 10f, p);

        // Weekdays Minimal Chart
        float wdTop = 720f;
        tp.setColor(inkMuted);
        tp.setTextSize(24f);
        c.drawText("РИТМ НЕДЕЛИ", pad, wdTop, tp);

        int[] wds = r.weekdays != null && r.weekdays.length == 7 ? r.weekdays : new int[7];
        float[] wdPct = NexogramChatStatsMath.buildPercentages(wds);
        int peakWd = 0;
        int maxWd = 1;
        for (int i = 0; i < 7; i++) {
            if (wds[i] > wds[peakWd]) peakWd = i;
            if (wds[i] > maxWd) maxWd = wds[i];
        }
        float step = contentW / 7f;
        float colW = step * 0.52f;
        float baseLine = 990f;
        float maxBarH = 170f;
        tp.setTextAlign(Paint.Align.CENTER);
        for (int i = 0; i < 7; i++) {
            float cx = pad + step * i + step / 2f;
            float bh = Math.max(14f, (wds[i] / (float) maxWd) * maxBarH);
            p.setColor(i == peakWd ? accent : barTrack);
            c.drawRoundRect(new RectF(cx - colW / 2f, baseLine - bh, cx + colW / 2f, baseLine), 12f, 12f, p);
            tp.setColor(i == peakWd ? accent : inkMuted);
            tp.setTextSize(22f);
            c.drawText(Math.round(wdPct[i]) + "%", cx, baseLine - bh - 12f, tp);
            tp.setColor(ink);
            tp.setTextSize(24f);
            c.drawText(NexogramChatStatsMath.formatWeekdayShort(i), cx, baseLine + 34f, tp);
        }
        tp.setTextAlign(Paint.Align.LEFT);

        // Word of the Year & Edition Footer
        float footTop = 1090f;
        p.setColor(rule);
        c.drawRect(pad, footTop, CARD_W - pad, footTop + 2f, p);

        String topWord = (r.topWords != null && !r.topWords.isEmpty()) ? r.topWords.get(0).label.toUpperCase(Locale.getDefault()) : "—";
        tp.setColor(inkMuted);
        tp.setTextSize(22f);
        c.drawText("СЛОВО ГОДА", pad, footTop + 56f, tp);
        tp.setColor(ink);
        tp.setTextSize(46f);
        c.drawText("«" + topWord + "»", pad, footTop + 114f, tp);

        String rate = NexogramChatStatsMath.formatEngagementRate(r.totalActiveDays, r.totalMsgs).toUpperCase(Locale.getDefault());
        tp.setColor(inkMuted);
        tp.setTextSize(24f);
        c.drawText("#01 · " + rate + " · ВРЕМЯ: " + NexogramChatStatsMath.formatDayPartSummary(r.dayParts).toUpperCase(Locale.getDefault()), pad, CARD_H - 64f, tp);

        return bmp;
    }

    private static void drawCard(Canvas c, float x, float y, float w, float h, float r, int fill, int stroke, Paint p) {
        RectF rf = new RectF(x, y, x + w, y + h);
        p.setStyle(Paint.Style.FILL);
        p.setColor(fill);
        c.drawRoundRect(rf, r, r, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2f);
        p.setColor(stroke);
        c.drawRoundRect(rf, r, r, p);
        p.setStyle(Paint.Style.FILL);
    }

    private static void drawKpiTile(
            Canvas c, float x, float y, float w, float h,
            String label, String value, int card, int stroke,
            int textSec, int textPri, Paint p, Paint tp
    ) {
        drawCard(c, x, y, w, h, 30f, card, stroke, p);
        tp.setColor(textSec);
        tp.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        tp.setTextSize(21f);
        c.drawText(label, x + 28f, y + 54f, tp);
        tp.setColor(textPri);
        tp.setTextSize(46f);
        c.drawText(value, x + 28f, y + 118f, tp);
    }
}
